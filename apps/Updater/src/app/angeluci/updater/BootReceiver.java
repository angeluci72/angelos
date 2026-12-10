package app.angeluci.updater;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Programa la revisión diaria al arrancar el teléfono (y al actualizarse esta app). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        UpdateJobService.schedule(context);
    }
}
