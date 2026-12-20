package org.voiceonly.tv;

import ai.onnxruntime.*;
import android.content.Context;
import android.media.*;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The whole-TV music filter. Android's playback capture (the screen-recording kind) gives it a copy of
 * every app's media sound without touching where that sound goes, so players never notice. A small voice
 * model (GTCRN, 16 kHz) keeps the voices and drops the rest, and plays them at their own level (nothing is
 * ever boosted). Taking the original away is the shell helper's job (Quiet): it turns down each playing
 * app's own sound, only while this filter says it is filtering, so if either side fails the worst case is
 * the normal, unfiltered sound.
 *
 * Safety: the helper is told "filtering" only while the voice is really coming out AND the capture has
 * heard sound in the last 1.5 s, so a player the capture can't hear (some paid apps refuse it) gets its
 * sound back within 1.5 s. The voice itself plays only while the helper confirms the original is down,
 * so the two never add up. Nothing is ever louder than the original: each frequency of the voice is
 * capped at the original's, and the gate only turns down.
 */
class Filter implements Runnable {
    static final String TAG = FilterService.TAG;
    static final int IN_RATE = 48000, RATE = 16000, N = 512, H = 256, B = 257, DOWN = 3;
    /** Below this (about -60 dB) nothing is playing: skip the model, play silence. */
    static final float QUIET = 1e-6f;
    /** Steps per model call, read from the model (mix is (1, 257, K, 2)). K > 1 is for slow TVs: one call
     *  for K steps costs far less than K calls, for (K-1) x 16 ms more delay (and as much more play buffer). */
    final int K;
    /** Look-ahead frames read from optional spec_cache input (1, 257, LA, 2); 0 when absent. */
    final int LA;
    /** Play buffer at 48 kHz: (K + 2) steps; gives 32 ms jitter headroom over the K-step batch to prevent dropouts. */
    final int TARGET_FRAMES;
    /** The capture heard nothing this long: whatever plays can't be heard (or nothing plays): sound back to normal. */
    static final long DEAF_MS = 1500;
    /** The voice has to have been written this recently for the helper to keep the original down. */
    static final long WRITE_FRESH_MS = 300;
    /** The helper's "down" has to be this fresh for the voice to play. */
    static final long ACK_FRESH_MS = 1500;
    /** Pause or seek (no active media player): keep the original down so resuming has 0 ms of music leakage. */
    static final long PAUSED_HOLD_MS = 10 * 60 * 1000;
    /** Same already-heard players go quiet (pause before Chromium/ExoPlayer's ~10 s AudioTrack idle stop,
     *  dramatic silence, or buffering): hold mute 20 s so resuming never leaks. DRM/unheard players never get this. */
    static final long SILENT_HOLD_MS = 20_000;
    /** New player grace window before strict DEAF_MS restores sound (protects DRM apps that block capture). */
    static final long NEW_PLAYER_GRACE_MS = 3000;

    private final Context ctx;
    private final MediaProjection projection;
    /** This round of filtering; a soundbar change ends the round, and the service starts another. */
    private volatile boolean running = true;
    /** The filter switched off for good. */
    volatile boolean stopped;

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession model;
    private final boolean xnnpack;
    private final float[] win = new float[N];
    private final float[] lowpass = makeLowpass(48);
    private final float[] hist = new float[48 + H * DOWN];

    // Full-band voice: the cleaned 16 kHz voice brought back up to 48 kHz, plus the original's
    // 7-24 kHz band, let through only as much as the model kept of the voice's own top (5-7 kHz).
    static final int OUT = H * DOWN;                 // 768 output samples per step
    /** Delay of the voice path at 48 kHz (256 samples at 16 kHz plus both filters), minus the top band filter's own 24. */
    static final int TOP_DELAY = 815 - 24;
    private final int topDelay;
    private final float[] lowpass49 = makeLowpass(49);
    private final float[] topLine;
    /** 3-phase polyphase decomposition of the 48-tap upsample lowpass (16 taps/phase, skips 2/3 zero-stuffed MACs). */
    private final float[][] poly = new float[DOWN][16];
    private final float[] upVoice = new float[16 + H];
    private float topGain, topGainPrev;

    // Gate for what slips through between words: cut a frame only when the model kept little of it
    // AND it's well under the recent speech level (either one alone keeps it open). Only ever turns down.
    static final float GATE_LO = 0.1f, GATE_HI = 0.4f, GATE_BELOW = 15, GATE_WIDTH = 10, GATE_DEPTH = 45,
            GATE_FALL = 0.03f, GATE_ATT = 0.3f, GATE_REL = 0.85f;
    private float gateRatio = 1, gatePeak = -100, gateGain = 1;
    private final float[] frame = new float[N];
    private final float[] ola = new float[N];
    private float[] re = new float[N], im = new float[N];
    private final float[][] sre, sim;
    private final float[] topGains, topGainPrevs;
    /** Each step's original spectrum (re, im per bin), to cap the model's output against. */
    private final float[][] orig;
    /** Circular delay buffer for original spectra when LA > 0 so Clamp/BothGate/topGain align with E[t] = clean(X[t-LA]). */
    private final float[][] origDelay;
    private int origDelayPos;
    private final FloatBuffer mixBuf;
    private final OnnxTensor mix;
    private final long[] convShape, traShape, interShape, specShape;
    private final Map<String, OnnxTensor> inputs = new HashMap<>(5);
    private OnnxTensor conv, tra, inter, specCache;
    private OrtSession.Result prev;
    private volatile boolean helperLinked;
    volatile Runnable onLinkLost;

