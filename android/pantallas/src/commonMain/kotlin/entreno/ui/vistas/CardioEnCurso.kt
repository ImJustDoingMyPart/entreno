package entreno.ui.vistas

import entreno.ui.piezas.Aparece
import entreno.ui.piezas.Relevo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import entreno.nucleo.Cardio
import entreno.nucleo.Formato
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.PasoPlano
import entreno.nucleo.Posicion
import entreno.nucleo.TipoEvento
import entreno.nucleo.fmt
import entreno.nucleo.plano
import entreno.nucleo.posicion
import entreno.nucleo.puedeDeshacer
import entreno.ui.Estado
import entreno.ui.EstadoGps
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Barra
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo
import kotlinx.coroutines.delay

private const val SEGUNDO_MS = 1000L
private const val SIGUEN = 2

/**
 * La salida en curso. La posición sale de los eventos guardados y la hora, igual que en la guía de voz.
 * Terminada (y pasada la ventana de «Deshacer»), la pantalla final.
 */
@Composable
fun CardioEnCurso(e: Estado, m: MarchaEnCurso) {
    var ahora by remember { mutableLongStateOf(e.ahora()) }
    val pasos = remember(m.guion, m.lugar, m.margen) { plano(m.guion, m.lugar, m.margen) }
    // Marca al cambiar el segundo del paso. Con la pantalla apagada no hay cuadros y queda esperando ahí.
    LaunchedEffect(pasos, m.eventos) {
        while (true) {
            withFrameNanos { }
            ahora = e.ahora()
            val p = posicion(pasos, m.eventos, ahora)
            delay(SEGUNDO_MS - (if (p.extra) p.msExtra else p.msEnPaso) % SEGUNDO_MS)
        }
    }
    val pos = posicion(pasos, m.eventos, ahora)
    val deshacer = puedeDeshacer(m.eventos, ahora)
    if (pos.terminada && !deshacer) {
        CardioFin(e, m, pasos)
        return
    }
    val gps by e.plataforma.gps.collectAsState()
    EnCurso(
        m.guion.nombre, pasos, pos, deshacer, m.eventos.last().tipo,
        alPausar = { e.hacerCardio { if (pos.enPausa) seguir() else pausar() } },
        alSaltar = { e.hacerCardio { saltar() } },
        alCortar = { e.hacerCardio { cortar() } },
        alTerminar = { e.hacerCardio { parar() } },
        alDeshacer = { e.hacerCardio { deshacer() } },
        alDescartar = { e.hacerCardio { descartar() } },
        sinGps = if (m.gps) faltaGps(gps) else null,
        alPedirGps = { e.plataforma.pedirGps() },
    )
}

/** Por qué no se puede grabar el recorrido; null si se puede. */
fun faltaGps(gps: EstadoGps): String? = when (gps) {
    EstadoGps.APAGADO -> "La ubicación del teléfono está apagada."
    EstadoGps.SIN_PERMISO -> "Falta el permiso de ubicación precisa."
    EstadoGps.LISTO -> null
}

