package app.angeluci.launcher;

import android.app.Activity;
import android.os.Bundle;

/**
 * Pide el PIN del familiar para otra app de AngelOS (la puerta de los Ajustes) y devuelve
 * RESULT_OK si es correcto. Si se acertó hace poco ({@link Pin#SESSION_MS}), no lo vuelve a pedir.
 * Protegida por el permiso de firma app.angeluci.permission.ASK_PIN.
 */
public class PinActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            return; // El diálogo ya se está mostrando.
        }
        if (Pin.isSessionOpen()) {
            ok();
            return;
        }
        Pin.ask(this, this::ok, this::finish);
    }

    private void ok() {
        setResult(RESULT_OK);
        finish();
    }
}
