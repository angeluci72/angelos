package app.angeluci.sos

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Rojo = Color(0xFFD32F2F)

private val PERMISOS = arrayOf(
    Manifest.permission.SEND_SMS,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

/** Menú de la app: aquí se eligen los 5 contactos de emergencia. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Rojo)) {
                PantallaAjustes()
            }
        }
    }
}

/** Abre la agenda para elegir un número de teléfono (no necesita permiso de contactos). */
private class ElegirTelefono : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data
}

private fun leerContacto(context: Context, uri: Uri): Contacto? {
    val columnas = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )
    return context.contentResolver.query(uri, columnas, null, null, null)?.use { c ->
        if (c.moveToFirst()) Contacto(c.getString(0) ?: "", c.getString(1) ?: "") else null
    }
}

@Composable
fun PantallaAjustes() {
    val context = LocalContext.current

    var contactos by remember { mutableStateOf(ContactosRepo.cargar(context)) }
    var permisosOk by remember { mutableStateOf(PERMISOS.all { tienePermiso(context, it) }) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var dialogoManual by remember { mutableStateOf(false) }

    fun actualizar(nueva: List<Contacto>) {
        contactos = nueva
        ContactosRepo.guardar(context, nueva)
    }

    fun anadir(c: Contacto) {
        aviso = when {
            c.telefono.isBlank() -> "Ese contacto no tiene número de teléfono."
            contactos.any { limpiarTelefono(it.telefono) == limpiarTelefono(c.telefono) } ->
                "${c.nombre} ya está en la lista."
            contactos.size >= MAX_CONTACTOS -> "Máximo $MAX_CONTACTOS contactos."
            else -> { actualizar(contactos + c); null }
        }
    }

    val elegirDeAgenda = rememberLauncherForActivityResult(ElegirTelefono()) { uri ->
        uri?.let { leerContacto(context, it) }?.let { anadir(it) }
    }

    val pedirPermisos = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permisosOk = PERMISOS.all { tienePermiso(context, it) } }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text("SOS", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Rojo)
            Text(
                "Desliza de izquierda a derecha para abrir el botón de emergencia.",
                style = MaterialTheme.typography.bodyMedium
            )

            if (!permisosOk) {
                Spacer(Modifier.height(16.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Faltan permisos", fontWeight = FontWeight.SemiBold)
                        Text(
                            "La app necesita enviar SMS y conocer tu ubicación.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { pedirPermisos.launch(PERMISOS) }) {
                            Text("Conceder permisos")
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "Contactos de emergencia (${contactos.size}/$MAX_CONTACTOS)",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))

            contactos.forEach { c ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.nombre.ifBlank { "Sin nombre" }, fontWeight = FontWeight.SemiBold)
                            Text(c.telefono, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { actualizar(contactos - c) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Quitar")
                        }
                    }
                }
            }

            if (contactos.size < MAX_CONTACTOS) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { elegirDeAgenda.launch(Unit) }) {
                        Icon(Icons.Default.Contacts, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("De la agenda")
                    }
                    OutlinedButton(onClick = { dialogoManual = true }) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("A mano")
                    }
                }
            }

            aviso?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Rojo)
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "Se enviará al momento:\n\"$MENSAJE_AVISO\"\nY después, otro SMS con el enlace de Google Maps a tu ubicación.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )

            Spacer(Modifier.height(24.dp))
            OutlinedButton(
                onClick = { context.startActivity(Intent(context, SosActivity::class.java)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Abrir pantalla SOS (prueba)")
            }
        }
    }

    if (dialogoManual) {
        DialogoContactoManual(
            onCancelar = { dialogoManual = false },
            onGuardar = { anadir(it); dialogoManual = false }
        )
    }
}

@Composable
private fun DialogoContactoManual(onCancelar: () -> Unit, onGuardar: (Contacto) -> Unit) {
    var nombre by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Nuevo contacto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(
                    telefono, { telefono = it },
                    label = { Text("Teléfono") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onGuardar(Contacto(nombre.trim(), telefono.trim())) },
                enabled = limpiarTelefono(telefono).length >= 6
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } }
    )
}