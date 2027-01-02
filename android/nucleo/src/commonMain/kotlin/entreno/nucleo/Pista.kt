package entreno.nucleo

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Un punto del recorrido. `ts` está en la hora de los eventos de la marcha; `precision`, en metros (el FIT no la trae). */
@Serializable
data class PuntoPista(val ts: Long, val lat: Double, val lon: Double, val precision: Double? = null)

/** Cómo va el paso que termina por metros. Sale entero de la pista y los eventos: nada de esto es estado. */
data class Medicion(
    val paso: Int,
    val metros: Int,
    /** Sin un punto fresco cuando empezó el paso no se mide: lo termina el corredor. */
    val senalAlEmpezar: Boolean,
    val conSenal: Boolean,
    val recorrido: Double,
    /** Segundos de cada vuelta de 400 m ya completa. */
    val parciales: List<Double>,
    /** La hora interpolada a la que se cruzaron los metros, si corresponde escribir la META. */
    val cruce: Long?,
)

/**
 * La pista del GPS (PLAN-cardio.md, "La pista"): qué puntos valen, cuántos metros suman y cuándo se cruzan.
 * Los puntos no entran en `posicion()`: el cruce se vuelve un evento META y de ahí sigue el motor de siempre.
 */
object Pista {
    /** Valores iniciales, para afinar en la puerta técnica de G4. */
    const val PRECISION_MAXIMA = 20.0
    private const val RAPIDO = 12.0
    /** En bici, 12 m/s son 43 km/h: una bajada los pasa. */
    private const val RAPIDO_BICI = 25.0

    /** Cuán viejo puede ser el último punto al empezar el paso. */
    private const val MS_FRESCO = 5_000L
    /** Sin puntos por más que esto, se perdió la señal; en el mapa, la línea se corta. */
    const val MS_HUECO = 10_000L
    const val METROS_PARCIAL = 400
    /** Con un hueco más largo que esto, la distancia de la salida no se da por medida. */
    private const val MS_HUECO_GRANDE = 60_000L

    private const val RADIO_TIERRA = 6_371_008.8

    private fun rad(g: Double) = g * PI / 180

    /** Haversine. */
    fun metros(a: PuntoPista, b: PuntoPista): Double {
        val lat = sin(rad(b.lat - a.lat) / 2)
        val lon = sin(rad(b.lon - a.lon) / 2)
        val h = lat * lat + cos(rad(a.lat)) * cos(rad(b.lat)) * lon * lon
        return 2 * RADIO_TIERRA * asin(sqrt(minOf(1.0, h)))
    }

    /** Un archivo dañado puede traer cualquier número, y el mapa no acepta una latitud de más de 90. */
    private fun enLaTierra(p: PuntoPista) = p.lat in -90.0..90.0 && p.lon in -180.0..180.0

    /** Saca los que no son un lugar, los imprecisos, los que llegan fuera de orden y los saltos imposibles respecto del anterior válido. */
    fun validos(puntos: List<PuntoPista>, deporte: Deporte): List<PuntoPista> {
        val tope = if (deporte == Deporte.BICI) RAPIDO_BICI else RAPIDO
        val salen = ArrayList<PuntoPista>(puntos.size)
        for (p in puntos) {
            if (!enLaTierra(p) || p.precision != null && p.precision > PRECISION_MAXIMA) continue
            val a = salen.lastOrNull()
            if (a != null && (p.ts <= a.ts || metros(a, p) > tope * (p.ts - a.ts) / 1000.0)) continue
            salen += p
        }
        return salen
    }

    private class Pausa(val desde: Long, val hasta: Long)

    private fun pausas(eventos: List<EventoMarcha>): List<Pausa> {
        val salen = mutableListOf<Pausa>()
        var desde: Long? = null
        for (e in eventos) when (e.tipo) {
            TipoEvento.PAUSA -> if (desde == null) desde = e.ts
            TipoEvento.SIGUE -> desde?.let { salen += Pausa(it, e.ts); desde = null }
            else -> Unit
        }
        desde?.let { salen += Pausa(it, Long.MAX_VALUE) }
        return salen
    }

    private fun List<Pausa>.tocan(a: PuntoPista, b: PuntoPista) = any { a.ts < it.hasta && b.ts > it.desde }

    private class Hito(val ts: Long, val metros: Double)

    /**
     * Los metros acumulados entre dos horas. El segmento que cruza el comienzo o el final entra en proporción;
     * el que toca una pausa no suma, y un hueco de señal se cuenta en línea recta.
     */
    private fun hitos(validos: List<PuntoPista>, desde: Long, hasta: Long, pausas: List<Pausa>): List<Hito> {
        val salen = mutableListOf(Hito(desde, 0.0))
        for (i in 1..validos.lastIndex) {
            val a = validos[i - 1]
            val b = validos[i]
            if (b.ts <= desde) continue
            if (a.ts >= hasta) break
            val va = salen.last().metros
            val t0 = maxOf(a.ts, desde)
            val t1 = minOf(b.ts, hasta)
            if (t0 > salen.last().ts) salen += Hito(t0, va)
            val suma = if (pausas.tocan(a, b)) 0.0 else metros(a, b) * (t1 - t0) / (b.ts - a.ts)
            salen += Hito(t1, va + suma)
        }
        return salen
    }

