package entreno.nucleo

import kotlin.math.max

/**
 * Lo que aparece cargado para registrar una serie (antes en `Play.svelte`, `cargarEntradas` y
 * `rpeSugerido`). Lo usan el play y la acción "Anotar" de la notificación, así los dos proponen lo mismo.
 */
object Entradas {
    data class Valores(val peso: Double?, val reps: Int?, val rpe: Double?, val sugerencia: Sugerencia?, /** En una serie por fatiga, el RPE que la termina: se ofrece, no se precarga. */ val meta: Double? = null)

    /** `ej` es el del ítem; con `ejercicios`, cada serie se calcula con su combinación. */
    fun iniciales(s: Sesion, p: Sesiones.Paso, ej: Ejercicio, sesiones: List<Sesion>, ajustes: Ajustes, ejercicios: Map<String, Ejercicio> = emptyMap()): Valores {
        val item = s.items[p.item]
        val serie = item.series[p.serie]
        val suya = Sesiones.suya(serie, ej, ejercicios)
        serie.hecho?.let { return Valores(it.peso, it.reps, it.rpe, null) }

        val o = serie.objetivo
        val bw = s.pesoCorporal ?: ajustes.pesoCorporal
        // Posición entre las comunes del grupo, por índice: dos series pendientes son iguales como datos.
        val idx = item.series.take(p.serie).count { it.grupo == serie.grupo && it.tipo == null }
        val previaHoy = item.series.take(p.serie).lastOrNull { it.hecho != null }?.hecho
        val anterior = Calculos.vezAnterior(suya.id, sesiones, s.plantillaId, item.slotId, s.id)
        val anteriorGrupo = anterior?.item?.series?.filter { it.grupo == serie.grupo && it.hecho != null && it.tipo == null } ?: emptyList()

        val sugerencia = if (serie.tipo == null) {
            (Notacion.interpretar(item.prescripcion) as? Resultado.Ok)?.valor?.grupos?.getOrNull(serie.grupo)?.let { g ->
                val d = DatosSugerencia(suya, item.slotId, item.prescripcion, s.id, sesiones, bw, ajustes.incremento, Variantes.referencia(suya, ejercicios + (suya.id to suya)), periodo = Periodo.de(s))
                Sugerencias.sugerir(d, serie.grupo, g, item.series.filter { it.ejercicioId == serie.ejercicioId })
            }
        } else null

        val peso = o.peso
            ?: (if (serie.tipo != null) previaHoy?.peso else null)
            ?: anteriorGrupo.getOrNull(idx)?.hecho?.peso
            ?: previaHoy?.peso
            ?: if (ej.corporal) 0.0 else null
        // Una bajada se precarga con lo que salió en esa misma bajada la vez anterior, no con la serie entera.
        val bajadaAnterior = if (serie.tipo == TipoSerie.DROP) {
            val cual = item.series.take(p.serie).count { it.grupo == serie.grupo && it.tipo == TipoSerie.DROP }
            anterior?.item?.series?.filter { it.grupo == serie.grupo && it.tipo == TipoSerie.DROP }?.getOrNull(cual)?.hecho?.reps
        } else null
        val reps = sugerencia?.reps
            ?: bajadaAnterior
            ?: o.reps?.let { (if (o.alMenos) it.min else it.max).toInt() }
            ?: if (o.tiempo != null) null else (anteriorGrupo.getOrNull(idx)?.hecho?.reps ?: 10)
        // Por fatiga el RPE decide cuándo se termina: no se precarga, para no confirmar el de la meta sin pensarlo.
        if (serie.tipo == TipoSerie.FATIGA) return Valores(peso, reps, null, null, o.rpe?.min)
        val rpe = o.rpe?.min ?: rpeSugerido(s, p, ej, anteriorGrupo.getOrNull(idx)?.hecho?.rpe, peso, reps, bw)
        return Valores(peso, reps, rpe, sugerencia)
    }