    private static final byte[] MSG_FILTERING = "filtering\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final byte[] MSG_OFF = "off\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final int[] BIT_REV = new int[N];
    private static final float[] TW_COS = new float[N / 2];
    private static final float[] TW_SIN = new float[N / 2];
    static {
        for (int i = 0; i < N; i++) {
            int j = 0, x = i;
            for (int b = 1; b < N; b <<= 1) { j = (j << 1) | (x & 1); x >>= 1; }
            BIT_REV[i] = j;
        }
        for (int k = 0; k < N / 2; k++) {
            double ang = -2.0 * Math.PI * k / N;
            TW_COS[k] = (float) Math.cos(ang);
            TW_SIN[k] = (float) Math.sin(ang);
        }
    }

    // Stepping aside while a player that says it refuses capture plays.
    private volatile boolean refusing;
    private volatile boolean aside;
    boolean isSteppedAside() { return aside || refusing; }
    static final boolean DEBUG_LEVELS = false;

    // Heartbeats, read by the link thread.
    private volatile long lastWriteOk, lastHeard;
    /** The helper's last "down n" (n sessions confirmed turned down) and when it came. */
    private volatile int ackDown;
    private volatile long ackAt;
    /** Voice level now, ramped per step between 0 (helper hasn't confirmed) and 1. */
    private float voiceGain;

    /** Local loopback delay reporter (127.0.0.1:47816): lets local TV video players sync video to live audio delay. */
    static final int DELAY_PORT = 47816;
    static volatile int delayMs = 110;
    static volatile boolean delayOn;
    private static Thread delayServer;
    private volatile java.net.ServerSocket linkServer;
    private volatile Thread linkThread;
    private float delayAvg = -1;
    private final Object linkWake = new Object();
    private volatile boolean lastSentFiltering;
    private long confirmedAt;
    static final int QUEUE_FLOOR = OUT, QUEUE_WINDOW = 60, FORCE_DROP_STEPS = 190, FADE_SAMPLES = 240;
    static final float DROP_QUIET = 1e-5f;

