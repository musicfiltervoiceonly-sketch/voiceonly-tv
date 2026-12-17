package org.voiceonly.tv;

import ai.onnxruntime.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.util.Log;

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
 * Silent hardware self-check for Android TV / Google TV:
 *  1. Real API level check (SDK_INT >= 29; catches spoofed Android versions).
 *  2. DynamicsProcessing HAL probe (AudioEffect.queryEffects()).
 *  3. ~5 s silent ONNX CPU speed benchmark (XNNPACK 1-thread no-spin, plain-CPU fallback) selecting
 *     Low-Latency K=1 (< 10.5 ms p95), Lite K=4 (<= 14.0 ms p95), or Fail-Safe Slow-TV Block (> 14.0 ms).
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
    private static final java.util.List<Listener> LISTENERS = new java.util.ArrayList<>();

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

    static boolean isRunning() { return RUNNING.get(); }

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
                if (r != null) {
                    for (Listener l : notify) {
                        try { l.onResult(r); } catch (Throwable ignored) { }
                    }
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

    /** Synchronous self-check (API + DynamicsProcessing + ~5 s ONNX CPU benchmark). */
    static Result runBlocking(Context app) {
        synchronized (BENCH_LOCK) {
            return runBlockingLocked(app);
        }
    }

    private static Result runBlockingLocked(Context app) {
        boolean apiOk = Build.VERSION.SDK_INT >= 29;
        boolean dpOk = probeDynamicsProcessing();
        float k1Ms, k4Ms;
        boolean xnn;
        String mode;
        try {
            File k1 = extractAsset(app, "gtcrn_k1.onnx");
            File k4 = extractAsset(app, "gtcrn_simple.onnx");
            BenchOut b1 = benchmarkModel(k1, 1, 2500L, 150, 20);
            BenchOut b4 = benchmarkModel(k4, 4, 2500L, 60, 20);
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
                    "selfcheck: api=%d(%b) dp=%b k1_p90=%.2f ms k4_p90=%.2f ms/step xnn=%b -> %s",
                    Build.VERSION.SDK_INT, apiOk, dpOk, k1Ms, k4Ms, xnn, mode));
        } catch (Throwable t) {
            Log.w(TAG, "selfcheck failed (not persisting MODE_BLOCKED)", t);
            Result prev = loadCached(app);
            if (prev.completed) return prev;
            return new Result(false, Build.VERSION.SDK_INT, Build.VERSION.RELEASE, apiOk, dpOk, -1f, -1f, false, MODE_K4);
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
        long expectedLen = -1;
        try (android.content.res.AssetFileDescriptor afd = ctx.getAssets().openFd(assetName)) {
            expectedLen = afd.getLength();
        } catch (Exception ignored) { /* compressed asset */ }
        if (expectedLen > 0 && f.isFile() && f.length() == expectedLen) {
            return f;
        }
        File tmp = new File(ctx.getFilesDir(), assetName + ".tmp");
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
        try (OrtSession.SessionOptions so = baseOptions()) {
            Map<String, String> xnn = new HashMap<>();
            xnn.put("intra_op_num_threads", "1");
            so.addXnnpack(xnn);
            OrtSession s = env.createSession(modelFile.getPath(), so);
            if (outXnn != null && outXnn.length > 0) outXnn[0] = true;
            return s;
        } catch (Throwable ignored) {
            if (outXnn != null && outXnn.length > 0) outXnn[0] = false;
            try (OrtSession.SessionOptions so = baseOptions()) {
                return env.createSession(modelFile.getPath(), so);
            }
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
    private static BenchOut benchmarkModel(File modelFile, int kSteps, long budgetMs, int maxCalls, int minCalls) throws Exception {
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession s = null;
        OnnxTensor m = null, c = null, t = null, it = null, sp = null;
        boolean[] xnn = {false};
        int oldPrio = android.os.Process.getThreadPriority(android.os.Process.myTid());
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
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
