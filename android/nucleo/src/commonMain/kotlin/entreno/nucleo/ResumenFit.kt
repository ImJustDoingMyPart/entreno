package entreno.nucleo

import kotlinx.datetime.TimeZone

/**
 * Importación de carreras desde el reloj (port de `resumirFit` de `src/lib/reloj.ts`, donde está su
 * historia). La lectura del archivo con el SDK de Garmin va en `:datos` (`LectorFit`); acá llega lo que
 * el SDK sacó, con los nombres del perfil FIT, y se resume. Lo controla el vector `fit.json`.
 */

data class SesionFit(
    /** "running", "cycling"…: el nombre del perfil, en minúsculas. */
    val sport: String?,
    val subSport: String?,
    /** Milisegundos. */
    val inicio: Long?,
    val distancia: Double?,
    val tiempoCrono: Double?,
    val tiempoTotal: Double?,
    val fcMedia: Double?,
    val fcMax: Double?,
    /** Pasos por minuto (el FIT guarda zancadas: ya viene por dos). */
    val cadencia: Double? = null,
)

data class VueltaFit(val distancia: Double?, val tiempoCrono: Double?, val tiempoTotal: Double?, val fc: Double?)

/** Un registro por segundo: hora, metros acumulados y, si trae posición (GPS), las coordenadas en grados. */
data class RegistroFit(val ts: Long, val distancia: Double?, val conPosicion: Boolean, val lat: Double? = null, val lon: Double? = null)

data class MensajesFit(val sesiones: List<SesionFit>, val vueltas: List<VueltaFit>, val registros: List<RegistroFit>)

/** Lo que se guarda de un FIT. Los campos de la PWA van primero; los de abajo son de la app. */
data class Importada(
    val fecha: String,
    /** Metros que midió el reloj. Sin GPS (cinta) es una estimación del acelerómetro. */
    val distancia: Double,
    /** Segundos de cronómetro: sin las pausas. */
    val tiempo: Double,
    val fc: Pulso?,
    val vueltas: List<Vuelta>,
    val gps: Boolean,
    val inicio: Long = 0,
    val cadencia: Double? = null,
    val registros: List<RegistroFit> = emptyList(),
)

object ResumenFit {
    fun resumir(m: MensajesFit, zona: TimeZone): Importada {
        val s = m.sesiones.firstOrNull() ?: throw IllegalArgumentException("El archivo no trae una sesión de entrenamiento.")
        if (s.sport != "running") throw IllegalArgumentException("El archivo es de ${s.sport ?: "otro deporte"}, no de correr.")
        val inicio = s.inicio
        val distancia = s.distancia
        val tiempo = s.tiempoCrono ?: s.tiempoTotal
        if (inicio == null || distancia == null || tiempo == null) throw IllegalArgumentException("A la sesión le falta inicio, distancia o tiempo.")
        val media = s.fcMedia
        val max = s.fcMax
        val vueltas = m.vueltas.map { l -> Vuelta(l.distancia ?: 0.0, l.tiempoCrono ?: l.tiempoTotal ?: 0.0, l.fc) }
        val gps = s.subSport != "treadmill" && m.registros.any { it.conPosicion }
        return Importada(
            fecha = Calculos.fechaLocal(inicio, zona),
            distancia = distancia,
            tiempo = jsRound(tiempo),
            fc = if (media != null && max != null) Pulso(media, max) else null,
            vueltas = vueltas,
            gps = gps,
            inicio = inicio,
            cadencia = s.cadencia,
            registros = m.registros,
        )
    }

    /** Por dónde fue, según el reloj. Vacío en cinta. */
    fun recorrido(r: Importada): List<PuntoPista> = if (!r.gps) emptyList() else r.registros.mapNotNull { x ->
        PuntoPista(x.ts, x.lat ?: return@mapNotNull null, x.lon ?: return@mapNotNull null)
    }

