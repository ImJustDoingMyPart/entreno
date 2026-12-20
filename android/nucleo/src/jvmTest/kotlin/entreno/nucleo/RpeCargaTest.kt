package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `rpe.test.ts`. */
class RpeTest {
    @Test
    fun celdasConocidas() {
        assertEquals(1.0, Rpe.fraccion(1, 10.0))
        assertEquals(0.739, Rpe.fraccion(8, 8.0), 0.005)
        assertEquals(0.837, Rpe.fraccion(5, 9.0), 0.005)
        assertEquals(0.586, Rpe.fraccion(12, 6.5), 0.005)
    }

    @Test
    fun extrapolaYLoAvisa() {
        assertTrue(Rpe.enTabla(12, 6.5))
        assertFalse(Rpe.enTabla(15, 8.0))
        assertTrue(Rpe.fraccion(15, 8.0) < Rpe.fraccion(12, 8.0))
    }

    @Test
    fun laDominada() {
        val v = Rpe.e1rm(94.0, 8, 8.0)
        assertTrue(v > 124 && v < 130)
    }

    @Test
    fun masRpeMenosE1rm() = assertTrue(Rpe.e1rm(137.5, 8, 10.0) < Rpe.e1rm(137.5, 8, 7.0))

    @Test
    fun elEsperadoInvierteLaTabla() = assertEquals(8.0, Rpe.rpeEsperado(0.739 * 200, 8, 200.0))
}

/** `carga.test.ts`, la parte de cargas. */
class CargaTest {
    private fun ctx(e1: Double, corporal: Boolean = false) = ContextoBase(e1, e1, corporal, 79.0, 2.5)
    private val e1De = { s: SerieRegistro -> s.hecho?.let { h -> if (h.rpe != null && h.peso != null) Rpe.e1rm(h.peso, h.reps, h.rpe) else null } }
    private fun List<SerieRegistro>.hecha(i: Int, h: SerieHecha) = mapIndexed { j, s -> if (j == i) s.copy(hecho = h) else s }

    @Test
    fun topPorTablaYBackOffsConElDia() {
        val p = prescripcion("8@7, 2x8@62.5%")
        var series = Cargas.asignarCargas(p, Cargas.desplegar(p), ctx(192.5), e1rmDe = e1De)
        assertEquals(135.0, series[0].objetivo.peso)
        assertEquals(120.0, series[1].objetivo.peso)
        series = Cargas.asignarCargas(p, series.hecha(0, SerieHecha(140.0, 8, 7.0, 0)), ctx(192.5), e1rmDe = e1De)
        assertEquals(125.0, series[1].objetivo.peso)
        assertEquals(125.0, series[2].objetivo.peso)
    }

    @Test
    fun backOffRelativa() {
        val p = prescripcion("2x8@8, -10% 2x8")
        val series = Cargas.desplegar(p).hecha(0, SerieHecha(100.0, 8, 8.0, 0))
        assertEquals(90.0, Cargas.asignarCargas(p, series, ctx(130.0), e1rmDe = e1De)[2].objetivo.peso)
    }

    @Test
    fun corporalDevuelveElLastre() {
        val p = prescripcion("8@8")
        assertEquals(15.0, Cargas.asignarCargas(p, Cargas.desplegar(p), ctx(127.0, corporal = true), e1rmDe = e1De)[0].objetivo.peso)
    }

    @Test
    fun myoHeredaLaCarga() {
        val p = prescripcion("12@9 +myo 3x4, 3x8@60%")
        val series = Cargas.desplegar(p)
        val myo = TipoSerie.MYO
        assertEquals(listOf(null, myo, myo, myo, null, null, null), series.map { it.tipo })
        val con = Cargas.asignarCargas(p, series, ctx(100.0), e1rmDe = e1De)
        assertEquals(con[0].objetivo.peso, con[1].objetivo.peso)
    }
}

/** `carga.test.ts`, la parte del día estresante. */
class EstresTest {
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")
    private val hoy = LocalDate(2026, 10, 10)
    private fun dia(fecha: String, horas: Double, sueno: Double) = DiaEstres(fecha, horas, sueno, "")

    @Test
    fun guardiaAyer() {
        val e = Estres.evaluar(listOf(dia("2026-10-09", 24.0, 3.0)), emptyList(), hoy, zona)
        assertTrue(e.recortarBackoff)
        assertTrue(e.sinCalidad)
        assertTrue(e.avisos.any { it.texto.startsWith("Día después") })
    }

    @Test
    fun trasLaPrimeraFuerzaYaNoRecorta() {
        val inicio = LocalDateTime(2026, 10, 10, 9, 0).toInstant(zona).toEpochMilliseconds()
        val e = Estres.evaluar(listOf(dia("2026-10-08", 24.0, 3.0)), listOf(sesion(emptyList(), inicio = inicio, fin = 1)), hoy, zona)
        assertFalse(e.recortarBackoff)
        assertTrue(e.sinCalidad)
    }

    @Test
    fun jornadaLargaConBuenSueno() =
        assertFalse(Estres.evaluar(listOf(dia("2026-10-09", 12.0, 8.0)), emptyList(), hoy, zona).recortarBackoff)
}
