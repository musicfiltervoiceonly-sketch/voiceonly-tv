package org.voiceonly.tv;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.util.Log;

/**
 * Keeps the audio filter and its local Quiet helper in sync with the user's on/off switch,
 * using the TV's own loopback debug service (127.0.0.1:5555) that the user explicitly authorized once.
 *
 * Shell rights are used strictly for audio filtering:
 *  1. Granting RECORD_AUDIO and PROJECT_MEDIA audio-capture permission once (audio only, zero screen recording).
 *  2. Running this APK's own Quiet audio attenuator (voiceonly-quiet) so original music is muted -60 dB while voices play.
 *  3. Optional user-enabled Low-RAM Guard (pure am kill-all / trim-memory, off by default).
 */
final class Keeper {
    static final String TAG = "VoiceOnly";
    static final String HELPER = "voiceonly-quiet";
    private static final String PREFS = "switch";
    private static final String TMP_DIR = "/data/local/tmp";

    /** What the main screen shows. */
    static volatile String status = "";
    /** True once the last local ADB handshake succeeded. */
    static volatile boolean adbReady;
    /** True while MainActivity or SetupGuideActivity is actively resumed on screen. */
    private static volatile boolean uiForeground;
    /** Consecutive interactive pairing denials/timeouts (triggers OFF/ON USB Debugging recovery hint at >= 2). */
    private static volatile int deniedStreak;
    /** Strict atomic serialization so background checks can never race an interactive pairing wait. */
    private static final java.util.concurrent.atomic.AtomicBoolean BUSY = new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final Object ENSURE_LOCK = new Object();
    private static boolean pendingEnsure;
    private static boolean pendingFromUser;
    private static boolean pendingForceRestart;
    private static final java.util.List<Runnable> pendingCallbacks = new java.util.ArrayList<>();
    private static volatile boolean uninstalling;
    private static volatile long cachedTotalRamMb = -1L;
    private static volatile Runnable uiListener;

    static void setUiListener(Runnable r) { uiListener = r; }
    static void clearUiListener(Runnable r) { if (uiListener == r) uiListener = null; }
    static void notifyUi() {
        Runnable r = uiListener;
        if (r != null) try { r.run(); } catch (Throwable ignored) { }
    }

    static void setUiForeground(boolean fg) { uiForeground = fg; }

    static boolean isAdbAuthorized(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("adb_authorized", false);
    }

