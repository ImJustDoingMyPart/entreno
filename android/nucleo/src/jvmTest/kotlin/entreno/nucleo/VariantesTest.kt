package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `variantes.test.ts`. */
class VariantesTest {
    private fun ej(id: String, nombre: String, variantes: List<String>, padreId: String? = null) =
        ejercicio(id, if (padreId != null) Nivel.SECUNDARIO else Nivel.BASICO, nombre, variantes = variantes, padreId = padreId)

    private val sq = ej("sq", "Sentadilla", listOf("barra baja", "cinto"))
    private val todos = listOf(
        sq,
        ej("pines", "Sentadilla con pines", listOf("barra baja", "pines"), "sq"),
        ej("alta", "Sentadilla barra alta con pausa", listOf("barra alta", "pausa"), "sq"),
        ej("bp", "Press banca", listOf("pausa")),
    )

    @Test
    fun cintoYCinturon() {
        assertTrue(Variantes.mismas(listOf("cinto", "barra baja"), listOf("Barra baja", "cinturón")))
        assertTrue(Variantes.tieneCinturon(listOf("cinto")))
        assertEquals(listOf("barra baja"), Variantes.alternar(listOf("barra baja", "cinto"), "cinturón"))
    }

    @Test
    fun tempoConValor() {
        val t = Variantes.alternar(listOf("pausa"), "tempo", "0-0-2")
        assertEquals(listOf("pausa", "tempo 0-0-2"), t)
        assertEquals(listOf("pausa"), Variantes.alternar(t, "tempo"))
    }

    @Test
    fun altaYBajaSeExcluyen() =
        assertEquals(listOf("pines", "barra alta"), Variantes.alternar(listOf("barra baja", "pines"), "barra alta"))

    @Test
    fun sumaAlCatalogo() {
        val c = Variantes.casillas(listOf(ej("dl", "Peso muerto", emptyList()), ej("rdl", "Rígidas", listOf("piernas rígidas"), "dl")))
        assertTrue("piernas rígidas" in c && "cinturón" in c)
    }

    @Test
    fun resuelveSinMirarElOrden() {
        assertEquals("pines", Variantes.resolver(sq, listOf("pines", "barra baja"), todos)?.id)
        assertEquals("sq", Variantes.resolver(sq, listOf("cinturón", "barra baja"), todos)?.id)
        assertNull(Variantes.resolver(sq, listOf("pausa"), todos))
    }

    @Test
    fun elCinturonEsParteDeLaCombinacion() {
        assertEquals(null, Variantes.resolver(sq, listOf("barra baja"), todos)?.id)
        assertEquals("pines", Variantes.resolver(sq, listOf("barra baja", "pines"), todos)?.id)
        assertEquals(listOf("sq", "pines", "alta"), Variantes.familia(sq, todos).map { it.id })
    }

    @Test
    fun nombraContraLaRaiz() {
        fun n(vararg vs: String) = Variantes.nombrar(sq, vs.toList())
        assertEquals("Sentadilla con pausa", n("barra baja", "cinto", "pausa"))
        assertEquals("Sentadilla con pausa y tempo 0-0-2", n("barra baja", "cinto", "pausa", "tempo 0-0-2"))
        assertEquals("Sentadilla sin cinturón", n("barra baja"))
        assertEquals("Sentadilla con pausa, sin barra baja", n("pausa", "cinto"))
        assertEquals("Sentadilla con barra alta", n("barra alta", "cinto"))
    }
}

/** `resaltar.test.ts`. */
class ResaltarTest {
    private fun tipos(l: String) = Resaltar.resaltar(l).filter { it.tipo != Resaltar.TipoTramo.SIGNO }.map { "${it.tipo.texto}:${it.texto}" }

    @Test
    fun noPierdeCaracteres() {
        val lineas = listOf("2x1-3@7-9, 2x3-5@7-9", "62.5% x8", "-10% 2x8", "15@9 +myo 4x5", "7min amrap", "3x8 @100kg # sin cinto", "3x", "cualquier cosa <b> & más", "")
        for (l in lineas) assertEquals(l, Resaltar.resaltar(l).joinToString("") { it.texto })
    }

    @Test
    fun separaSeriesRepsEIntensidad() = assertEquals(listOf("series:2", "reps:1-3", "intensidad:@7-9"), tipos("2x1-3@7-9"))

    @Test
    fun porcentajesYKilos() {
        assertEquals(listOf("intensidad:62,5%", "reps:8"), tipos("62,5% x8"))
        assertEquals(listOf("series:3", "reps:8", "intensidad:@100kg"), tipos("3x8 @100kg"))
        assertEquals(listOf("intensidad:-10%", "series:2", "reps:8"), tipos("-10% 2x8"))
    }

    @Test
    fun amrapYNota() = assertEquals(listOf("series:1", "reps:AMRAP", "intensidad:@9", "nota:# sin cinto"), tipos("1xAMRAP@9 # sin cinto"))
}
