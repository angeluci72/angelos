package app.angeluci.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * PIN del familiar: lo usan el menú del launcher (pulsación larga en la hora) y la puerta de
 * los Ajustes (app AngelOSSettingsGate, a través de {@link PinActivity}). Se guarda solo su SHA-256.
 *
 * Tras acertarlo, los Ajustes quedan abiertos un rato ({@link #SESSION_MS}) para no pedirlo
 * en cada pantalla. Al volver a la pantalla de inicio se cierra de nuevo.
 */
final class Pin {
    private static final String PREFS = "angelos";
    private static final String PREF_PIN_HASH = "pin_hash";
    private static final int MIN_LENGTH = 4;
    static final long SESSION_MS = 10 * 60_000L;

    /** Hasta cuándo (reloj desde el arranque) no hace falta volver a pedir el PIN. */
    private static long sOpenUntil;

    private Pin() {
    }

    static boolean isSessionOpen() {
        return SystemClock.elapsedRealtime() < sOpenUntil;
    }

    static void openSession() {
        sOpenUntil = SystemClock.elapsedRealtime() + SESSION_MS;
    }

    static void closeSession() {
        sOpenUntil = 0;
    }

    /** Pide el PIN (o lo crea si aún no hay). Llama a onOk si es correcto. */
    static void ask(Activity a, Runnable onOk, Runnable onCancel) {
        String saved = prefs(a).getString(PREF_PIN_HASH, null);
        if (saved == null) {
            create(a, onOk, onCancel);
            return;
        }
        EditText input = input(a, true);
        new AlertDialog.Builder(a)
                .setTitle(R.string.pin_enter_title)
                .setView(wrap(a, input))
                .setOnCancelListener(d -> onCancel.run())
                .setNegativeButton(android.R.string.cancel, (d, w) -> onCancel.run())
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    if (saved.equals(hash(input.getText().toString()))) {
                        openSession();
                        onOk.run();
                    } else {
                        Toast.makeText(a, R.string.pin_wrong, Toast.LENGTH_SHORT).show();
                        onCancel.run();
                    }
                })
                .show();
    }

    /** Crea un PIN nuevo (también sirve para cambiarlo). */
    static void create(Activity a, Runnable onOk, Runnable onCancel) {
        // Se ve lo que se escribe, para no guardar un PIN con una errata.
        EditText input = input(a, false);
        new AlertDialog.Builder(a)
                .setTitle(R.string.pin_create_title)
                .setMessage(R.string.pin_create_message)
                .setView(wrap(a, input))
                .setOnCancelListener(d -> onCancel.run())
                .setNegativeButton(android.R.string.cancel, (d, w) -> onCancel.run())
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String pin = input.getText().toString();
                    if (pin.length() < MIN_LENGTH) {
                        Toast.makeText(a, R.string.pin_too_short, Toast.LENGTH_SHORT).show();
                        onCancel.run();
                        return;
                    }
                    prefs(a).edit().putString(PREF_PIN_HASH, hash(pin)).apply();
                    Toast.makeText(a, R.string.pin_saved, Toast.LENGTH_SHORT).show();
                    openSession();
                    onOk.run();
                })
                .show();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static EditText input(Context c, boolean hidden) {
        EditText input = new EditText(c);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
                | (hidden ? InputType.TYPE_NUMBER_VARIATION_PASSWORD : 0));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        input.setGravity(Gravity.CENTER);
        return input;
    }

    private static View wrap(Context c, View view) {
        int m = Math.round(24 * c.getResources().getDisplayMetrics().density);
        FrameLayout frame = new FrameLayout(c);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(m, m / 3, m, 0);
        frame.addView(view, lp);
        return frame;
    }

    private static String hash(String pin) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(pin.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
