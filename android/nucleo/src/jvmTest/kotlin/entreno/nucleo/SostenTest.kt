package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SostenTest {
    @Test
    fun laCuentaPreparaSostieneYTermina() {
        assertEquals(Sosten.Cuenta(Sosten.Fase.PREPARAR, 5, 0, 0.0), Sosten.cuenta(0, 30, false))
        assertEquals(1, Sosten.cuenta(4_999, 30, false).reloj)
        assertEquals(Sosten.Cuenta(Sosten.Fase.SOSTENER, 30, 0, 0.0), Sosten.cuenta(5_000, 30, false))
        assertEquals(Sosten.Cuenta(Sosten.Fase.SOSTENER, 15, 15, 0.5), Sosten.cuenta(20_000, 30, false))
        assertEquals(Sosten.Fase.LISTO, Sosten.cuenta(35_000, 30, false).fase)
        // Al volver tarde a la pantalla no se anotan segundos de más.
        assertEquals(30, Sosten.cuenta(90_000, 30, false).llevados)
        assertEquals(Sosten.Cuenta(Sosten.Fase.SOSTENER, 42, 42, 1.0), Sosten.cuenta(47_000, 30, true))
    }

    @Test
    fun elCatalogoEstaBienArmado() {
        for (l in listOf(Posturas.PRESCRIPCION, Posturas.PRESCRIPCION_SUAVE)) assertTrue(Notacion.interpretar(l) is Resultado.Ok)
        assertEquals("1x60s", Catalogo.inicial("yoga-savasana", emptyMap()))
        assertEquals("3x30s@7", Catalogo.inicial("yoga-bakasana", emptyMap()))
        assertEquals(Posturas.CATALOGO.size, Posturas.CATALOGO.map { it.id }.toSet().size)
        for (x in Posturas.CATALOGO) assertTrue(x.corporal && x.clase == Clase.YOGA && !x.indicaciones.isNullOrBlank(), x.nombre)
    }

    @Test
    fun unaPosturaGuardadaNoSeRepiteYLaArchivadaNoVuelve() {
        val x = Posturas.CATALOGO[0]
        fun yoga(g: Map<String, Ejercicio>) = Catalogo.elegibles(g).map { it.ejercicio }.filter { it.clase == Clase.YOGA }
        val propia = yoga(mapOf(x.id to x.copy(nombre = "Mi silla")))
        assertEquals(Posturas.CATALOGO.size, propia.size)
        assertEquals("Mi silla", propia.single { it.id == x.id }.nombre)
        assertTrue(yoga(mapOf(x.id to x.copy(archivado = true))).none { it.id == x.id })
    }

    @Test
    fun alCambiarDeRepeticionesAPosturaCambiaLoPrescrito() {
        val silla = Posturas.CATALOGO[0].id
        val puente = Posturas.CATALOGO[5].id
        assertEquals("3x30s@7", Catalogo.alCambiar(Slot("s", "sq", "3x5@8", false), silla, emptyMap()))
        assertEquals("4x40s@8", Catalogo.alCambiar(Slot("s", silla, "4x40s@8", false), puente, emptyMap()))
        assertEquals("3x8@8", Catalogo.alCambiar(Slot("s", silla, "4x40s@8", false), "sq", emptyMap()))
        assertEquals("3x5@8", Catalogo.alCambiar(Slot("s", "sq", "3x5@8", false), "bp", emptyMap()))
    }

    /** Dos sesiones de 20-40 s: la primera arranca en el mínimo y la segunda sube, sin e1RM de por medio. */
    @Test
    fun progresaEnSegundosYNoDaE1rm() {
        val x = Posturas.CATALOGO[0]
        val dia = Plantilla("d", "Día", listOf(Slot("s", x.id, "2x20-40s@8", false)))
        val p = Programa("p", "P", true, listOf(dia))
        val ejs = mapOf(x.id to x)
        val a = Sesiones.armarSesion(p, dia, ejs, emptyList(), Ajustes(), false, "1", 1_000)
        val paso = Sesiones.Paso(0, 0)
        val primera = Entradas.iniciales(a, paso, x, emptyList(), Ajustes(), ejs)
        assertEquals(20, primera.reps)
        assertEquals(0.0, primera.peso)
        val hecha = a.copy(fin = 2_000, items = a.items.map { i -> i.copy(series = i.series.map { it.copy(hecho = SerieHecha(0.0, 20, 8.0, 1_500)) }) })
        val b = Sesiones.armarSesion(p, dia, ejs, listOf(hecha), Ajustes(), false, "2", 3_000)
        assertEquals(25, Entradas.iniciales(b, paso, x, listOf(hecha), Ajustes(), ejs).reps)
        assertNull(Calculos.e1rmUltimo(x, listOf(hecha), 79.0))
        assertEquals(listOf(20), Calculos.serieSosten(x, listOf(hecha)).map { it.segundos })
        assertEquals("20–40 s @8", Formato.objetivo(b.items[0].series[0].objetivo, true))
    }
}
