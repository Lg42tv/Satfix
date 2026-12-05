package gps.satfix;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

/** Option to turn the lock off automatically when the battery gets low. */
final class BatteryGuard {
    static final int MIN_PERCENT = 1;
    static final int MAX_PERCENT = 99;
    static final int PRESET_MIN_PERCENT = 5;
    static final int PRESET_MAX_PERCENT = 40;
    static final int DEFAULT_PERCENT = 15;
    private static final String PREFS = "settings";
    private static final String KEY_ENABLED = "lowBatteryOff";
    private static final String KEY_PERCENT = "lowBatteryPercent";
    private static final String KEY_PAUSE_TIMER_CHARGING = "pauseTimerWhileCharging";

    private BatteryGuard() {}

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static int getPercent(Context context) {
        int p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_PERCENT, DEFAULT_PERCENT);
        return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, p));
    }

    static void setPercent(Context context, int percent) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_PERCENT, percent).apply();
    }

    /** Option: hold the auto-off timer while the phone is charging. Off by default. */
    static boolean isPauseTimerWhileCharging(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_PAUSE_TIMER_CHARGING, false);
    }

    static void setPauseTimerWhileCharging(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PAUSE_TIMER_CHARGING, enabled).apply();
    }

    /** True when the phone is connected to a charger (AC, USB or wireless). */
    static boolean isPluggedIn(Context context) {
        Intent battery = context.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    /** True when the auto-off timer should be held: the option is on and the phone is charging. */
    static boolean shouldPauseTimer(Context context) {
        return isPauseTimerWhileCharging(context) && isPluggedIn(context);
    }

    /** True when the option is on, the battery is at or below the chosen level and not charging. */
    static boolean shouldStop(Context context) {
        if (!isEnabled(context)) {
            return false;
        }
        Intent battery = context.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null) {
            return false;
        }
        if (battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
            return false;
        }
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level < 0 || scale <= 0) {
            return false;
        }
        return level * 100 / scale <= getPercent(context);
    }
}
