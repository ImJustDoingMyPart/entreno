package entreno.ui.piezas

import androidx.compose.animation.core.animateFloatAsState
import entreno.ui.tema.Mov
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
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
    Column(modifier.fillMaxWidth().acomoda().clip(Radio.lg).background(c.caja).border(Alto.borde, c.borde, Radio.lg)) {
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
    m = m.background(suave(Tema.c.primario.copy(alpha = if (actual) Opacidad.lavado else 0f)))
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

/** El encabezado de una pantalla: una línea tenue arriba y el nombre grande. Con `alTocarArriba`, la línea abre algo. */
@Composable
fun Portada(titulo: String, arriba: String? = null, alTocarArriba: (() -> Unit)? = null, final: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            if (arriba != null && alTocarArriba != null) Row(
                Modifier.clip(Radio.md).clickable(onClick = alTocarArriba).heightIn(min = Alto.controlChico),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Esp.x1),
            ) {
                Texto(arriba, Tipo.chico, tenue = true)
                Icono(entreno.ui.tema.Iconos.Abajo, tamano = TamIcono.chico, tenue = true)
            } else arriba?.let { Texto(it, Tipo.chico, tenue = true) }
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

/** El riel de [Atado] en una fila de lista: las que lo llevan seguidas se leen como una sola cosa. */
@Composable
fun Modifier.riel(): Modifier {
    val c = Tema.c.texto
    return drawBehind { drawRect(c, size = Size(Esp.x1.toPx(), size.height)) }.padding(start = Esp.x1)
}

/** Adónde llega la fila `i` corrida `d` píxeles: pasa a una vecina al cruzarle la mitad. */
internal fun destino(altos: List<Int>, i: Int, d: Float): Int {
    var j = i
    var falta = kotlin.math.abs(d)
    val paso = if (d > 0) 1 else -1
    while (j + paso in altos.indices && falta > altos[j + paso] / 2f) {
        j += paso
        falta -= altos[j]
    }
    return j
}

/**
 * Un [Grupo] que se ordena arrastrando del asa (que la fila pone a la derecha). Mientras se arrastra, las otras
 * hacen lugar; el cambio se avisa al soltar.
 */
@Composable
fun <T> ListaOrdenable(items: List<T>, clave: (T) -> Any, alMover: (de: Int, a: Int) -> Unit, fila: @Composable (T, asa: @Composable () -> Unit) -> Unit) {
    val c = Tema.c
    val altos = remember(items.size) { mutableStateListOf<Int>().apply { repeat(items.size) { add(0) } } }
    var llevada by remember { mutableStateOf<Int?>(null) }
    var corrida by remember { mutableFloatStateOf(0f) }
    val mover by rememberUpdatedState(alMover)
    val hasta = llevada?.takeIf { it in altos.indices }?.let { destino(altos, it, corrida) }
    Column(Modifier.fillMaxWidth().acomoda().clip(Radio.lg).background(c.caja).border(Alto.borde, c.borde, Radio.lg)) {
        items.forEachIndexed { i, x ->
            key(clave(x)) {
                val indice by rememberUpdatedState(i)
                val de = llevada
                val corre = when {
                    de == null || hasta == null || de !in altos.indices -> 0f
                    i == de -> corrida
                    i in (de + 1)..hasta -> -altos[de].toFloat()
                    i in hasta until de -> altos[de].toFloat()
                    else -> 0f
                }
                // Las vecinas se corren suave; al soltar, la lista ya cambió y no queda nada que recorrer.
                val lugar by animateFloatAsState(corre, if (de == null || i == de) Mov.quieto() else Mov.acomodo())
                Column(
                    Modifier.zIndex(if (i == de) 1f else 0f).graphicsLayer { translationY = if (de == null || i == de) corre else lugar }
                        .background(if (i == de) c.apagado else c.caja).onSizeChanged { if (i in altos.indices) altos[i] = it.height },
                ) {
                    if (i > 0) Separador()
                    fila(x) {
                        Box(
                            Modifier.pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { llevada = indice; corrida = 0f },
                                    onDragCancel = { llevada = null; corrida = 0f },
                                    onDragEnd = {
                                        val d = llevada
                                        val a = d?.let { destino(altos, it, corrida) }
                                        llevada = null
                                        corrida = 0f
                                        if (d != null && a != null && a != d) mover(d, a)
                                    },
                                ) { cambio, dy -> cambio.consume(); corrida += dy }
                            }.padding(Esp.x2),
                        ) { Icono(entreno.ui.tema.Iconos.Mover, tenue = true) }
                    }
                }
            }
        }
    }
}
