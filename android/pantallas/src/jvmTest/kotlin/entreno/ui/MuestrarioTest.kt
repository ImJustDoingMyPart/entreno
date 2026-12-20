package entreno.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import entreno.ui.piezas.Pila
import entreno.ui.tema.ConTema
import entreno.ui.tema.Esp
import entreno.ui.tema.Tema
import entreno.ui.vistas.laminas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Dibuja cada lámina del muestrario en claro y oscuro, al ancho del teléfono, en `build/muestrario/`. */
class MuestrarioTest {
    // 412 de ancho lógico a densidad 2, y alto de sobra: después se recorta al alto que ocupó.
    private val densidad = 2f
    private val ancho = 824
    private val altoMaximo = 3200

    private val inter = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
            Font(File("../app/src/main/res/font/inter.ttf"), w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
        },
    )

    @Test
    fun dibujar() {
        val salida = File("build/muestrario").apply { mkdirs() }
        for (l in laminas) for (oscuro in listOf(false, true)) {
            var alto = 0
            ImageComposeScene(ancho, altoMaximo, Density(densidad)) {
                ConTema(inter, oscuro) {
                    Box(Modifier.fillMaxWidth().onSizeChanged { alto = it.height }.background(Tema.c.fondo).padding(Esp.x4)) {
                        Pila { l.contenido() }
                    }
                }
            }.use { escena ->
                val imagen = escena.render()
                assertTrue(alto in 1 until altoMaximo, "${l.nombre}: alto $alto")
                val recorte = Surface.makeRasterN32Premul(ancho, alto).apply {
                    canvas.drawImage(imagen, 0f, 0f)
                }.makeImageSnapshot(IRect.makeWH(ancho, alto))!!
                File(salida, "${l.nombre}-${if (oscuro) "oscuro" else "claro"}.png")
                    .writeBytes(recorte.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }
}
