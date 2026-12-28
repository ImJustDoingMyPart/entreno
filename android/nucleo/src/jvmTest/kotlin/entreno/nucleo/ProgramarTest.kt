package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El catálogo, el orden de un día y los días fijos. */
class ProgramarTest {
    private fun s(id: String, ss: Boolean = false) = Slot(id, id, "3x8@8", ss)
    private fun ver(l: List<Slot>) = l.joinToString(" ") { (if (it.superserie) "+" else "") + it.id }

    @Test
    fun moverNoAtaConOtro() {
        val l = listOf(s("a"), s("b"), s("c"), s("d", true))
        assertEquals("a d b c", ver(Orden.mover(l, 3, 1)))
        assertEquals("a b d +c", ver(Orden.mover(l, 2, 3)))
        assertEquals("c a b d", ver(Orden.mover(l, 2, 0)))
        assertEquals("b c +a +d", ver(Orden.mover(l, 0, 2)))
        assertEquals("a b d", ver(Orden.quitar(l, "c")))
        assertEquals("b +c", ver(Orden.quitar(listOf(s("a"), s("b", true), s("c", true)), "a")))
    }

    @Test
    fun elCatalogoEstaBienArmado() {
        val ids = Catalogo.TODO.map { it.ejercicio.id }
        assertEquals(ids.size, ids.toSet().size)
        for (e in Catalogo.TODO) {
            val x = e.ejercicio
            assertNull(x.padreId, x.nombre)
            assertTrue(Notacion.interpretar(Catalogo.inicial(x.id, emptyMap())) is Resultado.Ok, x.nombre)
            assertTrue(x.musculos.keys.all { it in Catalogo.MUSCULOS }, "${x.nombre}: ${x.musculos.keys}")
            assertTrue(Catalogo.grupo(x, emptyMap()) in Catalogo.GRUPOS)
            assertEquals(e, Catalogo.entrada(x))
        }
        assertTrue(Catalogo.FUERZA.all { it.ejercicio.patron != null && it.ejercicio.musculos.isNotEmpty() })
        assertEquals("2x45s", Catalogo.inicial("estirar-pancake", emptyMap()))
    }

    @Test
    fun loQueYaTeniasNoSeDuplica() {
        fun ej(id: String, n: String, vs: List<String> = emptyList(), padre: String? = null) = Ejercicio(id, n, Nivel.BASICO, padre, vs, false, emptyMap(), null)
        val mios = listOf(ej("1", "Press banca", listOf("pausa")), ej("2", "Curl de bíceps"), ej("3", "Peso muerto piernas rígidas", listOf("piernas rígidas"), "4"), ej("4", "Peso muerto")).associateBy { it.id }
        val l = Catalogo.elegibles(mios)
        for (id in listOf("banca", "curl", "piernas-rigidas", "peso-muerto")) assertTrue(l.none { it.ejercicio.id == "fuerza-$id" }, id)
        assertEquals(Catalogo.TODO.size, l.size)
        assertEquals("Bisagra de cadera", l.single { it.ejercicio.id == "3" }.grupo)
        assertTrue(!Variantes.soloCasillas(mios.getValue("3")))
        fun busca(t: String) = l.filter { it.coincide(t) }.map { it.ejercicio.nombre }
        assertTrue("Curl de bíceps" in busca("biceps"))
        assertTrue("Pancake" in busca("aductores") && "Peso muerto rumano" in busca("rdl"))
        assertTrue(busca("glute bridge").single() == "Puente de glúteos con barra")
    }

    @Test
    fun lasCasillasSonLasDelMovimiento() {
        fun de(id: String) = Catalogo.TODO.first { it.ejercicio.id == "fuerza-$id" }.ejercicio.let { Variantes.ofrecidas(it, listOf(it)) }
        assertTrue("bloques" in de("banca") && "pines" in de("banca") && "barra alta" !in de("banca"))
        assertTrue("barra alta" in de("sentadilla") && "agarre cerrado" !in de("sentadilla"))
        val b = Catalogo.FUERZA.first { it.ejercicio.id == "fuerza-banca" }.ejercicio
        assertEquals("Press banca con bloques", Variantes.derivar(b, listOf("bloques"), "x").nombre)
        assertTrue(Notacion.interpretar("3x5@8 bloques") is Resultado.Ok)
    }

