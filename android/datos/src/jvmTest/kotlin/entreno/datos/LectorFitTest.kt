package entreno.datos

import entreno.nucleo.Carrera
import entreno.nucleo.EventoMarcha
import entreno.nucleo.Fin
import entreno.nucleo.Guiada
import entreno.nucleo.Guion
import entreno.nucleo.Importada
import entreno.nucleo.Lugar
import entreno.nucleo.Paso
import entreno.nucleo.RegistroFit
import entreno.nucleo.Repetir
import entreno.nucleo.ResumenFit
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoEvento
import entreno.nucleo.Tramos
import entreno.nucleo.json
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.util.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LectorFitTest {
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")

    /** Lo que la PWA guarda de un FIT, en la forma del vector (los números como los escribe JSON). */
    private fun comoPwa(r: Importada) = buildJsonObject {
        put("fecha", r.fecha)
        put("distancia", r.distancia)
        put("tiempo", r.tiempo)
        put("fc", r.fc?.let { buildJsonObject { put("media", it.media); put("max", it.max) } } ?: kotlinx.serialization.json.JsonNull)
        put("vueltas", buildJsonArray { r.vueltas.forEach { v -> add(buildJsonObject { put("distancia", v.distancia); put("tiempo", v.tiempo); put("fc", v.fc) }) } })
        put("gps", r.gps)
    }

    /** Compara números por valor: el JSON de JavaScript escribe 1000 y Kotlin 1000.0. */
    private fun normal(e: kotlinx.serialization.json.JsonElement): Any? = when (e) {
        is JsonObject -> e.mapValues { normal(it.value) }
        is kotlinx.serialization.json.JsonArray -> e.map(::normal)
        is JsonPrimitive -> if (e.isString) e.content else e.content.toDoubleOrNull() ?: e.content
        else -> null
    }

    @Test
    fun `da lo mismo que la PWA`() {
        val casos = json.parseToJsonElement(javaClass.getResource("/vectores/fit.json")!!.readText()).jsonArray
        for (c in casos.map { it.jsonObject }) {
            val bytes = Base64.getDecoder().decode(c["fit"]!!.jsonPrimitive.content)
            val nombre = c["nombre"]!!.jsonPrimitive.content
            val r = runCatching { ResumenFit.resumir(LectorFit.leer(bytes), zona) }
            val ok = c["ok"]
            if (ok != null) assertEquals(normal(ok), normal(comoPwa(r.getOrThrow())), nombre)
            else assertEquals(c["error"]!!.jsonPrimitive.content, r.exceptionOrNull()?.message, nombre)
        }
    }

    @Test
    fun `la cadencia sale en pasos y los registros con su hora`() {
        val c = json.parseToJsonElement(javaClass.getResource("/vectores/fit.json")!!.readText()).jsonArray.first().jsonObject
        val r = ResumenFit.resumir(LectorFit.leer(Base64.getDecoder().decode(c["fit"]!!.jsonPrimitive.content)), zona)
        assertEquals(164.0, r.cadencia)
        assertEquals(listOf(0.0, 2.5, 5.0, 7.5, 10.0), r.registros.map { it.distancia })
        assertEquals(1000L, r.registros[1].ts - r.registros[0].ts)
        // El vector trae 100 semicírculos: 100 × 180 / 2^31 grados.
        assertEquals(8.381903171539307e-6, ResumenFit.recorrido(r).first().lat)
        assertEquals(5, ResumenFit.recorrido(r).size)
    }

    @Test
    fun `una especifica afuera cuenta los tramos con los metros del reloj`() {
        // Tramo de 140 s y pausa de 120 s, tres veces; el reloj marca 2,9 m/s en los tramos y 1 m/s en el resto.
        val guion = Guion(
            "g", "Específica",
            bloques = listOf(
                Paso("Rampa", Fin.Tiempo(60)),
                Repetir(3, listOf(Paso("Tramo", Fin.Tiempo(140), cuenta = true), Paso("Pausa", Fin.Tiempo(120))), sinUltimo = true),
                Paso("Vuelta a la calma", Fin.Tiempo(60), calma = true),
            ),
            escalon = Tramos(400, 3, 120),
        )
        val t0 = 1_000_000_000L
        // El tercero se corta a los 100 s.
        val eventos = listOf(EventoMarcha(t0, TipoEvento.INICIO), EventoMarcha(t0 + (60 + 260 * 2 + 100) * 1000L, TipoEvento.CORTAR), EventoMarcha(t0 + (60 + 260 * 2 + 100 + 60) * 1000L, TipoEvento.FIN))
        val velocidad = { s: Int -> val enCiclo = (s - 60) % 260; if (s >= 60 && enCiclo < 140 && s < 60 + 260 * 2 + 100) 2.9 else 1.0 }
        var metros = 0.0
        val registros = (0..800).map { s -> RegistroFit(t0 + s * 1000L, metros, true).also { metros += velocidad(s) } }
        val c = Carrera("c", "2026-12-03", TipoCarrera.ESPECIFICA, 0.0, 740.0, "", Tramos(400, 2, 120, 250), "", lugar = Lugar.CALLE, guiada = Guiada(guion, eventos))
        val r = Importada("2026-12-03", 2100.0, 740.0, null, emptyList(), gps = true, inicio = t0, registros = registros)
        val hecha = ResumenFit.completar(c, r)
        // 140 s × 2,9 = 406 m: los dos primeros cuentan; del tercero salen 290 m.
        assertEquals(Tramos(400, 2, 120, 290), hecha.tramos)
        assertEquals(2100.0, hecha.distancia)
        assertEquals(406.0, hecha.guiada!!.metros!![1])
    }

    /** Los dos FIT del vault, a mano: `ENTRENO_FIT=/ruta/a.fit:/ruta/b.fit ./gradlew :datos:jvmTest`. */
    @Test
    fun `los FIT reales, si se pasan`() {
        val rutas = System.getenv("ENTRENO_FIT")?.split(':')?.filter { it.isNotBlank() } ?: return
        for (ruta in rutas) {
            val r = ResumenFit.resumir(LectorFit.leer(File(ruta).readBytes()), zona)
            println("$ruta: ${r.fecha} ${r.distancia} m en ${r.tiempo} s, fc ${r.fc}, cadencia ${r.cadencia}, gps ${r.gps}, ${r.vueltas.size} vueltas, ${r.registros.size} registros")
            assertTrue(r.registros.isNotEmpty())
        }
    }
}
