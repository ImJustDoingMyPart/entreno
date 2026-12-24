package entreno.ui.piezas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import entreno.ui.tema.Alto
import entreno.ui.tema.Esp
import entreno.ui.tema.Opacidad
import entreno.ui.tema.Radio
import entreno.ui.tema.TamIcono
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/** Una sección: el rótulo en mayúsculas y lo que agrupa. */
@Composable
fun Seccion(rotulo: String, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Esp.x2)) {
        Texto(rotulo.uppercase(), Tipo.rotulo, tenue = true, modifier = Modifier.padding(horizontal = Esp.x1))
        contenido()
    }
}

/** Una lista en una sola caja, con separador entre filas (el `Item.Group` de la maqueta). */
@Composable
fun <T> Grupo(items: List<T>, modifier: Modifier = Modifier, fila: @Composable (T) -> Unit) {
    val c = Tema.c
    Column(modifier.fillMaxWidth().clip(Radio.lg).background(c.caja).border(Alto.borde, c.borde, Radio.lg)) {
        items.forEachIndexed { i, x ->
            if (i > 0) Separador()
            fila(x)
        }
    }
}

/**
 * La fila de un [Grupo]: glifo opcional, título con detalle y lo que vaya a la derecha. `actual` la
 * marca como la que toca.
 */
@Composable
fun FilaLista(
    titulo: String,
    detalle: String? = null,
    modifier: Modifier = Modifier,
    glifo: ImageVector? = null,
    tinteGlifo: androidx.compose.ui.graphics.Color? = null,
    actual: Boolean = false,
    tenue: Boolean = false,
    alTocar: (() -> Unit)? = null,
    final: @Composable () -> Unit = {},
) {
    var m = modifier.fillMaxWidth()
    if (actual) m = m.background(Tema.c.primario.copy(alpha = Opacidad.lavado))
    if (alTocar != null) m = m.clickable(onClick = alTocar)
    Row(
        m.heightIn(min = Alto.control).padding(horizontal = Esp.x3, vertical = Esp.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Esp.x3),
    ) {
        if (glifo != null) Icono(glifo, tamano = TamIcono.chico, tenue = tinteGlifo == null, color = tinteGlifo)
        Column(Modifier.weight(1f)) {
            Texto(titulo, if (actual) Tipo.fuerte else Tipo.cuerpo.copy(fontWeight = FontWeight.Normal), tenue = tenue)
            detalle?.let { Texto(it, Tipo.chico, tenue = true) }
        }
        final()
    }
}

/** El encabezado de una pantalla: una línea tenue arriba y el nombre grande. */
@Composable
fun Portada(titulo: String, arriba: String? = null, final: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            arriba?.let { Texto(it, Tipo.chico, tenue = true) }
            Texto(titulo, Tipo.portada)
        }
        final()
    }
}

/** La cabecera de una pantalla que se abrió desde otra: atrás, el título con su detalle y lo que vaya a la derecha. */
@Composable
fun Cabecera(titulo: String, detalle: String? = null, alVolver: (() -> Unit)? = null, final: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Esp.x2)) {
        if (alVolver != null) Boton("", alVolver, Variante.PLANO, icono = entreno.ui.tema.Iconos.Atras)
        Column(Modifier.weight(1f)) {
            Texto(titulo, Tipo.fuerte)
            detalle?.let { Texto(it, Tipo.chico, tenue = true) }
        }
        final()
    }
}

/** Lo que va encadenado (superserie, dropset): un riel a la izquierda que lo abraza. Igual en toda la app. */
@Composable
fun Atado(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Esp.x3)) {
        Box(Modifier.width(Esp.x1).fillMaxHeight().clip(Radio.lleno).background(Tema.c.texto))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Esp.x2), content = contenido)
    }
}
