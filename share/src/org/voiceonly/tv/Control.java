package org.voiceonly.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Shell-only audio filter control (guarded by android.permission.DUMP): stop or hush test mode. */
public class Control extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (i == null || i.getAction() == null) return;
        String act = i.getAction();
        if ("stop".equals(act) || "hush".equals(act)) {
            c.startService(new Intent(c, FilterService.class).setAction(act).putExtras(i));
        }
    }
}
