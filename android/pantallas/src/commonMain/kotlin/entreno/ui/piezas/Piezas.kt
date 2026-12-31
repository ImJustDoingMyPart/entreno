package entreno.ui.piezas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import entreno.ui.tema.Mov
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import entreno.ui.tema.Alto
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Opacidad
import entreno.ui.tema.Radio
import entreno.ui.tema.TamIcono
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/**
 * Las piezas, escritas sobre `compose.foundation` y no restilando Material (PLAN-nativo.md, "Piezas
 * propias"). Las familias: texto por rol, botón (primario, plano, peligro; chico), caja, renglón, campo
 * numérico, barra de progreso y separador. Una pantalla no dibuja forma, color ni espacio por su cuenta.
 */

@Composable
fun Texto(texto: String, estilo: TextStyle = Tipo.cuerpo, tenue: Boolean = false, color: Color? = null, modifier: Modifier = Modifier, centrado: Boolean = false) {
    val c = color ?: if (tenue) Tema.c.textoApagado else Tema.c.texto
    BasicText(texto, modifier, style = estilo.copy(color = c, fontFamily = Tema.fuente, textAlign = if (centrado) TextAlign.Center else estilo.textAlign))
}

/** Un glifo de Lucide (`Iconos`), teñido con el color del texto. */
@Composable
fun Icono(icono: ImageVector, modifier: Modifier = Modifier, tamano: Dp = TamIcono.normal, tenue: Boolean = false, color: Color? = null) {
    val c = color ?: if (tenue) Tema.c.textoApagado else Tema.c.texto
    Image(rememberVectorPainter(icono), null, modifier.size(tamano), colorFilter = ColorFilter.tint(c))
}

enum class Variante { NORMAL, PRIMARIO, PLANO, PELIGRO }

/**
 * El botón: texto con un glifo opcional a la izquierda, como en la maqueta. Sin texto es un botón de puro
 * ícono, cuadrado.
 */
@Composable
fun Boton(texto: String, alTocar: () -> Unit, variante: Variante = Variante.NORMAL, chico: Boolean = false, activo: Boolean = true, modifier: Modifier = Modifier, icono: ImageVector? = null) {
    val c = Tema.c
    val (fondo, tinta) = when (variante) {
        Variante.PRIMARIO -> c.primario to c.textoPrimario
        Variante.NORMAL -> c.apagado to c.texto
        Variante.PLANO -> Color.Transparent to c.texto
        Variante.PELIGRO -> c.apagado to c.peligro
    }
    val alto = if (chico) Alto.controlChico else Alto.control
    var m = modifier.heightIn(min = alto)
    if (texto.isEmpty()) m = m.widthIn(min = alto)
    Row(
        m.clip(Radio.md)
            .alpha(if (activo) 1f else Opacidad.apagado)
            .background(fondo)
            .clickable(enabled = activo, onClick = alTocar)
            .padding(horizontal = if (texto.isEmpty()) Esp.x2 else if (chico) Esp.x3 else Esp.x4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Esp.x2, Alignment.CenterHorizontally),
    ) {
        if (icono != null) Icono(icono, tamano = TamIcono.chico, color = tinta)
        if (texto.isNotEmpty()) BasicText(texto, style = (if (chico) Tipo.chico else Tipo.fuerte).copy(color = tinta, fontFamily = Tema.fuente))
    }
}

/** Una pestaña de la barra de abajo: el glifo arriba y el nombre abajo, apagada si no es la activa. */
@Composable
fun Pestana(texto: String, icono: ImageVector, activa: Boolean, alTocar: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(Radio.md).clickable(onClick = alTocar).padding(vertical = Esp.x2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Esp.x1),
    ) {
        val tinta = suave(if (activa) Tema.c.texto else Tema.c.textoApagado)
        Icono(icono, color = tinta)
        Texto(texto, Tipo.rotulo, color = tinta)
    }
}

/** La caja: la tarjeta de la maqueta, gris sobre el negro. `destacada` es el bloque de lo que toca ahora. */
@Composable
fun Caja(modifier: Modifier = Modifier, destacada: Boolean = false, alTocar: (() -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit) {
    val c = Tema.c
    var m = modifier.fillMaxWidth().acomoda().clip(Radio.lg).background(c.caja).border(Alto.borde, if (destacada) c.texto else c.borde, Radio.lg)
    if (alTocar != null) m = m.clickable(onClick = alTocar)
    Column(m.padding(Esp.x4), verticalArrangement = Arrangement.spacedBy(Esp.x2), content = contenido)
}

/** Un renglón de lista: texto a la izquierda, lo que haga falta a la derecha. */
@Composable
fun Renglon(modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null, marcado: Boolean = false, contenido: @Composable RowScope.() -> Unit) {
    var m = modifier.fillMaxWidth().clip(Radio.md)
    m = m.background(suave(if (marcado) Tema.c.apagado else Tema.c.apagado.copy(alpha = 0f)))
    if (alTocar != null) m = m.clickable(onClick = alTocar)
    Row(m.heightIn(min = Alto.controlChico).padding(horizontal = Esp.x2, vertical = Esp.x1), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Esp.x2), content = contenido)
}

