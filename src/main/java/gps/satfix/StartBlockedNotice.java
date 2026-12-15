package gps.satfix;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Tells the user that Android refused to start Keep GPS Fix from the background
 * (Android 12+), instead of the lock just not starting.
 */
final class StartBlockedNotice {
    private static final String CHANNEL_ID = "gps_start_blocked";
    private static final int NOTIFICATION_ID = 3;

    private StartBlockedNotice() {}

    static void cancel(Context context) {
        ((NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE))
                .cancel(NOTIFICATION_ID);
    }

    static void show(Context context) {
        Toast.makeText(context, R.string.start_blocked_title, Toast.LENGTH_LONG).show();

        NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, context.getString(R.string.start_blocked_channel),
                    NotificationManager.IMPORTANCE_HIGH));
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_HIGH);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        // Tapping opens the app, which starts the lock while it is visible
        Intent start = new Intent(context, MainActivity.class);
        start.setAction(MainActivity.ACTION_START_LOCK);
        start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent startIntent = PendingIntent.getActivity(context, 11, start, flags);
        // The action goes to the app's permission page ("Allow all the time")
        Intent permissions = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.getPackageName(), null));
        permissions.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent permissionsIntent = PendingIntent.getActivity(context, 12, permissions, flags);

        String message = context.getString(R.string.start_blocked_message);
        nm.notify(NOTIFICATION_ID, builder
                .setSmallIcon(R.drawable.ic_gps_off)
                .setColor(ThemeHelper.accentColor(context))
                .setContentTitle(context.getString(R.string.start_blocked_title))
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(startIntent)
                .addAction(android.R.drawable.ic_menu_preferences,
                        context.getString(R.string.start_blocked_action_permissions),
                        permissionsIntent)
                .setAutoCancel(true)
                .build());
    }
}
