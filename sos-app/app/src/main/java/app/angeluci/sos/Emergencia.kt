package app.angeluci.sos

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import android.util.Log
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

fun tienePermiso(context: Context, permiso: String) =
    ContextCompat.checkSelfPermission(context, permiso) == PackageManager.PERMISSION_GRANTED

// Mensajes sin tildes a propósito: así caben en un solo SMS (alfabeto GSM de 160 caracteres)
const val MENSAJE_AVISO =
    "Hola. Necesito urgentemente ayuda. Te mando mi ubicacion en cuanto la tenga."

private fun enlace(u: Location) = String.format(
    Locale.US, "https://maps.google.com/?q=%.6f,%.6f", u.latitude, u.longitude
)

/** Aviso y ubicación en un solo SMS, cuando ya hay una posición reciente. */
fun mensajeConUbicacion(u: Location) =
    "Hola. Necesito urgentemente ayuda. Estoy aqui: ${enlace(u)}"

/** Segundo SMS, con la ubicación encontrada después del aviso. */
fun mensajeUbicacion(u: Location) = "SOS. Estoy aqui: ${enlace(u)}"

/** Segundo SMS cuando la búsqueda no encuentra nada. */
fun mensajeSinUbicacion(ultima: Location?): String {
    if (ultima == null) return "SOS. No he podido obtener mi ubicacion. Llamame, por favor."
    return "SOS. No encuentro mi ubicacion actual. Hace ${edadMs(ultima) / 60_000} min " +
        "estaba aqui: ${enlace(ultima)}"
}

private const val RECIENTE_MS = 2 * 60_000L
private const val PRECISION_BUENA_M = 100f
private const val ESPERA_MEJORA_MS = 30_000L

/** Antigüedad medida con el reloj del sistema desde el arranque: no depende de la hora. */
private fun edadMs(u: Location) =
    (SystemClock.elapsedRealtimeNanos() - u.elapsedRealtimeNanos) / 1_000_000

private fun hayPermisoUbicacion(context: Context) =
    tienePermiso(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
        tienePermiso(context, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun proveedores(lm: LocationManager) = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
    add(LocationManager.GPS_PROVIDER)
    add(LocationManager.NETWORK_PROVIDER)
}.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

/** Última posición que recuerda el sistema, por vieja que sea. */
@SuppressLint("MissingPermission")
fun ultimaConocida(context: Context): Location? {
    if (!hayPermisoUbicacion(context)) return null
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    return proveedores(lm)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .minByOrNull { edadMs(it) }
}

fun ubicacionReciente(context: Context): Location? =
    ultimaConocida(context)?.takeIf { edadMs(it) < RECIENTE_MS }

/**
 * Busca la posición con todos los proveedores a la vez durante [maximoMs]. Acepta al momento
 * una precisa; si es poco precisa, espera un poco por si mejora. Devuelve null si no hay nada.
 */
@SuppressLint("MissingPermission")
suspend fun buscarUbicacion(context: Context, maximoMs: Long): Location? {
    if (!hayPermisoUbicacion(context)) return null
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val posiciones = Channel<Location>(Channel.UNLIMITED)
    val oyente = LocationListenerCompat { posiciones.trySend(it) }
    var mejor: Location? = null
    try {
        proveedores(lm).forEach { p ->
            runCatching { lm.requestLocationUpdates(p, 1000L, 0f, oyente, Looper.getMainLooper()) }
                .onFailure { Log.w(TAG, "Proveedor $p no disponible", it) }
        }
        withTimeoutOrNull(maximoMs) {
            mejor = posiciones.recibirValida()
            if (!esBuena(mejor!!)) {
                withTimeoutOrNull(ESPERA_MEJORA_MS) {
                    while (!esBuena(mejor!!)) {
                        val otra = posiciones.recibirValida()
                        if (otra.accuracy < mejor!!.accuracy) mejor = otra
                    }
                }
            }
        }
    } finally {
        lm.removeUpdates(oyente)
    }
    return mejor
}

private fun esBuena(u: Location) = u.hasAccuracy() && u.accuracy <= PRECISION_BUENA_M

private suspend fun Channel<Location>.recibirValida(): Location {
    while (true) {
        val u = receive()
        if (edadMs(u) < RECIENTE_MS) return u
    }
}

/** Motivo por el que no se puede avisar, o null si todo está listo. */
fun comprobarSos(context: Context): String? = when {
    ContactosRepo.cargar(context).isEmpty() ->
        "No hay contactos configurados. Añádelos en la app SOS."
    !tienePermiso(context, Manifest.permission.SEND_SMS) ->
        "Falta el permiso para enviar SMS. Abre la app SOS para concederlo."
    else -> null
}

/** Manda el mensaje a todos los contactos y devuelve el resultado para la pantalla. */
suspend fun enviarATodos(context: Context, mensaje: String): String {
    val contactos = ContactosRepo.cargar(context)
    val resultados = enviarSms(context, contactos, mensaje)
    val fallos = resultados.filterValues { it != null }
    return if (fallos.isEmpty()) {
        "✅ Mensaje enviado a ${contactos.size} contacto(s)."
    } else {
        val ok = contactos.size - fallos.size
        "⚠️ Enviado a $ok de ${contactos.size}.\n" +
            fallos.entries.joinToString("\n") { "${it.key.nombre}: ${it.value}" }
    }
}

internal const val TAG = "SOS"
private const val ACCION_ENVIADO = "app.angeluci.sos.SMS_ENVIADO"

/** SmsManager de la SIM elegida para SMS (importante en móviles con dos SIM). */
private fun smsManager(context: Context): SmsManager {
    val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
    Log.i(TAG, "SIM para SMS: subId=$subId")
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val base = context.getSystemService(SmsManager::class.java)
        if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            base.createForSubscriptionId(subId)
        } else base
    } else {
        @Suppress("DEPRECATION")
        if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            SmsManager.getSmsManagerForSubscriptionId(subId)
        } else SmsManager.getDefault()
    }
}

