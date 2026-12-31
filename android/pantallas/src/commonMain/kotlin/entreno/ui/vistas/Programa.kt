package entreno.ui.vistas

import entreno.ui.piezas.Aparece
import entreno.ui.piezas.Relevo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import entreno.nucleo.Ajustes
import entreno.nucleo.Calendario
import entreno.nucleo.Ejercicio
import entreno.nucleo.Escritura
import entreno.nucleo.Mixtas
import entreno.nucleo.Periodizacion
import entreno.nucleo.Orden
import entreno.nucleo.Plantilla
import entreno.nucleo.Programa
import entreno.nucleo.Sesion
import entreno.nucleo.Sesiones
import entreno.nucleo.Slot
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.DiasSemana
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.ListaOrdenable
import entreno.ui.piezas.riel
import entreno.ui.piezas.GrupoBotones
import entreno.ui.piezas.Icono
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Pestanas
import entreno.ui.piezas.Portada
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
fun nuevoId(): String = Uuid.random().toString()

/** Una fila que abre otra cosa: título, detalle y la flecha. */
@Composable
internal fun Entrar(titulo: String, detalle: String? = null, alTocar: () -> Unit) =
    FilaLista(titulo, detalle, alTocar = alTocar) { Icono(Iconos.Siguiente, tenue = true) }

@Composable
internal fun Rotulado(rotulo: String, contenido: @Composable () -> Unit) = Column {
    Texto(rotulo, Tipo.rotulo, tenue = true)
    contenido()
}

internal fun Programa.conDia(id: String, f: (Plantilla) -> Plantilla) = copy(plantillas = plantillas.map { if (it.id == id) f(it) else it })

internal fun Programa.conSlot(dia: String, slot: String, f: (Slot) -> Slot) =
    conDia(dia) { d -> d.copy(slots = d.slots.map { if (it.id == slot) f(it) else it }) }

/** Escribe la prescripción de un slot en la semana que se está editando (o la única). */
internal fun Programa.conPrescripcion(d: Destino.Slot, semana: Int?, v: String) =
    conSlot(d.dia, d.slot) { Periodizacion.escribir(it, semana, semanas, v) }

/** Las semanas del ciclo: la elegida es la que se ve y se edita. */
@Composable
internal fun ElegirSemana(e: Estado, p: Programa) {
    val semana = e.semanaDe(p) ?: return
    Seccion("Semana") { Pestanas((1..p.semanas!!).map { "$it" }, semana - 1, { e.semana = it + 1 }) }
}

/** Los kilos de cada grupo de series de cada lugar, con la misma cuenta que arma el play. */
internal fun kilosDelDia(p: Programa, dia: Plantilla, semana: Int?, ejercicios: Map<String, Ejercicio>, sesiones: List<Sesion>, ajustes: Ajustes, ahora: Long): Map<String, Map<Int, Double>> =
    Sesiones.armarSesion(p, Periodizacion.enSemana(dia, semana), ejercicios, sesiones, ajustes, false, "previa", ahora, semana, Sesiones.ultimoPaso(p, sesiones)?.ciclo).items.associate { i ->
        i.slotId to i.series.filter { it.tipo == null && it.objetivo.peso != null }.groupBy { it.grupo }.mapValues { (_, l) -> l.first().objetivo.peso!! }
    }

