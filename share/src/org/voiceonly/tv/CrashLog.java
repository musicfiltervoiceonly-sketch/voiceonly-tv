package org.voiceonly.tv;

import android.content.Context;
import android.os.Build;
import android.util.Log;

/**
 * 100% local, offline-only uncaught Java crash recorder.
 * Never touches the network: stores only the last uncaught Java exception summary in
 * SharedPreferences so users can see an exact diagnostic line instead of a silent close.
 */
final class CrashLog {
    private static final String PREFS = "voiceonly";
    private static final String KEY_CRASH = "last_java_crash";
    private static final String KEY_CRASH_VER = "last_java_crash_ver";
    private static volatile boolean installed;

    static void install(Context context) {
        if (installed) return;
        synchronized (CrashLog.class) {
            if (installed) return;
            final Context app = context.getApplicationContext();
            final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
                try {
                    String summary = format(throwable) + " [" + deviceTag() + "]";
                    app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putString(KEY_CRASH, summary)
                            .putLong(KEY_CRASH_VER, Updater.currentVersionCode(app))
                            .commit();
                    Log.e(FilterService.TAG, "Recorded uncaught crash: " + summary, throwable);
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(thread, throwable);
            });
            installed = true;
        }
    }

    static String lastCrash(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.getLong(KEY_CRASH_VER, -1L) != Updater.currentVersionCode(c)) return "";
        String s = sp.getString(KEY_CRASH, "");
        return s == null ? "" : s;
    }

    static void clear(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_CRASH)
                .remove(KEY_CRASH_VER)
                .apply();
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

    private CrashLog() {}
}
