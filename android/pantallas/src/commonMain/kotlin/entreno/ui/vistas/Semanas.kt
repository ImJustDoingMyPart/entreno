package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Carga
import entreno.nucleo.Ejercicio
import entreno.nucleo.Escritura
import entreno.nucleo.Notacion
import entreno.nucleo.Periodizacion
import entreno.nucleo.Programa
import entreno.nucleo.Resultado
import entreno.nucleo.fmt
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo as Lista
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Item
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

/** Arma todas las semanas de un ejercicio a partir de la primera. Después cada una se puede retocar. */
@Composable
internal fun HojaAvance(e: Estado, d: Destino.Slot) {
    val p = e.programaEnEdicion() ?: return
    val total = p.semanas ?: return
    val ejercicios by e.ejercicios.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val s = p.plantillas.find { it.id == d.dia }?.slots?.find { it.id == d.slot } ?: return
    var a by remember { mutableStateOf(Periodizacion.Avance(series = 1, descarga = total > 2)) }
    FormaAvance(ejercicios[s.ejercicioId]?.nombre ?: "?", s.prescripcion, total, a, ajustes.incremento, { a = it }, { e.hoja = null }) { semanas ->
        e.cambiarPrograma { it.conSlot(d.dia, d.slot) { x -> Periodizacion.aplicar(x, semanas) } }
        e.hoja = null
    }
}

/** El cuerpo de la hoja, sin estado: lo usa también el muestrario. */
@Composable
internal fun FormaAvance(
    nombre: String,
    primera: String,
    total: Int,
    a: Periodizacion.Avance,
    incremento: Double,
    alCambiar: (Periodizacion.Avance) -> Unit,
    alCancelar: () -> Unit,
    alAplicar: (List<String>) -> Unit,
) {
    val grupos = (Notacion.interpretar(primera) as? Resultado.Ok)?.valor?.grupos.orEmpty()
    val sostenida = grupos.any { it.segundos == true }
    val carga = grupos.firstNotNullOfOrNull { g -> g.carga.takeIf { it is Carga.Kg || it is Carga.Pct } }
    val semanas = Periodizacion.generar(primera, total, a, incremento)
    Column {
        Texto(nombre, Tipo.chico, tenue = true)
        Texto("Avance por semana", Tipo.titulo)
        Texto("Cuánto cambia cada semana respecto de la anterior. Se pueden combinar, y un número negativo baja.", Tipo.chico, tenue = true)
    }
    Fila {
        Numero("series", a.series.toDouble(), 1.0, Modifier.weight(1f)) { v -> alCambiar(a.copy(series = v?.toInt() ?: 0)) }
        Numero(if (sostenida) "segundos" else "repeticiones", a.reps.toDouble(), if (sostenida) 5.0 else 1.0, Modifier.weight(1f)) { v -> alCambiar(a.copy(reps = v?.toInt() ?: 0)) }
    }
    Fila {
        Numero("esfuerzo (RPE)", a.rpe, 0.5, Modifier.weight(1f)) { v -> alCambiar(a.copy(rpe = v ?: 0.0)) }
        if (carga != null) Numero(if (carga is Carga.Kg) "kilos" else "% del máximo", a.carga, 2.5, Modifier.weight(1f)) { v -> alCambiar(a.copy(carga = v ?: 0.0)) }
    }
    if (carga == null && !sostenida) Texto("El peso no está fijado: la app lo sube cuando completás las series, también si suman.", Tipo.chico, tenue = true)
    Interruptor("La última semana es de descarga", a.descarga, { alCambiar(a.copy(descarga = it)) })
    Lista(semanas.mapIndexed { i, x -> i to x }) { (i, x) -> FilaLista("Semana ${i + 1}", conEsfuerzo(x)) }
    Texto("Reemplaza lo que haya en cada semana.", Tipo.chico, tenue = true)
    Acciones {
        Boton("Cancelar", alCancelar, Variante.PLANO)
        Boton("Aplicar", { alAplicar(semanas) }, Variante.PRIMARIO, icono = Iconos.Hecho)
    }
}

/** La línea en palabras con el esfuerzo, que es de lo que más cambia entre semanas. */
private fun conEsfuerzo(linea: String): String = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor?.grupos?.joinToString(" y ") { g ->
    listOfNotNull(
        Escritura.cuantas(g),
        Escritura.peso(g.carga),
        g.rpe?.let { "esfuerzo " + if (it.min == it.max) fmt(it.min) else "${fmt(it.min)} a ${fmt(it.max)}" },
    ).joinToString(", ")
} ?: linea

/** Elegir otra semana desde Hoy: repetir una, o adelantar la descarga. La rotación sigue desde ahí. */
@Composable
internal fun HojaSemana(total: Int, elegida: Int, toca: Int, alElegir: (Int) -> Unit) {
    Texto("Semana", Tipo.titulo)
    Texto("El programa sigue desde la que elijas.", Tipo.chico, tenue = true)
    Lista((1..total).toList()) { n -> Opcion(Eleccion("Semana $n", if (n == toca) "la que toca" else null, n == elegida) { alElegir(n) }) }
}

/** Para un programa con una copia de cada día por semana. Sale en el menú de Programa y, si no hay duda, en Hoy. */
@Composable
internal fun JuntarSemanas(j: Periodizacion.Juntado, alJuntar: () -> Unit) {
    val dias = j.programa.plantillas.size
    Texto("Este programa repite los mismos $dias días ${j.programa.semanas} veces. Se pueden juntar en $dias días con ${j.programa.semanas} semanas. Lo ya entrenado se conserva y seguís donde ibas.", Tipo.chico, tenue = true)
    Boton("Juntar en semanas", alJuntar, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
}

/** Al empezar un ciclo: qué cargas conviene subir, con lo hecho en el que cerró. */
@Composable
internal fun CierreCiclo(e: Estado, p: Programa, ciclo: Int, l: List<Periodizacion.Subida>, ejercicios: Map<String, Ejercicio>) =
    FormaCierre(ciclo, l, ejercicios) { e.revisarCiclo(p, ciclo, it) }

@Composable
internal fun FormaCierre(ciclo: Int, l: List<Periodizacion.Subida>, ejercicios: Map<String, Ejercicio>, alResponder: (List<Periodizacion.Subida>) -> Unit) = Caja {
    Texto("Terminaste el ciclo ${ciclo - 1}", Tipo.titulo)
    if (l.isEmpty()) {
        Texto("Empieza el ciclo $ciclo en la semana 1. No hay cargas fijas para subir: el peso sale de lo que venís haciendo.", Tipo.chico, tenue = true)
        Boton("Entendido", { alResponder(emptyList()) }, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
        return@Caja
    }
    Texto("Para el ciclo $ciclo se puede subir:", Tipo.chico, tenue = true)
    for (u in l) Item(
        ejercicios[u.ejercicioId]?.nombre ?: "?",
        if (u.slotId == null) "máximo de referencia: de ${fmt(u.de!!)} a ${fmt(u.a!!)} kg" else "${fmt(u.suma)} kg más en todas las semanas",
    )
    Acciones {
        Boton("Dejar igual", { alResponder(emptyList()) }, Variante.PLANO)
        Boton("Subir", { alResponder(l) }, Variante.PRIMARIO, icono = Iconos.Sube)
    }
}
