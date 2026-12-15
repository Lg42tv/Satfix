package gps.satfix;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.GnssStatus;
import android.location.GpsSatellite;
import android.location.GpsStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationProvider;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.widget.Toast;

import java.util.Date;
import java.util.Iterator;
import java.util.Locale;

@SuppressLint("MissingPermission")
public class GpsService extends Service {
    public String notificationText = "";
    public String notificationTitle = "";
    final int NOTIFICATION_ID = 1;
    public static final String ACTION_STOP = "gps.satfix.ACTION_STOP";
    public static final String ACTION_ADD_10 = "gps.satfix.ACTION_ADD_10";
    public static final String ACTION_REFRESH_INTERVAL = "gps.satfix.ACTION_REFRESH_INTERVAL";
    /** Sent when the timer or the charging option changed while the lock is running. */
    public static final String ACTION_REFRESH_TIMER = "gps.satfix.ACTION_REFRESH_TIMER";
    private static final String ACTION_TIMER_ALARM = "gps.satfix.ACTION_TIMER_ALARM";
    /** True while the lock is really running, used by the widget, tile and screen. */
    public static volatile boolean running = false;
    long startElapsed = 0;
    long ttffMs = -1;
    long lastFixTime = 0;
    float accuracy = -1;
    /** Signal strength (C/N0 in dB-Hz) of the satellites in use: average and best, -1 if unknown. */
    float signalAvg = -1;
    float signalBest = -1;
    @Override
    public IBinder onBind(Intent arg0) {
        return null;
    }
    static boolean hasUserGrantedPermission(String permissionName, Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
            return true;
        boolean granted = context.checkSelfPermission(permissionName)
                == PackageManager.PERMISSION_GRANTED;
        return granted;
    }
    public static boolean hasUserGrantedAllNecessaryPermissions(Context context) {
        boolean granted = hasUserGrantedPermission(Manifest.permission.ACCESS_COARSE_LOCATION, context)
                && hasUserGrantedPermission(Manifest.permission.ACCESS_FINE_LOCATION, context);

        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            granted = granted && hasUserGrantedPermission(
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION, context);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted = granted && hasUserGrantedPermission(
                    Manifest.permission.POST_NOTIFICATIONS, context);
        }

