package entreno.nucleo

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.time.Instant

/**
 * Todo lo derivado del historial (port de `src/lib/calculos.ts`).
 * Principio 4: nada de esto se guarda.
 */
object Calculos {
    /** Carga total de una serie hecha (en un corporal, peso corporal + lastre). */
    fun totalHecho(s: SerieRegistro, ej: Ejercicio, pesoCorporal: Double): Double? {
        val peso = s.hecho?.peso ?: return null
        return if (ej.corporal) pesoCorporal + peso else peso
    }

    /** e1RM de una serie: hace falta peso, reps y RPE. Las miniseries de myo y los drops no cuentan. */
    fun e1rmDeSerie(s: SerieRegistro, ej: Ejercicio, pesoCorporal: Double): Double? {
        // Un AMRAP con tiempo se registra como total: 80 flexiones no son una serie de 80. Y 40 s no son 40 reps.
        val h = s.hecho
        if (s.tipo != null || (s.objetivo.tiempo ?: 0) != 0 || s.sostenida || h == null || h.rpe == null || h.reps < 1) return null
        if (!ej.pidePeso) return null
        val total = totalHecho(s, ej, pesoCorporal)
        return if (total == null || total <= 0) null else Rpe.e1rm(total, h.reps, h.rpe)
    }

    fun mejorE1rm(item: ItemSesion, ej: Ejercicio, pesoCorporal: Double): Double? =
        item.series.mapNotNull { e1rmDeSerie(it, ej, pesoCorporal) }.maxOrNull()

    /** Sesiones cerradas, de la más reciente a la más vieja. */
    fun cerradas(sesiones: List<Sesion>): List<Sesion> = sesiones.filter { it.fin != null }.sortedByDescending { it.inicio }

    data class Aparicion(val sesion: Sesion, val item: ItemSesion)

    /**
     * Cada vez que se hizo un ejercicio, de la más reciente a la más vieja. El ítem que devuelve trae solo
     * las series de esa combinación: un slot puede mezclar varias.
     */
    fun apariciones(ejercicioId: String, sesiones: List<Sesion>, excepto: String? = null): List<Aparicion> {
        val out = mutableListOf<Aparicion>()
        for (sesion in cerradas(sesiones)) {
            if (sesion.id == excepto) continue
            for (item in sesion.items) {
                val series = item.series.filter { (it.ejercicioId ?: item.ejercicioId) == ejercicioId }
                if (series.any { it.hecho != null })
                    out += Aparicion(sesion, if (series.size == item.series.size) item else item.copy(series = series))
            }
        }
        return out
    }

    /**
     * La vez anterior de un ejercicio en el mismo día de la rotación: primero el mismo slot; si el slot es
     * nuevo, cualquier aparición en ese día. Si nunca se hizo en ese día, no hay vez anterior.
     */
    fun vezAnterior(ejercicioId: String, sesiones: List<Sesion>, plantillaId: String, slotId: String, excepto: String? = null): Aparicion? {
        val delDia = apariciones(ejercicioId, sesiones, excepto).filter { it.sesion.plantillaId == plantillaId }
        return delDia.find { it.item.slotId == slotId } ?: delDia.firstOrNull()
    }

    /** El último e1RM del historial, o null si nunca se registró una serie con RPE. */
    fun e1rmUltimo(ej: Ejercicio, sesiones: List<Sesion>, pesoCorporal: Double, excepto: String? = null): Double? {
        for ((sesion, item) in apariciones(ej.id, sesiones, excepto)) {
            val v = mejorE1rm(item, ej, sesion.pesoCorporal ?: pesoCorporal)
            if (v != null) return v
        }
        return null
    }

    /**
     * Los dos e1RM de partida de un ejercicio: el fijo (con respaldo en el historial) y el último. Una
     * combinación sin ninguno de los dos arranca de los de la referencia de su familia.
     */
    fun e1rmsBase(ej: Ejercicio, sesiones: List<Sesion>, pesoCorporal: Double, excepto: String? = null, referencia: Ejercicio? = null): Pair<Double?, Double?> {
        val ultimo = e1rmUltimo(ej, sesiones, pesoCorporal, excepto)
        if (ultimo == null && ej.e1rmRef == null && referencia != null && referencia.id != ej.id)
            return e1rmsBase(referencia, sesiones, pesoCorporal, excepto)
        return (ej.e1rmRef ?: ultimo) to (ultimo ?: ej.e1rmRef)
    }

    /** Como [e1rmsBase], pero en un programa con semanas lo último es lo mejor del período, si hay algo. */
    fun e1rmsDelPeriodo(ej: Ejercicio, sesiones: List<Sesion>, pesoCorporal: Double, excepto: String?, referencia: Ejercicio?, periodo: Periodo?): Pair<Double?, Double?> {
        val base = e1rmsBase(ej, sesiones, pesoCorporal, excepto, referencia)
        val mejor = periodo?.let { p ->
            apariciones(ej.id, sesiones.filter(p::incluye), excepto).mapNotNull { mejorE1rm(it.item, ej, it.sesion.pesoCorporal ?: pesoCorporal) }.maxOrNull()
        } ?: return base
        return (ej.e1rmRef ?: mejor) to mejor
    }

    data class PuntoE1rm(val fecha: Long, val e1rm: Double)

    fun serieE1rm(ej: Ejercicio, sesiones: List<Sesion>, pesoCorporal: Double): List<PuntoE1rm> =
        apariciones(ej.id, sesiones)
            .mapNotNull { (sesion, item) -> mejorE1rm(item, ej, sesion.pesoCorporal ?: pesoCorporal)?.let { PuntoE1rm(sesion.inicio, it) } }
            .reversed()

