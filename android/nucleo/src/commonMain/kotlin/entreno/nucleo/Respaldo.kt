package entreno.nucleo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * El formato del respaldo, el mismo de la PWA (`src/lib/respaldo.ts`): `{"formato":"entreno","version":1,…}`.
 * La app importa un respaldo de la PWA y la PWA importa uno de la app. Las siete tablas van tipadas: una
 * fila que no cumple el modelo hace fallar la importación entera, antes de borrar nada.
 */
@Serializable
data class Respaldo(
    val formato: String,
    val version: Int,
    val exportado: String? = null,
    val ejercicios: List<Ejercicio> = emptyList(),
    val programas: List<Programa> = emptyList(),
    val sesiones: List<Sesion> = emptyList(),
    val estres: List<DiaEstres> = emptyList(),
    val carreras: List<Carrera> = emptyList(),
    val ajustes: List<Ajuste> = emptyList(),
    val chequeos: List<Chequeo> = emptyList(),
) {
    companion object {
        fun leer(texto: String): Respaldo {
            val r = json.decodeFromString(serializer(), texto)
            require(r.formato == "entreno") { "no es un respaldo de esta app" }
            return r
        }
    }

    fun escribir(): String = json.encodeToString(serializer(), this)
}

/** Los ajustes guardados en la fila `ajustes`, con los valores iniciales para lo que falte. */
fun ajustesDe(valor: JsonElement?): Ajustes = if (valor is JsonObject) json.decodeFromJsonElement(valor) else Ajustes()
