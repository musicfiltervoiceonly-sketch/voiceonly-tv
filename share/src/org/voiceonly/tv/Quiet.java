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
        HandlerThread cb = new HandlerThread("players");
        cb.start();
        AudioManager am = (AudioManager) Class.forName("android.media.AudioManager")
                .getConstructor(android.content.Context.class).newInstance(new ShellContext());
        am.registerAudioPlaybackCallback(new AudioManager.AudioPlaybackCallback() {
            @Override public void onPlaybackConfigChanged(java.util.List<android.media.AudioPlaybackConfiguration> c) {
                dirty = true;
                synchronized (wake) { wake.notifyAll(); }
            }
        }, new Handler(cb.getLooper()));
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
        while (true) {
            synchronized (wake) {
                boolean filteringNow = System.currentTimeMillis() - lastFiltering < 1000;
                if (!filteringNow) {
                    if (down.isEmpty()) wake.wait(200);
                } else if (!dirty && applied) {
                    wake.wait(50);
                }
            }
            long now = System.currentTimeMillis();
            boolean filtering = now - lastFiltering < 1000;
            if (!filtering) {
                if (!down.isEmpty()) { Log.i(TAG, "filter not filtering; sound back"); restoreAll(); }
                applied = false;
                dirty = false;
            } else {
                if (now - lastCheck > 1000) { lastCheck = now; if (!healthy()) dirty = true; }
                if (!applied || dirty || now - lastScan > 15000) {
                    dirty = false;
                    lastScan = now;
                    try {
                        applied = apply(sessions());
                    } catch (Throwable t) {
                        applied = false;
                        dirty = true;   // try again next time round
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
        } catch (Exception e) { reply = null; }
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
                idleSince.remove(e.getKey());
                it.remove();
                ok = false;
            }
        }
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
    private synchronized boolean apply(Set<Integer> want) {
        long now = System.currentTimeMillis();
        for (java.util.Iterator<Map.Entry<Integer, DynamicsProcessing>> it = down.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, DynamicsProcessing> e = it.next();
            int sid = e.getKey();
            if (want.contains(sid)) {
                idleSince.remove(sid);
            } else {
                Long idle = idleSince.get(sid);
                if (idle == null) { idle = now; idleSince.put(sid, idle); }
                if (!works(e.getValue()) || now - idle >= PAUSED_SESSION_TTL_MS) {
                    release(e.getValue());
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
            idleSince.remove(oldestSid);
            Log.i(TAG, "session " + oldestSid + " evicted (cap)");
        }
        boolean all = true;
        for (int s : want) {
            if (down.containsKey(s)) continue;
            DynamicsProcessing fx = null;
            try {
                fx = new DynamicsProcessing(Integer.MAX_VALUE, s, new DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, false, 0, false, 0, false, 0, false)
                        .setInputGainAllChannelsTo(DOWN_DB).build());
                int status = fx.setEnabled(true);
                if (status != AudioEffect.SUCCESS || !works(fx)) throw new IllegalStateException("enable failed: " + status);
                down.put(s, fx);
                Log.i(TAG, "session " + s + " down " + fx.getInputGainByChannelIndex(0) + " dB");
            } catch (Exception e) {
                if (fx != null) release(fx);
                all = false;
                Log.w(TAG, "session " + s + ": " + e);
            }
        }
        return all;
    }

    synchronized void restoreAll() {
        for (DynamicsProcessing fx : down.values()) release(fx);
        down.clear();
        idleSince.clear();
    }

    /** Audio sessions of other apps' media players on the live outputs, from AudioFlinger's own list. */
    static Set<Integer> sessions() throws Exception {
        int self = android.os.Process.myPid();
        int filter = alivePid(cachedFilterPid) ? cachedFilterPid : (cachedFilterPid = pidOf(APP));
        int server = alivePid(cachedServerPid) ? cachedServerPid : (cachedServerPid = pidOf("audioserver"));
        // The whole report goes to a unique file per call (never cut short; if a slow call outlives the 10 s wait,
        // the next call won't share or corrupt its file).
        final File dump = new File(DUMP_DIR + "voiceonly-af-" + System.nanoTime() + ".txt");
        Process p = new ProcessBuilder("dumpsys", "media.audio_flinger").redirectErrorStream(true)
                .redirectOutput(dump).start();
        if (!p.waitFor(10, TimeUnit.SECONDS)) { p.destroyForcibly(); dump.delete(); throw new IllegalStateException("dumpsys too slow"); }
        Set<Integer> out = new HashSet<>();
        boolean live = false, inTracks = false;
        try (BufferedReader r = new BufferedReader(new FileReader(dump))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (line.startsWith("Output thread")) { live = true; inTracks = false; continue; }
                if (line.startsWith("- ") || line.startsWith("Input thread")) { live = false; continue; }
                if (!live) continue;
                if (line.contains("Tracks of which")) { inTracks = true; continue; }
                if (inTracks && line.contains("Effect Chains")) { inTracks = false; continue; }
                if (!inTracks) continue;
                try {
                    String[] f = line.trim().split("\\s+");
                    int i = f.length > 0 && !f[0].matches("\\d+") ? 1 : 0;   // fast/static tracks start with a type letter
                    if (f.length < i + 13 || !f[i].matches("\\d+")) continue;
                    int client = Integer.parseInt(f[i + 2]), session = Integer.parseInt(f[i + 3]);
                    String usage = f[i + 11];
                    if (client == self || client == filter || client == server || session <= 0 || !USAGES.contains(usage)) continue;
                    out.add(session);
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
