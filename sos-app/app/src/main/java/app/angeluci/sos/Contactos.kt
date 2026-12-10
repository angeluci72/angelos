package app.angeluci.sos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

const val MAX_CONTACTOS = 5

data class Contacto(val nombre: String, val telefono: String)

/** Guarda los contactos de emergencia en el propio móvil (SharedPreferences). */
object ContactosRepo {
    private const val PREFS = "sos_prefs"
    private const val CLAVE = "contactos"

    fun cargar(context: Context): List<Contacto> {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(CLAVE, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Contacto(o.getString("nombre"), o.getString("telefono"))
            }
        }.getOrDefault(emptyList())
    }

    fun guardar(context: Context, contactos: List<Contacto>) {
        val array = JSONArray()
        contactos.forEach {
            array.put(JSONObject().put("nombre", it.nombre).put("telefono", it.telefono))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(CLAVE, array.toString()).apply()
    }
}

/** Deja solo dígitos y el "+" inicial (quita espacios, guiones, paréntesis...). */
fun limpiarTelefono(telefono: String): String {
    val t = telefono.trim()
    val digitos = t.filter { it.isDigit() }
    return if (t.startsWith("+")) "+$digitos" else digitos
}