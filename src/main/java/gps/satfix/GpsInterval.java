package gps.satfix;

import android.content.Context;

/** How often the lock asks GPS for a position (the "power mode" setting). */
final class GpsInterval {
    static final int[] SECONDS = {1, 5, 10, 15};
    static final int DEFAULT_SECONDS = 1;
    static final int MAX_SECONDS = 300; // custom values go up to 5 minutes
    private static final String PREFS = "settings";
    private static final String KEY = "gpsIntervalSeconds";

    private GpsInterval() {}

    static int getSeconds(Context context) {
        int value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY, DEFAULT_SECONDS);
        return value >= 1 && value <= MAX_SECONDS ? value : DEFAULT_SECONDS;
    }

    static boolean isPreset(int seconds) {
        for (int allowed : SECONDS) {
            if (allowed == seconds) return true;
        }
        return false;
    }

    static void setSeconds(Context context, int seconds) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY, seconds).apply();
    }

    static long getMillis(Context context) {
        return getSeconds(context) * 1000L;
    }
}
