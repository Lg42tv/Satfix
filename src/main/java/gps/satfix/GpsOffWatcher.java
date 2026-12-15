package gps.satfix;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;

/**
 * Wakes up when the location setting changes while the "turn off GPS" reminder is posted,
 * and removes the reminder once GPS is off (Android 7+; older versions use GpsProviderReceiver).
 */
public class GpsOffWatcher extends JobService {
    private static final int JOB_ID = 20;

    static void schedule(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        try {
            JobScheduler scheduler =
                    (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            JobInfo.Builder builder = new JobInfo.Builder(JOB_ID,
                    new ComponentName(context, GpsOffWatcher.class));
            builder.addTriggerContentUri(new JobInfo.TriggerContentUri(
                    Settings.Secure.getUriFor("location_mode"), 0));
            builder.addTriggerContentUri(new JobInfo.TriggerContentUri(
                    Settings.Secure.getUriFor("location_providers_allowed"), 0));
            scheduler.schedule(builder.build());
        } catch (Exception e) {
            // The reminder then stays until the user dismisses it, which is fine
        }
    }

    static void cancel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        try {
            ((JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE))
                    .cancel(JOB_ID);
        } catch (Exception e) {
            // Nothing to cancel
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        GpsPrompt.dismissIfGpsOff(this);
        if (LockState.isPromptShown(this)) {
            schedule(this); // content triggers fire once, so watch again
        }
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
