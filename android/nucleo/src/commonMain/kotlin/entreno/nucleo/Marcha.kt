package entreno.nucleo

import kotlinx.serialization.Serializable

/**
 * El motor de una salida en curso. Es puro: la posición en el guion se calcula con los eventos guardados y
 * la hora actual, así que si Android mata el servicio se sigue en el paso correcto.
 */

@Serializable
enum class TipoEvento {
    INICIO, PAUSA, SIGUE, SALTAR, CORTAR, DESHACER, FIN,
    /** Se cruzaron los metros del paso: lo escribe la guía, a la hora interpolada del cruce. */
    META,
}

@Serializable
data class EventoMarcha(val ts: Long, val tipo: TipoEvento)

@Serializable
data class MarchaEnCurso(
    val guion: Guion,
    val lugar: Lugar,
    val tipo: TipoCarrera,
    val margen: Int,
    val voz: Boolean,
    val velocidades: Boolean,
    val eventos: List<EventoMarcha>,
    /** Los intervalos de la propuesta, que van a la carrera (así se reconoce una progresiva). */
    val intervalos: String = "",
    /** Si el teléfono graba el recorrido y mide los pasos por metros. */
    val gps: Boolean = false,
    /** Las vueltas de 400 m ya dichas, en segundos. */
    val parciales: List<Double>? = null,
)

/** Lo que queda de una salida guiada: una foto del guion y lo que pasó, para volver a recorrerla. */
@Serializable
data class Guiada(
    val guion: Guion,
    val eventos: List<EventoMarcha>,
    val margen: Int = 0,
    val metros: List<Double>? = null,
    /** Segundos de cada vuelta de 400 m del test, medidos con el teléfono. */
    val parciales: List<Double>? = null,
)

/** Las preferencias de Cardio (ajuste `cardio`; va aparte de `ajustes`, que la PWA reescribe entero). */
@Serializable
data class PreferenciasCardio(
    val voz: Boolean = true,
    /** Si la voz dice las velocidades de la cinta. */
    val velocidades: Boolean = true,
    /** Segundos para que la cinta llegue a la velocidad. */
    val margen: Int = 10,
    /** Cadencia que propone el editor; null = sin metrónomo. */
    val cadencia: Int? = null,
    /** Grabar el recorrido con el GPS del teléfono, en la calle. */
    val gps: Boolean = false,
)

/** La prueba con fecha que se está preparando (ajuste `metaCardio`). */
@Serializable
data class MetaCardio(val nombre: String, val fecha: String, val metros: Int, val segundos: Int)

data class Posicion(
    /** Índice en el plano; -1 antes de empezar. */
    val paso: Int,
    /** Segundos enteros dentro del paso. */
    val transcurrido: Int,
    val enPausa: Boolean,
    /** Con el evento FIN («Terminar»), o al cortar sin calma por delante. */
    val terminada: Boolean,
    /** Segundos sin contar las pausas. */
    val totalActivo: Int,
    /** Cuántos "Saltar" y "Cortar" valen: si sube hubo un salto y si baja se deshizo uno. */
    val saltos: Int = 0,
    val cortada: Boolean = false,
    val msEnPaso: Long = 0,
    /**
     * Se acabó el guion (por tiempo o saltando el último paso) y el reloj sigue hasta «Terminar», por si queda
     * resto. `paso` y `msEnPaso` quedan donde terminó el guion; lo de después va en `segundosExtra`.
     */
    val extra: Boolean = false,
    val segundosExtra: Int = 0,
    val msExtra: Long = 0,
    /** El último paso que terminó por sus metros; null si ninguno. */
    val meta: MetaCruzada? = null,
) {
    companion object {
        val ANTES = Posicion(-1, 0, enPausa = false, terminada = false, totalActivo = 0)
    }
}

data class MetaCruzada(val paso: Int, val metros: Int, val segundos: Int)

/** Lo que quedó hecho de los tramos que cuentan. */
data class Hecho(
    val completos: Int,
    /** Del tramo cortado; null si no se cortó dentro de uno. */
    val cortadoSegundos: Int? = null,
    /** Solo con velocidad conocida (en cinta), redondeados a 10 m. */
    val cortadoMetros: Int? = null,
)

const val MS_DESHACER = 5_000L

private val DESHACIBLES = setOf(TipoEvento.CORTAR, TipoEvento.SALTAR, TipoEvento.FIN, TipoEvento.META)

