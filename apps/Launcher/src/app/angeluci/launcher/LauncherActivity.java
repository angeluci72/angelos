package app.angeluci.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Pantalla de inicio de AngelOS: una sola pantalla con botones grandes.
 *
 * - 9 apps en una cuadrícula de 3x3.
 * - Botón de SOS abajo: hay que mantenerlo pulsado 1 segundo.
 * - Ajustes: pulsación larga sobre la hora, y después el PIN del familiar.
 */
public class LauncherActivity extends Activity {
    private static final String TAG = "AngelOSLauncher";

    private static final String SOS_PACKAGE = "app.angeluci.sos";
    private static final String SOS_ACTION = "app.angeluci.sos.action.SOS";
    private static final long SOS_HOLD_MS = 1000;

    private static final String WHATSAPP_PACKAGE = "com.whatsapp";
    private static final String CLOCK_PACKAGE = "com.android.deskclock";


    private static final int COLUMNS = 3;

    /** Un botón de la cuadrícula. */
    private abstract static class Tile {
        final int labelRes;
        ImageView icon;
        View view;

        Tile(int labelRes) {
            this.labelRes = labelRes;
        }

        /** Intent que abre la app, o null si no está instalada. */
        abstract Intent intent(PackageManager pm);

        /** Intent que se lanza al tocar; por defecto, la propia app. */
        Intent launchIntent(PackageManager pm) {
            return intent(pm);
        }
    }