/** Lo que se acaba de quitar y el botón para volver. */
@Composable
internal fun FilaDeshacer(e: Estado) {
    Aparece(e.deshacer) { x -> Acciones {
        Texto(x.que, Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
        Boton("Deshacer", { e.volverAtras() }, chico = true, icono = Iconos.Deshacer)
    } }
}

/** El programa activo: un día por pestaña y sus ejercicios. */
@Composable
fun Programa(e: Estado) {
    val p = e.programaEnEdicion()
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    if (p == null) {
        Portada("Programa")
        Texto("Todavía no hay ninguna rutina. Se puede armar acá o traer de un archivo.", tenue = true)
        Boton("Crear rutina", { e.guardarPrograma(rutinaNueva("Mi rutina")) }, Variante.PRIMARIO, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        Boton("Importar rutina", { e.plataforma.elegirRespaldo() }, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
        Boton("Armar con una IA", { e.hoja = { HojaIA(e) } }, icono = Iconos.Duplicar, modifier = Modifier.fillMaxWidth())
        return
    }
    val i = e.dia.coerceIn(0, maxOf(0, p.plantillas.lastIndex))
    val dia = p.plantillas.getOrNull(i)
    Portada("Programa", p.nombre, { e.ir(Destino.Rutinas) }) {
        if (dia != null) Boton("", { e.hoja = { MenuDia(e, dia.id) } }, Variante.PLANO, icono = Iconos.Opciones)
    }
    if (dia == null) {
        Boton("Agregar día", { e.agregarDia() }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        FilaDeshacer(e)
        return
    }
    Pestanas(
        p.plantillas.map { it.nombre }, i, { e.dia = it },
        detalles = if (p.fijos == true) p.plantillas.map { Calendario.enCorto(it.dias) ?: "sin día" } else null,
        alAgregar = { e.agregarDia() },
    )
    ElegirSemana(e, p)
    val semana = e.semanaDe(p)
    val kilos = remember(p, dia, semana, ejercicios, sesiones, ajustes) { kilosDelDia(p, dia, semana, ejercicios, sesiones, ajustes, e.ahora()) }
    Relevo(Triple(dia, semana, kilos), { (d, s, _) -> d.id to s }) { (d, s, k) ->
        if (d.slots.isNotEmpty()) DiaDelPrograma(d, s, ejercicios, k, { e.ir(Destino.Slot(d.id, it)) }) { de, a -> e.cambiarPrograma { it.conDia(d.id) { x -> x.copy(slots = Orden.mover(x.slots, de, a)) } } }
        else Texto("Este día todavía no tiene ejercicios.", Tipo.chico, tenue = true)
    }
    FilaDeshacer(e)
    Boton("Agregar ejercicios", { e.elegidos = emptyList(); e.ir(Destino.Elegir(dia.id)) }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
}

/** Los ejercicios de un día: qué se hace, con cuánto, y el asa para ordenarlos. Las superseries van con el riel. */
@Composable
internal fun DiaDelPrograma(dia: Plantilla, semana: Int?, ejercicios: Map<String, Ejercicio>, kilos: Map<String, Map<Int, Double>>, alTocar: (String) -> Unit, alMover: (Int, Int) -> Unit) {
    val bloques = Orden.bloques(dia.slots)
    val atados = bloques.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    ListaOrdenable(dia.slots.withIndex().toList(), { it.value.id }, alMover) { (j, s), asa ->
        val ej = ejercicios[s.ejercicioId]
        val linea = Periodizacion.de(s, semana)
        val atado = bloques[j] in atados
        FilaLista(
            ej?.nombre ?: "?",
            if (linea.isBlank()) "esta semana no se hace" else Escritura.resumen(linea, kilos[s.id].orEmpty(), ej?.corporal ?: false),
            alTocar = { alTocar(s.id) }, modifier = if (atado) Modifier.riel() else Modifier,
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Esp.x1)) {
                if (atado && !s.superserie) Insignia("superserie")
                if (ej != null && Mixtas.de(ej, linea, ejercicios) != null) Insignia("mixtas", fuerte = true)
                if (s.opcional == true) Insignia("salteable", contorno = true)
            }
            asa()
        }
    }
}

private fun Estado.agregarDia() {
    cambiarPrograma { p ->
        dia = p.plantillas.size
        val usados = p.plantillas.map { it.nombre }
        p.copy(plantillas = p.plantillas + Plantilla(nuevoId(), (p.plantillas.size + 1..99).map { "Día $it" }.first { it !in usados }, emptyList()))
    }
}

/** Los tres puntos de Programa: solo lo del día a la vista. */
@Composable
internal fun MenuDia(e: Estado, id: String) {
    val p = e.programaEnEdicion() ?: return
    val i = p.plantillas.indexOfFirst { it.id == id }
    val dia = p.plantillas.getOrNull(i) ?: return
    Texto(dia.nombre, Tipo.titulo)
    Rotulado("nombre del día") {
        var t by remember(id) { mutableStateOf(dia.nombre) }
        CampoTexto(t, { v -> t = v; if (v.isNotBlank()) e.cambiarPrograma { it.conDia(id) { d -> d.copy(nombre = v.trim()) } } })
    }
    if (p.fijos == true) Rotulado("se entrena los") { DiasSemana(dia.dias.orEmpty()) { v -> e.cambiarPrograma { it.conDia(id) { d -> d.copy(dias = v) } } } }
    if (p.plantillas.size > 1) {
        fun mover(d: Int) {
            if (i + d !in p.plantillas.indices) return
            e.cambiarPrograma { it.copy(plantillas = it.plantillas.toMutableList().apply { add(i + d, removeAt(i)) }) }
            e.dia = i + d
        }
        Rotulado("${i + 1}º de ${p.plantillas.size} días") { GrupoBotones(listOf("Mover antes" to { mover(-1) }.takeIf { i > 0 }, "Mover después" to { mover(1) }.takeIf { i < p.plantillas.lastIndex })) }
    }
    Boton("Borrar día", {
        e.hoja = null
        e.quitar("Borraste ${dia.nombre}.") { it.copy(plantillas = it.plantillas.filter { d -> d.id != id }) }
        e.dia = maxOf(0, i - 1)
    }, Variante.PELIGRO, icono = Iconos.Cerrar, modifier = Modifier.fillMaxWidth())
}
