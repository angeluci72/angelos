package app.angeluci.settingsgate;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/**
 * Puerta de los Ajustes. Declara todas las acciones de la app de Ajustes con más prioridad que
 * ella (1001; su filtro más alto tiene 1000), así que el engranaje del panel rápido, las
 * pulsaciones largas en sus botones y cualquier app que quiera abrir una pantalla de Ajustes
 * llegan aquí primero. Si la app de Ajustes cambia, hay que regenerar la lista del manifest.
 *
 * Pide el PIN del familiar al launcher (PinActivity, protegida por un permiso de firma) y, si es
 * correcto, reenvía la misma petición a la app de Ajustes.
 *
 * La prioridad solo cuenta en apps privilegiadas y con la versión de la ROM: una copia instalada
 * con "adb install" encima no la tiene (ComponentResolver la baja a 0 si el filtro no estaba en
 * la versión del sistema).
 */
public class SettingsGateActivity extends Activity {
    private static final String TAG = "AngelOSSettingsGate";
    private static final String SETTINGS_PACKAGE = "com.android.settings";
    private static final ComponentName PIN_ACTIVITY =
            new ComponentName("app.angeluci.launcher", "app.angeluci.launcher.PinActivity");
    private static final int REQUEST_PIN = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            return; // Ya se está esperando la respuesta del PIN.
        }
        // Los propios Ajustes abren a veces sus pantallas con estas acciones: no se les pide nada.
        if (fromSettings()) {
            forward();
            return;
        }
        try {
            startActivityForResult(new Intent().setComponent(PIN_ACTIVITY), REQUEST_PIN);
        } catch (ActivityNotFoundException | SecurityException e) {
            // Sin el launcher de AngelOS no hay PIN que pedir: no se bloquea el teléfono.
            Log.e(TAG, "No se pudo pedir el PIN", e);
            forward();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_PIN && resultCode == RESULT_OK) {
            forward();
        } else {
            finish();
        }
    }

    private boolean fromSettings() {
        Uri referrer = getReferrer();
        return referrer != null && SETTINGS_PACKAGE.equals(referrer.getHost());
    }

    private void forward() {
        Intent intent = new Intent(getIntent())
                .setComponent(null)
                .setPackage(SETTINGS_PACKAGE);
        if (getCallingActivity() != null) {
            // Una app espera respuesta (p. ej., al pedir un permiso): que le llegue la de Ajustes.
            intent.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT);
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    // Que los Ajustes no queden en "recientes", abiertos sin PIN.
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        }
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "No se pudieron abrir los Ajustes: " + intent, e);
        }
        finish();
    }
}
