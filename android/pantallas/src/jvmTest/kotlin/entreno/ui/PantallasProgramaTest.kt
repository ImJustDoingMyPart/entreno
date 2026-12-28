package entreno.ui

import entreno.ui.vistas.HojaProblemas
import entreno.ui.vistas.HojaIA
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import entreno.datos.Acciones
import entreno.datos.AccionesCardio
import entreno.datos.abrirBase
import entreno.nucleo.NivelPrograma
import entreno.nucleo.Posturas
import entreno.nucleo.Respaldo
import entreno.ui.piezas.CuerpoHoja
import entreno.ui.tema.Alto
import entreno.ui.vistas.EditorEjercicio
import entreno.ui.vistas.agregarAlDia
import entreno.ui.vistas.PantallaCuando
import entreno.ui.vistas.PantallaElegir
import entreno.ui.vistas.PantallaRutinas
import entreno.ui.vistas.MenuRutina
import entreno.ui.vistas.HojaProgresion
import entreno.ui.vistas.HojaGrupo
import entreno.ui.vistas.HojaRutina
import entreno.ui.vistas.Hoy
import entreno.ui.vistas.MenuDia
import entreno.ui.vistas.VariantesEjercicio
import entreno.ui.vistas.EditorSlot
import entreno.ui.vistas.PantallaEjercicios
import entreno.ui.vistas.Play
import entreno.ui.vistas.PantallaNotacion
import entreno.ui.vistas.PantallaOpciones
import entreno.ui.vistas.Programa
import entreno.ui.vistas.Progreso
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
        dibujar("27-hoja-progresion") { CuerpoHoja { HojaProgresion(e, slot) } }
        dibujar("28-elegir-varios") { Box(Modifier.height(Alto.muestra)) { PantallaElegir(e, Destino.Elegir(dia.id)) } }
        dibujar("28-cambiar-uno") { Box(Modifier.height(Alto.muestra)) { PantallaElegir(e, Destino.Elegir(dia.id, dia.slots.first().id)) } }
        dibujar("28-ejercicio-nuevo") { EditorEjercicio(e, Destino.EditarEjercicio(null, Destino.Elegir(dia.id))) }
        dibujar("29-hoja-variantes") { CuerpoHoja { VariantesEjercicio(e, slot) } }
        dibujar("30-hoja-dia") { CuerpoHoja { MenuDia(e, dia.id) } }
        dibujar("30-rutinas") { PantallaRutinas(e) }
        dibujar("30-hoja-ia") { CuerpoHoja { HojaIA(e) } }
        dibujar("30-hoja-problemas") { CuerpoHoja { HojaProblemas(listOf("Día A, Press banca, \"tres por cinco\": no entiendo \"tres\"."), {}, {}) } }

        // Una postura de yoga en el programa, en el play y con historial en Progreso.
        val silla = Posturas.CATALOGO.first()
        d.guardarEjercicios(listOf(silla))
        val conYoga = p.copy(plantillas = p.plantillas.mapIndexed { i, t -> if (i == 0) t.copy(slots = listOf(entreno.nucleo.Slot("yoga", silla.id, "4x20-40s@8", false))) else t })
        d.guardar(conYoga)
        e.guardarPrograma(conYoga)
        e.ejercicios.first { silla.id in it }
        val lugar = Destino.Slot(dia.id, "yoga")
        dibujar("31-postura-del-dia") { EditorSlot(e, lugar) }
        dibujar("32-hoja-grupo-segundos") { CuerpoHoja { HojaGrupo(e, lugar, 0) } }
        dibujar("33-editar-postura") { EditorEjercicio(e, Destino.EditarEjercicio(silla.id)) }
        e.acciones.empezar(conYoga.plantillas.first(), true)
        e.abierta.first { it != null }
        dibujar("34-play-postura") { Play(e) }

        // La rutina con una copia de cada día por semana, juntada desde el menú, y después ya con semanas.
        e.acciones.descartar()
        e.abierta.first { it == null }
        fun dia(w: Int, n: Int, s: String, r: String) = entreno.nucleo.Plantilla("w$w$n", "$w.$n", listOf(entreno.nucleo.Slot("w$w$n-a", p.plantillas[n - 1].slots[0].ejercicioId, s, false), entreno.nucleo.Slot("w$w$n-b", silla.id, r, false)))
        val largo = p.copy(plantillas = (1..3).flatMap { w -> listOf(dia(w, 1, "${w + 2}x5@7", "3x${w * 10}s@7"), dia(w, 2, "3x${9 - w}@8", "3x20s@7")) })
        d.guardar(largo)
        e.guardarPrograma(largo)
        e.programas.first { l -> l.any { it.plantillas.size == 6 } }
        dibujar("35-hoja-menu-juntar") { CuerpoHoja { MenuRutina(e, e.programas.value.first { it.activo }.id) } }
        e.juntarSemanas(entreno.nucleo.Periodizacion.juntar(largo)!!)
        e.programas.first { l -> l.any { it.semanas == 3 } }
        e.semana = 2
        dibujar("36-programa-semanas") { Programa(e) }
        val conSemanas = Destino.Slot("w11", "w11-a")
        dibujar("37-ejercicio-semana") { EditorSlot(e, conSemanas) }
        dibujar("38-hoja-progresion") { CuerpoHoja { HojaProgresion(e, conSemanas) } }
        dibujar("39-hoja-menu-semanas") { CuerpoHoja { MenuRutina(e, e.programas.value.first { it.activo }.id) } }
        dibujar("40-hoy-semanas", espera = true) { Hoy(e) }

        // Series mixtas: una con pausa y dos sin.
        d.guardarOpciones(NivelPrograma.AVANZADO.opciones!!.copy(mixtas = true))
        e.opciones.first { it.mixtas }
        val mixto = p.copy(semanas = null, plantillas = p.plantillas.take(1).map { t -> t.copy(slots = listOf(entreno.nucleo.Slot("mix", t.slots[0].ejercicioId, "1x5@8 pausa, 2x5@8", false))) })
        d.guardar(mixto)
        e.guardarPrograma(mixto)
        e.programas.first { l -> l.any { it.plantillas.size == 1 } }
        val lugarMixto = Destino.Slot(mixto.plantillas[0].id, "mix")
        dibujar("41-programa-mixtas") { Programa(e) }
        dibujar("42-ejercicio-mixtas") { EditorSlot(e, lugarMixto) }
        dibujar("43-hoja-mixtas") { CuerpoHoja { HojaGrupo(e, lugarMixto, 1, porVariantes = true) } }
        val sm = e.acciones.empezar(mixto.plantillas[0], true)!!
        e.abierta.first { it?.items?.firstOrNull()?.slotId == "mix" }
        e.ejercicios.first { m -> sm.items[0].series.all { it.ejercicioId == null || it.ejercicioId in m } }
        dibujar("44-play-mixtas") { Play(e) }
        e.acciones.registrar(entreno.nucleo.Sesiones.pendiente(sm)!!, 120.0, 5, 8.0)
        e.abierta.first { it?.items?.first()?.series?.first()?.hecho != null }
        e.descanso.first { it != null }
        dibujar("45-play-mixtas-cambia") { Play(e) }

        // Una rutina suelta: se muestra, se suma y queda en uso; el historial sigue y se puede volver.
        e.acciones.descartar()
        val sesiones = d.todasLasSesiones()
        val suelta = Respaldo("entreno", 1, ejercicios = listOf(silla.copy(id = "nueva", nombre = "Otra postura")), programas = listOf(p.copy(id = "suelta", nombre = "Fuerza y yoga", plantillas = p.plantillas.take(2).map { t -> t.copy(slots = t.slots.take(1) + entreno.nucleo.Slot("n-${t.id}", "nueva", "3x20s@7", false)) })))
        dibujar("46-hoja-rutina") { CuerpoHoja { HojaRutina(entreno.nucleo.Rutina.sumar(suelta, e.ejercicios.value, e.programas.value), listOf("Remo con mancuerna"), {}, {}) } }
        e.importar(suelta.escribir()).join()
        assertNotNull(e.hoja)
        assertEquals(sesiones, d.todasLasSesiones())
        assertTrue(d.todosLosProgramas().none { it.id == "suelta" }, "nada se escribe antes de aceptar")
        d.sumarRutina(suelta)
        e.usarPrograma("suelta")
        e.programas.first { l -> l.find { it.activo }?.id == "suelta" }
        dibujar("47-hoja-menu-rutinas") { CuerpoHoja { MenuRutina(e, e.programas.value.first { it.activo }.id) } }
        assertEquals(sesiones, d.todasLasSesiones())

        // Quitar y volver, y no perder de vista a quién ata una superserie.
        val suya = e.programas.value.first { it.activo }
        val d0 = suya.plantillas[0]
        e.quitar("Quitaste algo.") { it.copy(plantillas = it.plantillas.map { t -> if (t.id == d0.id) t.copy(slots = t.slots.drop(1)) else t }) }
        dibujar("48-programa-deshacer") { Programa(e) }
        e.volverAtras()
        assertNull(e.deshacer)

        // Un ejercicio del catálogo entra al día y queda guardado recién ahí.
        assertTrue("estirar-pancake" !in e.ejercicios.value)
        e.elegidos = listOf("estirar-pancake")
        e.agregarAlDia(d0.id, e.elegidos, e.ejercicios.value)
        assertTrue(e.elegidos.isEmpty())
        e.ejercicios.first { "estirar-pancake" in it }
        e.programas.first { l -> l.any { x -> x.plantillas.any { t -> t.slots.any { it.ejercicioId == "estirar-pancake" && it.prescripcion == "2x45s" } } } }

        // Días fijos: hoy toca, quedó uno, o no toca nada.
        val hoy = kotlin.time.Instant.fromEpochMilliseconds(ahora).toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date.dayOfWeek.isoDayNumber
        suspend fun fijar(nombre: String, uno: List<Int>, otro: List<Int>) {
            val q = suya.copy(fijos = true, semanas = null, plantillas = suya.plantillas.take(2).zip(listOf(uno, otro)) { t, x -> t.copy(dias = x) })
            d.guardar(q)
            e.guardarPrograma(q)
            e.programas.first { l -> l.find { it.id == q.id }?.plantillas?.map { it.dias } == listOf(uno, otro) }
            dibujar(nombre, espera = true) { Hoy(e) }
        }
        fijar("49-hoy-toca-y-otro", listOf(hoy), listOf(hoy))
        fijar("50-hoy-nada", listOf(hoy % 7 + 1), emptyList())
        if (hoy > 1) fijar("51-hoy-quedo", listOf(hoy - 1), listOf(hoy % 7 + 1))
        dibujar("52-programa-dias-fijos") { Programa(e) }
        dibujar("53-cuando") { PantallaCuando(e, Destino.Cuando(suya.id)) }

        d.cerrar(); f.delete(); Unit
    }
}