/** El dibujo de la salida en curso, sin estado: lo usan la pantalla y el muestrario. */
@Composable
fun EnCurso(
    nombre: String,
    pasos: List<PasoPlano>,
    pos: Posicion,
    deshacer: Boolean,
    ultimo: TipoEvento,
    alPausar: () -> Unit = {},
    alSaltar: () -> Unit = {},
    alCortar: () -> Unit = {},
    alTerminar: () -> Unit = {},
    alDeshacer: () -> Unit = {},
    alDescartar: () -> Unit = {},
    /** La salida se graba y el GPS se cortó a mitad de camino. */
    sinGps: String? = null,
    alPedirGps: () -> Unit = {},
) {
    val total = Cardio.total(pasos)
    Cabecera(nombre, "${Formato.reloj(pos.totalActivo.toDouble())} de ${Cardio.aproximado(total).removePrefix("unos ")}")
    // Lo hecho: los pasos terminados más lo que va del actual.
    val hecho = pasos.take(maxOf(0, pos.paso)).sumOf { it.segundos ?: 0 } + pos.transcurrido
    Barra(if (total > 0) hecho.toFloat() / total else 0f)
    Relevo(pos, { Triple(it.terminada, it.extra, it.paso) }) { pos ->
        if (pos.terminada) {
            Caja(destacada = true) { Texto("Terminaste.", Tipo.titulo) }
        } else if (pos.extra) {
            CajaExtra(pos)
        } else {
            CajaPaso(pasos[pos.paso], pos)
            val siguen = Cardio.siguientes(pasos, pos.paso, SIGUEN)
            if (siguen.isNotEmpty()) Seccion("Sigue") {
                Grupo(siguen) { p -> FilaLista("${Cardio.titulo(p)} · ${p.segundos?.let(Cardio::duracion) ?: p.metros?.let { "${fmtMiles(it)} m" } ?: "abierto"}", Cardio.detalle(p.paso, conDuracion = false).ifEmpty { null }) }
            }
        }
    }
    Aparece(sinGps != null && !pos.terminada) { Fila {
        Texto("${sinGps.orEmpty()} No se está grabando.", Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
        Boton("Activar", alPedirGps, chico = true)
    } }
    Aparece(deshacer) { Fila {
        Texto(
            when (ultimo) {
                TipoEvento.CORTAR -> "Cortaste."
                TipoEvento.FIN -> "Tocaste «Terminar»."
                else -> "Saltaste el paso."
            },
            Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
        Boton("Deshacer", alDeshacer, Variante.PRIMARIO, chico = true, icono = Iconos.Deshacer)
    } }
    if (!pos.terminada && pos.extra) {
        Boton(if (pos.enPausa) "Seguir" else "Pausar", alPausar, modifier = Modifier.fillMaxWidth(), icono = if (pos.enPausa) Iconos.Empezar else null)
        Boton("Terminar", alTerminar, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
    } else if (!pos.terminada) {
        Acciones {
            Boton(if (pos.enPausa) "Seguir" else "Pausar", alPausar, icono = if (pos.enPausa) Iconos.Empezar else null)
            Boton("Saltar paso", alSaltar, Variante.PLANO, icono = Iconos.Saltar)
        }
        val calma = (pos.paso + 1..pasos.lastIndex).any { pasos[it].paso.calma } && !pasos[pos.paso].paso.calma
        Boton(if (calma) "Cortar y pasar a la vuelta a la calma" else "Cortar y terminar", alCortar, Variante.PRIMARIO, modifier = Modifier.fillMaxWidth())
    }
    var descartando by remember { mutableStateOf(false) }
    if (descartando) Fila {
        Texto("Se pierde la salida.", Tipo.chico, modifier = Modifier.weight(1f))
        Boton("No", { descartando = false }, Variante.PLANO, chico = true)
        Boton("Descartar", alDescartar, Variante.PELIGRO, chico = true)
    } else Boton("Descartar salida", { descartando = true }, Variante.PLANO, chico = true, icono = Iconos.Cerrar)
}

/** El guion se acabó y el reloj sigue: cuánto va de más, hasta «Terminar». */
@Composable
private fun CajaExtra(pos: Posicion) {
    Caja(destacada = true) {
        Fila {
            Insignia("extra")
            if (pos.enPausa) Insignia("en pausa", contorno = true)
        }
        Column(Modifier.fillMaxWidth()) {
            Texto(Formato.reloj(pos.segundosExtra.toDouble()), Tipo.cifra, centrado = true, modifier = Modifier.fillMaxWidth())
            Texto("de más; el guion ya terminó", Tipo.chico, tenue = true, centrado = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** El paso actual: qué es, a qué va y cuánto le queda. */
@Composable
fun CajaPaso(p: PasoPlano, pos: Posicion) {
    Caja(destacada = true) {
        Fila {
            Insignia(Cardio.titulo(p).lowercase())
            p.paso.kmh?.let { Insignia(if (p.llegada) "${if (p.sube) "subí" else "bajá"} a ${fmt(it)}" else "${fmt(it)} km/h", contorno = true) }
            p.paso.rpe?.let { if (!p.llegada) Insignia("RPE ${fmt(it)}", contorno = true) }
            if (pos.enPausa) Insignia("en pausa", contorno = true)
        }
        val d = p.segundos
        Column(Modifier.fillMaxWidth()) {
            Texto(Formato.reloj((if (d == null) pos.transcurrido else d - pos.transcurrido).toDouble()), Tipo.cifra, centrado = true, modifier = Modifier.fillMaxWidth())
            Texto(
                when {
                    p.metros != null -> "van; termina solo a los ${fmtMiles(p.metros!!)} m"
                    d == null -> "van; lo terminás con «Saltar paso»"
                    p.llegada -> "para que la cinta llegue"
                    else -> "quedan, de ${Formato.reloj(d.toDouble())}"
                },
                Tipo.chico, tenue = true, centrado = true, modifier = Modifier.fillMaxWidth(),
            )
        }
        p.paso.texto?.takeIf { it.isNotBlank() && !p.llegada }?.let { Texto(it, Tipo.chico, centrado = true, modifier = Modifier.fillMaxWidth()) }
    }
}
