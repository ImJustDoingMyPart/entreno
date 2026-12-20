package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProgresoCardioTest {
    private fun c(fecha: String, tipo: TipoCarrera, distancia: Double = 0.0, tiempo: Double = 0.0, tramos: Tramos? = null, rpe: Double? = null) =
        Carrera(fecha, fecha, tipo, distancia, tiempo, "", tramos, "", rpe)

    @Test
    fun `metros a ritmo de la especifica, con el cortado`() {
        val l = ProgresoCardio.especifica(listOf(
            c("2026-12-01", TipoCarrera.ESPECIFICA, tramos = Tramos(400, 5, 120, 250)),
            c("2026-11-20", TipoCarrera.ESPECIFICA, tramos = Tramos(400, 4, 120)),
            c("2026-11-25", TipoCarrera.FACIL),
        ))
        assertEquals(listOf(1600.0, 2250.0), l.map { it.valor })
        assertEquals("5 × 400 m + 250 · pausa 2 min", l.last().detalle)
    }

    @Test
    fun `la larga se lleva al tiempo de la ultima`() {
        // 6 km en 40 min y 7 km en 45 min: la primera, a 45 min, son 6.750 m.
        val (min, l) = ProgresoCardio.larga(listOf(
            c("2026-11-01", TipoCarrera.LARGA, 6000.0, 2400.0),
            c("2026-11-08", TipoCarrera.LARGA, 7000.0, 2700.0, rpe = 6.0),
        ))!!
        assertEquals(45, min)
        assertEquals(listOf(6750.0, 7000.0), l.map { it.valor })
        assertEquals("7 km en 45:00 · RPE 6", l.last().detalle)
        assertNull(ProgresoCardio.larga(emptyList()))
    }

    @Test
    fun `los tests de 2400 y la meta`() {
        val carreras = listOf(
            c("2026-10-01", TipoCarrera.TEST, 2400.0, 960.0),
            c("2026-11-24", TipoCarrera.TEST, 2400.0, 950.4),
        )
        assertEquals(listOf("6:40/km", "6:36/km"), ProgresoCardio.tests(carreras).map { it.detalle })
        val m = ProgresoCardio.meta(MetaCardio("Prueba", "2027-03-01", 2400, 720), carreras, LocalDate.parse("2026-12-10"))
        assertEquals(81, m.dias)
        assertEquals("12:00 · 5:00/km", m.objetivo)
        assertEquals("15:50 · 6:36/km (2026-11-24)", m.ultimo)
        assertEquals("Faltan 3:50 para la meta.", m.falta)
        // Un test sin distancia vale 2.400 m.
        assertEquals("6:36/km", ProgresoCardio.tests(listOf(c("2026-11-24", TipoCarrera.TEST, 0.0, 950.4))).single().detalle)
    }
}