    data class PuntoSosten(val fecha: Long, val segundos: Int)

    /** Lo más que se sostuvo la posición en cada sesión, para un ejercicio que se cuenta en segundos. */
    fun serieSosten(ej: Ejercicio, sesiones: List<Sesion>): List<PuntoSosten> =
        apariciones(ej.id, sesiones)
            .mapNotNull { (sesion, item) -> item.series.filter { it.sostenida }.mapNotNull { it.hecho?.reps }.maxOrNull()?.let { PuntoSosten(sesion.inicio, it) } }
            .reversed()

    /** El día local de un instante. */
    fun diaLocal(t: Long, zona: TimeZone): LocalDate = Instant.fromEpochMilliseconds(t).toLocalDateTime(zona).date

    /** La fecha local como clave 'aaaa-mm-dd'. */
    fun fechaLocal(t: Long, zona: TimeZone): String = diaLocal(t, zona).toString()

    /** Lunes de la semana de una fecha, como clave 'aaaa-mm-dd'. */
    fun semanaDe(t: Long, zona: TimeZone): String {
        val d = diaLocal(t, zona)
        return d.minus(d.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY).toString()
    }

    /** Series por músculo en una semana, con conteo fraccional (1 directo, 0,5 indirecto). */
    fun volumenSemanal(sesiones: List<Sesion>, ejercicios: Map<String, Ejercicio>, semana: String, zona: TimeZone): Map<String, Double> {
        val vol = linkedMapOf<String, Double>()
        for (s in cerradas(sesiones)) {
            if (semanaDe(s.inicio, zona) != semana) continue
            for (item in s.items) {
                val ej = ejercicios[item.ejercicioId] ?: continue
                // Las miniseries de myo-reps cuentan juntas como una serie más, no como una cada una.
                val n = item.series.count { it.hecho != null && (it.tipo == null || it.tipo == TipoSerie.FATIGA) } +
                    (if (item.series.any { it.tipo == TipoSerie.MYO && it.hecho != null }) 1 else 0)
                for ((m, f) in ej.musculos) vol[m] = (vol[m] ?: 0.0) + n * f
            }
        }
        return vol
    }

    private fun medio(r: Rango) = (r.min + r.max) / 2

    @Serializable
    data class Desvio(
        /** RPE hecho menos RPE pedido, promedio; positivo = más duro de lo prescrito. */
        val rpe: Double?,
        /** Reps hechas menos reps pedidas (centro del rango), promedio. */
        val reps: Double?,
        /** En las series con carga por %: RPE hecho menos el que predice la tabla con el e1RM del día. */
        val contraTabla: Double?,
        val n: Int,
    )

    @Serializable
    data class Desvios(val top: Desvio, val backoff: Desvio)

    /** Desvíos entre lo prescrito y lo hecho, por rol del grupo (top / back-off), en las últimas sesiones. */
    fun desvios(ej: Ejercicio, sesiones: List<Sesion>, pesoCorporal: Double, ultimas: Int = 6): Desvios {
        val top = mutableListOf<SerieRegistro>()
        val backoff = mutableListOf<SerieRegistro>()
        val tabla = mutableListOf<Double>()
        for ((sesion, item) in apariciones(ej.id, sesiones).take(ultimas)) {
            val bw = sesion.pesoCorporal ?: pesoCorporal
            val e1Dia = item.series.filter { it.grupo == 0 }.fold(0.0) { m, s -> max(m, e1rmDeSerie(s, ej, bw) ?: 0.0) }
            for (s in item.series) {
                val h = s.hecho
                if (h == null || s.tipo != null) continue
                (if (s.grupo > 0) backoff else top).add(s)
                val total = totalHecho(s, ej, bw)
                if (s.grupo > 0 && e1Dia > 0 && total != null && total != 0.0 && !s.sostenida && h.rpe != null)
                    tabla += h.rpe - Rpe.rpeEsperado(total, h.reps, e1Dia)
            }
        }
        fun prom(xs: List<Double>) = if (xs.isEmpty()) null else xs.sum() / xs.size
        fun resumen(xs: List<SerieRegistro>, conTabla: Boolean) = Desvio(
            rpe = prom(xs.mapNotNull { s -> s.objetivo.rpe?.let { o -> s.hecho?.rpe?.let { it - medio(o) } } }),
            reps = prom(xs.mapNotNull { s -> s.objetivo.reps?.takeIf { !s.sostenida }?.let { s.hecho!!.reps - medio(it) } }),
            contraTabla = if (conTabla) prom(tabla) else null,
            n = xs.size,
        )
        return Desvios(resumen(top, false), resumen(backoff, true))
    }

    /** Señales de fatiga: e1RM que cae varias sesiones seguidas, RPE que sube a igual carga. */
    fun senalesFatiga(ej: Ejercicio, sesiones: List<Sesion>, pesoCorporal: Double): List<String> {
        val out = mutableListOf<String>()
        val pts = serieE1rm(ej, sesiones, pesoCorporal).takeLast(4)
        if (pts.size == 4 && pts.zipWithNext().all { (a, b) -> b.e1rm < a.e1rm }) out += "el e1RM cayó tres sesiones seguidas"

        val tops = apariciones(ej.id, sesiones).take(3)
            .mapNotNull { (_, item) -> item.series.find { it.grupo == 0 && it.hecho != null && it.tipo == null }?.hecho }
            .filter { it.peso != null && it.rpe != null }
        if (tops.size == 3) {
            val (c, b, a) = tops
            if (a.peso == b.peso && b.peso == c.peso && a.reps == c.reps && c.rpe!! > b.rpe!! && b.rpe > a.rpe!!)
                out += "el RPE del top sube con la misma carga"
        }
        return out
    }
}
