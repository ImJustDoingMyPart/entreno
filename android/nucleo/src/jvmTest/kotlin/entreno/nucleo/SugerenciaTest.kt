package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `sugerencia.test.ts`. */
class SugerenciaTest {
    private val sq = ejercicio("sq", e1rmRef = 190.0)
    private val dia1 = "3x1-3@7-9"

    private fun vez(inicio: Long, slotId: String, presc: String, series: List<SerieRegistro>, ejercicioId: String = "sq") =
        sesion(listOf(ItemSesion(slotId, ejercicioId, presc, false, series)), id = "s$inicio", inicio = inicio, pesoCorporal = 78.0)

    private fun pedir(
        linea: String,
        sesiones: List<Sesion>,
        hoy: List<SerieRegistro> = emptyList(),
        ej: Ejercicio = sq,
        grupo: Int = 0,
        slotId: String = "d1",
    ) = Sugerencias.sugerir(
        DatosSugerencia(ej, slotId, linea, null, sesiones, 78.0, 2.5), grupo, prescripcion(linea).grupos[grupo], hoy,
    )

    private fun pide(peso: Double?, reps: Int?, s: Sugerencia?) = assertEquals(peso to reps, s!!.peso to s.reps, s.motivo)
    private fun tres(a: SerieRegistro, b: SerieRegistro = a, c: SerieRegistro = a) = listOf(vez(1, "d1", dia1, listOf(a, b, c)))

    @Test
    fun primeraVezConDescuento() = pide(147.5, 3, pedir(dia1, listOf(vez(1, "viejo", "6-8@7", listOf(serie(137.5, 8, 7.5))))))

    @Test
    fun sinHistorialNiReferencia() = pide(null, 3, pedir(dia1, emptyList(), ej = sq.copy(e1rmRef = null)))

    @Test
    fun laReferenciaPoneElTecho() =
        assertEquals(147.5, pedir(dia1, listOf(vez(1, "viejo", "3@8", listOf(serie(170.0, 3, 8.0)))), ej = sq.copy(e1rmRef = 175.0))?.peso)

    @Test
    fun topeDelRangoSube() = pide(147.5, 3, pedir(dia1, tres(serie(145.0, 3, 8.0))))

    @Test
    fun unaCortaMismaCarga() = pide(150.0, 3, pedir(dia1, tres(serie(150.0, 3, 9.0), c = serie(150.0, 2, 9.0))))

    @Test
    fun medioPuntoDeMasMismaCarga() = pide(150.0, 3, pedir(dia1, tres(serie(150.0, 3, 9.5), serie(150.0, 3, 9.0), serie(150.0, 3, 9.0))))

    @Test
    fun unPuntoDeMasBaja() = pide(150.0, 3, pedir(dia1, tres(serie(160.0, 2, 10.0))))

    @Test
    fun sinRegistrarNoSube() =
        assertEquals(145.0, pedir(dia1, tres(serie(145.0, 3, 8.0), c = SerieRegistro(0, null, SIN_OBJETIVO, null)))?.peso)

    @Test
    fun cadaSlotPorSuCuenta() {
        val h = listOf(
            vez(2, "d3", "2x3-6@7-9", listOf(serie(140.0, 6, 8.0), serie(140.0, 6, 8.0))),
            vez(1, "d1", dia1, listOf(serie(145.0, 3, 8.0))),
        )
        assertEquals(147.5, pedir(dia1, h)?.peso)
        pide(142.5, 6, pedir("2x3-6@7-9", h, slotId = "d3"))
    }

    @Test
    fun dentroDeLaSesion() {
        pide(147.5, 3, pedir(dia1, emptyList(), listOf(serie(147.5, 3, 8.0))))
        pide(145.0, 3, pedir(dia1, emptyList(), listOf(serie(147.5, 3, 9.5))))
    }

    @Test
    fun enUnCorporalEsElLastre() {
        val chin = sq.copy(id = "chin", corporal = true, e1rmRef = null)
        val h = listOf(vez(1, "d1", "2x5-8@8-9", listOf(serie(10.0, 8, 8.0), serie(10.0, 8, 8.5)), "chin"))
        assertEquals(12.5, pedir("2x5-8@8-9", h, ej = chin)?.peso)
    }

    @Test
    fun corporalNoPideAsistencia() {
        val push = sq.copy(id = "push", corporal = true, e1rmRef = null)
        val h = listOf(vez(1, "viejo", "3x12-20@8", listOf(serie(0.0, 15, 8.0)), "push"))
        assertEquals(0.0, pedir("2x12-20@8-9", h, ej = push)?.peso)
    }

    @Test
    fun cargaFijaProgresaEnReps() {
        val kb = sq.copy(id = "kb", nivel = Nivel.ACCESORIO, e1rmRef = 27.5, cargaFija = 18.0)
        val p = "2x8-15@8-9"
        pide(18.0, 11, pedir(p, emptyList(), ej = kb))
        // Lo hecho en otro día pesa más que la referencia.
        val otroDia = listOf(vez(1, "d2", "2x6-12@8-9", listOf(serie(18.0, 7, 10.0)), "kb"))
        assertTrue(pedir("2x6-12@8-9", otroDia, ej = kb, slotId = "d4")!!.reps!! <= 7)
        fun antes(a: Int, b: Int, rpe: Double = 8.5) = listOf(vez(1, "d1", p, listOf(serie(18.0, a, rpe), serie(18.0, b, rpe)), "kb"))
        pide(18.0, 11, pedir(p, antes(11, 10), ej = kb))
        pide(18.0, 15, pedir(p, antes(15, 15), ej = kb))
        pide(18.0, 10, pedir(p, antes(11, 10, 9.5), ej = kb))
        pide(18.0, 10, pedir(p, emptyList(), listOf(serie(18.0, 11, 9.5)), kb))
    }

    @Test
    fun amrapPideSuperarLaMarca() {
        val push = sq.copy(id = "push", corporal = true, e1rmRef = null)
        val p = "7min amrap"
        pide(0.0, null, pedir(p, emptyList(), ej = push))
        pide(0.0, 81, pedir(p, listOf(vez(1, "d1", p, listOf(serie(0.0, 80, null)), "push")), ej = push))
        val kb = sq.copy(id = "kb", cargaFija = 18.0)
        pide(18.0, null, pedir("6-12@8-9, amrap", emptyList(), listOf(serie(18.0, 8, 8.5)), kb, grupo = 1))
    }

    @Test
    fun clustersPorSuSeriePrincipal() {
        val p = "2x6@7-9 +cluster 20s"
        pide(102.5, 6, pedir(p, listOf(vez(1, "d1", p, listOf(serie(100.0, 6, 8.0), serie(100.0, 6, 8.5))))))
    }

    @Test
    fun conCargaPorPorcentajeNoSugiere() = assertNull(pedir("8@8, 3x8@60%", emptyList(), grupo = 1))
}
