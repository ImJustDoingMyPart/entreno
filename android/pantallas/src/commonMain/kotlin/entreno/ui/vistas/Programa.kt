package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import entreno.nucleo.Escritura
import entreno.nucleo.Mixtas
import entreno.nucleo.Periodizacion
import entreno.nucleo.Posturas
import entreno.nucleo.Plantilla
import entreno.nucleo.Programa
import entreno.nucleo.Slot
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.GrupoBotones
import entreno.ui.piezas.Icono
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Pestanas
import entreno.ui.piezas.Portada
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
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

internal fun <T> List<T>.movido(i: Int, d: Int): List<T> {
    val j = i + d
    if (i !in indices || j !in indices) return this
    return toMutableList().also { it[i] = this[j]; it[j] = this[i] }
}

/** El programa activo: un día por pestaña y sus ejercicios. */
@Composable
fun Programa(e: Estado) {
    val p = e.programaEnEdicion()
    val ejercicios by e.ejercicios.collectAsState()
    if (p == null) {
        Portada("Programa")
        Texto("Todavía no hay ninguno. Se puede armar acá o traer de un archivo.", tenue = true)
        Boton("Crear programa", { e.guardarPrograma(Programa(nuevoId(), "Mi programa", true, listOf(Plantilla(nuevoId(), "Día 1", emptyList())))) }, Variante.PRIMARIO, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        Boton("Importar rutina", { e.plataforma.elegirRespaldo() }, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
        return
    }
    val i = e.dia.coerceIn(0, maxOf(0, p.plantillas.lastIndex))
    Portada("Programa", p.nombre) { Boton("", { e.hoja = { MenuPrograma(e) } }, Variante.PLANO, icono = Iconos.Opciones) }
    val dia = p.plantillas.getOrNull(i)
    if (dia == null) {
        Boton("Agregar día", { e.agregarDia() }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        return
    }
    Pestanas(p.plantillas.map { it.nombre }, i, { e.dia = it })
    ElegirSemana(e, p)
    val semana = e.semanaDe(p)
    if (dia.slots.isNotEmpty()) Grupo(dia.slots) { s ->
        val abrir = { e.ir(Destino.Slot(dia.id, s.id)) }
        val linea = Periodizacion.de(s, semana)
        FilaLista(ejercicios[s.ejercicioId]?.nombre ?: "?", if (linea.isBlank()) "esta semana no se hace" else Escritura.enPalabras(linea), alTocar = abrir) {
            if (ejercicios[s.ejercicioId]?.let { Mixtas.de(it, linea, ejercicios) } != null) Insignia("mixtas", fuerte = true)
            if (s.superserie) Insignia("superserie")
            if (s.opcional == true) Insignia("salteable", contorno = true)
            Icono(Iconos.Siguiente, tenue = true)
        }
    }
    Boton(
        "Agregar ejercicio",
        {
            e.hoja = {
                ElegirEjercicio(e, para = null) { id ->
                    val s = Slot(nuevoId(), id, Posturas.inicial(id, ejercicios), false)
                    e.cambiarPrograma { it.conDia(dia.id) { d -> d.copy(slots = d.slots + s) } }
                    e.hoja = null
                    e.ir(Destino.Slot(dia.id, s.id))
                }
            }
        },
        icono = Iconos.Mas, modifier = Modifier.fillMaxWidth(),
    )
}

private fun Estado.agregarDia() = cambiarPrograma { p ->
    dia = p.plantillas.size
    p.copy(plantillas = p.plantillas + Plantilla(nuevoId(), "Día ${p.plantillas.size + 1}", emptyList()))
}

/** Los tres puntos de Programa: nombres, orden y días, y lo que cuelga del programa. */
@Composable
internal fun MenuPrograma(e: Estado) {
    val p = e.programaEnEdicion() ?: return
    val i = e.dia.coerceIn(0, maxOf(0, p.plantillas.lastIndex))
    val dia = p.plantillas.getOrNull(i)
    var borrando by remember(dia?.id) { mutableStateOf(false) }
    Texto("Programa", Tipo.titulo)
    Rotulado("nombre del bloque") {
        var t by remember(p.id) { mutableStateOf(p.nombre) }
        CampoTexto(t, { v -> t = v; e.cambiarPrograma { it.copy(nombre = v) } })
    }
    val juntado = remember(p) { Periodizacion.juntar(p) }
    if (juntado != null) {
        JuntarSemanas(juntado) { e.hoja = null; e.juntarSemanas(juntado) }
    } else {
        Numero("semanas del ciclo", (p.semanas ?: 1).toDouble(), 1.0) { v ->
            v?.toInt()?.takeIf { it in 1..Periodizacion.MAX_SEMANAS }?.let { n -> e.cambiarPrograma { it.copy(semanas = n.takeIf { n > 1 }) } }
        }
        Texto(if (p.semanas == null) "Con más de una, las series de cada ejercicio pueden cambiar semana a semana." else "Una semana es una vuelta a todos los días. Después de la última se vuelve a la primera.", Tipo.chico, tenue = true)
    }
    if (dia != null) {
        Rotulado("nombre del día") {
            var t by remember(dia.id) { mutableStateOf(dia.nombre) }
            CampoTexto(t, { v -> t = v; e.cambiarPrograma { it.conDia(dia.id) { d -> d.copy(nombre = v) } } })
        }
        fun mover(d: Int) {
            if (i + d !in p.plantillas.indices) return
            e.cambiarPrograma { it.copy(plantillas = it.plantillas.movido(i, d)) }
            e.dia = i + d
        }
        Acciones {
            GrupoBotones(listOf<Pair<String, () -> Unit>>("Día antes" to { mover(-1) }, "Día después" to { mover(1) }))
            Boton(if (borrando) "Confirmar" else "Borrar día", {
                if (!borrando) borrando = true
                else {
                    e.cambiarPrograma { it.copy(plantillas = it.plantillas.filter { d -> d.id != dia.id }) }
                    e.dia = maxOf(0, i - 1)
                }
            }, Variante.PELIGRO, chico = true, icono = Iconos.Cerrar)
        }
    }
    Boton("Agregar día", { e.agregarDia() }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    Grupo(
        listOf(
            Triple("Ejercicios", "crear, editar y archivar", Destino.Ejercicios),
            Triple("Opciones del programa", "qué se puede poner en un ejercicio", Destino.Opciones),
            Triple("Notación", "cómo se escribe cada cosa", Destino.Notacion),
        ),
    ) { (t, d, a) -> Entrar(t, d) { e.hoja = null; e.ir(a) } }
    val todos by e.programas.collectAsState()
    if (todos.size > 1) Rotulado("rutina en uso") {
        Grupo(todos) { x -> Opcion(Eleccion(x.nombre, cuantosDias(x), x.id == p.id) { e.hoja = null; if (x.id != p.id) e.usarPrograma(x.id) }) }
    }
    Boton("Importar rutina", { e.hoja = null; e.plataforma.elegirRespaldo() }, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
}
