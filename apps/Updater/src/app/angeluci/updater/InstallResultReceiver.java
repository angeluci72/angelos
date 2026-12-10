package app.angeluci.updater;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;

/** Recibe el resultado de la instalación y lo deja en el registro (logcat AngelOSUpdater). */
public class InstallResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Log.i(UpdateJobService.TAG, "WhatsApp actualizado");
        } else if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // No debería pasar con INSTALL_PACKAGES. No se molesta a la persona: se deja estar.
            Log.w(UpdateJobService.TAG, "La instalación pide confirmación; se descarta");
        } else {
            Log.e(UpdateJobService.TAG, "No se pudo instalar: " + status + " " + message);
        }
    }
}
