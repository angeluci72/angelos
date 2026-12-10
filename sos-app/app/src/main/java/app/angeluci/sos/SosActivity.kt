package app.angeluci.sos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pantalla de emergencia: solo un botón SOS enorme.
 * La abre AngelOS con el gesto (acción "app.angeluci.sos.action.SOS").
 * Se muestra también con el móvil bloqueado y enciende la pantalla.
 */
class SosActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                PantallaBotonSos(onCerrar = { finish() })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        SosEstado.olvidarViejo()
    }
}

private val RojoSos = Color(0xFFD32F2F)

@Composable
private fun PantallaBotonSos(onCerrar: () -> Unit) {
    val context = LocalContext.current
    val enviando by SosEstado.enviando.collectAsState()
    val aviso by SosEstado.aviso.collectAsState()
    val ubicacion by SosEstado.ubicacion.collectAsState()
    val texto = listOfNotNull(
        aviso ?: if (enviando) "Enviando aviso…" else "Toca el botón para pedir ayuda",
        ubicacion
    ).joinToString("\n\n")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            texto,
            color = Color.White,
            fontSize = 22.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(40.dp))

        Button(
            onClick = { SosService.iniciar(context) },
            enabled = !enviando,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = RojoSos,
                disabledContainerColor = RojoSos.copy(alpha = 0.6f)
            ),
            modifier = Modifier.size(280.dp)
        ) {
            if (enviando) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(64.dp))
            } else {
                Text("SOS", fontSize = 80.sp, fontWeight = FontWeight.Black, color = Color.White)
            }
        }

        Spacer(Modifier.height(40.dp))
        TextButton(onClick = onCerrar) {
            Text("Cerrar", color = Color.White, fontSize = 18.sp)
        }
    }
}