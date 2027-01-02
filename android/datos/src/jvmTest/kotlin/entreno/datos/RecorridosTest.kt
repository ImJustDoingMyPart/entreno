package entreno.datos

import entreno.nucleo.Fin
import entreno.nucleo.Guion
import entreno.nucleo.Importada
import entreno.nucleo.Lugar
import entreno.nucleo.MedidoCon
import entreno.nucleo.Paso
import entreno.nucleo.Pulso
import entreno.nucleo.PuntoPista
import entreno.nucleo.RegistroFit
import entreno.nucleo.ResumenFit
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoEvento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La salida grabada con el teléfono, del primer punto a la carrera. Las pistas son inventadas, sobre el ecuador. */
class RecorridosTest {
    private val inicio = 1_800_000_000_000L
    private val reloj = AtomicLong(inicio)
    private val porMetro = 360 / 40_030_230.0

    private val test = Guion("rotacion-test", "Test", bloques = listOf(Paso("Suave", Fin.Tiempo(100)), Paso("Test", Fin.Distancia(2400)), Paso("Vuelta a la calma", Fin.Tiempo(300), calma = true)))
    private val trote = Guion("trote", "Trote", bloques = listOf(Paso("Trote", Fin.Tiempo(600))))

    /** A 4 m/s, un punto por segundo. */
    private fun punto(s: Int) = PuntoPista(inicio + s * 1000L, 0.0, s * 4 * porMetro, 5.0)

    private suspend fun conTodo(bloque: suspend (Datos, AccionesCardio, File) -> Unit) {
        val carpeta = createTempDirectory("recorridos").toFile()
        val d = abrirBase(File(carpeta, "entreno.db").absolutePath)
        try {
            bloque(d, acciones(d, carpeta), carpeta)
        } finally {
            d.cerrar(); carpeta.deleteRecursively()
        }
    }

    private var id = 0
    private fun acciones(d: Datos, carpeta: File) =
        AccionesCardio(d, reloj::get, { "c${++id}" }, { TimeZone.of("America/Argentina/Buenos_Aires") }, recorridos = Recorridos(carpeta))

    private fun grabar(r: Recorridos, desde: Int, hasta: Int) = (desde..hasta).forEach { r.sumar(punto(it)) }

    private fun fit() = Importada(
        "2027-01-15", 3000.0, 1100.0, Pulso(150.0, 170.0), emptyList(), gps = true, inicio = inicio,
        registros = (0..1100).map { RegistroFit(inicio + it * 1000L, it * 4.0, true, 0.0, it * 4 * porMetro) },
    )

    @Test
    fun `el test lo mide el telefono y el FIT no lo cambia`() = runTest {
        conTodo { d, _, carpeta ->
            val r = Recorridos(carpeta)
            val a = AccionesCardio(d, reloj::get, { "test" }, { TimeZone.UTC }, recorridos = r)
            assertTrue(a.empezar(test, Lugar.CALLE, TipoCarrera.TEST, gps = true).gps)
            grabar(r, 0, 701)
            reloj.set(inicio + 701_000)
            a.parciales(listOf(100.0, 100.0))
            // Una lista más corta (la guía se reinició) no pisa lo que había.
            assertEquals(2, a.parciales(listOf(100.0))!!.parciales!!.size)
            assertEquals(TipoEvento.META, a.meta(inicio + 700_000, List(6) { 100.0 })!!.eventos.last().tipo)
            // Ya pasó a la calma: otra no entra.
            assertEquals(2, a.meta(inicio + 700_500, emptyList())!!.eventos.size)
            reloj.set(inicio + 900_000)
            val c = a.terminar(9.0, "", distancia = 2500.0)!!
            assertEquals(Triple(2400.0, 600.0, MedidoCon.TELEFONO), Triple(c.distancia, c.tiempo, c.medidoCon))
            assertEquals(List(6) { 100.0 }, c.guiada!!.parciales)

            val hecha = ResumenFit.completar(c, fit())
            assertEquals(Triple(2400.0, 600.0, MedidoCon.TELEFONO), Triple(hecha.distancia, hecha.tiempo, hecha.medidoCon))
            assertEquals(2400.0, hecha.guiada!!.metros!![1])
            assertEquals(150.0, hecha.fc!!.media)
        }
    }