    /**
     * Sin RPE pedido (back-off por %), en básicos y secundarios el RPE igual se registra: arranca en el de
     * la vez anterior en esa serie o, si no hay, en el que predice la tabla con el e1RM del día. Las dos
     * con piso en 7: con descansos cortos una back-off nunca se siente tan liviana como dice la tabla.
     */
    private fun rpeSugerido(s: Sesion, p: Sesiones.Paso, ej: Ejercicio, previo: Double?, peso: Double?, reps: Int?, bw: Double): Double? {
        val item = s.items[p.item]
        if (ej.nivel == Nivel.ACCESORIO || item.series[p.serie].tipo != null) return null
        if (previo != null) return max(7.0, previo)
        // El e1RM del top solo predice algo en su misma combinación.
        val e1Dia = item.series.filter { it.grupo == 0 && it.ejercicioId == item.series[p.serie].ejercicioId }.maxOfOrNull { Calculos.e1rmDeSerie(it, ej, bw) ?: 0.0 } ?: 0.0
        if (e1Dia == 0.0 || peso == null || reps == null) return null
        return max(7.0, Rpe.rpeEsperado(if (ej.corporal) bw + peso else peso, reps, e1Dia))
    }

    /**
     * Los kilos de cada bajada de la tanda si la primera serie se hace con `peso` y no con lo previsto: se
     * calculan igual que al registrarla. Vacío si la tanda no es un dropset.
     */
    fun bajadas(s: Sesion, t: Sesiones.Tanda, peso: Double, sesiones: List<Sesion>, ajustes: Ajustes, ejercicios: Map<String, Ejercicio>): Map<Sesiones.Paso, Double> {
        if (t.cadena != Sesiones.Cadena.DROPSET) return emptyMap()
        val p = t.pasos.first()
        val item = s.items[p.item]
        val ej = ejercicios[item.ejercicioId] ?: return emptyMap()
        val series = item.series.toMutableList()
        for (q in t.pasos) series[q.serie] = series[q.serie].copy(hecho = null)
        series[p.serie] = series[p.serie].copy(hecho = SerieHecha(peso, 1, null, 0))
        val supuesta = s.copy(items = s.items.toMutableList().also { it[p.item] = item.copy(series = series) })
        val nuevas = Sesiones.recalcular(supuesta, p.item, ej, sesiones, ajustes, ejercicios).items[p.item].series
        return t.pasos.drop(1).mapNotNull { q -> nuevas[q.serie].objetivo.peso?.let { q to it } }.toMap()
    }

    /**
     * Los RPE que ofrece la notificación para confirmar una serie con la carga y las reps sugeridas: el
     * sugerido y uno de cada lado, corridos hacia abajo si se pasan de 10 (9 → 8, 9, 10). Vacío si la serie
     * no lleva RPE (myo, drop, accesorios sin pedido): ahí se confirma sin RPE.
     */
    fun opcionesRpe(rpe: Double?): List<Double> {
        if (rpe == null) return emptyList()
        val centro = minOf(rpe, 9.0)
        return listOf(centro - 1, centro, centro + 1).map { maxOf(6.0, it) }.distinct()
    }

    /**
     * Los siete medios puntos de la tira de RPE del play: de 7 a 10, corridos hacia abajo si el sugerido
     * es menor que 7 (6 → 6 a 9) para que siempre se vea.
     */
    fun escalaRpe(actual: Double?): List<Double> {
        val desde = minOf(7.0, kotlin.math.floor(actual ?: 7.0)).coerceAtLeast(1.0)
        return (0..6).map { desde + it * 0.5 }
    }

    /** En la notificación, por fatiga: la meta y los dos medios puntos de abajo, que son los que hacen seguir. */
    fun opcionesFatiga(meta: Double): List<Double> = listOf(meta - 1, meta - 0.5, meta).map { maxOf(5.0, it) }.distinct()

    /** "top", "back-off 2/3", "serie", "myo-rep" o "drop". */
    fun etiqueta(s: Sesion, p: Sesiones.Paso): String {
        val item = s.items[p.item]
        val serie = item.series[p.serie]
        when (serie.tipo) {
            TipoSerie.MYO -> return "myo-rep"
            TipoSerie.DROP -> return "drop"
            TipoSerie.FATIGA -> return "fatiga ${item.series.take(p.serie + 1).count { it.grupo == serie.grupo && it.tipo == TipoSerie.FATIGA }}"
            null -> {}
        }
        val presc = (Notacion.interpretar(item.prescripcion) as? Resultado.Ok)?.valor ?: return ""
        val r = Notacion.rol(presc, serie.grupo)
        val delGrupo = item.series.count { it.grupo == serie.grupo && it.tipo == null }
        val n = item.series.take(p.serie).count { it.grupo == serie.grupo && it.tipo == null } + 1
        val nombre = if (r == Rol.SERIES) "serie" else r.texto
        return if (delGrupo > 1) "$nombre $n/$delGrupo" else nombre
    }
}
