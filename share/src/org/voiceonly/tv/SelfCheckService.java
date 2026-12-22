package org.voiceonly.tv;

import ai.onnxruntime.OrtEnvironment;
import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.util.Log;

import java.io.File;

/**
 * Isolated ":bench" process that runs the silent hardware Self-Check (DynamicsProcessing probe +
 * ONNX Runtime benchmark). Because this runs in its own Linux process, any OEM-specific native
 * SIGILL/SIGSEGV (e.g., XNNPACK/cpuinfo on an unfamiliar TV SoC) can NEVER crash MainActivity:
 * the main process detects the disconnect, reads the synced stage breadcrumb, automatically
 * disables XNNPACK if needed, and retries cleanly on plain CPU on the very first launch.
 */
public class SelfCheckService extends Service {
    private static final String TAG = FilterService.TAG;

    static final int MSG_RUN_BENCH = 1;
    static final int MSG_RESULT = 2;

    static final String KEY_ALLOW_XNNPACK = "allow_xnnpack";
    static final String KEY_SKIP_DP = "skip_dp";

    static final String KEY_OK = "ok";
    static final String KEY_DP_OK = "dp_ok";
    static final String KEY_K1_MS = "k1_ms";
    static final String KEY_K4_MS = "k4_ms";
    static final String KEY_XNNPACK = "xnnpack";
    static final String KEY_ERR = "err";

    private final Messenger incoming = new Messenger(new IncomingHandler(Looper.getMainLooper()));
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final Runnable killSelf = () -> android.os.Process.killProcess(android.os.Process.myPid());
    private volatile boolean busy;

    @Override public void onCreate() {
        super.onCreate();
        mainHandler.removeCallbacks(killSelf);
        SelfCheck.writeStage(this, SelfCheck.STAGE_INIT);
    }

    private final class IncomingHandler extends Handler {
        IncomingHandler(Looper looper) { super(looper); }

        @Override public void handleMessage(Message msg) {
            if (msg.what != MSG_RUN_BENCH) return;
            final Messenger replyTo = msg.replyTo;
            final Bundle req = msg.getData();
            final boolean allowXnn = req == null || req.getBoolean(KEY_ALLOW_XNNPACK, true);
            final boolean skipDp = req != null && req.getBoolean(KEY_SKIP_DP, false);
            if (busy) {
                sendError(replyTo, "bench already running");
                return;
            }
            busy = true;
            new Thread(() -> runBench(replyTo, allowXnn, skipDp), "bench-worker").start();
        }
    }

    private void runBench(Messenger replyTo, boolean allowXnn, boolean skipDp) {
        Bundle out = new Bundle();
        try {
            boolean dpOk = true;
            if (!skipDp) {
                SelfCheck.writeStage(this, SelfCheck.STAGE_DP);
                dpOk = SelfCheck.probeDynamicsProcessing();
            }

            SelfCheck.writeStage(this, SelfCheck.STAGE_EXTRACT);
            File k1 = SelfCheck.extractAsset(this, "gtcrn_k1.onnx");

            SelfCheck.writeStage(this, SelfCheck.STAGE_ORT_INIT);
            OrtEnvironment.getEnvironment();

            SelfCheck.BenchOut b1 = SelfCheck.benchmarkModelWithStage(this, k1, 1, 1200L, 45, 12, allowXnn);
            float k4Ms = -1f;
            boolean usedXnn = b1.xnnpack;
            if (b1.p95PerStepMs >= 10.5f) {
                SelfCheck.writeStage(this, SelfCheck.STAGE_EXTRACT);
                File k4 = SelfCheck.extractAsset(this, "gtcrn_simple.onnx");
                boolean useXnnForK4 = allowXnn && b1.xnnpack;
                SelfCheck.BenchOut b4 = SelfCheck.benchmarkModelWithStage(this, k4, 4, 1200L, 25, 10, useXnnForK4);
                k4Ms = b4.p95PerStepMs;
                usedXnn = usedXnn || b4.xnnpack;
            }

            SelfCheck.writeStage(this, SelfCheck.STAGE_DONE);
            out.putBoolean(KEY_OK, true);
            out.putBoolean(KEY_DP_OK, dpOk);
            out.putFloat(KEY_K1_MS, b1.p95PerStepMs);
            out.putFloat(KEY_K4_MS, k4Ms);
            out.putBoolean(KEY_XNNPACK, usedXnn);
        } catch (Throwable t) {
            Log.w(TAG, "bench-worker failed", t);
            SelfCheck.writeStage(this, SelfCheck.STAGE_DONE);
            out.putBoolean(KEY_OK, false);
            out.putString(KEY_ERR, t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            busy = false;
            sendReply(replyTo, out);
        }
    }

    private void sendError(Messenger replyTo, String err) {
        Bundle b = new Bundle();
        b.putBoolean(KEY_OK, false);
        b.putString(KEY_ERR, err);
        sendReply(replyTo, b);
    }

    private void sendReply(Messenger replyTo, Bundle data) {
        if (replyTo == null) return;
        Message reply = Message.obtain(null, MSG_RESULT);
        reply.setData(data);
        try {
            replyTo.send(reply);
        } catch (Throwable t) {
            Log.w(TAG, "bench reply failed: " + t);
        }
    }

    @Override public IBinder onBind(Intent intent) {
        mainHandler.removeCallbacks(killSelf);
        return incoming.getBinder();
    }

    @Override public void onDestroy() {
        super.onDestroy();
        // Release the isolated :bench ORT native memory immediately on low-RAM TVs once unbound.
        mainHandler.removeCallbacks(killSelf);
        mainHandler.postDelayed(killSelf, 150);
    }
}
