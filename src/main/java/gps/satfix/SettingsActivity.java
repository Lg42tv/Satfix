package gps.satfix;

import android.content.DialogInterface;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

/** Settings screen: reminders, power mode, low battery auto off, lock timer, mode and palette. */
public class SettingsActivity extends AppCompatActivity {
    static final int[] TIMER_PRESETS = {0, 5, 10, 15, 30, 45, 60, 180, 360};
    int timerSelectedIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        SystemBars.apply(this);

        ImageView back = findViewById(R.id.backButton);
        back.setImageResource(R.drawable.ic_back);
        ((ImageView) findViewById(R.id.timerIcon)).setImageResource(R.drawable.ic_timer);
        ((ImageView) findViewById(R.id.themeIcon)).setImageResource(R.drawable.ic_palette);
        ((ImageView) findViewById(R.id.modeIcon)).setImageResource(R.drawable.ic_dark_mode);
        ((ImageView) findViewById(R.id.powerIcon)).setImageResource(R.drawable.ic_power);
        ((ImageView) findViewById(R.id.batteryIcon)).setImageResource(R.drawable.ic_battery);
        ((ImageView) findViewById(R.id.chargingIcon)).setImageResource(R.drawable.ic_battery_charging);
        ((ImageView) findViewById(R.id.promptIcon)).setImageResource(R.drawable.ic_notifications);
        ((ImageView) findViewById(R.id.aboutIcon)).setImageResource(R.drawable.ic_info);
        ((ImageView) findViewById(R.id.aboutChevron)).setImageResource(R.drawable.ic_chevron_right);
        findViewById(R.id.aboutRow).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, AboutActivity.class));
            }
        });
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        setupPromptSwitch();
        setupStopLockSwitch();
        setupPowerMode();
        setupBatteryOption();
        setupChargingSwitch();
        setupTimerDropdown();
        setupModeDropdown();
        setupPalettes();
    }

    private void setupPromptSwitch() {
        MaterialSwitch promptSwitch = findViewById(R.id.promptDisableGpsToggle);
        promptSwitch.setChecked(GpsPrompt.isEnabled(this));
        promptSwitch.setOnCheckedChangeListener((button, checked) ->
                GpsPrompt.setEnabled(SettingsActivity.this, checked));
    }

    private void setupStopLockSwitch() {
        MaterialSwitch stopSwitch = findViewById(R.id.promptStopLockToggle);
        final ImageView stopIcon = findViewById(R.id.promptStopIcon);
        boolean enabled = GpsPrompt.isStopLockEnabled(this);
        stopSwitch.setChecked(enabled);
        // Satellite icon, with a slash through it when the option is off
        stopIcon.setImageResource(enabled ? R.drawable.ic_sat_on : R.drawable.ic_sat_off);
        stopSwitch.setOnCheckedChangeListener((button, checked) -> {
            GpsPrompt.setStopLockEnabled(SettingsActivity.this, checked);
            stopIcon.setImageResource(checked ? R.drawable.ic_sat_on : R.drawable.ic_sat_off);
        });
    }

    // ----- Power mode: how often the lock asks GPS for a position -----
    private int powerSelectedIndex = -1;

    private void setupPowerMode() {
        final MaterialAutoCompleteTextView dropdown = findViewById(R.id.powerModeDropdown);
        refreshPowerMode();
        dropdown.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position == powerSelectedIndex) {
                    return; // no change
                }
                if (position == parent.getCount() - 1) {
                    showCustomPowerDialog();
                } else if (position < GpsInterval.SECONDS.length) {
                    chooseSeconds(GpsInterval.SECONDS[position]);
                }
            }
        });
    }

    private void chooseSeconds(final int seconds) {
        if (seconds == GpsInterval.getSeconds(this)) {
            refreshPowerMode();
            return;
        }
        if (seconds == GpsInterval.DEFAULT_SECONDS) {
            applyPowerMode(seconds);
            return;
        }
        // Warn before choosing something slower than the default
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.power_mode_warning_title)
                .setMessage(getString(R.string.power_mode_warning_message, seconds))
                .setPositiveButton(getString(R.string.power_mode_warning_confirm, seconds),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                applyPowerMode(seconds);
                            }
                        })
                .setNegativeButton(android.R.string.cancel,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                refreshPowerMode();
                            }
                        })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        refreshPowerMode();
                    }
                })
                .show();
    }

    private void showCustomPowerDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_custom_power, null);
        final TextInputEditText input = content.findViewById(R.id.customPowerInput);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.power_mode_custom_title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int seconds = 0;
                        try {
                            seconds = Integer.parseInt(String.valueOf(input.getText()).trim());
                        } catch (NumberFormatException e) {
                            // handled below
                        }
                        if (seconds < 1 || seconds > GpsInterval.MAX_SECONDS) {
                            Toast.makeText(SettingsActivity.this, R.string.power_mode_invalid,
                                    Toast.LENGTH_LONG).show();
                            refreshPowerMode();
                        } else {
                            chooseSeconds(seconds);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        refreshPowerMode();
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        refreshPowerMode();
                    }
                })
                .show();
    }

    private void refreshPowerMode() {
        MaterialAutoCompleteTextView dropdown = findViewById(R.id.powerModeDropdown);
        TextView warning = findViewById(R.id.powerModeWarning);
        List<String> items = new ArrayList<String>();
        int selected = 0;
        int current = GpsInterval.getSeconds(this);
        for (int i = 0; i < GpsInterval.SECONDS.length; i++) {
            int seconds = GpsInterval.SECONDS[i];
            items.add(seconds == GpsInterval.DEFAULT_SECONDS
                    ? getString(R.string.power_mode_normal)
                    : getString(R.string.power_mode_saver, seconds));
            if (seconds == current) selected = i;
        }
        if (!GpsInterval.isPreset(current)) {
            items.add(getString(R.string.power_mode_custom_current, current));
            selected = items.size() - 1;
        }
        items.add(getString(R.string.power_mode_custom));
        powerSelectedIndex = selected;
        dropdown.setAdapter(new DropdownAdapter(this, items));
        dropdown.setText(items.get(selected), false);
        if (current == GpsInterval.DEFAULT_SECONDS) {
            warning.setVisibility(View.GONE);
        } else {
            warning.setText(getString(R.string.power_mode_inline_warning, current));
            warning.setVisibility(View.VISIBLE);
        }
    }

    private void applyPowerMode(int seconds) {
        GpsInterval.setSeconds(this, seconds);
        if (GpsService.running) {
            // Tell the running lock to use the new rate right away
            startService(new Intent(this, GpsService.class)
                    .setAction(GpsService.ACTION_REFRESH_INTERVAL));
        }
        refreshPowerMode();
    }

    // ----- Charging-aware: hold the auto-off timer while the phone is charging -----
    private void setupChargingSwitch() {
        MaterialSwitch chargingSwitch = findViewById(R.id.pauseTimerChargingToggle);
        chargingSwitch.setChecked(BatteryGuard.isPauseTimerWhileCharging(this));
        chargingSwitch.setOnCheckedChangeListener((button, checked) -> {
            BatteryGuard.setPauseTimerWhileCharging(SettingsActivity.this, checked);
            refreshRunningTimer();
        });
    }

    // ----- Auto off on low battery (dropdown: Off, a battery level or custom) -----
    private int batterySelectedIndex = -1;

    private boolean isPresetPercent(int percent) {
        return percent >= BatteryGuard.PRESET_MIN_PERCENT
                && percent <= BatteryGuard.PRESET_MAX_PERCENT && percent % 5 == 0;
    }

    private void setupBatteryOption() {
        MaterialAutoCompleteTextView dropdown = findViewById(R.id.lowBatteryDropdown);
        refreshBatteryDropdown();
        dropdown.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position == batterySelectedIndex) {
                    return; // no change
                }
                int presets = (BatteryGuard.PRESET_MAX_PERCENT - BatteryGuard.PRESET_MIN_PERCENT) / 5 + 1;
                if (position == 0) {
                    BatteryGuard.setEnabled(SettingsActivity.this, false);
                    refreshBatteryDropdown();
                } else if (position == parent.getCount() - 1) {
                    showCustomBatteryDialog();
                } else if (position <= presets) {
                    BatteryGuard.setEnabled(SettingsActivity.this, true);
                    BatteryGuard.setPercent(SettingsActivity.this,
                            BatteryGuard.PRESET_MIN_PERCENT + (position - 1) * 5);
                    refreshBatteryDropdown();
                }
            }
        });
    }

    private void refreshBatteryDropdown() {
        MaterialAutoCompleteTextView dropdown = findViewById(R.id.lowBatteryDropdown);
        List<String> items = new ArrayList<String>();
        items.add(getString(R.string.low_battery_off_choice));
        for (int p = BatteryGuard.PRESET_MIN_PERCENT; p <= BatteryGuard.PRESET_MAX_PERCENT; p += 5) {
            items.add(getString(R.string.low_battery_level, p));
        }
        int saved = BatteryGuard.getPercent(this);
        int selected = 0;
        if (BatteryGuard.isEnabled(this)) {
            if (isPresetPercent(saved)) {
                selected = (saved - BatteryGuard.PRESET_MIN_PERCENT) / 5 + 1;
            } else {
                items.add(getString(R.string.low_battery_custom_current, saved));
                selected = items.size() - 1;
            }
        }
        items.add(getString(R.string.low_battery_custom));
        batterySelectedIndex = selected;
        dropdown.setAdapter(new DropdownAdapter(this, items));
        dropdown.setText(items.get(selected), false);
    }

    private void showCustomBatteryDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_custom_battery, null);
        final TextInputEditText input = content.findViewById(R.id.customBatteryInput);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.low_battery_custom_title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int percent = 0;
                        try {
                            percent = Integer.parseInt(String.valueOf(input.getText()).trim());
                        } catch (NumberFormatException e) {
                            // handled below
                        }
                        if (percent < BatteryGuard.MIN_PERCENT || percent > BatteryGuard.MAX_PERCENT) {
                            Toast.makeText(SettingsActivity.this, R.string.low_battery_invalid,
                                    Toast.LENGTH_LONG).show();
                        } else {
                            BatteryGuard.setEnabled(SettingsActivity.this, true);
                            BatteryGuard.setPercent(SettingsActivity.this, percent);
                        }
                        refreshBatteryDropdown();
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        refreshBatteryDropdown();
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        refreshBatteryDropdown();
                    }
                })
                .show();
    }

    // ----- Auto-off timer (turn off lock after) -----
    private boolean isCustomMinutes(int minutes) {
        for (int preset : TIMER_PRESETS) {
            if (preset == minutes) return false;
        }
        return true;
    }

    private void setupTimerDropdown() {
        MaterialAutoCompleteTextView dropdown = findViewById(R.id.timerDropdown);
        refreshTimerDropdown();
        dropdown.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position == timerSelectedIndex) {
                    return; // no change
                }
                if (position == parent.getCount() - 1) {
                    showCustomTimerDialog();
                } else if (position < TIMER_PRESETS.length) {
                    applyTimerMinutes(TIMER_PRESETS[position]);
                }
            }
        });
    }

    private void refreshTimerDropdown() {
        MaterialAutoCompleteTextView dropdown = findViewById(R.id.timerDropdown);
        int minutes = LockTimer.getMinutes(this);
        List<String> items = new ArrayList<String>();
        for (int preset : TIMER_PRESETS) {
            if (preset == 0) {
                items.add(getString(R.string.timer_never));
            } else if (preset < 60) {
                items.add(getString(R.string.timer_minutes, preset));
            } else if (preset == 60) {
                items.add(getString(R.string.timer_hour));
            } else {
                items.add(getString(R.string.timer_hours, preset / 60));
            }
        }
        int selected = 0;
        for (int i = 0; i < TIMER_PRESETS.length; i++) {
            if (TIMER_PRESETS[i] == minutes) selected = i;
        }
        if (isCustomMinutes(minutes)) {
            items.add(getString(R.string.timer_custom_current, minutes));
            selected = items.size() - 1;
        }
        items.add(getString(R.string.timer_custom));
        timerSelectedIndex = selected;
        dropdown.setAdapter(new DropdownAdapter(this, items));
        dropdown.setText(items.get(selected), false);
    }

    /** Tells a running lock to pick up a changed timer or charging option right away. */
    private void refreshRunningTimer() {
        if (GpsService.running) {
            startService(new Intent(this, GpsService.class)
                    .setAction(GpsService.ACTION_REFRESH_TIMER));
        }
    }

    private void applyTimerMinutes(int minutes) {
        LockTimer.setMinutes(this, minutes);
        if (GpsService.running) {
            LockTimer.startCountdown(this); // restart the countdown with the new value
            refreshRunningTimer();
        }
        refreshTimerDropdown();
        if (minutes > 0) {
            askForExactAlarmIfNeeded();
        }
    }

    /** Android 12+: explains why exact alarms help and opens the system screen to allow them. */
    private void askForExactAlarmIfNeeded() {
        if (!LockTimer.needsExactAlarmPermission(this)) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.exact_alarm_title)
                .setMessage(R.string.exact_alarm_message)
                .setPositiveButton(R.string.exact_alarm_open, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                            return;
                        }
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (ActivityNotFoundException e) {
                            // No settings screen to open: the timer still works, a little late
                        }
                    }
                })
                .setNegativeButton(R.string.exact_alarm_later, null)
                .show();
    }

    private void showCustomTimerDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_custom_timer, null);
        final TextInputEditText input = content.findViewById(R.id.customTimerInput);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.timer_custom_title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int minutes = 0;
                        try {
                            minutes = Integer.parseInt(String.valueOf(input.getText()).trim());
                        } catch (NumberFormatException e) {
                            // handled below
                        }
                        if (minutes < 1 || minutes > 1440) {
                            Toast.makeText(SettingsActivity.this, R.string.timer_invalid,
                                    Toast.LENGTH_LONG).show();
                            refreshTimerDropdown();
                        } else {
                            applyTimerMinutes(minutes);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        refreshTimerDropdown();
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        refreshTimerDropdown();
                    }
                })
                .show();
    }

    // ----- Mode dropdown (system, light, dark, high contrast dark) -----
    private void setupModeDropdown() {
        MaterialAutoCompleteTextView dropdown = findViewById(R.id.themeDropdown);
        // The order matches the ThemeHelper values: system, light, dark, high contrast dark
        List<String> items = new ArrayList<String>();
        items.add(getString(R.string.theme_system));
        items.add(getString(R.string.theme_light));
        items.add(getString(R.string.theme_dark));
        items.add(getString(R.string.theme_high_contrast));
        dropdown.setAdapter(new DropdownAdapter(this, items));
        dropdown.setText(items.get(ThemeHelper.get(this)), false);
        dropdown.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position != ThemeHelper.get(SettingsActivity.this)) {
                    ThemeHelper.set(SettingsActivity.this, position);
                    recreate();
                }
            }
        });
    }

    // ----- Color palettes: a row of round previews -----
    private void setupPalettes() {
        LinearLayout container = findViewById(R.id.paletteContainer);
        TextView nameView = findViewById(R.id.paletteName);
        boolean night = ThemeHelper.isNight(this);
        int selected = ThemeHelper.getPalette(this);
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(56 * density);
        int margin = Math.round(12 * density);
        for (int palette = 0; palette <= PaletteData.NAMES.length; palette++) {
            if (palette == ThemeHelper.PALETTE_DYNAMIC && !ThemeHelper.isDynamicAvailable()) {
                continue; // dynamic color needs Android 12
            }
            final int index = palette;
            String name = getString(ThemeHelper.paletteName(palette));
            PaletteSwatchView swatch = new PaletteSwatchView(
                    this, ThemeHelper.swatch(this, palette, night), palette == selected);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMarginEnd(margin);
            swatch.setLayoutParams(params);
            swatch.setContentDescription(name);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (index != ThemeHelper.getPalette(SettingsActivity.this)) {
                        ThemeHelper.setPalette(SettingsActivity.this, index);
                        recreate();
                    }
                }
            });
            container.addView(swatch);
        }
        nameView.setText(ThemeHelper.paletteName(selected));
    }
}
