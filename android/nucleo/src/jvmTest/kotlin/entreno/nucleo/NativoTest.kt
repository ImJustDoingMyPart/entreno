package entreno.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo que no tiene vector porque no existe en la PWA como función: el formato de "Anotar", el descanso y el aviso. */
class NativoTest {
    @Test
    fun anotacionCorta() {
        assertEquals(Anotacion.Leida(142.5, 4, 8.0, false), Anotacion.leer("4 @8", 142.5).getOrThrow())
        assertEquals(Anotacion.Leida(147.5, 4, 8.5, true), Anotacion.leer("147,5 x 4 @8,5", 142.5).getOrThrow())
        assertEquals(Anotacion.Leida(147.5, 4, 8.0, true), Anotacion.leer("147.5×4@8", null).getOrThrow())
        assertEquals(Anotacion.Leida(-10.0, 6, null, true), Anotacion.leer("-10 x 6", 0.0).getOrThrow())
    }

    @Test
    fun elRpeNoSeCompletaSolo() {
        assertNull(Anotacion.leer("5", 100.0).getOrThrow().rpe)
    }

    @Test
    fun anotacionMal() {
        assertTrue(Anotacion.leer("cinco", 100.0).isFailure)
        assertTrue(Anotacion.leer("5 @11", 100.0).isFailure)
        assertTrue(Anotacion.leer("", 100.0).isFailure)
    }

    private fun ej(id: String, nivel: Nivel, corporal: Boolean = false) =
        Ejercicio(id, id, nivel, null, emptyList(), corporal, emptyMap(), null)

    private fun item(id: String, series: Int, superserie: Boolean = false, drop: Boolean = false): ItemSesion {
        val o = Objetivo(Rango(5.0), false, null, Rango(8.0), 100.0)
        val ss = (0 until series).flatMap { listOfNotNull(SerieRegistro(0, null, o, null), if (drop) SerieRegistro(0, TipoSerie.DROP, o, null) else null) }
        return ItemSesion(id, id, "x", superserie, ss)
    }

    private val ejercicios = listOf(ej("sq", Nivel.BASICO), ej("chin", Nivel.ACCESORIO, true), ej("curl", Nivel.ACCESORIO)).associateBy { it.id }
    private val sesion = Sesion("s", "p", "d", "Día", 0, null, 79.0, "", listOf(item("sq", 2), item("chin", 2, drop = true), item("curl", 2, superserie = true)))

    @Test
    fun descansos() {
        val d = Descansos()
        val P = Sesiones::Paso
        assertEquals(Sesiones.Pausa(240, "descanso"), Sesiones.segundosDescanso(sesion, P(0, 0), P(0, 1), ejercicios, d))
        assertEquals(Sesiones.Pausa(300, "cambio de ejercicio"), Sesiones.segundosDescanso(sesion, P(0, 1), P(1, 0), ejercicios, d))
        assertEquals(Sesiones.Pausa(20, "bajada: sacá peso y seguí"), Sesiones.segundosDescanso(sesion, P(1, 0), P(1, 1), ejercicios, d))
        assertEquals(Sesiones.Pausa(30, "al otro ejercicio de la superserie"), Sesiones.segundosDescanso(sesion, P(1, 1), P(2, 0), ejercicios, d))
        assertEquals(Sesiones.Pausa(120, "descanso"), Sesiones.segundosDescanso(sesion, P(2, 0), P(1, 2), ejercicios, d))
    }

    @Test
    fun avisoConCalentamientoYDespues() {
        val a = Aviso.pendiente(sesion, ejercicios, Ajustes(), emptyMap())!!
        // Top de 100: 50 % y 70 % redondean a 60 y 80 con discos de 10; el 85 % cae en 80 y se funde.
        assertEquals("sq", a.titulo)
        assertEquals("Calentamiento 1 de 3 · barra × 8 · 60 kg × 5 · 80 kg × 3\nDespués: 5 @8 → 100 kg", a.cuerpo)
        val sinCal = Aviso.pendiente(sesion, ejercicios, Ajustes(avisoCalentamiento = false), emptyMap())!!
        assertEquals("sq", sinCal.titulo)
        assertEquals("serie 1 de 2 · 5 @8 → 100 kg", sinCal.cuerpo)
    }

    @Test
    fun avisoCuentaPorPosicion() {
        val s = sesion.copy(items = sesion.items.toMutableList().also {
            it[0] = it[0].copy(series = it[0].series.mapIndexed { i, x -> if (i == 0) x.copy(hecho = SerieHecha(100.0, 5, 8.0, 1)) else x })
        })
        assertEquals("serie 2 de 2", Aviso.pendiente(s, ejercicios, Ajustes(), emptyMap())!!.cuerpo.substringBefore(" · "))
    }

    @Test
    fun tandas() {
        val P = Sesiones::Paso
        val t = Sesiones.tandas(sesion)
        assertEquals(listOf(Sesiones.Cadena.SERIE, Sesiones.Cadena.SERIE, Sesiones.Cadena.SUPERSERIE, Sesiones.Cadena.SUPERSERIE), t.map { it.cadena })
        assertEquals(listOf(P(1, 0), P(1, 1), P(2, 0)), t[2].pasos)
        assertEquals(Sesiones.orden(sesion), t.flatMap { it.pasos })
        val solo = sesion.copy(items = listOf(sesion.items[1]))
        assertEquals(listOf(Sesiones.Cadena.DROPSET, Sesiones.Cadena.DROPSET), Sesiones.tandas(solo).map { it.cadena })
    }

    @Test
    fun opcionesDeRpeEnLaNotificacion() {
        assertEquals(listOf(7.0, 8.0, 9.0), Entradas.opcionesRpe(8.0))
        assertEquals(listOf(7.5, 8.5, 9.5), Entradas.opcionesRpe(8.5))
        assertEquals(listOf(8.0, 9.0, 10.0), Entradas.opcionesRpe(9.5))
        assertEquals(listOf(8.0, 9.0, 10.0), Entradas.opcionesRpe(10.0))
        assertEquals(listOf(6.0, 7.0), Entradas.opcionesRpe(6.0))
        assertEquals(emptyList(), Entradas.opcionesRpe(null))
    }

    @Test
    fun escalaDeRpeDelPlay() {
        assertEquals(listOf(7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0), Entradas.escalaRpe(8.0))
        assertEquals(listOf(7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0), Entradas.escalaRpe(null))
        assertEquals(listOf(6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0), Entradas.escalaRpe(6.5))
    }
}
