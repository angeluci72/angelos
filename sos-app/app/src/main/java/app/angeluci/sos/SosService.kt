package app.angeluci.sos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que enseña la pantalla SOS. */
object SosEstado {
    /** Se está mandando el primer aviso (el botón se bloquea solo durante ese rato). */
    val enviando = MutableStateFlow(false)
    val aviso = MutableStateFlow<String?>(null)
    val ubicacion = MutableStateFlow<String?>(null)
    var activo = false
    var fin = 0L

    /** Que un "Mensaje enviado" viejo no confunda en la siguiente emergencia. */
    fun olvidarViejo() {
        if (!activo && SystemClock.elapsedRealtime() - fin > 2 * 60_000) {
            aviso.value = null
            ubicacion.value = null
        }
    }
}

/**
 * Manda el aviso y después busca la ubicación, que va en un segundo SMS. Es un servicio en
 * primer plano para que la búsqueda siga aunque se apague la pantalla o se cierre la app.
 */
class SosService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val turnoSms = Mutex()
    private var busqueda: Job? = null
    private var avisos = 0
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        primerPlano()
        if (wakeLock?.isHeld != true) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sos:ubicacion")
                .apply { acquire(BUSQUEDA_MS + 5 * 60_000) }
        }
        if (!SosEstado.enviando.value) avisar()
        return START_NOT_STICKY
    }

    private fun avisar() {
        SosEstado.enviando.value = true
        SosEstado.aviso.value = null
        if (busqueda?.isActive != true) SosEstado.ubicacion.value = null
        SosEstado.activo = true
        avisos++
        scope.launch {
            try {
                val problema = comprobarSos(this@SosService)
                if (problema != null) {
                    SosEstado.aviso.value = problema
                    return@launch
                }
                val reciente = ubicacionReciente(this@SosService)
                SosEstado.aviso.value = turnoSms.withLock {
                    // La búsqueda empieza a la vez que sale el aviso, pero su SMS espera turno.
                    if (reciente == null && busqueda?.isActive != true) buscar()
                    enviarATodos(
                        this@SosService,
                        if (reciente != null) mensajeConUbicacion(reciente) else MENSAJE_AVISO
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Fallo en SOS", e)
                SosEstado.aviso.value = "Error al enviar: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                SosEstado.enviando.value = false
                avisos--
                terminarSiProcede()
            }
        }
    }

    private fun buscar() {
        busqueda = scope.launch {
            SosEstado.ubicacion.value = "Buscando tu ubicación…"
            try {
                val encontrada = buscarUbicacion(this@SosService, BUSQUEDA_MS)
                val mensaje = when {
                    encontrada != null -> mensajeUbicacion(encontrada)
                    else -> mensajeSinUbicacion(ultimaConocida(this@SosService))
                }
                // Espera a que acabe el primer aviso, si todavía está saliendo.
                val resultado = turnoSms.withLock { enviarATodos(this@SosService, mensaje) }
                SosEstado.ubicacion.value =
                    (if (encontrada != null) "Ubicación: " else "Ubicación no encontrada: ") + resultado
            } catch (e: Exception) {
                Log.e(TAG, "Fallo al mandar la ubicación", e)
                SosEstado.ubicacion.value = "No se pudo mandar la ubicación."
            }
        }.also { it.invokeOnCompletion { scope.launch { terminarSiProcede() } } }
    }

    private fun terminarSiProcede() {
        if (avisos == 0 && busqueda?.isActive != true) stopSelf()
    }

    private fun primerPlano() {
        // Si el sistema no lo permite (p. ej. sin permiso de ubicación), el aviso sale igual.
        runCatching {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CANAL, "SOS", NotificationManager.IMPORTANCE_LOW)
            )
            val aviso = Notification.Builder(this, CANAL)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("SOS en marcha")
                .setContentText("Avisando a tus contactos")
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(1, aviso)
            }
        }.onFailure { Log.w(TAG, "Sin servicio en primer plano", it) }
    }

    override fun onDestroy() {
        scope.cancel()
        SosEstado.enviando.value = false
        SosEstado.activo = false
        SosEstado.fin = SystemClock.elapsedRealtime()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CANAL = "sos"
        private const val BUSQUEDA_MS = 5 * 60_000L

        /** Se llama desde la pantalla SOS, que está visible: no hace falta startForegroundService. */
        fun iniciar(context: Context) {
            context.startService(Intent(context, SosService::class.java))
        }
    }
}
