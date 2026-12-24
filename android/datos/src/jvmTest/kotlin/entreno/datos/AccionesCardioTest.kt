package entreno.datos

import entreno.nucleo.Fin
import entreno.nucleo.Guion
import entreno.nucleo.GuionesRotacion
import entreno.nucleo.Lugar
import entreno.nucleo.MetaCardio
import entreno.nucleo.Paso
import entreno.nucleo.PlanCarrera
import entreno.nucleo.PreferenciasCardio
import entreno.nucleo.Respaldo
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoRot
import entreno.nucleo.Tramos
import entreno.nucleo.TipoEvento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AccionesCardioTest {
    private val parametros = PlanCarrera.ParametrosRotacion(40, 30, PlanCarrera.ESCALONES[0], PlanCarrera.PASOS_UMBRAL[0], false, 10)
    private val especifica = GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CINTA, parametros)!!

    private suspend fun conBase(bloque: suspend (Datos) -> Unit) {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        try {
            bloque(d)
        } finally {
            d.cerrar(); f.delete()
        }
    }

    @Test
    fun unaEspecificaCortadaDePuntaAPunta() = runTest {
        conBase { d ->
            var reloj = 1_800_000_000_000L
            var respaldos = 0
            val a = AccionesCardio(d, { reloj }, { "carrera1" }, { TimeZone.of("America/Argentina/Buenos_Aires") }, { respaldos++ })
            val inicio = reloj
            a.empezar(especifica, Lugar.CINTA, TipoCarrera.ESPECIFICA)
            // Empezar de nuevo devuelve la misma.
            reloj += 1000
            assertEquals(inicio, a.empezar(especifica, Lugar.CALLE, TipoCarrera.LIBRE).eventos.single().ts)
            // Rampa (3 pasos), pasada y pausa con sus llegadas (la primera rampa también): 5 × 10 + 500 s.
            // Después la llegada y el primer tramo (150), la llegada y la pausa (130) y otra llegada (10).
            // Se corta a los 87 s del segundo tramo.
            reloj = inicio + (550 + 150 + 130 + 10 + 87) * 1000L
            a.cortar()
            // La marcha no viaja en el respaldo.
            assertNull(d.exportar("x").ajustes.find { it.clave == "marcha" })
            reloj += 2_000
            a.deshacer()
            reloj += 10_000
            // Pasados los 5 s ya no hay nada que deshacer.
            assertEquals(3, a.deshacer()!!.eventos.size)
            reloj = inicio + (550 + 150 + 130 + 10 + 87) * 1000L + 12_000
            a.cortar()
            reloj += 300_000
            val c = a.terminar(8.0, "bien")!!
            assertEquals(Tramos(400, 1, 120, 280), c.tramos)
            assertEquals(Lugar.CINTA, c.lugar)
            assertEquals(1, respaldos)
            assertNull(d.leerMarcha())
            assertNotNull(c.guiada)
            assertEquals(c, d.carreras.first().single())
        }
    }

    @Test
    fun loNuevoVaYVuelveEnElRespaldo() = runTest {
        conBase { d ->
            val a = AccionesCardio(d, { 1_800_000_000_000L }, { "c" })
            d.guardarCardio(PreferenciasCardio(margen = 15, cadencia = 172))
            d.guardarGuiones(listOf(especifica))
            d.guardarMetaCardio(MetaCardio("Prueba", "2027-03-01", 2400, 840))
            assertEquals(15, a.empezar(especifica, Lugar.CINTA, TipoCarrera.ESPECIFICA).margen)
            a.terminar(null, "")
            val antes = d.exportar("x")
            d.importar(Respaldo.leer(antes.escribir()))
            assertEquals(antes, d.exportar("x"))
            assertEquals(listOf(especifica), d.guiones.first())
            assertEquals(172, d.leerCardio().cadencia)
            assertEquals(2400, d.metaCardio.first()?.metros)
        }
    }

    @Test
    fun `el test guarda el tiempo del tramo abierto`() = runTest {
        conBase { d ->
            var reloj = 1_800_000_000_000L
            val a = AccionesCardio(d, { reloj }, { "test1" }, { TimeZone.of("America/Argentina/Buenos_Aires") })
            val g = GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CALLE, parametros.copy(tocaTest = true))!!
            a.empezar(g, Lugar.CALLE, TipoCarrera.TEST, "test")
            // Rampa 10 min, dos pasadas de 20 s con 1:30 entre ellas y 2 min: el test arranca a los 850 s.
            reloj += (850 + 912) * 1000L
            a.saltar()
            reloj += 300 * 1000L
            val c = a.terminar(9.0, "")!!
            assertEquals(912.0, c.tiempo)
            assertEquals("test", c.intervalos)
            assertEquals(TipoCarrera.TEST, c.tipo)
        }
    }

    @Test
    fun `dos acciones a la vez no pierden eventos`() = runTest {
        conBase { d ->
            val reloj = AtomicLong(1_800_000_000_000L)
            val a = AccionesCardio(d, { reloj.incrementAndGet() }, { "c" })
            val muchos = Guion("m", "Muchos", bloques = List(200) { Paso("Paso", Fin.Tiempo(600)) })
            a.empezar(muchos, Lugar.CALLE, TipoCarrera.LIBRE)
            withContext(Dispatchers.Default) { List(100) { launch { a.saltar() } }.joinAll() }
            assertEquals(101, d.leerMarcha()!!.eventos.size)
        }
    }

    @Test
    fun `un extra olvidado se cierra a los 30 minutos y una pausa queda como esta`() = runTest {
        conBase { d ->
            val inicio = 1_800_000_000_000L
            var reloj = inicio
            val a = AccionesCardio(d, { reloj }, { "o" }, { TimeZone.of("America/Argentina/Buenos_Aires") })
            val g = Guion("corto", "Corto", bloques = listOf(Paso("Trote", Fin.Tiempo(60))))
            a.empezar(g, Lugar.CALLE, TipoCarrera.LIBRE)
            reloj = inicio + (60 + 1799) * 1000L
            assertEquals(1, a.cerrarOlvidada()!!.eventos.size)
            // La app lo ve tres horas después: vale la hora del tope.
            reloj = inicio + 3 * 3_600_000L
            val fin = a.cerrarOlvidada()!!.eventos.last()
            assertEquals(TipoEvento.FIN to inicio + (60 + 1800) * 1000L, fin.tipo to fin.ts)
            assertEquals(1860.0, a.terminar(null, "")!!.tiempo)

            a.empezar(g, Lugar.CALLE, TipoCarrera.LIBRE)
            reloj += 10_000
            a.pausar()
            reloj += 3 * 3_600_000L
            assertEquals(2, a.cerrarOlvidada()!!.eventos.size)
            assertEquals(3, a.seguir()!!.eventos.size)
        }
    }

    @Test
    fun terminarDeExtraCierraElReloj() = runTest {
        conBase { d ->
            var reloj = 1_800_000_000_000L
            val a = AccionesCardio(d, { reloj }, { "extra" }, { TimeZone.of("America/Argentina/Buenos_Aires") })
            val g = Guion("corto", "Corto", bloques = listOf(Paso("Trote", Fin.Tiempo(60))))
            a.empezar(g, Lugar.CALLE, TipoCarrera.LIBRE)
            reloj += 100_000
            // El guion terminó a los 60 s; saltar ya no anota nada.
            assertEquals(1, a.saltar()!!.eventos.size)
            assertEquals(2, a.parar()!!.eventos.size)
            reloj += 300_000
            assertEquals(100.0, a.terminar(null, "")!!.tiempo)
        }
    }
}
