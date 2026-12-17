package org.voiceonly.tv;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.util.Log;

/** Invisible: asks for the audio capture grant (pre-approved during set-up, so no dialog) and hands it to the service. */
public class StartActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        startActivityForResult(((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 1);
    }

    @Override protected void onActivityResult(int req, int code, Intent data) {
        Log.i(FilterService.TAG, "projection result " + code);
        if (code == RESULT_OK) startForegroundService(new Intent(this, FilterService.class)
                .putExtra("code", code).putExtra("data", data));
        else Keeper.status = "The TV refused audio capture. Run set-up again.";
        finish();
    }
}