    static synchronized void serveDelay() {
        if (delayServer != null) return;
        delayServer = new Thread(() -> {
            try (java.net.ServerSocket ss = new java.net.ServerSocket()) {
                ss.setReuseAddress(true);
                ss.bind(new java.net.InetSocketAddress(java.net.InetAddress.getByName("127.0.0.1"), DELAY_PORT), 4);
                while (true) {
                    try (java.net.Socket c = ss.accept()) {
                        c.getOutputStream().write(((delayOn ? "on " + delayMs : "off") + "\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    } catch (Exception ignored) { }
                }
            } catch (Exception e) {
                Log.w(TAG, "delay port: " + e);
            } finally {
                synchronized (Filter.class) { delayServer = null; }
            }
        }, "delay");
        delayServer.setDaemon(true);
        delayServer.start();
    }

    private static int tensorLen(long[] shape) {
        long n = 1;
        for (long d : shape) n *= d;
        return (int) n;
    }

    Filter(Context ctx, MediaProjection projection, File modelFile) throws OrtException {
        serveDelay();
        this.ctx = ctx;
        this.projection = projection;
        OrtSession built = null;
        // Try ORT XNNPACK EP on all TVs (1 thread, no busy-spinning: faster ARM NEON inference + cooler CPU),
        // unless SelfCheck detected a native XNNPACK crash on this TV. Any failure falls back seamlessly to plain CPU.
        if (!SelfCheck.isXnnpackDisabled(ctx)) {
            try (OrtSession.SessionOptions so = baseOptions()) {
                Map<String, String> xnn = new HashMap<>();
                xnn.put("intra_op_num_threads", "1");
                so.addXnnpack(xnn);
                built = env.createSession(modelFile.getPath(), so);
            } catch (Throwable t) {
                Log.w(TAG, "xnnpack session failed, plain CPU: " + t);
            }
        } else {
            Log.i(TAG, "xnnpack disabled for this TV (safe CPU mode)");
        }
        xnnpack = built != null;
        OrtSession createdModel = null;
        OnnxTensor createdMix = null;
        try {
            if (built != null) {
                createdModel = built;
            } else {
                try (OrtSession.SessionOptions so = baseOptions()) {
                    createdModel = env.createSession(modelFile.getPath(), so);
                }
            }
            model = createdModel;
            Map<String, NodeInfo> info = model.getInputInfo();
            long[] shape = ((TensorInfo) info.get("mix").getInfo()).getShape();
            K = (int) Math.max(1, Math.min(8, shape[2]));
            convShape = ((TensorInfo) info.get("conv_cache").getInfo()).getShape();
            traShape = ((TensorInfo) info.get("tra_cache").getInfo()).getShape();
            interShape = ((TensorInfo) info.get("inter_cache").getInfo()).getShape();
            NodeInfo spInfo = info.get("spec_cache");
            specShape = spInfo != null ? ((TensorInfo) spInfo.getInfo()).getShape() : null;
            LA = specShape != null ? (int) Math.max(0, specShape[2]) : 0;
            topDelay = TOP_DELAY + LA * OUT;
            topLine = new float[topDelay + OUT];
            origDelay = LA > 0 ? new float[LA][2 * B] : null;
            // K=1 (Low-Latency on fast TVs): 3072 frames (64 ms); K>1 (Lite on slower TVs): (K+4) steps (128 ms for K=4).
            TARGET_FRAMES = (K == 1) ? OUT * 4 : OUT * (K + 4);
            if (delayAvg < 0) delayMs = (K == 1) ? 110 + LA * 16 : 110 + (K - 1 + LA) * 16 + 48;
            sre = new float[K][N]; sim = new float[K][N];
            topGains = new float[K]; topGainPrevs = new float[K]; orig = new float[K][2 * B];
            mixBuf = ByteBuffer.allocateDirect(B * 2 * 4 * K).order(ByteOrder.nativeOrder()).asFloatBuffer();
            for (int i = 0; i < N; i++) win[i] = (float) Math.sqrt(0.5 - 0.5 * Math.cos(2 * Math.PI * i / N));
            for (int p = 0; p < DOWN; p++) for (int t = 0; t < 16; t++) poly[p][t] = lowpass[p + DOWN * t];
            createdMix = OnnxTensor.createTensor(env, mixBuf, new long[]{1, B, K, 2});
            mix = createdMix;
            Log.i(TAG, "model: " + K + " step(s) per call, ch=" + convShape[2] + (LA > 0 ? ", la=" + LA : "") + (xnnpack ? ", xnnpack" : ""));
            resetState();
        } catch (Throwable t) {
            try { closeState(); } catch (Throwable ignored) { }
            if (createdMix != null) try { createdMix.close(); } catch (Throwable ignored) { }
            if (createdModel != null) try { createdModel.close(); } catch (Throwable ignored) { }
            if (t instanceof OrtException) throw (OrtException) t;
            if (t instanceof RuntimeException) throw (RuntimeException) t;
            if (t instanceof Error) throw (Error) t;
            throw new RuntimeException(t);
        }
    }

    /** Single-threaded CPU session with spinning disabled so the TV core sleeps cleanly between batches. */
    private static OrtSession.SessionOptions baseOptions() throws OrtException {
        OrtSession.SessionOptions so = new OrtSession.SessionOptions();
        so.setIntraOpNumThreads(1);
        so.setInterOpNumThreads(1);
        so.addConfigEntry("session.intra_op.allow_spinning", "0");
        so.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        return so;
    }

    boolean isHelperLinked() { return helperLinked; }

    void stop() { stopped = true; running = false; wakeLink(); }

    private void wakeLink() {
        synchronized (linkWake) { linkWake.notifyAll(); }
    }

    /** Frees the model for good (after the last round). */
    void close() {
        try { closeState(); model.close(); mix.close(); } catch (Exception e) { Log.w(TAG, "close: " + e); }
    }

    /** Port of the local link: the shell helper (Quiet) turns the original down only while it hears "filtering". */
    static final int LINK_PORT = 47812;
    /** Set by the loop: not stepped aside, not hushed. */
    private volatile boolean wantOn;

    /** Media players playing right now (their piids; null if Android didn't report them), and those heard recently. */
    private volatile Set<Integer> startedNow = new HashSet<>(), heardPlayers = new HashSet<>();
    private volatile long newPlayerAt;

    /** Whether the helper may keep the original down right now (see the class comment). */
    private boolean filteringNow() {
        long now = System.currentTimeMillis();
        return running && !stopped && wantOn && now - lastWriteOk < WRITE_FRESH_MS && heardEnough(now);
    }

    /** Holds mute across pauses/seeks and brief quiet scenes while still releasing DRM/unheard players quickly. */
    private boolean heardEnough(long now) {
        long since = now - lastHeard;
        if (since < DEAF_MS) return true;
        if (lastHeard == 0) return false;
        Set<Integer> playing = startedNow;
        if (playing == null) return false;
        if (playing.isEmpty()) return since < PAUSED_HOLD_MS;
        Set<Integer> heard = heardPlayers;
        if (heard == null || !heard.containsAll(playing)) return now - newPlayerAt < NEW_PLAYER_GRACE_MS && since < PAUSED_HOLD_MS;
        return since < SILENT_HOLD_MS;
    }

    /** Whether the helper has just confirmed the original is down: only then may the voice play. */
    private boolean confirmedDown() {
        return ackDown > 0 && System.currentTimeMillis() - ackAt < ACK_FRESH_MS;
    }

    /** Two-way link with the helper: we say "filtering"/"off" every 100 ms, it answers "down n" or "wait". */
    private void serveLink() throws java.io.IOException {
        final java.net.ServerSocket ss = new java.net.ServerSocket();
        try {
            ss.setReuseAddress(true);
            ss.bind(new java.net.InetSocketAddress(java.net.InetAddress.getByName("127.0.0.1"), LINK_PORT), 1);
        } catch (java.io.IOException e) {
            try { ss.close(); } catch (Throwable ignored) { }
            throw new java.io.IOException("link port busy, this round can't filter: " + e);
        }
        ss.setSoTimeout(500);
        linkServer = ss;
        Thread t = new Thread(() -> {
            try (java.net.ServerSocket server = ss) {
                while (running && !stopped) {
                    java.net.Socket s;
                    try { s = server.accept(); } catch (java.net.SocketTimeoutException e) { continue; }
                    Thread reader = null;
                    try (java.net.Socket c = s; java.io.OutputStream o = c.getOutputStream()) {
                        Log.i(TAG, "helper linked");
                        c.setSoTimeout(1500);
                        final java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()));
                        // Only our own helper (it knows the key) may hear "filtering" or tell us "down".
                        if (!LinkAuth.asApp(in, o, LinkAuth.key)) { Log.w(TAG, "link: not our helper, closed"); continue; }
                        c.setSoTimeout(3000);
                        helperLinked = true;
                        final java.util.concurrent.atomic.AtomicBoolean readerAlive = new java.util.concurrent.atomic.AtomicBoolean(true);
                        final java.util.concurrent.atomic.AtomicLong lastReplyAt = new java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis());
                        reader = new Thread(() -> {
                            try {
                                while (running && !stopped) {
                                    String line;
                                    try {
                                        line = in.readLine();
                                    } catch (java.net.SocketTimeoutException ste) {
                                        // Never kill the reader thread on a transient read timeout; the writer loop checks lastReplyAt.
                                        continue;
                                    }
                                    if (line == null) break;
                                    lastReplyAt.set(System.currentTimeMillis());
                                    if (line.startsWith("down ")) {
                                        ackDown = Integer.parseInt(line.substring(5).trim());
                                        ackAt = System.currentTimeMillis();
                                    } else {
                                        ackDown = 0;
                                    }
                                }
                            } catch (Exception e) {
                                if (running && !stopped) Log.w(TAG, "helper link-in ended: " + e);
                            } finally {
                                ackDown = 0;
                                readerAlive.set(false);
                            }
                        }, "link-in");
                        reader.setDaemon(true);
                        reader.start();
                        while (running && !stopped && readerAlive.get()) {
                            if (System.currentTimeMillis() - lastReplyAt.get() > 5000) {
                                Log.w(TAG, "helper silent for 5 s; resetting link");
                                break;
                            }
                            boolean f = filteringNow();
                            lastSentFiltering = f;
                            o.write(f ? MSG_FILTERING : MSG_OFF);
                            o.flush();
                            synchronized (linkWake) { linkWake.wait(100); }
                        }
                        lastSentFiltering = false;
                        o.write(MSG_OFF);
                        o.flush();
                    } catch (Exception e) {
                        Log.i(TAG, "helper link closed: " + e);
                    } finally {
                        boolean wasLinked = helperLinked;
                        helperLinked = false;
                        ackDown = 0;
                        Runnable cb = onLinkLost;
                        if (wasLinked && running && !stopped && cb != null) cb.run();
                    }
                }
            } catch (Exception e) {
                if (running && !stopped) Log.w(TAG, "link: " + e);
            }
        }, "link");
        t.setDaemon(true);
        linkThread = t;
        t.start();
    }
    /** Test switch: the voice goes silent, so only what leaks of the original reaches the TV's output. */
    volatile boolean hush;
    /** Test: with hush, still tell the helper to keep the original down, so only leaks reach the output. */
    volatile boolean hushKeepDown;

