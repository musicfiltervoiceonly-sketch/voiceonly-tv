package org.voiceonly.tv;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Background recovery checks (after TV reboot and every 15 minutes as a safety net).
 * Only connects when the user has enabled the audio filter or optional Low-RAM Guard.
 */
public class KeeperJob extends JobService {
    private static final int SOON = 1, EVERY = 2;

    @Override public boolean onStartJob(JobParameters p) {
        if (!Keeper.isOn(this) && !Keeper.isLowRamGuardEnabled(this)) {
            jobFinished(p, false);
            return false;
        }
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        if (FilterService.isHealthy() && am != null && am.isMusicActive()) {
            jobFinished(p, false);
            return false;
        }
        boolean isBoot = getSharedPreferences("switch", MODE_PRIVATE).getBoolean("boot_recovery", false);
        if (isBoot) getSharedPreferences("switch", MODE_PRIVATE).edit().putBoolean("boot_recovery", false).apply();
        Keeper.ensure(this, false, isBoot, () -> jobFinished(p, false));
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }

    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        ComponentName me = new ComponentName(c, KeeperJob.class);
        js.schedule(new JobInfo.Builder(SOON, me).setMinimumLatency(30_000).setOverrideDeadline(90_000).build());
        js.schedule(new JobInfo.Builder(EVERY, me).setPeriodic(15 * 60_000L).setPersisted(true).build());
    }

    static void cancelAll(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) {
            js.cancel(SOON);
            js.cancel(EVERY);
        }
    }
}
