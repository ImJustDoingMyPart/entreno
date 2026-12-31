package entreno.ui.piezas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import entreno.ui.tema.Mov

/** Lo que se suma a una pantalla (una confirmación, el descanso) hace lugar en vez de saltar. */
@Composable
fun Aparece(si: Boolean, contenido: @Composable () -> Unit) =
    AnimatedVisibility(si, enter = Mov.desplegar, exit = Mov.plegar) { Pila { contenido() } }

/** Como el anterior, para lo que existe solo si hay un dato: al irse se sigue viendo el último. */
@Composable
fun <T : Any> Aparece(valor: T?, contenido: @Composable (T) -> Unit) {
    val ultimo = remember { mutableListOf<T>() }
    if (valor != null) {
        ultimo.clear()
        ultimo += valor
    }
    Aparece(valor != null) { ultimo.firstOrNull()?.let { contenido(it) } }
}

/** Cuando cambia `clave`, lo viejo se apaga y lo nuevo aparece; con la misma clave, solo se actualiza. */
@Composable
fun <T> Relevo(valor: T, clave: (T) -> Any?, contenido: @Composable (T) -> Unit) =
    AnimatedContent(
        valor,
        transitionSpec = { Mov.relevo() using SizeTransform(clip = false) { _, _ -> Mov.trasSalir() } },
        contentKey = clave,
    ) { Pila { contenido(it) } }

/** Una caja que cambia de alto se estira. */
fun Modifier.acomoda(): Modifier = animateContentSize(Mov.acomodo())

/** Un color de estado (elegido, marcado) que cambia sin salto. */
@Composable
fun suave(color: Color): Color = animateColorAsState(color, Mov.estado()).value
