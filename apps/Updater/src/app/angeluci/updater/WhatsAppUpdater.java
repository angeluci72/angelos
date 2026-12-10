package app.angeluci.updater;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Busca, descarga, comprueba e instala la versión nueva de WhatsApp desde whatsapp.com.
 *
 * Comprobaciones antes de instalar:
 *  - WhatsApp ya está instalado (este actualizador no lo instala desde cero).
 *  - El APK descargado es com.whatsapp y de una versión más alta que la instalada.
 *  - Su firma desciende del certificado original de WhatsApp (SHA-1 38a0f7d5…) y contiene la
 *    firma del WhatsApp instalado. Además, Android rechaza por sí solo cualquier actualización
 *    con otra firma.
 *
 * Si WhatsApp cambia su página de descarga, el enlace se busca con {@link #APK_LINK}.
 */
final class WhatsAppUpdater {
    private static final String TAG = UpdateJobService.TAG;
    private static final String PACKAGE = "com.whatsapp";
    private static final String PAGE = "https://www.whatsapp.com/download/android";
    private static final Pattern APK_LINK =
            Pattern.compile("https://scontent[^\"'\\s<>]*WhatsApp\\.apk[^\"'\\s<>]*");
    /** Certificado original con el que WhatsApp firma desde siempre (luego rotado). */
    private static final String WHATSAPP_CERT_SHA1 = "38a0f7d505fe18fec64fbf343ecaaaf310dbd799";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 17)";
    private static final long MAX_APK_BYTES = 500L * 1024 * 1024;

    private static final String PREFS = "updater";
    private static final String PREF_LAST_SEEN = "ultimo_apk_visto";

    private final Context mContext;

    WhatsAppUpdater(Context context) {
        mContext = context;
    }

    void run() throws IOException, InterruptedException {
        PackageManager pm = mContext.getPackageManager();
        PackageInfo installed;
        try {
            installed = pm.getPackageInfo(PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (PackageManager.NameNotFoundException e) {
            Log.i(TAG, "WhatsApp no está instalado: nada que actualizar");
            return;
        }

        String link = findApkLink();
        if (link == null) {
            Log.w(TAG, "No se encontró el enlace del APK en " + PAGE);
            return;
        }

        // El enlace cambia en cada visita, pero la fecha y el tamaño del archivo no: si son los
        // mismos que la última vez, no se descargan otra vez 170 MB.
        HttpURLConnection head = open(link, "HEAD");
        String fingerprint = head.getHeaderField("Last-Modified") + "|" + head.getContentLengthLong();
        head.disconnect();
        SharedPreferences prefs = mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (fingerprint.equals(prefs.getString(PREF_LAST_SEEN, null))) {
            Log.i(TAG, "Sin versión nueva en whatsapp.com");
            return;
        }

        File apk = new File(mContext.getCacheDir(), "WhatsApp.apk");
        try {
            download(link, apk);
            PackageInfo archive = pm.getPackageArchiveInfo(apk.getPath(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            if (!isGoodUpdate(archive, installed)) {
                // Se recuerda igual, para no descargarlo cada día.
                prefs.edit().putString(PREF_LAST_SEEN, fingerprint).apply();
                return;
            }
            Log.i(TAG, "Instalando WhatsApp " + archive.versionName
                    + " (instalado: " + installed.versionName + ")");
            install(apk);
            prefs.edit().putString(PREF_LAST_SEEN, fingerprint).apply();
        } finally {
            apk.delete();
        }
    }

    private boolean isGoodUpdate(PackageInfo archive, PackageInfo installed) {
        if (archive == null || !PACKAGE.equals(archive.packageName)) {
            Log.e(TAG, "El archivo descargado no es WhatsApp");
            return false;
        }
        if (archive.getLongVersionCode() <= installed.getLongVersionCode()) {
            Log.i(TAG, "La versión de la web (" + archive.versionName
                    + ") no es más nueva que la instalada (" + installed.versionName + ")");
            return false;
        }
        Set<String> archiveCerts = certs(archive.signingInfo);
        if (!archiveCerts.contains(WHATSAPP_CERT_SHA1)) {
            Log.e(TAG, "El APK no lleva la firma de WhatsApp: se descarta");
            return false;
        }
        Signature[] current = installed.signingInfo == null ? null
                : installed.signingInfo.getApkContentsSigners();
        if (current == null || current.length == 0 || !archiveCerts.contains(sha1(current[0]))) {
            Log.e(TAG, "La firma no coincide con la del WhatsApp instalado: se descarta");
            return false;
        }
        return true;
    }

    /** SHA-1 de los certificados actuales y de su historial de rotación. */
    private static Set<String> certs(SigningInfo info) {
        Set<String> out = new HashSet<>();
        if (info == null) {
            return out;
        }
        if (info.hasMultipleSigners()) {
            for (Signature s : info.getApkContentsSigners()) {
                out.add(sha1(s));
            }
        } else if (info.getSigningCertificateHistory() != null) {
            for (Signature s : info.getSigningCertificateHistory()) {
                out.add(sha1(s));
            }
        }
        return out;
    }

    private static String sha1(Signature s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String findApkLink() throws IOException {
        HttpURLConnection c = open(PAGE, "GET");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            copy(in, buf, 5L * 1024 * 1024);
            Matcher m = APK_LINK.matcher(buf.toString(StandardCharsets.UTF_8.name()));
            return m.find() ? m.group().replace("&amp;", "&") : null;
        } finally {
            c.disconnect();
        }
    }

    private void download(String link, File out) throws IOException {
        HttpURLConnection c = open(link, "GET");
        try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out)) {
            long n = copy(in, os, MAX_APK_BYTES);
            Log.i(TAG, "Descargado: " + n + " bytes");
        } finally {
            c.disconnect();
        }
    }

    private void install(File apk) throws IOException {
        PackageInstaller installer = mContext.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(PACKAGE);
        params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk);
                    OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                copy(in, out, MAX_APK_BYTES);
                session.fsync(out);
            }
            Intent result = new Intent(mContext, InstallResultReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(mContext, id, result,
                    PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pi.getIntentSender());
        }
    }

    private static HttpURLConnection open(String url, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setRequestProperty("User-Agent", USER_AGENT);
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(30_000);
        c.setReadTimeout(60_000);
        int code = c.getResponseCode();
        if (code / 100 != 2) {
            c.disconnect();
            throw new IOException("HTTP " + code + " en " + url);
        }
        return c;
    }

    private static long copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] b = new byte[64 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(b)) > 0) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedIOException("Cancelado");
            }
            total += n;
            if (total > max) {
                throw new IOException("Archivo demasiado grande");
            }
            out.write(b, 0, n);
        }
        return total;
    }
}
