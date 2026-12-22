package org.voiceonly.tv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;

import java.io.File;

/** Runs the filter while it is on. */
public class FilterService extends Service {
    static final String TAG = "VoiceOnly";
    /** True while a filter is running in this process. */
    static volatile boolean active;
    private static volatile Filter currentFilter;
    static boolean isHealthy() {
        Filter f = currentFilter;
        return active && f != null && f.isHelperLinked();
    }
    static boolean isSteppedAside() {
        Filter f = currentFilter;
        return active && f != null && f.isSteppedAside();
    }
    private volatile Filter filter;
    private volatile boolean stopping;
    private volatile boolean requestFreshProjection;
    private Thread worker;
    private MediaProjection projection;
    private Handler handler;
    /** Full ADB sanity check every 5 min when the helper link is healthy; immediate recovery if the link drops. */
    private static final long HEALTHY_CHECK_MS = 300_000;
    private long lastKeeperAt;
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            long now = System.currentTimeMillis();
            boolean linked = filter != null && filter.isHelperLinked();
            if (!linked || now - lastKeeperAt >= HEALTHY_CHECK_MS) {
                lastKeeperAt = now;
                Keeper.ensure(FilterService.this, false, null);
            }
            handler.postDelayed(this, 30_000);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
    }

    @Override public IBinder onBind(Intent i) { return null; }

    private void enterForeground(boolean includeMic) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("f", "Music Filter", NotificationManager.IMPORTANCE_LOW));
        Notification notif = new Notification.Builder(this, "f").setContentTitle("Music Filter is on")
                .setSmallIcon(android.R.drawable.ic_media_play).build();
        int fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        if (includeMic && android.os.Build.VERSION.SDK_INT >= 30
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                   == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                startForeground(1, notif, fgsType | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                return;
            } catch (SecurityException se) {
                Log.w(TAG, "FGS microphone type rejected, retrying mediaProjection only: " + se.getMessage());
            }
        }
        startForeground(1, notif, fgsType);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if ("hush".equals(intent.getAction())) {
            if (filter != null) {
                filter.hushKeepDown = intent.getBooleanExtra("keepdown", false);
                filter.hush = intent.getBooleanExtra("on", true);
            } else if (worker == null) {
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        if (worker != null && worker.isAlive()) {
            StartActivity.notifyForegroundStarted();
            return START_NOT_STICKY;
        }
        Intent data = intent.getParcelableExtra("data");
        if (data == null) {
            try { enterForeground(false); } catch (Throwable ignored) { }
            StartActivity.notifyForegroundStarted();
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            enterForeground(true);
        } catch (Throwable t) {
            Log.e(TAG, "startForeground failed", t);
            StartActivity.notifyForegroundStarted();
            Keeper.status = "Can't start: " + t.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }
        StartActivity.notifyForegroundStarted();
        MediaProjection mp;
        try {
            mp = ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE))
                    .getMediaProjection(intent.getIntExtra("code", 0), data);
        } catch (Throwable t) {
            Log.e(TAG, "getMediaProjection failed", t);
            CrashLog.recordHandled(this, t);
            Keeper.status = "Can't start: " + t.getMessage();
            Keeper.notifyUi();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (mp == null) {
            Log.e(TAG, "getMediaProjection returned null");
            Keeper.status = "The TV refused audio capture. Run set-up again.";
            Keeper.notifyUi();
            stopSelf();
            return START_NOT_STICKY;
        }
        projection = mp;
        stopping = false;
        requestFreshProjection = false;
        mp.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                Log.i(TAG, "permission ended");
                stopping = true;
                Filter f = filter;
                if (f != null) f.stop();
                stopSelf();
            }
        }, new Handler(getMainLooper()));
        active = true;
        Keeper.status = "Starting…";
        Keeper.notifyUi();
        lastKeeperAt = System.currentTimeMillis();
        handler = new Handler(getMainLooper());
        worker = new Thread(() -> startAndRun(mp), "music-filter");
        worker.start();
        return START_NOT_STICKY;
    }

    /** Initializes model/self-check off the UI thread (avoids ANR on slower TVs) and then runs filtering rounds. */
    private void startAndRun(MediaProjection mp) {
        Filter f;
        try {
            if (stopping) return;
            SelfCheck.Result sc = SelfCheck.ensureCompleted(this);
            if (stopping) return;
            if (!sc.isCompatible() || SelfCheck.isHardwareBlocked(this)) {
                String benchErr = SelfCheck.lastBenchError();
                throw new IllegalStateException(!sc.nativeCrashStage.isEmpty()
                        ? "AI engine stopped safely during hardware check (stage=" + sc.nativeCrashStage + ")"
                        : (!sc.completed && !benchErr.isEmpty())
                        ? "Hardware check failed: " + benchErr
                        : !sc.completed
                        ? "Hardware check was interrupted before finishing — press Reconnect to retry"
                        : sc.isSlowBlocked()
                        ? "TV processor is too slow for real-time filtering"
                        : "TV hardware is not compatible (run Hardware Self-Check for details)");
            }
            LinkAuth.load(this);
            File m = model(sc);
            if (stopping) return;
            f = new Filter(this, mp, m);
            if (stopping) {
                f.close();
                return;
            }
        } catch (Throwable e) {
            Log.e(TAG, "cannot start", e);
            Keeper.status = "Can't start: " + e.getMessage();
            active = false;
            Keeper.notifyUi();
            try { mp.stop(); } catch (Throwable ignored) { }
            stopSelf();
            return;
        }
        filter = f;
        currentFilter = f;
        Keeper.status = "On";
        Keeper.notifyUi();
        lastKeeperAt = System.currentTimeMillis();
        f.onLinkLost = () -> handler.postDelayed(() -> {
            Keeper.notifyUi();
            if (active && filter != null && !filter.isHelperLinked()) {
                lastKeeperAt = System.currentTimeMillis();
                Keeper.ensure(FilterService.this, false, null);
            }
        }, 1500);
        handler.postDelayed(watch, 30_000);
        try {
            rounds(f);
        } finally {
            filter = null;
            if (currentFilter == f) currentFilter = null;
            f.close();
        }
    }

    /** Filters in rounds: a soundbar/speaker change or the TV sleeping ends a round with normal sound. */
    private void rounds(Filter f) {
        android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
        while (!f.stopped && !stopping) {
            long began = System.currentTimeMillis();
            f.run();
            if (f.stopped || stopping) break;
            if (System.currentTimeMillis() - began < 10_000) pause(5000);
            java.util.Set<Integer> last = null;
            int same = 0;
            while (!f.stopped && !stopping && same < 3) {
                pause(1000);
                java.util.Set<Integer> now = Filter.outputsNow(this);
                same = pm.isInteractive() && now.equals(last) ? same + 1 : 0;
                last = now;
            }
            if (f.stopped || stopping) break;
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                // Android 14+ MediaProjection tokens are single-use: close cleanly and request a fresh token.
                Log.i(TAG, "outputs settled " + last + ": requesting fresh MediaProjection (API 34+)");
                requestFreshProjection = true;
                break;
            }
            Log.i(TAG, "outputs settled " + last + ": next round");
        }
        stopSelf();
    }

    private static void pause(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

    @Override public void onDestroy() {
        boolean restartProjection = requestFreshProjection;
        requestFreshProjection = false;
        stopping = true;
        active = false;
        currentFilter = null;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        Filter f = filter;
        if (f != null) f.stop();
        if (worker != null) {
            worker.interrupt();
            try { worker.join(2000); } catch (InterruptedException ignored) {}
        }
        if (projection != null) try { projection.stop(); } catch (Throwable ignored) {}
        if (!Keeper.isOn(this)) Keeper.status = "Off";
        Keeper.notifyUi();
        super.onDestroy();
        if (restartProjection && Keeper.isOn(this)) {
            final android.content.Context app = getApplicationContext();
            new Handler(getMainLooper()).postDelayed(() -> Keeper.ensure(app, false, true, null), 600);
        }
    }

    /** Automatically picks Low-Latency K=1 on fast TVs (< 10.5 ms), Lite K=4 (<= 14 ms), or fail-safely blocks. */
    private File model(SelfCheck.Result r) throws Exception {
        if (!r.isCompatible()) {
            throw new IllegalStateException(!r.nativeCrashStage.isEmpty()
                    ? "AI engine stopped safely during hardware check (stage=" + r.nativeCrashStage + ")"
                    : r.isSlowBlocked()
                    ? "TV processor is too slow for real-time filtering"
                    : "TV audio system is missing required filtering support");
        }
        return SelfCheck.extractAsset(this, SelfCheck.MODE_K1.equals(r.mode) ? "gtcrn_k1.onnx" : "gtcrn_simple.onnx");
    }
}
