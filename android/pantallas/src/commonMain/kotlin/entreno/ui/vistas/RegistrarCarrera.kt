package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Calculos
import entreno.nucleo.Cardio
import entreno.nucleo.Carrera
import entreno.nucleo.Deporte
import entreno.nucleo.Formato
import entreno.nucleo.Lugar
import entreno.nucleo.PlanCarrera
import entreno.nucleo.TipoCarrera
import entreno.nucleo.Tramos
import entreno.nucleo.fmt
import entreno.nucleo.jsRound
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** Los tipos que se eligen al registrar: los de la rotación, el test y el libre. */
private val TIPOS = listOf(TipoCarrera.LARGA, TipoCarrera.ESPECIFICA, TipoCarrera.FACIL, TipoCarrera.UMBRAL, TipoCarrera.TEST, TipoCarrera.LIBRE)
private const val POR_FILA = 3

/**
 * Registrar a mano o con lo que trajo el reloj. Con otro deporte el tipo es libre, que no cuenta para la
 * rotación. Desde la rotación llega precargado (la específica con su escalón; el test con 2,4 km).
 */
@Composable
fun RegistrarCarrera(e: Estado, d: Destino.Registrar) {
    val r = rotacion(e)
    val reloj = if (d.reloj) e.delReloj else null
    val propuesta = d.tipo?.let { r.propuestas.getValue(it) }
    val zona = TimeZone.currentSystemDefault()
    var deporte by remember { mutableStateOf(Deporte.CORRER) }
    var tipo by remember { mutableStateOf(propuesta?.tipo ?: TipoCarrera.LIBRE) }
    var fecha by remember { mutableStateOf(reloj?.fecha ?: Calculos.fechaLocal(e.ahora(), zona)) }
    // Sin GPS (cinta) el reloj estima con el acelerómetro: manda el número de la cinta.
    var km by remember { mutableStateOf(reloj?.takeIf { it.gps }?.let { Formato.kg(jsRound(it.distancia / 10) / 100) } ?: propuesta?.km?.let(::fmt) ?: "") }
    var tiempo by remember { mutableStateOf(reloj?.let { Formato.reloj(it.tiempo) } ?: "") }
    val inicial = propuesta?.tramos ?: PlanCarrera.ESCALONES.first().let { Tramos(it.metros, it.meta, it.pausa) }
    var metros by remember { mutableStateOf(inicial.metros.toString()) }
    var reps by remember { mutableStateOf(inicial.reps.toString()) }
    var pausa by remember { mutableStateOf(inicial.pausa.toString()) }
    var rpe by remember { mutableStateOf<Int?>(null) }
    var nota by remember { mutableStateOf("") }
    var lugar by remember { mutableStateOf<Int?>(reloj?.let { if (it.gps) Lugar.CALLE.ordinal else Lugar.CINTA.ordinal }) }

    Cabecera(if (reloj != null) "Del reloj" else "Registrar", propuesta?.nombre, alVolver = { e.volver() })
    reloj?.let { f ->
        Caja {
            Texto("${Cardio.km(f.distancia)} en ${Formato.reloj(f.tiempo)}" + (f.fc?.let { " · ${fmt(it.media)} ppm de pulso" } ?: "") + (f.cadencia?.let { " · cadencia ${fmt(jsRound(it))}" } ?: ""), Tipo.chico)
            if (!f.gps) Texto("El reloj midió ${Cardio.km(f.distancia)} sin GPS, una estimación. Poné los de la cinta.", Tipo.chico, tenue = true)
        }
    }
    Segmentado(Deporte.entries.map { Cardio.DEPORTES.getValue(it) }, deporte.ordinal, { i ->
        deporte = Deporte.entries[i ?: 0]
        if (deporte != Deporte.CORRER) tipo = TipoCarrera.LIBRE
    })
    if (deporte == Deporte.CORRER) Column {
        for (fila in TIPOS.chunked(POR_FILA)) Fila {
            for (t in fila) Boton(Cardio.NOMBRES.getValue(t), {
                tipo = t
                if (t == TipoCarrera.TEST && km.isBlank()) km = fmt(entreno.nucleo.ProgresoCardio.METROS_TEST / 1000)
            }, if (t == tipo) Variante.NORMAL else Variante.PLANO, chico = true, modifier = Modifier.weight(1f))
        }
    }
    val exigente = tipo == TipoCarrera.ESPECIFICA || tipo == TipoCarrera.UMBRAL || tipo == TipoCarrera.TEST
    if (exigente && r.estado.bloqueo != null) Texto("Hoy las exigentes estaban postergadas: ${r.estado.bloqueo}.", Tipo.chico)
    Segmentado(listOf("Cinta", "Calle"), lugar, { lugar = it })
    Column {
        Texto("FECHA", Tipo.rotulo, tenue = true)
        CampoTexto(fecha, { fecha = it })
    }
    Fila {
        CampoNumero("kilómetros", km, { km = it }, 0.1, Modifier.weight(1f))
        Column(Modifier.weight(1f)) {
            Texto("TIEMPO", Tipo.rotulo, tenue = true)
            CampoTexto(tiempo, { tiempo = it })
        }
    }
    val seg = Formato.aSegundos(tiempo)?.takeIf { it > 0 }
    val dist = numero(km)?.let { it * 1000 }
    if (dist != null && seg != null) Texto("ritmo ${Formato.ritmo(dist, seg)}", Tipo.chico, tenue = true)
    if (tipo == TipoCarrera.ESPECIFICA) Column {
        Fila {
            CampoNumero("tramo (m)", metros, { metros = it }, 200.0, Modifier.weight(1f))
            CampoNumero("salieron", reps, { reps = it }, 1.0, Modifier.weight(1f))
            CampoNumero("pausa (s)", pausa, { pausa = it }, 15.0, Modifier.weight(1f))
        }
        Texto("Cuántos tramos salieron a ritmo antes de que uno costara RPE 9. Con eso se decide el escalón siguiente.", Tipo.chico, tenue = true)
    }
    Column {
        Texto("RPE DE LA SESIÓN", Tipo.rotulo, tenue = true)
        Segmentado(RPES.map { fmt(it) }, rpe, { rpe = it })
    }
    Column {
        Texto("NOTA", Tipo.rotulo, tenue = true)
        CampoTexto(nota, { nota = it })
    }
    val fechaValida = runCatching { LocalDate.parse(fecha) }.isSuccess
    Boton(
        "Guardar",
        {
            val c = Carrera(
                id = "carrera-${e.ahora()}",
                fecha = fecha,
                tipo = tipo,
                distancia = dist ?: 0.0,
                tiempo = seg ?: 0.0,
                intervalos = propuesta?.intervalos ?: "",
                tramos = if (tipo == TipoCarrera.ESPECIFICA) Tramos(metros.toIntOrNull() ?: inicial.metros, reps.toIntOrNull() ?: 0, pausa.toIntOrNull() ?: inicial.pausa) else null,
                nota = nota.trim(),
                rpe = rpe?.let { RPES[it] },
                fc = reloj?.fc,
                vueltas = reloj?.vueltas?.ifEmpty { null },
                lugar = lugar?.let { Lugar.entries[it] },
                deporte = deporte.takeIf { it != Deporte.CORRER },
                cadencia = reloj?.cadencia,
            )
            e.hacerCardio { registrar(c, reloj) }
            if (reloj != null) e.delReloj = null
            e.volver()
        },
        Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth(), activo = fechaValida && seg != null,
    )
}
