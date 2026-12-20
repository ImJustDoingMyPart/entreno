package entreno.ui.piezas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import entreno.ui.tema.Alto
import entreno.ui.tema.Esp
import entreno.ui.tema.Radio
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/** Tabla chica: la primera columna tenue, la última alineada al final. `pesos` reparte el ancho. */
@Composable
fun Tabla(cabecera: List<String>, filas: List<List<String>>, pesos: List<Float>, modifier: Modifier = Modifier) {
    val c = Tema.c
    @Composable
    fun fila(celdas: List<String>, esCabecera: Boolean) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Esp.x3, vertical = Esp.x2),
            horizontalArrangement = Arrangement.spacedBy(Esp.x2),
        ) {
            celdas.forEachIndexed { i, x ->
                val estilo = Tipo.chico.copy(
                    fontFeatureSettings = "tnum",
                    textAlign = if (i == celdas.lastIndex) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start,
                )
                Texto(x, estilo, tenue = esCabecera || i == 0, modifier = Modifier.weight(pesos[i]))
            }
        }
    }
    Column(modifier.fillMaxWidth().clip(Radio.lg).background(c.caja).border(Alto.borde, c.borde, Radio.lg)) {
        Column(Modifier.background(c.apagado)) { fila(cabecera, true) }
        for (f in filas) {
            Separador()
            fila(f, false)
        }
    }
}

/**
 * La curva del e1RM, dibujada a mano (sin biblioteca de gráficos): una línea con un punto por sesión y
 * debajo los extremos. Con un solo valor dibuja el punto en el medio.
 */
@Composable
fun Grafico(valores: List<Double>, desde: String, hasta: String, modifier: Modifier = Modifier) {
    val c = Tema.c
    if (valores.isEmpty()) return
    val min = valores.min()
    val max = valores.max()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Esp.x1)) {
        Texto(entreno.nucleo.fmt(max), Tipo.rotulo, tenue = true)
        Canvas(Modifier.fillMaxWidth().height(Alto.grafico)) {
            val r = Alto.punto.toPx()
            val borde = r + Alto.trazo.toPx()
            val puntos = valores.mapIndexed { i, v ->
                val x = if (valores.size == 1) size.width / 2 else borde + (size.width - 2 * borde) * i / (valores.size - 1)
                val y = if (max == min) size.height / 2 else borde + (size.height - 2 * borde) * ((max - v) / (max - min)).toFloat()
                Offset(x, y)
            }
            for (y in listOf(borde, size.height / 2, size.height - borde)) drawLine(c.borde, Offset(0f, y), Offset(size.width, y), Alto.borde.toPx())
            val linea = Path().apply {
                moveTo(puntos[0].x, puntos[0].y)
                for ((a, b) in puntos.zipWithNext()) {
                    val medio = (a.x + b.x) / 2
                    cubicTo(medio, a.y, medio, b.y, b.x, b.y)
                }
            }
            drawPath(linea, c.serie, style = Stroke(Alto.trazo.toPx(), cap = StrokeCap.Round))
            for (p in puntos) {
                drawCircle(c.fondo, r, p)
                drawCircle(c.serie, r, p, style = Stroke(Alto.trazo.toPx()))
            }
        }
        Texto(entreno.nucleo.fmt(min), Tipo.rotulo, tenue = true)
        Acciones {
            Texto(desde, Tipo.rotulo, tenue = true)
            Texto(hasta, Tipo.rotulo, tenue = true)
        }
    }
}
