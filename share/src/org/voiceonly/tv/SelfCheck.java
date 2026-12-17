package org.voiceonly.tv;

import ai.onnxruntime.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Hardware self-check & 5-second on-device audio test for Android TV / Google TV:
 *  1. Real API level check (SDK_INT >= 29; catches spoofed Android versions).
 *  2. DynamicsProcessing HAL probe (AudioEffect.queryEffects()).
 *  3. ~5 s ONNX CPU speed benchmark (XNNPACK 1-thread no-spin, plain-CPU fallback) selecting
 *     Low-Latency K=1 (< 10.5 ms p95), Lite K=4 (<= 14.0 ms p95), or Fail-Safe Slow-TV Block (> 14.0 ms).
 *  4. 5-second CC0/MIT built-in audio test clip (2.5 s original Voice+Music -> 2.5 s live AI-filtered Voice Only).
 */
final class SelfCheck {
    private static final String TAG = FilterService.TAG;
    private static final String PREFS = "voiceonly";
    private static final int CHECK_SCHEMA = 2;
    /** AOSP DynamicsProcessing implementation UUID (alongside AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING). */
    private static final UUID AOSP_DP_UUID = UUID.fromString("fac208f0-99f9-11e8-9eb6-529269fb1459");

    static final String MODE_K1 = "k1";
    static final String MODE_K4 = "k4";
    static final String MODE_BLOCKED = "blocked";

    private static final Object BENCH_LOCK = new Object();
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static volatile boolean testClipPlaying;
    private static volatile boolean testClipStop;

    static final class Result {
        final boolean completed;
        final int sdkInt;
        final String release;
        final boolean apiOk;
        final boolean dynamicsOk;
        final float k1P95Ms;
        final float k4P95Ms;
        final boolean xnnpack;
        final String mode; // MODE_K1, MODE_K4, or MODE_BLOCKED

        Result(boolean completed, int sdkInt, String release, boolean apiOk, boolean dynamicsOk,
               float k1P95Ms, float k4P95Ms, boolean xnnpack, String mode) {
            this.completed = completed;
            this.sdkInt = sdkInt;
            this.release = release;
            this.apiOk = apiOk;
            this.dynamicsOk = dynamicsOk;
            this.k1P95Ms = k1P95Ms;
            this.k4P95Ms = k4P95Ms;
            this.xnnpack = xnnpack;
            this.mode = mode;
        }

        boolean isSlowBlocked() { return MODE_BLOCKED.equals(mode); }
        boolean isCompatible() { return apiOk && dynamicsOk && !isSlowBlocked(); }
    }

    interface Listener {
        void onResult(Result r);
    }

    interface ClipListener {
        /** stage: "preparing", "before", "after", "done", or "error:<msg>" */
        void onStage(String stage);
    }

    static boolean isRunning() { return RUNNING.get(); }
    static boolean isTestClipPlaying() { return testClipPlaying; }

    /** Reads the cached self-check result (never blocks). */
    static Result loadCached(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean done = p.getInt("selfcheck_ver", 0) == CHECK_SCHEMA && p.contains("model_mode");
        boolean apiOk = Build.VERSION.SDK_INT >= 29;
        boolean dpOk = done ? p.getBoolean("dp_ok", true) : probeDynamicsProcessing();
        String mode = p.getString("model_mode", MODE_K4);
        float k1 = p.getFloat("k1_p95_ms", -1f);
        float k4 = p.getFloat("k4_p95_ms", -1f);
        boolean xnn = p.getBoolean("used_xnnpack", true);
        return new Result(done, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, k1, k4, xnn, mode);
    }

    /** True only when a completed check explicitly detected an incompatible or too-slow TV. */
    static boolean isHardwareBlocked(Context c) {
        if (Build.VERSION.SDK_INT < 29) return true;
        Result r = loadCached(c);
        return r.completed && !r.isCompatible();
    }

    /** Runs hardware self-check once automatically on first launch (skipped if already completed or filter active). */
    static void runIfNeeded(Context c, Listener cb) {
        Result cached = loadCached(c);
        if (cached.completed) {
            if (cb != null) cb.onResult(cached);
            return;
        }
        if (FilterService.active) return; // avoid competing with live audio capture
        runAsync(c, cb, false);
    }

