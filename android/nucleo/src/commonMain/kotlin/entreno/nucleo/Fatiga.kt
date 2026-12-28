package entreno.nucleo

import kotlin.math.floor
import kotlin.math.max

/**
 * Volumen por porcentaje de fatiga, por *load drop* (Tuchscherer, 2016, "Fatigue percents revisited"):
 * después del top se baja la carga un porcentaje y se agregan series con las mismas repeticiones hasta que
 * el e1RM de una cae ese porcentaje respecto del e1RM del top hecho, o hasta el máximo. Las series no
 * están escritas de antemano: hay siempre una sola pendiente, que aparece al anotar la anterior. Saltarla
 * termina el ejercicio.
 */
object Fatiga {
    const val MAX = 6

    private fun e1rm(s: SerieRegistro, ej: Ejercicio, bw: Double) = Calculos.e1rmDeSerie(s.copy(tipo = null), ej, bw)

    private fun resuelta(s: SerieRegistro) = s.hecho != null || s.saltada == true

    /** La serie de la que se mide la caída: la mejor de las comunes hechas del grupo. */
    private fun referencia(series: List<SerieRegistro>, grupo: Int, ej: Ejercicio, bw: Double): Pair<SerieRegistro, Double>? =
        series.filter { it.grupo == grupo && it.tipo == null }.mapNotNull { s -> e1rm(s, ej, bw)?.let { s to it } }.maxByOrNull { it.second }

    /** La carga de las series de fatiga. Se redondea para abajo, así se termina al RPE del top y no medio punto después. */
    private fun carga(peso: Double, pct: Double, ej: Ejercicio, bw: Double, incremento: Double): Double {
        val total = (if (ej.corporal) bw + peso else peso) * (1 - pct / 100)
        val neto = floor((if (ej.corporal) total - bw else total) / incremento + 1e-9) * incremento
        return if (ej.corporal) max(0.0, neto) else neto
    }

    private fun alcanza(e: Double, ref: Double, pct: Double) = e <= ref * (1 - pct / 100) + 1e-6

    /** El RPE más bajo con el que esa carga ya muestra la caída pedida. */
    private fun meta(total: Double, reps: Int, ref: Double, pct: Double): Double =
        (10..20).map { it / 2.0 }.firstOrNull { alcanza(Rpe.e1rm(total, reps, it), ref, pct) } ?: 10.0

    /** Deja en cada grupo por fatiga las series ya resueltas y, si falta caída, una pendiente con su carga y su meta. */
    fun ajustar(
        p: Prescripcion,
        series: List<SerieRegistro>,
        ejercicio: (SerieRegistro) -> Ejercicio,
        bw: Double,
        incremento: Double,
        /** El máximo recortado (después de una guardia); sin esto, el escrito. */
        tope: Int?,
    ): List<SerieRegistro> {
        var out = series
        p.grupos.forEachIndexed { gi, g ->
            val x = g.extra as? Extra.Fatiga ?: return@forEachIndexed
            val comunes = out.filter { it.grupo == gi && it.tipo == null }
            val base = comunes.firstOrNull() ?: return@forEachIndexed
            val ej = ejercicio(base)
            val propias = out.filter { it.grupo == gi && it.tipo == TipoSerie.FATIGA }
            val hechas = propias.filter(::resuelta)
            val ref = referencia(out, gi, ej, bw)
            val ultima = hechas.lastOrNull()
            val e = ultima?.let { e1rm(it, ej, bw) }
            val corta = hechas.any { it.saltada == true } || comunes.all { it.saltada == true } ||
                (ref != null && e != null && alcanza(e, ref.second, x.pct)) || hechas.size >= (tope ?: x.max)
            val pendiente = if (corta) null else {
                val reps = ref?.first?.hecho?.reps ?: g.reps!!.max.toInt()
                val previsto = (ref?.first?.hecho?.peso ?: comunes.last().hecho?.peso ?: comunes.last().objetivo.peso)
                val peso = ultima?.hecho?.peso ?: previsto?.let { carga(it, x.pct, ej, bw, incremento) }
                val total = peso?.let { if (ej.corporal) bw + it else it }
                val rpe = if (ref != null && total != null && total > 0) Rango(meta(total, reps, ref.second, x.pct)) else g.rpe
                SerieRegistro(gi, TipoSerie.FATIGA, Objetivo(Rango(reps.toDouble()), false, rpe = rpe, peso = peso), null, ejercicioId = base.ejercicioId)
            }
            val nuevas = comunes + hechas + listOfNotNull(pendiente)
            val desde = out.indexOfFirst { it.grupo == gi }
            out = out.take(desde) + nuevas + out.drop(desde).filter { it.grupo != gi }
        }
        return out
    }

    /** Debajo del objetivo en el play: cuándo se termina y cuánto va. */
    fun motivo(item: ItemSesion, serie: SerieRegistro, ej: Ejercicio, bw: Double): String? {
        if (serie.tipo != TipoSerie.FATIGA) return null
        val g = (Notacion.interpretar(item.prescripcion) as? Resultado.Ok)?.valor?.grupos?.getOrNull(serie.grupo) ?: return null
        val x = g.extra as? Extra.Fatiga ?: return null
        val ref = referencia(item.series, serie.grupo, ej, bw) ?: return "La carga se ajusta al anotar la serie anterior."
        val ultima = item.series.lastOrNull { it.grupo == serie.grupo && it.tipo == TipoSerie.FATIGA && it.hecho != null }
        val caida = ultima?.let { e1rm(it, ej, bw) }?.let { max(0.0, (1 - it / ref.second) * 100) }
        val hasta = serie.objetivo.rpe?.let { "Hasta que sea RPE ${fmt(it.min)}" } ?: "Fatiga ${fmt(x.pct)} %"
        return if (caida == null) hasta else "$hasta · llevás ${fmt(jsRound(caida * 2) / 2)} de ${fmt(x.pct)} %"
    }
}
