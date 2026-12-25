package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `calentamiento.test.ts`. */
class CalentamientoTest {
    private fun cal(top: Double, desde: Double? = null, conCinto: Boolean = false, prioritario: Boolean = true) =
        Calentamiento.calentamiento(top, 20.0, 10.0, desde, conCinto, prioritario)
    private fun List<SerieCalentamiento>.pesos() = map { it.peso }

    @Test
    fun basicoDesdeLaBarra() {
        val c = cal(137.5, conCinto = true)
        assertEquals(listOf(20.0, 60.0, 100.0, 120.0), c.pesos())
        assertEquals(listOf(0.0, 2.0, 4.0, 5.0), c.map { it.porLado })
        assertEquals(listOf(8, 5, 3, 2), c.map { it.reps })
    }

    @Test
    fun cintoSoloSiSeUsa() {
        assertEquals(3, cal(137.5, conCinto = true).indexOfFirst { it.cinto })
        assertTrue(cal(137.5).none { it.cinto })
    }

    @Test
    fun fundeEscalones() = assertEquals(listOf(20.0, 60.0, 80.0), cal(100.0).pesos())

    @Test
    fun desdeLaCargaIndicada() = assertEquals(listOf(60.0, 100.0, 140.0, 160.0), cal(190.0, desde = 60.0).pesos())

    @Test
    fun secundarioDosSeries() {
        val c = cal(120.0, prioritario = false)
        assertEquals(listOf(60.0, 100.0), c.pesos())
        assertEquals(listOf(5, 3), c.map { it.reps })
    }

    @Test
    fun topLiviano() {
        assertEquals(listOf(20.0), cal(30.0).pesos())
        assertEquals(emptyList(), cal(20.0))
    }
}

/** `aviso.test.ts`. */
class AvisoTest {
    private fun s(hecha: Boolean, peso: Double = 100.0) = SerieRegistro(
        0, null, Objetivo(Rango(5.0), false, null, Rango(8.0), peso), if (hecha) SerieHecha(peso, 5, 8.0, 1) else null,
    )
    private fun con(vararg series: SerieRegistro) = sesion(listOf(ItemSesion("a", "sq", "3×5 @8", false, series.toList())), fin = null)
    private val ejercicios = mapOf("sq" to ejercicio("sq", nombre = "Sentadilla"))
    private fun texto(sesion: Sesion, calentadas: Map<String, Int> = emptyMap(), aviso: Boolean = true) =
        Aviso.pendiente(sesion, ejercicios, Ajustes(avisoCalentamiento = aviso), calentadas)

    @Test
    fun laPrimeraSinRegistrar() {
        val t = texto(con(s(true), s(false, 102.5), s(false)))!!
        assertEquals("Sentadilla", t.titulo)
        assertEquals("serie 2 de 3 · 5 @8 → 102,5 kg", t.cuerpo)
    }

    @Test
    fun sinPendientesNoHayAviso() = assertNull(texto(con(s(true), s(true))))

    @Test
    fun elCalentamientoQueFalta() {
        val t = texto(con(s(false, 120.0), s(false, 120.0)), mapOf("a" to 1))!!
        assertEquals("Sentadilla", t.titulo)
        assertTrue(t.calentamiento)
        assertEquals("Calentamiento 2 de 4 · 60 kg × 5 · 80 kg × 3 · 100 kg × 2\nDespués: 5 @8 → 120 kg", t.cuerpo)
    }

    @Test
    fun apagadoOCompletoVaDirecto() {
        val directo = "serie 1 de 1 · 5 @8 → 120 kg"
        assertEquals(directo, texto(con(s(false, 120.0)), aviso = false)?.cuerpo)
        assertEquals(directo, texto(con(s(false, 120.0)), mapOf("a" to 4))?.cuerpo)
    }
}