fun puedeDeshacer(eventos: List<EventoMarcha>, ahora: Long): Boolean {
    val ultimo = eventos.lastOrNull() ?: return false
    return ultimo.tipo in DESHACIBLES && ahora - ultimo.ts < MS_DESHACER
}

/** Quita cada DESHACER junto con el salto, corte o fin que anula: el tiempo corre como si no hubiera existido. */
private fun efectivos(eventos: List<EventoMarcha>): List<EventoMarcha> {
    val salen = mutableListOf<EventoMarcha>()
    for (e in eventos) {
        if (e.tipo != TipoEvento.DESHACER) {
            salen += e
            continue
        }
        val i = salen.indexOfLast { it.tipo in DESHACIBLES }
        if (i >= 0 && e.ts - salen[i].ts < MS_DESHACER) salen.removeAt(i)
    }
    return salen
}

private class Recorrido(private val plano: List<PasoPlano>) {
    var paso = 0
    var enPaso = 0L
    var activo = 0L
    var pausa = false
    var terminada = false
    var extra = false
    /** Lo corrido después del guion, y a qué velocidad (la del paso en que terminó). */
    var extraMs = 0L
    var extraKmh: Double? = null
    var saltos = 0
    var cortada = false
    var completos = 0
    var cortadoMs: Long? = null
    var cortadoKmh: Double? = null
    var meta: MetaCruzada? = null
    /** Milisegundos activos en cada paso del plano. */
    val porPaso = LongArray(plano.size)
    /** La hora a la que empezó cada paso; null en los que no se llegó a hacer. */
    val inicios = arrayOfNulls<Long>(plano.size)
    private var ultimo: Long? = null

    fun avanzar(hasta: Long) {
        val desde = ultimo ?: return
        ultimo = hasta
        if (pausa || terminada) return
        if (extra) {
            extraMs += hasta - desde
            activo += hasta - desde
            return
        }
        var resta = hasta - desde
        while (resta > 0) {
            val duracion = plano[paso].segundos?.let { it * 1000L }
            if (duracion == null || resta < duracion - enPaso) {
                enPaso += resta
                activo += resta
                porPaso[paso] += resta
                return
            }
            activo += duracion - enPaso
            porPaso[paso] += duracion - enPaso
            resta -= duracion - enPaso
            completar()
            if (paso == plano.lastIndex) {
                enPaso = duracion
                aExtra()
                extraMs += resta
                activo += resta
                return
            } else {
                paso++
                enPaso = 0
                inicios[paso] = hasta - resta
            }
        }
    }

    private fun completar() {
        if (plano[paso].paso.cuenta && !plano[paso].llegada) completos++
    }

    private fun aExtra() {
        extra = true
        extraKmh = plano[paso].paso.kmh
    }

    /** Más allá del último paso: saltando se sigue de extra; cortando, se termina. */
    private fun ir(destino: Int, ts: Long, alFinal: () -> Unit) {
        if (destino !in plano.indices) alFinal()
        else {
            paso = destino
            enPaso = 0
            inicios[paso] = ts
        }
    }

    fun aplicar(e: EventoMarcha) {
        if (e.tipo == TipoEvento.INICIO) {
            ultimo = e.ts
            if (plano.isNotEmpty()) inicios[0] = e.ts
            return
        }
        avanzar(e.ts)
        if (terminada) return
        if (extra) {
            when (e.tipo) {
                TipoEvento.PAUSA -> pausa = true
                TipoEvento.SIGUE -> pausa = false
                TipoEvento.FIN -> terminada = true
                else -> Unit
            }
            return
        }
        val actual = plano[paso]
        when (e.tipo) {
            TipoEvento.PAUSA -> pausa = true
            TipoEvento.SIGUE -> pausa = false
            TipoEvento.SALTAR -> {
                saltos++
                // Un paso abierto termina así, y cuenta; uno por tiempo que se salta, no.
                if (actual.segundos == null) completar()
                ir(paso + 1, e.ts, ::aExtra)
            }
            TipoEvento.META -> if (actual.metros != null) {
                saltos++
                completar()
                meta = MetaCruzada(paso, actual.metros, jsRound(enPaso / 1000.0).toInt())
                ir(paso + 1, e.ts, ::aExtra)
            }
            TipoEvento.CORTAR -> {
                saltos++
                cortada = true
                if (actual.paso.cuenta && !actual.llegada) {
                    cortadoMs = enPaso
                    cortadoKmh = actual.paso.kmh
                }
                val calma = if (actual.paso.calma) -1 else (paso + 1..plano.lastIndex).firstOrNull { plano[it].paso.calma } ?: -1
                ir(calma, e.ts) { terminada = true }
            }
            TipoEvento.FIN -> terminada = true
            TipoEvento.INICIO, TipoEvento.DESHACER -> Unit
        }
    }
}

