package app.angeluci.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

/**
 * Sonido de AngelOS al terminar de arrancar: el audio del vídeo de la animación de arranque
 * (res/raw/angelos_inicio.m4a, extraído sin recodificar). Suena una sola vez por arranque, la
 * primera vez que aparece la pantalla de inicio, y no suena en silencio ni en vibración.
 *
 * Al arrancar, la pantalla de bloqueo tapa al launcher y Android lo trata como app en segundo
 * plano: sin el permiso MODIFY_AUDIO_ROUTING, AudioFlinger silenciaba el sonido a los 4 s
 * ("AudioHardening background playback muted", probado el 2026-12-05).
 *
 * La animación de arranque no puede sonar (ver CLAUDE.md, parche 0001): por eso suena aquí,
 * cuando el teléfono ya se puede usar.
 */
final class BootSound {
    private static final String TAG = "AngelOSLauncher";
    private static final String PREFS = "angelos";
    private static final String PREF_LAST_BOOT = "sonido_arranque";
    /** Si el launcher se reinicia más tarde (p. ej., por falta de memoria), no vuelve a sonar. */
    private static final long MAX_UPTIME_MS = 5 * 60_000L;

    /** Referencia fija: si el reproductor quedara suelto, podría liberarse a medio sonar. */
    private static MediaPlayer sPlayer;

    private BootSound() {
    }

    static void playOncePerBoot(Context context) {
        Context app = context.getApplicationContext();
        int boot = Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (boot == prefs.getInt(PREF_LAST_BOOT, -2)) {
            return;
        }
        prefs.edit().putInt(PREF_LAST_BOOT, boot).apply();
        if (SystemClock.elapsedRealtime() > MAX_UPTIME_MS) {
            return;
        }
        AudioManager audio = app.getSystemService(AudioManager.class);
        if (audio == null || audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
            return;
        }
        try {
            MediaPlayer player = MediaPlayer.create(app, R.raw.angelos_inicio,
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    audio.generateAudioSessionId());
            if (player == null) {
                return;
            }
            player.setOnCompletionListener(p -> {
                p.release();
                sPlayer = null;
            });
            sPlayer = player;
            player.start();
        } catch (RuntimeException e) {
            Log.w(TAG, "No se pudo reproducir el sonido de arranque", e);
        }
    }
}
