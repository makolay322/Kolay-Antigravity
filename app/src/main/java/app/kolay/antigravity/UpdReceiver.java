package app.kolay.antigravity;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

/** Handles PackageInstaller status callbacks for Antigravity self-updates. */
public class UpdReceiver extends BroadcastReceiver {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = Build.VERSION.SDK_INT >= 33
                ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                : (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) return;
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!MainActivity.foreground) {
                Upd.notify(c, Upd.N_READY, "Antigravity güncellemesi hazır (" + Upd.stagedName(c) + ")", "Kurmak için dokunun ve onaylayın.", confirm);
                return;
            }
            try {
                c.startActivity(confirm);
            } catch (RuntimeException e) {
                Upd.notify(c, Upd.N_READY, "Antigravity güncellemesi hazır (" + Upd.stagedName(c) + ")", "Kurmak için dokunun ve onaylayın.", confirm);
            }
        } else if (st != PackageInstaller.STATUS_SUCCESS && MainActivity.foreground) {
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(c, st == PackageInstaller.STATUS_FAILURE_ABORTED ? "Güncelleme iptal edildi" : "Güncelleme kurulamadı" + (msg == null ? "" : ": " + msg), Toast.LENGTH_LONG).show();
        }
    }
}
