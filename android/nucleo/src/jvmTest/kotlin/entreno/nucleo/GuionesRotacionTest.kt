package entreno.nucleo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GuionesRotacionTest {
    private fun parametros(escalon: Int = 0, umbral: Int = 0, test: Boolean = false) =
        PlanCarrera.ParametrosRotacion(40, 30, PlanCarrera.ESCALONES[escalon], PlanCarrera.PASOS_UMBRAL[umbral], test, null)

    private fun plano(tipo: TipoRot, lugar: Lugar, p: PlanCarrera.ParametrosRotacion = parametros()) =
        plano(GuionesRotacion.guionDe(tipo, lugar, p)!!, lugar, 10)

    private fun segundos(l: List<PasoPlano>) = l.filterNot { it.llegada }.sumOf { it.segundos!! }

    @Test
    fun lasDuracionesDelPrograma() {
        // "Con 6 tramos son unos 35 min" y "Son unos 27 min", sin contar las llegadas de la cinta.
        assertEquals(35 * 60 + 20, segundos(plano(TipoRot.ESPECIFICA, Lugar.CINTA)))
        // En la calle, rampa de 10 y vuelta a la calma de 5, como el umbral afuera.
        assertEquals(41 * 60 + 20, segundos(plano(TipoRot.ESPECIFICA, Lugar.CALLE)))
        assertEquals(27 * 60, segundos(plano(TipoRot.UMBRAL, Lugar.CINTA)))
        // Larga y fácil duran lo que dice el plan, más las aceleraciones.
        assertEquals(40 * 60, segundos(plano(TipoRot.LARGA, Lugar.CALLE)))
        assertEquals(30 * 60 + 90 + 6 * (7 + 10 + 4 + 75), segundos(plano(TipoRot.FACIL, Lugar.CALLE)))
        // En cinta la banda hace la aceleración: 10 s a 12 km/h con 1:15 a 7 entre una y otra.
        assertEquals(30 * 60 + 90 + 6 * (10 + 75), segundos(plano(TipoRot.FACIL, Lugar.CINTA)))
        assertEquals(40 * 60, segundos(plano(TipoRot.LARGA, Lugar.CINTA)))
    }

    @Test
    fun `la facil y la larga en cinta van a 7 y a 8`() {
        val f = plano(TipoRot.FACIL, Lugar.CINTA).filterNot { it.llegada }
        assertEquals(listOf(7.0, 8.0, 7.0, 12.0, 7.0), f.take(5).map { it.paso.kmh })
        assertEquals(6.0, f.first { it.paso.nombre == "Trote" }.paso.rpe)
        assertEquals(listOf(7.0, 8.0), plano(TipoRot.LARGA, Lugar.CINTA).filterNot { it.llegada }.map { it.paso.kmh })
    }

    @Test
    fun `el test es de calle y termina cuando lo termina el corredor`() {
        val g = GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CALLE, parametros(test = true))!!
        val l = plano(g, Lugar.CALLE, 10)
        val t = l.single { it.paso.fin == Fin.Abierto }
        assertEquals("Test", t.paso.nombre)
        assertEquals("Test. Terminás vos. 2.400 metros a fondo.", Locucion.anuncio(l, l.indexOf(t), true))
        assertEquals(listOf("Rampa", "Pasada", "Suave", "Pasada", "Suave", "Test", "Vuelta a la calma"), l.map { it.paso.nombre })
        assertEquals(Lugar.CALLE, GuionesRotacion.lugarDe(TipoRot.ESPECIFICA, parametros(test = true)))
    }

    @Test
    fun `la progresiva dura lo de la facil con los ultimos 10 a RPE 7`() {
        val p = parametros().copy(progresiva = true)
        val calle = plano(GuionesRotacion.guionDe(TipoRot.UMBRAL, Lugar.CALLE, p)!!, Lugar.CALLE, 0)
        assertEquals(listOf("Rampa" to 300, "Trote" to 900, "Final" to 600, "Vuelta a la calma" to 300), calle.map { it.paso.nombre to it.segundos })
        val cinta = plano(GuionesRotacion.guionDe(TipoRot.UMBRAL, Lugar.CINTA, p, 9.2)!!, Lugar.CINTA, 0)
        assertEquals(listOf(7.0, 8.0, 9.2, 6.0), cinta.map { it.paso.kmh })
        assertEquals(180, cinta.last().segundos)
    }

    @Test
    fun `afuera la especifica dice el ritmo solo en la pasada y los tramos`() {
        val l = plano(TipoRot.ESPECIFICA, Lugar.CALLE)
        val conRitmo = l.filter { it.paso.texto == "a 5 minutos 50 el kilómetro" }.map { it.paso.nombre }.toSet()
        assertEquals(setOf("Pasada", "Tramo"), conRitmo)
        assertEquals("trote muy suave o caminata", l.first { it.paso.nombre == "Pausa" }.paso.texto)
    }

    @Test
    fun losTramosDeCadaEscalon() {
        PlanCarrera.ESCALONES.forEachIndexed { i, e ->
            val tramos = plano(TipoRot.ESPECIFICA, Lugar.CALLE, parametros(escalon = i)).filter { it.paso.cuenta }
            assertEquals(e.meta, tramos.size)
            assertEquals(mapOf(400 to 140, 600 to 210, 800 to 280)[e.metros], tramos.first().segundos)
        }
    }

    @Test
    fun losPasosDelUmbral() {
        val esperado = listOf(2 to 8, 2 to 10, 2 to 12, 3 to 10, 1 to 20, 1 to 25)
        esperado.forEachIndexed { i, (veces, minutos) ->
            val tramos = plano(TipoRot.UMBRAL, Lugar.CALLE, parametros(umbral = i)).filter { it.paso.nombre == "Tramo" }
            assertEquals(List(veces) { minutos * 60 }, tramos.map { it.segundos })
        }
    }

    @Test
    fun enLaCalleNoHayVelocidadesSinoRitmo() {
        val l = plano(TipoRot.ESPECIFICA, Lugar.CALLE)
        assertEquals(emptyList(), l.mapNotNull { it.paso.kmh })
        assertEquals("a 5 minutos 50 el kilómetro", l.first { it.paso.cuenta }.paso.texto)
    }

    @Test
    fun `el test no tiene version de cinta`() {
        assertNull(GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CINTA, parametros(test = true)))
    }

    @Test
    fun sinNumerosSueltos() {
        val fuente = File("src/commonMain/kotlin/entreno/nucleo/GuionesRotacion.kt").readText()
        val codigo = fuente
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("\"(\\\\.|[^\"\\\\])*\""), "\"\"")
            .lines()
            .map { it.substringBefore("//") }
            .filterNot { Regex("^\\s*private (const )?val [A-Z_]+ = ").containsMatchIn(it) }
        val sueltos = codigo.flatMap { linea -> Regex("(?<![\\w.])\\d[\\d_.]*").findAll(linea).map { it.value }.filter { it != "0" && it != "1" }.map { "$it en: ${linea.trim()}" } }
        assertEquals(emptyList(), sueltos)
    }

    @Test
    fun `cada sesion arranca en el lugar del programa, que tiene guion`() {
        assertEquals(
            listOf(Lugar.CALLE, Lugar.CINTA, Lugar.CALLE, Lugar.CINTA),
            PlanCarrera.ROTACION.map(GuionesRotacion::lugarDe),
        )
    }

    @Test
    fun `el umbral en cinta pide la velocidad con la que termino el anterior`() {
        val tramos = { kmh: Double? ->
            plano(GuionesRotacion.guionDe(TipoRot.UMBRAL, Lugar.CINTA, parametros(), kmh)!!, Lugar.CINTA, 10).filter { it.paso.nombre == "Tramo" && !it.llegada }
        }
        assertEquals(listOf(9.2, 9.2), tramos(9.2).map { it.paso.kmh })
        assertEquals(listOf(8.5, 8.5), tramos(null).map { it.paso.kmh })
        // La voz pide subir a esa velocidad antes de cada tramo.
        val l = plano(GuionesRotacion.guionDe(TipoRot.UMBRAL, Lugar.CINTA, parametros(), 9.2)!!, Lugar.CINTA, 10)
        val antes = l[l.indexOfFirst { it.paso.nombre == "Tramo" && !it.llegada } - 1]
        assertEquals(true, antes.llegada && antes.sube)
        // En la calle sigue siendo por RPE.
        assertEquals(emptyList(), plano(TipoRot.UMBRAL, Lugar.CALLE).mapNotNull { it.paso.kmh })
    }

    @Test
    fun `la cadencia va solo en los pasos que se corren`() {
        val g = Cardio.conCadencia(GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CINTA, parametros())!!, 172)
        val l = plano(g, Lugar.CINTA, 0)
        assertEquals(setOf("Tramo"), l.filter { it.paso.cadencia == 172 }.map { it.paso.nombre }.toSet())
        assertEquals(emptyList(), plano(Cardio.conCadencia(g, null), Lugar.CINTA, 0).mapNotNull { it.paso.cadencia })
    }

    @Test
    fun `los renglones de antes juntan la repeticion`() {
        val r = Cardio.renglones(GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CINTA, parametros())!!)
        assertEquals(Cardio.Renglon("Rampa", "2 min · 7 km/h"), r.first())
        assertEquals(Cardio.Renglon("6 × tramo y pausa", "2:20 · 10,3 km/h / 2 min · 6 km/h"), r[5])
        assertEquals("Vuelta a la calma", r.last().titulo)
    }
}