private fun recorrer(plano: List<PasoPlano>, eventos: List<EventoMarcha>, ahora: Long): Recorrido {
    val r = Recorrido(plano)
    for (e in efectivos(eventos.filter { it.ts <= ahora })) r.aplicar(e)
    r.avanzar(ahora)
    return r
}

fun posicion(plano: List<PasoPlano>, eventos: List<EventoMarcha>, ahora: Long): Posicion {
    val r = recorrer(plano, eventos, ahora)
    return Posicion(r.paso, (r.enPaso / 1000).toInt(), r.pausa, r.terminada, (r.activo / 1000).toInt(), r.saltos, r.cortada, r.enPaso, r.extra, (r.extraMs / 1000).toInt(), r.extraMs, r.meta)
}

/** Qué quedó olvidado: el extra sin «Terminar» o una pausa sin «Seguir». */
enum class Olvido { EXTRA, PAUSA }

/** Desde cuándo un extra o una pausa se dan por olvidados (PLAN-cardio.md, S1): la guía deja de gastar batería. */
const val MS_OLVIDO = 30 * 60_000L

fun olvido(pos: Posicion, eventos: List<EventoMarcha>, ahora: Long): Olvido? = when {
    pos.terminada -> null
    pos.enPausa -> Olvido.PAUSA.takeIf { ahora - inicioDePausa(eventos, ahora) >= MS_OLVIDO }
    pos.extra -> Olvido.EXTRA.takeIf { pos.msExtra >= MS_OLVIDO }
    else -> null
}

internal fun inicioDePausa(eventos: List<EventoMarcha>, ahora: Long): Long =
    eventos.lastOrNull { it.tipo == TipoEvento.PAUSA }?.ts ?: ahora

/** Lo hecho hasta el último evento (`terminar` agrega antes el de FIN). */
fun hecho(plano: List<PasoPlano>, eventos: List<EventoMarcha>): Hecho {
    val r = recorrer(plano, eventos, eventos.maxOfOrNull { it.ts } ?: 0)
    val ms = r.cortadoMs ?: return Hecho(r.completos)
    val metros = r.cortadoKmh?.let { kmh -> (jsRound(ms / 1000.0 * kmh / 3.6 / 10) * 10).toInt() }
    return Hecho(r.completos, (ms / 1000).toInt(), metros)
}

/**
 * Los metros de una salida en cinta: el tiempo activo de cada paso por su velocidad (en una llegada, la
 * del paso al que se llega), y el extra a la del paso en que terminó el guion. Null si algún paso con
 * tiempo no tiene velocidad, como en la calle.
 */
fun metrosEnCinta(plano: List<PasoPlano>, eventos: List<EventoMarcha>): Double? {
    val r = recorrer(plano, eventos, eventos.maxOfOrNull { it.ts } ?: 0)
    var metros = 0.0
    plano.forEachIndexed { i, p ->
        val ms = r.porPaso[i]
        if (ms == 0L) return@forEachIndexed
        val kmh = p.paso.kmh ?: return null
        metros += ms / 1000.0 * kmh / 3.6
    }
    if (r.extraMs > 0) metros += r.extraMs / 1000.0 * (r.extraKmh ?: return null) / 3.6
    return jsRound(metros / 10) * 10
}

/** La hora de inicio de cada paso del plano, para recortar el registro del reloj (`ResumenFit.metrosPorPaso`). */
fun iniciosDePasos(plano: List<PasoPlano>, eventos: List<EventoMarcha>, ahora: Long = eventos.maxOfOrNull { it.ts } ?: 0): List<Long?> =
    recorrer(plano, eventos, ahora).inicios.toList()

/** Segundos activos en los pasos abiertos (el test de 2.400 m): el tiempo que se anota del test. */
fun segundosAbiertos(plano: List<PasoPlano>, eventos: List<EventoMarcha>): Int? {
    val r = recorrer(plano, eventos, eventos.maxOfOrNull { it.ts } ?: 0)
    val abiertos = plano.indices.filter { plano[it].segundos == null }
    if (abiertos.isEmpty()) return null
    return jsRound(abiertos.sumOf { r.porPaso[it] } / 1000.0).toInt()
}
