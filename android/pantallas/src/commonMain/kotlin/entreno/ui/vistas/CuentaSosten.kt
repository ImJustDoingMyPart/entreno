package entreno.ui.vistas

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Formato
import entreno.nucleo.Sosten
import entreno.ui.Estado
import entreno.ui.Sonido
import entreno.ui.piezas.Barra
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo
import kotlinx.coroutines.delay

/**
 * La cuenta regresiva de una serie sostenida. No guarda nada: al terminar o soltar deja los segundos en el
 * campo (`clave` es la serie: al pasar a otra, la cuenta se corta), y la serie se anota con "Hecho" como cualquier otra. Se puede volver a arrancar para el otro lado.
 */
@Composable
internal fun CuentaSosten(e: Estado, clave: Any, segundos: Int, sigue: Boolean, postura: Boolean = true, alTerminar: (Int) -> Unit) {
    var inicio by remember(clave) { mutableStateOf<Long?>(null) }
    var objetivo by remember { mutableIntStateOf(0) }
    var ahora by remember { mutableLongStateOf(0L) }

    LaunchedEffect(inicio) {
        val desde = inicio ?: return@LaunchedEffect
        var anterior: Sosten.Cuenta? = null
        while (true) {
            ahora = e.ahora()
            val c = Sosten.cuenta(ahora - desde, objetivo, sigue)
            val previa = anterior
            // Tic en los tres últimos segundos de cada fase; vibra al empezar y pita al llegar.
            if (previa != null && c.fase == Sosten.Fase.SOSTENER && previa.fase == Sosten.Fase.PREPARAR) e.plataforma.vibrar()
            val llego = c.llevados >= objetivo && (previa?.llevados ?: 0) < objetivo
            if (llego) {
                e.plataforma.sonar(Sonido.FIN)
                e.plataforma.vibrar()
            } else if (c.llevados < objetivo && c.reloj in 1..3 && c.reloj != previa?.reloj) e.plataforma.sonar(Sonido.TIC)
            anterior = c
            if (c.fase == Sosten.Fase.LISTO) {
                alTerminar(objetivo)
                inicio = null
                break
            }
            delay(100)
        }
    }

    val desde = inicio
    if (desde == null) {
        RelojSosten(null, segundos, postura) {
            ahora = e.ahora()
            objetivo = segundos
            inicio = ahora
            // Ya se está haciendo la serie: el descanso no tiene que sonar en el medio.
            if (e.descanso.value != null) e.hacer { terminarDescanso() }
        }
    } else {
        val c = Sosten.cuenta(ahora - desde, objetivo, sigue)
        RelojSosten(c, objetivo, postura) {
            if (c.fase == Sosten.Fase.SOSTENER && c.llevados > 0) alTerminar(c.llevados)
            inicio = null
        }
    }
}

/** Lo que se ve de la cuenta: el botón de arrancar o el reloj corriendo. */
@Composable
internal fun RelojSosten(c: Sosten.Cuenta?, segundos: Int, postura: Boolean = true, alTocar: () -> Unit) {
    if (c == null) {
        Boton("Arrancar ${Formato.reloj(segundos.toDouble())}", alTocar, activo = segundos > 0, icono = Iconos.Descanso, modifier = Modifier.fillMaxWidth())
        return
    }
    val preparando = c.fase == Sosten.Fase.PREPARAR
    Texto(if (preparando) "Acomodate" else if (postura) "Sostené" else "Dale", Tipo.rotulo, tenue = true)
    Texto(
        Formato.reloj(c.reloj.toDouble()), Tipo.reloj, tenue = preparando, color = if (!preparando && c.llevados >= segundos) Tema.c.bien else null,
        modifier = Modifier.fillMaxWidth(), centrado = true,
    )
    Barra(c.fraccion.toFloat())
    Boton(if (preparando) "Cancelar" else if (postura) "Solté" else "Cortar acá", alTocar, Variante.NORMAL, icono = if (preparando) Iconos.Cerrar else Iconos.Hecho, modifier = Modifier.fillMaxWidth())
}
