package entreno.ui.vistas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Catalogo
import entreno.nucleo.Clase
import entreno.nucleo.Ejercicio
import entreno.nucleo.Periodizacion
import entreno.nucleo.Slot
import entreno.nucleo.Variantes
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Ficha
import entreno.ui.piezas.Fichas
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Icono
import entreno.ui.piezas.Marca
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

private const val EN_USO = "En tu rutina"

/**
 * Elegir ejercicios: los de la rutina primero y después todo lo demás, guardado o del catálogo, por grupo. Para
 * un día se marcan varios; para reemplazar uno alcanza con tocarlo. La lista se desliza sola, así lo de arriba y
 * el botón quedan siempre a la vista.
 */
@Composable
fun PantallaElegir(e: Estado, d: Destino.Elegir) {
    val p = e.programaEnEdicion()
    val todos by e.ejercicios.collectAsState()
    val dia = p?.plantillas?.find { it.id == d.dia }
    if (p == null || dia == null) {
        Cabecera("Ejercicios", "ese día ya no está", { e.volver() })
        return
    }
    val enUso = remember(p) { p.plantillas.flatMap { it.slots }.map { it.ejercicioId }.toSet() }
    val opciones = remember(todos) { Catalogo.elegibles(todos) }
    val elegidos = e.elegidos

    FormaElegir(
        titulo = if (d.slot == null) "Agregar a ${dia.nombre}" else "Cambiar ejercicio",
        opciones, enUso, elegidos.takeIf { d.slot == null },
        alVolver = { e.volver() },
        alTocar = { id ->
            if (d.slot == null) e.elegidos = if (id in elegidos) elegidos - id else elegidos + id
            else {
                e.reemplazar(d, id, todos)
                e.volver()
            }
        },
        alAgregar = {
            e.agregarAlDia(d.dia, elegidos, todos)
            e.volver()
        },
        alCrear = { e.ir(Destino.EditarEjercicio(null, d)) },
    )
}

/** Los del catálogo se guardan recién acá, al usarse. */
private fun Estado.guardarNuevos(ids: List<String>, todos: Map<String, Ejercicio>) {
    val nuevos = Catalogo.TODO.map { it.ejercicio }.filter { it.id in ids && it.id !in todos }
    if (nuevos.isNotEmpty()) guardarEjercicios(nuevos)
}

internal fun Estado.agregarAlDia(dia: String, ids: List<String>, todos: Map<String, Ejercicio>) {
    guardarNuevos(ids, todos)
    cambiarPrograma { it.conDia(dia) { x -> x.copy(slots = x.slots + ids.map { id -> Slot(nuevoId(), id, Catalogo.inicial(id, todos), false) }) } }
    elegidos = emptyList()
}

internal fun Estado.reemplazar(d: Destino.Elegir, id: String, todos: Map<String, Ejercicio>) {
    guardarNuevos(listOf(id), todos)
    cambiarPrograma { it.conSlot(d.dia, d.slot!!) { x -> Periodizacion.enTodas(x) { linea -> Catalogo.alCambiar(x.copy(prescripcion = linea), id, todos) }.copy(ejercicioId = id) } }
}

/** `elegidos` null: se elige uno solo y no hay botón de agregar. */
@Composable
internal fun FormaElegir(
    titulo: String,
    opciones: List<Catalogo.Opcion>,
    enUso: Set<String>,
    elegidos: List<String>?,
    alVolver: () -> Unit,
    alTocar: (String) -> Unit,
    alAgregar: () -> Unit,
    alCrear: () -> Unit,
    empieza: String = "",
) {
    var busca by remember { mutableStateOf(empieza) }
    // Sin elegir ninguno se ven todos; `Tipo` envuelve la clase porque en fuerza es null.
    var tipo by remember { mutableStateOf<Filtro?>(null) }
    val lista = rememberScrollState()
    LaunchedEffect(busca, tipo) { lista.scrollTo(0) }
    val tipos = remember(opciones) { opciones.map { Filtro(it.ejercicio.clase) }.distinct().sortedBy { it.clase?.ordinal ?: -1 } }
    val vistas = remember(opciones, busca, tipo, enUso) {
        opciones.filter { o ->
            (tipo == null || o.ejercicio.clase == tipo!!.clase) && (busca.isBlank() || o.coincide(busca)) &&
                // A una pausa o unos pines se llega tildando en la raíz: aparte solo si ya se usa o se la busca.
                (busca.isNotBlank() || o.ejercicio.id in enUso || !Variantes.soloCasillas(o.ejercicio))
        }.groupBy { if (it.ejercicio.id in enUso) EN_USO else it.grupo }.entries.sortedBy { if (it.key == EN_USO) -1 else Catalogo.GRUPOS.indexOf(it.key) }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Esp.x3)) {
        Cabecera(titulo, null, alVolver)
        CampoTexto(busca, { busca = it }, pista = "Buscar por nombre o músculo")
        Fichas {
            Ficha("Todos", if (tipo == null) Marca.SI else Marca.NO) { tipo = null }
            for (t in tipos) Ficha(Catalogo.nombre(t.clase), if (tipo == t) Marca.SI else Marca.NO) { tipo = t }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(lista), verticalArrangement = Arrangement.spacedBy(Esp.x3)) {
            if (vistas.isEmpty()) Texto("No hay ninguno con ese nombre. Se puede crear.", Tipo.chico, tenue = true)
            for ((grupo, l) in vistas) Seccion(grupo) {
                Grupo(l) { o ->
                    val si = elegidos != null && o.ejercicio.id in elegidos
                    FilaLista(o.ejercicio.nombre, o.detalle, alTocar = { alTocar(o.ejercicio.id) }) {
                        if (elegidos == null) Icono(Iconos.Siguiente, tenue = true) else Icono(if (si) Iconos.Resuelta else Iconos.Pendiente, tenue = !si)
                    }
                }
            }
        }
        if (elegidos != null) Boton(if (elegidos.isEmpty()) "Agregar" else "Agregar ${elegidos.size}", alAgregar, Variante.PRIMARIO, activo = elegidos.isNotEmpty(), icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        Boton("Crear uno que no está", alCrear, if (elegidos == null) Variante.NORMAL else Variante.PLANO, modifier = Modifier.fillMaxWidth())
    }
}

private data class Filtro(val clase: Clase?)