    /** The model's state tensors: owned by the last Result once a step ran, else by us. */
    private void closeState() {
        if (prev != null) { prev.close(); prev = null; }
        else {
            if (conv != null) conv.close();
            if (tra != null) tra.close();
            if (inter != null) inter.close();
            if (specCache != null) specCache.close();
        }
        conv = tra = inter = specCache = null;
    }

    private void resetState() throws OrtException {
        closeState();
        conv = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(convShape)), convShape);
        tra = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(traShape)), traShape);
        inter = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(interShape)), interShape);
        if (specShape != null) {
            specCache = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(specShape)), specShape);
        }
        if (origDelay != null) {
            for (float[] row : origDelay) java.util.Arrays.fill(row, 0);
            origDelayPos = 0;
        }
        java.util.Arrays.fill(frame, 0);
        java.util.Arrays.fill(ola, 0);
        java.util.Arrays.fill(hist, 0);
        java.util.Arrays.fill(topLine, 0);
        java.util.Arrays.fill(upVoice, 0);
        topGain = topGainPrev = 0;
        gateRatio = 1; gatePeak = -100; gateGain = 1;
    }

    @Override public void run() {
        AudioRecord rec = null;
        AudioTrack out = null;
        AudioManager am = ctx.getSystemService(AudioManager.class);
        HandlerThread cb = new HandlerThread("players");
        cb.start();
        AudioManager.AudioPlaybackCallback watch = new AudioManager.AudioPlaybackCallback() {
            @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) { players(configs); }
        };
        AudioDeviceCallback devices = new AudioDeviceCallback() {
            @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { checkOutputs(am); }
            @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { checkOutputs(am); }
        };
        try {
            if (stopped) return;
            running = true;
            if (stopped) { running = false; return; }   // stop() landed in between
            resetState();
            aside = false;
            refusing = false;
            wantOn = false;
            lastWriteOk = lastHeard = 0;
            startedNow = new HashSet<>(); heardPlayers = new HashSet<>(); newPlayerAt = 0;
            ackDown = 0;
            voiceGain = 0;
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
            int chunk = H * DOWN;  // 768 frames at 48 kHz = 16 ms
            AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
            int min = AudioRecord.getMinBufferSize(IN_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord.Builder().setAudioPlaybackCaptureConfig(cfg)
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(IN_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build())
                    .setBufferSizeInBytes(Math.max(min, chunk * 4 * (K + 6))).build();
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IllegalStateException("AudioRecord failed to initialize");
            }
            startOutputs = outputs(am);
            out = voiceTrack(TARGET_FRAMES);
            if (out.getState() != AudioTrack.STATE_INITIALIZED) {
                throw new IllegalStateException("AudioTrack failed to initialize");
            }
            players(am.getActivePlaybackConfigurations());
            am.registerAudioPlaybackCallback(watch, new Handler(cb.getLooper()));
            am.registerAudioDeviceCallback(devices, new Handler(cb.getLooper()));
            out.setBufferSizeInFrames(TARGET_FRAMES);
            serveLink();
            Log.i(TAG, "filtering: voice at its own level once the helper confirms, play buffer " + out.getBufferSizeInFrames() + " frames");
            loop(rec, out, chunk);
        } catch (Throwable t) {
            Log.e(TAG, "filter stopped", t);
        } finally {
            wantOn = false;
            running = false;
            delayOn = false;
            java.net.ServerSocket ls = linkServer;
            linkServer = null;
            if (ls != null) try { ls.close(); } catch (Throwable ignored) { }
            wakeLink();
            Thread lt = linkThread;
            linkThread = null;
            if (lt != null) try { lt.join(1000); } catch (InterruptedException ignored) { }
            try { am.unregisterAudioPlaybackCallback(watch); } catch (Throwable ignored) { }
            try { am.unregisterAudioDeviceCallback(devices); } catch (Throwable ignored) { }
            cb.quitSafely();
            if (out != null) {
                try { out.stop(); } catch (Throwable ignored) { }
                try { out.release(); } catch (Throwable ignored) { }
            }
            if (rec != null) {
                try { rec.stop(); } catch (Throwable ignored) { }
                try { rec.release(); } catch (Throwable ignored) { }
            }
            Log.i(TAG, "stopped, sound normal");
        }
    }

    private void loop(AudioRecord rec, AudioTrack out, int chunk) throws OrtException {
        // K steps at a time: read K x 16 ms, clean them with one model call, play them.
        short[] pcm = new short[chunk * 2 * K];
        float[][] hops = new float[K][H];
        float[][] results = new float[K][H];
        float[][] tops = new float[K][OUT];
        float[] out48 = new float[OUT];
        float[] silence = new float[OUT];
        int prefill = (K == 1) ? 2 : K + 3;
        for (int p = 0; p < prefill; p++) {
            out.write(silence, 0, OUT, AudioTrack.WRITE_NON_BLOCKING);
        }
        rec.startRecording();
        out.play();
        long steps = 0, busyNs = 0, worstNs = 0, quiet = 0, last = System.currentTimeMillis(), lastLog = 0;
        long written = prefill * (long) OUT, readFrames = 0, headFrames = 0, queueSum = 0, backlogSum = 0;
        int lastHp = 0, backlogNow = 0, backlogN = 0, seenUnderruns = out.getUnderrunCount(), fade = FADE_SAMPLES;
        int due = 0, windowSteps = 0, windowLeast = Integer.MAX_VALUE, dropped = 0;
        AudioTimestamp rts = new AudioTimestamp();
        boolean wasQuiet = true, wasConfirmed = false;
        final float inv65536 = 1f / 65536f;
        final float lp49Center = lowpass49[24];
        while (running) {
            int got = 0, zeros = 0;
            while (got < pcm.length && running) {
                int r = rec.read(pcm, got, pcm.length - got);
                if (r < 0) throw new IllegalStateException("capture failed: " + r);
                if (r == 0) {
                    if (++zeros >= 50) throw new IllegalStateException("capture stalled (50 zero reads)");
                    try { Thread.sleep(10); } catch (InterruptedException e) { running = false; break; }
                    continue;
                }
                zeros = 0;
                got += r;
            }
            if (!running || got < pcm.length) break;
            int totalFrames = chunk * K;
            readFrames += totalFrames;
            long t0 = System.nanoTime();
            if ((steps / K) % 10 == 0 && rec.getTimestamp(rts, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
                long captured = rts.framePosition + (t0 - rts.nanoTime) * IN_RATE / 1_000_000_000L;
                backlogNow = (int) Math.max(0, captured - readFrames);
                backlogSum += backlogNow; backlogN++;
            }
            // Cheap energy scan BEFORE running FIR filters: skips ~200k MACs per batch when TV is silent.
            float energy = 0;
            for (int i = 0, p = 0; i < totalFrames; i++, p += 2) {
                float v = (pcm[p] + pcm[p + 1]) * inv65536;
                energy += v * v;
            }
            boolean isQuiet = !(energy / totalFrames >= QUIET);   // NaN counts as quiet
            long ms = System.currentTimeMillis();
            if (!isQuiet) {
                lastHeard = ms;
                heardPlayers = startedNow;
                if (!lastSentFiltering) wakeLink();
            }
            if (ms - lastLog > 1000 && DEBUG_LEVELS) {
                Log.i(TAG, "capture " + (int) (10 * Math.log10(energy / totalFrames + 1e-12)) + " dB, helper down " + ackDown + ", aside " + aside);
                lastLog = ms;
            }
            stepAside(refusing);
            boolean nextWant = !aside && (!hush || hushKeepDown);
            if (nextWant != wantOn) { wantOn = nextWant; wakeLink(); }
            delayOn = wantOn;
            boolean confirmed = confirmedDown();
            if (confirmed != wasConfirmed) {
                Log.i(TAG, confirmed ? "helper confirms the original is down: voice on" : "helper not confirming: voice off, original normal");
                wasConfirmed = confirmed;
            }
            boolean play;
            if (isQuiet || aside || hush) {
                quiet += K;
                if (!wasQuiet) resetState();
                wasQuiet = true;
                play = false;
            } else {
                // Active audio: run symmetric linear-phase FIRs (2x fewer MACs, identical output).
                for (int j = 0; j < K; j++) {
                    int p0 = j * chunk * 2;
                    System.arraycopy(hist, chunk, hist, 0, hist.length - chunk);
                    int base = hist.length - chunk;
                    for (int i = 0; i < chunk; i++) {
                        hist[base + i] = (pcm[p0 + 2 * i] + pcm[p0 + 2 * i + 1]) * inv65536;
                    }
                    System.arraycopy(topLine, chunk, topLine, 0, topLine.length - chunk);
                    for (int i = 0; i < chunk; i++) {
                        int at = base + i;
                        float lo = lp49Center * hist[at - 24];
                        for (int k = 0; k < 24; k++) lo += lowpass49[k] * (hist[at - k] + hist[at - (48 - k)]);
                        topLine[topDelay + i] = hist[at - 24] - lo;
                    }
                    System.arraycopy(topLine, 0, tops[j], 0, OUT);
                    float[] hop = hops[j];
                    for (int i = 0; i < H; i++) {
                        int at = base + i * DOWN;
                        float s = 0;
                        for (int k = 0; k < 24; k++) s += lowpass[k] * (hist[at - k] + hist[at - (47 - k)]);
                        hop[i] = s;
                    }
                }
                if (process(hops, results)) {
                    wasQuiet = false;
                    play = true;
                } else {
                    // The model gave something that isn't a number: play silence and start it afresh.
                    resetState();
                    wasQuiet = true;
                    play = false;
                }
            }
            long dt = System.nanoTime() - t0;
            int u = out.getUnderrunCount();
            if (u != seenUnderruns) { seenUnderruns = u; fade = 0; }
            int hp = out.getPlaybackHeadPosition();
            int hpDelta = hp - lastHp; // signed 32-bit diff handles 24.8h wrap-around while rejecting backward HAL jitter
            if (hpDelta > 0) headFrames += hpDelta;
            lastHp = hp;
            int queued = (int) Math.max(0, Math.min(Integer.MAX_VALUE, written - headFrames));
            queueSum += queued * (long) K;
            windowLeast = Math.min(windowLeast, queued);
            if (!confirmed) confirmedAt = 0; else if (confirmedAt == 0) confirmedAt = ms;
            if (!isQuiet && confirmedAt > 0 && ms - confirmedAt > 3000) {
                float d = Math.max(40, Math.min(360, 32 + (K - 1 + LA) * 16 + (queued + backlogNow) * 1000f / IN_RATE));
                delayAvg = delayAvg < 0 ? d : 0.997f * delayAvg + 0.003f * d;
                delayMs = Math.round(delayAvg);
            }
            for (int j = 0; j < K; j++) {
                float[] buf;
                if (play) {
                    long t1 = System.nanoTime();
                    topGainPrev = topGainPrevs[j]; topGain = topGains[j];
                    fullBand(results[j], tops[j], out48, confirmed);
                    dt += System.nanoTime() - t1;
                    buf = out48;
                } else {
                    voiceGain = 0;
                    buf = silence;
                }
                if (fade < FADE_SAMPLES && buf == out48) {
                    for (int i = 0; fade < FADE_SAMPLES && i < OUT; i++, fade++) out48[i] *= (float) fade / FADE_SAMPLES;
                }
                boolean drop = false;
                if (K == 1) {
                    if (++windowSteps >= QUEUE_WINDOW) {
                        if (due == 0 && windowLeast > QUEUE_FLOOR + OUT) due = 1;
                        windowSteps = 0; windowLeast = Integer.MAX_VALUE;
                    }
                    if (due > 0) {
                        due++;
                        float e = 0;
                        if (buf == out48) for (int i = 0; i < OUT; i += 4) e += out48[i] * out48[i];
                        if (e / (OUT / 4) < DROP_QUIET || due >= FORCE_DROP_STEPS) drop = true;
                    }
                }
                if (drop) {
                    dropped++; due = 0; windowSteps = 0; windowLeast = Integer.MAX_VALUE;
                    if (!isQuiet) fade = 0;
                    lastWriteOk = System.currentTimeMillis();
                } else {
                    int w = out.write(buf, 0, OUT, AudioTrack.WRITE_BLOCKING);
                    if (w < 0) throw new IllegalStateException("voice output failed: " + w);
                    written += Math.max(0, w);
                    if (w == OUT) lastWriteOk = System.currentTimeMillis();
                }
            }
            busyNs += dt; worstNs = Math.max(worstNs, dt); steps += K;
            if (ms - last > 30000) {
                Log.i(TAG, String.format(java.util.Locale.US,
                        "%d steps, %.1f ms work per 16 ms avg, %.1f ms worst per %d steps (of %d), %d quiet, %d dropouts, queue %.0f ms, delay %d ms, %d dropped%s",
                        steps, busyNs / 1e6 / steps, worstNs / 1e6, K, 16 * K, quiet, out.getUnderrunCount(),
                        queueSum * 1000.0 / IN_RATE / steps, delayMs, dropped, aside ? ", stepped aside" : ""));
                steps = busyNs = worstNs = quiet = 0;
                queueSum = backlogSum = 0; backlogN = dropped = 0;
                last = ms;
            }
        }
    }

    /** Off: voice down before the original comes back. On: original away before the voice comes up. */
    private void stepAside(boolean on) {
        if (on == aside) return;
        aside = on;
        wakeLink();
        Log.i(TAG, on ? "stepped aside: TV sound normal" : "filtering again");
    }

    /** A playing media player that says it refuses capture makes the filter step aside while it plays.
     *  (Apps that refuse in their manifest don't say so here; for them the capture just goes silent,
     *  and the DEAF_MS rule gives their sound back.) */
    private static final java.util.regex.Pattern PIID = java.util.regex.Pattern.compile("piid:(\\d+)");
    private static final java.lang.reflect.Method GET_PIID;
    static {
        java.lang.reflect.Method m = null;
        try { m = AudioPlaybackConfiguration.class.getMethod("getPlayerInterfaceId"); } catch (Throwable ignored) { }
        GET_PIID = m;
    }

    private static int readPiid(AudioPlaybackConfiguration c, String desc) {
        if (GET_PIID != null) {
            try {
                Object r = GET_PIID.invoke(c);
                if (r instanceof Integer && (Integer) r > 0) return (Integer) r;
            } catch (Throwable ignored) { }
        }
        java.util.regex.Matcher m = PIID.matcher(desc);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private void players(List<AudioPlaybackConfiguration> configs) {
        if (configs == null) return;
        boolean refuse = false;
        Set<Integer> started = new HashSet<>();
        for (AudioPlaybackConfiguration c : configs) {
            if (c == null) continue;
            AudioAttributes a = c.getAudioAttributes();
            if (a == null) continue;
            int u = a.getUsage();
            if (u != AudioAttributes.USAGE_MEDIA && u != AudioAttributes.USAGE_GAME && u != AudioAttributes.USAGE_UNKNOWN) continue;
            String desc = c.toString();
            if (!desc.contains("state:started")) continue;
            if (a.getAllowedCapturePolicy() != AudioAttributes.ALLOW_CAPTURE_BY_ALL) refuse = true;
            int piid = readPiid(c, desc);
            if (started != null && piid > 0) started.add(piid); else started = null;
        }
        Set<Integer> before = startedNow;
        if (started == null || before == null || !before.containsAll(started)) newPlayerAt = System.currentTimeMillis();
        startedNow = started;
        if (refuse != refusing) Log.i(TAG, refuse ? "a player refuses capture: stepping aside" : "all players capturable");
        refusing = refuse;
    }

    private Set<Integer> startOutputs;

    private static Set<Integer> outputs(AudioManager am) {
        Set<Integer> s = new HashSet<>();
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (d.getType() != AudioDeviceInfo.TYPE_REMOTE_SUBMIX) s.add(d.getId());  // the capture itself
        return s;
    }

    /** If a soundbar or speaker comes or goes, the gains may no longer sit together: stop, the sound is normal. */
    private void checkOutputs(AudioManager am) {
        Set<Integer> now = outputs(am);
        if (startOutputs != null && !now.equals(startOutputs)) {
            Log.i(TAG, "outputs changed " + startOutputs + " -> " + now + "; this round stops (sound normal), next one when it settles");
            running = false;
        }
    }

    /** The outputs right now, to wait until they settle before the next round. */
    static Set<Integer> outputsNow(Context ctx) { return outputs(ctx.getSystemService(AudioManager.class)); }

    /** The cleaned voice: accessibility sound, which the capture doesn't take. */
    static AudioTrack voiceTrack(int frames) {
        int outMin = AudioTrack.getMinBufferSize(IN_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(IN_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(outMin, frames * 4)).build();
    }

    /** K 16 ms steps: 256 new samples each in, 256 cleaned samples each out (32 ms behind, the window),
     *  with one model call. False if the model gave something that isn't a finite number (the caller resets it). */
    private boolean process(float[][] hops, float[][] results) throws OrtException {
        for (int j = 0; j < K; j++) {
            System.arraycopy(frame, H, frame, 0, N - H);
            System.arraycopy(hops[j], 0, frame, N - H, H);
            float[] r = sre[j], q = sim[j];
            for (int i = 0; i < N; i++) { r[i] = frame[i] * win[i]; q[i] = 0; }
            fft(r, q, false);
        }
        mixBuf.clear();
        for (int i = 0; i < B; i++) for (int j = 0; j < K; j++) { mixBuf.put(sre[j][i]); mixBuf.put(sim[j][i]); }
        mixBuf.flip();
        inputs.put("mix", mix); inputs.put("conv_cache", conv); inputs.put("tra_cache", tra); inputs.put("inter_cache", inter);
        if (LA > 0) inputs.put("spec_cache", specCache);
        OrtSession.Result r = model.run(inputs);
        FloatBuffer e = ((OnnxTensor) r.get(0)).getFloatBuffer();
        // enh is (1, B, K, 2): for each bin, the K steps in order.
        if (LA > 0) {
            for (int j = 0; j < K; j++) {
                float[] delayed = origDelay[origDelayPos];
                System.arraycopy(delayed, 0, orig[j], 0, 2 * B);
                for (int i = 0; i < B; i++) {
                    delayed[2 * i] = sre[j][i];
                    delayed[2 * i + 1] = sim[j][i];
                }
                origDelayPos = (origDelayPos + 1) % LA;
            }
            for (int i = 0; i < B; i++) for (int j = 0; j < K; j++) {
                sre[j][i] = e.get(); sim[j][i] = e.get();
            }
        } else {
            for (int i = 0; i < B; i++) for (int j = 0; j < K; j++) {
                float xr = sre[j][i], xi = sim[j][i];
                float er = e.get(), ei = e.get();
                sre[j][i] = er; sim[j][i] = ei;
                orig[j][2 * i] = xr; orig[j][2 * i + 1] = xi;
            }
        }
        // Close previous state (either last Result or initial standalone zero tensors) before replacing.
        closeState();
        conv = (OnnxTensor) r.get(1); tra = (OnnxTensor) r.get(2); inter = (OnnxTensor) r.get(3);
        if (LA > 0) specCache = (OnnxTensor) r.get(4);
        prev = r;
        boolean ok = true;
        for (int j = 0; j < K; j++) {
            re = sre[j]; im = sim[j];
            double ex = 0, ee = 0, tx = 0, te = 0;
            for (int i = 0; i < B; i++) {
                if (!Float.isFinite(re[i]) || !Float.isFinite(im[i])) { ok = false; break; }
                float xr = orig[j][2 * i], xi = orig[j][2 * i + 1];
                double px = (double) xr * xr + (double) xi * xi;
                double pe = (double) re[i] * re[i] + (double) im[i] * im[i];
                if (pe > px) {   // never louder than the original, at any frequency
                    float k = (float) Math.sqrt(px / pe);
                    re[i] *= k; im[i] *= k; pe = px;
                }
                ex += px; ee += pe;
                if (i >= 160 && i < 230) { tx += px; te += pe; }
            }
            if (!ok || !Double.isFinite(ex) || !Double.isFinite(ee) || !Double.isFinite(te) || !Double.isFinite(tx)) { ok = false; break; }
            float g = gate(ex, ee);
            for (int i = 0; i < B; i++) { re[i] *= g; im[i] *= g; }
            topGainPrevs[j] = j == 0 ? topGain : topGains[j - 1];
            topGains[j] = (float) Math.min(1.0, g * Math.sqrt(te / (tx + 1e-12)));
            for (int i = 1; i < N / 2; i++) { re[N - i] = re[i]; im[N - i] = -im[i]; }
            fft(re, im, true);
            for (int i = 0; i < N; i++) ola[i] += re[i] / N * win[i];
            System.arraycopy(ola, 0, results[j], 0, H);
            System.arraycopy(ola, H, ola, 0, N - H);
            java.util.Arrays.fill(ola, N - H, N, 0);
        }
        if (ok) { topGainPrev = topGainPrevs[K - 1]; topGain = topGains[K - 1]; }
        return ok;
    }

    /** Gain for this frame: below 1 only for leaks between words (see GATE_*). */
    private float gate(double ex, double ee) {
        double r = ee / (ex + 1e-12);
        gateRatio = (float) (r > gateRatio ? r : 0.6 * gateRatio + 0.4 * r);
        double t1 = (Math.log(Math.max(gateRatio, 1e-9)) - Math.log(GATE_LO)) / (Math.log(GATE_HI) - Math.log(GATE_LO));
        float lvl = (float) (10 * Math.log10(ee / B + 1e-12));
        gatePeak = Math.max(lvl, Math.max(gatePeak - GATE_FALL, -70f));
        double t2 = (lvl - (gatePeak - GATE_BELOW - GATE_WIDTH)) / GATE_WIDTH;
        double t = Math.min(1, Math.max(0, Math.max(t1, t2)));
        float target = (float) Math.pow(10, -GATE_DEPTH * (1 - t) / 20);
        float k = target > gateGain ? GATE_ATT : GATE_REL;
        gateGain = k * gateGain + (1 - k) * target;
        return Math.min(1f, gateGain);
    }

    /** 16 kHz voice up to 48 kHz, plus the original's top band at the gain the model gave the voice's top.
     *  The whole voice fades in over one step once the helper confirms the original is down, and out
     *  over one step when it stops confirming. */
    private void fullBand(float[] voice, float[] top, float[] out48, boolean confirmed) {
        float g0 = voiceGain, g1 = confirmed ? 1f : 0f;
        voiceGain = g1;
        System.arraycopy(upVoice, H, upVoice, 0, 16);
        for (int m = 0; m < H; m++) upVoice[16 + m] = voice[m] * DOWN;
        float tgStep = (topGain - topGainPrev) / OUT;
        float vgStep = (g1 - g0) / OUT;
        float tg = topGainPrev, vg = g0;
        for (int m = 0, i = 0; m < H; m++) {
            int bm = 16 + m;
            for (int p = 0; p < DOWN; p++, i++) {
                float[] hp = poly[p];
                float s = 0;
                for (int t = 0; t < 16; t++) s += hp[t] * upVoice[bm - t];
                float v = (s + tg * top[i]) * vg;
                out48[i] = Float.isFinite(v) ? Math.max(-1f, Math.min(1f, v)) : 0f;
                tg += tgStep;
                vg += vgStep;
            }
        }
    }

    /** Windowed-sinc low-pass for 48 kHz to 16 kHz (cut at 7.2 kHz). */
    static float[] makeLowpass(int taps) {
        float[] h = new float[taps];
        double fc = 7200.0 / IN_RATE, sum = 0;
        for (int i = 0; i < taps; i++) {
            double x = i - (taps - 1) / 2.0;
            double s = x == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * x) / (Math.PI * x);
            double w = 0.42 - 0.5 * Math.cos(2 * Math.PI * i / (taps - 1)) + 0.08 * Math.cos(4 * Math.PI * i / (taps - 1));
            h[i] = (float) (s * w);
            sum += h[i];
        }
        for (int i = 0; i < taps; i++) h[i] /= sum;
        return h;
    }

    /** In-place radix-2 FFT for size N=512 using precomputed bit-reversal and twiddle tables. */
    static void fft(float[] re, float[] im, boolean inv) {
        for (int i = 0; i < N; i++) {
            int j = BIT_REV[i];
            if (i < j) { float tr = re[i]; re[i] = re[j]; re[j] = tr; float ti = im[i]; im[i] = im[j]; im[j] = ti; }
        }
        for (int len = 2; len <= N; len <<= 1) {
            int half = len >> 1;
            int step = N / len;
            for (int i = 0; i < N; i += len) {
                for (int j = 0, tw = 0; j < half; j++, tw += step) {
                    int p = i + j, q = p + half;
                    float cr = TW_COS[tw], ci = inv ? -TW_SIN[tw] : TW_SIN[tw];
                    float ur = re[p], ui = im[p];
                    float vr = re[q] * cr - im[q] * ci, vi = re[q] * ci + im[q] * cr;
                    re[p] = ur + vr; im[p] = ui + vi; re[q] = ur - vr; im[q] = ui - vi;
                }
            }
        }
    }
}