    @Test
    fun `la META llega tarde y lo que hizo el corredor manda`() = runTest {
        conTodo { _, a, _ ->
            reloj.set(inicio)
            a.empezar(test, Lugar.CALLE, TipoCarrera.TEST, gps = true)
            reloj.set(inicio + 705_000)
            a.pausar()
            assertEquals(2, a.meta(inicio + 700_000, emptyList())!!.eventos.size)
            // En los 100 s suaves no hay metros que cruzar, y una hora futura no vale.
            a.descartar()
            reloj.set(inicio)
            a.empezar(test, Lugar.CALLE, TipoCarrera.TEST, gps = true)
            reloj.set(inicio + 200_000)
            assertEquals(1, a.meta(inicio + 50_000, emptyList())!!.eventos.size)
            assertEquals(1, a.meta(inicio + 300_000, emptyList())!!.eventos.size)
        }
    }

    @Test
    fun `un parcial y una pausa a la vez no se pisan`() = runTest {
        conTodo { d, a, _ ->
            reloj.set(inicio)
            a.empezar(test, Lugar.CALLE, TipoCarrera.TEST, gps = true)
            reloj.set(inicio + 300_000)
            withContext(Dispatchers.Default) {
                listOf(launch { a.parciales(listOf(100.0)) }, launch { a.pausar() }).joinAll()
            }
            val m = d.leerMarcha()!!
            assertEquals(listOf(100.0) to TipoEvento.PAUSA, m.parciales to m.eventos.last().tipo)
        }
    }

    @Test
    fun `una salida sin FIT queda con la distancia del telefono`() = runTest {
        conTodo { d, _, carpeta ->
            val r = Recorridos(carpeta)
            val a = AccionesCardio(d, reloj::get, { "trote" }, { TimeZone.UTC }, recorridos = r)
            reloj.set(inicio)
            a.empezar(trote, Lugar.CALLE, TipoCarrera.LIBRE, gps = true)
            grabar(r, 0, 500)
            // La app muere con 501 puntos: los últimos 6 no llegaron al disco, y el último renglón quedó cortado.
            File(carpeta, "pista.jsonl").apply { writeText(readText().dropLast(5)) }
            val otro = Recorridos(carpeta)
            val b = AccionesCardio(d, reloj::get, { "trote" }, { TimeZone.UTC }, recorridos = otro)
            assertEquals(494, otro.pista().size)
            grabar(otro, 501, 510)
            reloj.set(inicio + 500_000)
            assertEquals(2000.0, b.metrosMedidos(d.leerMarcha()!!.let { it.copy(eventos = it.eventos + entreno.nucleo.EventoMarcha(reloj.get(), TipoEvento.FIN)) })!!, 0.5)
            val c = b.terminar(null, "", distancia = 2000.0)!!
            assertEquals(MedidoCon.TELEFONO, c.medidoCon)
            assertFalse(File(carpeta, "pista.jsonl").exists())
            // Un punto que llega después de guardar no deja rastro.
            otro.sumar(punto(511)); otro.bajar()
            assertFalse(File(carpeta, "pista.jsonl").exists())
            assertEquals(1, b.recorrido(c).size)
            // Nada de esto viaja en el respaldo.
            assertFalse("\"lat\"" in d.exportar("x").escribir())

            // El FIT reemplaza la distancia y el recorrido que se dibuja; borrar la carrera borra los dos.
            b.completar(c, fit())
            val hecha = d.exportar("x").carreras.single()
            assertEquals(3000.0 to MedidoCon.RELOJ, hecha.distancia to hecha.medidoCon)
            assertEquals(1101, otro.leer("trote")!!.size)
            assertEquals(hecha, ResumenFit.yaImportada(listOf(hecha), fit().copy(fecha = hecha.fecha)))
            b.borrar(hecha)
            assertNull(otro.leer("trote"))
            assertEquals(emptyList(), File(carpeta, "recorridos").list()!!.toList())
        }
    }