    private static void setAdbAuthorized(Context c, boolean ok) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("adb_authorized", ok).apply();
    }

    static boolean isOn(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false);
    }

    /** Reads total physical RAM in MB from /proc/meminfo once per process (0 if unreadable). */
    static long totalRamMb() {
        long cached = cachedTotalRamMb;
        if (cached >= 0) return cached;
        long parsed = 0;
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/meminfo"))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (line.startsWith("MemTotal:")) {
                    String[] p = line.trim().split("\\s+");
                    if (p.length >= 2) {
                        parsed = Long.parseLong(p[1]) / 1024L;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) { }
        if (parsed > 0) cachedTotalRamMb = parsed;
        return parsed;
    }

    static boolean isLowRamTv() {
        long tot = totalRamMb();
        return tot > 0 && tot <= 2600;
    }

    /** Optional Low-RAM Guard: strictly OFF by default until the user enables it in Settings. */
    static boolean isLowRamGuardEnabled(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("lowram_guard", false);
    }

    static void setLowRamGuardEnabled(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("lowram_guard", on).commit();
    }

    static void set(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).commit();
        if (!on) c.stopService(new Intent(c, FilterService.class));
        notifyUi();
    }

    /**
     * Brings filter and helper in line with the switch, in the background. {@code fromUser}: the user is
     * looking at our screen, so wait up to a minute for "Allow debugging?" and start the filter at once.
     */
    static void ensure(Context context, boolean fromUser, Runnable done) {
        ensure(context, fromUser, false, done);
    }

    static void ensure(Context context, boolean fromUser, boolean forceRestart, Runnable done) {
        if (uninstalling) {
            if (done != null) done.run();
            return;
        }
        synchronized (ENSURE_LOCK) {
            if (!BUSY.compareAndSet(false, true)) {
                pendingEnsure = true;
                pendingFromUser |= fromUser;
                pendingForceRestart |= forceRestart;
                if (done != null) pendingCallbacks.add(done);
                return;
            }
        }
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean curFromUser = fromUser;
            boolean curForceRestart = forceRestart;
            java.util.List<Runnable> curDone = new java.util.ArrayList<>();
            if (done != null) curDone.add(done);
            while (true) {
                try {
                    if (!uninstalling) check(app, curFromUser, curForceRestart);
                } catch (java.net.ConnectException e) {
                    adbReady = false;
                    deniedStreak = 0;
                    status = "Can't reach the TV's debug service. Turn on Developer options → USB debugging"
                            + " (on Android 11–14+: Wireless debugging), then press Set up.";
                    Log.w(TAG, "adb: " + e);
                } catch (Throwable t) {
                    adbReady = false;
                    status = "Set-up failed: " + t.getMessage();
                    Log.w(TAG, "check failed", t);
                }
                for (Runnable r : curDone) {
                    try { r.run(); } catch (Throwable ignored) { }
                }
                notifyUi();
                curDone.clear();
                synchronized (ENSURE_LOCK) {
                    if (pendingEnsure && !uninstalling) {
                        curFromUser = pendingFromUser;
                        curForceRestart = pendingForceRestart;
                        curDone.addAll(pendingCallbacks);
                        pendingCallbacks.clear();
                        pendingEnsure = false;
                        pendingFromUser = false;
                        pendingForceRestart = false;
                        continue;
                    }
                    curDone.addAll(pendingCallbacks);
                    pendingCallbacks.clear();
                    pendingEnsure = false;
                    pendingFromUser = false;
                    pendingForceRestart = false;
                    BUSY.set(false);
                    ENSURE_LOCK.notifyAll();
                    break;
                }
            }
            for (Runnable r : curDone) {
                try { r.run(); } catch (Throwable ignored) { }
            }
        }, "keeper").start();
    }

    private static void check(Context app, boolean fromUser, boolean forceRestart) throws Exception {
        android.content.SharedPreferences switchPrefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean bootRecovery = switchPrefs.getBoolean("boot_recovery", false);
        if (bootRecovery) switchPrefs.edit().putBoolean("boot_recovery", false).apply();

        final boolean on = isOn(app);
        final String pkg = app.getPackageName();
        if (on && SelfCheck.isHardwareBlocked(app)) {
            status = "HARDWARE_BLOCKED";
            return;
        }
        if (!on && !FilterService.active) {
            status = "Off";
        }
        android.os.PowerManager pm = app.getSystemService(android.os.PowerManager.class);
        boolean interactive = pm == null || pm.isInteractive();
        boolean allowPrompt = fromUser && interactive && uiForeground;
        if (!fromUser && !isAdbAuthorized(app) && !on) {
            Log.i(TAG, "skipping background ADB check (not yet authorized)");
            return;
        }
        Log.i(TAG, "check: on=" + on + " fromUser=" + fromUser + " forceRestart=" + forceRestart + " boot=" + bootRecovery + " allowPrompt=" + allowPrompt);
        try (AdbClient a = AdbConnector.open(app, bootRecovery)) {
            Log.i(TAG, "connected to the debug service");
            if (allowPrompt) {
                status = "Waiting for you to allow debugging on the TV (tick \"Always allow\")…";
                notifyUi();
            }
            long t0 = android.os.SystemClock.elapsedRealtime();
            if (!a.handshake(allowPrompt ? 60_000 : 5_000, allowPrompt)) {
                long elapsed = android.os.SystemClock.elapsedRealtime() - t0;
                adbReady = false;
                Log.i(TAG, "handshake not accepted (allowPrompt=" + allowPrompt + ", elapsed=" + elapsed + "ms)");
                if (allowPrompt) {
                    deniedStreak++;
                    status = (deniedStreak >= 2 || elapsed >= 55_000)
                            ? "STUCK_ADB_PROMPT"
                            : "Debugging wasn't allowed. Press Set up and choose Allow (tick \"Always allow\").";
                } else if (!isAdbAuthorized(app) && !"STUCK_ADB_PROMPT".equals(status)) {
                    status = "Debugging wasn't allowed. Press Set up and choose Allow (tick \"Always allow\").";
                }
                return;
            }
            deniedStreak = 0;
            adbReady = true;
            setAdbAuthorized(app, true);
            Log.i(TAG, "shell ok" + (a.isTls() ? " (Route B TLS)" : " (Route A)"));
            if (a.isTls() && !AdbConnector.hasWriteSecureSettings(app)) {
                android.content.SharedPreferences sp = app.getSharedPreferences("voiceonly", Context.MODE_PRIVATE);
                if (!sp.contains("prev_adb_conn_time")) {
                    String prev = a.run("settings get global adb_allowed_connection_time").trim();
                    sp.edit().putString("prev_adb_conn_time",
                            (prev.isEmpty() || "null".equals(prev)) ? "__unset__" : prev).apply();
                }
                a.run("pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS; settings put global adb_allowed_connection_time 0");
                Log.i(TAG, "granted WRITE_SECURE_SETTINGS + adb_allowed_connection_time=0 for Route B boot recovery");
            }
            ensureLowRamGuard(app, a);
            String pid = a.run("pidof " + HELPER).trim();
            if (!pid.matches("[0-9\\s]+")) pid = "";
            if (!isOn(app) || uninstalling) {
                if (!pid.isEmpty()) a.run("kill " + pid);
                status = "Off";
                return;
            }
            Log.i(TAG, "helper pid: '" + pid + "'");
            if (!FilterService.active || fromUser) {
                a.run("pm grant " + pkg + " android.permission.RECORD_AUDIO; appops set " + pkg + " PROJECT_MEDIA allow; appops set " + pkg + " APP_AUTO_START allow 2>/dev/null || true; dumpsys deviceidle whitelist +" + pkg + " 2>/dev/null || true");
                Log.i(TAG, "granted");
            }
            String key = LinkAuth.hex(LinkAuth.load(app));
            String apk = app.getApplicationInfo().sourceDir;
            String id = LinkAuth.mac(LinkAuth.fromHex(key), "id").substring(0, 16) + ":" + apk;
            String tag = "VOICEONLY_ID=" + id;
            if (!pid.isEmpty()) {
                String first = pid.split("\\s+")[0];
                if (!a.run("tr '\\0' '\\n' < /proc/" + first + "/environ").contains(tag)) {
                    Log.i(TAG, "replacing an old helper");
                    a.run("kill " + pid);
                    pid = "";
                }
            }
            if (!isOn(app) || uninstalling) {
                if (!pid.isEmpty()) a.run("kill " + pid);
                status = "Off";
                return;
            }
            if (pid.isEmpty()) {
                Log.i(TAG, "starting helper");
                String started = a.run("umask 077; VOICEONLY_ID='" + id.replace("'", "'\\''") + "' CLASSPATH='" + apk.replace("'", "'\\''") + "' setsid nohup app_process / --nice-name=" + HELPER + " " + pkg
                        + ".Quiet " + pkg + " " + Filter.LINK_PORT + " " + key + " > " + TMP_DIR + "/" + HELPER
                        + ".log 2>&1 < /dev/null & sleep 2; pidof " + HELPER).trim();
                if (started.isEmpty()) {
                    status = "The helper didn't start: " + a.run("tail -n 3 " + TMP_DIR + "/" + HELPER + ".log").trim();
                    return;
                }
                Log.i(TAG, "helper started");
            }
            if (!isOn(app) || uninstalling) { status = "Off"; return; }
            if (FilterService.active) { status = "On"; return; }
            if (!fromUser && !forceRestart && ((android.media.AudioManager) app.getSystemService(Context.AUDIO_SERVICE)).isMusicActive()) {
                String top = a.run("umask 077; f=" + TMP_DIR + "/voiceonly-act-$$.txt; dumpsys activity activities > $f 2>/dev/null; grep -E 'topResumedActivity|mResumedActivity|ResumedActivity:' $f; rm -f $f");
                String home = homePackage(app);
                if (!(home != null && top.contains(" " + home + "/")) && !top.contains(" " + pkg + "/")) {
                    status = "Starts when nothing is playing";
                    return;
                }
            }
            if (!isOn(app) || uninstalling) { status = "Off"; return; }
            status = "Starting…";
            a.run("am start -n " + pkg + "/.StartActivity");
        }
    }

    /** Starts or stops the strictly opt-in Low-RAM Guard script (assets/lowram.sh). */
    private static void ensureLowRamGuard(Context app, AdbClient a) {
        final String file = "voiceonly-lowram.sh";
        final String pidFile = TMP_DIR + "/.voiceonly-lowram.pid";
        final String verFile = TMP_DIR + "/.voiceonly-lowram.ver";
        if (!isLowRamGuardEnabled(app)) {
            try {
                String pid = a.run("p=$(cat " + pidFile + " 2>/dev/null); [ -n \"$p\" ] && tr '\\0' ' ' < /proc/$p/cmdline 2>/dev/null | grep -q " + file + " && echo $p").trim();
                StringBuilder offCmd = new StringBuilder();
                if (!pid.isEmpty()) offCmd.append("kill ").append(pid).append(" 2>/dev/null; ");
                offCmd.append("rm -f ").append(pidFile).append(" ").append(TMP_DIR).append("/").append(file).append(" ").append(verFile);
                a.run(offCmd.toString());
            } catch (Throwable ignored) { }
            return;
        }
        try {
            byte[] script;
            try (java.io.InputStream in = app.getAssets().open("lowram.sh");
                 java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream()) {
                byte[] b = new byte[4096];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                script = o.toByteArray();
            }
            String ver = Integer.toHexString(java.util.Arrays.hashCode(script));
            String have = a.run("cat " + verFile + " 2>/dev/null").trim();
            String pid = a.run("p=$(cat " + pidFile + " 2>/dev/null); [ -n \"$p\" ] && tr '\\0' ' ' < /proc/$p/cmdline 2>/dev/null | grep -q " + file + " && echo $p").trim();
            if (!pid.isEmpty() && ver.equals(have)) return;
            String b64 = android.util.Base64.encodeToString(script, android.util.Base64.NO_WRAP);
            a.run("echo '" + b64 + "' | base64 -d > " + TMP_DIR + "/" + file + " && echo " + ver + " > " + verFile);
            a.run("setsid nohup sh " + TMP_DIR + "/" + file + " > /dev/null 2>&1 < /dev/null & sleep 1");
        } catch (Throwable t) {
            Log.w(TAG, "lowram guard: " + t);
        }
    }

    /**
     * Stops the filter, terminates local audio helper & optional low-RAM guard, and removes all
     * temporary files created by Voice Only before opening Android's native uninstall dialog.
     */
    static void prepareCleanUninstall(Context context, Runnable done) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            uninstalling = true;
            try {
                set(app, false);
                setLowRamGuardEnabled(app, false);
                KeeperJob.cancelAll(app);
                app.stopService(new Intent(app, FilterService.class));
                try {
                    java.io.File apk = UpdateFileProvider.apkFile(app);
                    apk.delete();
                    if (apk.getParentFile() != null) new java.io.File(apk.getParentFile(), "update.apk.part").delete();
                } catch (Throwable ignored) { }
                synchronized (ENSURE_LOCK) {
                    long waitUntil = System.currentTimeMillis() + 3_000L;
                    while (BUSY.get()) {
                        long rem = waitUntil - System.currentTimeMillis();
                        if (rem <= 0) break;
                        try { ENSURE_LOCK.wait(rem); } catch (InterruptedException ignored) { break; }
                    }
                }
                try (AdbClient a = AdbConnector.open(app, false)) {
                    if (a.handshake(4_000, false)) {
                        String pkg = app.getPackageName();
                        StringBuilder cmd = new StringBuilder();
                        cmd.append("p=$(pidof ").append(HELPER).append(" 2>/dev/null); [ -n \"$p\" ] && kill $p 2>/dev/null; ");
                        cmd.append("lp=$(cat ").append(TMP_DIR).append("/.voiceonly-lowram.pid 2>/dev/null); ");
                        cmd.append("[ -n \"$lp\" ] && tr '\\0' ' ' < /proc/$lp/cmdline 2>/dev/null | grep -q voiceonly-lowram.sh && kill $lp 2>/dev/null; ");
                        cmd.append("for q in $(ps -A -o PID,ARGS 2>/dev/null | grep -E '(^|/)sh /data/local/tmp/voiceonly-lowram\\.sh' | sed 's/^ *//' | cut -d' ' -f1); do kill $q 2>/dev/null; done; ");
                        cmd.append("appops set ").append(pkg).append(" PROJECT_MEDIA default 2>/dev/null; ");
                        cmd.append("appops set ").append(pkg).append(" APP_AUTO_START default 2>/dev/null; ");
                        cmd.append("dumpsys deviceidle whitelist -").append(pkg).append(" 2>/dev/null; ");
                        android.content.SharedPreferences sp = app.getSharedPreferences("voiceonly", Context.MODE_PRIVATE);
                        boolean restoreAdbConnTime = sp.contains("prev_adb_conn_time");
                        if (restoreAdbConnTime) {
                            String prev = sp.getString("prev_adb_conn_time", "__unset__");
                            if ("__unset__".equals(prev)) {
                                cmd.append("settings delete global adb_allowed_connection_time 2>/dev/null; ");
                            } else if (prev != null && prev.matches("[0-9]+")) {
                                cmd.append("settings put global adb_allowed_connection_time ").append(prev).append(" 2>/dev/null; ");
                            }
                        }
                        cmd.append("rm -f ").append(TMP_DIR).append("/voiceonly-* ").append(TMP_DIR).append("/.voiceonly-*");
                        a.run(cmd.toString());
                        if (restoreAdbConnTime) sp.edit().remove("prev_adb_conn_time").apply();
                        Log.i(TAG, "clean uninstall preparation complete");
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "clean uninstall adb step skipped: " + t);
                }
            } finally {
                uninstalling = false;
                if (done != null) done.run();
            }
        }, "uninstall-prep").start();
    }

    static String homePackage(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        return r == null || r.activityInfo == null ? null : r.activityInfo.packageName;
    }

    private Keeper() {
    }
}
