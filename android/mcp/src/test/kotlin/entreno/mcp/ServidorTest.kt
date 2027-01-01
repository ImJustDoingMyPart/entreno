package entreno.mcp

import entreno.nucleo.Respaldo
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.*
import java.io.File
import kotlin.test.*
import kotlin.time.Instant

class ServidorTest {
    /** El respaldo de prueba que escribe la PWA junto a los vectores del núcleo. */
    private val texto = File("../nucleo/src/jvmTest/resources/vectores/respaldo.json").readText().let { crudo ->
        val j = Json.parseToJsonElement(crudo).jsonObject
        if (j["formato"] != null) crudo else j.getValue("respaldo").toString()
    }
    private val respaldo = Respaldo.leer(texto)
    private val ahora = (respaldo.sesiones.maxOfOrNull { it.inicio } ?: 0) + 86_400_000
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")
    private val registro = Registro(respaldo, "prueba.json", ahora, zona)
    private val servidor = Servidor { registro }

    private fun pedir(metodo: String, params: String = "{}") =
        Json.parseToJsonElement(servidor.atender("""{"jsonrpc":"2.0","id":1,"method":"$metodo","params":$params}""")!!).jsonObject

    private fun llamar(nombre: String, argumentos: String = "{}"): Pair<String, Boolean> {
        val r = pedir("tools/call", """{"name":"$nombre","arguments":$argumentos}""").getValue("result").jsonObject
        return r.getValue("content").jsonArray[0].jsonObject.getValue("text").jsonPrimitive.content to r.getValue("isError").jsonPrimitive.boolean
    }

    @Test fun saludoYLista() {
        val inicio = pedir("initialize", """{"protocolVersion":"2025-06-18"}""").getValue("result").jsonObject
        assertEquals("entreno", inicio.getValue("serverInfo").jsonObject.getValue("name").jsonPrimitive.content)
        val nombres = pedir("tools/list").getValue("result").jsonObject.getValue("tools").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }
        assertEquals(listOf("resumen", "sesiones", "ejercicio", "cardio", "contexto"), nombres)
        assertNull(servidor.atender("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
    }

    @Test fun cadaHerramientaResponde() {
        for (h in listOf("resumen", "sesiones", "ejercicio", "cardio", "contexto")) {
            val (t, fallo) = llamar(h, """{"desde":"2000-01-01"}""")
            assertFalse(fallo, "$h: $t")
            assertTrue(t.startsWith("Datos del respaldo"), h)
        }
    }

    @Test fun unEjercicioConSuHistoria() {
        val usado = respaldo.sesiones.first { it.fin != null }.items.first { i -> i.series.any { it.hecho != null } }.ejercicioId
        val nombre = respaldo.ejercicios.first { it.id == usado }.nombre
        val (t, fallo) = llamar("ejercicio", """{"nombre":"${nombre.uppercase()}"}""")
        assertFalse(fallo, t)
        assertTrue("## $nombre" in t && "(pedido y hecho)" in t, t)
    }

    @Test fun loQueFallaSeDice() {
        assertTrue(llamar("ejercicio", """{"nombre":"no existe esto"}""").first.contains("No hay ningún ejercicio"))
        assertTrue(llamar("sesiones", """{"desde":"ayer"}""").second)
        assertEquals(-32601, pedir("inventado").getValue("error").jsonObject.getValue("code").jsonPrimitive.int)
        val vacia = kotlin.io.path.createTempDirectory().toFile()
        val sin = Servidor { Registro.leer(vacia) }.atender("""{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"resumen"}}""")!!
        assertTrue("Respaldar ahora" in sin, sin)
    }

    @Test fun ganaElExportadoMasNuevoYNoElRoto() {
        val d = kotlin.io.path.createTempDirectory().toFile()
        fun con(fecha: Long) = respaldo.copy(exportado = Instant.fromEpochMilliseconds(fecha).toString()).escribir()
        File(d, "entreno-auto-2099-01-01_000000.json").writeText(con(ahora - 1_000_000))
        File(d, "entreno-auto-2000-01-01_000000.json").writeText(con(ahora))
        File(d, "entreno-auto-2100-01-01_000000.json").writeText("{ a medias")
        File(d, "entreno-auto-x.sync-conflict-1.json").writeText(con(ahora + 1_000_000))
        assertEquals("entreno-auto-2000-01-01_000000.json", Registro.leer(d, ahora, zona).archivo)
    }
}
