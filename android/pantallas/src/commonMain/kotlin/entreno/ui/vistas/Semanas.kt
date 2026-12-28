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
import entreno.nucleo.Carga
import entreno.nucleo.Ejercicio
import entreno.nucleo.Escritura
import entreno.nucleo.Notacion
import entreno.nucleo.Periodizacion
import entreno.nucleo.Programa
import entreno.nucleo.Resultado
import entreno.nucleo.Slot
import entreno.nucleo.fmt
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo as Lista
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Item
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

/** Lo que dice la fila "Progresión" de un ejercicio: qué sube y cada cuánto. */
internal fun progresion(s: Slot, total: Int?, ej: Ejercicio?, incremento: Double): String {
    if (total != null) {
        val l = (1..total).map { Periodizacion.de(s, it) }
        val a = Periodizacion.leer(l, incremento) ?: return "Cada semana, escrita a mano"
        if (a != Periodizacion.Avance()) return Periodizacion.resumen(a, l[0])
    }
    return Periodizacion.automatica(ej, s.prescripcion, incremento)
}

/** Qué sube en un ejercicio: solo, de una sesión a la otra, o lo que se tilde para cada semana. */
@Composable
internal fun HojaProgresion(e: Estado, d: Destino.Slot) {
    val p = e.programaEnEdicion() ?: return
    val ejercicios by e.ejercicios.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val dia = p.plantillas.find { it.id == d.dia } ?: return
    val s = dia.slots.find { it.id == d.slot } ?: return
    // Los de la primera semana, que es desde donde se suma.
    val kilos = remember(d) { kilosDelDia(p, dia, p.semanas?.let { 1 }, ejercicios, sesiones, ajustes, e.ahora())[d.slot].orEmpty() }
    val ej = ejercicios[s.ejercicioId]
    val escritas = p.semanas?.let { n -> (1..n).map { Periodizacion.de(s, it) } }
    val actual = if (escritas == null) Periodizacion.Avance() else Periodizacion.leer(escritas, ajustes.incremento)
    FormaProgresion(ej, s.prescripcion, p.semanas, actual, kilos, ajustes.incremento, { e.hoja = null }) { semanas ->
        e.cambiarPrograma { x ->
            (if (semanas != null && x.semanas == null) x.copy(semanas = semanas.size) else x)
                .conSlot(d.dia, d.slot) { if (semanas == null) it.copy(semanas = null) else Periodizacion.aplicar(it, semanas) }
        }
        e.hoja = null
    }
}

private const val SEMANAS = 4

