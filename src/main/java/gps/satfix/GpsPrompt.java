package gps.satfix;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.location.LocationManager;
import android.os.Build;
import android.provider.Settings;

/** Shows a notification asking to turn GPS off after the lock stops (works outside the app). */
final class GpsPrompt {
    private static final String PREFS = "settings";
    private static final String KEY_ENABLED = "promptDisableGps";
    private static final String CHANNEL_ID = "gps_prompt";
    private static final int NOTIFICATION_ID = 2;
    private static final String KEY_STOP_ENABLED = "promptStopLock";

    private GpsPrompt() {}

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    /** True when Keep GPS Fix should turn itself off as soon as GPS is turned off. */
    static boolean isStopLockEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_STOP_ENABLED, true);
    }

    static void setStopLockEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_STOP_ENABLED, enabled).apply();
    }

    static void cancel(Context context) {
        ((NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE))
                .cancel(NOTIFICATION_ID);
        LockState.setPromptShown(context, false);
        GpsOffWatcher.cancel(context);
    }

    private static boolean isGpsOn(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    /** Removes the reminder once the user has turned GPS off. */
    static void dismissIfGpsOff(Context context) {
        if (LockState.isPromptShown(context) && !isGpsOn(context)) {
            cancel(context);
        }
    }

    /** Call when the lock has stopped. Does nothing if the option is off or GPS is already off. */
    @SuppressWarnings("deprecation")
    static void showIfNeeded(Context context) {
        if (!isEnabled(context)) {
            return;
        }
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return;
        }
        NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, context.getString(R.string.prompt_disable_gps_title),
                    NotificationManager.IMPORTANCE_HIGH));
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_HIGH);
        }
        Intent settings = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        settings.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent open = PendingIntent.getActivity(context, 10, settings, flags);
        nm.notify(NOTIFICATION_ID, builder
                .setSmallIcon(R.drawable.ic_gps_on)
                .setColor(ThemeHelper.accentColor(context))
                .setContentTitle(context.getString(R.string.prompt_disable_gps_title))
                .setContentText(context.getString(R.string.prompt_disable_gps_message))
                .setContentIntent(open)
                .setAutoCancel(true)
                .getNotification());
        LockState.setPromptShown(context, true);
        GpsOffWatcher.schedule(context);
    }
}
