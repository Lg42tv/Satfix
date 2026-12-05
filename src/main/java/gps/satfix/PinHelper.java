package gps.satfix;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.widget.Toast;

import java.util.function.Consumer;

/**
 * Asks Android to add the Quick Settings tile or the home screen widget.
 * Newer Android versions show a system prompt. Older ones get step by step instructions.
 */
final class PinHelper {
    private PinHelper() {}

    static void requestAddTile(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Api33.requestAddTile(activity)) {
            return;
        }
        showInstructions(activity, R.string.add_tile_manual_title, R.string.add_tile_manual);
    }

    static void requestPinWidget(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Api26.requestPinWidget(activity)) {
            return;
        }
        showInstructions(activity, R.string.add_widget_manual_title, R.string.add_widget_manual);
    }

    static void showInstructions(Activity activity, int titleRes, int messageRes) {
        if (activity.isFinishing()) {
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(titleRes)
                .setMessage(messageRes)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private static final class Api33 {
        /** Returns true if the system prompt was requested. */
        static boolean requestAddTile(final Activity activity) {
            try {
                StatusBarManager manager = activity.getSystemService(StatusBarManager.class);
                if (manager == null) {
                    return false;
                }
                manager.requestAddTileService(
                        new ComponentName(activity, LockTileService.class),
                        activity.getString(R.string.tile_label),
                        Icon.createWithResource(activity, R.drawable.ic_gps_on),
                        activity.getMainExecutor(),
                        new Consumer<Integer>() {
                            @Override
                            public void accept(Integer result) {
                                // 0 = user said no, 1 = already added, 2 = added, below 0 = error
                                if (result == null || result < 0) {
                                    showInstructions(activity, R.string.add_tile_manual_title,
                                            R.string.add_tile_manual);
                                } else if (result == 1) {
                                    Toast.makeText(activity, R.string.add_tile_already,
                                            Toast.LENGTH_SHORT).show();
                                } else if (result == 2) {
                                    Toast.makeText(activity, R.string.add_tile_added,
                                            Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }

    @TargetApi(Build.VERSION_CODES.O)
    private static final class Api26 {
        /** Returns true if the launcher accepted the request (it shows its own prompt). */
        static boolean requestPinWidget(Activity activity) {
            try {
                AppWidgetManager manager = AppWidgetManager.getInstance(activity);
                if (manager == null || !manager.isRequestPinAppWidgetSupported()) {
                    return false;
                }
                return manager.requestPinAppWidget(
                        new ComponentName(activity, GpsWidgetProvider.class), null, null);
            } catch (Exception e) {
                return false;
            }
        }
    }
}
