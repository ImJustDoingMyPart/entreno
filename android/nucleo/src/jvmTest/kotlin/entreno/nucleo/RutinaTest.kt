package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RutinaTest {
    private fun ej(id: String, nombre: String, padre: String? = null, max: Double? = null) =
        Ejercicio(id, nombre, Nivel.BASICO, padre, emptyList(), false, emptyMap(), max)

    private fun prog(id: String, vararg slots: Slot, activo: Boolean = true, revisado: Int? = null) =
        Programa(id, id, activo, listOf(Plantilla("$id-d1", "Día 1", slots.toList())), revisado = revisado)

    private fun slot(ejercicio: String, linea: String = "3x5@8") = Slot("s-$ejercicio", ejercicio, linea, false)

    private fun archivo(ejercicios: List<Ejercicio>, vararg p: Programa) = Respaldo("entreno", 1, ejercicios = ejercicios, programas = p.toList())

    private val enElTelefono = mapOf("sq" to ej("sq", "Sentadilla", max = 150.0))

    @Test
    fun seReconocePorLoQueNoTrae() {
        val r = archivo(emptyList(), prog("a"))
        assertTrue(Rutina.esRutina(r))
        assertFalse(Rutina.esRutina(r.copy(programas = emptyList())))
        assertFalse(Rutina.esRutina(r.copy(estres = listOf(DiaEstres("2026-12-24", 8.0, null, "")))))
    }

    @Test
    fun loQueYaEstabaQuedaYSeUsaSuHistorial() {
        val r = archivo(
            // Uno con el mismo id, otro con el mismo nombre y uno nuevo que cuelga de ese.
            listOf(ej("sq", "Otra cosa", max = 1.0), ej("x-sq", " sentadilla "), ej("x-pines", "Con pines", padre = "x-sq")),
            prog("nuevo", slot("sq"), slot("x-sq"), slot("x-pines")),
        )
        val s = Rutina.sumar(r, enElTelefono, listOf(prog("viejo", slot("sq"))))
        assertEquals(listOf("x-pines"), s.ejercicios.map { it.id })
        assertEquals("sq", s.ejercicios[0].padreId)
        assertEquals(2, s.conocidos)
        assertEquals(listOf("sq", "sq", "x-pines"), s.principal.plantillas[0].slots.map { it.ejercicioId })
        assertEquals("viejo", s.anterior?.id)
        assertEquals(mapOf("viejo" to false, "nuevo" to true), s.programas.associate { it.id to it.activo })
    }

    @Test
    fun laMismaRutinaSePisaSinPerderElCicloContestado() {
        val s = Rutina.sumar(archivo(emptyList(), prog("a", slot("sq", "4x5@8"), activo = false)), enElTelefono, listOf(prog("a", slot("sq"), revisado = 3)))
        assertEquals(3, s.principal.revisado)
        assertTrue(s.principal.activo)
        assertEquals(listOf("a"), s.pisados.map { it.id })
        assertNull(s.anterior)
        assertEquals("4x5@8", s.programas.single().plantillas[0].slots[0].prescripcion)
    }

    @Test
    fun loRotoSeAvisa() {
        assertFailsWith<IllegalArgumentException> { Rutina.sumar(archivo(emptyList(), prog("a", slot("nadie"))), enElTelefono, emptyList()) }
        val s = Rutina.sumar(archivo(emptyList(), prog("a", slot("sq", "tres por cinco"))), enElTelefono, emptyList())
        assertEquals(1, s.dudosas.size)
        assertTrue(s.dudosas[0].startsWith("Día 1, Sentadilla: "))
    }

    @Test
    fun laQueTraeUnaCopiaPorSemanaEntraConSemanas() {
        val dias = (1..2).flatMap { w -> (1..2).map { d -> Plantilla("$w$d", "$w.$d", listOf(Slot("$w$d", "sq", "${w + 2}x5@$d", false))) } }
        val s = Rutina.sumar(archivo(emptyList(), Programa("p", "P", true, dias)), enElTelefono, emptyList())
        assertEquals(2, s.principal.semanas)
        assertEquals(listOf("Día 1", "Día 2"), s.principal.plantillas.map { it.nombre })
    }

    @Test
    fun volverAOtra() {
        val l = listOf(prog("a"), prog("b", activo = false), prog("c", activo = false))
        assertEquals(mapOf("a" to false, "b" to true), Rutina.usar("b", l).associate { it.id to it.activo })
        assertEquals(emptyList(), Rutina.usar("no está", l))
    }
}
