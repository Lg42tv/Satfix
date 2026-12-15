package gps.satfix;

import android.content.Context;
import android.os.Build;

/** Tells the home screen widget and the Quick Settings tile that the lock state changed. */
final class LockState {
    /** Runtime state, excluded from backup (see res/xml/backup_rules.xml). */
    private static final String PREFS = "state";
    private static final String KEY_PENDING = "pendingStartTime";
    private static final String KEY_PROMPT_SHOWN = "promptShown";
    private static final String KEY_WIDGET_ON = "widgetShowsOn";
    /** How long a button press that needed GPS first stays valid. */
    private static final long PENDING_MAX_MS = 10 * 60000L;

    private LockState() {}

    /** Remembers that the user pressed Keep GPS Fix while GPS was off, to start it once GPS is on. */
    static void setPendingStart(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong(KEY_PENDING, System.currentTimeMillis()).apply();
    }

    static void clearPendingStart(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(KEY_PENDING).apply();
    }

    static boolean hasPendingStart(Context context) {
        long time = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_PENDING, 0);
        long age = System.currentTimeMillis() - time;
        return time > 0 && age >= 0 && age <= PENDING_MAX_MS;
    }

    /** True while the "turn off GPS" reminder is posted. */
    static void setPromptShown(Context context, boolean shown) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PROMPT_SHOWN, shown).apply();
    }

    static boolean isPromptShown(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_PROMPT_SHOWN, false);
    }

    /** What the home screen widget was last drawn as, to spot a stale "on" after a force close. */
    static void setWidgetShowsOn(Context context, boolean on) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_WIDGET_ON, on).apply();
    }

    static boolean widgetShowsOn(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_WIDGET_ON, false);
    }

    static void notifyChanged(Context context) {
        try {
            GpsWidgetProvider.updateAll(context);
        } catch (Exception e) {
            // Never let a widget problem affect the GPS service
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                LockTileService.requestUpdate(context);
            } catch (Exception e) {
                // The tile may not be added by the user, which is fine
            }
        }
    }
}