    @Test
    fun loQueSeAnotaSinPesoNoSugiereLastre() {
        val x = Ejercicio("x", "Saltos", Nivel.ACCESORIO, null, emptyList(), false, emptyMap(), null, clase = Clase.OTRO).anotando(Medida.REPETICIONES)
        val dia = Plantilla("d", "Día", listOf(Slot("s", "x", "3x10@8", false)))
        val p = Programa("p", "P", true, listOf(dia))
        val a = Sesiones.armarSesion(p, dia, mapOf("x" to x), emptyList(), Ajustes(), false, "1", 1_000)
        val hecha = a.copy(fin = 2_000, items = a.items.map { i -> i.copy(series = i.series.map { it.copy(hecho = SerieHecha(0.0, 10, 7.0, 1_500)) }) })
        val b = Sesiones.armarSesion(p, dia, mapOf("x" to x), listOf(hecha), Ajustes(), false, "2", 3_000)
        assertTrue(b.items[0].series.all { (it.objetivo.peso ?: 0.0) == 0.0 }, b.items[0].series.toString())
        assertNull(Calculos.mejorE1rm(hecha.items[0], x, 80.0))
        assertNull(x.anotando(Medida.PESO).cargaFija)
    }

    @Test
    fun unTipoDesconocidoNoRompeLaImportacion() {
        val x = json.decodeFromString(Ejercicio.serializer(), """{"id":"a","nombre":"A","nivel":"accesorio","padreId":null,"variantes":[],"corporal":false,"musculos":{},"e1rmRef":null,"clase":"natacion"}""")
        assertNull(x.clase)
    }

    // --- Días fijos: 2026-12-28 es lunes ---
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")
    private fun f(d: Int) = LocalDate(2026, 12, 28).let { LocalDate.fromEpochDays(it.toEpochDays() + d) }
    private fun ms(d: Int) = LocalDateTime(f(d), kotlinx.datetime.LocalTime(18, 0)).toInstant(zona).toEpochMilliseconds()
    private val fuerza = Plantilla("f", "Fuerza", emptyList(), listOf(1, 3))
    private val yoga = Plantilla("y", "Yoga", emptyList(), listOf(1, 4))
    private val p = Programa("p", "P", true, listOf(fuerza, yoga), fijos = true)
    private fun ses(pl: String, d: Int, semana: Int? = null, ciclo: Int? = null) = Sesion("$pl$d", "p", pl, pl, ms(d), ms(d) + 1, null, "", emptyList(), semana, ciclo)
    private fun est(hoy: Int, sesiones: List<Sesion> = emptyList(), saltos: List<Salto> = emptyList()) = Calendario.estado(p, sesiones, saltos, f(hoy), zona).let { e ->
        fun l(x: List<Calendario.Turno>) = x.joinToString(",") { "${it.plantilla.id}${f(0).toEpochDays().let { b -> it.fecha.toEpochDays() - b }}" }
        "${l(e.tocan)}|${l(e.quedaron)}|${l(e.proximos)}|${e.hechos}/${e.total}"
    }

    @Test
    fun diasFijos() {
        assertEquals("f0,y0||f2|0/4", est(0))
        assertEquals("y0||f2|1/4", est(0, listOf(ses("f", 0))))
        assertEquals("|f0,y0|f2|0/4", est(1))
        // El lunes quedó sin hacer, y el miércoles ya vuelve a tocar fuerza: no se ofrece dos veces.
        assertEquals("f2|y0|y3|0/4", est(2))
        assertEquals("|y0|y3|1/4", est(2, listOf(ses("f", 2))))
        // Lo del lunes hecho el martes cuenta como lo del lunes; lo que se deja pasar no se ofrece más.
        assertEquals("|y0|f2|1/4", est(1, listOf(ses("f", 1))))
        assertEquals("||f2|1/4", est(1, listOf(ses("f", 1)), listOf(Salto("p", "y", ms(1), fecha = f(0).toString()))))
        // El domingo se mira la semana que viene, y el lunes empieza de cero.
        assertEquals("|f2,y3|f7,y7|0/4", est(6))
        assertEquals("f7,y7||f9|0/4", est(7, listOf(ses("f", 0))))
        assertEquals("||", est(0).let { Calendario.estado(p.copy(plantillas = listOf(fuerza.copy(dias = null))), emptyList(), emptyList(), f(0), zona) }.let { "${it.tocan.joinToString()}|${it.quedaron.joinToString()}|${it.proximos.joinToString()}" })
    }

    @Test
    fun laSemanaDelCicloCambiaElLunesSiSeEntreno() {
        val c = p.copy(semanas = 2)
        fun de(hoy: Int, vararg s: Sesion) = Calendario.semana(c, s.toList(), f(hoy), zona)
        assertEquals(1 to 1, de(0))
        assertEquals(1 to 1, de(6, ses("f", 0, 1, 1)))
        assertEquals(2 to 1, de(7, ses("f", 0, 1, 1)))
        assertEquals(2 to 1, de(21, ses("f", 0, 1, 1)), "dos semanas sin entrenar no cuentan")
        assertEquals(1 to 2, de(14, ses("f", 7, 2, 1)))
        assertNull(Calendario.semana(p, emptyList(), f(0), zona))
        assertNotNull(Calendario.enPalabras(listOf(3, 1))).let { assertEquals("lunes y miércoles", it) }
    }
}
