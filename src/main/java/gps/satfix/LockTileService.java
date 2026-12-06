package gps.satfix;

import android.annotation.TargetApi;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile that shows and toggles the GPS fix. */
@TargetApi(Build.VERSION_CODES.N)
public class LockTileService extends TileService {

    static void requestUpdate(Context context) {
        TileService.requestListeningState(context,
                new ComponentName(context, LockTileService.class));
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile(GpsService.running);
    }

    @Override
    public void onClick() {
        super.onClick();
        if (GpsService.running) {
            // Stopping works fine from the background
            LockTimer.clearCountdown(this);
            stopService(new Intent(this, GpsService.class));
            updateTile(false);
        } else {
            // Android only lets a location service start while the app has a visible
            // window. QuickStartActivity is fully transparent: it starts the lock and
            // closes at once, so the app is never shown.
            Intent intent = new Intent(this, QuickStartActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                startActivityAndCollapse(pendingIntent);
            } else {
                startActivityAndCollapse(intent);
            }
        }
    }

    private void updateTile(boolean on) {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setIcon(Icon.createWithResource(this, on ? R.drawable.ic_gps_on : R.drawable.ic_gps_off));
        tile.setLabel(getString(R.string.tile_label));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(getString(on ? R.string.tile_on : R.string.tile_off));
        }
        tile.updateTile();
    }
}
