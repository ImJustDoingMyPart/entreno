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
import entreno.nucleo.Bloque
import entreno.nucleo.Cardio
import entreno.nucleo.Deporte
import entreno.nucleo.Fin
import entreno.nucleo.Guion
import entreno.nucleo.Locucion
import entreno.nucleo.Paso
import entreno.nucleo.Repetir
import entreno.nucleo.fmt
import entreno.nucleo.plano
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Icono
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

/** Lo que se agrega con «Paso» y «Repetición»: el editor arranca de algo y se corrige tocando. */
private const val PASO_SEG = 120
private const val REPETIR_VECES = 4
private const val FRASES = 6

/** Dónde está un paso: el bloque y, dentro de una repetición, cuál. */
private data class Donde(val bloque: Int, val dentro: Int?)

/**
 * El editor de un guion propio, solo con botones (sin pestaña de texto): los pasos, las repeticiones de
 * un nivel y cómo lo va a decir la voz, con «Escuchar».
 */
@Composable
fun EditorGuion(e: Estado, id: String?) {
    val guiones by e.guiones.collectAsState()
    val prefs by e.cardio.collectAsState()
    val original = remember(id) { guiones.find { it.id == id } }
    var g by remember(id) { mutableStateOf(original ?: Guion("guion-${e.ahora()}", "Guion nuevo", bloques = emptyList())) }

    fun cambiarPaso(l: Donde, nuevo: Paso?) {
        val bloques = g.bloques.toMutableList()
        val b = bloques[l.bloque]
        if (l.dentro == null || b !is Repetir) {
            if (nuevo == null) bloques.removeAt(l.bloque) else bloques[l.bloque] = nuevo
        } else {
            val pasos = b.pasos.toMutableList()
            if (nuevo == null) pasos.removeAt(l.dentro) else pasos[l.dentro] = nuevo
            if (pasos.isEmpty()) bloques.removeAt(l.bloque) else bloques[l.bloque] = b.copy(pasos = pasos)
        }
        g = g.copy(bloques = bloques)
    }

    fun abrir(l: Donde, p: Paso) {
        e.hoja = { HojaPaso(p, prefs.cadencia, { nuevo -> cambiarPaso(l, nuevo); e.hoja = null }) }
    }

    val lugar = lugarDeGuion(g)
    val pasos = runCatching { plano(g, lugar, prefs.margen) }.getOrDefault(emptyList())
    Cabecera(g.nombre, Cardio.aproximado(Cardio.total(pasos.filterNot { it.llegada })), alVolver = { e.volver() })
    CampoTexto(g.nombre, { g = g.copy(nombre = it) })
    Segmentado(Deporte.entries.map { Cardio.DEPORTES.getValue(it) }, g.deporte.ordinal, { i -> if (i != null) g = g.copy(deporte = Deporte.entries[i]) })

    // Los pasos sueltos seguidos van en una misma caja, como en la lámina.
    var i = 0
    while (i < g.bloques.size) {
        val b = g.bloques[i]
        if (b is Repetir) {
            val indice = i
            Seccion("Se repite ${b.veces} veces") {
                Fila {
                    CampoNumero("veces", b.veces.toString(), { t -> t.toIntOrNull()?.takeIf { it > 0 }?.let { v -> g = g.copy(bloques = g.bloques.toMutableList().also { it[indice] = b.copy(veces = v) }) } }, 1.0, Modifier.weight(1f))
                }
                Grupo(b.pasos.withIndex().toList()) { (j, p) -> FilaPaso(p) { abrir(Donde(indice, j), p) } }
                Interruptor("Sin la última pausa", b.sinUltimo, { si -> g = g.copy(bloques = g.bloques.toMutableList().also { it[indice] = b.copy(sinUltimo = si) }) })
                Acciones {
                    Boton("Paso adentro", { g = g.copy(bloques = g.bloques.toMutableList().also { it[indice] = b.copy(pasos = b.pasos + nuevoPaso()) }) }, Variante.PLANO, chico = true, icono = Iconos.Mas)
                    Boton("Quitar repetición", { g = g.copy(bloques = g.bloques.filterIndexed { k, _ -> k != indice }) }, Variante.PLANO, chico = true, icono = Iconos.Cerrar)
                }
            }
            i++
        } else {
            val desde = i
            while (i < g.bloques.size && g.bloques[i] is Paso) i++
            Grupo((desde until i).toList()) { k -> val p = g.bloques[k] as Paso; FilaPaso(p) { abrir(Donde(k, null), p) } }
        }
    }
    Acciones {
        Boton("Paso", { g = g.copy(bloques = g.bloques + nuevoPaso()) }, icono = Iconos.Mas)
        Boton("Repetición", { g = g.copy(bloques = g.bloques + Repetir(REPETIR_VECES, listOf(nuevoPaso("Tramo"), nuevoPaso("Pausa")))) }, icono = Iconos.Mas)
    }

    if (pasos.isNotEmpty()) Seccion("Así lo va a decir") {
        val frases = decir(pasos)
        Grupo(frases.take(FRASES)) { (t, f) -> FilaLista("«$f»", t) }
        Boton("Escuchar", { e.plataforma.escuchar(frases.take(FRASES).map { it.second }) }, Variante.PLANO, icono = Iconos.Empezar)
    }
    Acciones {
        if (original != null) Boton("Borrar", { e.hacerCardio { borrarGuion(original.id) }; e.volver(); e.volver() }, Variante.PELIGRO, chico = true, icono = Iconos.Cerrar)
        Boton("Guardar", { e.hacerCardio { guardarGuion(g) }; e.volver() }, Variante.PRIMARIO, icono = Iconos.Hecho, activo = g.bloques.isNotEmpty() && g.nombre.isNotBlank())
    }
}

