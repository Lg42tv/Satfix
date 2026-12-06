package gps.satfix;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Keeps a screen's content clear of the status bar, the navigation bar and display cutouts.
 * Newer Android versions draw apps edge to edge, so without this the bottom of a scrolling
 * screen ends up under the navigation bar and cannot be scrolled into view.
 */
final class SystemBars {
    private SystemBars() {}

    /** Call right after setContentView(). The screen's root view must be the ScrollView. */
    static void apply(Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        View root = content.getChildAt(0);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
                            | WindowInsetsCompat.Type.mandatorySystemGestures());
            // The ScrollView clips to its padding, so scrolling now ends above the bar
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(root);
    }
}
