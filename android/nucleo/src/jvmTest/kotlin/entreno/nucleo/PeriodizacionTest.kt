package entreno.nucleo

import entreno.nucleo.Periodizacion.Avance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PeriodizacionTest {
    /** Lo generado se vuelve a leer igual: la fila Progresión sale de las semanas y no de un dato aparte. */
    @Test
    fun laProgresionSeLeeDeLasSemanas() {
        for ((linea, a) in listOf(
            "3x5@8" to Avance(series = 1, descarga = true), "3x5 100kg" to Avance(carga = 2.5), "3x5@7" to Avance(rpe = 0.5, descarga = true),
            "4x8 65%ref" to Avance(reps = -2, carga = 5.0), "1x3@8, 2x5 -10%" to Avance(series = 1), "3x20s@7" to Avance(reps = 5), "3x5@8" to Avance(),
            "3x5@8" to Avance(descarga = true),
        )) assertEquals(a, Periodizacion.leer(gen(linea, 4, a), 2.5), linea)
        assertEquals(null, Periodizacion.leer(listOf("3x5@8", "1x3@9", "5x5@6"), 2.5))
        assertEquals(null, Periodizacion.leer(listOf("3x5@8", "", "5x5@8"), 2.5))
        assertEquals("+2,5 kg y +1 serie por semana, descarga en la última", Periodizacion.resumen(Avance(series = 1, carga = 2.5, descarga = true), "3x5 100kg").replace('\u00a0', ' '))
        assertEquals("−2 repeticiones por semana", Periodizacion.resumen(Avance(reps = -2), "3x8").replace('\u00a0', ' '))
        assertEquals("1x3@8 100kg, 3x5@7 80kg", Periodizacion.conKilos("1x3@8, 3x5@7", mapOf(0 to 90.0, 1 to 80.0), 100.0))
        assertEquals("1x3@8 0kg, 2x5 -10%", Periodizacion.conKilos("1x3@8, 2x5 -10%", emptyMap(), 0.0))
        assertEquals(true, Notacion.interpretar("1x3@8 0kg") is Resultado.Ok)
        fun auto(l: String) = Periodizacion.automatica(null, l, 2.5).replace('\u00a0', ' ')
        assertEquals("Suben las repeticiones hasta 8 y ahí, 2,5 kg más", auto("3x6-8@8"))
        assertEquals("2,5 kg más cuando completás todas las series", auto("3x5@8"))
    }

    private fun gen(primera: String, semanas: Int, a: Avance) = Periodizacion.generar(primera, semanas, a, 2.5)

    @Test
    fun formasDeAvanzar() {
        assertEquals(listOf("3x5@8", "4x5@8", "5x5@8", "2x5@6"), gen("3x5@8", 4, Avance(series = 1, descarga = true)))
        assertEquals(listOf("3x5@6 70%ref", "4x5@6 72,5%ref", "5x5@6 75%ref", "2x5@5 63%ref"), gen("3x5@6 70%ref", 4, Avance(series = 1, carga = 2.5, descarga = true)))
        assertEquals(listOf("3x5 100kg", "3x5 105kg", "3x5 110kg"), gen("3x5 100kg", 3, Avance(carga = 5.0)))
        assertEquals(listOf("3x5@7", "3x5@8", "3x5@9", "3x5@10", "3x5@10"), gen("3x5@7", 5, Avance(rpe = 1.0)))
        // Ondulante o por bloques: bajan las repeticiones y sube el porcentaje.
        assertEquals(listOf("4x8 65%ref", "4x6 70%ref", "4x4 75%ref"), gen("4x8 65%ref", 3, Avance(reps = -2, carga = 5.0)))
        assertEquals(listOf("3x20s@7", "3x30s@7"), gen("3x20s@7", 2, Avance(reps = 10)))
        // Con una serie principal, las series se suman a las que siguen.
        assertEquals(listOf("1x3@8, 2x5 -10%", "1x3@8, 3x5 -10%"), gen("1x3@8, 2x5 -10%", 2, Avance(series = 1)))
    }

    private fun slot(id: String, vararg semanas: String) = Slot(id, "sq", semanas.first { it.isNotEmpty() }, false, semanas = semanas.toList())
    private val programa = Programa("p", "P", true, listOf(Plantilla("d1", "Día 1", listOf(slot("a", "3x5@8", "4x5@8", "2x5@6"))), Plantilla("d2", "Día 2", emptyList())), semanas = 3)
    private fun hecha(dia: String, semana: Int?, ciclo: Int?, inicio: Long = 1) = sesion(emptyList(), plantillaId = dia, inicio = inicio).copy(semana = semana, ciclo = ciclo)
    private fun toca(s: Sesion?, saltos: List<Salto> = emptyList()) = Sesiones.siguiente(programa, listOfNotNull(s), saltos)!!.let { Triple(it.plantilla.id, it.semana, it.ciclo) }

    @Test
    fun laSemanaAvanzaConLaVuelta() {
        assertEquals(Triple<String, Int?, Int?>("d1", 1, 1), toca(null))
        assertEquals(Triple<String, Int?, Int?>("d2", 2, 1), toca(hecha("d1", 2, 1)))
        assertEquals(Triple<String, Int?, Int?>("d1", 3, 1), toca(hecha("d2", 2, 1)))
        assertEquals(Triple<String, Int?, Int?>("d1", 1, 2), toca(hecha("d2", 3, 1)))
        assertEquals(Triple<String, Int?, Int?>("d1", 2, 1), toca(hecha("d2", null, null)))
        assertEquals(Triple<String, Int?, Int?>("d1", 3, 1), toca(hecha("d1", 2, 1), listOf(Salto("p", "d2", 9, 2, 1))))
    }

    @Test
    fun editarUnaSemanaNoTocaLasOtras() {
        val s = Periodizacion.escribir(Slot("a", "sq", "3x5@8", false), 2, 3, "4x5@8")
        assertEquals(listOf("3x5@8", "4x5@8", "3x5@8"), s.semanas)
        assertEquals("3x5@8", s.prescripcion)
        val sin = Periodizacion.escribir(s, 1, 3, "")
        assertEquals("4x5@8", sin.prescripcion)
        assertEquals(emptyList(), Periodizacion.enSemana(Plantilla("d", "D", listOf(sin)), 1).slots)
        assertEquals("4x5@8", Periodizacion.enSemana(Plantilla("d", "D", listOf(sin)), 2).slots.single().prescripcion)
    }

    private val sq = ejercicio("sq")
    private fun armar(semana: Int, ciclo: Int, previas: List<Sesion>, ej: Ejercicio = sq): ItemSesion =
        Sesiones.armarSesion(programa, Periodizacion.enSemana(programa.plantillas[0], semana), mapOf(ej.id to ej), previas, Ajustes(), false, "n", 1000, semana, ciclo).items.single()
    private fun previa(prescripcion: String, peso: Double, rpe: Double, series: Int, semana: Int, ciclo: Int, inicio: Long) =
        sesion(listOf(ItemSesion("a", "sq", prescripcion, false, List(series) { serie(peso, 5, rpe) })), id = "s$inicio", plantillaId = "d1", inicio = inicio)
            .copy(programaId = "p", semana = semana, ciclo = ciclo)

    @Test
    fun sumarSeriesNoReiniciaElPeso() {
        val s1 = previa("3x5@8", 100.0, 8.0, 3, 1, 1, 10)
        // Cuatro series en vez de tres, mismo esfuerzo: sigue la regla y sube un incremento.
        assertEquals(List(4) { 102.5 }, armar(2, 1, listOf(s1)).series.map { it.objetivo.peso })
        val s2 = previa("4x5@8", 102.5, 8.0, 4, 2, 1, 20)
        val descarga = previa("2x5@6", 90.0, 6.0, 2, 3, 1, 30)
        // El ciclo que empieza sigue desde la última semana pesada, no desde la descarga.
        assertEquals(List(3) { 105.0 }, armar(1, 2, listOf(s1, s2, descarga)).series.map { it.objetivo.peso })
    }

    @Test
    fun laDescargaNoBajaLosPorcentajes() {
        val p = programa.copy(plantillas = listOf(Plantilla("d1", "D", listOf(slot("a", "3x5 70%ref")))))
        val pesada = previa("4x5@8", 100.0, 8.0, 4, 2, 1, 20)
        val liviana = previa("2x5@5", 60.0, 6.0, 2, 3, 1, 30)
        fun peso(l: List<Sesion>) = Sesiones.armarSesion(p, p.plantillas[0], mapOf("sq" to sq), l, Ajustes(), false, "n", 99, 1, 2).items[0].series[0].objetivo.peso
        assertEquals(peso(listOf(pesada)), peso(listOf(pesada, liviana)))
    }

    @Test
    fun alCerrarElCicloProponeSubir() {
        val p = programa.copy(plantillas = listOf(Plantilla("d1", "D", listOf(slot("a", "3x5 70%ref"), Slot("b", "bp", "3x5 60kg", false, semanas = listOf("3x5 60kg", "", "3x5 65kg"))))))
        val ejs = mapOf("sq" to ejercicio("sq", e1rmRef = 100.0), "bp" to ejercicio("bp"))
        val hecha = previa("3x5 70%ref", 100.0, 8.0, 3, 1, 1, 10).let { it.copy(items = it.items + ItemSesion("b", "bp", "3x5 60kg", false, listOf(serie(60.0, 5, null)))) }
        val l = Periodizacion.subidas(p, 2, ejs, listOf(hecha), Ajustes())
        assertEquals(listOf("sq" to null, "bp" to "b"), l.map { it.ejercicioId to it.slotId })
        val (nuevo, cambiados) = Periodizacion.subir(p, l, ejs)
        assertEquals(listOf("3x5 62,5kg", "", "3x5 67,5kg"), nuevo.plantillas[0].slots[1].semanas)
        assertEquals(l[0].a, cambiados.single().e1rmRef)
        // Sin nada hecho en el ciclo, no hay qué proponer.
        assertEquals(emptyList(), Periodizacion.subidas(p, 3, ejs, listOf(hecha), Ajustes()))
    }

    private fun dia(id: String, nombre: String, a: String, b: String) = Plantilla(id, nombre, listOf(Slot("$id-1", if (nombre.endsWith("1")) "sq" else "bp", a, false), Slot("$id-2", "x", b, false)))

    @Test
    fun lasSeriesDelDiaSeCuentan() {
        fun s(reps: Double, rpe: Double, tipo: TipoSerie? = null) = SerieRegistro(0, tipo, Objetivo(Rango(reps), false, rpe = Rango(rpe), peso = null), null)
        assertEquals(listOf("3 × 5 @6"), Formato.tandas(List(3) { s(5.0, 6.0) }, false))
        assertEquals(listOf("1 × 5 @8", "2 × 5 @6"), Formato.tandas(listOf(s(5.0, 8.0), s(5.0, 6.0), s(5.0, 6.0), s(5.0, 6.0, TipoSerie.DROP)), false))
    }

    @Test
    fun juntaLosDiasRepetidos() {
        val viejo = Programa("p", "P", true, listOf(dia("s1d1", "1.1", "3x5@6", "2x8"), dia("s1d2", "1.2", "3x5@6", "2x8"), dia("s2d1", "2.1", "3x5@7", "3x8"), dia("s2d2", "2.2", "3x5@7", "3x8")))
        val j = assertNotNull(Periodizacion.juntar(viejo))
        assertEquals(listOf("Día 1", "Día 2"), j.programa.plantillas.map { it.nombre })
        assertEquals(2, j.programa.semanas)
        assertEquals(listOf("3x5@6", "3x5@7"), j.programa.plantillas[0].slots[0].semanas)
        val s = sesion(listOf(ItemSesion("s2d1-1", "sq", "3x5@7", false, listOf(serie(100.0, 5, 7.0)))), plantillaId = "s2d1").copy(programaId = "p")
        val (ses, sal) = Periodizacion.mudar(j, listOf(s), listOf(Salto("p", "s2d2", 50), Salto("otro", "z", 60)))
        assertEquals(listOf("s1d1", "s1d1-1", "Día 1 · semana 2"), ses.single().let { listOf(it.plantillaId, it.items[0].slotId, it.nombre) })
        assertEquals(Salto("p", "s1d2", 50, 2, 1), sal[0])
        assertEquals(Salto("otro", "z", 60), sal[1])
        assertEquals(Triple("s1d1", 1, 2), Sesiones.siguiente(j.programa, ses, sal)!!.let { Triple(it.plantilla.id, it.semana, it.ciclo) })
        fun nombrado(vararg n: String) = Periodizacion.juntar(viejo.copy(plantillas = viejo.plantillas.mapIndexed { i, d -> d.copy(nombre = n[i]) }))!!
        assertEquals("Día 1", nombrado("Semana 1 - Día 1", "Semana 1 - Día 2", "Semana 2 - Día 1", "Semana 2 - Día 2").programa.plantillas[0].nombre)
        // Sin semana y día en el nombre no se toca: puede ser un pesado y un liviano.
        assertNull(Periodizacion.juntar(viejo.copy(plantillas = viejo.plantillas.mapIndexed { i, d -> d.copy(nombre = listOf("Pesado A", "Pesado B", "Liviano A", "Liviano B")[i]) })))
        // Una rotación común no se confunde con semanas.
        assertNull(Periodizacion.juntar(viejo.copy(plantillas = viejo.plantillas.take(2))))
        assertNull(Periodizacion.juntar(viejo.copy(plantillas = viejo.plantillas.take(2) + viejo.plantillas.take(2))))
    }
}