    /** Runs full hardware self-check (~5 s) on a background thread and caches the result. */
    static void runAsync(Context c, Listener cb) {
        runAsync(c, cb, true);
    }

    private static void runAsync(Context c, Listener cb, boolean force) {
        if (!RUNNING.compareAndSet(false, true)) return;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                Result r = force ? runBlocking(app) : ensureCompleted(app);
                if (cb != null) cb.onResult(r);
            } finally {
                RUNNING.set(false);
            }
        }, "selfcheck").start();
    }

    /** Returns the cached self-check result, or runs it once under a lock so concurrent callers never race. */
    static Result ensureCompleted(Context app) {
        synchronized (BENCH_LOCK) {
            Result cached = loadCached(app);
            if (cached.completed) return cached;
            return runBlockingLocked(app);
        }
    }

    /** Synchronous self-check (API + DynamicsProcessing + ~5 s ONNX CPU benchmark). */
    static Result runBlocking(Context app) {
        synchronized (BENCH_LOCK) {
            return runBlockingLocked(app);
        }
    }

    private static Result runBlockingLocked(Context app) {
        boolean apiOk = Build.VERSION.SDK_INT >= 29;
        boolean dpOk = probeDynamicsProcessing();
        float k1Ms = 999f, k4Ms = 999f;
        boolean xnn = false;
        String mode = MODE_BLOCKED;
        try {
            File k1 = extractAsset(app, "gtcrn_k1.onnx");
            File k4 = extractAsset(app, "gtcrn_simple.onnx");
            BenchOut b1 = benchmarkModel(k1, 1, 2500L, 150, 20);
            BenchOut b4 = benchmarkModel(k4, 4, 2500L, 40, 8);
            k1Ms = b1.p95PerStepMs;
            k4Ms = b4.p95PerStepMs;
            xnn = b1.xnnpack || b4.xnnpack;
            if (k1Ms < 10.5f) {
                mode = MODE_K1;
            } else if (k4Ms <= 14.0f) {
                mode = MODE_K4;
            } else {
                mode = MODE_BLOCKED;
            }
            Log.i(TAG, String.format(Locale.US,
                    "selfcheck: api=%d(%b) dp=%b k1_p95=%.2f ms k4_p95=%.2f ms/step xnn=%b -> %s",
                    Build.VERSION.SDK_INT, apiOk, dpOk, k1Ms, k4Ms, xnn, mode));
        } catch (Throwable t) {
            Log.w(TAG, "selfcheck failed", t);
            // If ONNX failed only transiently while a previous mode existed, don't clobber; otherwise mark blocked.
        }
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("selfcheck_ver", CHECK_SCHEMA)
                .putBoolean("dp_ok", dpOk)
                .putString("model_mode", mode)
                .putFloat("k1_p95_ms", k1Ms)
                .putFloat("k4_p95_ms", k4Ms)
                .putBoolean("used_xnnpack", xnn)
                .apply();
        return new Result(true, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, k1Ms, k4Ms, xnn, mode);
    }

    /** Probes Android's AudioEffect HAL for DynamicsProcessing support. */
    static boolean probeDynamicsProcessing() {
        try {
            AudioEffect.Descriptor[] list = AudioEffect.queryEffects();
            if (list == null) return false;
            for (AudioEffect.Descriptor d : list) {
                if (d == null) continue;
                if (AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING.equals(d.type) || AOSP_DP_UUID.equals(d.uuid)) {
                    return true;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "DynamicsProcessing probe error: " + t);
        }
        return false;
    }

    /** Shared asset extraction helper used by both SelfCheck and FilterService. */
    static File extractAsset(Context ctx, String assetName) throws Exception {
        File f = new File(ctx.getFilesDir(), assetName);
        try (InputStream in = ctx.getAssets().open(assetName); OutputStream o = new FileOutputStream(f)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
        }
        return f;
    }

    private static final class BenchOut {
        final float p95PerStepMs;
        final boolean xnnpack;
        BenchOut(float p95PerStepMs, boolean xnnpack) {
            this.p95PerStepMs = p95PerStepMs;
            this.xnnpack = xnnpack;
        }
    }

    private static OrtSession.SessionOptions baseOptions() throws OrtException {
        OrtSession.SessionOptions so = new OrtSession.SessionOptions();
        so.setIntraOpNumThreads(1);
        so.setInterOpNumThreads(1);
        so.addConfigEntry("session.intra_op.allow_spinning", "0");
        so.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        return so;
    }

    private static OrtSession createSession(OrtEnvironment env, File modelFile, boolean[] outXnn) throws OrtException {
        try {
            OrtSession.SessionOptions so = baseOptions();
            Map<String, String> xnn = new HashMap<>();
            xnn.put("intra_op_num_threads", "1");
            so.addXnnpack(xnn);
            OrtSession s = env.createSession(modelFile.getPath(), so);
            if (outXnn != null && outXnn.length > 0) outXnn[0] = true;
            return s;
        } catch (Throwable ignored) {
            if (outXnn != null && outXnn.length > 0) outXnn[0] = false;
            return env.createSession(modelFile.getPath(), baseOptions());
        }
    }

    private static int tensorLen(long[] shape) {
        long n = 1;
        for (long d : shape) n *= d;
        return (int) n;
    }

    /**
     * Benchmarks an ONNX GTCRN model for up to {@code budgetMs} (running at least {@code minCalls} and at most
     * {@code maxCalls} measured calls after warmup) and returns the p95 step time in ms/16 ms frame.
     */
    private static BenchOut benchmarkModel(File modelFile, int kSteps, long budgetMs, int maxCalls, int minCalls) {
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession s = null;
        boolean[] xnn = {false};
        try {
            s = createSession(env, modelFile, xnn);
            Map<String, NodeInfo> info = s.getInputInfo();
            long[] mixShape = ((TensorInfo) info.get("mix").getInfo()).getShape();
            int k = (int) Math.max(1, Math.min(8, mixShape[2]));
            long[] cs = ((TensorInfo) info.get("conv_cache").getInfo()).getShape();
            long[] ts = ((TensorInfo) info.get("tra_cache").getInfo()).getShape();
            long[] is = ((TensorInfo) info.get("inter_cache").getInfo()).getShape();
            long[] ss = info.containsKey("spec_cache") ? ((TensorInfo) info.get("spec_cache").getInfo()).getShape() : null;

            FloatBuffer mb = ByteBuffer.allocateDirect(Filter.B * k * 2 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            for (int i = 0; i < Filter.B * k * 2; i++) mb.put(i, ((i * 37) % 100 - 50) * 0.001f);
            OnnxTensor m = OnnxTensor.createTensor(env, mb, new long[]{1, Filter.B, k, 2});
            OnnxTensor c = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(cs)), cs);
            OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(ts)), ts);
            OnnxTensor it = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(is)), is);
            OnnxTensor sp = ss != null ? OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(ss)), ss) : null;
            Map<String, OnnxTensor> in = new HashMap<>(5);
            in.put("mix", m); in.put("conv_cache", c); in.put("tra_cache", t); in.put("inter_cache", it);
            if (sp != null) in.put("spec_cache", sp);

            int warmup = k == 1 ? 5 : 2;
            for (int i = 0; i < warmup; i++) {
                try (OrtSession.Result r = s.run(in)) { /* warm */ }
            }
            float[] times = new float[maxCalls];
            int count = 0;
            long deadline = System.currentTimeMillis() + budgetMs;
            while (count < maxCalls && (count < minCalls || System.currentTimeMillis() < deadline)) {
                long t0 = System.nanoTime();
                try (OrtSession.Result r = s.run(in)) { /* measure */ }
                times[count++] = (System.nanoTime() - t0) / 1e6f / k;
                if (count >= 4 && System.currentTimeMillis() - deadline > 1500L) break; // super-slow TV cap
            }
            m.close(); c.close(); t.close(); it.close();
            if (sp != null) sp.close();
            if (count == 0) return new BenchOut(999f, xnn[0]);
            Arrays.sort(times, 0, count);
            int idx = Math.min(count - 1, (int) Math.floor(count * 0.95));
            return new BenchOut(times[idx], xnn[0]);
        } catch (Throwable ex) {
            Log.w(TAG, "bench K=" + kSteps + " failed: " + ex);
            return new BenchOut(999f, xnn[0]);
        } finally {
            if (s != null) try { s.close(); } catch (Exception ignored) { }
        }
    }

    // ------------------------------------------------------------------ 5-second audio test clip

    static void stopTestClip() {
        testClipStop = true;
    }

    /**
     * Plays the 5-second CC0/MIT built-in audio demo at safe low volume:
     *   - First 2.5 s: Original Voice + Music
     *   - Next  2.5 s: Live on-TV AI-filtered Voice Only (processed through gtcrn_simple.onnx)
     * Never boosts gain (spectrum capped <= original, peak limited <= 0.6).
     */
    static void playTestClip(Context ctx, ClipListener listener) {
        if (testClipPlaying) {
            stopTestClip();
            return;
        }
        testClipPlaying = true;
        testClipStop = false;
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            AudioTrack track = null;
            try {
                if (listener != null) listener.onStage("preparing");
                byte[] rawBytes;
                try (InputStream in = app.getAssets().open("test_clip.pcm");
                     ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] b = new byte[8192];
                    for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                    rawBytes = out.toByteArray();
                }
                int samples = rawBytes.length / 2;
                short[] origPcm = new short[samples];
                ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(origPcm);
                float[] origF = new float[samples];
                for (int i = 0; i < samples; i++) origF[i] = origPcm[i] / 32768f;

                File modelFile = extractAsset(app, "gtcrn_simple.onnx");
                short[] cleanPcm = filterOffline(modelFile, origF);
                if (testClipStop) {
                    if (listener != null) listener.onStage("done");
                    return;
                }

                int sr = Filter.RATE; // 16 kHz
                int minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sr)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(Math.max(minBuf * 2, 16384))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                track.play();

                if (listener != null) listener.onStage("before");
                writeChunked(track, origPcm);
                if (!testClipStop) {
                    writeChunked(track, new short[sr / 4]); // 250 ms clean pause between before/after
                }
                if (!testClipStop) {
                    if (listener != null) listener.onStage("after");
                    writeChunked(track, cleanPcm);
                }
                if (!testClipStop) {
                    writeChunked(track, new short[sr / 5]); // drain tail cleanly
                }
                if (listener != null) listener.onStage("done");
            } catch (Throwable t) {
                Log.w(TAG, "test clip failed", t);
                if (listener != null) listener.onStage("error:" + t.getMessage());
            } finally {
                if (track != null) {
                    try { track.stop(); } catch (Throwable ignored) { }
                    try { track.release(); } catch (Throwable ignored) { }
                }
                testClipPlaying = false;
                testClipStop = false;
            }
        }, "test-clip").start();
    }

    private static void writeChunked(AudioTrack track, short[] pcm) {
        int off = 0;
        final int step = 1600; // 100 ms chunks so Stop is responsive
        while (off < pcm.length && !testClipStop) {
            int n = Math.min(step, pcm.length - off);
            int w = track.write(pcm, off, n);
            if (w <= 0) break;
            off += w;
        }
    }

    /** Runs gtcrn_simple.onnx over a 16 kHz mono float buffer (matching Filter.java STFT + spectrum cap). */
    private static short[] filterOffline(File modelFile, float[] in) throws OrtException {
        final int N = Filter.N, H = Filter.H, B = Filter.B;
        float[] win = new float[N];
        for (int i = 0; i < N; i++) win[i] = (float) Math.sqrt(0.5 - 0.5 * Math.cos(2 * Math.PI * i / N));

        OrtEnvironment env = OrtEnvironment.getEnvironment();
        try (OrtSession s = createSession(env, modelFile, null)) {
            Map<String, NodeInfo> info = s.getInputInfo();
            int K = (int) Math.max(1, Math.min(8, ((TensorInfo) info.get("mix").getInfo()).getShape()[2]));
            long[] cs = ((TensorInfo) info.get("conv_cache").getInfo()).getShape();
            long[] ts = ((TensorInfo) info.get("tra_cache").getInfo()).getShape();
            long[] is = ((TensorInfo) info.get("inter_cache").getInfo()).getShape();
            long[] ss = info.containsKey("spec_cache") ? ((TensorInfo) info.get("spec_cache").getInfo()).getShape() : null;
            int LA = ss != null ? (int) Math.max(0, ss[2]) : 0;

            OnnxTensor conv = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(cs)), cs);
            OnnxTensor tra = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(ts)), ts);
            OnnxTensor inter = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(is)), is);
            OnnxTensor spec = ss != null ? OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(ss)), ss) : null;
            FloatBuffer mixBuf = ByteBuffer.allocateDirect(B * K * 2 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            OnnxTensor mix = OnnxTensor.createTensor(env, mixBuf, new long[]{1, B, K, 2});

            int steps = Math.max(0, (in.length - N) / H + 1);
            int batches = steps / K;
            float[] out = new float[in.length + N];
            float[] re = new float[N], im = new float[N];
            float[][] orig = new float[K][2 * B];
            float[][] origDelay = LA > 0 ? new float[LA][2 * B] : null;
            int origPos = 0;
            OrtSession.Result prev = null;

            try {
                for (int b = 0; b < batches && !testClipStop; b++) {
                    for (int j = 0; j < K; j++) {
                        int st = (b * K + j) * H;
                        for (int i = 0; i < N; i++) { re[i] = in[st + i] * win[i]; im[i] = 0f; }
                        Filter.fft(re, im, false);
                        float[] capTarget = orig[j];
                        for (int i = 0; i < B; i++) {
                            int idx = (i * K + j) * 2;
                            mixBuf.put(idx, re[i]);
                            mixBuf.put(idx + 1, im[i]);
                        }
                        if (LA > 0) {
                            System.arraycopy(origDelay[origPos], 0, capTarget, 0, 2 * B);
                            for (int i = 0; i < B; i++) { origDelay[origPos][2 * i] = re[i]; origDelay[origPos][2 * i + 1] = im[i]; }
                            origPos = (origPos + 1) % LA;
                        } else {
                            for (int i = 0; i < B; i++) { capTarget[2 * i] = re[i]; capTarget[2 * i + 1] = im[i]; }
                        }
                    }
                    Map<String, OnnxTensor> feeds = new HashMap<>(5);
                    feeds.put("mix", mix); feeds.put("conv_cache", conv); feeds.put("tra_cache", tra); feeds.put("inter_cache", inter);
                    if (spec != null) feeds.put("spec_cache", spec);
                    OrtSession.Result res = s.run(feeds);
                    FloatBuffer enh = ((OnnxTensor) res.get(0)).getFloatBuffer();
                    conv = (OnnxTensor) res.get(1);
                    tra = (OnnxTensor) res.get(2);
                    inter = (OnnxTensor) res.get(3);
                    if (spec != null) spec = (OnnxTensor) res.get(4);
                    if (prev != null) prev.close();
                    prev = res;

                    for (int j = 0; j < K; j++) {
                        int st = (b * K + j) * H;
                        for (int i = 0; i < B; i++) {
                            int idx = (i * K + j) * 2;
                            float er = enh.get(idx), ei = enh.get(idx + 1);
                            float xr = orig[j][2 * i], xi = orig[j][2 * i + 1];
                            double px = xr * xr + xi * xi, pe = er * er + ei * ei;
                            if (pe > px) {
                                float scale = (float) Math.sqrt(px / pe);
                                er *= scale; ei *= scale;
                            }
                            re[i] = er; im[i] = ei;
                        }
                        for (int i = 1; i < N / 2; i++) { re[N - i] = re[i]; im[N - i] = -im[i]; }
                        Filter.fft(re, im, true);
                        for (int i = 0; i < N; i++) out[st + i] += (re[i] / N) * win[i];
                    }
                }
            } finally {
                if (prev != null) prev.close();
                else { conv.close(); tra.close(); inter.close(); if (spec != null) spec.close(); }
                mix.close();
            }

            short[] pcm = new short[in.length];
            for (int i = 0; i < in.length; i++) {
                float v = Math.max(-0.6f, Math.min(0.6f, Float.isFinite(out[i]) ? out[i] : 0f));
                pcm[i] = (short) Math.round(v * 32767f);
            }
            return pcm;
        }
    }

    private SelfCheck() {}
}
