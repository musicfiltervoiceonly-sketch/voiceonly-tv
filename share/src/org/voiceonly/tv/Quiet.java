package org.voiceonly.tv;

import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * The music filter's shell helper, started by the app over its own adb link:
 *   CLASSPATH=<this APK> app_process / --nice-name=voiceonly-quiet org.voiceonly.tv.Quiet <package> <port> <key>
 * Takes the original sound away by turning down each playing app's own audio session (-60 dB), but only
 * while the filter app keeps saying "filtering" over its local link. Nothing is ever
 * turned up, so whatever fails, the worst case is the normal, unfiltered sound: if the link drops, goes
 * quiet for a second, or says anything else, every session is restored at once.
 *
 * It answers on the same link: "down n" (n sessions confirmed turned down, nothing pending) or "wait".
 * The app plays its voice only while it hears a fresh "down n" with n > 0, so voice and original never
 * play together at full level.
 */
public class Quiet {
    static final String TAG = "VoiceOnlyQuiet";
    static final float DOWN_DB = -60f;
    static int PORT;
    static String APP;
    static byte[] KEY;
    /** Usages the filter captures (AudioFlinger prints them in hex): unknown, media, game. */
    static final Set<String> USAGES = new HashSet<>(java.util.Arrays.asList("0", "1", "e"));
    /** Directory for per-call AudioFlinger dumps: cutting a report short crashes the audio driver, so each call gets its own file. */
    static final String DUMP_DIR = "/data/local/tmp/";

    private final Map<Integer, DynamicsProcessing> down = new HashMap<>();
    private final Map<Integer, Integer> downChannels = new HashMap<>();
    private volatile boolean anyDown;
    /** Per-session attach failure cooldown so a broken session never causes a 0-ms CPU spin. */
    private final Map<Integer, Long> failedUntil = new HashMap<>();
    private static final long FAIL_COOLDOWN_MS = 5_000L;
    /** Bounded retention of recently paused sessions while filtering stays ON (prevents >10 s pause leak without hitting HAL effect limits). */
    private final Map<Integer, Long> idleSince = new HashMap<>();
    private static final int MAX_PAUSED_HOLD = 4;
    private static final long PAUSED_SESSION_TTL_MS = 180_000L;
    private final Object wake = new Object();
    private volatile long lastFiltering;
    private volatile boolean dirty = true;
    /** The last scan and apply went through without errors. */
    private volatile boolean applied;
    private volatile OutputStream reply;
    private static final byte[] MSG_WAIT = "wait\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static volatile int cachedFilterPid = -1, cachedServerPid = -1;

    public static void main(String[] a) throws Exception {
        APP = a[0];
        PORT = Integer.parseInt(a[1]);
        KEY = LinkAuth.fromHex(a[2]);
        Looper.prepareMainLooper();
        giveIdentity();
        new Quiet().run();
    }

    /** Android 11's AudioEffect passes ActivityThread.currentOpPackageName() to native code, which crashes
     *  on null (as it is in app_process). Give this process an ActivityThread that says it is the shell
     *  package, the way screen-mirroring tools do. Android 12+ doesn't need it; failures are only logged. */
    static void giveIdentity() {
        try {
            // AppOpsManager's static set-up asks the current Application for a PackageManager, which this
            // stand-in can't give: let it run first, while there is no Application (it handles that).
            Class.forName("android.app.AppOpsManager", true, Quiet.class.getClassLoader());
            Class<?> at = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Constructor<?> c = at.getDeclaredConstructor();
            c.setAccessible(true);
            Object thread = c.newInstance();
            java.lang.reflect.Field cur = at.getDeclaredField("sCurrentActivityThread");
            cur.setAccessible(true);
            cur.set(null, thread);
            Class<?> abd = Class.forName("android.app.ActivityThread$AppBindData");
            java.lang.reflect.Constructor<?> bc = abd.getDeclaredConstructor();
            bc.setAccessible(true);
            Object bind = bc.newInstance();
            android.content.pm.ApplicationInfo info = new android.content.pm.ApplicationInfo();
            info.packageName = ShellContext.PACKAGE;
            java.lang.reflect.Field ai = abd.getDeclaredField("appInfo");
            ai.setAccessible(true);
            ai.set(bind, info);
            java.lang.reflect.Field b = at.getDeclaredField("mBoundApplication");
            b.setAccessible(true);
            b.set(thread, bind);
            // Android 11 asks the thread's Application for its op package name.
            android.app.Application app = new android.app.Application();
            java.lang.reflect.Method attach = android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext", android.content.Context.class);
            attach.setAccessible(true);
            attach.invoke(app, new ShellContext());
            java.lang.reflect.Field ia = at.getDeclaredField("mInitialApplication");
            ia.setAccessible(true);
            ia.set(thread, app);
            Log.i(TAG, "identity: " + at.getMethod("currentOpPackageName").invoke(null));
        } catch (Throwable t) {
            Log.w(TAG, "identity: " + t);
        }
    }

