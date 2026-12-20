package entreno.datos

import entreno.nucleo.DescansoEnCurso
import entreno.nucleo.Respaldo
import entreno.nucleo.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.fail

class DatosTest {
    private val respaldo = DatosTest::class.java.getResource("/vectores/respaldo.json")!!.readText()

    private fun conBase(prueba: suspend (Datos) -> Unit) = runTest {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        try { prueba(d) } finally { d.cerrar(); f.delete() }
    }

    /** Null y ausente valen lo mismo; el resto, igual. */
    private fun limpio(e: JsonElement): JsonElement = when (e) {
        is JsonObject -> JsonObject(e.filterValues { it.toString() != "null" }.mapValues { limpio(it.value) })
        is kotlinx.serialization.json.JsonArray -> kotlinx.serialization.json.JsonArray(e.map(::limpio))
        else -> e
    }

    @Test
    fun respaldoIdaYVueltaPorLaBase() = conBase { d -> idaYVuelta(d, respaldo) }

    /** Con `ENTRENO_RESPALDO=/ruta/al/export.json`, la misma prueba con un respaldo real, que no va al repo. */
    @Test
    fun respaldoRealIdaYVuelta() = conBase { d ->
        System.getenv("ENTRENO_RESPALDO")?.let { idaYVuelta(d, File(it).readText()) }
    }

    @Test
    fun unaFilaRotaNoBorraLoQueHabia() = conBase { d ->
        d.importar(Respaldo.leer(respaldo))
        assertFails { d.importar(Respaldo.leer("""{"formato":"entreno","version":1,"carreras":[{"id":"x"}]}""")) }
        assertEquals(6, d.todasLasSesiones().size)
    }

    private suspend fun idaYVuelta(d: Datos, respaldo: String) {
        d.importar(Respaldo.leer(respaldo))
        val vuelta = json.parseToJsonElement(d.exportar("ahora").escribir()).jsonObject - "exportado"
        val original = json.parseToJsonElement(respaldo).jsonObject - "exportado"
        // Los números de la PWA son enteros donde pueden (8) y acá dobles (8.0): se comparan como números.
        val norma = { e: JsonElement -> json.parseToJsonElement(limpio(e).toString().replace(Regex("""(\d)\.0(?=[,\]}])"""), "$1")) }
        val a = norma(JsonObject(original))
        val b = norma(JsonObject(vuelta))
        if (a != b) fail("el respaldo cambió al pasar por la base")
    }

    @Test
    fun laSesionAbiertaYElDescanso() = conBase { d ->
        d.importar(Respaldo.leer(respaldo))
        assertNull(d.sesionAbierta())
        val s = d.todasLasSesiones().first().copy(id = "abierta", fin = null, inicio = 9_999_999_999_999)
        d.guardar(s)
        assertEquals("abierta", d.sesionAbierta()?.id)
        assertEquals(7, d.sesiones.first().size)

        d.guardarDescanso(DescansoEnCurso(123, 240, "descanso"))
        assertEquals(DescansoEnCurso(123, 240, "descanso"), d.leerDescanso())
        // No viaja en el respaldo: es estado de la app nativa.
        assertEquals(null, d.exportar("x").ajustes.find { it.clave == "descanso" })
        d.guardarDescanso(null)
        assertNull(d.descanso.first())
    }
}
