package entreno.ui.piezas

import entreno.ui.tema.Opacidad
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import entreno.ui.tema.Iconos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import entreno.ui.tema.Alto
import entreno.ui.tema.Mov
import entreno.ui.tema.Esp
import entreno.ui.tema.Radio
import entreno.ui.tema.TamIcono
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/**
 * Pestañas: la tira apagada con la elegida en el color del fondo (`Tabs` de la maqueta). Se reparten el
 * ancho mientras entren; si no, la tira se desliza. `detalles` es un segundo renglón, y `alAgregar` suma un + al final.
 */
@Composable
fun Pestanas(opciones: List<String>, elegida: Int, alElegir: (Int) -> Unit, modifier: Modifier = Modifier, detalles: List<String>? = null, alAgregar: (() -> Unit)? = null) {
    val c = Tema.c
    val tira = rememberScrollState()
    val lugares = remember(opciones.size) { IntArray(opciones.size) }
    LaunchedEffect(elegida, opciones.size) { lugares.getOrNull(elegida)?.let { tira.animateScrollTo((it - lugares.first() * 2).coerceAtLeast(0)) } }
    Row(modifier.fillMaxWidth().clip(Radio.lg).background(c.apagado).padding(Alto.borde * 3), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val minimo = maxWidth / opciones.size.coerceAtLeast(1)
            Row(Modifier.horizontalScroll(tira)) {
                opciones.forEachIndexed { i, o ->
                    val si = i == elegida
                    Column(
                        Modifier.widthIn(min = minimo).heightIn(min = if (detalles == null) Alto.controlChico else Alto.control).clip(Radio.md)
                            .onPlaced { lugares[i] = it.positionInParent().x.toInt() }
                            .background(suave(if (si) c.fondo else c.fondo.copy(alpha = 0f)))
                            .clickable { alElegir(i) }.padding(horizontal = Esp.x2),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Texto(o, Tipo.chico, tenue = !si)
                        detalles?.getOrNull(i)?.let { Texto(it, Tipo.rotulo, tenue = true) }
                    }
                }
            }
        }
        if (alAgregar != null) Boton("", alAgregar, Variante.PLANO, chico = true, icono = Iconos.Mas)
    }
}

/** Cómo está una ficha: suelta, elegida, o a medias (el músculo indirecto). */
enum class Marca { NO, SI, MEDIA }

/** Una ficha: una palabra que se prende y se apaga, para elegir entre muchas cortas. */
@Composable
fun Ficha(texto: String, marca: Marca, alTocar: () -> Unit) {
    val c = Tema.c
    Box(
        Modifier.heightIn(min = Alto.controlChico).clip(Radio.lleno)
            .background(suave(when (marca) { Marca.SI -> c.primario; Marca.MEDIA -> c.apagado; Marca.NO -> c.primario.copy(alpha = 0f) }))
            .border(Alto.borde, when (marca) { Marca.SI -> c.primario; Marca.MEDIA -> c.textoApagado; Marca.NO -> c.borde }, Radio.lleno)
            .clickable(onClick = alTocar).padding(horizontal = Esp.x3),
        contentAlignment = Alignment.Center,
    ) { Texto(texto, Tipo.chico, color = if (marca == Marca.SI) c.textoPrimario else null) }
}

/** Las fichas, en los renglones que hagan falta. */
@Composable
fun Fichas(contenido: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Esp.x2), verticalArrangement = Arrangement.spacedBy(Esp.x2)) { contenido() }

/** Los siete días de la semana (1 es lunes), cada uno se prende o se apaga. */
@Composable
fun DiasSemana(elegidos: List<Int>, alCambiar: (List<Int>) -> Unit) {
    val c = Tema.c
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Esp.x1)) {
        for (d in 1..7) {
            val si = d in elegidos
            Box(
                Modifier.weight(1f).height(Alto.control).clip(Radio.md).background(suave(if (si) c.primario else c.apagado))
                    .toggleable(si, role = Role.Checkbox) { alCambiar((if (si) elegidos - d else elegidos + d).sorted()) },
                contentAlignment = Alignment.Center,
            ) { Texto(entreno.nucleo.Calendario.CORTOS[d - 1], Tipo.chico, color = if (si) c.textoPrimario else c.textoApagado) }
        }
    }
}

/** Grupo de botones pegados, con borde: acciones hermanas ("+30 s", "Listo"). Sin acción, el botón queda apagado. */
@Composable
fun GrupoBotones(botones: List<Pair<String, (() -> Unit)?>>, modifier: Modifier = Modifier) {
    val c = Tema.c
    Row(modifier.height(Alto.controlChico).clip(Radio.md).border(Alto.borde, c.borde, Radio.md), verticalAlignment = Alignment.CenterVertically) {
        botones.forEachIndexed { i, (texto, accion) ->
            if (i > 0) Box(Modifier.width(Alto.borde).fillMaxHeight().background(c.borde))
            Box(Modifier.fillMaxHeight().clickable(enabled = accion != null) { accion?.invoke() }.alpha(if (accion == null) Opacidad.apagado else 1f).padding(horizontal = Esp.x3), contentAlignment = Alignment.Center) {
                Texto(texto, Tipo.chico)
            }
        }
    }
}

/** Insignia: un dato corto en una píldora ("básico", "semana 49"). `fuerte` la rellena: algo que no se puede pasar por alto. */
@Composable
fun Insignia(texto: String, modifier: Modifier = Modifier, contorno: Boolean = false, glifo: ImageVector? = null, fuerte: Boolean = false) {
    val c = Tema.c
    var m = modifier.clip(Radio.lleno)
    m = if (contorno) m.border(Alto.borde, c.borde, Radio.lleno) else m.background(if (fuerte) c.primario else c.apagado)
    Row(m.padding(horizontal = Esp.x2, vertical = Alto.borde * 2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Esp.x1)) {
        if (glifo != null) Icono(glifo, tamano = TamIcono.chico)
        Texto(texto, Tipo.rotulo, color = if (fuerte) c.textoPrimario else null)
    }
}

/** Interruptor, con su rótulo a la izquierda: toda la fila lo cambia. */
@Composable
fun Interruptor(rotulo: String, si: Boolean, alCambiar: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Tema.c
    val margen = (Alto.interruptorAlto - Alto.perilla) / 2
    val x by animateDpAsState(if (si) Alto.interruptorAncho - Alto.perilla - margen else margen, Mov.estado())
    Row(
        modifier.fillMaxWidth().clip(Radio.md).toggleable(si, role = Role.Switch, onValueChange = alCambiar).padding(vertical = Esp.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Esp.x3),
    ) {
        Texto(rotulo, modifier = Modifier.weight(1f))
        Box(Modifier.size(Alto.interruptorAncho, Alto.interruptorAlto).clip(Radio.lleno).background(suave(if (si) c.primario else c.apagado)), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.offset(x = x).size(Alto.perilla).clip(Radio.lleno).background(suave(if (si) c.textoPrimario else c.textoApagado)))
        }
    }
}
