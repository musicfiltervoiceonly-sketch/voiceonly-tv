package org.voiceonly.tv;

import ai.onnxruntime.*;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Silent hardware self-check for Android TV / Google TV:
 *  1. Real API level check (SDK_INT >= 29; catches spoofed Android versions).
 *  2. DynamicsProcessing HAL probe (AudioEffect.queryEffects()).
 *  3. ~5 s silent ONNX CPU speed benchmark run inside an isolated ":bench" process
 *     (SelfCheckService) with disk-synced stage breadcrumbs so a native SIGILL/SIGSEGV in
 *     XNNPACK or OEM HAL can NEVER close MainActivity — it automatically disables XNNPACK
 *     and retries cleanly on plain CPU on the very first launch.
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

    static final String STAGE_INIT = "init";
    static final String STAGE_DP = "dp";
    static final String STAGE_EXTRACT = "extract";
    static final String STAGE_ORT_INIT = "ort_init";
    static final String STAGE_XNNPACK = "xnnpack";
    static final String STAGE_CPU = "cpu";
    static final String STAGE_DONE = "done";

    private static final String STAGE_FILE = "selfcheck_stage.txt";
    private static final String KEY_XNN_DISABLED_VER = "xnnpack_disabled_ver";
    private static final String KEY_DP_SKIP_VER = "dp_probe_skip_ver";
    private static final String KEY_NATIVE_CRASH_STAGE = "native_crash_stage";
    private static final String KEY_NATIVE_CRASH_VER = "native_crash_ver";

    private static final Object BENCH_LOCK = new Object();
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final java.util.List<Listener> LISTENERS = new java.util.ArrayList<>();
    private static volatile String lastBenchErr = "";

    static String lastBenchError() { return lastBenchErr; }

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
        final String nativeCrashStage; // empty unless native :bench crash persisted

        Result(boolean completed, int sdkInt, String release, boolean apiOk, boolean dynamicsOk,
               float k1P95Ms, float k4P95Ms, boolean xnnpack, String mode, String nativeCrashStage) {
            this.completed = completed;
            this.sdkInt = sdkInt;
            this.release = release;
            this.apiOk = apiOk;
            this.dynamicsOk = dynamicsOk;
            this.k1P95Ms = k1P95Ms;
            this.k4P95Ms = k4P95Ms;
            this.xnnpack = xnnpack;
            this.mode = mode;
            this.nativeCrashStage = nativeCrashStage == null ? "" : nativeCrashStage;
        }

        boolean isSlowBlocked() { return MODE_BLOCKED.equals(mode); }
        boolean isCompatible() { return completed && nativeCrashStage.isEmpty() && apiOk && dynamicsOk && !isSlowBlocked(); }
    }

    interface Listener {
        void onResult(Result r);
    }

    static boolean isRunning() { return RUNNING.get(); }

    /** True if XNNPACK crashed natively on this TV for the current app version (respected by both SelfCheck and Filter). */
    static boolean isXnnpackDisabled(Context c) {
        long ver = Updater.currentVersionCode(c);
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_XNN_DISABLED_VER, -1L) == ver;
    }

    static void setXnnpackDisabled(Context c, boolean disabled) {
        SharedPreferences.Editor ed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (disabled) {
            ed.putLong(KEY_XNN_DISABLED_VER, Updater.currentVersionCode(c));
        } else {
            ed.remove(KEY_XNN_DISABLED_VER);
        }
        ed.commit();
    }

    private static boolean isDpProbeSkipped(Context c) {
        long ver = Updater.currentVersionCode(c);
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DP_SKIP_VER, -1L) == ver;
    }

    private static void setDpProbeSkipped(Context c, boolean skip) {
        SharedPreferences.Editor ed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (skip) {
            ed.putLong(KEY_DP_SKIP_VER, Updater.currentVersionCode(c));
        } else {
            ed.remove(KEY_DP_SKIP_VER);
        }
        ed.commit();
    }

    static String lastNativeCrashStage(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (p.getLong(KEY_NATIVE_CRASH_VER, -1L) != Updater.currentVersionCode(c)) return "";
        String s = p.getString(KEY_NATIVE_CRASH_STAGE, "");
        return s == null ? "" : s;
    }

    private static void setNativeCrashStage(Context c, String stage) {
        SharedPreferences.Editor ed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (stage == null || stage.isEmpty()) {
            ed.remove(KEY_NATIVE_CRASH_STAGE).remove(KEY_NATIVE_CRASH_VER);
        } else {
            ed.putString(KEY_NATIVE_CRASH_STAGE, stage)
              .putLong(KEY_NATIVE_CRASH_VER, Updater.currentVersionCode(c))
              .remove("selfcheck_ver");
        }
        ed.commit();
    }

    /** Writes an fsync'd stage marker so the main process knows the exact native step if :bench dies. */
    static void writeStage(Context c, String stage) {
        File f = new File(c.getFilesDir(), STAGE_FILE);
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(stage.getBytes(StandardCharsets.US_ASCII));
            fos.flush();
            fos.getFD().sync();
        } catch (Throwable ignored) { }
    }

    static String readStage(Context c) {
        File f = new File(c.getFilesDir(), STAGE_FILE);
        if (!f.isFile()) return "";
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] buf = new byte[64];
            int n = fis.read(buf);
            if (n <= 0) return "";
            return new String(buf, 0, n, StandardCharsets.US_ASCII).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Reads the cached self-check result (never blocks and never calls Binder on the UI thread). */
    static Result loadCached(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean done = p.getInt("selfcheck_ver", 0) == CHECK_SCHEMA && p.contains("model_mode");
        boolean apiOk = Build.VERSION.SDK_INT >= 29;
        boolean dpOk = done ? p.getBoolean("dp_ok", true) : true;
        String mode = p.getString("model_mode", MODE_K4);
        float k1 = p.getFloat("k1_p95_ms", -1f);
        float k4 = p.getFloat("k4_p95_ms", -1f);
        boolean xnn = p.getBoolean("used_xnnpack", true);
        String crashStage = lastNativeCrashStage(c);
        return new Result(done, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, k1, k4, xnn, mode, crashStage);
    }

    /** True when a completed check detected an incompatible/too-slow TV, or :bench crashed natively. */
    static boolean isHardwareBlocked(Context c) {
        if (Build.VERSION.SDK_INT < 29) return true;
        Result r = loadCached(c);
        return (r.completed && !r.isCompatible()) || !r.nativeCrashStage.isEmpty();
    }

    /** Runs hardware self-check once automatically on first launch (skipped if completed, active, or previously crashed). */
    static void runIfNeeded(Context c, Listener cb) {
        Result cached = loadCached(c);
        if (cached.completed) {
            if (cb != null) cb.onResult(cached);
            return;
        }
        if (!cached.nativeCrashStage.isEmpty()) {
            // Do not auto-loop if even non-XNNPACK ORT died natively; user can still re-test manually in SelfCheckActivity.
            if (cb != null) cb.onResult(cached);
            return;
        }
        if (FilterService.active) return; // avoid competing with live audio capture
        runAsync(c, cb, false);
    }

    /** Attaches {@code cb} to an in-progress run if one is active; otherwise starts a new async run. */
    static void attachOrRun(Context context, Listener cb) {
        runAsync(context, cb, true);
    }

    /** Runs full hardware self-check (~5 s) on a background thread and caches the result. */
    static void runAsync(Context c, Listener cb) {
        runAsync(c, cb, true);
    }

    private static void runAsync(Context c, Listener cb, boolean force) {
        synchronized (LISTENERS) {
            if (cb != null) LISTENERS.add(cb);
            if (!RUNNING.compareAndSet(false, true)) return;
        }
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            Result r = null;
            try {
                r = force ? runBlocking(app) : ensureCompleted(app);
            } catch (Throwable t) {
                Log.w(TAG, "selfcheck thread error", t);
            } finally {
                java.util.List<Listener> notify;
                synchronized (LISTENERS) {
                    RUNNING.set(false);
                    notify = new java.util.ArrayList<>(LISTENERS);
                    LISTENERS.clear();
                }
                if (r == null) r = loadCached(app);
                for (Listener l : notify) {
                    try { l.onResult(r); } catch (Throwable ignored) { }
                }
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

    /** Synchronous self-check (API + DynamicsProcessing + ~5 s ONNX CPU benchmark in isolated :bench process). */
    static Result runBlocking(Context app) {
        synchronized (BENCH_LOCK) {
            return runBlockingLocked(app);
        }
    }

    private static final class IsolatedReply {
        boolean gotReply;
        boolean disconnected;
        boolean ok;
        boolean dpOk = true;
        float k1Ms = -1f;
        float k4Ms = -1f;
        boolean xnn;
        String err = "";
    }

    private static IsolatedReply runInIsolatedBench(Context app, boolean allowXnn, boolean skipDp) {
        final IsolatedReply res = new IsolatedReply();
        if (Looper.myLooper() == Looper.getMainLooper()) {
            res.err = "cannot bind :bench on main thread";
            return res;
        }
        writeStage(app, "");
        HandlerThread ht = new HandlerThread("selfcheck-ipc");
        ht.start();
        final CountDownLatch latch = new CountDownLatch(1);
        final Messenger replyMessenger = new Messenger(new Handler(ht.getLooper()) {
            @Override public void handleMessage(Message msg) {
                if (msg.what != SelfCheckService.MSG_RESULT) return;
                Bundle d = msg.getData();
                synchronized (res) {
                    res.gotReply = true;
                    if (d != null) {
                        res.ok = d.getBoolean(SelfCheckService.KEY_OK, false);
                        res.dpOk = d.getBoolean(SelfCheckService.KEY_DP_OK, true);
                        res.k1Ms = d.getFloat(SelfCheckService.KEY_K1_MS, -1f);
                        res.k4Ms = d.getFloat(SelfCheckService.KEY_K4_MS, -1f);
                        res.xnn = d.getBoolean(SelfCheckService.KEY_XNNPACK, false);
                        res.err = d.getString(SelfCheckService.KEY_ERR, "");
                    }
                }
                latch.countDown();
            }
        });

        final AtomicBoolean sent = new AtomicBoolean(false);
        ServiceConnection conn = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                if (!sent.compareAndSet(false, true)) return;
                try {
                    Messenger svc = new Messenger(binder);
                    Message m = Message.obtain(null, SelfCheckService.MSG_RUN_BENCH);
                    Bundle req = new Bundle();
                    req.putBoolean(SelfCheckService.KEY_ALLOW_XNNPACK, allowXnn);
                    req.putBoolean(SelfCheckService.KEY_SKIP_DP, skipDp);
                    m.setData(req);
                    m.replyTo = replyMessenger;
                    svc.send(m);
                } catch (Throwable t) {
                    synchronized (res) {
                        res.disconnected = true;
                        res.err = "IPC send failed: " + t.getMessage();
                    }
                    latch.countDown();
                }
            }

            @Override public void onServiceDisconnected(ComponentName name) {
                synchronized (res) {
                    if (!res.gotReply) res.disconnected = true;
                }
                latch.countDown();
            }

            @Override public void onBindingDied(ComponentName name) {
                synchronized (res) {
                    if (!res.gotReply) res.disconnected = true;
                }
                latch.countDown();
            }

            @Override public void onNullBinding(ComponentName name) {
                synchronized (res) {
                    if (!res.gotReply) {
                        res.disconnected = true;
                        res.err = "null binding";
                    }
                }
                latch.countDown();
            }
        };

        boolean bound = false;
        try {
            Intent intent = new Intent(app, SelfCheckService.class);
            bound = app.bindService(intent, conn, Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT);
            if (!bound) {
                res.err = "bindService returned false";
                return res;
            }
            if (!latch.await(25L, TimeUnit.SECONDS)) {
                synchronized (res) {
                    if (!res.gotReply) res.err = "bench timed out";
                }
            }
        } catch (Throwable t) {
            synchronized (res) { res.err = "bind error: " + t.getMessage(); }
        } finally {
            if (bound) {
                try { app.unbindService(conn); } catch (Throwable ignored) { }
            }
            ht.quitSafely();
        }
        return res;
    }

    private static Result runBlockingLocked(Context app) {
        boolean apiOk = Build.VERSION.SDK_INT >= 29;
        boolean dpOk = true;
        float k1Ms = -1f, k4Ms = -1f;
        boolean xnn = false;
        String mode = MODE_K4;
        boolean success = false;
        String nativeCrash = "";

        String priorStage = readStage(app);
        lastBenchErr = "";
        int earlyDeaths = 0;
        for (int attempt = 0; attempt < 4; attempt++) {
            boolean allowXnn = !isXnnpackDisabled(app);
            boolean skipDp = isDpProbeSkipped(app);
            IsolatedReply rep = runInIsolatedBench(app, allowXnn, skipDp);

            if (rep.gotReply && rep.ok) {
                dpOk = rep.dpOk;
                k1Ms = rep.k1Ms;
                k4Ms = rep.k4Ms;
                xnn = rep.xnn;
                success = true;
                break;
            }

            if (rep.disconnected) {
                String stage = readStage(app);
                if (stage.isEmpty() || STAGE_INIT.equals(stage)) {
                    earlyDeaths++;
                    Log.w(TAG, "selfcheck :bench exited early (stage='" + stage + "', try=" + earlyDeaths + ")");
                    if (earlyDeaths < 2) {
                        try { Thread.sleep(250); } catch (InterruptedException ignored) { break; }
                        continue;
                    }
                    // Never fall back into the main process after :bench dies (could kill MainActivity natively);
                    // also avoid permanently blocking the TV so low-RAM transient kills remain retryable.
                    break;
                }
                Log.e(TAG, "selfcheck :bench died natively at stage=" + stage + " (allowXnn=" + allowXnn + ", skipDp=" + skipDp + ")");
                if (STAGE_XNNPACK.equals(stage) && allowXnn) {
                    Log.w(TAG, "Disabling XNNPACK permanently for this build and retrying on plain CPU");
                    setXnnpackDisabled(app, true);
                    continue;
                }
                if (STAGE_DP.equals(stage) && !skipDp) {
                    Log.w(TAG, "Skipping DynamicsProcessing HAL probe after native crash and retrying");
                    setDpProbeSkipped(app, true);
                    continue;
                }
                nativeCrash = stage;
                setNativeCrashStage(app, stage);
                break;
            }

            if ("bindService returned false".equals(rep.err)) {
                Log.w(TAG, "Isolated :bench bind unavailable; falling back to in-process check");
                return runInProcessFallback(app, priorStage);
            }

            Log.w(TAG, "selfcheck attempt " + attempt + " failed: " + rep.err);
            if (rep.gotReply && rep.err != null && !rep.err.isEmpty()) {
                lastBenchErr = rep.err;
                CrashLog.recordBenchError(app, rep.err);
            }
            break;
        }

        if (!success) {
            Result prev = loadCached(app);
            if (prev.completed && nativeCrash.isEmpty()) return prev;
            return new Result(false, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk,
                    -1f, -1f, false, MODE_K4, nativeCrash);
        }

        if (k1Ms < 10.5f) {
            mode = MODE_K1;
        } else if (k4Ms > 0f && k4Ms <= 14.0f) {
            mode = MODE_K4;
        } else {
            mode = MODE_BLOCKED;
        }
        Log.i(TAG, String.format(Locale.US,
                "selfcheck: api=%d(%b) dp=%b k1_p90=%.2f ms k4_p90=%.2f ms/step xnn=%b -> %s",
                Build.VERSION.SDK_INT, apiOk, dpOk, k1Ms, k4Ms, xnn, mode));

        setNativeCrashStage(app, "");
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("selfcheck_ver", CHECK_SCHEMA)
                .putBoolean("dp_ok", dpOk)
                .putString("model_mode", mode)
                .putFloat("k1_p95_ms", k1Ms)
                .putFloat("k4_p95_ms", k4Ms)
                .putBoolean("used_xnnpack", xnn)
                .apply();
        return new Result(true, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, k1Ms, k4Ms, xnn, mode, "");
    }

    /** Defensive fallback used ONLY if bindService(:bench) itself is refused by an OEM ROM. */
    private static Result runInProcessFallback(Context app, String prevStage) {
        boolean apiOk = Build.VERSION.SDK_INT >= 29;
        if (STAGE_XNNPACK.equals(prevStage)) setXnnpackDisabled(app, true);
        else if (STAGE_DP.equals(prevStage)) setDpProbeSkipped(app, true);

        boolean dpOk = true;
        float k1Ms, k4Ms;
        boolean xnn;
        String mode;
        try {
            if (!isDpProbeSkipped(app)) {
                writeStage(app, STAGE_DP);
                dpOk = probeDynamicsProcessing();
            }
            writeStage(app, STAGE_EXTRACT);
            File k1 = extractAsset(app, "gtcrn_k1.onnx");
            writeStage(app, STAGE_ORT_INIT);
            OrtEnvironment.getEnvironment();
            boolean allowXnn = !isXnnpackDisabled(app);
            BenchOut b1 = benchmarkModelWithStage(app, k1, 1, 1200L, 45, 12, allowXnn);
            k1Ms = b1.p95PerStepMs;
            k4Ms = -1f;
            xnn = b1.xnnpack;
            if (k1Ms >= 10.5f) {
                writeStage(app, STAGE_EXTRACT);
                File k4 = extractAsset(app, "gtcrn_simple.onnx");
                BenchOut b4 = benchmarkModelWithStage(app, k4, 4, 1200L, 25, 10, allowXnn && b1.xnnpack);
                k4Ms = b4.p95PerStepMs;
                xnn = xnn || b4.xnnpack;
            }
            writeStage(app, STAGE_DONE);
            if (k1Ms < 10.5f) mode = MODE_K1;
            else if (k4Ms > 0f && k4Ms <= 14.0f) mode = MODE_K4;
            else mode = MODE_BLOCKED;
        } catch (Throwable t) {
            writeStage(app, STAGE_DONE);
            Log.w(TAG, "selfcheck fallback failed", t);
            Result prev = loadCached(app);
            if (prev.completed) return prev;
            return new Result(false, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, -1f, -1f, false, MODE_K4, "");
        }
        setNativeCrashStage(app, "");
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("selfcheck_ver", CHECK_SCHEMA)
                .putBoolean("dp_ok", dpOk)
                .putString("model_mode", mode)
                .putFloat("k1_p95_ms", k1Ms)
                .putFloat("k4_p95_ms", k4Ms)
                .putBoolean("used_xnnpack", xnn)
                .apply();
        return new Result(true, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, k1Ms, k4Ms, xnn, mode, "");
    }

    /** Probes Android's AudioEffect HAL for DynamicsProcessing support (retries 3x if HAL is still booting). */
    static boolean probeDynamicsProcessing() {
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                AudioEffect.Descriptor[] list = AudioEffect.queryEffects();
                if (list != null) {
                    for (AudioEffect.Descriptor d : list) {
                        if (d == null) continue;
                        if (AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING.equals(d.type) || AOSP_DP_UUID.equals(d.uuid)) {
                            return true;
                        }
                    }
                    return false;
                }
            } catch (Throwable t) {
                Log.w(TAG, "DynamicsProcessing probe error: " + t);
            }
            if (attempt < 2) {
                try { Thread.sleep(300); } catch (InterruptedException ignored) { break; }
            }
        }
        return false;
    }

    /** Shared atomic asset extraction helper used by both SelfCheck and FilterService. */
    static synchronized File extractAsset(Context ctx, String assetName) throws Exception {
        File f = new File(ctx.getFilesDir(), assetName);
        File stampFile = new File(ctx.getFilesDir(), assetName + ".stamp");
        String apkPath = ctx.getApplicationInfo() != null && ctx.getApplicationInfo().sourceDir != null
                ? ctx.getApplicationInfo().sourceDir : "";
        String wantStamp = Updater.currentVersionCode(ctx) + ":" + apkPath;
        if (f.isFile() && f.length() > 0 && stampFile.isFile()) {
            try (FileInputStream fis = new FileInputStream(stampFile)) {
                byte[] buf = new byte[512];
                int n = fis.read(buf);
                if (n > 0 && wantStamp.equals(new String(buf, 0, n, StandardCharsets.UTF_8).trim())) {
                    return f;
                }
            } catch (Throwable ignored) { }
        }
        File tmp = new File(ctx.getFilesDir(), assetName + "." + android.os.Process.myPid() + ".tmp");
        try (InputStream in = ctx.getAssets().open(assetName); OutputStream o = new FileOutputStream(tmp)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
        } catch (Throwable t) {
            tmp.delete();
            throw t;
        }
        if (!tmp.renameTo(f)) {
            tmp.delete();
            throw new java.io.IOException("cannot finalize extracted asset " + assetName);
        }
        try (FileOutputStream fos = new FileOutputStream(stampFile)) {
            fos.write(wantStamp.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) { }
        return f;
    }

    static final class BenchOut {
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

    private static OrtSession createSession(Context ctx, OrtEnvironment env, File modelFile,
                                            boolean allowXnn, boolean[] outXnn) throws OrtException {
        if (allowXnn) {
            writeStage(ctx, STAGE_XNNPACK);
            try (OrtSession.SessionOptions so = baseOptions()) {
                Map<String, String> xnn = new HashMap<>();
                xnn.put("intra_op_num_threads", "1");
                so.addXnnpack(xnn);
                OrtSession s = env.createSession(modelFile.getPath(), so);
                if (outXnn != null && outXnn.length > 0) outXnn[0] = true;
                return s;
            } catch (Throwable ignored) {
                if (outXnn != null && outXnn.length > 0) outXnn[0] = false;
            }
        }
        writeStage(ctx, STAGE_CPU);
        if (outXnn != null && outXnn.length > 0) outXnn[0] = false;
        try (OrtSession.SessionOptions so = baseOptions()) {
            return env.createSession(modelFile.getPath(), so);
        }
    }

    private static int tensorLen(long[] shape) {
        long n = 1;
        for (long d : shape) n *= d;
        return (int) n;
    }

    /**
     * Benchmarks an ONNX GTCRN model at URGENT_AUDIO priority for up to {@code budgetMs} (running at least
     * {@code minCalls} and at most {@code maxCalls} measured calls after warmup) and returns the p90 step time in ms/16 ms frame.
     */
    static BenchOut benchmarkModelWithStage(Context ctx, File modelFile, int kSteps, long budgetMs,
                                            int maxCalls, int minCalls, boolean allowXnn) throws Exception {
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession s = null;
        OnnxTensor m = null, c = null, t = null, it = null, sp = null;
        boolean[] xnn = {false};
        int oldPrio = android.os.Process.getThreadPriority(android.os.Process.myTid());
        try {
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO); } catch (Throwable ignored) { }
            s = createSession(ctx, env, modelFile, allowXnn, xnn);
            Map<String, NodeInfo> info = s.getInputInfo();
            long[] mixShape = ((TensorInfo) info.get("mix").getInfo()).getShape();
            int k = (int) Math.max(1, Math.min(8, mixShape[2]));
            long[] cs = ((TensorInfo) info.get("conv_cache").getInfo()).getShape();
            long[] ts = ((TensorInfo) info.get("tra_cache").getInfo()).getShape();
            long[] is = ((TensorInfo) info.get("inter_cache").getInfo()).getShape();
            long[] ss = info.containsKey("spec_cache") ? ((TensorInfo) info.get("spec_cache").getInfo()).getShape() : null;

            FloatBuffer mb = ByteBuffer.allocateDirect(Filter.B * k * 2 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            for (int i = 0; i < Filter.B * k * 2; i++) mb.put(i, ((i * 37) % 100 - 50) * 0.001f);
            m = OnnxTensor.createTensor(env, mb, new long[]{1, Filter.B, k, 2});
            c = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(cs)), cs);
            t = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(ts)), ts);
            it = OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(is)), is);
            sp = ss != null ? OnnxTensor.createTensor(env, FloatBuffer.allocate(tensorLen(ss)), ss) : null;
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
            if (count == 0) throw new IllegalStateException("bench K=" + kSteps + " produced 0 samples");
            Arrays.sort(times, 0, count);
            int idx = Math.min(count - 1, Math.max(0, (int) Math.floor((count - 1) * 0.90)));
            return new BenchOut(times[idx], xnn[0]);
        } finally {
            if (m != null) try { m.close(); } catch (Throwable ignored) { }
            if (c != null) try { c.close(); } catch (Throwable ignored) { }
            if (t != null) try { t.close(); } catch (Throwable ignored) { }
            if (it != null) try { it.close(); } catch (Throwable ignored) { }
            if (sp != null) try { sp.close(); } catch (Throwable ignored) { }
            if (s != null) try { s.close(); } catch (Throwable ignored) { }
            try { android.os.Process.setThreadPriority(oldPrio); } catch (Throwable ignored) { }
        }
    }

    private SelfCheck() {}
}
