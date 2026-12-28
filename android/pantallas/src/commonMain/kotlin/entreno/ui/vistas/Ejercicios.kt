package entreno.ui.vistas

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Catalogo
import entreno.nucleo.Ejercicio
import entreno.nucleo.NivelPrograma
import entreno.nucleo.OpcionesPrograma
import entreno.nucleo.Variantes
import entreno.nucleo.fmt
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Tabla
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

/** Los guardados, por grupo. Los del catálogo aparecen acá recién cuando se usan. */
@Composable
fun PantallaEjercicios(e: Estado) {
    val todos by e.ejercicios.collectAsState()
    Cabecera("Ejercicios", "los que ya usaste o creaste", { e.volver() })
    var busca by rememberSaveable { mutableStateOf("") }
    CampoTexto(busca, { busca = it }, pista = "Buscar por nombre o músculo")
    Boton("Ejercicio nuevo", { e.ir(Destino.EditarEjercicio(null)) }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    ListaEjercicios(todos, busca) { e.ir(Destino.EditarEjercicio(it)) }
}

@Composable
internal fun ListaEjercicios(todos: Map<String, Ejercicio>, busca: String = "", alTocar: (String) -> Unit) {
    fun detalle(x: Ejercicio) = listOfNotNull(
        x.padreId?.let { todos[it] }?.let { "variante de ${it.nombre}" } ?: Catalogo.musculos(x) ?: Catalogo.entrada(x)?.estira,
        x.e1rmRef?.takeIf { x.pidePeso }?.let { "máximo\u00a0${fmt(it)}\u00a0kg" },
    ).joinToString(" · ").ifEmpty { null }
    val (archivados, activos) = todos.values.filter { busca.isBlank() || Catalogo.coincide(it, todos, busca) }.partition { it.archivado == true }
    val grupos = activos.groupBy { Catalogo.grupo(it, todos) }.entries.sortedBy { Catalogo.GRUPOS.indexOf(it.key) }.map { it.key to it.value } +
        listOf("Archivados" to archivados).filter { archivados.isNotEmpty() }
    if (grupos.isEmpty()) Texto(if (busca.isBlank()) "Todavía no usaste ninguno." else "No hay ninguno con ese nombre.", Tipo.chico, tenue = true)
    // Cada variante va debajo de su raíz.
    for ((g, l) in grupos) Seccion(g) {
        Grupo(l.sortedWith(compareBy({ Catalogo.llano(Variantes.raiz(it, todos).nombre) }, { it.padreId != null }, { Catalogo.llano(it.nombre) }))) { x -> Entrar(x.nombre, detalle(x)) { alTocar(x.id) } }
    }
}

@Composable
fun PantallaNotacion(e: Estado) {
    Cabecera("Notación", "los grupos van separados por coma", { e.volver() })
    Tabla(
        listOf("Se escribe", "Quiere decir"),
        listOf(
            listOf("8@7", "una serie de 8 a RPE 7"),
            listOf("1x6-8@9", "rango de reps"),
            listOf("3x8@70%", "% del máximo del día"),
            listOf("3x5@80%ref", "% del de referencia"),
            listOf("-10% 2x8", "10 % menos que el top"),
            listOf("3x8 @100kg", "kilos fijos"),
            listOf("3x5+", "al menos 5"),
            listOf("4x40s@8", "sostener 40 segundos"),
            listOf("7min amrap", "las que salgan en 7 min"),
            listOf("15@9 +myo 4x5", "activación y 4 miniseries"),
            listOf("8@9 +drop 2x20%", "dos bajadas del 20 %"),
            listOf("+cluster 20s", "pausa dentro de la serie"),
            listOf("3x5 pausa", "variante, al final: también pines, bloques, tempo 3-1-0…"),
            listOf("2x3 sin cinto", "sin una del ejercicio"),
            listOf("# dormí mal", "nota"),
        ),
        listOf(1f, 1.4f),
    )
}

/** El nivel prende un juego de opciones; tocar una sola pasa a "Personalizado". */
@Composable
fun PantallaOpciones(e: Estado) {
    val o by e.opciones.collectAsState()
    Cabecera("Opciones del programa", "qué se puede poner en un ejercicio", { e.volver() })
    Grupo(
        listOf(
            Triple(NivelPrograma.INICIAL, "Inicial", "Series, repeticiones y esfuerzo"),
            Triple(NivelPrograma.INTERMEDIO, "Intermedio", "Suma rangos, kilos, superseries y salteables"),
            Triple(NivelPrograma.AVANZADO, "Avanzado", "Todo"),
            Triple(NivelPrograma.PERSONALIZADO, "Personalizado", "Lo que prendiste abajo"),
            // No se elige: sale de prender y apagar abajo.
        ).filter { it.first != NivelPrograma.PERSONALIZADO || o.nivel == NivelPrograma.PERSONALIZADO },
    ) { (n, t, det) -> Opcion(Eleccion(t, det, o.nivel == n) { n.opciones?.let { e.guardarOpciones(it.copy(mixtas = o.mixtas)) } }) }
    fun poner(x: OpcionesPrograma) = e.guardarOpciones(x)
    Seccion("Series") {
        Column {
            Interruptor("Rangos (de 5 a 8)", o.rangos, { poner(o.copy(rangos = it)) })
            Interruptor("Otros objetivos: mínimo, al fallo, segundos, AMRAP", o.fallo, { poner(o.copy(fallo = it)) })
            Interruptor("Elegir el peso en kilos", o.kilos, { poner(o.copy(kilos = it)) })
            Interruptor("Peso por porcentajes", o.porcentajes, { poner(o.copy(porcentajes = it)) })
            Interruptor("Técnicas (dropset y otras)", o.tecnicas, { poner(o.copy(tecnicas = it)) })
        }
    }
    Seccion("Ejercicios") {
        Column {
            Interruptor("Superseries", o.superseries, { poner(o.copy(superseries = it)) })
            Interruptor("Salteables", o.salteables, { poner(o.copy(salteables = it)) })
            Interruptor("Series mixtas", o.mixtas, { poner(o.copy(mixtas = it)) })
            Texto("Un ejercicio con variantes distintas en sus series: una con pausa y otra sin.", Tipo.chico, tenue = true)
            Interruptor("Escribir como texto", o.texto, { poner(o.copy(texto = it)) })
        }
    }
    Texto("Si una rutina ya usa algo apagado, se muestra igual en ese ejercicio.", Tipo.chico, tenue = true)
}
