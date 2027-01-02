package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Cardio
import entreno.nucleo.EventoMarcha
import entreno.nucleo.Formato
import entreno.nucleo.GuionesRotacion
import entreno.nucleo.Lugar
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.PasoPlano
import entreno.nucleo.PlanCarrera
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoEvento
import entreno.nucleo.Tramos
import entreno.nucleo.fmt
import entreno.nucleo.hecho
import entreno.nucleo.metrosEnCinta
import entreno.nucleo.posicion
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Portada
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

/** El RPE de la sesión, como en la lámina aprobada. */
val RPES = listOf(5.0, 6.0, 7.0, 8.0, 9.0, 10.0)

/** Un número de un campo, con coma o punto; null si no se entiende. */
fun numero(t: String): Double? = t.trim().replace(',', '.').toDoubleOrNull()

/**
 * Al terminar: los tramos completos y los metros del cortado (ya calculados con `hecho()` y corregibles),
 * la distancia (en cinta, la de las velocidades), la velocidad del final del umbral en cinta, el RPE y
 * una nota. Pulso, cadencia y la distancia de la calle llegan al importar la carrera del reloj.
 */
@Composable
fun CardioFin(e: Estado, m: MarchaEnCurso, pasos: List<PasoPlano>) {
    val carreras by e.carreras.collectAsState()
    // Lo hecho hasta el último evento; si terminó por tiempo, hasta ahora (el paso final ya cerró).
    val eventos = remember(m.eventos) { m.eventos + EventoMarcha(e.ahora(), TipoEvento.FIN) }
    val lo = remember(eventos) { hecho(pasos, eventos) }
    val escalon = m.guion.escalon?.takeIf { m.tipo == TipoCarrera.ESPECIFICA }
    var completos by remember { mutableStateOf(lo.completos.toString()) }
    var cortado by remember { mutableStateOf(lo.cortadoMetros?.toString() ?: "") }
    val test = m.tipo == TipoCarrera.TEST
    // La pista no cambia en esta pantalla: se mide una vez.
    val medidos = remember { e.accionesCardio.metrosMedidos(m) }
    var km by remember {
        mutableStateOf(
            if (test) fmt(entreno.nucleo.ProgresoCardio.METROS_TEST / 1000)
            else (if (m.lugar == Lugar.CINTA) metrosEnCinta(pasos, eventos) else medidos)?.let { Formato.kg(it / 1000) } ?: "",
        )
    }
    // Solo el umbral con tramos: la progresiva arranca en esa velocidad pero no la cambia.
    val umbralCinta = m.guion.id == "rotacion-umbral" && m.lugar == Lugar.CINTA
    var velocidad by remember {
        mutableStateOf(fmt(Cardio.velocidadUmbral(carreras) ?: pasos.lastOrNull { it.paso.rpe != null }?.paso?.kmh ?: GuionesRotacion.UMBRAL_INICIAL_KMH))
    }
    var rpe by remember { mutableStateOf<Int?>(null) }
    var nota by remember { mutableStateOf("") }

    Portada("Listo", "${m.guion.nombre} · hoy")
    if (escalon != null) Caja {
        CampoNumero("tramos completos de ${escalon.metros} m", completos, { completos = it }, 1.0)
        CampoNumero("metros del tramo cortado", cortado, { cortado = it }, 50.0)
        val n = completos.toIntOrNull() ?: 0
        val aRitmo = n * escalon.metros + (cortado.toIntOrNull() ?: 0)
        val i = PlanCarrera.ESCALONES.indexOfFirst { it.metros == escalon.metros && it.pausa == escalon.pausa }
        val sig = PlanCarrera.ESCALONES.getOrNull(i + 1)
        Texto(
            "${fmtMiles(aRitmo)} m a ritmo." + if (sig != null) " Con ${escalon.reps} completos pasás a ${sig.metros} m" + (if (sig.pausa != escalon.pausa) " con ${Cardio.duracion(sig.pausa)} de pausa." else ".") else "",
            Tipo.chico, tenue = true,
        )
        if (m.lugar == Lugar.CALLE) Texto("Afuera, al importar la carrera del reloj se cuentan los tramos con los metros que midió.", Tipo.chico, tenue = true)
    }
    if (umbralCinta) Caja {
        CampoNumero("velocidad con la que terminaste (km/h)", velocidad, { velocidad = it }, 0.1)
        Texto("La próxima umbral en cinta arranca ahí.", Tipo.chico, tenue = true)
    }
    if (test) entreno.nucleo.segundosAbiertos(pasos, eventos)?.let { s ->
        Caja { Texto("Test: ${entreno.nucleo.Formato.reloj(s.toDouble())}", Tipo.titulo); Texto(if (posicion(pasos, eventos, eventos.last().ts).meta != null) "2.400 m medidos con el GPS del teléfono." else "El tiempo del tramo abierto. La distancia exacta llega con el archivo del reloj.", Tipo.chico, tenue = true) }
    }
    CampoNumero(if (test) "kilómetros del test" else "kilómetros", km, { km = it }, 0.1)
    if (m.gps && !test && medidos == null) Texto("El GPS no cubrió toda la salida: la distancia la anotás vos.", Tipo.chico, tenue = true)
    Column {
        Texto("RPE DE LA SESIÓN", Tipo.rotulo, tenue = true)
        Segmentado(RPES.map { fmt(it) }, rpe, { rpe = it })
    }
    Column {
        Texto("NOTA", Tipo.rotulo, tenue = true)
        CampoTexto(nota, { nota = it })
    }
    Texto("Pulso y cadencia${if (m.lugar == Lugar.CALLE) ", y la distancia si no la sabés," else ""} se completan al importar la carrera del reloj.", Tipo.chico, tenue = true)
    Boton(
        "Guardar carrera",
        {
            val tramos = escalon?.let { Tramos(it.metros, completos.toIntOrNull() ?: 0, it.pausa, cortado.toIntOrNull()?.takeIf { c -> c > 0 }) }
            e.hacerCardio {
                terminar(rpe?.let { RPES[it] }, nota.trim(), tramos, (numero(km) ?: 0.0) * 1000, numero(velocidad).takeIf { umbralCinta })
            }
        },
        Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth(),
    )
    var descartando by remember { mutableStateOf(false) }
    if (descartando) Fila {
        Texto("No queda registrada.", Tipo.chico, modifier = Modifier.weight(1f))
        Boton("No", { descartando = false }, Variante.PLANO, chico = true)
        Boton("Descartar", { e.hacerCardio { descartar() } }, Variante.PELIGRO, chico = true)
    } else Acciones {
        Boton("Descartar", { descartando = true }, Variante.PLANO, chico = true, icono = Iconos.Cerrar)
    }
}

/** "2.250". */
fun fmtMiles(n: Int): String = n.toString().reversed().chunked(3).joinToString(".").reversed()
