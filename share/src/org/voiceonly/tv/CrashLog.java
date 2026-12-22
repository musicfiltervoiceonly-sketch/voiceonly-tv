package org.voiceonly.tv;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Log;

import java.util.List;

/**
 * 100% local, offline-only crash & abnormal-exit recorder.
 * Never touches the network: stores the last uncaught Java exception summary in SharedPreferences,
 * and on Android 11+ (API 30+) reads Android's built-in ApplicationExitInfo once per launch so
 * native crashes (SIGSEGV/SIGILL), LMKD kills, and OEM force-stops also appear cleanly on screen.
 */
final class CrashLog {
    private static final String PREFS = "voiceonly";
    private static final String KEY_CRASH = "last_java_crash";
    private static final String KEY_CRASH_VER = "last_java_crash_ver";
    private static final String KEY_CRASH_CODE = "last_java_crash_code";
    private static final String KEY_CRASH_TOKEN = "last_java_crash_token";
    private static final String KEY_DISMISSED_EXIT_TS = "dismissed_exit_ts";

    static final class Structured {
        final String code;
        final String token;
        final String summary;
        Structured(String code, String token, String summary) {
            this.code = code == null ? "" : code;
            this.token = token == null ? "" : token;
            this.summary = summary == null ? "" : summary;
        }
    }

    private static volatile boolean installed;
    private static volatile String cachedOsExit = "";
    private static volatile String cachedOsCode = "";
    private static volatile String cachedOsToken = "";
    private static volatile long cachedOsExitTs = 0L;

