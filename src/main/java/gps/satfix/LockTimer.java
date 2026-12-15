package gps.satfix;

import android.app.AlarmManager;
import android.content.Context;
import android.os.Build;

/** Stores the auto-off timer choice and when the current lock should end. */
public final class LockTimer {
    /** User choice, safe to back up and restore. */
    private static final String PREFS = "settings";
    /** Running countdown, excluded from backup (see res/xml/backup_rules.xml). */
    private static final String STATE = "state";
    private static final String KEY_MINUTES = "timer_minutes";
    private static final String KEY_END_TIME = "timer_end_time";
    private static final String KEY_PAUSED = "timer_paused_remaining";

    private LockTimer() {}

    /** True on Android 12+ when the user has not allowed exact alarms for this app. */
    public static boolean needsExactAlarmPermission(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return false;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return am != null && !am.canScheduleExactAlarms();
    }

    /** Chosen duration in minutes, 0 means never turn off automatically. */
    public static int getMinutes(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_MINUTES, 0);
    }

    public static void setMinutes(Context context, int minutes) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_MINUTES, minutes).apply();
    }

    /** Wall-clock time (ms) when the lock should stop, 0 means no timer running. */
    public static long getEndTime(Context context) {
        return context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
                .getLong(KEY_END_TIME, 0);
    }

    public static void setEndTime(Context context, long endTime) {
        context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
                .edit().putLong(KEY_END_TIME, endTime).apply();
    }

    /**
     * Time (ms) left on a countdown that is on hold because the phone is charging,
     * 0 when the countdown is not paused. While paused the end time is 0.
     */
    public static long getPausedRemaining(Context context) {
        return context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
                .getLong(KEY_PAUSED, 0);
    }

    public static void setPausedRemaining(Context context, long remaining) {
        context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
                .edit().putLong(KEY_PAUSED, remaining).apply();
    }

    /** Starts (or restarts) the countdown using the chosen duration. */
    public static void startCountdown(Context context) {
        int minutes = getMinutes(context);
        context.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit()
                .putLong(KEY_END_TIME, minutes > 0
                        ? System.currentTimeMillis() + minutes * 60000L : 0)
                .putLong(KEY_PAUSED, 0)
                .apply();
    }

    public static void clearCountdown(Context context) {
        context.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit()
                .putLong(KEY_END_TIME, 0)
                .putLong(KEY_PAUSED, 0)
                .apply();
    }
}
