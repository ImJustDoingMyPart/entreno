package entreno.nucleo

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pistas inventadas, cerca de la latitud 0: ninguna coordenada real entra al repo. */
class PistaTest {
    private val porGrado = 6_371_008.8 * PI / 180
    private fun punto(seg: Double, x: Double, y: Double = 0.0, precision: Double? = 5.0) =
        PuntoPista((seg * 1000).toLong(), y / porGrado, x / porGrado, precision)

    /** Una recta a `v` m/s, un punto por segundo. */
    private fun recta(desde: Int, hasta: Int, v: Double = 4.0) = (desde..hasta).map { punto(it.toDouble(), it * v) }

    private fun ev(seg: Double, tipo: TipoEvento) = EventoMarcha((seg * 1000).toLong(), tipo)
    private val inicio = ev(0.0, TipoEvento.INICIO)

    private val plano = plano(
        Guion("t", "Test", bloques = listOf(Paso("Suave", Fin.Tiempo(100)), Paso("Test", Fin.Distancia(2400)), Paso("Vuelta a la calma", Fin.Tiempo(300), calma = true))),
        Lugar.CALLE, 0,
    )

    private fun medir(puntos: List<PuntoPista>, seg: Double, vararg e: EventoMarcha) =
        Pista.medir(plano, listOf(inicio, *e), puntos, Deporte.CORRER, (seg * 1000).toLong())

    private fun cerca(esperado: Double, real: Double, margen: Double) = assertTrue(abs(esperado - real) <= margen, "esperaba $esperado y dio $real")

    @Test
    fun unaRectaCruzaALaHoraJusta() {
        // El test empieza a los 100 s; a 4 m/s, los 2.400 m son 600 s.
        assertNull(medir(recta(0, 50), 50.0))
        assertNull(medir(recta(0, 699), 699.5)!!.cruce)
        val m = medir(recta(0, 701), 701.0)!!
        assertEquals(700_000L, m.cruce)
        assertEquals(List(6) { 100.0 }, m.parciales)
        cerca(2404.0, m.recorrido, 0.1)
    }

    @Test
    fun elCruceSeInterpolaYNoDependeDelMuestreo() {
        // Un punto cada 7 s, corridos del comienzo del test.
        val puntos = (0..110).map { punto(it * 7.0, it * 28.0) }
        assertEquals(700_000L, medir(puntos, 770.0)!!.cruce)
    }

    @Test
    fun unaVueltaDeCuatrocientos() {
        val r = 400 / (2 * PI)
        val puntos = (0..705).map { s -> punto(s.toDouble(), r * sin(s * 4.0 / r), r * cos(s * 4.0 / r)) }
        cerca(700_000.0, medir(puntos, 705.0)!!.cruce!!.toDouble(), 1000.0)
    }

    @Test
    fun seDescartanElImprecisoYElSalto() {
        val sucia = recta(0, 701).flatMap {
            when (it.ts) {
                200_000L -> listOf(it, punto(200.5, 5000.0, precision = 60.0))
                300_000L -> listOf(it, punto(300.5, 1400.0))
                else -> listOf(it)
            }
        }
        assertEquals(700_000L, medir(sucia, 701.0)!!.cruce)
        // 15 m/s no los corre nadie, pero en bici una bajada sí.
        val bajada = recta(0, 20, 15.0)
        assertEquals(1, Pista.validos(bajada, Deporte.CORRER).size)
        assertEquals(21, Pista.validos(bajada, Deporte.BICI).size)
    }

    @Test
    fun loQueNoEsUnLugarSeDescarta() {
        // Coherente punto a punto, así que el filtro de velocidad no lo ve.
        val afuera = (0..20).map { PuntoPista(it * 1000L, 125.0, 0.0) } + PuntoPista(21_000, Double.NaN, 0.0) + PuntoPista(22_000, 0.0, 181.0)
        assertTrue(Pista.validos(afuera, Deporte.CORRER).isEmpty())
        assertTrue(Pista.lineas(afuera, Deporte.CORRER).isEmpty())
    }