/**
 * Un ítem de lista en dos renglones, como el `Item` de la maqueta: el título arriba y el detalle abajo,
 * apagado. Cada cosa tiene su lugar, así un nombre largo no desarma la fila.
 */
@Composable
fun Item(titulo: String, detalle: String?, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) {
    Renglon(modifier, alTocar) {
        Column(Modifier.weight(1f)) {
            Texto(titulo)
            detalle?.let { Texto(it, Tipo.chico, tenue = true) }
        }
    }
}

/** Las acciones de una caja: la principal pegada a la izquierda y la secundaria pegada a la derecha. */
@Composable
fun Acciones(modifier: Modifier = Modifier, contenido: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, content = contenido)

@Composable
fun Fila(modifier: Modifier = Modifier, contenido: @Composable RowScope.() -> Unit) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Esp.x2), content = contenido)

@Composable
fun Pila(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Esp.x3), content = contenido)

/**
 * Campo numérico con pasos: el rótulo arriba y, en una sola caja, −, el número (editable con el teclado)
 * y +. Acepta coma o punto; vacío es null.
 */
@Composable
fun CampoNumero(rotulo: String, texto: String, alCambiar: (String) -> Unit, paso: Double, modifier: Modifier = Modifier) {
    val c = Tema.c
    fun mover(d: Double) {
        val v = texto.replace(',', '.').toDoubleOrNull() ?: 0.0
        alCambiar(entreno.nucleo.fmt(v + d))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Esp.x1)) {
        Texto(rotulo, Tipo.rotulo, tenue = true)
        Row(Modifier.fillMaxWidth().height(Alto.control).clip(Radio.md).background(c.apagado), verticalAlignment = Alignment.CenterVertically) {
            Boton("", { mover(-paso) }, Variante.PLANO, icono = Iconos.Menos)
            BasicTextField(
                texto, alCambiar,
                Modifier.weight(1f),
                textStyle = Tipo.numero.copy(color = c.texto, fontFamily = Tema.fuente, textAlign = TextAlign.Center),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                cursorBrush = SolidColor(c.texto),
            )
            Boton("", { mover(paso) }, Variante.PLANO, icono = Iconos.Mas)
        }
    }
}

/**
 * Segmentado: una tira de opciones en una caja, la elegida en `primario`. Tocar la elegida la suelta
 * (`alElegir(null)`), para los valores que pueden quedar vacíos, como el RPE.
 */
@Composable
fun Segmentado(opciones: List<String>, elegida: Int?, alElegir: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val c = Tema.c
    Row(
        modifier.fillMaxWidth().clip(Radio.md).background(c.apagado).padding(Alto.borde * 2),
        horizontalArrangement = Arrangement.spacedBy(Alto.borde * 2),
    ) {
        opciones.forEachIndexed { i, o ->
            val si = i == elegida
            Box(
                Modifier.weight(1f).height(Alto.controlChico).clip(Radio.sm)
                    .background(suave(if (si) c.primario else c.primario.copy(alpha = 0f)))
                    .clickable { alElegir(if (si) null else i) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(o, style = (if (si) Tipo.fuerte else Tipo.chico).copy(color = suave(if (si) c.textoPrimario else c.textoApagado), fontFamily = Tema.fuente))
            }
        }
    }
}

/** Campo de texto, con una `pista` mientras está vacío: de una línea o, con `largo`, de las que haga falta. */
@Composable
fun CampoTexto(texto: String, alCambiar: (String) -> Unit, modifier: Modifier = Modifier, largo: Boolean = false, pista: String? = null) {
    val c = Tema.c
    BasicTextField(
        texto, alCambiar,
        modifier.fillMaxWidth().clip(Radio.md).background(c.apagado).padding(Esp.x3),
        textStyle = Tipo.cuerpo.copy(color = c.texto, fontFamily = Tema.fuente),
        singleLine = !largo,
        cursorBrush = SolidColor(c.texto),
        decorationBox = { campo ->
            Box {
                if (texto.isEmpty() && pista != null) Texto(pista, tenue = true)
                campo()
            }
        },
    )
}

/** Barra de progreso: `fraccion` entre 0 y 1. */
@Composable
fun Barra(fraccion: Float, modifier: Modifier = Modifier) {
    val c = Tema.c
    val llena by animateFloatAsState(fraccion.coerceIn(0f, 1f), Mov.acomodo())
    Box(modifier.fillMaxWidth().height(Alto.barra).clip(Radio.lleno).background(c.apagado)) {
        Box(Modifier.fillMaxWidth(llena).height(Alto.barra).clip(Radio.lleno).background(c.texto))
    }
}

@Composable
fun Separador() = Box(Modifier.fillMaxWidth().height(Alto.borde).background(Tema.c.borde))

/** Aviso en una caja: `nivel` alto pinta el borde de peligro. */
@Composable
fun AvisoCaja(texto: String, alto: Boolean = false) {
    val c = Tema.c
    Box(Modifier.fillMaxWidth().clip(Radio.lg).border(Alto.borde, if (alto) c.peligro else c.aviso, Radio.lg).padding(Esp.x3)) {
        Texto(texto, Tipo.chico)
    }
}
