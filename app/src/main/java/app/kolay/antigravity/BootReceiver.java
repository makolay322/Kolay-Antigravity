package app.kolay.antigravity;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Cleans up staged APK and posts completion notification after an in-place upgrade. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            Upd.afterUpdate(c);
        }
    }
}
