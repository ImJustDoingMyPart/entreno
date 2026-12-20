package entreno.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs
import kotlin.test.fail

/**
 * Los vectores dorados que escribe `scripts/vectores.test.ts` en la PWA. Se comparan como árboles: los
 * números con tolerancia de 1e-9, los textos idénticos, el orden de las claves no importa y una clave en
 * null vale lo mismo que una ausente (la PWA escribe `padreId: null`; acá los null no se escriben).
 */
object Vectores {
    fun leer(nombre: String): JsonElement {
        val texto = Vectores::class.java.getResource("/vectores/$nombre")?.readText()
            ?: fail("falta el vector $nombre: correr `npx vitest run scripts/vectores.test.ts` en la PWA")
        return json.parseToJsonElement(texto)
    }

    fun texto(nombre: String): String = Vectores::class.java.getResource("/vectores/$nombre")!!.readText()

    /** Las diferencias entre dos árboles, con la ruta de cada una. Vacío si son iguales. */
    fun diferencias(esperado: JsonElement?, obtenido: JsonElement?, ruta: String = "$"): List<String> {
        val e = esperado ?: JsonNull
        val o = obtenido ?: JsonNull
        if (e is JsonObject && o is JsonObject) {
            val claves = (e.keys + o.keys).filter { (e[it] ?: JsonNull) != JsonNull || (o[it] ?: JsonNull) != JsonNull }
            return claves.flatMap { diferencias(e[it], o[it], "$ruta.$it") }
        }
        if (e is JsonArray && o is JsonArray) {
            if (e.size != o.size) return listOf("$ruta: largo ${e.size} ≠ ${o.size}")
            return e.indices.flatMap { diferencias(e[it], o[it], "$ruta[$it]") }
        }
        if (e is JsonPrimitive && o is JsonPrimitive) {
            if (e is JsonNull || o is JsonNull) return if (e == o) emptyList() else listOf("$ruta: $e ≠ $o")
            if (e.isString || o.isString) return if (e.isString == o.isString && e.content == o.content) emptyList() else listOf("$ruta: $e ≠ $o")
            e.booleanOrNull?.let { return if (it == o.booleanOrNull) emptyList() else listOf("$ruta: $e ≠ $o") }
            val a = e.doubleOrNull
            val b = o.doubleOrNull
            if (a != null && b != null && abs(a - b) <= 1e-9 * maxOf(1.0, abs(a))) return emptyList()
            return listOf("$ruta: $e ≠ $o")
        }
        return listOf("$ruta: $e ≠ $o")
    }

    fun igual(esperado: JsonElement?, obtenido: JsonElement?, contexto: String = "") {
        val d = diferencias(esperado, obtenido)
        if (d.isNotEmpty()) fail("$contexto\n" + d.take(15).joinToString("\n"))
    }
}
