package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RutinaIATest {
    private var n = 0
    private fun leer(texto: String, guardados: Map<String, Ejercicio> = emptyMap()) = RutinaIA.leer(texto, guardados) { "id${n++}" }

    private fun rutina(ejercicios: String, extra: String = "") =
        """{"formato":"entreno-rutina","nombre":"R",$extra"dias":[{"nombre":"A","ejercicios":[$ejercicios]}]}"""

    @Test
    fun elEjemploDelPedidoEntraTalCual() {
        val s = leer("Acá va:\n```json\n${PedidoIA.EJEMPLO}\n```\nSuerte.")
        assertEquals(listOf("Remo con mancuerna"), s.nuevos)
        val slots = s.respaldo.programas.single().plantillas.single().slots
        assertEquals("fuerza-sentadilla", slots[0].ejercicioId)
        assertTrue(slots[3].superserie)
        assertTrue(Rutina.esRutina(s.respaldo))
        assertTrue(Rutina.sumar(s.respaldo, emptyMap(), emptyList()).dudosas.isEmpty())
    }

    @Test
    fun todaLaNotacionQueOfreceSeEntiende() {
        for ((linea, _) in PedidoIA.notacion(NivelPrograma.AVANZADO.opciones!!.copy(mixtas = true))) {
            assertTrue(Notacion.interpretar(linea) is Resultado.Ok, linea)
        }
    }

    @Test
    fun elNivelInicialNoOfrecePorcentajes() {
        val t = PedidoIA.texto(emptyMap(), NivelPrograma.INICIAL.opciones!!, null)
        assertFalse("%` " in t || "70%" in t)
        assertTrue("Sentadilla" in t)
    }

    @Test
    fun unoPropioGanaAlDelCatalogoYElAliasVale() {
        val mio = Ejercicio("mio", "Sentadilla", Nivel.BASICO, null, emptyList(), false, emptyMap(), 150.0)
        val s = leer(rutina("""{"ejercicio":"sentadilla","series":"3x5@8"},{"ejercicio":"Bench Press","series":"3x5@8"}"""), mapOf("mio" to mio))
        assertEquals(listOf("mio", "fuerza-banca"), s.respaldo.programas.single().plantillas[0].slots.map { it.ejercicioId })
        assertTrue(s.nuevos.isEmpty())
    }

    @Test
    fun elTipoEquivocadoNoDuplica() {
        val yoga = Catalogo.TODO.first { it.ejercicio.clase == Clase.YOGA }.ejercicio
        val s = leer(rutina("""{"ejercicio":"${yoga.nombre}","series":"2x60s","tipo":"estiramiento"}"""))
        assertEquals(listOf(yoga.id), s.respaldo.ejercicios.map { it.id })
    }

    @Test
    fun semanasYDiasFijos() {
        val t = """{"formato":"entreno-rutina","nombre":"R","semanas":2,"dias":[{"nombre":"A","dias_fijos":[4,1],"ejercicios":[{"ejercicio":"Sentadilla","semanas":["3x5@7",""]}]}]}"""
        val p = leer(t).respaldo.programas.single()
        assertEquals(2, p.semanas)
        assertEquals(true, p.fijos)
        assertEquals(listOf(1, 4), p.plantillas[0].dias)
        assertEquals(listOf("3x5@7", ""), p.plantillas[0].slots[0].semanas)
    }

    @Test
    fun losProblemasVanTodosJuntos() {
        val x = assertFailsWith<RutinaIA.Problemas> {
            leer(rutina("""{"ejercicio":"Sentadilla","series":"tres por cinco"},{"ejercicio":"Press banca","semanas":["3x5"]}""", "\"semanas\":3,"))
        }
        assertEquals(2, x.lista.size)
        assertFailsWith<RutinaIA.Problemas> { leer(rutina("""{"ejercicio":"Sentadilla","serie":"3x5"}""")) }
        assertFailsWith<RutinaIA.Problemas> { leer("no hay nada") }
    }
}
