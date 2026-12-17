package org.voiceonly.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a TV reboot or app update, schedules a quick recovery check if the filter is enabled. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Keeper.isOn(c) || Keeper.isLowRamGuardEnabled(c)) {
            if (Intent.ACTION_BOOT_COMPLETED.equals(i != null ? i.getAction() : null)) {
                c.getSharedPreferences("switch", Context.MODE_PRIVATE).edit().putBoolean("boot_recovery", true).apply();
                AdbConnector.enableWirelessDebuggingIfPermitted(c);
            }
            KeeperJob.schedule(c);
        }
    }
}
