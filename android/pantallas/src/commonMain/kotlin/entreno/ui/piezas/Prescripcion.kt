package entreno.ui.piezas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import entreno.nucleo.Resaltar
import entreno.nucleo.Resaltar.TipoTramo
import entreno.ui.tema.Colores
import entreno.ui.tema.Esp
import entreno.ui.tema.Radio
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/** La carga en el color de la serie; el resto, en grises y pesos. */
private fun pintar(linea: String, c: Colores) = AnnotatedString.Builder().apply {
    for (t in Resaltar.resaltar(linea)) {
        val estilo = when (t.tipo) {
            TipoTramo.SERIES -> SpanStyle(color = c.texto)
            TipoTramo.REPS -> SpanStyle(color = c.texto, fontWeight = FontWeight.Bold)
            TipoTramo.INTENSIDAD -> SpanStyle(color = c.serie, fontWeight = FontWeight.Medium)
            TipoTramo.NOTA -> SpanStyle(color = c.textoApagado, fontStyle = FontStyle.Italic)
            TipoTramo.SIGNO -> SpanStyle(color = c.textoApagado)
        }
        pushStyle(estilo)
        append(t.texto)
        pop()
    }
}.toAnnotatedString()

/** El campo de prescripción: se colorea mientras se escribe y, debajo, dice qué entendió o qué no. */
@Composable
fun CampoPrescripcion(texto: String, alCambiar: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Tema.c
    BasicTextField(
        texto, alCambiar,
        modifier.fillMaxWidth().clip(Radio.md).background(c.apagado).padding(Esp.x3),
        textStyle = Tipo.cuerpo.copy(color = c.texto, fontFamily = Tema.fuente, fontFeatureSettings = "tnum"),
        cursorBrush = SolidColor(c.texto),
        visualTransformation = VisualTransformation { TransformedText(pintar(it.text, c), OffsetMapping.Identity) },
    )
}
