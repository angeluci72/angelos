package app.angeluci.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Pantalla de marcar de AngelOS: el número arriba, el disco con las cifras en círculo
 * (botón verde de llamar en el centro) y un botón de borrar abajo.
 */
public class DialActivity extends Activity implements RotaryDialView.Listener {
    private static final String TAG = "AngelOSLauncher";
    private static final String STATE_NUMBER = "number";
    private static final int MAX_DIGITS = 20;
    private static final int REQUEST_CALL = 1;

    private final StringBuilder mNumber = new StringBuilder();
    private TextView mDisplay;
    private RotaryDialView mDial;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mNumber.append(savedInstanceState.getString(STATE_NUMBER, ""));
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.WHITE);
        int pad = dp(8);
        root.setPadding(pad, pad, pad, pad);

        mDisplay = new TextView(this);
        mDisplay.setTextColor(Color.BLACK);
        mDisplay.setTypeface(Typeface.DEFAULT_BOLD);
        mDisplay.setGravity(Gravity.CENTER);
        mDisplay.setMaxLines(1);
        mDisplay.setAutoSizeTextTypeUniformWithConfiguration(20, 56, 2, TypedValue.COMPLEX_UNIT_SP);
        root.addView(mDisplay, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(96)));

        mDial = new RotaryDialView(this);
        mDial.setCallLabel(getString(R.string.dial_call));
        mDial.setListener(this);
        root.addView(mDial, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView delete = new TextView(this);
        delete.setText(R.string.dial_delete);
        delete.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        delete.setTextColor(Color.BLACK);
        delete.setTypeface(Typeface.DEFAULT_BOLD);
        delete.setGravity(Gravity.CENTER);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFFECECEC);
        shape.setCornerRadius(dp(20));
        delete.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null));
        // Un toque borra la última cifra; mantener pulsado lo borra todo.
        delete.setOnClickListener(v -> {
            if (mNumber.length() > 0) {
                mNumber.deleteCharAt(mNumber.length() - 1);
                refresh();
            }
        });
        delete.setOnLongClickListener(v -> {
            mNumber.setLength(0);
            refresh();
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(88));
        lp.setMargins(dp(4), dp(8), dp(4), dp(4));
        root.addView(delete, lp);

        setContentView(root);
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_NUMBER, mNumber.toString());
    }

    private void refresh() {
        mDisplay.setText(mNumber);
        mDial.setCallEnabled(mNumber.length() > 0);
    }

    @Override
    public void onDigit(char digit) {
        if (mNumber.length() < MAX_DIGITS) {
            mNumber.append(digit);
            refresh();
        }
    }

    @Override
    public void onCall() {
        if (mNumber.length() == 0) {
            Toast.makeText(this, R.string.dial_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            // En la ROM el permiso viene concedido de serie; esto es solo por si no.
            requestPermissions(new String[] {Manifest.permission.CALL_PHONE}, REQUEST_CALL);
            return;
        }
        Uri uri = Uri.fromParts("tel", mNumber.toString(), null);
        try {
            // placeCall() llama también a los números de emergencia (112) porque el
            // launcher tiene CALL_PRIVILEGED. Solo con CALL_PHONE, el sistema abriría el
            // marcador con el número escrito en vez de llamar.
            getSystemService(TelecomManager.class).placeCall(uri, null);
            finish();
        } catch (RuntimeException e) {
            Log.e(TAG, "No se pudo llamar", e);
            Toast.makeText(this, R.string.dial_failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == REQUEST_CALL && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            onCall();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
