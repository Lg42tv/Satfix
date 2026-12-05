package gps.satfix;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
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

@SuppressLint("MissingPermission")
public class GpsService extends Service {
    public String notificationText = "";
    public String notificationTitle = "Getting GPS fix";
    final int NOTIFICATION_ID = 1;
    public static final String ACTION_STOP = "gps.satfix.ACTION_STOP";
    public static final String ACTION_ADD_10 = "gps.satfix.ACTION_ADD_10";
    public static final String ACTION_REFRESH_INTERVAL = "gps.satfix.ACTION_REFRESH_INTERVAL";
    /** True while the lock is really running, used by the widget, tile and screen. */
    public static volatile boolean running = false;
    long startElapsed = 0;
    long ttffMs = -1;
    long lastFixTime = 0;
    float accuracy = -1;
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
        if (ACTION_ADD_10.equals(action)) {
            long endTime = LockTimer.getEndTime(this);
            if (endTime > 0) {
                LockTimer.setEndTime(this, endTime + 10 * 60000L);
                updateNotification();
            }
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
            return START_STICKY; // already running
        }
        Toast.makeText(this, "Service Started", Toast.LENGTH_LONG).show();
        startElapsed = SystemClock.elapsedRealtime();
        ttffMs = -1;
        lastFixTime = 0;
        accuracy = -1;
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        locationListener = new MyLocationListener(this);
        locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                GpsInterval.getMillis(this), 0,
                locationListener);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            locationManager.addGpsStatusListener(locationListener);
        } else { // Android 11+
            locationManager.registerGnssStatusCallback(getMainExecutor(),
                    new GnssStatus.Callback() {
                @Override
                public void onStarted() {
                    super.onStarted();
                    locationListener.setTitle("GPS Enabled");
                }
                @Override
                public void onStopped() {
                    super.onStopped();
                    locationListener.setTitle("GPS Disabled");
                    locationListener.setText("");
                }
                @Override
                public void onFirstFix(int ttffMillis) {
                    super.onFirstFix(ttffMillis);
                    ttffMs = ttffMillis;
                    locationListener.setTitle("GPS Fixed");
                }
                @Override
                public void onSatelliteStatusChanged(GnssStatus status) {
                    int satellitesVisible = status.getSatelliteCount();
                    int satellitesUsedInFix = 0;
                    for (int i = 0; i < satellitesVisible; i++) {
                        if (status.usedInFix(i)) {
                            satellitesUsedInFix++;
                        }
                    }

                    locationListener.setText("Satellites used: " +
                            satellitesUsedInFix + " of " + satellitesVisible);
                }
            });
        }

        // Start watching the auto-off timer (also handles a timer that
        // expired while the service was being restarted)
        timerHandler.removeCallbacks(timerCheck);
        timerHandler.post(timerCheck);

        // We want this service to continue running until it is explicitly
        // stopped, so return sticky.
        return START_STICKY;
    }
    private boolean isShutdown = false;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerCheck = new Runnable() {
        @Override
        public void run() {
            if (BatteryGuard.shouldStop(GpsService.this)) {
                LockTimer.clearCountdown(GpsService.this);
                Toast.makeText(GpsService.this, R.string.low_battery_off, Toast.LENGTH_LONG).show();
                stopSelf();
                return;
            }
            long endTime = LockTimer.getEndTime(GpsService.this);
            long now = System.currentTimeMillis();
            if (endTime > 0 && now >= endTime) {
                LockTimer.clearCountdown(GpsService.this);
                Intent intent = new Intent();
                intent.setAction("GPS_TIMER_EXPIRED");
                intent.setPackage(getPackageName());
                sendBroadcast(intent);
                stopSelf();
                return;
            }
            long delay = 5000;
            if (endTime > 0) {
                delay = Math.max(500, Math.min(5000, endTime - now));
                updateNotification(); // refresh the time left
            }
            timerHandler.postDelayed(this, delay);
        }
    };
    @Override
    public void onDestroy() {
        boolean wasRunning = running;
        running = false;
        timerHandler.removeCallbacks(timerCheck);
        isShutdown = true;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && locationListener != null) {
            locationManager.removeGpsStatusListener(locationListener);
        }
        if (locationManager != null) {
            locationManager.removeUpdates(locationListener);
            Toast.makeText(this, "Service Stopped", Toast.LENGTH_SHORT).show();
        }
        //locationManager.unregisterGnssStatusCallback();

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
        long endTime = LockTimer.getEndTime(this);
        long remaining = endTime - System.currentTimeMillis();
        if (endTime <= 0 || remaining <= 0) {
            return "";
        }
        if (remaining < 60000) {
            return getString(R.string.notif_left_sec, (remaining + 999) / 1000);
        }
        long minutes = (remaining + 59999) / 60000;
        if (minutes >= 60) {
            return getString(R.string.notif_left_hm, minutes / 60, minutes % 60);
        }
        return getString(R.string.notif_left_min, minutes);
    }
    String buildDetails() {
        StringBuilder details = new StringBuilder();
        if (accuracy >= 0) {
            details.append(getString(R.string.details_accuracy, Math.round(accuracy)));
        }
        if (lastFixTime > 0) {
            if (details.length() > 0) details.append('\n');
            details.append(getString(R.string.details_last_fix,
                    DateFormat.getTimeFormat(this).format(new Date(lastFixTime))));
        }
        if (ttffMs >= 0) {
            if (details.length() > 0) details.append('\n');
            details.append(getString(R.string.details_ttff, ttffMs / 1000f));
        }
        return details.toString();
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
            LockState.notifyChanged(this);
        } catch (IllegalStateException | SecurityException e) {
            // Android 12+ refuses to start a location foreground service from the
            // background (e.g. when the system restarts it), or without permission.
            foregroundFailed = true;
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
                    new NotificationChannel("gps_fix", "GPS Fix",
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
        if (LockTimer.getEndTime(this) > 0) {
            notificationBuilder.addAction(android.R.drawable.ic_menu_add,
                    getString(R.string.action_add_10), serviceActionIntent(ACTION_ADD_10, 2));
        }
        return notificationBuilder
                .setSmallIcon(R.drawable.ic_gps_on)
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
            setTitle("GPS Fixed");
        }
    }
    public void onProviderDisabled(String provider) {
        setTitle(provider.toUpperCase() + " disabled");
        if (LocationManager.GPS_PROVIDER.equals(provider)
                && GpsPrompt.isStopLockEnabled(gpsService)) {
            // GPS was turned off: turn Keep GPS Fix off too
            gpsService.stopBecauseGpsOff();
        }
    }
    public void onProviderEnabled(String provider) {
        setTitle(provider.toUpperCase() + " enabled");
    }
    public void onStatusChanged(String provider, int status, Bundle extras) {
        provider = provider.toUpperCase();
        if (status == LocationProvider.OUT_OF_SERVICE) {
            setTitle(provider + " is out of service");
        }

        if (status == LocationProvider.AVAILABLE) {
            setTitle(provider + " is available");
        }

        if (status == LocationProvider.TEMPORARILY_UNAVAILABLE) {
            setTitle(provider + " is temporarily unavailable");
        }
    }

    // From interface: GpsStatus.Listener
    public void onGpsStatusChanged(int event) {

        switch (event) {
            case GpsStatus.GPS_EVENT_FIRST_FIX:
                setText("First fix");
                break;

            case GpsStatus.GPS_EVENT_SATELLITE_STATUS:

                GpsStatus status = gpsService.locationManager.getGpsStatus(null);

                int maxSatellites = status.getMaxSatellites();

                Iterator<GpsSatellite> it = status.getSatellites().iterator();
                int satellitesVisible = 0;
                int satellitesUsedInFix = 0;

                while (it.hasNext() && satellitesVisible <= maxSatellites) {
                    GpsSatellite sat = it.next();
                    if(sat.usedInFix()){
                        satellitesUsedInFix++;
                    }
                    satellitesVisible++;
                }
                setText("Satellites used: " +
                        satellitesUsedInFix + " of " + satellitesVisible);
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