        return granted;
    }
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            LockTimer.clearCountdown(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_REFRESH_INTERVAL.equals(action)) {
            // The power mode changed while the lock is running: ask GPS at the new rate
            if (locationListener != null && locationManager != null) {
                locationManager.removeUpdates(locationListener);
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                        GpsInterval.getMillis(this), 0, locationListener);
            }
            return START_STICKY;
        }
        if (ACTION_REFRESH_TIMER.equals(action)) {
            if (locationListener == null) {
                // Not really running (this intent just created the service): don't linger
                stopSelf();
                return START_NOT_STICKY;
            }
            scheduledEnd = 0; // the end time may have changed: arm the alarm again
            syncTimer();
            return START_STICKY;
        }
        if (ACTION_ADD_10.equals(action)) {
            long endTime = LockTimer.getEndTime(this);
            long pausedLeft = LockTimer.getPausedRemaining(this);
            if (endTime > 0) {
                LockTimer.setEndTime(this, endTime + 10 * 60000L);
            } else if (pausedLeft > 0) {
                LockTimer.setPausedRemaining(this, pausedLeft + 10 * 60000L);
            }
            scheduledEnd = 0; // re-arm the alarm for the new end time
            syncTimer();
            return START_STICKY;
        }
        if (!hasUserGrantedAllNecessaryPermissions(this)) {
            Intent permissionsIntent = new Intent();
            permissionsIntent.setAction("PERMISSIONS_MISSING");
            permissionsIntent.setPackage(getPackageName());
            sendBroadcast(permissionsIntent);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (foregroundFailed) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (locationListener != null) {
            syncTimer(); // already running
            return START_STICKY;
        }
        Toast.makeText(this, R.string.toast_service_started, Toast.LENGTH_LONG).show();
        startElapsed = SystemClock.elapsedRealtime();
        ttffMs = -1;
        lastFixTime = 0;
        accuracy = -1;
        signalAvg = -1;
        signalBest = -1;
        stopRequested = false;
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        locationListener = new MyLocationListener(this);
        locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                GpsInterval.getMillis(this), 0,
                locationListener);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            locationManager.addGpsStatusListener(locationListener);
        } else { // Android 11+
            gnssCallback = new GnssStatus.Callback() {
                @Override
                public void onStarted() {
                    super.onStarted();
                    locationListener.setTitle(getString(R.string.status_gps_enabled));
                }
                @Override
                public void onStopped() {
                    super.onStopped();
                    locationListener.setTitle(getString(R.string.status_gps_disabled));
                    signalAvg = -1;
                    signalBest = -1;
                    locationListener.setText("");
                }
                @Override
                public void onFirstFix(int ttffMillis) {
                    super.onFirstFix(ttffMillis);
                    ttffMs = ttffMillis;
                    locationListener.setTitle(getString(R.string.status_gps_fixed));
                }
                @Override
                public void onSatelliteStatusChanged(GnssStatus status) {
                    int satellitesVisible = status.getSatelliteCount();
                    int satellitesUsedInFix = 0;
                    // Signal strength: the satellites in use, or all visible ones before a fix
                    float usedSum = 0, usedBest = 0, visibleSum = 0, visibleBest = 0;
                    int usedWithSignal = 0, visibleWithSignal = 0;
                    for (int i = 0; i < satellitesVisible; i++) {
                        float cn0 = status.getCn0DbHz(i);
                        if (cn0 > 0) {
                            visibleSum += cn0;
                            visibleBest = Math.max(visibleBest, cn0);
                            visibleWithSignal++;
                        }
                        if (status.usedInFix(i)) {
                            satellitesUsedInFix++;
                            if (cn0 > 0) {
                                usedSum += cn0;
                                usedBest = Math.max(usedBest, cn0);
                                usedWithSignal++;
                            }
                        }
                    }
                    if (usedWithSignal > 0) {
                        signalAvg = usedSum / usedWithSignal;
                        signalBest = usedBest;
                    } else if (visibleWithSignal > 0) {
                        signalAvg = visibleSum / visibleWithSignal;
                        signalBest = visibleBest;
                    } else {
                        signalAvg = -1;
                        signalBest = -1;
                    }

                    locationListener.setText(getString(R.string.status_satellites,
                            satellitesUsedInFix, satellitesVisible));
                }
            };
            locationManager.registerGnssStatusCallback(getMainExecutor(), gnssCallback);
        }

        // Auto-off timer, low battery and charger: driven by events. Registering gives
        // the current battery state right away, and syncTimer() also handles a timer
        // that expired while the service was being restarted.
        registerPowerReceiver();
        syncTimer();

        // We want this service to continue running until it is explicitly
        // stopped, so return sticky.
        return START_STICKY;
    }
    private boolean isShutdown = false;
    /** Set once the service is on its way out (timer ended, battery low) to ignore later events. */
    private boolean stopRequested = false;
    private boolean powerReceiverRegistered = false;
    /** End time the timer is currently armed for, 0 when nothing is armed. */
    private long scheduledEnd = 0;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());

    // ----- Auto-off timer, battery and charger: no polling -----
    // The end of the timer is a single Handler callback (exact while the phone is awake)
    // plus an alarm that still fires while it sleeps. Battery level and charger changes
    // arrive as broadcasts, so pausing the timer while charging reacts immediately.

    private final Runnable timerDue = new Runnable() {
        @Override
        public void run() {
            scheduledEnd = 0;
            syncTimer();
        }
    };

    private final BroadcastReceiver powerReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isShutdown || stopRequested || intent == null) {
                return;
            }
            if (ACTION_TIMER_ALARM.equals(intent.getAction())) {
                scheduledEnd = 0;
                syncTimer();
                return;
            }
            // Battery level or charger changed
            if (BatteryGuard.shouldStop(GpsService.this)) {
                stopRequested = true;
                LockTimer.clearCountdown(GpsService.this);
                Toast.makeText(GpsService.this, R.string.low_battery_off, Toast.LENGTH_LONG).show();
                stopSelf();
                return;
            }
            syncTimer();
        }
    };

    private void registerPowerReceiver() {
        if (powerReceiverRegistered) {
            return;
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        filter.addAction(ACTION_TIMER_ALARM);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(powerReceiver, filter);
        }
        powerReceiverRegistered = true;
    }

    /**
     * Brings the timer in line with the current state: freezes it while charging (when
     * that option is on), resumes it afterwards, ends the lock when it ran out, and arms
     * the alarm for the end time. Safe to call at any time.
     */
    private void syncTimer() {
        if (isShutdown || stopRequested) {
            return;
        }
        long now = System.currentTimeMillis();
        long end = LockTimer.getEndTime(this);
        long pausedLeft = LockTimer.getPausedRemaining(this);
        if (BatteryGuard.shouldPauseTimer(this)) {
            if (end > 0) {
                // Charger connected: keep what is left until it is unplugged
                LockTimer.setPausedRemaining(this, Math.max(1000L, end - now));
                LockTimer.setEndTime(this, 0);
            }
            cancelTimerAlarm();
        } else {
            if (end == 0 && pausedLeft > 0) {
                // Charger removed: carry on with what was left
                end = now + pausedLeft;
                LockTimer.setEndTime(this, end);
                LockTimer.setPausedRemaining(this, 0);
            }
            if (end > 0) {
                if (now >= end) {
                    expireTimer();
                    return;
                }
                armTimerAlarm(end, now);
            } else {
                cancelTimerAlarm();
            }
        }
        updateNotification(); // refresh the time left
    }

    private void expireTimer() {
        stopRequested = true;
        LockTimer.clearCountdown(this);
        Intent intent = new Intent();
        intent.setAction("GPS_TIMER_EXPIRED");
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
        stopSelf();
    }

    private PendingIntent timerAlarmIntent() {
        Intent intent = new Intent(ACTION_TIMER_ALARM);
        intent.setPackage(getPackageName());
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(this, 3, intent, flags);
    }

    @SuppressLint("ScheduleExactAlarm")
    private void armTimerAlarm(long end, long now) {
        if (end == scheduledEnd) {
            return; // already armed for this time
        }
        scheduledEnd = end;
        long delay = Math.max(0L, end - now);
        // Exact while the phone is awake
        timerHandler.removeCallbacks(timerDue);
        timerHandler.postDelayed(timerDue, Math.max(50L, delay));
        // And an alarm so the timer still ends while the phone sleeps. Exact where Android
        // allows it without a special permission, otherwise it can be a little late.
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent alarm = timerAlarmIntent();
        long triggerAt = SystemClock.elapsedRealtime() + delay;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarm);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarm);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarm);
            } else {
                am.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarm);
            }
        } catch (SecurityException e) {
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, alarm);
        }
    }

    private void cancelTimerAlarm() {
        scheduledEnd = 0;
        timerHandler.removeCallbacks(timerDue);
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am != null) {
            am.cancel(timerAlarmIntent());
        }
    }
    @Override
    public void onDestroy() {
        boolean wasRunning = running;
        running = false;
        isShutdown = true;
        cancelTimerAlarm();
        if (powerReceiverRegistered) {
            unregisterReceiver(powerReceiver);
            powerReceiverRegistered = false;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && locationListener != null) {
            locationManager.removeGpsStatusListener(locationListener);
        }
        if (locationManager != null) {
            if (locationListener != null) {
                locationManager.removeUpdates(locationListener);
            }
            Toast.makeText(this, R.string.toast_service_stopped, Toast.LENGTH_SHORT).show();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && gnssCallback != null) {
                locationManager.unregisterGnssStatusCallback(gnssCallback);
                gnssCallback = null;
            }
        }

        // Let the screen, widget and tile know the lock has stopped
        Intent stopped = new Intent();
        stopped.setAction("GPS_STOPPED");
        stopped.setPackage(getPackageName());
        sendBroadcast(stopped);
        LockState.notifyChanged(this);
        if (wasRunning) {
            GpsPrompt.showIfNeeded(this);
        }
    }
    void stopBecauseGpsOff() {
        if (isShutdown) {
            return;
        }
        LockTimer.clearCountdown(this);
        Toast.makeText(this, R.string.gps_off_lock_off, Toast.LENGTH_LONG).show();
        stopSelf();
    }
    String buildTimeLeft() {
        long pausedLeft = LockTimer.getPausedRemaining(this);
        if (pausedLeft > 0) {
            return getString(R.string.notif_timer_paused, formatRemaining(pausedLeft));
        }
        long endTime = LockTimer.getEndTime(this);
        long remaining = endTime - System.currentTimeMillis();
        if (endTime <= 0 || remaining <= 0) {
            return "";
        }
        return formatRemaining(remaining);
    }
    private String formatRemaining(long remaining) {
        if (remaining < 60000) {
            return getString(R.string.notif_left_sec, (remaining + 999) / 1000);
        }
        long minutes = (remaining + 59999) / 60000;
        if (minutes >= 60) {
            return getString(R.string.notif_left_hm, minutes / 60, minutes % 60);
        }
        return getString(R.string.notif_left_min, minutes);
    }
    /** Plain-language rating of the average satellite signal (C/N0 in dB-Hz). */
    private String signalLabel(float avg) {
        if (avg < 20) return getString(R.string.signal_none);
        if (avg < 28) return getString(R.string.signal_weak);
        if (avg < 35) return getString(R.string.signal_fair);
        if (avg < 42) return getString(R.string.signal_good);
        return getString(R.string.signal_excellent);
    }
    String buildDetails() {
        StringBuilder details = new StringBuilder();
        if (accuracy >= 0) {
            details.append(getString(R.string.details_accuracy, Math.round(accuracy)));
        }
        if (signalAvg >= 0) {
            if (details.length() > 0) details.append('\n');
            details.append(getString(R.string.details_signal, signalLabel(signalAvg),
                    Math.round(signalAvg), Math.round(signalBest)));
        }
        if (lastFixTime > 0) {
            if (details.length() > 0) details.append('\n');
            details.append(getString(R.string.details_last_fix,
                    DateFormat.getTimeFormat(this).format(new Date(lastFixTime))));
        }
        if (ttffMs >= 0) {
            if (details.length() > 0) details.append('\n');
            details.append(getString(R.string.details_ttff, formatTtff(ttffMs)));
        }
        return details.toString();
    }
    /** Seconds with one decimal up to a minute, then minutes and seconds (1:14). */
    private String formatTtff(long ms) {
        if (ms < 59950) {
            return getString(R.string.ttff_seconds, ms / 1000f);
        }
        long total = Math.round(ms / 1000f);
        return getString(R.string.ttff_minutes, total / 60, total % 60);
    }
    public void updateNotification() {
        // Android keeps calling locationListener even after running:
        // locationManager.removeGpsStatusListener(locationListener);
        // locationManager.removeUpdates(locationListener);
        // This only seems to happen after the app is first installed
        if (isShutdown)
            return;
        Notification notification = getNotification();
        NotificationManager notificationManager =
                (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        notificationManager.notify(NOTIFICATION_ID, notification);
        Intent intent = new Intent();
        intent.setAction("GPS_STATUS");
        intent.setPackage(getPackageName());
        intent.putExtra("title", notificationTitle);
        intent.putExtra("text", notificationText);
        intent.putExtra("details", buildDetails());
        sendBroadcast(intent);
    }
    @Override
    public void onCreate() {
        notificationTitle = getString(R.string.status_getting_fix);
        if (!hasUserGrantedAllNecessaryPermissions(this)) {
            // Android 14+ throws if a location foreground service starts without
            // permission. onStartCommand() will ask MainActivity to request it.
            return;
        }
        Notification notification = getNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            running = true;
            GpsPrompt.cancel(this);
            StartBlockedNotice.cancel(this);
            LockState.notifyChanged(this);
        } catch (IllegalStateException | SecurityException e) {
            // Android 12+ refuses to start a location foreground service from the
            // background (e.g. when the system restarts it), or without permission.
            // Tell the user instead of quietly doing nothing.
            foregroundFailed = true;
            LockTimer.clearCountdown(this);
            StartBlockedNotice.show(this);
            stopSelf();
        }
    }
    private boolean foregroundFailed = false;
    Notification getNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("notificationID", NOTIFICATION_ID);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP |
            Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_MUTABLE);
        Notification.Builder notificationBuilder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel notificationChannel =
                    new NotificationChannel("gps_fix", getString(R.string.notif_channel_name),
                            NotificationManager.IMPORTANCE_DEFAULT);
            notificationChannel.setSound(null, null);
            NotificationManager notificationManager =
                    (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            notificationManager.createNotificationChannel(notificationChannel);
            notificationBuilder = new Notification.Builder(this, "gps_fix");
        } else {
            notificationBuilder = new Notification.Builder(this);
        }
        String timeLeft = buildTimeLeft();
        String contentLine = notificationText;
        String contentExpanded = notificationText;
        if (!timeLeft.isEmpty()) {
            contentLine = notificationText.isEmpty() ? timeLeft : notificationText + " \u00b7 " + timeLeft;
            contentExpanded = notificationText.isEmpty() ? timeLeft : notificationText + "\n" + timeLeft;
        }
        notificationBuilder.addAction(android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_stop), serviceActionIntent(ACTION_STOP, 1));
        if (LockTimer.getEndTime(this) > 0 || LockTimer.getPausedRemaining(this) > 0) {
            notificationBuilder.addAction(android.R.drawable.ic_menu_add,
                    getString(R.string.action_add_10), serviceActionIntent(ACTION_ADD_10, 2));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationBuilder.setColorized(true); // card gets the toggle's color
        }
        return notificationBuilder
                .setSmallIcon(R.drawable.ic_gps_on)
                .setColor(ThemeHelper.accentColor(this))
                .setContentIntent(pendingIntent)
                .setContentTitle(notificationTitle)
                .setOngoing(true)
                .setContentText(contentLine)
                .setStyle(new Notification.BigTextStyle().bigText(contentExpanded))
                .setSound(null)
                .getNotification();
    }
    private PendingIntent serviceActionIntent(String action, int requestCode) {
        Intent intent = new Intent(this, GpsService.class);
        intent.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getService(this, requestCode, intent, flags);
    }
    LocationManager locationManager;
    MyLocationListener locationListener;
    /** Kept so it can be unregistered in onDestroy (Android 11+). */
    private GnssStatus.Callback gnssCallback;
}

