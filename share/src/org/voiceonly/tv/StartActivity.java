package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Invisible: asks for the audio capture grant (pre-approved during set-up, so no dialog) and hands it to the service. */
public class StartActivity extends Activity {
    private static volatile StartActivity pending;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> { if (!isFinishing()) finish(); };

    /** Called by FilterService once startForeground() has run, so the translucent activity stays alive until FGS binds. */
    static void notifyForegroundStarted() {
        StartActivity a = pending;
        if (a != null) {
            pending = null;
            a.ui.post(() -> {
                a.ui.removeCallbacks(a.timeout);
                if (!a.isFinishing()) a.finish();
            });
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { finish(); return; }
        try {
            startActivityForResult(((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 1);
        } catch (Throwable t) {
            Log.e(FilterService.TAG, "cannot launch projection request", t);
            Keeper.status = "The TV refused audio capture. Run set-up again.";
            finish();
        }
    }

    @Override protected void onActivityResult(int req, int code, Intent data) {
        Log.i(FilterService.TAG, "projection result " + code);
        if (code == RESULT_OK && data != null) {
            pending = this;
            try {
                startForegroundService(new Intent(this, FilterService.class)
                        .putExtra("code", code).putExtra("data", data));
                ui.postDelayed(timeout, 1500);
                return;
            } catch (Throwable t) {
                pending = null;
                Log.e(FilterService.TAG, "startForegroundService failed", t);
                Keeper.status = "Can't start filter service: " + t.getMessage();
            }
        } else {
            Keeper.status = "The TV refused audio capture. Run set-up again.";
        }
        finish();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacks(timeout);
        if (pending == this) pending = null;
        super.onDestroy();
    }
}
