package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MixtasTest {
    private val sq = ejercicio("sq", nombre = "Sentadilla").copy(variantes = listOf("cinturón"))
    private val pausa = ejercicio("sqp", Nivel.SECUNDARIO, "Sentadilla con pausa").copy(variantes = listOf("cinturón", "pausa"), padreId = "sq")
    private val todos = mapOf("sq" to sq, "sqp" to pausa)
    private fun lleva(linea: String, ej: Ejercicio = sq) = Mixtas.de(ej, linea, todos)?.porGrupo?.values?.toList()

    @Test
    fun queLlevaCadaSerie() {
        assertEquals(listOf("con pausa", "sin pausa"), lleva("1x5@8 pausa, 2x5@8"))
        assertEquals(listOf("con pausa", "con pines", "sin variantes"), lleva("5@8 pausa, 5@8 pines, 5@8"))
        assertEquals(listOf("con pausa y tempo 3-1-0", "con pines"), lleva("5@8 pausa tempo 3-1-0, 5@8 pines"))
        assertEquals(listOf("sin cinturón", "con cinturón"), lleva("5@8 sin cinto, 5@8"))
        assertNull(lleva("1x3@8, 2x5@8"))
        // La misma variante en todas no es una mezcla, y marcar la que ya tiene tampoco.
        assertNull(lleva("1x3@8 pausa, 2x5@8 pausa"))
        assertNull(lleva("1x3@8 cinto, 2x5@8"))
        // El nombre es el del ejercicio sin lo que cambia.
        assertEquals("Sentadilla", Mixtas.de(pausa, "5@8, 5@8 sin pausa", todos)?.nombre)
        assertEquals("Sentadilla con pausa", Mixtas.de(pausa, "5@8, 5@8 pines", todos)?.nombre)
    }

    @Test
    fun enLaSesion() {
        val dia = Plantilla("d", "D", listOf(Slot("a", "sq", "1x5@8 pausa, 2x5@8, 1x5@8 pausa", false)))
        val s = Sesiones.armarSesion(Programa("p", "P", true, listOf(dia)), dia, todos, emptyList(), Ajustes(), false, "n", 0)
        assertEquals(1, s.items.size)
        assertEquals(listOf("sqp", null, null, "sqp"), s.items[0].series.map { it.ejercicioId })
        val turnos = (0..3).map { Mixtas.turno(s, Sesiones.Paso(0, it), todos)!! }
        assertEquals(listOf("con pausa", "sin pausa", "sin pausa", "con pausa"), turnos.map { it.lleva })
        assertEquals(listOf(false, true, false, true), turnos.map { it.cambia })
        assertEquals("serie 2/4", Mixtas.etiqueta(s, Sesiones.Paso(0, 1), todos))
        val a = Aviso.pendiente(s, todos, Ajustes(avisoCalentamiento = false), emptyMap())!!
        assertEquals("Sentadilla", a.titulo)
        assertEquals("CON PAUSA · serie 1 de 4 · 5 @8", a.cuerpo)
        val b = Aviso.pendiente(s.conHecho(0, 0, SerieHecha(100.0, 5, 8.0, 0)), todos, Ajustes(avisoCalentamiento = false), emptyMap())!!
        assertEquals("Sentadilla", b.titulo)
        assertEquals("SIN PAUSA · serie 2 de 4 · 5 @8", b.cuerpo.lines().first())
        assertEquals("Cambia: la anterior fue con pausa", b.cuerpo.lines().last())
    }

    @Test
    fun laCasillaEsAparte() {
        assertEquals(false, OpcionesPrograma().mixtas)
        assertEquals(false, NivelPrograma.INTERMEDIO.opciones!!.mixtas)
    }
}