@SuppressLint("MissingPermission")
class MyLocationListener implements LocationListener, GpsStatus.Listener {
    GpsService gpsService;
    public MyLocationListener(GpsService gpsService) {
        super();
        this.gpsService = gpsService;
    }
    public void setTitle(String s) {
        gpsService.notificationTitle = s;
        gpsService.updateNotification();
    }
    public void setText(String s) {
        gpsService.notificationText = s;
        gpsService.updateNotification();
    }
    private static String name(String provider) {
        return provider == null ? "" : provider.toUpperCase(Locale.ROOT);
    }

    // From interface: LocationListener
    public void onLocationChanged(Location loc) {
        if (loc != null) {
            //String message = "Location changed : Lat: " + loc.getLatitude() +
            //        " Lng: " + loc.getLongitude();
            gpsService.lastFixTime = loc.getTime() > 0 ? loc.getTime() : System.currentTimeMillis();
            gpsService.accuracy = loc.hasAccuracy() ? loc.getAccuracy() : -1;
            if (gpsService.ttffMs < 0) {
                gpsService.ttffMs = SystemClock.elapsedRealtime() - gpsService.startElapsed;
            }
            setTitle(gpsService.getString(R.string.status_gps_fixed));
        }
    }
    public void onProviderDisabled(String provider) {
        setTitle(gpsService.getString(R.string.status_provider_disabled, name(provider)));
        if (LocationManager.GPS_PROVIDER.equals(provider)
                && GpsPrompt.isStopLockEnabled(gpsService)) {
            // GPS was turned off: turn Keep GPS Fix off too
            gpsService.stopBecauseGpsOff();
        }
    }
    public void onProviderEnabled(String provider) {
        setTitle(gpsService.getString(R.string.status_provider_enabled, name(provider)));
    }
    public void onStatusChanged(String provider, int status, Bundle extras) {
        String name = name(provider);
        if (status == LocationProvider.OUT_OF_SERVICE) {
            setTitle(gpsService.getString(R.string.status_provider_out_of_service, name));
        }

        if (status == LocationProvider.AVAILABLE) {
            setTitle(gpsService.getString(R.string.status_provider_available, name));
        }

        if (status == LocationProvider.TEMPORARILY_UNAVAILABLE) {
            setTitle(gpsService.getString(R.string.status_provider_unavailable, name));
        }
    }