/** El cuerpo de la hoja, sin la base: lo usa también el muestrario. `actual` null: las semanas están escritas a mano. */
@Composable
internal fun FormaProgresion(
    ej: Ejercicio?,
    primera: String,
    semanasRutina: Int?,
    actual: Periodizacion.Avance?,
    kilos: Map<Int, Double>,
    incremento: Double,
    alCancelar: () -> Unit,
    alGuardar: (List<String>?) -> Unit,
) {
    val grupos = (Notacion.interpretar(primera) as? Resultado.Ok)?.valor?.grupos.orEmpty()
    val sostenida = grupos.any { it.segundos == true }
    val escrita = grupos.firstNotNullOfOrNull { g -> g.carga.takeIf { it is Carga.Kg || it is Carga.Pct } }
    var porSemana by remember { mutableStateOf(actual != Periodizacion.Avance()) }
    var a by remember { mutableStateOf(actual ?: Periodizacion.Avance()) }
    var total by remember { mutableStateOf(semanasRutina ?: SEMANAS) }
    // Lo tildado va aparte del número: pasar por cero camino a un negativo no lo destilda.
    var tildado by remember { mutableStateOf(buildSet { if (a.carga != 0.0) add("peso"); if (a.series != 0) add("series"); if (a.reps != 0) add("reps"); if (a.rpe != 0.0) add("rpe") }) }
    var desde by remember { mutableStateOf(kilos[0]) }
    fun tildar(que: String, si: Boolean, x: Periodizacion.Avance) { tildado = if (si) tildado + que else tildado - que; a = x }

    val pesoNuevo = "peso" in tildado && escrita == null
    val linea = if (pesoNuevo) desde?.let { Periodizacion.conKilos(primera, kilos, it) } ?: primera else primera
    val semanas = Periodizacion.generar(linea, total, a, incremento)

    Column {
        Texto(ej?.nombre ?: "?", Tipo.chico, tenue = true)
        Texto("Progresión", Tipo.titulo)
    }
    Lista(
        listOf(
            Eleccion("De una sesión a la otra", Periodizacion.automatica(ej, primera, incremento), !porSemana) { porSemana = false },
            Eleccion("Por semana", "Sube lo que tildes, todas las semanas", porSemana) { porSemana = true },
        ),
    ) { Opcion(it) }
    if (actual == null) AvisoCaja("Las semanas de este ejercicio están escritas a mano. Al guardar se reemplazan.")

    if (porSemana) {
        if (semanasRutina == null) Column(verticalArrangement = Arrangement.spacedBy(Esp.x1)) {
            Numero("semanas", total.toDouble(), 1.0) { v -> v?.toInt()?.takeIf { it in 2..Periodizacion.MAX_SEMANAS }?.let { total = it } }
            Texto("Vale para toda la rutina. Los otros ejercicios siguen igual.", Tipo.chico, tenue = true)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Esp.x2)) {
            if (escrita != null || (!sostenida && ej?.pidePeso != false)) {
                Interruptor("Peso", "peso" in tildado, { tildar("peso", it, a.copy(carga = if (it) incremento else 0.0)) })
                if ("peso" in tildado) {
                    Fila {
                        if (escrita == null) Numero("kilos, semana 1", desde, incremento, Modifier.weight(1f)) { desde = it }
                        Numero(if (escrita is Carga.Pct) "% por semana" else "kilos por semana", a.carga, if (escrita is Carga.Pct) 2.5 else incremento, Modifier.weight(1f)) { v -> a = a.copy(carga = v ?: 0.0) }
                    }
                    if (escrita == null) Texto("El peso queda fijo por semana: la app deja de ajustarlo según tus sesiones.", Tipo.chico, tenue = true)
                }
            }
            if (grupos.lastOrNull()?.tiempo == null) {
                Interruptor("Series", "series" in tildado, { tildar("series", it, a.copy(series = if (it) 1 else 0)) })
                if ("series" in tildado) Numero("series por semana", a.series.toDouble(), 1.0) { v -> a = a.copy(series = v?.toInt() ?: 0) }
            }
            if (grupos.any { it.reps != null }) {
                val salto = if (sostenida) 5 else 1
                Interruptor(if (sostenida) "Segundos" else "Repeticiones", "reps" in tildado, { tildar("reps", it, a.copy(reps = if (it) salto else 0)) })
                if ("reps" in tildado) Numero(if (sostenida) "segundos por semana" else "repeticiones por semana", a.reps.toDouble(), salto.toDouble()) { v -> a = a.copy(reps = v?.toInt() ?: 0) }
            }
            if (grupos.any { it.rpe != null }) {
                Interruptor("Esfuerzo (RPE)", "rpe" in tildado, { tildar("rpe", it, a.copy(rpe = if (it) 0.5 else 0.0)) })
                if ("rpe" in tildado) Numero("RPE por semana", a.rpe, 0.5) { v -> a = a.copy(rpe = v ?: 0.0) }
            }
            Interruptor("Descarga en la última", a.descarga, { a = a.copy(descarga = it) })
            if (a.descarga) Texto("La mitad de las series, con menos esfuerzo y 10 % menos de peso.", Tipo.chico, tenue = true)
        }
        if (escrita == null && !pesoNuevo && !sostenida && ej?.pidePeso != false) Texto("El peso lo sigue ajustando la app.", Tipo.chico, tenue = true)
        Lista(semanas.mapIndexed { i, x -> i to x }) { (i, x) -> FilaLista("Semana ${i + 1}", conEsfuerzo(x)) }
    }
    val falta = porSemana && (a == Periodizacion.Avance() || (pesoNuevo && desde == null))
    Acciones {
        Boton("Cancelar", alCancelar, Variante.PLANO)
        Boton("Guardar", { alGuardar(semanas.takeIf { porSemana }) }, Variante.PRIMARIO, activo = !falta, icono = Iconos.Hecho)
    }
}

/** La línea en palabras con el esfuerzo, que es de lo que más cambia entre semanas. */
private fun conEsfuerzo(linea: String): String = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor?.grupos?.joinToString(" y ") { g ->
    listOfNotNull(
        Escritura.cuantas(g),
        Escritura.peso(g.carga),
        Escritura.rpe(g.rpe),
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
