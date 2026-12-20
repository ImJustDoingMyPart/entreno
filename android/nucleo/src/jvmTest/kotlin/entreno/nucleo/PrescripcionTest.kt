package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `prescripcion.test.ts`. */
class PrescripcionTest {
    private fun grupos(linea: String) = prescripcion(linea).grupos.map { it.copy(texto = "") }
    private fun g(
        series: Int = 1,
        reps: Rango? = null,
        rpe: Rango? = null,
        carga: Carga? = null,
    ) = Grupo(series = series, reps = reps, rpe = rpe, carga = carga, texto = "")

    private fun r(min: Int, max: Int = min) = Rango(min.toDouble(), max.toDouble())
    private fun pct(v: Double) = Carga.Pct(v, Carga.Base.DIA)

    @Test
    fun losCasosDelExcel() {
        assertEquals(listOf(g(reps = r(8), rpe = r(7)), g(reps = r(8), carga = pct(62.5))), grupos("8@7, 62.5% x8"))
        assertEquals(r(6), grupos("6@7, 67.5% x6")[1].reps)
        assertEquals(67.5, grupos("6@7, 67.5% x6")[1].carga?.valor)
        assertEquals(listOf(g(reps = r(6, 8), rpe = r(9)), g(3, r(8), carga = pct(70.0))), grupos("1x6-8@9, 3x8@70%"))
        val tres = grupos("8@8, 60% 3x8")[1]
        assertEquals(Triple(3, r(8), 60.0), Triple(tres.series, tres.reps, tres.carga?.valor))
        assertEquals(listOf(g(2, r(8), r(8)), g(2, r(8), carga = Carga.Rel(-10.0))), grupos("2x8@8, -10% 2x8"))
        assertEquals(listOf(g(reps = r(6, 8), rpe = r(8)), g(2, r(8), carga = pct(62.5))), grupos("6-8@8, 2x8@62.5%"))
        assertEquals(listOf(g(3, r(12), r(8, 10))), grupos("3x12@8-10"))
        assertEquals(listOf(r(7), r(8)), grupos("2x8@7, 2x8@8").map { it.rpe })
    }

    @Test
    fun amrapYAlMenos() {
        val a = grupos("1xAMRAP@9")[0]
        assertEquals(null to r(9), a.reps to a.rpe)
        val b = grupos("3x5+ @8")[0]
        assertEquals(Triple(3, r(5), true), Triple(b.series, b.reps, b.alMenos))
    }

    @Test
    fun cargas() {
        assertEquals(Carga.Pct(80.0, Carga.Base.REF), grupos("3x5@80%ref")[0].carga)
        assertEquals(Carga.Kg(100.0), grupos("3x8 @100kg")[0].carga)
        val c = grupos("100kg 3x8@8")[0]
        assertEquals(r(8) to Carga.Kg(100.0), c.rpe to c.carga)
    }

    @Test
    fun decimalConComa() {
        assertEquals(62.5, grupos("8@7, 62,5% x8")[1].carga?.valor)
        assertEquals(Rango(7.5), grupos("8@7,5")[0].rpe)
    }

    @Test
    fun myoDropsYClusters() {
        assertEquals(Extra.Myo(4, 5), grupos("15@9 +myo 4x5")[0].extra)
        assertEquals(Extra.Drop(2, 20.0), grupos("8@9 +drop 2x20%")[0].extra)
        assertEquals(Extra.Cluster(20), grupos("3x6@80% +cluster 20s")[0].extra)
    }

    @Test
    fun notaDespuesDelNumeral() = assertEquals("sin cinto", prescripcion("8@7 # sin cinto").nota)

    @Test
    fun erroresLegibles() {
        for (mala in listOf("", "8@", "@8", "-10% 2x8", "x", "3x8@11", "8-6@8", "banana"))
            assertTrue(Notacion.interpretar(mala) is Resultado.Error, mala)
    }

    @Test
    fun amrapConTiempo() {
        val g = prescripcion("7min amrap").grupos[0]
        assertEquals(Triple(1, null, 420), Triple(g.series, g.reps, g.tiempo))
        assertEquals("AMRAP 7 min", Notacion.textoReps(g.reps, g.alMenos, g.tiempo))
    }
}
