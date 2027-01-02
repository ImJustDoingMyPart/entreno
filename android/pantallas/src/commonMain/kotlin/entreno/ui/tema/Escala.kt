package entreno.ui.tema

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * La escala cerrada, en un solo lugar (PLAN-nativo.md, "Estética y coherencia"). Sale de
 * `rediseno-maqueta/maqueta/src/app.css`: radios derivados de `--radius` (0,625 rem = 10), espacios en
 * grilla de 4, tipos por rol y los colores de sus roles en claro y oscuro (oscuro con fondo negro puro).
 * Fuera de este archivo no se escribe un `.dp`, un `.sp` ni un `Color(…)`: lo controla `EscalaTest`.
 *
 * Un solo radio para cajas y listas (`lg`). La aprobación estética se da en el muestrario.
 */
object Esp {
    val x1 = 4.dp
    val x2 = 8.dp
    val x3 = 12.dp
    val x4 = 16.dp
    val x6 = 24.dp
    val x8 = 32.dp
    val x12 = 48.dp
}

object Radio {
    val sm = RoundedCornerShape(6.dp)
    val md = RoundedCornerShape(8.dp)
    val lg = RoundedCornerShape(10.dp)
    /** La hoja que sube desde abajo: redondeada solo arriba. */
    val hoja = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    val lleno = RoundedCornerShape(percent = 50)
}

object Alto {
    /** Botón y campo: el mínimo para tocar con el pulgar. */
    val control = 48.dp
    val controlChico = 36.dp
    val borde = 1.dp
    val barra = 4.dp
    val interruptorAncho = 44.dp
    val interruptorAlto = 24.dp
    val perilla = 20.dp
    val agarreAncho = 48.dp
    val agarreAlto = 6.dp
    val grafico = 160.dp
    /** El recorrido en el detalle de una carrera. */
    val mapa = 240.dp
    val trazo = 2.dp
    val punto = 3.dp
    /** Una pantalla que se desliza por dentro, dibujada en el muestrario. */
    val muestra = 760.dp
}

/** Los glifos: 16 en botones y renglones (`size-4` de la maqueta), 20 sueltos y en la barra (`size-5`). */
object TamIcono {
    val chico = 16.dp
    val normal = 20.dp
}

object Tipo {
    private val tabular = "tnum"
    val rotulo = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)
    val chico = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val cuerpo = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val fuerte = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    /** El nombre de la pantalla ("Hoy", "Progreso"). */
    val portada = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)
    /** La cifra grande de una pantalla (el e1RM). */
    val cifra = TextStyle(fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = tabular)
    val titulo = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val numero = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = tabular)
    val reloj = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = tabular)
}

object Opacidad {
    const val apagado = 0.38f
    const val velo = 0.5f
    /** El fondo de la fila actual: un lavado del primario. */
    const val lavado = 0.07f
    /** El velo sobre lo que se está apretando. */
    const val pulsado = 0.12f
}

@Immutable
data class Colores(
    val fondo: Color,
    val texto: Color,
    val caja: Color,
    val apagado: Color,
    val textoApagado: Color,
    val borde: Color,
    val primario: Color,
    val textoPrimario: Color,
    val peligro: Color,
    val bien: Color,
    val aviso: Color,
    /** La hoja inferior. */
    val hoja: Color,
    /** Lo que oscurece detrás de la hoja. */
    val velo: Color,
    /** La línea de un gráfico: el único color que no es un estado. */
    val serie: Color,
)

private val Claro = Colores(
    fondo = Color(0xFFFFFFFF), texto = Color(0xFF0A0A0A), caja = Color(0xFFFFFFFF), apagado = Color(0xFFF5F5F5),
    textoApagado = Color(0xFF737373), borde = Color(0xFFE5E5E5), primario = Color(0xFF171717), textoPrimario = Color(0xFFFAFAFA),
    peligro = Color(0xFFE7000B), bien = Color(0xFF00BC7D), aviso = Color(0xFFFE9A00),
    hoja = Color(0xFFFFFFFF), velo = Color(0xFF000000), serie = Color(0xFF4B7BEC),
)

/** Oscuro de teléfono: el fondo es negro puro (píxel apagado en AMOLED) y las cajas flotan en gris. */
private val Oscuro = Colores(
    fondo = Color(0xFF000000), texto = Color(0xFFFAFAFA), caja = Color(0xFF141414), apagado = Color(0xFF232323),
    textoApagado = Color(0xFFA1A1A1), borde = Color(0x1AFFFFFF), primario = Color(0xFFE5E5E5), textoPrimario = Color(0xFF171717),
    peligro = Color(0xFFFF6467), bien = Color(0xFF00BC7D), aviso = Color(0xFFFE9A00),
    hoja = Color(0xFF0F0F0F), velo = Color(0xFF000000), serie = Color(0xFF4B7BEC),
)

val LocalColores = staticCompositionLocalOf { Oscuro }

/** Inter, la de la maqueta: la carga `:app` (el archivo vive en sus recursos) y la pasa a `ConTema`. */
val LocalFuente = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

object Tema {
    val c: Colores @Composable get() = LocalColores.current
    val fuente: FontFamily @Composable get() = LocalFuente.current
}

@Composable
fun ConTema(fuente: FontFamily = FontFamily.Default, oscuro: Boolean = isSystemInDarkTheme(), contenido: @Composable () -> Unit) {
    val colores = if (oscuro) Oscuro else Claro
    CompositionLocalProvider(
        LocalColores provides colores,
        LocalFuente provides fuente,
        LocalIndication provides Pulsacion(colores.texto),
        content = contenido,
    )
}