    private fun horaDe(hitos: List<Hito>, metros: Double): Long? {
        val i = hitos.indexOfFirst { it.metros >= metros }
        if (i < 1) return null
        val a = hitos[i - 1]
        val b = hitos[i]
        return a.ts + jsRound((metros - a.metros) / (b.metros - a.metros) * (b.ts - a.ts)).toLong()
    }

    private fun parciales(hitos: List<Hito>, metros: Int, pausas: List<Pausa>): List<Double> {
        val salen = mutableListOf<Double>()
        var antes = hitos.first().ts
        var van = 0
        while (van < metros) {
            van = minOf(van + METROS_PARCIAL, metros)
            val hora = horaDe(hitos, van.toDouble()) ?: break
            val parado = pausas.sumOf { maxOf(0L, minOf(hora, it.hasta) - maxOf(antes, it.desde)) }
            salen += jsRound((hora - antes - parado) / 100.0) / 10
            antes = hora
        }
        return salen
    }

    /** Los metros de toda la salida, del inicio al último evento si ya terminó. */
    fun distancia(puntos: List<PuntoPista>, eventos: List<EventoMarcha>, deporte: Deporte): Double {
        val desde = eventos.firstOrNull()?.ts ?: return 0.0
        val hasta = eventos.last().takeIf { it.tipo == TipoEvento.FIN }?.ts ?: Long.MAX_VALUE
        return hitos(validos(puntos, deporte), desde, hasta, pausas(eventos)).last().metros
    }

    /**
     * Si a la salida le falta un pedazo: el GPS tardó en enganchar, o Android mató la app y siguió sin él. Lo
     * que se estuvo en pausa no cuenta como hueco.
     */
    fun incompleta(puntos: List<PuntoPista>, eventos: List<EventoMarcha>, deporte: Deporte): Boolean {
        val horas = listOf(eventos.first().ts) + validos(puntos, deporte).map { it.ts }.filter { it > eventos.first().ts } + eventos.last().ts
        val pausas = pausas(eventos)
        return horas.zipWithNext().any { (a, b) -> b - a - pausas.sumOf { maxOf(0L, minOf(b, it.hasta) - maxOf(a, it.desde)) } > MS_HUECO_GRANDE }
    }

    /** La medición del paso actual; null si no termina por metros. */
    fun medir(plano: List<PasoPlano>, eventos: List<EventoMarcha>, puntos: List<PuntoPista>, deporte: Deporte, ahora: Long): Medicion? {
        val pos = posicion(plano, eventos, ahora)
        if (pos.terminada || pos.extra) return null
        val metros = plano[pos.paso].metros ?: return null
        val desde = iniciosDePasos(plano, eventos, ahora)[pos.paso] ?: return null
        val validos = validos(puntos, deporte)
        val senal = validos.any { it.ts in desde - MS_FRESCO..desde }
        val conSenal = (validos.lastOrNull()?.ts ?: 0) >= ahora - MS_HUECO
        if (!senal) return Medicion(pos.paso, metros, false, conSenal, 0.0, emptyList(), null)
        val pausas = pausas(eventos)
        val hitos = hitos(validos, desde, ahora, pausas)
        // El paso sigue siendo el actual con una META adentro: se deshizo, y no se vuelve a escribir.
        val deshecha = eventos.any { it.tipo == TipoEvento.META && it.ts >= desde }
        // Con un evento posterior al cruce, el corredor ya decidió otra cosa.
        val cruce = horaDe(hitos, metros.toDouble())?.takeIf { !deshecha && it >= eventos.last().ts }
        return Medicion(pos.paso, metros, true, conSenal, hitos.last().metros, parciales(hitos, metros, pausas), cruce)
    }

    /** El recorrido para el mapa: una línea por cada tramo sin huecos de señal. */
    fun lineas(puntos: List<PuntoPista>, deporte: Deporte): List<List<PuntoPista>> {
        val salen = mutableListOf<MutableList<PuntoPista>>()
        for (p in validos(puntos, deporte)) {
            val linea = salen.lastOrNull()
            if (linea == null || p.ts - linea.last().ts > MS_HUECO) salen += mutableListOf(p) else linea += p
        }
        return salen.filter { it.size > 1 }
    }

    fun escribir(puntos: List<PuntoPista>): String =
        puntos.joinToString("") { json.encodeToString(PuntoPista.serializer(), it) + "\n" }

    /** Un renglón a medio escribir (la app murió ahí) se saltea. */
    fun leer(texto: String): List<PuntoPista> =
        texto.lineSequence().filter { it.isNotBlank() }.mapNotNull { runCatching { json.decodeFromString(PuntoPista.serializer(), it) }.getOrNull() }.toList()
}