    // From interface: GpsStatus.Listener
    public void onGpsStatusChanged(int event) {

        switch (event) {
            case GpsStatus.GPS_EVENT_FIRST_FIX:
                setText(gpsService.getString(R.string.status_first_fix));
                break;

            case GpsStatus.GPS_EVENT_SATELLITE_STATUS:

                GpsStatus status = gpsService.locationManager.getGpsStatus(null);

                int maxSatellites = status.getMaxSatellites();

                Iterator<GpsSatellite> it = status.getSatellites().iterator();
                int satellitesVisible = 0;
                int satellitesUsedInFix = 0;
                // Signal strength: the satellites in use, or all visible ones before a fix
                float usedSum = 0, usedBest = 0, visibleSum = 0, visibleBest = 0;
                int usedWithSignal = 0, visibleWithSignal = 0;

                while (it.hasNext() && satellitesVisible <= maxSatellites) {
                    GpsSatellite sat = it.next();
                    float snr = sat.getSnr();
                    if (snr > 0) {
                        visibleSum += snr;
                        visibleBest = Math.max(visibleBest, snr);
                        visibleWithSignal++;
                    }
                    if(sat.usedInFix()){
                        satellitesUsedInFix++;
                        if (snr > 0) {
                            usedSum += snr;
                            usedBest = Math.max(usedBest, snr);
                            usedWithSignal++;
                        }
                    }
                    satellitesVisible++;
                }
                if (usedWithSignal > 0) {
                    gpsService.signalAvg = usedSum / usedWithSignal;
                    gpsService.signalBest = usedBest;
                } else if (visibleWithSignal > 0) {
                    gpsService.signalAvg = visibleSum / visibleWithSignal;
                    gpsService.signalBest = visibleBest;
                } else {
                    gpsService.signalAvg = -1;
                    gpsService.signalBest = -1;
                }
                setText(gpsService.getString(R.string.status_satellites,
                        satellitesUsedInFix, satellitesVisible));
                break;

            case GpsStatus.GPS_EVENT_STARTED:
                setText("");
                break;

            case GpsStatus.GPS_EVENT_STOPPED:
                setText("");
                break;

        }
    }
}
