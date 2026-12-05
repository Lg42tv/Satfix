package gps.satfix;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;
import android.widget.Toast;

/** Home screen widget that shows and toggles the GPS fix. */
public class GpsWidgetProvider extends AppWidgetProvider {
    static final String ACTION_TOGGLE = "gps.satfix.WIDGET_TOGGLE";

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, GpsWidgetProvider.class));
        if (ids == null || ids.length == 0) {
            return;
        }
        manager.updateAppWidget(ids, buildViews(context, GpsService.running));
    }

    static RemoteViews buildViews(Context context, boolean on) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_lock);
        views.setTextViewText(R.id.widget_state,
                context.getString(on ? R.string.widget_on : R.string.widget_off));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            views.setImageViewResource(R.id.widget_icon,
                    on ? R.drawable.ic_gps_on : R.drawable.ic_gps_off);
        }
        views.setInt(R.id.widget_root, "setBackgroundResource",
                on ? R.drawable.widget_bg_on : R.drawable.widget_bg_off);

        Intent intent = new Intent(context, GpsWidgetProvider.class);
        intent.setAction(ACTION_TOGGLE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        views.setOnClickPendingIntent(R.id.widget_root,
                PendingIntent.getBroadcast(context, 0, intent, flags));
        return views;
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        manager.updateAppWidget(appWidgetIds, buildViews(context, GpsService.running));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (!ACTION_TOGGLE.equals(intent.getAction())) {
            return;
        }
        Intent serviceIntent = new Intent(context, GpsService.class);
        if (GpsService.running) {
            LockTimer.clearCountdown(context);
            context.stopService(serviceIntent);
        } else if (!GpsService.hasUserGrantedAllNecessaryPermissions(context)) {
            Toast.makeText(context, R.string.widget_need_permission, Toast.LENGTH_LONG).show();
        } else if (!((android.location.LocationManager)
                context.getSystemService(Context.LOCATION_SERVICE))
                .isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {
            Toast.makeText(context, R.string.widget_gps_off, Toast.LENGTH_LONG).show();
            // Keep GPS Fix starts by itself once GPS is on and the app is opened
            LockState.setPendingStart(context);
            try {
                Intent open = new Intent(context, MainActivity.class);
                open.setAction(MainActivity.ACTION_START_LOCK);
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(open);
            } catch (Exception e) {
                // Android may not allow opening the app from here; the press is still remembered
            }
        } else {
            try {
                LockTimer.startCountdown(context);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent);
                } else {
                    context.startService(serviceIntent);
                }
            } catch (Exception e) {
                Toast.makeText(context, R.string.widget_failed, Toast.LENGTH_LONG).show();
            }
        }
    }
}
