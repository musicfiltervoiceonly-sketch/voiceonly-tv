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
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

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

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if ("hush".equals(intent.getAction())) {
            if (filter != null) {
                filter.hushKeepDown = intent.getBooleanExtra("keepdown", false);
                filter.hush = intent.getBooleanExtra("on", true);
            }
            return START_NOT_STICKY;
        }
        if (worker != null && worker.isAlive()) return START_NOT_STICKY;
        if (intent.getParcelableExtra("data") == null) {
            if (worker == null) stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("f", "Voice Only", NotificationManager.IMPORTANCE_LOW));
        int fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        if (android.os.Build.VERSION.SDK_INT >= 30
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                   == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            fgsType |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        startForeground(1, new Notification.Builder(this, "f").setContentTitle("Voice Only is on")
                .setSmallIcon(android.R.drawable.ic_media_play).build(), fgsType);
        MediaProjection mp = ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE))
                .getMediaProjection(intent.getIntExtra("code", 0), intent.getParcelableExtra("data"));
        projection = mp;
        stopping = false;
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
            if (SelfCheck.isHardwareBlocked(this)) {
                throw new IllegalStateException("TV hardware is not compatible (run Hardware Self-Check for details)");
            }
            LinkAuth.load(this);
            File m = model();
            if (stopping) return;
            f = new Filter(this, mp, m);
            if (stopping) {
                f.close();
                return;
            }
        } catch (Exception e) {
            Log.e(TAG, "cannot start", e);
            Keeper.status = "Can't start: " + e.getMessage();
            active = false;
            mp.stop();
            stopSelf();
            return;
        }
        filter = f;
        currentFilter = f;
        Keeper.status = "On";
        lastKeeperAt = System.currentTimeMillis();
        f.onLinkLost = () -> handler.postDelayed(() -> {
            if (active && filter != null && !filter.isHelperLinked()) {
                lastKeeperAt = System.currentTimeMillis();
                Keeper.ensure(FilterService.this, false, null);
            }
        }, 1500);
        handler.postDelayed(watch, 30_000);
        rounds(f);
    }

    /** Filters in rounds: a soundbar/speaker change or the TV sleeping ends a round with normal sound. */
    private void rounds(Filter f) {
        android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
        boolean requestFreshProjection = false;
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
        if (requestFreshProjection && Keeper.isOn(this)) {
            final android.content.Context app = getApplicationContext();
            new Handler(getMainLooper()).postDelayed(() -> Keeper.ensure(app, false, null), 600);
        }
    }

    private static void pause(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

    @Override public void onDestroy() {
        stopping = true;
        active = false;
        currentFilter = null;
        if (handler != null) handler.removeCallbacks(watch);
        Filter f = filter;
        if (f != null) f.stop();
        if (worker != null) try { worker.join(2000); } catch (InterruptedException ignored) {}
        f = filter;
        if (f != null && (worker == null || !worker.isAlive())) f.close();
        if (projection != null) projection.stop();
        if (!Keeper.isOn(this)) Keeper.status = "Off";
        super.onDestroy();
    }

    /** Automatically picks Low-Latency K=1 on fast TVs (< 10.5 ms p95), Lite K=4 (<= 14 ms), or fail-safely blocks. */
    private File model() throws Exception {
        File k1 = SelfCheck.extractAsset(this, "gtcrn_k1.onnx");
        File k4 = SelfCheck.extractAsset(this, "gtcrn_simple.onnx");
        SelfCheck.Result r = SelfCheck.ensureCompleted(this);
        if (!r.isCompatible()) {
            throw new IllegalStateException(r.isSlowBlocked()
                    ? "TV processor is too slow for real-time filtering"
                    : "TV audio system is missing required filtering support");
        }
        return SelfCheck.MODE_K1.equals(r.mode) ? k1 : k4;
    }
}
