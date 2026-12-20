package entreno.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import entreno.datos.Acciones
import entreno.datos.AccionesCardio
import entreno.datos.EstadoRespaldo
import entreno.datos.abrirBase
import entreno.nucleo.Carrera
import entreno.nucleo.Fin
import entreno.nucleo.Guion
import entreno.nucleo.Lugar
import entreno.nucleo.MetaCardio
import entreno.nucleo.Paso
import entreno.nucleo.Repetir
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoRot
import entreno.nucleo.Tramos
import entreno.ui.piezas.Pila
import entreno.ui.tema.ConTema
import entreno.ui.tema.Esp
import entreno.ui.tema.Tema
import entreno.ui.vistas.Cardio
import entreno.ui.vistas.CardioAntes
import entreno.ui.vistas.EditorGuion
import entreno.ui.vistas.PantallaMeta
import entreno.ui.vistas.PantallaProgreso
import entreno.ui.vistas.RegistrarCarrera
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Las pantallas reales de Cardio sobre una base de prueba, dibujadas en la PC en `build/pantallas/`: lo
 * que el muestrario no puede mostrar porque sale de los datos (la rotación, la marcha, el historial).
 */
class PantallasCardioTest {
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")
    /** Jueves 10 de diciembre de 2026, 8:00 en Buenos Aires. */
    private var ahora = 1_796_900_400_000L

    private fun c(fecha: String, tipo: TipoCarrera, km: Double, seg: Double, tramos: Tramos? = null, cadencia: Double? = null, lugar: Lugar? = null) =
        Carrera(fecha, fecha, tipo, km * 1000, seg, "", tramos, "", 7.0, cadencia = cadencia, lugar = lugar)

    @Test
    fun pantallas(): Unit = runBlocking {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        val a = AccionesCardio(d, { ahora }, { "id-$ahora" }, { zona })
        val e = Estado(d, Acciones(d, { ahora }, { "s" }), a, Falsa(), CoroutineScope(Dispatchers.Default), { ahora })
        for (x in listOf(
            c("2026-11-03", TipoCarrera.LARGA, 6.0, 2400.0),
            c("2026-11-06", TipoCarrera.ESPECIFICA, 4.8, 2100.0, Tramos(400, 4, 120), lugar = Lugar.CINTA),
            c("2026-11-10", TipoCarrera.FACIL, 4.5, 1800.0),
            c("2026-11-14", TipoCarrera.UMBRAL, 5.2, 1620.0, lugar = Lugar.CINTA).copy(velocidad = 9.1),
            c("2026-11-24", TipoCarrera.TEST, 2.4, 950.0, cadencia = 168.0),
            c("2026-11-28", TipoCarrera.LARGA, 7.0, 2700.0),
            c("2026-12-01", TipoCarrera.ESPECIFICA, 5.1, 2120.0, Tramos(400, 5, 120, 250), lugar = Lugar.CINTA),
            c("2026-12-03", TipoCarrera.FACIL, 5.3, 2400.0, cadencia = 164.0),
        )) a.registrar(x)
        a.meta(MetaCardio("Prueba de 2.400 m", "2027-03-01", 2400, 720))
        val libre = Guion("cuestas", "Cuestas cortas", bloques = listOf(
            Paso("Trote", Fin.Tiempo(600), rpe = 6.0),
            Repetir(8, listOf(Paso("Cuesta", Fin.Tiempo(30), rpe = 8.0, cuenta = true), Paso("Bajada caminando", Fin.Tiempo(90))), sinUltimo = true),
            Paso("Vuelta a la calma", Fin.Tiempo(300), calma = true),
        ))
        a.guardarGuion(libre)
        e.carreras.first { it.size == 8 }
        e.metaCardio.first { it != null }
        e.guiones.first { it.isNotEmpty() }

        dibujar("01-inicio") { Cardio(e) }
        dibujar("02-antes-especifica") { CardioAntes(e, Destino.Antes(tipo = TipoRot.ESPECIFICA)) }
        dibujar("03-antes-umbral") { CardioAntes(e, Destino.Antes(tipo = TipoRot.UMBRAL)) }
        dibujar("04-antes-larga") { CardioAntes(e, Destino.Antes(tipo = TipoRot.LARGA)) }
        dibujar("05-antes-libre") { CardioAntes(e, Destino.Antes(guion = "cuestas")) }
        dibujar("06-editor") { EditorGuion(e, "cuestas") }
        dibujar("07-registrar") { RegistrarCarrera(e, Destino.Registrar(tipo = TipoRot.ESPECIFICA)) }
        dibujar("08-progreso") { PantallaProgreso(e) }
        dibujar("09-meta") { PantallaMeta(e) }

        // La específica en cinta, a los 16 min: tramo 2, con «Deshacer» de un salto a la vista.
        val r = entreno.nucleo.PlanCarrera.parametros(e.carreras.value, false, ahora, zona)
        a.empezar(entreno.nucleo.GuionesRotacion.guionDe(TipoRot.ESPECIFICA, Lugar.CINTA, r)!!, Lugar.CINTA, TipoCarrera.ESPECIFICA)
        ahora += 16 * 60_000L
        a.saltar()
        ahora += 2_000L
        e.marcha.first { it != null && it.eventos.size == 2 }
        dibujar("10-en-curso") { Cardio(e) }
        // Cortada en el cuarto tramo y pasada la vuelta a la calma: de extra; «Terminar» abre la final.
        ahora += 9 * 60_000L
        a.cortar()
        ahora += 10 * 60_000L
        e.marcha.first { it != null && it.eventos.size == 3 }
        dibujar("11-extra") { Cardio(e) }
        a.parar()
        ahora += 6_000L
        e.marcha.first { it != null && it.eventos.size == 4 }
        dibujar("12-fin") { Cardio(e) }

        d.cerrar(); f.delete(); Unit
    }
}
