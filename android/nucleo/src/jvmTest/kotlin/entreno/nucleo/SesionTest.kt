package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** `sesion.test.ts`. */
class SesionTest {
    private fun slot(id: String, superserie: Boolean = false, opcional: Boolean = false) = Slot(id, id, "2x5@8", superserie, opcional)
    private fun ids(vararg slots: Slot) =
        Sesiones.sinOpcionales(Plantilla("x", "X", slots.toList())).slots.map { it.id + if (it.superserie) "+" else "" }

    @Test
    fun sinOpcionales() {
        assertEquals(listOf("ohp", "chin+"), ids(slot("ohp"), slot("chin", true), slot("dip", opcional = true)))
        assertEquals(listOf("b", "c"), ids(slot("a", opcional = true), slot("b", true), slot("c")))
        assertEquals(listOf("a", "c+"), ids(slot("a"), slot("b", true, true), slot("c", true)))
    }

    private val programa = Programa("p", "P", true, listOf("d1", "d2", "d3", "d4").map { Plantilla(it, it, emptyList()) })
    private fun cerrada(plantillaId: String, inicio: Long) = sesion(emptyList(), plantillaId = plantillaId, inicio = inicio)
    private fun siguiente(s: Sesion, salto: Salto) = Sesiones.siguientePlantilla(programa, listOf(s), listOf(salto))?.id

    @Test
    fun rotacionConSaltos() {
        assertEquals("d1", siguiente(cerrada("d3", 100), Salto("p", "d4", 200)))
        assertEquals("d2", siguiente(cerrada("d1", 300), Salto("p", "d4", 200)))
        assertEquals("d3", siguiente(cerrada("d2", 100), Salto("otro", "d3", 200)))
    }

    @Test
    fun dosisMinima() {
        for (linea in listOf("3x1-3@7-9", "2x1-3@7-9, 2x3-5@7-9", "2x3-6@7-9", "2x5-8@8-9", "2x6-10@8-9")) prescripcion(linea)
        assertEquals(
            listOf(Triple(2, Rango(1.0, 3.0), Rango(7.0, 9.0)), Triple(2, Rango(3.0, 5.0), Rango(7.0, 9.0))),
            prescripcion("2x1-3@7-9, 2x3-5@7-9").grupos.map { Triple(it.series, it.reps, it.rpe) },
        )
    }

    private fun armar(plantilla: Plantilla, ejercicios: List<Ejercicio>, previas: List<Sesion> = emptyList()) = Sesiones.armarSesion(
        Programa("p", "P", true, emptyList()), plantilla, ejercicios.associateBy { it.id }, previas, Ajustes(), false, "nueva", 100,
    )

    @Test
    fun laSugerenciaLlegaAlObjetivo() {
        val sq = ejercicio("sq", e1rmRef = 190.0)
        val previa = sesion(listOf(ItemSesion("viejo", "sq", "6-8@7", false, listOf(serie(137.5, 8, 7.5)))), id = "v", pesoCorporal = 78.0)
        var s = armar(Plantilla("d1", "Día 1", listOf(Slot("sl", "sq", "3x1-3@7-9", false))), listOf(sq), listOf(previa))
        assertEquals(listOf(147.5, 147.5, 147.5), s.items[0].series.map { it.objetivo.peso })
        s = Sesiones.recalcular(s.conHecho(0, 0, SerieHecha(147.5, 3, 8.0, 0)), 0, sq, listOf(previa), Ajustes())
        assertEquals(listOf(147.5, 147.5), s.items[0].series.drop(1).map { it.objetivo.peso })
    }

    private val ejercicios = listOf("kb", "curl", "chin", "push").map { ejercicio(it, Nivel.ACCESORIO, corporal = it == "chin" || it == "push") }
    private fun ej(id: String) = ejercicios.first { it.id == id }
    private val dia4 = Plantilla(
        "d4", "Día 4",
        listOf(
            Slot("a", "chin", "5-8@8-9, 5-8@9-10 +drop 1x100%", false),
            Slot("b", "kb", "6-12@8-9, amrap", true),
            Slot("c", "curl", "6-10@8-9, 6-10@9 +myo 2x4", true),
            Slot("d", "push", "7min amrap", false),
        ),
    )

    @Test
    fun dropYMyoPegadosASuSerie() {
        val s = armar(dia4, ejercicios)
        val seq = Sesiones.orden(s).map { "abcd"[it.item].toString() + if (Sesiones.serie(s, it).tipo != null) "*" else "" }
        assertEquals(listOf("a", "b", "c", "a", "a*", "b", "c", "c*", "c*", "d"), seq)
    }

    @Test
    fun elDropDeUnCorporalSacaElLastre() {
        val base = armar(dia4, ejercicios).conHecho(0, 0, SerieHecha(15.0, 7, 8.5, 0)).conHecho(0, 1, SerieHecha(15.0, 7, 9.5, 0))
        val s = Sesiones.recalcular(base, 0, ej("chin"), emptyList(), Ajustes())
        assertEquals(0.0, s.items[0].series[2].objetivo.peso)
    }

    @Test
    fun amrapConTiempoNoCuentaParaElE1rm() {
        val x = armar(dia4, ejercicios).items[3].series[0]
        assertEquals(420, x.objetivo.tiempo)
        assertNull(Calculos.e1rmDeSerie(x.copy(hecho = SerieHecha(0.0, 80, 9.0, 0)), ej("push"), 78.0))
    }

    @Test
    fun lasMyoMuestranLaCargaDeSuSerie() {
        val base = armar(dia4, ejercicios).conHecho(2, 1, SerieHecha(25.0, 8, 9.0, 0))
        val s = Sesiones.recalcular(base, 2, ej("curl"), emptyList(), Ajustes())
        assertEquals(listOf(25.0, 25.0), s.items[2].series.filter { it.tipo == TipoSerie.MYO }.map { it.objetivo.peso })
    }
}