private fun nuevoPaso(nombre: String = "Paso") = Paso(nombre, Fin.Tiempo(PASO_SEG))

/** Cada paso con la hora a la que empieza y el anuncio de la voz. */
private fun decir(pasos: List<entreno.nucleo.PasoPlano>): List<Pair<String, String>> {
    var t = 0
    return pasos.indices.map { i ->
        val desde = t
        t += pasos[i].segundos ?: 0
        entreno.nucleo.Formato.reloj(desde.toDouble()) to Locucion.anuncio(pasos, i, true)
    }
}

@Composable
private fun FilaPaso(p: Paso, alTocar: () -> Unit) =
    FilaLista(p.nombre + ((p.fin as? Fin.Tiempo)?.let { " · ${Cardio.duracion(it.segundos)}" } ?: ""), Cardio.detalle(p, conDuracion = false).ifEmpty { null }, alTocar = alTocar) {
        Icono(Iconos.Siguiente, tenue = true)
    }

/** Qué acompaña al paso: velocidad de cinta, RPE, una indicación o nada. */
private enum class Guia(val nombre: String) { KMH("km/h"), RPE("RPE"), TEXTO("texto"), NADA("nada") }

/** La hoja de un paso: nombre, duración, qué lo acompaña, metrónomo, si cuenta como tramo o es la calma. */
@Composable
private fun HojaPaso(p: Paso, cadenciaPropuesta: Int?, alListo: (Paso?) -> Unit) {
    var nombre by remember { mutableStateOf(p.nombre) }
    val seg = (p.fin as? Fin.Tiempo)?.segundos ?: 0
    var min by remember { mutableStateOf((seg / 60).toString()) }
    var s by remember { mutableStateOf((seg % 60).toString()) }
    var abierto by remember { mutableStateOf(p.fin == Fin.Abierto) }
    var guia by remember { mutableStateOf(when { p.kmh != null -> Guia.KMH; p.rpe != null -> Guia.RPE; !p.texto.isNullOrBlank() -> Guia.TEXTO; else -> Guia.NADA }) }
    var valor by remember { mutableStateOf(p.kmh?.let(::fmt) ?: p.rpe?.let(::fmt) ?: "") }
    var texto by remember { mutableStateOf(p.texto ?: "") }
    var cadencia by remember { mutableStateOf(p.cadencia?.toString() ?: "") }
    var conCadencia by remember { mutableStateOf(p.cadencia != null) }
    var cuenta by remember { mutableStateOf(p.cuenta) }
    var calma by remember { mutableStateOf(p.calma) }

    Texto("Paso", Tipo.titulo)
    CampoTexto(nombre, { nombre = it })
    Interruptor("Lo termino yo («Saltar paso»)", abierto, { abierto = it })
    if (!abierto) Fila {
        CampoNumero("minutos", min, { min = it }, 1.0, Modifier.weight(1f))
        CampoNumero("segundos", s, { s = it }, 5.0, Modifier.weight(1f))
    }
    Segmentado(Guia.entries.map { it.nombre }, guia.ordinal, { i -> guia = Guia.entries[i ?: Guia.NADA.ordinal] })
    when (guia) {
        Guia.KMH -> CampoNumero("velocidad", valor, { valor = it }, 0.1)
        Guia.RPE -> CampoNumero("RPE", valor, { valor = it }, 0.5)
        Guia.TEXTO -> CampoTexto(texto, { texto = it })
        Guia.NADA -> Unit
    }
    // La indicación libre también va con velocidad o RPE: la voz la dice después del anuncio.
    if (guia == Guia.KMH || guia == Guia.RPE) Column {
        Texto("INDICACIÓN (OPCIONAL)", Tipo.rotulo, tenue = true)
        CampoTexto(texto, { texto = it })
    }
    Interruptor("Metrónomo", conCadencia, { si ->
        conCadencia = si
        if (si && cadencia.isBlank()) cadencia = cadenciaPropuesta?.toString() ?: ""
    })
    if (conCadencia) CampoNumero("pasos por minuto", cadencia, { cadencia = it }, 1.0)
    Interruptor("Cuenta como tramo a ritmo", cuenta, { cuenta = it })
    Interruptor("Vuelta a la calma («Cortar» viene acá)", calma, { calma = it })

    val segundos = (min.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
    val v = numero(valor)
    val listo = nombre.isNotBlank() && (abierto || segundos > 0)
    Acciones {
        Boton("Quitar", { alListo(null) }, Variante.PELIGRO, icono = Iconos.Cerrar)
        Boton(
            "Listo",
            {
                alListo(
                    Paso(
                        nombre.trim(),
                        if (abierto) Fin.Abierto else Fin.Tiempo(segundos),
                        kmh = v.takeIf { guia == Guia.KMH && it != null && it > 0 },
                        rpe = v.takeIf { guia == Guia.RPE },
                        texto = texto.trim().takeIf { it.isNotEmpty() && guia != Guia.NADA },
                        cadencia = cadencia.toIntOrNull()?.takeIf { conCadencia && it > 0 },
                        cuenta = cuenta,
                        calma = calma,
                    ),
                )
            },
            Variante.PRIMARIO, icono = Iconos.Hecho, activo = listo,
        )
    }
}
