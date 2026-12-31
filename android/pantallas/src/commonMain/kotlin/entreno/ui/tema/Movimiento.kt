package entreno.ui.tema

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch

/** Duraciones en milisegundos. */
object Dur {
    /** Lo que se va: rápido, para no hacer esperar a lo que llega. */
    const val sale = 90
    const val corta = 150
    /** Lo que llega, después de que se fue lo anterior. */
    const val entra = 210
    /** Un cambio de tamaño, y lo que baja o se pliega. */
    const val media = 250
    /** Lo que recorre pantalla: la hoja que sube y una pantalla que entra. */
    const val larga = 300
}

/** Las curvas de Material 3: frena al llegar, acelera al irse. */
private val Frena = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val Acelera = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private val Pareja = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Cuánto se corre una pantalla al entrar o salir: un décimo del ancho. */
private const val PASO = 10

/**
 * El movimiento de la app, en un solo lugar: fuera de `ui/tema/` no se escribe un `tween` (lo controla
 * `EscalaTest`). Quien apaga las animaciones en el teléfono no ve ninguna: lo resuelve Compose.
 */
object Mov {
    /** Un estado que cambia en su lugar: un color, la perilla. */
    fun <T> estado(): FiniteAnimationSpec<T> = tween(Dur.corta, easing = Pareja)
    /** Algo que cambia de tamaño o de sitio. */
    fun <T> acomodo(): FiniteAnimationSpec<T> = tween(Dur.media, easing = Pareja)
    /** El tamaño de un relevo: se acomoda cuando lo viejo ya se apagó, así lo de abajo no le pasa por encima. */
    fun <T> trasSalir(): FiniteAnimationSpec<T> = tween(Dur.entra, delayMillis = Dur.sale, easing = Pareja)
    fun <T> quieto(): FiniteAnimationSpec<T> = snap()

    private val llega: FiniteAnimationSpec<Float> = tween(Dur.entra, delayMillis = Dur.sale, easing = Frena)
    private val seVa: FiniteAnimationSpec<Float> = tween(Dur.sale, easing = Acelera)

    /** Una cosa reemplaza a otra en el mismo lugar: la vieja se apaga y recién entonces aparece la nueva. */
    fun relevo(): ContentTransform = fadeIn(llega) togetherWith fadeOut(seVa)

    /** Se entra a una pantalla desde otra: viene de la derecha. */
    fun adelante(): ContentTransform =
        (slideInHorizontally(tween(Dur.larga, easing = Pareja)) { it / PASO } + fadeIn(llega)) togetherWith
            (slideOutHorizontally(tween(Dur.larga, easing = Pareja)) { -it / PASO } + fadeOut(seVa))

    /** Se vuelve: lo mismo al revés. */
    fun atras(): ContentTransform =
        (slideInHorizontally(tween(Dur.larga, easing = Pareja)) { -it / PASO } + fadeIn(llega)) togetherWith
            (slideOutHorizontally(tween(Dur.larga, easing = Pareja)) { it / PASO } + fadeOut(seVa))

    /** Algo que se suma a una pantalla: hace lugar y aparece. */
    val desplegar: EnterTransition = expandVertically(acomodo(), Alignment.Top) + fadeIn(llega)
    val plegar: ExitTransition = fadeOut(seVa) + shrinkVertically(acomodo(), Alignment.Top)

    val veloEntra: EnterTransition = fadeIn(tween(Dur.larga))
    val veloSale: ExitTransition = fadeOut(tween(Dur.media))
    val hojaSube: EnterTransition = slideInVertically(tween(Dur.larga, easing = Frena)) { it }
    val hojaBaja: ExitTransition = slideOutVertically(tween(Dur.media, easing = Acelera)) { it }
}

/**
 * La respuesta al dedo: un velo del color del texto que aparece al apretar y se apaga al soltar. Sin esto,
 * Compose sin Material pone un velo negro, que sobre el fondo negro no se ve.
 */
internal data class Pulsacion(val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Nodo(interactionSource, color)

    private class Nodo(private val fuente: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
        private val velo = Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                fuente.interactions.collect { x ->
                    when (x) {
                        // Entero de una: un toque corto también se tiene que ver.
                        is PressInteraction.Press -> velo.snapTo(Opacidad.pulsado)
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch { velo.animateTo(0f, tween(Dur.media)) }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (velo.value > 0f) drawRect(color, alpha = velo.value)
        }
    }
}
