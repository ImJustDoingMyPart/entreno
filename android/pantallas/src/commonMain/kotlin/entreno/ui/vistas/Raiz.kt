package entreno.ui.vistas

import entreno.ui.piezas.Aparece
import entreno.ui.tema.Mov
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.Vista
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Hoja
import entreno.ui.piezas.Pestana
import entreno.ui.piezas.Pila
import entreno.ui.piezas.Separador
import entreno.ui.piezas.Variante
import entreno.ui.tema.ConTema
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tema

/**
 * La app: la pila de pantallas (Navigation 3) arriba, las pestañas abajo y la hoja encima de todo. Con
 * una sesión abierta arranca en el play; con una salida de Cardio en curso, en Cardio.
 */
@Composable
fun Raiz(e: Estado) {
    val abierta by e.abierta.collectAsState()
    val marcha by e.marcha.collectAsState()
    LaunchedEffect(abierta?.id) { if (abierta != null) e.vista = Vista.PLAY }
    LaunchedEffect(marcha?.eventos?.firstOrNull()?.ts) { if (marcha != null) e.vista = Vista.CARDIO }
    ConTema(e.plataforma.fuente) {
        Box(Modifier.fillMaxSize().background(Tema.c.fondo)) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                NavDisplay(
                    backStack = e.pila,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onBack = { e.volver() },
                    entryProvider = { d -> NavEntry(d, metadata = mapOf(PESTANA to (d is Destino.Raiz))) { Pantalla(e, d) } },
                    // Cambiar de pestaña es un relevo; entrar y volver corren la pantalla.
                    transitionSpec = { if (targetState.entries.last().metadata[PESTANA] == true) Mov.relevo() else Mov.adelante() },
                    popTransitionSpec = { Mov.atras() },
                    predictivePopTransitionSpec = { Mov.atras() },
                )
                Separador()
                Fila(Modifier.fillMaxWidth().padding(Esp.x2)) {
                    // Con una sesión abierta, «Hoy» es la sesión.
                    for ((v, nombre, icono) in listOf(
                        if (abierta != null) Triple(Vista.PLAY, "Sesión", Iconos.Descanso) else Triple(Vista.HOY, "Hoy", Iconos.Hoy),
                        Triple(Vista.PROGRAMA, "Programa", Iconos.Programa),
                        Triple(Vista.PROGRESO, "Progreso", Iconos.Progreso),
                        Triple(Vista.CARDIO, "Cardio", Iconos.Correr),
                        Triple(Vista.AJUSTES, "Ajustes", Iconos.Ajustes),
                    )) Pestana(nombre, icono, e.vista == v || (v == Vista.HOY && e.vista == Vista.PLAY), { e.vista = v }, Modifier.weight(1f))
                }
            }
            val hoja = e.hoja
            NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = hoja != null, onBackCompleted = { e.hoja = null })
            Hoja(hoja) { e.hoja = null }
        }
    }
}

private const val PESTANA = "pestana"

/** Una pantalla de la pila, con el mensaje de error arriba y desplazable. */
@Composable
private fun Pantalla(e: Estado, d: Destino) {
    // Elegir desliza solo su lista: el buscador y el botón quedan fijos.
    if (d is Destino.Elegir) {
        Box(Modifier.fillMaxSize().padding(Esp.x4)) { PantallaElegir(e, d) }
        return
    }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Esp.x4)) {
        Pila {
            Aparece(e.mensaje) { m ->
                AvisoCaja(m)
                Boton("Entendido", { e.mensaje = null }, Variante.PLANO, chico = true, icono = Iconos.Cerrar)
            }
            when (d) {
                is Destino.Raiz -> when (d.vista) {
                    Vista.HOY -> Hoy(e)
                    Vista.PLAY -> Play(e)
                    Vista.PROGRAMA -> Programa(e)
                    Vista.PROGRESO -> Progreso(e)
                    Vista.CARDIO -> Cardio(e)
                    Vista.AJUSTES -> Ajustes(e)
                    Vista.MUESTRARIO -> Muestrario()
                }
                is Destino.Antes -> CardioAntes(e, d)
                is Destino.Editor -> EditorGuion(e, d.guion)
                is Destino.Registrar -> RegistrarCarrera(e, d)
                Destino.Meta -> PantallaMeta(e)
                Destino.Progreso -> PantallaProgreso(e)
                is Destino.Slot -> EditorSlot(e, d)
                is Destino.Elegir -> {}
                Destino.Rutinas -> PantallaRutinas(e)
                is Destino.Cuando -> PantallaCuando(e, d)
                Destino.Ejercicios -> PantallaEjercicios(e)
                is Destino.EditarEjercicio -> EditorEjercicio(e, d)
                Destino.Notacion -> PantallaNotacion(e)
                Destino.Opciones -> PantallaOpciones(e)
            }
        }
    }
}
