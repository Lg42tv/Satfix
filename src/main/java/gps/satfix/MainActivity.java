package gps.satfix;

import android.Manifest;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.util.Log;
import android.view.View;
import android.content.Intent;
import android.location.LocationManager;
import android.provider.Settings;
import android.content.DialogInterface;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    Handler handler = new Handler();
    Runnable runnable = () -> onTimer();
    int appliedTheme;
    public static final String ACTION_START_LOCK = "gps.satfix.START_LOCK";
    Runnable moveToBack = () -> moveTaskToBack(true);
    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        Boolean allGranted = true;
        for (int i = 0; i < grantResults.length; i++) {
            if (grantResults[i] == PackageManager.PERMISSION_DENIED) {
                allGranted = false;
            }
            Boolean granted = grantResults[i] == PackageManager.PERMISSION_GRANTED;
            Log.d("debug", permissions[i] + ": " + granted);
        }
        if (allGranted) {
            MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
            gpsSwitch.setChecked(true);
            gpsSwitchOnChange();
        }
    }
    boolean isServiceRunning() {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
            if (GpsService.class.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.apply(this);
        appliedTheme = ThemeHelper.signature(this);
        super.onCreate(savedInstanceState);

        IntentFilter gpsIntentFilter = new IntentFilter();
        gpsIntentFilter.addAction("GPS_STATUS");
        registerLocalReceiver(gpsStatusUpdateReceiver, gpsIntentFilter);

        IntentFilter permissionsIntentFilter = new IntentFilter();
        permissionsIntentFilter.addAction("PERMISSIONS_MISSING");
        registerLocalReceiver(permissionsReceiver, permissionsIntentFilter);

        IntentFilter timerIntentFilter = new IntentFilter();
        timerIntentFilter.addAction("GPS_TIMER_EXPIRED");
        registerLocalReceiver(timerExpiredReceiver, timerIntentFilter);

        IntentFilter stoppedIntentFilter = new IntentFilter();
        stoppedIntentFilter.addAction("GPS_STOPPED");
        registerLocalReceiver(serviceStoppedReceiver, stoppedIntentFilter);

        // GPS turned on or off (for example from the quick settings): start a waiting lock
        IntentFilter providersIntentFilter = new IntentFilter();
        providersIntentFilter.addAction(LocationManager.PROVIDERS_CHANGED_ACTION);
        registerLocalReceiver(providersChangedReceiver, providersIntentFilter);

        setContentView(R.layout.activity_main);
        setupAddButtons();
        setupSettingsButton();
        setupGpsEnabledSwitch();
        MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
        // The lock may already be running: started from the widget or the tile
        boolean lockRunning = GpsService.running;
        if (savedInstanceState != null || lockRunning) {
            // Restored after a theme change so the switch keeps its state
            gpsSwitch.setChecked(lockRunning || savedInstanceState.getBoolean("lockGps", false));
        }
        if (!lockRunning) {
            // Never run this for a lock that is already on: with the switch just
            // created it would see "off" and stop the lock when the app is opened
            gpsSwitchOnChange();
        }
        if (savedInstanceState != null) {
            String savedTitle = savedInstanceState.getString("title");
            String savedText = savedInstanceState.getString("text");
            setStatusTitle(savedTitle);
            String savedDetails = savedInstanceState.getString("details");
            setStats(savedText, savedDetails);
        }

        gpsSwitch.addOnCheckedChangeListener(new MaterialButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(MaterialButton button, boolean checked) {
                if (syncingLockSwitch) {
                    return; // only showing the real state, nothing to start or stop
                }
                gpsSwitchOnChange();
            }
        });

        onTimer();
        if (savedInstanceState == null) {
            handleLaunchIntent(getIntent());
        }
    }
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
    }
    // Started from the Quick Settings tile: turn the lock on, then get out of the way
    private void handleLaunchIntent(Intent intent) {
        if (intent == null || !ACTION_START_LOCK.equals(intent.getAction())) {
            return;
        }
        intent.setAction(null);
        MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
        if (!gpsSwitch.isChecked()) {
            gpsSwitch.setChecked(true);
        }
        if (gpsSwitch.isChecked() && GpsService.hasUserGrantedAllNecessaryPermissions(this)) {
            handler.postDelayed(moveToBack, 500);
        }
    }
    private void registerLocalReceiver(BroadcastReceiver receiver, IntentFilter filter) {
        // Android 14+ requires context-registered receivers to declare whether they
        // are exported. These broadcasts only come from our own GpsService.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
    }
    @Override
    protected void onResume() {
        super.onResume();
        if (ThemeHelper.signature(this) != appliedTheme) {
            recreate();
            return;
        }
        GpsPrompt.dismissIfGpsOff(this);
        GpsWidgetProvider.updateAll(this); // fixes a widget left on by a force close
        syncGpsSwitch();
        syncLockSwitch();
        startPendingLockIfGpsOn();
        StartBlockedNotice.cancel(this); // the app is open now, so the hint is out of date
        // If the user granted permissions in system settings and came back,
        // start the service that couldn't run before.
        MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
        if (gpsSwitch.isChecked() && !isServiceRunning()
                && GpsService.hasUserGrantedAllNecessaryPermissions(this)) {
            LockTimer.startCountdown(this);
            startService(new Intent(this, GpsService.class));
        }
    }
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
        outState.putBoolean("lockGps", gpsSwitch.isChecked());
        outState.putString("title", ((TextView) findViewById(R.id.title)).getText().toString());
        outState.putString("text", statsText);
        outState.putString("details", statsDetails);
    }
    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(runnable);
        handler.removeCallbacks(moveToBack);
        unregisterReceiver(serviceStoppedReceiver);
        unregisterReceiver(providersChangedReceiver);
        unregisterReceiver(gpsStatusUpdateReceiver);
        unregisterReceiver(permissionsReceiver);
        unregisterReceiver(timerExpiredReceiver);
    }
    public void gpsSwitchOnChange() {
        MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
        Intent serviceIntent = new Intent(this, GpsService.class);
        if (gpsSwitch.isChecked()) {
            if (!isGpsOn()) {
                // The lock only makes sense while GPS is on: ask the user to turn it on first
                gpsSwitch.setChecked(false);
                // Remember the press so the lock starts by itself once GPS is on
                LockState.setPendingStart(this);
                showTurnOnGpsDialog();
                return;
            }
            if (!GpsService.hasUserGrantedAllNecessaryPermissions(this)) {
                // Ask directly instead of waiting for the service to tell us
                askUserForPermissions();
                gpsSwitch.setChecked(false);
                return;
            }
            if (!isServiceRunning()) {
                LockTimer.startCountdown(this);
                startService(serviceIntent);
            }
        } else {
            LockTimer.clearCountdown(this);
            stopService(serviceIntent);
        }
        setStats("", "");
        TextView textViewTitle = findViewById(R.id.title);
        textViewTitle.setText("");
    }
    private boolean isGpsOn() {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }
    // GPS is on now and the user had pressed Keep GPS Fix earlier: start it
    private void startPendingLockIfGpsOn() {
        if (!LockState.hasPendingStart(this) || !isGpsOn()) {
            return;
        }
        LockState.clearPendingStart(this);
        MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
        if (!gpsSwitch.isChecked()) {
            gpsSwitch.setChecked(true);
        }
    }
    private final BroadcastReceiver providersChangedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncGpsSwitch();
            startPendingLockIfGpsOn();
        }
    };
    private void showTurnOnGpsDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.turn_on_gps_title)
                .setMessage(R.string.turn_on_gps_message)
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        LockState.clearPendingStart(MainActivity.this);
                    }
                })
                .setPositiveButton(R.string.turn_on_gps_action, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LockState.clearPendingStart(MainActivity.this);
                    }
                })
                .show();
    }
    void askUserForPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }

        ArrayList<String> permissions = new ArrayList<String>();
        permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            // Only on Android 10 (Q),
            // the permission dialog can include an 'Allow all the time'
            permissions.add(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { // Android 13+
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        requestPermissions(permissions.toArray(new String[0]), 0);
    }
    private final BroadcastReceiver gpsStatusUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncLockSwitch(); // a lock started from the widget or tile shows up right away
            setStatusTitle(intent.getExtras().getString("title"));
            setStats(intent.getExtras().getString("text"),
                    intent.getExtras().getString("details"));
        }
    };
    private final BroadcastReceiver permissionsReceiver =  new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            askUserForPermissions();
            MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
            gpsSwitch.setChecked(false);
        }
    };
    // The service stopped (notification Stop button, widget, tile or timer)
    private final BroadcastReceiver serviceStoppedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
            if (gpsSwitch.isChecked() && !GpsService.running) {
                gpsSwitch.setChecked(false);
            }
        }
    };
    private final BroadcastReceiver timerExpiredReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            MaterialButton gpsSwitch = findViewById(R.id.lockGpsToggle);
            gpsSwitch.setChecked(false);
            Toast.makeText(MainActivity.this, R.string.timer_expired, Toast.LENGTH_LONG).show();
        }
    };

    // ----- Auto-off timer countdown (the timer itself is chosen in Settings) -----
    private void updateTimerRemaining() {
        TextView remainingView = findViewById(R.id.timerRemaining);
        long pausedLeft = LockTimer.getPausedRemaining(this);
        long endTime = LockTimer.getEndTime(this);
        long remaining = pausedLeft > 0 ? pausedLeft : endTime - System.currentTimeMillis();
        if ((pausedLeft > 0 || endTime > 0) && remaining > 0) {
            long totalSeconds = (remaining + 999) / 1000;
            long hours = totalSeconds / 3600;
            long minutes = (totalSeconds % 3600) / 60;
            long seconds = totalSeconds % 60;
            String time = hours > 0
                    ? String.format("%d:%02d:%02d", hours, minutes, seconds)
                    : String.format("%d:%02d", minutes, seconds);
            remainingView.setText(getString(
                    pausedLeft > 0 ? R.string.timer_remaining_paused : R.string.timer_remaining, time));
        } else {
            remainingView.setText("");
        }
    }

    // ----- Keep GPS Fix card: show the lock as on when it was started elsewhere -----
    private boolean syncingLockSwitch = false;
    private void syncLockSwitch() {
        MaterialButton lockSwitch = findViewById(R.id.lockGpsToggle);
        if (GpsService.running && !lockSwitch.isChecked()) {
            syncingLockSwitch = true;
            lockSwitch.setChecked(true);
            syncingLockSwitch = false;
        }
    }

    // ----- GPS on/off switch (reflects the system setting) -----
    private boolean syncingGpsSwitch = false;
    private void syncGpsSwitch() {
        MaterialButton gpsEnabledSwitch = findViewById(R.id.gpsEnabledToggle);
        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        boolean enabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        if (gpsEnabledSwitch.isChecked() != enabled) {
            syncingGpsSwitch = true;
            gpsEnabledSwitch.setChecked(enabled);
            syncingGpsSwitch = false;
        }
    }
    private void setupGpsEnabledSwitch() {
        MaterialButton gpsEnabledSwitch = findViewById(R.id.gpsEnabledToggle);
        syncGpsSwitch();
        gpsEnabledSwitch.addOnCheckedChangeListener(new MaterialButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(MaterialButton button, boolean checked) {
                if (syncingGpsSwitch) {
                    return;
                }
                // Android doesn't let apps turn location on or off, so snap the switch
                // back to the real state and open the system location settings.
                syncGpsSwitch();
                startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            }
        });
    }
    private void setStatusTitle(String title) {
        // The GPS switch already shows enabled/disabled, and "Getting GPS fix" is gone
        // too quickly to read, so hide those messages
        TextView textViewTitle = findViewById(R.id.title);
        if (title == null || title.equalsIgnoreCase(getString(R.string.status_gps_enabled))
                || title.equalsIgnoreCase(getString(R.string.status_gps_disabled))
                || title.equalsIgnoreCase(getString(R.string.status_getting_fix))) {
            textViewTitle.setText("");
        } else {
            textViewTitle.setText(title);
        }
    }

    // ----- Stats card: one row per stat with a line between them -----
    private String statsText = "";
    private String statsDetails = "";
    private String renderedStats = null;

    private void setStats(String text, String details) {
        statsText = text == null ? "" : text;
        statsDetails = details == null ? "" : details;
        renderStats();
    }

    private void renderStats() {
        String key = statsText + "\u0000" + statsDetails;
        if (key.equals(renderedStats)) {
            return; // nothing changed
        }
        renderedStats = key;
        LinearLayout card = findViewById(R.id.statsCard);
        card.removeAllViews();
        List<String> rows = new ArrayList<>();
        if (!statsText.isEmpty()) {
            rows.add(statsText);
        }
        for (String line : statsDetails.split("\n")) {
            if (!line.isEmpty()) {
                rows.add(line);
            }
        }
        if (rows.isEmpty()) {
            card.setVisibility(View.GONE);
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                getLayoutInflater().inflate(R.layout.item_stat_divider, card, true);
            }
            TextView row = (TextView) getLayoutInflater().inflate(R.layout.item_stat_row, card, false);
            row.setText(rows.get(i));
            if (i == 0 && !statsText.isEmpty()) {
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20); // the satellites line
            }
            card.addView(row);
        }
        card.setVisibility(View.VISIBLE);
    }

    // ----- Settings gear (top left) -----
    private void setupSettingsButton() {
        ImageView gear = findViewById(R.id.settingsButton);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            gear.setImageResource(R.drawable.ic_settings);
        } else {
            gear.setImageResource(android.R.drawable.ic_menu_preferences);
        }
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
    }

    // ----- Add tile / widget buttons -----
    private void setupAddButtons() {
        View tileButton = findViewById(R.id.addTileButton);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            // Quick Settings tiles need Android 7.0
            tileButton.setVisibility(View.GONE);
        } else {
            tileButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    PinHelper.requestAddTile(MainActivity.this);
                }
            });
        }
        findViewById(R.id.addWidgetButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PinHelper.requestPinWidget(MainActivity.this);
            }
        });
    }

    public void onTimer() {
        updateTimerRemaining();
        syncGpsSwitch();
        syncLockSwitch();
        handler.postAtTime(runnable, System.currentTimeMillis() + 1000);
        handler.postDelayed(runnable, 1000);
    }
}
