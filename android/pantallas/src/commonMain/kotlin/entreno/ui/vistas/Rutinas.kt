package entreno.ui.vistas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Calendario
import entreno.nucleo.Ejercicio
import entreno.nucleo.Periodizacion
import entreno.nucleo.Plantilla
import entreno.nucleo.Programa
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.DiasSemana
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Icono
import entreno.ui.piezas.ListaOrdenable
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

internal fun rutinaNueva(nombre: String) = Programa(nuevoId(), nombre, true, listOf(Plantilla(nuevoId(), "Día 1", emptyList())))

/** Otra igual, que arranca de cero. Los lugares conservan su id: las cargas siguen desde lo ya hecho. */
private fun Programa.duplicada() = copy(id = nuevoId(), nombre = "$nombre (copia)", activo = false, revisado = null, plantillas = plantillas.map { it.copy(id = nuevoId()) })

private fun detalle(p: Programa) = cuantosDias(p) + if (p.fijos == true) ", en días fijos" else ", en rotación"

/** Las rutinas y lo que vale para cualquiera de ellas. Se llega tocando el nombre de la que está en uso. */
@Composable
fun PantallaRutinas(e: Estado) {
    val enUso = e.programaEnEdicion()
    val todas by e.programas.collectAsState()
    Cabecera("Rutinas", null, { e.volver() })
    @Composable
    fun fila(p: Programa) = FilaLista(p.nombre, detalle(p), alTocar = { e.hoja = { MenuRutina(e, p.id) } }) { Icono(Iconos.Opciones, tenue = true) }
    if (enUso != null) Seccion("En uso") { Grupo(listOf(enUso)) { fila(it) } }
    val otras = todas.filter { it.id != enUso?.id }.sortedBy { it.nombre }
    if (otras.isNotEmpty()) Seccion("Guardadas") { Grupo(otras) { fila(it) } }
    Boton("Rutina nueva", { e.agregarRutina(rutinaNueva("Rutina nueva"), usar = true) }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    Boton("Importar rutina", { e.plataforma.elegirRespaldo() }, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
    Boton("Armar con una IA", { e.hoja = { HojaIA(e) } }, icono = Iconos.Duplicar, modifier = Modifier.fillMaxWidth())
    Seccion("Para todas") {
        Grupo(
            listOf(
                Triple("Ejercicios", "crear, editar y archivar", Destino.Ejercicios),
                Triple("Opciones del programa", "qué se puede poner en un ejercicio", Destino.Opciones),
                Triple("Notación", "cómo se escribe cada cosa", Destino.Notacion),
            ),
        ) { (t, d, a) -> Entrar(t, d) { e.ir(a) } }
    }
}

/** Los tres puntos de una rutina. */
@Composable
internal fun MenuRutina(e: Estado, id: String) {
    val p = e.rutina(id) ?: return
    val enUso = e.programaEnEdicion()?.id == id
    var borrando by remember(id) { mutableStateOf(false) }
    Texto("Rutina", Tipo.titulo)
    Rotulado("nombre") {
        var t by remember(id) { mutableStateOf(p.nombre) }
        CampoTexto(t, { v -> t = v; if (v.isNotBlank()) e.cambiarRutina(id) { it.copy(nombre = v.trim()) } })
    }
    val juntado = remember(p) { if (enUso) Periodizacion.juntar(p) else null }
    if (juntado != null) JuntarSemanas(juntado) { e.hoja = null; e.juntarSemanas(juntado) }
    else Column(verticalArrangement = Arrangement.spacedBy(Esp.x2)) {
        Numero("semanas del ciclo", (p.semanas ?: 1).toDouble(), 1.0) { v ->
            v?.toInt()?.takeIf { it in 1..Periodizacion.MAX_SEMANAS }?.let { n -> e.cambiarRutina(id) { it.copy(semanas = n.takeIf { n > 1 }) } }
        }
        Texto(
            if (p.semanas == null) "Con más de una, las series de cada ejercicio pueden cambiar semana a semana. Qué sube se elige en cada ejercicio, en Progresión."
            else if (p.fijos == true) "Cambia los lunes, si en la última se entrenó. Después de la última se vuelve a la primera."
            else "Una semana es una vuelta a todos los días. Después de la última se vuelve a la primera.",
            Tipo.chico, tenue = true,
        )
    }
    Grupo(listOf(0)) { Entrar("Días de entrenamiento", if (p.fijos == true) "en días fijos" else "en rotación") { e.hoja = null; e.ir(Destino.Cuando(id)) } }
    if (!enUso) Boton("Usar esta rutina", { e.hoja = null; e.usarPrograma(id) }, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
    Boton("Duplicar", { e.hoja = null; e.agregarRutina(p.duplicada(), usar = false) }, icono = Iconos.Duplicar, modifier = Modifier.fillMaxWidth())
    if (!enUso) {
        Boton(if (borrando) "Sí, borrarla" else "Borrar", { if (borrando) { e.hoja = null; e.borrarRutina(id) } else borrando = true }, Variante.PELIGRO, icono = Iconos.Cerrar, modifier = Modifier.fillMaxWidth())
        if (borrando) Texto("No se puede deshacer. Lo que entrenaste con ella queda en el historial.", Tipo.chico, tenue = true)
    }
}

/** Un reparto de arranque, para no empezar con la semana vacía. */
private val REPARTO = mapOf(1 to listOf(1), 2 to listOf(1, 4), 3 to listOf(1, 3, 5), 4 to listOf(1, 2, 4, 5), 5 to listOf(1, 2, 3, 4, 5), 6 to listOf(1, 2, 3, 4, 5, 6))

internal fun Programa.enDiasFijos(): Programa {
    val reparto = REPARTO[plantillas.size] ?: (1..7).toList()
    return copy(fijos = true, plantillas = if (plantillas.any { !it.dias.isNullOrEmpty() }) plantillas else plantillas.mapIndexed { i, d -> d.copy(dias = listOfNotNull(reparto.getOrNull(i))) })
}

@Composable
fun PantallaCuando(e: Estado, d: Destino.Cuando) {
    val p = e.rutina(d.programa) ?: return
    val ejercicios by e.ejercicios.collectAsState()
    Cabecera("Días de entrenamiento", p.nombre, { e.volver() })
    FormaCuando(p, ejercicios) { f -> e.cambiarRutina(p.id, f) }
}

@Composable
internal fun FormaCuando(p: Programa, ejercicios: Map<String, Ejercicio>, alCambiar: ((Programa) -> Programa) -> Unit) {
    val fijos = p.fijos == true
    Grupo(
        listOf(
            Eleccion("En rotación", "El próximo es siempre el que sigue, el día que puedas.", !fijos) { alCambiar { it.copy(fijos = null) } },
            Eleccion("En días fijos", "Cada día de la rutina, en los días de la semana que elijas.", fijos) { alCambiar { it.enDiasFijos() } },
        ),
    ) { Opcion(it) }
    fun lleva(d: Plantilla) = d.slots.take(3).mapNotNull { ejercicios[it.ejercicioId]?.nombre }.joinToString(", ") + if (d.slots.size > 3) "…" else ""
    if (fijos) {
        for (d in p.plantillas) Seccion(d.nombre) {
            lleva(d).ifEmpty { null }?.let { Texto(it, Tipo.chico, tenue = true) }
            DiasSemana(d.dias.orEmpty()) { dias -> alCambiar { it.conDia(d.id) { x -> x.copy(dias = dias) } } }
        }
        Texto("Un día puede ir varias veces por semana, y dos pueden caer juntos. Lo que quede sin hacer se ofrece en Hoy hasta el domingo.", Tipo.chico, tenue = true)
    } else {
        ListaOrdenable(p.plantillas, { it.id }, { de, a -> alCambiar { it.copy(plantillas = it.plantillas.toMutableList().apply { add(a, removeAt(de)) }) } }) { d, asa ->
            FilaLista(d.nombre, lleva(d).ifEmpty { null }) { asa() }
        }
        Texto("Después del último se vuelve al primero. Si pasan días sin entrenar, seguís donde ibas.", Tipo.chico, tenue = true)
    }
}
