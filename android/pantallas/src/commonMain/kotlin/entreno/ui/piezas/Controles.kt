package entreno.ui.piezas

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import entreno.ui.tema.Alto
import entreno.ui.tema.Dur
import entreno.ui.tema.Esp
import entreno.ui.tema.Radio
import entreno.ui.tema.TamIcono
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/** Pestañas: la tira apagada con la elegida en el color del fondo (`Tabs` de la maqueta). */
@Composable
fun Pestanas(opciones: List<String>, elegida: Int, alElegir: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Tema.c
    Row(modifier.fillMaxWidth().clip(Radio.lg).background(c.apagado).padding(Alto.borde * 3)) {
        opciones.forEachIndexed { i, o ->
            val si = i == elegida
            Box(
                Modifier.weight(1f).height(Alto.controlChico).clip(Radio.md)
                    .background(if (si) c.fondo else Color.Transparent)
                    .clickable { alElegir(i) },
                contentAlignment = Alignment.Center,
            ) { Texto(o, Tipo.chico, tenue = !si) }
        }
    }
}

/** Grupo de botones pegados, con borde: acciones hermanas ("+30 s", "Listo"). */
@Composable
fun GrupoBotones(botones: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    val c = Tema.c
    Row(modifier.height(Alto.controlChico).clip(Radio.md).border(Alto.borde, c.borde, Radio.md), verticalAlignment = Alignment.CenterVertically) {
        botones.forEachIndexed { i, (texto, accion) ->
            if (i > 0) Box(Modifier.width(Alto.borde).fillMaxHeight().background(c.borde))
            Box(Modifier.fillMaxHeight().clickable(onClick = accion).padding(horizontal = Esp.x3), contentAlignment = Alignment.Center) {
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
    val x by animateDpAsState(if (si) Alto.interruptorAncho - Alto.perilla - margen else margen, tween(Dur.corta))
    Row(
        modifier.fillMaxWidth().clip(Radio.md).toggleable(si, role = Role.Switch, onValueChange = alCambiar).padding(vertical = Esp.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Esp.x3),
    ) {
        Texto(rotulo, modifier = Modifier.weight(1f))
        Box(Modifier.size(Alto.interruptorAncho, Alto.interruptorAlto).clip(Radio.lleno).background(if (si) c.primario else c.apagado), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.offset(x = x).size(Alto.perilla).clip(Radio.lleno).background(if (si) c.textoPrimario else c.textoApagado))
        }
    }
}
