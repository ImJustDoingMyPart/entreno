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

    @Test
    fun unaRutinaSeSumaSinTocarElHistorial() = conBase { d ->
        d.importar(Respaldo.leer(respaldo))
        val antes = d.exportar("x")
        val rutina = Respaldo.leer(
            """{"formato":"entreno","version":1,
            "ejercicios":[{"id":"nuevo","nombre":"Uno nuevo","nivel":"basico","variantes":[],"corporal":false,"musculos":{}}],
            "programas":[{"id":"otra","nombre":"Otra","activo":true,"plantillas":[{"id":"o1","nombre":"Día 1","slots":[{"id":"o1a","ejercicioId":"nuevo","prescripcion":"3x5@8","superserie":false}]}]}]}""",
        )
        d.sumarRutina(rutina)
        val con = d.exportar("x")
        assertEquals(antes.copy(ejercicios = con.ejercicios, programas = con.programas), con)
        assertEquals(antes.ejercicios.toSet(), con.ejercicios.filter { it.id != "nuevo" }.toSet())
        assertEquals(listOf("otra"), con.programas.filter { it.activo }.map { it.id })
        // Volver a la de antes deja los programas como estaban, más la rutina guardada.
        d.usarPrograma(antes.programas.first { it.activo }.id)
        assertEquals(antes.programas.toSet(), d.exportar("x").programas.filter { it.id != "otra" }.toSet())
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
