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
import entreno.nucleo.Clase
import entreno.nucleo.Ejercicio
import entreno.nucleo.Nivel
import entreno.nucleo.NivelPrograma
import entreno.nucleo.OpcionesPrograma
import entreno.nucleo.Posturas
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

private val NIVELES = listOf(Nivel.BASICO to "Básicos", Nivel.SECUNDARIO to "Secundarios", Nivel.ACCESORIO to "Accesorios")

private fun detalle(x: Ejercicio, todos: Map<String, Ejercicio>) = listOfNotNull(
    x.padreId?.let { todos[it] }?.let { "cuelga de ${it.nombre}" },
    x.musculos.entries.joinToString(", ") { (m, f) -> if (f == 1.0) m else "$m ½" }.ifEmpty { null },
    x.e1rmRef?.let { "ref ${fmt(it)}" },
    "corporal".takeIf { x.corporal && x.clase == null },
    "archivado".takeIf { x.archivado == true },
).joinToString(" · ")

/** La hoja para elegir un ejercicio, con búsqueda. */
@Composable
internal fun ElegirEjercicio(e: Estado, para: Destino.Slot?, yoga: Boolean = false, alElegir: (String) -> Unit) {
    val todos by e.ejercicios.collectAsState()
    var busca by remember { mutableStateOf("") }
    var soloYoga by remember { mutableStateOf(yoga) }
    Texto(if (soloYoga) "Elegir postura" else "Elegir ejercicio", Tipo.titulo)
    CampoTexto(busca, { busca = it })
    if (!soloYoga) for ((nivel, rotulo) in NIVELES) {
        val l = todos.values.filter { it.nivel == nivel && it.clase == null && it.archivado != true && it.nombre.contains(busca.trim(), ignoreCase = true) }.sortedBy { it.nombre }
        if (l.isNotEmpty()) Seccion(rotulo) { Grupo(l) { x -> Entrar(x.nombre) { alElegir(x.id) } } }
    }
    // Las posturas van detrás de una fila, salvo al buscar, y las del catálogo se guardan recién al elegirlas.
    val posturas = Posturas.elegibles(todos).filter { it.nombre.contains(busca.trim(), ignoreCase = true) }
    if (!soloYoga && busca.isBlank()) Seccion("Yoga") { Grupo(listOf(0)) { Entrar("Posturas", "${posturas.size}, para sostener en segundos") { soloYoga = true } } }
    else for ((rotulo, l) in listOf("Yoga: trabajan músculo" to posturas.filter { it.musculos.isNotEmpty() }, "Yoga: equilibrio, estiramiento y descanso" to posturas.filter { it.musculos.isEmpty() })) if (l.isNotEmpty()) Seccion(rotulo) {
        Grupo(l) { x ->
            Entrar(x.nombre, detalle(x, todos).ifEmpty { null }) {
                if (x.id !in todos) e.guardarEjercicio(x)
                alElegir(x.id)
            }
        }
    }
    Boton("Ejercicio nuevo", { e.hoja = null; e.ir(Destino.EditarEjercicio(null, para)) }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
}

@Composable
fun PantallaEjercicios(e: Estado) {
    val todos by e.ejercicios.collectAsState()
    Cabecera("Ejercicios", "los que se pueden poner en un día", { e.volver() })
    for ((nivel, rotulo) in NIVELES) {
        val l = todos.values.filter { it.nivel == nivel && it.clase == null }.sortedWith(compareBy({ it.archivado == true }, { it.nombre }))
        if (l.isNotEmpty()) Seccion(rotulo) { Grupo(l) { x -> Entrar(x.nombre, detalle(x, todos).ifEmpty { null }) { e.ir(Destino.EditarEjercicio(x.id)) } } }
    }
    val yoga = todos.values.filter { it.clase == Clase.YOGA }.sortedWith(compareBy({ it.archivado == true }, { it.nombre }))
    if (yoga.isNotEmpty()) Seccion("Yoga") { Grupo(yoga) { x -> Entrar(x.nombre, detalle(x, todos).ifEmpty { null }) { e.ir(Destino.EditarEjercicio(x.id)) } } }
    Boton("Ejercicio nuevo", { e.ir(Destino.EditarEjercicio(null)) }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
}

/** "pecho 1, tríceps 0,5" → { pecho: 1, tríceps: 0.5 }, como en la PWA. */
private fun leerMusculos(txt: String): Map<String, Double> {
    val salen = linkedMapOf<String, Double>()
    for (parte in txt.split(Regex("""[;\n]|,(?!\d)"""))) {
        val m = Regex("""^(.+?)\s+(\d+(?:[.,]\d+)?)$""").find(parte.trim())
        if (m != null) salen[m.groupValues[1].trim().lowercase()] = m.groupValues[2].replace(',', '.').toDouble()
        else if (parte.isNotBlank()) salen[parte.trim().lowercase()] = 1.0
    }
    return salen
}

@Composable
fun EditorEjercicio(e: Estado, d: Destino.EditarEjercicio) {
    val todos by e.ejercicios.collectAsState()
    val original = d.id?.let { todos[it] }
    if (d.id != null && original == null) return
    val base = remember(d.id) { original ?: Ejercicio(nuevoId(), "", Nivel.ACCESORIO, null, emptyList(), false, emptyMap(), null) }
    var x by remember(d.id) { mutableStateOf(base) }
    var musculos by remember(d.id) { mutableStateOf(base.musculos.entries.joinToString(", ") { (m, f) -> "$m ${fmt(f)}" }) }
    var ref by remember(d.id) { mutableStateOf(base.e1rmRef?.let(::fmt) ?: "") }
    var desde by remember(d.id) { mutableStateOf(base.calentarDesde?.let(::fmt) ?: "") }

    Cabecera(x.nombre.ifBlank { "Ejercicio nuevo" }, if (x.clase == Clase.YOGA) "postura de yoga" else NIVELES.first { it.first == x.nivel }.second.lowercase().removeSuffix("s"), { e.volver() })
    Rotulado("nombre") { CampoTexto(x.nombre, { x = x.copy(nombre = it) }) }
    Rotulado("nivel") { Segmentado(listOf("básico", "secundario", "accesorio"), x.nivel.ordinal, { n -> n?.let { x = x.copy(nivel = Nivel.entries[it]) } }) }
    Grupo(
        listOf(
            Triple("Cuelga de", x.padreId?.let { todos[it]?.nombre } ?: "de ninguno") {
                e.hoja = {
                    Texto("Cuelga de", Tipo.titulo)
                    val basicos = todos.values.filter { it.nivel == Nivel.BASICO && it.id != x.id }.sortedBy { it.nombre }
                    Grupo(listOf<Ejercicio?>(null) + basicos) { b -> Entrar(b?.nombre ?: "De ninguno") { x = x.copy(padreId = b?.id); e.hoja = null } }
                }
            },
            Triple("Variantes", x.variantes.joinToString(", ").ifEmpty { "ninguna" }) {
                e.hoja = {
                    Texto("Variantes", Tipo.titulo)
                    Casillas(Variantes.casillas(listOf(x)), x.variantes) { x = x.copy(variantes = it) }
                    Boton("Listo", { e.hoja = null }, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
                }
            },
        ),
    ) { (t, det, a) -> Entrar(t, det, a) }
    Rotulado("músculos (1 directo, 0,5 indirecto)") { CampoTexto(musculos, { musculos = it }) }
    Rotulado("cómo se hace") { CampoTexto(x.indicaciones ?: "", { x = x.copy(indicaciones = it) }, largo = true) }
    // Una postura se cuenta en segundos: no tiene e1RM ni calentamiento.
    if (x.clase == null) Fila {
        CampoNumero(if (x.corporal) "e1RM de ref. (con el cuerpo)" else "e1RM de referencia", ref, { ref = it }, 2.5, Modifier.weight(1f))
        if (!x.corporal && x.nivel != Nivel.ACCESORIO) CampoNumero("calentar desde", desde, { desde = it }, 2.5, Modifier.weight(1f))
    }
    Interruptor("Con peso corporal (se registra el lastre)", x.corporal, { x = x.copy(corporal = it) })
    Interruptor("Es una postura de yoga", x.clase == Clase.YOGA, { x = if (it) x.copy(clase = Clase.YOGA, corporal = true) else x.copy(clase = null) })
    Acciones {
        if (original != null) Boton(if (x.archivado == true) "Desarchivar" else "Archivar", {
            e.guardarEjercicio(original.copy(archivado = original.archivado != true))
            e.volver()
        }, Variante.PLANO) else Texto("")
        Boton("Guardar", {
            val listo = x.copy(
                nombre = x.nombre.trim(), musculos = leerMusculos(musculos), indicaciones = x.indicaciones?.trim()?.ifEmpty { null },
                e1rmRef = numero(ref)?.takeIf { it > 0 }, calentarDesde = numero(desde)?.takeIf { it > 0 },
            )
            e.guardarEjercicio(listo)
            d.para?.let { s -> e.cambiarPrograma { it.conSlot(s.dia, s.slot) { y -> y.copy(ejercicioId = listo.id) } } }
            e.volver()
        }, Variante.PRIMARIO, activo = x.nombre.isNotBlank(), icono = Iconos.Hecho)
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
            listOf("3x8@70%", "% del e1RM del día"),
            listOf("3x5@80%ref", "% del de referencia"),
            listOf("-10% 2x8", "10 % menos que el top"),
            listOf("3x8 @100kg", "kilos fijos"),
            listOf("3x5+", "al menos 5"),
            listOf("4x40s@8", "sostener 40 segundos"),
            listOf("7min amrap", "las que salgan en 7 min"),
            listOf("15@9 +myo 4x5", "activación y 4 miniseries"),
            listOf("8@9 +drop 2x20%", "dos bajadas del 20 %"),
            listOf("+cluster 20s", "pausa dentro de la serie"),
            listOf("3x5 pausa", "variante, al final"),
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
            Triple(NivelPrograma.INTERMEDIO, "Intermedio", "Suma rangos, kilos, superseries y variantes"),
            Triple(NivelPrograma.AVANZADO, "Avanzado", "Todo"),
            Triple(NivelPrograma.PERSONALIZADO, "Personalizado", "Lo que prendas abajo"),
        ),
    ) { (n, t, det) -> Opcion(Eleccion(t, det, o.nivel == n) { n.opciones?.let { e.guardarOpciones(it.copy(mixtas = o.mixtas)) } }) }
    fun poner(x: OpcionesPrograma) = e.guardarOpciones(x)
    Seccion("Series") {
        Column {
            Interruptor("Rangos (de 5 a 8)", o.rangos, { poner(o.copy(rangos = it)) })
            Interruptor("Al fallo, mínimo, por tiempo o en segundos", o.fallo, { poner(o.copy(fallo = it)) })
            Interruptor("Elegir el peso en kilos", o.kilos, { poner(o.copy(kilos = it)) })
            Interruptor("Peso por porcentajes", o.porcentajes, { poner(o.copy(porcentajes = it)) })
            Interruptor("Técnicas (dropset y otras)", o.tecnicas, { poner(o.copy(tecnicas = it)) })
        }
    }
    Seccion("Ejercicios") {
        Column {
            Interruptor("Superseries", o.superseries, { poner(o.copy(superseries = it)) })
            Interruptor("Salteables", o.salteables, { poner(o.copy(salteables = it)) })
            Interruptor("Variantes", o.variantes, { poner(o.copy(variantes = it)) })
            Interruptor("Series mixtas", o.mixtas, { poner(o.copy(mixtas = it)) })
            Texto("Un ejercicio con variantes distintas en sus series: una con pausa y otra sin.", Tipo.chico, tenue = true)
            Interruptor("Escribir como texto", o.texto, { poner(o.copy(texto = it)) })
        }
    }
    Texto("Si una rutina ya usa algo apagado, se muestra igual en ese ejercicio.", Tipo.chico, tenue = true)
}