private fun textoError(codigo: Int): String = when (codigo) {
    SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "fallo general del operador"
    SmsManager.RESULT_ERROR_RADIO_OFF -> "radio apagada (¿modo avión?)"
    SmsManager.RESULT_ERROR_NULL_PDU -> "mensaje no válido"
    SmsManager.RESULT_ERROR_NO_SERVICE -> "sin cobertura"
    SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "límite de SMS superado"
    SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
    SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "número corto bloqueado"
    else -> "error $codigo"
}

/**
 * Envía el SMS a todos los contactos y espera la confirmación real de envío.
 * Devuelve, para cada contacto, null si se envió bien o el motivo del fallo.
 */
suspend fun enviarSms(
    context: Context,
    contactos: List<Contacto>,
    mensaje: String
): Map<Contacto, String?> {
    val sms = smsManager(context)
    // En algunos móviles (p. ej. Samsung) divideMessage exige permisos extra y lanza
    // SecurityException; en ese caso troceamos nosotros.
    val partes = try {
        sms.divideMessage(mensaje)
    } catch (e: Exception) {
        Log.w(TAG, "divideMessage falló, troceo manual", e)
        trocear(mensaje)
    }
    val resultados = mutableMapOf<Contacto, String?>()
    contactos.forEachIndexed { i, c ->
        val numero = limpiarTelefono(c.telefono)
        resultados[c] = try {
            enviarUno(context, sms, numero, partes, i)
        } catch (e: Exception) {
            Log.e(TAG, "Error enviando a $numero", e)
            e.message ?: e.javaClass.simpleName
        }
        Log.i(TAG, "SMS a $numero -> ${resultados[c] ?: "OK"}")
    }
    return resultados
}

/** Trocea el texto en partes de SMS: 160/153 caracteres si es ASCII, 70/67 si no. */
private fun trocear(texto: String): ArrayList<String> {
    val ascii = texto.all { it.code in 32..126 }
    val (unico, parte) = if (ascii) 160 to 153 else 70 to 67
    return if (texto.length <= unico) arrayListOf(texto) else ArrayList(texto.chunked(parte))
}

/** Envía las partes del SMS a un número. Devuelve null si todas salen bien. */
private suspend fun enviarUno(
    context: Context,
    sms: SmsManager,
    numero: String,
    partes: ArrayList<String>,
    indice: Int
): String? {
    val accion = "$ACCION_ENVIADO.$indice.${System.nanoTime()}"
    val pendientes = ArrayList<PendingIntent>()
    partes.indices.forEach { p ->
        val intent = Intent(accion).setPackage(context.packageName)
        pendientes += PendingIntent.getBroadcast(
            context, indice * 100 + p, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
    // Envolvemos el resultado para distinguir "enviado bien" (error = null)
    // de "no llegó confirmación a tiempo" (withTimeoutOrNull devuelve null).
    class Confirmacion(val error: String?)

    val confirmacion = withTimeoutOrNull(30_000) {
        suspendCancellableCoroutine<Confirmacion> { cont ->
            var recibidos = 0
            var error: String? = null
            val receptor = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    if (resultCode != Activity.RESULT_OK && error == null) {
                        error = textoError(resultCode)
                    }
                    recibidos++
                    if (recibidos >= partes.size) {
                        runCatching { context.unregisterReceiver(this) }
                        if (cont.isActive) cont.resume(Confirmacion(error))
                    }
                }
            }
            ContextCompat.registerReceiver(
                context, receptor, IntentFilter(accion), ContextCompat.RECEIVER_NOT_EXPORTED
            )
            cont.invokeOnCancellation { runCatching { context.unregisterReceiver(receptor) } }
            sms.sendMultipartTextMessage(numero, null, partes, pendientes, null)
        }
    }
    // Sin confirmación en 30 s: el SMS quizá salió igualmente
    return if (confirmacion == null) "sin confirmación del operador (revisa si llegó)"
    else confirmacion.error
}