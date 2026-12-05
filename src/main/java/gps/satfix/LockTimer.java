package gps.satfix;

import android.content.Context;

/** Stores the auto-off timer choice and when the current lock should end. */
public final class LockTimer {
    private static final String PREFS = "settings";
    private static final String KEY_MINUTES = "timer_minutes";
    private static final String KEY_END_TIME = "timer_end_time";

    private LockTimer() {}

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
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_END_TIME, 0);
    }

    public static void setEndTime(Context context, long endTime) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong(KEY_END_TIME, endTime).apply();
    }

    /** Starts (or restarts) the countdown using the chosen duration. */
    public static void startCountdown(Context context) {
        int minutes = getMinutes(context);
        setEndTime(context, minutes > 0
                ? System.currentTimeMillis() + minutes * 60000L : 0);
    }

    public static void clearCountdown(Context context) {
        setEndTime(context, 0);
    }
}
