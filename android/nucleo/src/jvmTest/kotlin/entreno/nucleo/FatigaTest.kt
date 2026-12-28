package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FatigaTest {
    private val sq = ejercicio("sq", e1rmRef = 172.5)
    private fun armar(linea: String = "x5@8 +fatiga 5%", guardia: Boolean = false) = Sesiones.armarSesion(
        Programa("p", "P", true, emptyList()), Plantilla("d", "Día", listOf(Slot("s", "sq", linea, false))),
        mapOf("sq" to sq), emptyList(), Ajustes(), guardia, "n", 100,
    )

    private fun Sesion.anotar(serie: Int, peso: Double, rpe: Double) =
        Sesiones.recalcular(conHecho(0, serie, SerieHecha(peso, 5, rpe, 0)), 0, sq, emptyList(), Ajustes())

    private val Sesion.series get() = items[0].series
    private fun Sesion.pendiente() = series.singleOrNull { it.hecho == null && it.tipo == TipoSerie.FATIGA }

    @Test
    fun notacion() {
        val g = prescripcion("x5@8 +fatiga 5%").grupos.single()
        assertEquals(Extra.Fatiga(5.0, 6), g.extra)
        assertEquals("1x5@8 +fatiga 5%", Escritura.grupo(g))
        assertEquals("1x5@8 +fatiga 2,5% max 4", Escritura.grupo(prescripcion("x5@8 +fatiga 2,5% max 4").grupos.single()))
        assertTrue(Notacion.interpretar("x5 +fatiga 5%") is Resultado.Error)
        assertTrue(Notacion.interpretar("xamrap@8 +fatiga 5%") is Resultado.Error)
    }

    @Test
    fun agregaDeAUnaYCortaAlRpeDelTop() {
        var s = armar().anotar(0, 140.0, 8.0)
        assertEquals(132.5, s.pendiente()?.objetivo?.peso)
        assertEquals(Rango(8.0), s.pendiente()?.objetivo?.rpe)
        s = s.anotar(1, 132.5, 7.0)
        assertEquals(3, s.series.size)
        s = s.anotar(2, 132.5, 7.5)
        assertEquals(4, s.series.size)
        s = s.anotar(3, 132.5, 8.0)
        assertEquals(4, s.series.size)
        assertNull(s.pendiente())
    }

    @Test
    fun paraEnElMaximo() {
        var s = armar("x5@8 +fatiga 5% max 2").anotar(0, 140.0, 8.0)
        s = s.anotar(1, 132.5, 7.0).anotar(2, 132.5, 7.0)
        assertEquals(3, s.series.size)
        assertNull(s.pendiente())
    }

    @Test
    fun laMetaSigueAlTopHechoYSaltarTermina() {
        var s = armar().anotar(0, 140.0, 8.5)
        assertEquals(Rango(8.5), s.pendiente()?.objetivo?.rpe)
        s = s.copy(items = listOf(s.items[0].copy(series = s.series.map { if (it.tipo == TipoSerie.FATIGA) it.copy(saltada = true) else it })))
        s = Sesiones.recalcular(s, 0, sq, emptyList(), Ajustes())
        assertEquals(2, s.series.size)
    }

    @Test
    fun despuesDeGuardiaUnaMenosDeMaximo() {
        val s = armar(guardia = true)
        assertEquals(5, s.items[0].topeFatiga)
        assertEquals(2, s.series.size)
    }

    @Test
    fun noSePrecargaElRpeYDescansaComoUnaSerie() {
        val s = armar().anotar(0, 140.0, 8.0)
        val v = Entradas.iniciales(s, Sesiones.Paso(0, 1), sq, emptyList(), Ajustes())
        assertNull(v.rpe)
        assertEquals(8.0, v.meta)
        assertEquals(listOf(Sesiones.Cadena.SERIE, Sesiones.Cadena.SERIE), Sesiones.tandas(s).map { it.cadena })
        assertEquals("descanso", Sesiones.segundosDescanso(s, Sesiones.Paso(0, 0), Sesiones.Paso(0, 1), mapOf("sq" to sq), Ajustes().descanso).motivo)
    }
}