    @Test
    fun unaSalidaConUnPedazoDeMenosEsIncompleta() {
        fun falta(puntos: List<PuntoPista>, vararg e: EventoMarcha) = Pista.incompleta(puntos, listOf(inicio, *e), Deporte.CORRER)
        val fin = ev(600.0, TipoEvento.FIN)
        assertFalse(falta(recta(0, 600), fin))
        // Un túnel de 50 s no, 100 s sin señal sí; tampoco si se cortó antes del final o enganchó tarde.
        assertFalse(falta(recta(0, 300) + recta(350, 600), fin))
        assertTrue(falta(recta(0, 300) + recta(400, 600), fin))
        assertTrue(falta(recta(0, 300), fin))
        assertTrue(falta(recta(100, 600), fin))
        assertTrue(falta(emptyList(), fin))
        // La pausa no es un hueco, pero lo que siguió sin GPS después de ella sí.
        assertFalse(falta(recta(0, 300) + recta(400, 600), ev(300.0, TipoEvento.PAUSA), ev(400.0, TipoEvento.SIGUE), fin))
        assertTrue(falta(recta(0, 300) + recta(500, 600), ev(300.0, TipoEvento.PAUSA), ev(400.0, TipoEvento.SIGUE), fin))
    }

    @Test
    fun enPausaNoSuma() {
        // Parado de los 300 a los 400 s, caminando 200 m al costado.
        val puntos = recta(0, 300) + (301..399).map { punto(it.toDouble(), 1200.0, (it - 300) * 2.0) } + (400..805).map { punto(it.toDouble(), 1200 + (it - 400) * 4.0, 198.0) }
        val pausa = ev(300.0, TipoEvento.PAUSA)
        val sigue = ev(400.0, TipoEvento.SIGUE)
        val m = medir(puntos, 805.0, pausa, sigue)!!
        cerca(800_000.0, m.cruce!!.toDouble(), 1100.0)
        // La vuelta de la pausa no la cuenta: su tiempo es el activo.
        m.parciales.forEach { cerca(100.0, it, 1.1) }
        assertNull(medir(puntos, 399.0, pausa)!!.cruce)
    }

    @Test
    fun unHuecoSeCuentaEnLineaRecta() {
        val puntos = recta(0, 300) + recta(400, 701)
        assertEquals(700_000L, medir(puntos, 701.0)!!.cruce)
        assertFalse(medir(puntos.filter { it.ts < 350_000 }, 320.0)!!.conSenal)
        assertEquals(listOf(301, 302), Pista.lineas(puntos, Deporte.CORRER).map { it.size })
    }

    @Test
    fun sinSenalAlEmpezarNoSeMide() {
        val m = medir(recta(150, 900), 900.0)!!
        assertFalse(m.senalAlEmpezar)
        assertNull(m.cruce)
        assertTrue(m.parciales.isEmpty())
    }

    @Test
    fun laMetaDeshechaNoSeRepiteYLoPosteriorManda() {
        val meta = ev(700.0, TipoEvento.META)
        assertNull(medir(recta(0, 705), 705.0, meta))
        assertNull(medir(recta(0, 705), 705.0, meta, ev(703.0, TipoEvento.DESHACER))!!.cruce)
        // Deshacer un corte adentro del test no es deshacer la META.
        assertNotNull(medir(recta(0, 705), 705.0, ev(300.0, TipoEvento.CORTAR), ev(302.0, TipoEvento.DESHACER))!!.cruce)
        // El cruce es anterior a una pausa: el corredor ya paró.
        assertNull(medir(recta(0, 705), 705.0, ev(702.0, TipoEvento.PAUSA))!!.cruce)
    }

    @Test
    fun laDistanciaDeTodaLaSalida() {
        cerca(2000.0, Pista.distancia(recta(0, 900), listOf(inicio, ev(500.0, TipoEvento.FIN)), Deporte.CORRER), 0.1)
        assertEquals(0.0, Pista.distancia(emptyList(), listOf(inicio), Deporte.CORRER))
    }

