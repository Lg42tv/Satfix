package gps.satfix;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-arms the auto-off alarm when the user allows or revokes exact alarms (Android 12+). */
public class ExactAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!GpsService.running) {
            return;
        }
        try {
            context.startService(new Intent(context, GpsService.class)
                    .setAction(GpsService.ACTION_REFRESH_TIMER));
        } catch (RuntimeException e) {
            // Background start not allowed: the alarm is re-armed the next time the timer changes
        }
    }
}
