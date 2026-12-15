package gps.satfix;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Removes the "turn off GPS" reminder when GPS is switched off (Android 7 and older). */
public class GpsProviderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        GpsPrompt.dismissIfGpsOff(context);
    }
}