    @Test
    fun unRenglonCortadoSeSaltea() {
        val puntos = recta(0, 3)
        assertEquals(puntos, Pista.leer(Pista.escribir(puntos)))
        assertEquals(puntos.dropLast(1), Pista.leer(Pista.escribir(puntos).dropLast(9)))
    }

    // El motor con la META.

    private fun en(seg: Double, vararg e: EventoMarcha) = posicion(plano, listOf(inicio, *e), (seg * 1000).toLong())

    @Test
    fun laMetaPasaALaCalmaYSeDeshace() {
        val meta = ev(700.0, TipoEvento.META)
        val p = en(701.0, meta)
        assertEquals(2 to MetaCruzada(1, 2400, 600), p.paso to p.meta)
        assertEquals(600, segundosAbiertos(plano, listOf(inicio, meta, ev(800.0, TipoEvento.FIN))))
        assertEquals(en(710.0), en(710.0, meta, ev(704.0, TipoEvento.DESHACER)))
        // En un paso que no termina por metros no hace nada.
        assertEquals(en(60.0), en(60.0, ev(50.0, TipoEvento.META)))
    }

    @Test
    fun laVozDelTest() {
        fun textos(a: Posicion, b: Posicion) = Locucion.cruces(plano, a, b, true).filterIsInstance<Salida.Decir>().map { it.texto }
        assertEquals(listOf("En 10 segundos, el test. Largás con el pitido final."), textos(en(89.0), en(91.0)))
        assertEquals(listOf("Test."), textos(en(99.5), en(100.5)))
        assertEquals(listOf("2.400 metros, 10 minutos.", "Vuelta a la calma. 5 minutos."), textos(en(699.5), en(700.5, ev(700.0, TipoEvento.META))))
        assertEquals("400 metros, 1 minuto 52.", Locucion.parcial(400, 112.3))
        // La guía se despierta para el aviso de largada.
        assertEquals(1000L, Locucion.espera(plano, listOf(inicio), en(89.0), 89_000))
    }

    @Test
    fun conGpsSoloCambiaElPasoDelTest() {
        val p = PlanCarrera.ParametrosRotacion(40, 30, PlanCarrera.ESCALONES[0], PlanCarrera.PASOS_UMBRAL[0], true, 10)
        val sin = GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CALLE, p)!!
        val con = GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CALLE, p, gps = true)!!
        assertEquals(listOf<Fin>(Fin.Abierto), sin.bloques.filterIsInstance<Paso>().map { it.fin }.filter { it !is Fin.Tiempo })
        assertEquals(listOf<Fin>(Fin.Distancia(2400)), con.bloques.filterIsInstance<Paso>().map { it.fin }.filter { it !is Fin.Tiempo })
        assertEquals(sin.bloques.filter { (it as? Paso)?.nombre != "Test" }, con.bloques.filter { (it as? Paso)?.nombre != "Test" })
        // Al resto de las sesiones no las toca.
        assertEquals(GuionesRotacion.guionDe(TipoRot.LARGA, Lugar.CALLE, p), GuionesRotacion.guionDe(TipoRot.LARGA, Lugar.CALLE, p, gps = true))
    }

    @Test
    fun losTestsSeComparanPorAparato() {
        fun test(fecha: String, seg: Double, con: MedidoCon?) = Carrera(fecha, fecha, TipoCarrera.TEST, 2400.0, seg, "", nota = "", medidoCon = con)
        val l = listOf(test("2026-11-24", 959.0, null), test("2027-01-10", 900.0, MedidoCon.TELEFONO))
        assertEquals(listOf(959.0), ProgresoCardio.tests(l, MedidoCon.RELOJ).map { it.valor })
        assertEquals(listOf(900.0), ProgresoCardio.tests(l, MedidoCon.TELEFONO).map { it.valor })
        val m = ProgresoCardio.meta(MetaCardio("Prueba", "2027-03-01", 2400, 840), l, kotlinx.datetime.LocalDate.parse("2027-01-11"))
        assertEquals("15:00 · 6:15/km (2027-01-10, con el teléfono)", m.ultimo)
    }
}
