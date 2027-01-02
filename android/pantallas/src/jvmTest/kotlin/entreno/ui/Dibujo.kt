package entreno.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import entreno.datos.Acciones
import entreno.datos.AccionesCardio
import entreno.datos.EstadoRespaldo
import entreno.datos.abrirBase
import entreno.nucleo.Carrera
import entreno.nucleo.Fin
import entreno.nucleo.Guion
import entreno.nucleo.Lugar
import entreno.nucleo.MetaCardio
import entreno.nucleo.Paso
import entreno.nucleo.Repetir
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoRot
import entreno.nucleo.Tramos
import entreno.ui.piezas.Pila
import entreno.ui.tema.ConTema
import entreno.ui.tema.Esp
import entreno.ui.tema.Tema
import entreno.ui.vistas.Cardio
import entreno.ui.vistas.CardioAntes
import entreno.ui.vistas.EditorGuion
import entreno.ui.vistas.PantallaMeta
import entreno.ui.vistas.PantallaProgreso
import entreno.ui.vistas.RegistrarCarrera
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Lo común de los tests que dibujan pantallas reales en la PC. */
internal val inter = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font(File("../app/src/main/res/font/inter.ttf"), w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
    },
)

internal class Falsa : Plataforma {
override fun sonar(s: Sonido) = Unit
override fun vibrar() = Unit
override fun pantallaEncendida(si: Boolean) = Unit
override fun alCambiar() = Unit
override fun elegirRespaldo() = Unit
override fun copiar(texto: String) = Unit
override fun pegar(): String? = null
override fun guardarRespaldo(nombre: String, contenido: String) = Unit
override val respaldoAuto = MutableStateFlow(EstadoRespaldo())
override fun elegirCarpeta() = Unit
override fun respaldarAhora() = Unit
override fun pedirPermisos() = Unit
override fun faltantes() = emptyList<String>()
override val voz = MutableStateFlow<String?>(null)
override val version = "prueba"
override val fuente = FontFamily.Default
override val rutaRegistro = ""
override fun elegirFit() = Unit
override fun escuchar(frases: List<String>) = Unit
override val gps = MutableStateFlow(EstadoGps.LISTO)
override fun pedirGps() = Unit
/** El mapa es de Android: en la PC queda el hueco, con el color del fondo del tema. */
@Composable
override fun Mapa(lineas: List<List<entreno.nucleo.PuntoPista>>, colores: ColoresMapa, interactivo: Boolean, modifier: Modifier) = Box(modifier.background(Tema.c.apagado))
}

internal fun dibujar(nombre: String, tope: Int = 3600, espera: Boolean = false, contenido: @Composable () -> Unit) {
    val salida = File("build/pantallas").apply { mkdirs() }
    for (oscuro in listOf(false, true)) {
        var alto = 0
        ImageComposeScene(824, tope, Density(2f)) {
            ConTema(inter, oscuro) {
                Box(Modifier.fillMaxWidth().onSizeChanged { alto = it.height }.background(Tema.c.fondo).padding(Esp.x4)) { Pila { contenido() } }
            }
        }.use { escena ->
            // Dos cuadros: el primero junta los flujos, el segundo dibuja con ellos.
            escena.render(0)
            // Lo que la pantalla lee de la base por su cuenta llega unos cuadros después.
            if (espera) for (i in 1..15) { Thread.sleep(20); escena.render(i * 1_000_000L) }
            val imagen = escena.render(16_000_000)
            assertTrue(alto in 1 until tope, "$nombre: alto $alto")
            val recorte = Surface.makeRasterN32Premul(824, alto).apply { canvas.drawImage(imagen, 0f, 0f) }.makeImageSnapshot(IRect.makeWH(824, alto))!!
            File(salida, "$nombre-${if (oscuro) "oscuro" else "claro"}.png").writeBytes(recorte.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }
}