    private final List<Tile> mTiles = new ArrayList<>();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private boolean mSosTriggered;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Llamar: icono del teléfono del sistema, pero abre el disco de marcar de AngelOS.
        mTiles.add(new IntentTile(R.string.tile_call, new Intent(Intent.ACTION_DIAL)) {
            @Override
            Intent launchIntent(PackageManager pm) {
                return new Intent(LauncherActivity.this, DialActivity.class);
            }
        });
        mTiles.add(new IntentTile(R.string.tile_contacts,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)));
        mTiles.add(new PackageTile(R.string.tile_whatsapp, WHATSAPP_PACKAGE));
        mTiles.add(new IntentTile(R.string.tile_camera,
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)));
        mTiles.add(new IntentTile(R.string.tile_messages,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)));
        mTiles.add(new IntentTile(R.string.tile_gallery,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)));
        mTiles.add(new PackageTile(R.string.tile_clock, CLOCK_PACKAGE));
        mTiles.add(new IntentTile(R.string.tile_calculator,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)));
        mTiles.add(new IntentTile(R.string.tile_calendar,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)));

        markProvisioned();
        setContentView(buildLayout());
        requestHomeRole();
    }

    /**
     * AngelOS no lleva asistente de configuración inicial (LineageSetupWizard se quita en
     * RemovePackages). Sin él, alguien tiene que decir a Android que el teléfono ya está
     * configurado; si no, el panel rápido, las notificaciones y el bloqueo no funcionan del todo.
     * Lo hace aquí el launcher, en su primer arranque. Necesita WRITE_SECURE_SETTINGS
     * (privapp-permissions-angelos.xml).
     */
    private void markProvisioned() {
        try {
            if (Settings.Global.getInt(getContentResolver(),
                    Settings.Global.DEVICE_PROVISIONED, 0) == 0) {
                Settings.Global.putInt(getContentResolver(),
                        Settings.Global.DEVICE_PROVISIONED, 1);
                Log.i(TAG, "Teléfono marcado como configurado");
            }
            if (Settings.Secure.getInt(getContentResolver(),
                    "user_setup_complete", 0) == 0) {
                Settings.Secure.putInt(getContentResolver(), "user_setup_complete", 1);
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Falta WRITE_SECURE_SETTINGS para marcar el teléfono como configurado", e);
        }
    }

    /**
     * Launcher3 (que da los gestos y los recientes) solo deja de actuar como pantalla de
     * inicio si otra app tiene el rol HOME. En una instalación limpia el rol cae en este
     * launcher por su prioridad; si el móvil viene de una versión anterior, lo conserva
     * Launcher3 y el gesto de inicio lleva a su pantalla. En ese caso se pide el rol.
     */
    private void requestHomeRole() {
        RoleManager roles = getSystemService(RoleManager.class);
        if (roles == null || !roles.isRoleAvailable(RoleManager.ROLE_HOME)
                || roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            return;
        }
        try {
            startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1);
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "No se pudo pedir el rol de pantalla de inicio", e);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // De vuelta en la pantalla de inicio, los Ajustes vuelven a pedir el PIN.
        Pin.closeSession();
        BootSound.playOncePerBoot(this);
        // Los iconos se recargan cada vez: WhatsApp puede haberse instalado entretanto.
        PackageManager pm = getPackageManager();
        for (Tile tile : mTiles) {
            Drawable icon = null;
            Intent intent = tile.intent(pm);
            if (intent != null) {
                ResolveInfo info = pm.resolveActivity(intent, 0);
                if (info != null) {
                    icon = info.loadIcon(pm);
                }
            }
            boolean available = icon != null;
            tile.icon.setImageDrawable(available ? icon : pm.getDefaultActivityIcon());
            tile.view.setAlpha(available ? 1f : 0.4f);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mHandler.removeCallbacksAndMessages(null);
    }

    /** En la pantalla de inicio, "atrás" no hace nada. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
    }

    // ---------------------------------------------------------------- Diseño

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.WHITE);
        int pad = dp(8);
        root.setPadding(pad, pad, pad, pad);

        root.addView(buildClock(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout row = null;
        for (int i = 0; i < mTiles.size(); i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                root.addView(row, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(buildTile(mTiles.get(i)), lp);
        }

        LinearLayout.LayoutParams sosLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(112));
        sosLp.setMargins(dp(4), dp(8), dp(4), dp(4));
        root.addView(buildSosButton(), sosLp);
        return root;
    }

    private View buildClock() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, dp(8), 0, dp(8));

        TextClock time = new TextClock(this);
        time.setFormat12Hour("H:mm");
        time.setFormat24Hour("H:mm");
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 72);
        time.setTextColor(Color.BLACK);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        time.setIncludeFontPadding(false);
        time.setGravity(Gravity.CENTER);
        box.addView(time);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE d 'de' MMMM");
        date.setFormat24Hour("EEEE d 'de' MMMM");
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        date.setTextColor(Color.BLACK);
        date.setGravity(Gravity.CENTER);
        box.addView(date);

        // Entrada escondida a los ajustes: pulsación larga sobre la hora.
        box.setOnLongClickListener(v -> {
            askPin();
            return true;
        });
        return box;
    }

    private View buildTile(Tile tile) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(4), dp(8), dp(4), dp(8));
        box.setBackground(rounded(0xFFECECEC, 0x33000000));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(icon, new LinearLayout.LayoutParams(dp(72), dp(72)));

        TextView label = new TextView(this);
        label.setText(tile.labelRes);
        label.setTextColor(Color.BLACK);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        // "Calculadora" no cabe a 20sp en un tercio de pantalla: se encoge sola.
        label.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32));
        lp.topMargin = dp(8);
        box.addView(label, lp);

        box.setContentDescription(getString(tile.labelRes));
        box.setOnClickListener(v -> launch(tile));

        tile.icon = icon;
        tile.view = box;
        return box;
    }

    private View buildSosButton() {
        FrameLayout button = new FrameLayout(this);
        button.setBackground(rounded(0xFFD50000, 0x55FFFFFF));
        button.setContentDescription(getString(R.string.sos_hint));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);

        TextView title = new TextView(this);
        title.setText(R.string.sos);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setIncludeFontPadding(false);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView hint = new TextView(this);
        hint.setText(R.string.sos_hint);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        hint.setTextColor(Color.WHITE);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint);

        button.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Un toque corto no hace nada: hay que mantener el dedo SOS_HOLD_MS.
        Runnable trigger = () -> {
            mSosTriggered = true;
            button.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            button.setPressed(false);
            launchSos();
        };
        button.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mSosTriggered = false;
                    v.setPressed(true);
                    mHandler.postDelayed(trigger, SOS_HOLD_MS);
                    break;
                case MotionEvent.ACTION_UP:
                    if (!mSosTriggered) {
                        toast(getString(R.string.sos_hint));
                    }
                    // sigue en CANCEL
                case MotionEvent.ACTION_CANCEL:
                    mHandler.removeCallbacks(trigger);
                    v.setPressed(false);
                    break;
                default:
                    break;
            }
            return true;
        });
        return button;
    }

    private Drawable rounded(int color, int rippleColor) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(20));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------ Abrir apps

    private void launch(Tile tile) {
        Intent intent = tile.launchIntent(getPackageManager());
        if (intent != null) {
            boolean own = intent.getComponent() != null
                    && getPackageName().equals(intent.getComponent().getPackageName());
            if (!own) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            }
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.w(TAG, "No se pudo abrir " + intent, e);
            }
        }
        toast(getString(R.string.not_installed, getString(tile.labelRes)));
    }

    private void launchSos() {
        Intent intent = new Intent(SOS_ACTION)
                .setPackage(SOS_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "No se pudo abrir el SOS", e);
            toast(getString(R.string.sos_missing));
        }
    }

    /** Botón que abre lo que responda a un intent (sin atarse a un paquete concreto). */
    private static class IntentTile extends Tile {
        private final Intent mIntent;

        IntentTile(int labelRes, Intent intent) {
            super(labelRes);
            mIntent = intent;
        }

        @Override
        Intent intent(PackageManager pm) {
            // Sin MATCH_DEFAULT_ONLY: la calculadora no declara CATEGORY_DEFAULT, y
            // startActivity() con un intent implícito la exige. Por eso se resuelve aquí
            // y se abre la actividad encontrada por su nombre.
            ResolveInfo info = pm.resolveActivity(mIntent, 0);
            if (info == null || info.activityInfo == null) {
                return null;
            }
            Intent intent = new Intent(mIntent);
            if (!"android".equals(info.activityInfo.packageName)) {
                intent.setSelector(null);
                intent.setComponent(new ComponentName(
                        info.activityInfo.packageName, info.activityInfo.name));
            }
            return intent;
        }
    }

    /** Botón que abre una app concreta por su nombre de paquete. */
    private static class PackageTile extends Tile {
        private final String mPackage;

        PackageTile(int labelRes, String pkg) {
            super(labelRes);
            mPackage = pkg;
        }

        @Override
        Intent intent(PackageManager pm) {
            return pm.getLaunchIntentForPackage(mPackage);
        }
    }

    // ------------------------------------------------- Ajustes tras un PIN

    private void askPin() {
        Pin.ask(this, this::showMenu, () -> { });
    }

    private void showMenu() {
        CharSequence[] items = {
                getString(R.string.menu_sos_contacts),
                getString(R.string.menu_settings),
                getString(R.string.menu_change_pin),
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        openSosContacts();
                    } else if (which == 1) {
                        // Directo a la app de Ajustes: el PIN ya está pedido.
                        startActivity(new Intent(Settings.ACTION_SETTINGS)
                                .setPackage("com.android.settings")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                        | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
                    } else {
                        Pin.create(this, () -> { }, () -> { });
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Pantalla principal de la app de SOS, donde se editan los 5 números. */
    private void openSosContacts() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(SOS_PACKAGE);
        if (intent == null) {
            toast(getString(R.string.sos_missing));
            return;
        }
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "No se pudo abrir los contactos de SOS", e);
            toast(getString(R.string.sos_missing));
        }
    }

}
