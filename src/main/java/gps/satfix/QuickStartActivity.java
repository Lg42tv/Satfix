package gps.satfix;

import android.app.Activity;
import android.content.Intent;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

/**
 * Starts Keep GPS Fix for the Quick Settings tile without showing the app.
 *
 * Android only lets a location service start while the app has a visible window, so the
 * tile opens this fully transparent activity. It starts the service and closes itself,
 * and the user never sees the app. If the app has to ask something first (a permission,
 * or turning GPS on), it opens the app for that instead.
 */
public class QuickStartActivity extends Activity {
    /** Longest to wait for the service to come up before closing anyway. */
    private static final long MAX_WAIT_MS = 2000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long startedAt;

    private final Runnable waitForService = new Runnable() {
        @Override
        public void run() {
            if (GpsService.running || SystemClock.uptimeMillis() - startedAt >= MAX_WAIT_MS) {
                closeQuietly();
            } else {
                handler.postDelayed(this, 50);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (GpsService.running || !startLock()) {
            closeQuietly();
            return;
        }
        // Stay (invisibly) until the service is up, so the app still counts as in use
        // at the moment the service asks for the location
        startedAt = SystemClock.uptimeMillis();
        handler.post(waitForService);
    }

    /** True when the service was started, false when the app had to be opened instead or it failed. */
    private boolean startLock() {
        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        boolean gpsOn = locationManager != null
                && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        if (!GpsService.hasUserGrantedAllNecessaryPermissions(this) || !gpsOn) {
            // Needs the user (permission, or turning GPS on): the app asks for it
            Intent open = new Intent(this, MainActivity.class);
            open.setAction(MainActivity.ACTION_START_LOCK);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(open);
            return false;
        }
        try {
            LockTimer.startCountdown(this);
            Intent serviceIntent = new Intent(this, GpsService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
            return true;
        } catch (Exception e) {
            Toast.makeText(this, R.string.widget_failed, Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void closeQuietly() {
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(waitForService);
        super.onDestroy();
    }
}
