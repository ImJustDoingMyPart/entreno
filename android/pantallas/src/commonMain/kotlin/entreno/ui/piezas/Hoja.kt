package entreno.ui.piezas

import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import entreno.ui.tema.Alto
import entreno.ui.tema.Mov
import entreno.ui.tema.Esp
import entreno.ui.tema.Opacidad
import entreno.ui.tema.Radio
import entreno.ui.tema.Tema

/** El cuerpo de la hoja: el agarre arriba y el contenido. Suelto para poder verlo en el muestrario. */
@Composable
fun CuerpoHoja(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    val c = Tema.c
    Column(
        modifier.fillMaxWidth().acomoda().clip(Radio.hoja).background(c.hoja)
            // Un toque dentro de la hoja no la cierra.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(top = Esp.x3).size(Alto.agarreAncho, Alto.agarreAlto).clip(Radio.lleno).background(c.apagado))
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Esp.x4),
            verticalArrangement = Arrangement.spacedBy(Esp.x4),
            content = contenido,
        )
    }
}

/**
 * La hoja que sube desde abajo, sobre toda la pantalla: se pone como último hijo de un `Box` que la
 * ocupe. Está abierta mientras haya `contenido`; al cerrarse baja mostrando el último. Se cierra tocando
 * el velo; el gesto de atrás lo conecta quien la usa.
 */
@Composable
fun Hoja(contenido: (@Composable ColumnScope.() -> Unit)?, alCerrar: () -> Unit) {
    val abierta = contenido != null
    val ultimo = remember { mutableListOf<@Composable ColumnScope.() -> Unit>() }
    if (contenido != null) {
        ultimo.clear()
        ultimo += contenido
    }
    AnimatedVisibility(abierta, enter = Mov.veloEntra, exit = Mov.veloSale) {
        Box(
            Modifier.fillMaxSize().background(Tema.c.velo.copy(alpha = Opacidad.velo))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = alCerrar),
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(abierta, enter = Mov.hojaSube, exit = Mov.hojaBaja) {
            // Mientras baja ya no responde: un segundo toque repetiría la acción.
            CuerpoHoja(if (abierta) Modifier else Modifier.sinToques()) { ultimo.firstOrNull()?.invoke(this) }
        }
    }
}

private fun Modifier.sinToques() = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}