    /**
     * La carrera que ya tiene los datos de este archivo: volver a importarlo recupera su recorrido y no crea
     * otra. Se reconoce por lo que se copia tal cual del FIT.
     */
    fun yaImportada(carreras: List<Carrera>, r: Importada): Carrera? = carreras.lastOrNull {
        it.fecha == r.fecha && it.fc == r.fc && (it.vueltas ?: emptyList()) == r.vueltas && (r.fc != null || r.vueltas.isNotEmpty())
    }

    /** Un tramo afuera cuenta completo "desde los 390 m del archivo del reloj" ("Programa de running"): 390 de 400. */
    const val COMPLETO = 0.975

    /** Los metros acumulados que marcaba el reloj a la hora `ts`: el último registro anterior o igual. */
    private fun metrosA(registros: List<RegistroFit>, ts: Long): Double? =
        registros.lastOrNull { it.ts <= ts && it.distancia != null }?.distancia

    /**
     * Los metros de cada paso del plano de una salida guiada, recortando el registro del reloj con la hora
     * de inicio de cada paso. Null en los pasos que no se recorrieron o fuera del registro.
     */
    fun metrosPorPaso(registros: List<RegistroFit>, inicios: List<Long?>, fin: Long): List<Double?> =
        inicios.mapIndexed { i, desde ->
            if (desde == null) return@mapIndexed null
            val hasta = inicios.drop(i + 1).firstOrNull { it != null } ?: fin
            val a = metrosA(registros, desde) ?: return@mapIndexed null
            val b = metrosA(registros, hasta) ?: return@mapIndexed null
            maxOf(0.0, jsRound((b - a) * 10) / 10)
        }

    /**
     * Completa una carrera guiada con lo del reloj: distancia (si no es de cinta, donde manda la cuenta de
     * las velocidades), pulso, vueltas, cadencia, los metros de cada paso y, en una específica afuera, los
     * tramos que salieron.
     */
    fun completar(c: Carrera, r: Importada): Carrera {
        val g = c.guiada
        val pasos = g?.let { plano(it.guion, c.lugar ?: Lugar.CALLE, it.margen) }
        val metros = if (g != null && pasos != null) {
            val fin = g.eventos.maxOf { it.ts }
            metrosPorPaso(r.registros, iniciosDePasos(pasos, g.eventos), fin)
        } else null
        var tramos = c.tramos
        if (tramos != null && pasos != null && metros != null && c.lugar == Lugar.CALLE) {
            val hechos = pasos.indices.filter { pasos[it].paso.cuenta && !pasos[it].llegada }.mapNotNull { metros[it] }
            val completos = hechos.count { it >= tramos.metros * COMPLETO }
            val cortado = hechos.firstOrNull { it > 0 && it < tramos.metros * COMPLETO }?.let { (jsRound(it / 10) * 10).toInt() }
            tramos = tramos.copy(reps = completos, cortado = cortado)
        }
        val cinta = c.lugar == Lugar.CINTA && c.distancia > 0
        // El test que midió el teléfono queda como está: los metros del reloj van en `Guiada.metros`.
        val delTelefono = c.tipo == TipoCarrera.TEST && c.medidoCon == MedidoCon.TELEFONO
        // Del test se anota la distancia del paso abierto, no la de toda la salida.
        val test = if (c.tipo == TipoCarrera.TEST && pasos != null && metros != null)
            pasos.indices.filter { pasos[it].segundos == null }.mapNotNull { metros[it] }.takeIf { it.isNotEmpty() }?.sum()
        else null
        val manda = delTelefono || test == null && (cinta || !r.gps && c.distancia > 0)
        return c.copy(
            distancia = if (manda) c.distancia else test ?: r.distancia,
            medidoCon = if (manda) c.medidoCon else MedidoCon.RELOJ,
            fc = r.fc ?: c.fc,
            vueltas = r.vueltas.ifEmpty { c.vueltas },
            cadencia = r.cadencia ?: c.cadencia,
            tramos = tramos,
            guiada = g?.copy(metros = metros?.map { it ?: 0.0 }),
        )
    }
}