    void run() throws Exception {
        Runtime.getRuntime().addShutdownHook(new Thread(this::restoreAll));
        // A player starting or stopping: look at the sessions again right away (and say "wait" until then).
        long scanIntervalMs = 15_000L;
        HandlerThread cb = null;
        try {
            cb = new HandlerThread("players");
            cb.start();
            AudioManager am = (AudioManager) Class.forName("android.media.AudioManager")
                    .getConstructor(android.content.Context.class).newInstance(new ShellContext());
            am.registerAudioPlaybackCallback(new AudioManager.AudioPlaybackCallback() {
                @Override public void onPlaybackConfigChanged(java.util.List<android.media.AudioPlaybackConfiguration> c) {
                    dirty = true;
                    synchronized (wake) { wake.notifyAll(); }
                }
            }, new Handler(cb.getLooper()));
        } catch (Throwable t) {
            Log.w(TAG, "playback callback unavailable, polling every 1 s: " + t);
            scanIntervalMs = 1_000L;
            if (cb != null) cb.quitSafely();
        }
        Thread link = new Thread(this::link, "link");
        link.setDaemon(true);
        link.start();
        // Dedicated reply heartbeat thread so dumpsys media.audio_flinger never stalls "down"/"wait" replies
        // (which previously caused Filter's link-in read timeout and dropped voice while sessions stayed muted).
        Thread responder = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(100);
                    boolean filtering = System.currentTimeMillis() - lastFiltering < 1000;
                    answer(filtering);
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable ignored) { }
            }
        }, "reply");
        responder.setDaemon(true);
        responder.start();
        Log.i(TAG, "ready");
        long lastScan = 0, lastCheck = 0;
        boolean needBackoff = false;
        while (true) {
            synchronized (wake) {
                boolean filteringNow = System.currentTimeMillis() - lastFiltering < 1000;
                if (!filteringNow) {
                    needBackoff = false;
                    if (!anyDown) wake.wait(200);
                } else if (!applied && needBackoff) {
                    wake.wait(500);
                } else if (!dirty && applied) {
                    wake.wait(50);
                }
            }
            long now = System.currentTimeMillis();
            boolean filtering = now - lastFiltering < 1000;
            if (!filtering) {
                if (anyDown) { Log.i(TAG, "filter not filtering; sound back"); restoreAll(); }
                failedUntil.clear();
                applied = false;
                dirty = false;
                needBackoff = false;
            } else {
                if (now - lastCheck > 1000) { lastCheck = now; if (!healthy()) dirty = true; }
                if (!applied || dirty || now - lastScan > scanIntervalMs) {
                    dirty = false;
                    lastScan = now;
                    try {
                        applied = apply(sessions());
                        needBackoff = !applied;
                    } catch (Throwable t) {
                        applied = false;
                        dirty = true;   // try again next time round
                        needBackoff = true;
                        Log.w(TAG, "scan failed: " + t);
                        try { Thread.sleep(200); } catch (InterruptedException e) { return; }
                    }
                }
            }
        }
    }

    /** Tells the app how many sessions are surely down, or "wait" while anything is pending or failed. */
    private void answer(boolean filtering) {
        OutputStream o = reply;
        if (o == null) return;
        // Keep confirming already-muted sessions while a background rescan runs, so a harmless playback event
        // (or ad transition) never causes a 1 s voice dropout while original sound is still -60 dB.
        int n = filtering && applied ? confirmedDown() : 0;
        try {
            synchronized (o) {
                o.write(n > 0 ? ("down " + n + "\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII) : MSG_WAIT);
                o.flush();
            }
        } catch (Exception e) { if (reply == o) reply = null; }
    }

    /** Reads "filtering" lines from the app; anything else, or silence, ends filtering at once. */
    private void link() {
        while (true) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress("127.0.0.1", PORT), 500);
                s.setSoTimeout(1000);
                BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream()));
                // Only the real app (it knows the key) may tell us "filtering"; replies start after that.
                if (!LinkAuth.asHelper(r, s.getOutputStream(), KEY)) { Log.w(TAG, "link: not the app, closed"); throw new java.io.IOException("auth"); }
                reply = s.getOutputStream();
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.equals("filtering")) {
                        boolean wasOff = System.currentTimeMillis() - lastFiltering >= 1000;
                        lastFiltering = System.currentTimeMillis();
                        if (wasOff) synchronized (wake) { wake.notifyAll(); }
                    } else {
                        lastFiltering = 0;
                        synchronized (wake) { wake.notifyAll(); }
                    }
                }
            } catch (Exception ignored) { }
            reply = null;
            lastFiltering = 0;
            try { Thread.sleep(500); } catch (InterruptedException e) { return; }
        }
    }

    /** True if every session we turned down still has its effect working (an audio restart kills them). */
    private synchronized boolean healthy() {
        boolean ok = true;
        for (java.util.Iterator<Map.Entry<Integer, DynamicsProcessing>> it = down.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, DynamicsProcessing> e = it.next();
            if (!works(e.getValue())) {
                Log.w(TAG, "session " + e.getKey() + ": effect lost, doing it again");
                release(e.getValue());
                downChannels.remove(e.getKey());
                idleSince.remove(e.getKey());
                it.remove();
                ok = false;
            }
        }
        anyDown = !down.isEmpty();
        return ok;
    }

    private synchronized int confirmedDown() {
        int n = 0;
        for (DynamicsProcessing fx : down.values()) if (works(fx)) n++;
        return n == down.size() ? n : 0;
    }

    private static boolean works(DynamicsProcessing fx) {
        try { return fx.hasControl() && fx.getEnabled(); } catch (Throwable t) { return false; }
    }

    private static void release(AudioEffect fx) {
        try { fx.release(); } catch (Throwable ignored) { }
    }

    /** Turns down exactly these sessions (keeping up to MAX_PAUSED_HOLD paused sessions warm while filtering). True if all active ones are down. */
    private synchronized boolean apply(Map<Integer, Integer> want) {
        long now = System.currentTimeMillis();
        failedUntil.keySet().retainAll(want.keySet());
        for (java.util.Iterator<Map.Entry<Integer, DynamicsProcessing>> it = down.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, DynamicsProcessing> e = it.next();
            int sid = e.getKey();
            Integer wantCh = want.get(sid);
            if (wantCh != null) {
                Integer curCh = downChannels.get(sid);
                if (curCh != null && curCh < wantCh) {
                    // Session grew from stereo to surround: re-attach with the larger channel count.
                    release(e.getValue());
                    downChannels.remove(sid);
                    idleSince.remove(sid);
                    it.remove();
                    continue;
                }
                idleSince.remove(sid);
            } else {
                Long idle = idleSince.get(sid);
                if (idle == null) { idle = now; idleSince.put(sid, idle); }
                if (!works(e.getValue()) || now - idle >= PAUSED_SESSION_TTL_MS) {
                    release(e.getValue());
                    downChannels.remove(sid);
                    idleSince.remove(sid);
                    it.remove();
                    Log.i(TAG, "session " + sid + " gone");
                }
            }
        }
        while (idleSince.size() > MAX_PAUSED_HOLD) {
            int oldestSid = -1;
            long oldestAt = Long.MAX_VALUE;
            for (Map.Entry<Integer, Long> ie : idleSince.entrySet()) {
                if (ie.getValue() < oldestAt) { oldestAt = ie.getValue(); oldestSid = ie.getKey(); }
            }
            if (oldestSid < 0) break;
            DynamicsProcessing fx = down.remove(oldestSid);
            if (fx != null) release(fx);
            downChannels.remove(oldestSid);
            idleSince.remove(oldestSid);
            Log.i(TAG, "session " + oldestSid + " evicted (cap)");
        }
        boolean all = true;
        for (Map.Entry<Integer, Integer> entry : want.entrySet()) {
            int s = entry.getKey();
            int ch = Math.max(2, entry.getValue());
            if (down.containsKey(s)) continue;
            Long retryAt = failedUntil.get(s);
            if (retryAt != null && now < retryAt) {
                all = false;
                continue;
            }
            DynamicsProcessing fx = null;
            try {
                fx = new DynamicsProcessing(Integer.MAX_VALUE, s, new DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, ch, false, 0, false, 0, false, 0, false)
                        .setInputGainAllChannelsTo(DOWN_DB).build());
                int status = fx.setEnabled(true);
                if (status != AudioEffect.SUCCESS || !works(fx)) throw new IllegalStateException("enable failed: " + status);
                down.put(s, fx);
                downChannels.put(s, ch);
                failedUntil.remove(s);
                Log.i(TAG, "session " + s + " (" + ch + "ch) down " + fx.getInputGainByChannelIndex(0) + " dB");
            } catch (Throwable e) {
                if (fx != null) release(fx);
                failedUntil.put(s, now + FAIL_COOLDOWN_MS);
                all = false;
                Log.w(TAG, "session " + s + " (" + ch + "ch): " + e);
            }
        }
        if (!all && !down.isEmpty()) {
            // Never hold partial -60 dB mute while answering "wait" (would cause silence deadlock).
            Log.w(TAG, "partial attach failed; restoring all sessions fail-safe");
            restoreAll();
        }
        anyDown = !down.isEmpty();
        return all;
    }

    synchronized void restoreAll() {
        for (DynamicsProcessing fx : down.values()) release(fx);
        down.clear();
        downChannels.clear();
        idleSince.clear();
        anyDown = false;
    }

    /** Audio sessions (mapped to channel count >= 2) of other apps' media players on the live outputs. */
    static Map<Integer, Integer> sessions() throws Exception {
        int self = android.os.Process.myPid();
        int filter = alivePid(cachedFilterPid) ? cachedFilterPid : (cachedFilterPid = pidOf(APP));
        int server = alivePid(cachedServerPid) ? cachedServerPid : (cachedServerPid = pidOf("audioserver"));
        // The whole report goes to a unique file per call (never cut short; if a slow call outlives the 10 s wait,
        // the next call won't share or corrupt its file).
        final File dump = new File(DUMP_DIR + "voiceonly-af-" + System.nanoTime() + ".txt");
        Process p = new ProcessBuilder("dumpsys", "media.audio_flinger").redirectErrorStream(true)
                .redirectOutput(dump).start();
        if (!p.waitFor(10, TimeUnit.SECONDS)) { p.destroyForcibly(); dump.delete(); throw new IllegalStateException("dumpsys too slow"); }
        Map<Integer, Integer> out = new HashMap<>();
        boolean live = false, inTracks = false;
        int colClient = 2, colSession = 3, colChnMask = 8, colUsg = 11;
        try (BufferedReader r = new BufferedReader(new FileReader(dump))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (line.startsWith("Output thread")) { live = true; inTracks = false; continue; }
                if (line.startsWith("- ") || line.startsWith("Input thread")) { live = false; continue; }
                if (!live) continue;
                if (line.contains("Tracks of which")) {
                    inTracks = true;
                    colClient = 2; colSession = 3; colChnMask = 8; colUsg = 11;
                    continue;
                }
                if (inTracks && line.contains("Effect Chains")) { inTracks = false; continue; }
                if (!inTracks) continue;
                if (line.contains("Client") && line.contains("Session")) {
                    String norm = line.trim()
                            .replace("Port Id", "PortId")
                            .replace("Chn mask", "ChnMask")
                            .replace("G db", "Gdb")
                            .replace("L dB", "LdB")
                            .replace("R dB", "RdB")
                            .replace("VS dB", "VSdB")
                            .replace("PortVol dB", "PortVol")
                            .replace("Main buf", "MainBuf")
                            .replace("Aux Buf", "AuxBuf");
                    String[] hdr = norm.split("\\s+");
                    int idIdx = -1, cIdx = -1, sIdx = -1, chIdx = -1, uIdx = -1;
                    for (int k = 0; k < hdr.length; k++) {
                        if ("Id".equals(hdr[k]) && idIdx < 0) idIdx = k;
                        else if ("Client".equals(hdr[k]) || hdr[k].startsWith("Client(")) cIdx = k;
                        else if ("Session".equals(hdr[k])) sIdx = k;
                        else if ("ChnMask".equals(hdr[k])) chIdx = k;
                        else if ("Usg".equals(hdr[k])) uIdx = k;
                    }
                    if (idIdx >= 0) {
                        if (cIdx > idIdx) colClient = cIdx - idIdx;
                        if (sIdx > idIdx) colSession = sIdx - idIdx;
                        if (chIdx > idIdx) colChnMask = chIdx - idIdx;
                        if (uIdx > idIdx) colUsg = uIdx - idIdx;
                    }
                    continue;
                }
                try {
                    // Android 16+ prints Client(pid/uid) as "672/   1000" (with whitespace after '/');
                    // collapse "pid / uid" into one token so every subsequent column index stays aligned.
                    String[] f = line.trim().replaceAll("(\\d+)\\s*/\\s*(\\d+)", "$1/$2").split("\\s+");
                    int i = 0;
                    while (i < f.length && !f[i].matches("\\d+")) i++; // skip all leading non-numeric type tokens
                    int need = Math.max(Math.max(colClient, colSession), Math.max(colChnMask, colUsg));
                    if (i >= f.length || f.length <= i + need) continue;
                    String clientTok = f[i + colClient];
                    int slash = clientTok.indexOf('/');
                    if (slash > 0) clientTok = clientTok.substring(0, slash);
                    int client = Integer.parseInt(clientTok);
                    int session = Integer.parseInt(f[i + colSession]);
                    String usage = f[i + colUsg].toLowerCase(java.util.Locale.US);
                    if (usage.startsWith("0x")) usage = usage.substring(2);
                    while (usage.length() > 1 && usage.charAt(0) == '0') usage = usage.substring(1);
                    if (client == self || client == filter || client == server || session <= 0 || !USAGES.contains(usage)) continue;
                    int channels = 2;
                    String cm = f[i + colChnMask].toLowerCase(java.util.Locale.US);
                    if (cm.startsWith("0x")) cm = cm.substring(2);
                    try {
                        int bits = Integer.bitCount((int) Long.parseLong(cm, 16));
                        if (bits > channels) channels = Math.min(bits, 8);
                    } catch (NumberFormatException ignored) { }
                    Integer prev = out.get(session);
                    if (prev == null || channels > prev) out.put(session, channels);
                } catch (RuntimeException odd) { /* a line laid out differently: not a track row */ }
            }
        } finally {
            dump.delete();
        }
        return out;
    }

    private static boolean alivePid(int pid) {
        return pid > 0 && new File("/proc/" + pid).isDirectory();
    }

    static int pidOf(String name) {
        try {
            Process p = new ProcessBuilder("pidof", name).start();
            String s = new BufferedReader(new InputStreamReader(p.getInputStream())).readLine();
            p.waitFor();
            return s == null ? -1 : Integer.parseInt(s.trim().split("\\s+")[0]);
        } catch (Exception e) { return -1; }
    }
}
