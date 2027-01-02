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
import entreno.nucleo.Guion
import entreno.nucleo.GuionesRotacion
import entreno.nucleo.Lugar
import entreno.nucleo.Paso
import entreno.nucleo.Repetir
import entreno.nucleo.TipoCarrera
import entreno.nucleo.jsRound
import entreno.nucleo.plano
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.EstadoGps
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

/** Si el guion dice velocidades, es de cinta: ahí arranca el selector. */
fun lugarDeGuion(g: Guion): Lugar =
    if (g.bloques.any { b -> b is Paso && b.kmh != null || b is Repetir && b.pasos.any { it.kmh != null } }) Lugar.CINTA else Lugar.CALLE

/** Subir la cadencia un 5 % reduce la carga en la rodilla (Heiderscheit et al., 2011; RELEVO-correr.md). */
private const val MAS_CADENCIA = 1.05

/**
 * Antes de empezar: los pasos, el lugar (Cinta / Calle, siempre visible, desde el que pone el programa)
 * y cómo guía la voz. Sin guion para ese lugar, el botón es «Registrar».
 */
@Composable
fun CardioAntes(e: Estado, d: Destino.Antes) {
    val r = rotacion(e)
    val guiones by e.guiones.collectAsState()
    val prefs by e.cardio.collectAsState()
    val carreras by e.carreras.collectAsState()
    val estadoGps by e.plataforma.gps.collectAsState()
    val libre = d.guion?.let { id -> guiones.find { it.id == id } }
    val tipo = d.tipo
    var lugar by remember(d) { mutableStateOf(tipo?.let { GuionesRotacion.lugarDe(it, r.parametros) } ?: libre?.let(::lugarDeGuion) ?: Lugar.CALLE) }

    val gps = prefs.gps && lugar == Lugar.CALLE && estadoGps == EstadoGps.LISTO
    val guion: Guion? = if (tipo != null) GuionesRotacion.guionDe(tipo, lugar, r.parametros, r.kmhUmbral, gps) else libre
    val propuesta = tipo?.let { r.propuestas.getValue(it) }
    val titulo = propuesta?.let { p -> p.nombre + (p.tramos?.let { " · ${it.reps} × ${it.metros} m" } ?: "") } ?: libre?.nombre ?: "Guion"
    val pasos = guion?.let { runCatching { plano(it, lugar, 0) }.getOrNull() }
    Cabecera(
        titulo,
        listOfNotNull(pasos?.let { Cardio.aproximado(Cardio.total(it)) }, if (lugar == Lugar.CINTA) "cinta" else "calle").joinToString(" · "),
        alVolver = { e.volver() },
    ) {
        if (libre != null) Boton("Editar", { e.ir(Destino.Editor(libre.id)) }, Variante.PLANO, chico = true)
    }
    Segmentado(listOf("Cinta", "Calle"), lugar.ordinal, { i -> if (i != null) lugar = Lugar.entries[i] })

    if (guion == null || pasos == null) {
        Texto("Esta sesión todavía no tiene guion para ese lugar: está pendiente en el programa de running.", Tipo.chico, tenue = true)
        if (tipo != null) Boton("Registrar", { e.ir(Destino.Registrar(tipo = tipo)) }, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
        return
    }
    Grupo(Cardio.renglones(guion)) { (n, det) -> FilaLista(n, det) }

    Seccion("Durante la carrera") {
        Interruptor("Voz", prefs.voz, { si -> e.hacerCardio { preferencias { it.copy(voz = si) } } })
        if (lugar == Lugar.CINTA) {
            Interruptor("Decir las velocidades", prefs.velocidades, { si -> e.hacerCardio { preferencias { it.copy(velocidades = si) } } })
            var margen by remember(prefs.margen) { mutableStateOf(prefs.margen.toString()) }
            CampoNumero("segundos para que la cinta llegue", margen, { t ->
                margen = t
                t.toIntOrNull()?.takeIf { it >= 0 }?.let { v -> e.hacerCardio { preferencias { it.copy(margen = v) } } }
            }, 1.0)
        }
        if (lugar == Lugar.CALLE) Column {
            Interruptor("GPS", gps, { si ->
                e.hacerCardio { preferencias { it.copy(gps = si) } }
                if (si && estadoGps != EstadoGps.LISTO) e.plataforma.pedirGps()
            })
            if (prefs.gps && !gps) Texto(if (estadoGps == EstadoGps.APAGADO) "La ubicación del teléfono está apagada." else "Falta el permiso de ubicación precisa.", Tipo.chico, tenue = true)
        }
        Metronomo(e, prefs.cadencia, carreras.filter { it.cadencia != null }.maxByOrNull { it.fecha }?.cadencia)
    }
    Boton(
        "Empezar",
        { e.hacerCardio { empezar(Cardio.conCadencia(guion, prefs.cadencia), lugar, propuesta?.tipo ?: TipoCarrera.LIBRE, propuesta?.intervalos ?: "", gps) } },
        Variante.PRIMARIO, icono = Iconos.Empezar, modifier = Modifier.fillMaxWidth(),
    )
}

/** El metrónomo de los tramos: un clic cada dos pasos, a la cadencia elegida. Se propone la última más 5 %. */
@Composable
private fun Metronomo(e: Estado, cadencia: Int?, ultima: Double?) {
    val propuesta = ultima?.let { jsRound(it * MAS_CADENCIA).toInt() }
    var texto by remember(cadencia) { mutableStateOf(cadencia?.toString() ?: propuesta?.toString() ?: "") }
    var encendido by remember(cadencia) { mutableStateOf(cadencia != null) }
    Interruptor("Metrónomo en los tramos", encendido, { si ->
        encendido = si
        val v = texto.toIntOrNull()?.takeIf { it > 0 }
        if (!si || v != null) e.hacerCardio { preferencias { it.copy(cadencia = if (si) v else null) } }
    })
    if (encendido) Column {
        if (ultima != null) Texto("En tu última salida con reloj fueron ${jsRound(ultima).toInt()}. Un 5 % más son $propuesta.", Tipo.chico, tenue = true)
        CampoNumero("pasos por minuto", texto, { t ->
            texto = t
            t.toIntOrNull()?.takeIf { it > 0 }?.let { v -> e.hacerCardio { preferencias { it.copy(cadencia = v) } } }
        }, 1.0)
    }
}