    static void install(Context context) {
        if (installed) return;
        synchronized (CrashLog.class) {
            if (installed) return;
            final Context app = context.getApplicationContext();
            final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
                try {
                    String summary = format(throwable) + " [" + deviceTag() + "]";
                    String token = shortThrowableToken(throwable);
                    app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putString(KEY_CRASH, summary)
                            .putString(KEY_CRASH_CODE, ErrorCode.MF_501)
                            .putString(KEY_CRASH_TOKEN, token)
                            .putLong(KEY_CRASH_VER, Updater.currentVersionCode(app))
                            .commit();
                    Log.e(FilterService.TAG, "Recorded uncaught crash: " + summary, throwable);
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(thread, throwable);
            });
            installed = true;
            if (Build.VERSION.SDK_INT >= 30) {
                Thread t = new Thread(() -> loadOsExitOnce(app), "exit-info");
                t.setDaemon(true);
                t.start();
            }
        }
    }

    /** Records a caught fatal startup error locally so the user can see the exact cause on screen. */
    static void recordHandled(Context context, Throwable t) {
        if (context == null || t == null) return;
        try {
            Context app = context.getApplicationContext();
            String summary = format(t) + " [" + deviceTag() + "]";
            String token = shortThrowableToken(t);
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_CRASH, summary)
                    .putString(KEY_CRASH_CODE, ErrorCode.MF_501)
                    .putString(KEY_CRASH_TOKEN, token)
                    .putLong(KEY_CRASH_VER, Updater.currentVersionCode(app))
                    .apply();
        } catch (Throwable ignored) { }
    }

    /** Records an isolated :bench Java/JNI failure (e.g. UnsatisfiedLinkError / OrtException) under MF-401. */
    static void recordBenchError(Context context, String err) {
        if (context == null || err == null || err.isEmpty()) return;
        try {
            Context app = context.getApplicationContext();
            String clean = err.replace('\n', ' ').trim();
            if (clean.length() > 110) clean = clean.substring(0, 110) + "…";
            String cls = clean.contains(":") ? clean.substring(0, clean.indexOf(':')).trim() : clean;
            if (cls.endsWith("Exception")) cls = cls.substring(0, cls.length() - "Exception".length());
            else if (cls.endsWith("Error")) cls = cls.substring(0, cls.length() - "Error".length());
            String token = ErrorCode.safeToken(cls, 14);
            if (token.isEmpty()) token = "bench";
            String summary = ErrorCode.MF_401 + " · " + clean + " [" + deviceTag() + "]";
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_CRASH, summary)
                    .putString(KEY_CRASH_CODE, ErrorCode.MF_401)
                    .putString(KEY_CRASH_TOKEN, token)
                    .putLong(KEY_CRASH_VER, Updater.currentVersionCode(app))
                    .apply();
            Keeper.notifyUi();
        } catch (Throwable ignored) { }
    }

    private static void loadOsExitOnce(Context app) {
        try {
            if (Build.VERSION.SDK_INT < 30) return;
            SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long dismissedTs = sp.getLong(KEY_DISMISSED_EXIT_TS, 0L);
            long minTs = Math.max(dismissedTs, appLastUpdateTime(app));
            Api30ExitInfo.Found found = Api30ExitInfo.findLastAbnormalMainExit(app, minTs);
            if (found != null) {
                cachedOsExitTs = found.timestamp;
                cachedOsCode = found.code;
                cachedOsToken = found.token;
                cachedOsExit = found.summary;
                Log.w(FilterService.TAG, "Previous abnormal OS exit: " + found.summary);
                Keeper.notifyUi();
            }
        } catch (Throwable ignored) { }
    }

    private static long appLastUpdateTime(Context app) {
        try {
            PackageInfo pi = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            return pi != null ? pi.lastUpdateTime : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    static String lastCrash(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.getLong(KEY_CRASH_VER, -1L) != Updater.currentVersionCode(c)) return "";
        String s = sp.getString(KEY_CRASH, "");
        return s == null ? "" : s;
    }

    /** Returns the most specific local error report: Java crash if saved, else previous abnormal OS exit (API 30+). */
    static String lastReport(Context c) {
        String java = lastCrash(c);
        if (!java.isEmpty()) return java;
        String os = cachedOsExit;
        if (os != null && !os.isEmpty()) {
            long dismissed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DISMISSED_EXIT_TS, 0L);
            if (cachedOsExitTs > dismissed) return os;
        }
        return "";
    }

    /** Clears previous error notices once the filter connects cleanly and works normally. */
    static void markHealthy(Context c) {
        if (lastReport(c).isEmpty()) return;
        clear(c);
    }

    /** Returns structured code + safe token + summary for ErrorCode / QR report, or null if none. */
    static Structured lastStructured(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.getLong(KEY_CRASH_VER, -1L) == Updater.currentVersionCode(c)) {
            String summary = sp.getString(KEY_CRASH, "");
            if (summary != null && !summary.isEmpty()) {
                String code = sp.getString(KEY_CRASH_CODE, ErrorCode.MF_501);
                String tok = sp.getString(KEY_CRASH_TOKEN, "java");
                return new Structured(code, tok, summary);
            }
        }
        String os = cachedOsExit;
        if (os != null && !os.isEmpty()) {
            long dismissed = sp.getLong(KEY_DISMISSED_EXIT_TS, 0L);
            if (cachedOsExitTs > dismissed) {
                return new Structured(cachedOsCode, cachedOsToken, os);
            }
        }
        return null;
    }

    static void clear(Context c) {
        SharedPreferences.Editor ed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_CRASH)
                .remove(KEY_CRASH_CODE)
                .remove(KEY_CRASH_TOKEN)
                .remove(KEY_CRASH_VER);
        long ts = Math.max(cachedOsExitTs, System.currentTimeMillis());
        ed.putLong(KEY_DISMISSED_EXIT_TS, ts).apply();
        cachedOsExit = "";
        cachedOsCode = "";
        cachedOsToken = "";
    }

    private static String shortThrowableToken(Throwable t) {
        if (t == null) return "err";
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String name = root.getClass().getSimpleName();
        if (name.endsWith("Exception")) name = name.substring(0, name.length() - "Exception".length());
        else if (name.endsWith("Error")) name = name.substring(0, name.length() - "Error".length());
        String clean = ErrorCode.safeToken(name, 14);
        return clean.isEmpty() ? "err" : clean;
    }

    static String deviceTag() {
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0] : "unknown";
        String mfr = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String mdl = Build.MODEL == null ? "" : Build.MODEL.trim();
        String dev = (mfr.isEmpty() || mdl.toLowerCase(java.util.Locale.US).startsWith(mfr.toLowerCase(java.util.Locale.US)))
                ? mdl : (mfr + " " + mdl);
        return dev + " · API " + Build.VERSION.SDK_INT + " · " + abi;
    }

    private static String format(Throwable t) {
        if (t == null) return "Unknown error";
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        StringBuilder sb = new StringBuilder();
        sb.append(root.getClass().getSimpleName());
        if (root.getMessage() != null && !root.getMessage().isEmpty()) {
            String msg = root.getMessage().replace('\n', ' ').trim();
            if (msg.length() > 96) msg = msg.substring(0, 96) + "…";
            sb.append(": ").append(msg);
        }
        StackTraceElement[] st = root.getStackTrace();
        if (st != null) {
            for (StackTraceElement e : st) {
                if (e.getClassName().startsWith("org.voiceonly.tv.")) {
                    sb.append(" @ ").append(e.getFileName()).append(':').append(e.getLineNumber());
                    break;
                }
            }
        }
        return sb.toString();
    }

    /** Isolated API 30+ helper so Android 10 (API 29) ART never loads ApplicationExitInfo references. */
    private static final class Api30ExitInfo {
        static final class Found {
            final long timestamp;
            final String code;
            final String token;
            final String summary;
            Found(long timestamp, String code, String token, String summary) {
                this.timestamp = timestamp;
                this.code = code;
                this.token = token;
                this.summary = summary;
            }
        }

        static Found findLastAbnormalMainExit(Context app, long minTs) {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return null;
            String mainProc = app.getPackageName();
            List<ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(mainProc, 0, 10);
            if (list == null) return null;
            for (ApplicationExitInfo info : list) {
                if (info == null) continue;
                // Strictly ignore :bench (which intentionally calls killProcess when done) and older exits.
                if (!mainProc.equals(info.getProcessName())) continue;
                if (info.getTimestamp() <= minTs) return null;
                int reason = info.getReason();
                int status = info.getStatus();
                String label = abnormalLabel(reason, status, info.getImportance());
                if (label == null) {
                    // Most recent main-process exit was normal (e.g. user closed / updated): don't surface older ones.
                    return null;
                }
                String code = codeForReason(reason, status);
                String token = tokenForReason(reason, status);
                String desc = info.getDescription();
                StringBuilder sb = new StringBuilder(code).append(" · OS exit: ").append(label);
                if (desc != null) {
                    String clean = desc.replace('\n', ' ').trim();
                    if (!clean.isEmpty()) {
                        if (clean.length() > 80) clean = clean.substring(0, 80) + "…";
                        sb.append(" — ").append(clean);
                    }
                }
                sb.append(" [").append(deviceTag()).append(']');
                return new Found(info.getTimestamp(), code, token, sb.toString());
            }
            return null;
        }

        private static String codeForReason(int reason, int status) {
            switch (reason) {
                case ApplicationExitInfo.REASON_CRASH_NATIVE:
                    return ErrorCode.MF_502;
                case ApplicationExitInfo.REASON_SIGNALED:
                    return (status == 4 || status == 6 || status == 7 || status == 8 || status == 11 || status == 31)
                            ? ErrorCode.MF_502 : ErrorCode.MF_504;
                case ApplicationExitInfo.REASON_LOW_MEMORY:
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                    return ErrorCode.MF_503;
                case ApplicationExitInfo.REASON_OTHER:
                case ApplicationExitInfo.REASON_ANR:
                    return ErrorCode.MF_504;
                default:
                    return ErrorCode.MF_501;
            }
        }

        private static String tokenForReason(int reason, int status) {
            switch (reason) {
                case ApplicationExitInfo.REASON_CRASH_NATIVE:
                case ApplicationExitInfo.REASON_SIGNALED:
                    return signalName(status);
                case ApplicationExitInfo.REASON_LOW_MEMORY:
                    return "lmkd";
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                    return "reslimit";
                case ApplicationExitInfo.REASON_ANR:
                    return "anr";
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                    return "init";
                case ApplicationExitInfo.REASON_OTHER:
                    return "syskill";
                default:
                    return "crash";
            }
        }

        private static String abnormalLabel(int reason, int status, int importance) {
            boolean wasActive = importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE;
            switch (reason) {
                case ApplicationExitInfo.REASON_CRASH:
                    return "Java crash";
                case ApplicationExitInfo.REASON_CRASH_NATIVE:
                    return "Native crash (" + signalName(status) + ")";
                case ApplicationExitInfo.REASON_SIGNALED:
                    // Ignore normal SIGTERM (15) and idle cached kills; report unexpected SIGKILL/crash signals while active.
                    if (!wasActive || status == 15) return null;
                    return (status == 9 ? "Killed by TV/system (" : "Signaled (") + signalName(status) + ")";
                case ApplicationExitInfo.REASON_ANR:
                    return "ANR";
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                    return "Init failure";
                case ApplicationExitInfo.REASON_LOW_MEMORY:
                    // Only report LMKD kills when the app/filter was foreground or actively visible (ignore idle cached reclaims).
                    return wasActive ? "Low memory kill (LMKD)" : null;
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                    return wasActive ? "Resource limit kill" : null;
                case ApplicationExitInfo.REASON_OTHER:
                    // Ignore routine cached/empty process cleanup; report only kills while visible or running foreground service.
                    return wasActive ? "Killed by TV/system" : null;
                default:
                    // Ignore EXIT_SELF, USER_REQUESTED, USER_STOPPED, PACKAGE_UPDATED, PACKAGE_STATE_CHANGE, etc.
                    return null;
            }
        }

        private static String signalName(int sig) {
            switch (sig) {
                case 4: return "SIGILL";
                case 5: return "SIGTRAP";
                case 6: return "SIGABRT";
                case 7: return "SIGBUS";
                case 8: return "SIGFPE";
                case 9: return "SIGKILL";
                case 11: return "SIGSEGV";
                case 31: return "SIGSYS";
                default: return "sig=" + sig;
            }
        }
    }

    private CrashLog() {}
}
