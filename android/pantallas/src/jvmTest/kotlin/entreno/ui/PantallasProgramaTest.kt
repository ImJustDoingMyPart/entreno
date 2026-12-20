package entreno.ui

import entreno.datos.Acciones
import entreno.datos.AccionesCardio
import entreno.datos.abrirBase
import entreno.nucleo.NivelPrograma
import entreno.nucleo.Respaldo
import entreno.ui.piezas.CuerpoHoja
import entreno.ui.vistas.EditorEjercicio
import entreno.ui.vistas.ElegirEjercicio
import entreno.ui.vistas.HojaGrupo
import entreno.ui.vistas.MenuPrograma
import entreno.ui.vistas.VariantesEjercicio
import entreno.ui.vistas.EditorSlot
import entreno.ui.vistas.PantallaEjercicios
import entreno.ui.vistas.PantallaNotacion
import entreno.ui.vistas.PantallaOpciones
import entreno.ui.vistas.Programa
import entreno.ui.vistas.Progreso
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test

/** Programa y Progreso sobre el respaldo de la simulación de los vectores, en `build/pantallas/`. */
class PantallasProgramaTest {
    @Test
    fun pantallas(): Unit = runBlocking {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        var ahora = 1_796_900_400_000L
        val r = Respaldo.leer(File("../nucleo/src/jvmTest/resources/vectores/respaldo.json").readText())
        d.importar(r)
        d.guardarOpciones(NivelPrograma.AVANZADO.opciones!!)
        ahora = maxOf(ahora, r.sesiones.maxOf { it.inicio } + 3_600_000L)
        val e = Estado(d, Acciones(d, { ahora }, { "s" }), AccionesCardio(d, { ahora }, { "c" }), Falsa(), CoroutineScope(Dispatchers.Default), { ahora })
        e.programas.first { it.isNotEmpty() }
        e.ejercicios.first { it.isNotEmpty() }
        e.sesiones.first { it.isNotEmpty() }
        e.opciones.first { it.texto }

        val p = r.programas.first { it.activo }
        val dia = p.plantillas.first()
        dibujar("20-programa") { Programa(e) }
        dibujar("21-ejercicio-del-dia") { EditorSlot(e, Destino.Slot(dia.id, dia.slots.first().id)) }
        dibujar("22-ejercicios") { PantallaEjercicios(e) }
        dibujar("23-editar-ejercicio") { EditorEjercicio(e, Destino.EditarEjercicio(dia.slots.first().ejercicioId)) }
        dibujar("24-opciones") { PantallaOpciones(e) }
        dibujar("25-notacion") { PantallaNotacion(e) }
        dibujar("26-progreso") { Progreso(e) }
        // Las hojas, dentro del mismo cuerpo que les pone la app.
        val slot = Destino.Slot(dia.id, dia.slots.first().id)
        dibujar("27-hoja-grupo") { CuerpoHoja { HojaGrupo(e, slot, 0) } }
        dibujar("28-hoja-elegir") { CuerpoHoja { ElegirEjercicio(e, slot) {} } }
        dibujar("29-hoja-variantes") { CuerpoHoja { VariantesEjercicio(e, slot) } }
        dibujar("30-hoja-menu") { CuerpoHoja { MenuPrograma(e) } }

        d.cerrar(); f.delete(); Unit
    }
}