    @Test
    fun `corregir la distancia a mano la deja sin aparato, y en cinta no se graba`() = runTest {
        conTodo { d, _, carpeta ->
            val r = Recorridos(carpeta)
            val a = AccionesCardio(d, reloj::get, { "m${++id}" }, { TimeZone.UTC }, recorridos = r)
            reloj.set(inicio)
            a.empezar(trote, Lugar.CALLE, TipoCarrera.LIBRE, gps = true)
            grabar(r, 0, 100)
            reloj.set(inicio + 100_000)
            val c = a.terminar(null, "", distancia = 600.0)!!
            assertEquals(600.0 to null, c.distancia to c.medidoCon)
            assertFalse(a.empezar(trote, Lugar.CINTA, TipoCarrera.LIBRE, gps = true).gps)
        }
    }

    @Test
    fun `sin lugar para escribir la salida sigue y se guarda una sola vez`() = runTest {
        conTodo { d, _, carpeta ->
            // Una carpeta con el nombre del archivo: escribir ahí falla siempre.
            val traba = File(carpeta, "pista.jsonl")
            var fallos = 0
            val r = Recorridos(carpeta) { fallos++ }
            val a = AccionesCardio(d, reloj::get, { "x${++id}" }, { TimeZone.UTC }, recorridos = r)
            reloj.set(inicio)
            a.empezar(trote, Lugar.CALLE, TipoCarrera.LIBRE, gps = true)
            traba.mkdir()
            File(carpeta, "recorridos").writeText("")
            grabar(r, 0, 100)
            assertEquals(1 to 101, fallos to r.pista().size)
            reloj.set(inicio + 100_000)
            assertEquals(400.0, a.terminar(null, "")!!.distancia)
            assertNull(d.leerMarcha())
            assertEquals(1, d.exportar("x").carreras.size)
        }
    }

    @Test
    fun `al abrir se borra lo que no es de ninguna carrera`() = runTest {
        conTodo { d, _, carpeta ->
            val r = Recorridos(carpeta)
            val a = AccionesCardio(d, reloj::get, { "buena" }, { TimeZone.UTC }, recorridos = r)
            reloj.set(inicio)
            a.empezar(trote, Lugar.CALLE, TipoCarrera.LIBRE, gps = true)
            grabar(r, 0, 100)
            reloj.set(inicio + 100_000)
            a.terminar(null, "")
            r.guardarReloj("ajena", listOf(punto(0), punto(1)))
            File(carpeta, "recorridos/buena.telefono.nuevo").writeText("")
            a.empezar(trote, Lugar.CALLE, TipoCarrera.LIBRE, gps = true)
            grabar(r, 100, 120)
            a.limpiarRecorridos()
            assertEquals(listOf("buena.telefono"), File(carpeta, "recorridos").list()!!.toList())
            assertEquals(21, r.pista().size)
            // Una marcha que viniera en un respaldo no entra, y su pista se va.
            d.importar(d.exportar("x").let { it.copy(ajustes = it.ajustes + entreno.nucleo.Ajuste("marcha", kotlinx.serialization.json.JsonNull)) })
            a.limpiarRecorridos()
            assertNull(d.leerMarcha())
            assertFalse(File(carpeta, "pista.jsonl").exists())
            assertEquals(101, r.leer("buena")!!.size)
        }
    }

    @Test
    fun `el id de un respaldo no sale de la carpeta`() = runTest {
        conTodo { _, _, carpeta ->
            val r = Recorridos(carpeta)
            r.guardarReloj("../../afuera", listOf(punto(0), punto(1)))
            assertEquals(2, r.leer("../../afuera")!!.size)
            assertEquals(1, File(carpeta, "recorridos").list()!!.size)
            assertTrue(r.guardarReloj("a".repeat(400), listOf(punto(0), punto(1))))
        }
    }
}
