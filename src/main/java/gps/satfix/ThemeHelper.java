package gps.satfix;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

/** Stores the chosen mode (light, dark, black) and color palette and applies them to an Activity. */
public final class ThemeHelper {
    public static final int SYSTEM = 0;
    public static final int LIGHT = 1;
    public static final int DARK = 2;
    public static final int HIGH_CONTRAST = 3;

    /** Palette 0 is dynamic color (wallpaper, Android 12+). Palette n is PaletteData entry n - 1. */
    public static final int PALETTE_DYNAMIC = 0;
    private static final int DEFAULT_FIXED_PALETTE = 8; // Blue

    private static final String PREFS = "settings";
    private static final String KEY_THEME = "theme";
    private static final String KEY_PALETTE = "palette";

    private ThemeHelper() {}

    public static int get(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_THEME, SYSTEM);
    }

    public static void set(Context context, int theme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_THEME, theme).apply();
    }

    public static boolean isDynamicAvailable() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
    }

    public static int getPalette(Context context) {
        int fallback = isDynamicAvailable() ? PALETTE_DYNAMIC : DEFAULT_FIXED_PALETTE;
        int palette = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_PALETTE, fallback);
        if (palette < 0 || palette > PaletteData.NAMES.length
                || (palette == PALETTE_DYNAMIC && !isDynamicAvailable())) {
            return fallback;
        }
        return palette;
    }

    public static void setPalette(Context context, int palette) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_PALETTE, palette).apply();
        try {
            GpsWidgetProvider.updateAll(context); // the widget follows the palette
        } catch (Exception e) {
            // Never let a widget problem affect the settings screen
        }
    }

    public static boolean isNight(Context context) {
        switch (get(context)) {
            case LIGHT:
                return false;
            case DARK:
            case HIGH_CONTRAST:
                return true;
            default:
                int mode = context.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK;
                return mode == Configuration.UI_MODE_NIGHT_YES;
        }
    }

    /** Changes whenever the mode or the palette changes, so screens know to recreate. */
    public static int signature(Context context) {
        return get(context) * 100 + getPalette(context);
    }

    /** Call at the very start of onCreate(), before super.onCreate(). */
    public static void apply(Activity activity) {
        boolean night = isNight(activity);
        activity.setTheme(night ? R.style.ThemeDark : R.style.ThemeLight);
        int palette = getPalette(activity);
        int overlay;
        if (palette == PALETTE_DYNAMIC) {
            overlay = night ? R.style.PaletteDynamicDark : R.style.PaletteDynamicLight;
        } else {
            overlay = night ? PaletteData.DARK_STYLE[palette - 1]
                    : PaletteData.LIGHT_STYLE[palette - 1];
        }
        activity.getTheme().applyStyle(overlay, true);
        if (get(activity) == HIGH_CONTRAST) {
            activity.getTheme().applyStyle(R.style.OverlayBlack, true);
        }
    }

    /** The three preview colors (primary, secondary, tertiary) of a palette. */
    public static int[] swatch(Context context, int palette, boolean night) {
        if (palette == PALETTE_DYNAMIC && isDynamicAvailable()) {
            return dynamicSwatch(context, night);
        }
        int[][] table = night ? PaletteData.DARK_SWATCH : PaletteData.LIGHT_SWATCH;
        return table[palette - 1];
    }

    private static int[] dynamicSwatch(Context context, boolean night) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return PaletteData.LIGHT_SWATCH[DEFAULT_FIXED_PALETTE - 1];
        }
        return night
                ? new int[] {
                        context.getColor(android.R.color.system_accent1_200),
                        context.getColor(android.R.color.system_accent2_200),
                        context.getColor(android.R.color.system_accent3_200)}
                : new int[] {
                        context.getColor(android.R.color.system_accent1_600),
                        context.getColor(android.R.color.system_accent2_600),
                        context.getColor(android.R.color.system_accent3_600)};
    }

    /** Accent color for notifications, from the chosen palette. */
    public static int accentColor(Context context) {
        try {
            return swatch(context, getPalette(context), isNight(context))[0];
        } catch (Exception e) {
            return 0;
        }
    }

    public static int paletteName(int palette) {
        return palette == PALETTE_DYNAMIC
                ? R.string.palette_dynamic : PaletteData.NAMES[palette - 1];
    }
}
