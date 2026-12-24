package entreno.nucleo

import kotlin.math.max
import kotlin.math.min

/**
 * Qué cargar en la próxima serie (port de `src/lib/sugerencia.ts`, donde está la regla completa con sus
 * fuentes): la regla de progresión de *Train Smarter, Not Longer* más el techo de RPE de la prescripción.
 * Cada slot progresa por su cuenta, y dentro de la sesión todas las series de un grupo van con la misma
 * carga salvo que la anterior haya pasado el RPE máximo.
 */
data class Sugerencia(
    /** Lo que se carga: en un corporal, el lastre. */
    val peso: Double?,
    val reps: Int?,
    val motivo: String,
)

data class DatosSugerencia(
    val ej: Ejercicio,
    val slotId: String,
    val prescripcion: String,
    val sesionId: String?,
    val sesiones: List<Sesion>,
    val pesoCorporal: Double,
    val incremento: Double,
    /** La combinación de referencia de la familia: de ahí arranca una que no tiene historial. */
    val referencia: Ejercicio? = null,
    /** Solo en un programa con semanas. */
    val periodo: Periodo? = null,
)

object Sugerencias {
    /** Descuento al e1RM por cada repetición de distancia entre la serie de origen y la que se pide. */
    private const val DESCUENTO_POR_REP = 0.015

    private class Caso(val d: DatosSugerencia, val grupo: Int, val g: Grupo, val hoy: List<SerieRegistro>)

    private fun hechas(series: List<SerieRegistro>, grupo: Int) = series.filter { it.grupo == grupo && it.tipo == null && it.hecho != null }

    private class Mejor(val e1rm: Double, val reps: Int)

    /** La mejor serie con e1RM, con las repeticiones de las que sale. */
    private fun mejorSerie(series: List<SerieRegistro>, ej: Ejercicio, bw: Double): Mejor? {
        var mejor: Mejor? = null
        for (s in series) {
            val v = Calculos.e1rmDeSerie(s, ej, bw)
            if (v != null && (mejor == null || v > mejor.e1rm)) mejor = Mejor(v, s.hecho!!.reps)
        }
        return mejor
    }

    /**
     * El e1RM desde el que se calcula la primera vez: hoy, si no el historial, con su descuento y sin pasar
     * la referencia manual. Una combinación sin nada propio hace lo mismo con la referencia de su familia.
     */
    private fun e1rmPrudente(c: Caso, repsPedidas: Int): Double? {
        val d = c.d
        fun delHistorial(ej: Ejercicio): Mejor? =
            d.periodo?.let { p ->
                Calculos.apariciones(ej.id, d.sesiones.filter(p::incluye), d.sesionId)
                    .mapNotNull { (sesion, item) -> mejorSerie(item.series, ej, sesion.pesoCorporal ?: d.pesoCorporal) }.maxByOrNull { it.e1rm }
            } ?: Calculos.apariciones(ej.id, d.sesiones, d.sesionId)
                .firstNotNullOfOrNull { (sesion, item) -> mejorSerie(item.series, ej, sesion.pesoCorporal ?: d.pesoCorporal) }

        var de = d.ej
        var origen = mejorSerie(c.hoy, d.ej, d.pesoCorporal) ?: delHistorial(d.ej)
        val otra = d.referencia
        if (origen == null && d.ej.e1rmRef == null && otra != null && otra.id != d.ej.id) {
            de = otra
            origen = delHistorial(otra)
        }
        if (origen == null) return de.e1rmRef
        val v = origen.e1rm * (1 - max(0, origen.reps - repsPedidas) * DESCUENTO_POR_REP)
        val ref = de.e1rmRef
        return if (ref != null && ref != 0.0) min(v, ref) else v
    }

    /** La carga para la tabla, ya redondeada y en lo que se carga (en un corporal, el lastre). */
    private fun aCargar(total: Double, d: DatosSugerencia) =
        Cargas.redondear(if (d.ej.corporal) total - d.pesoCorporal else total, d.incremento)

    private class Vez(val sesion: Sesion, val delGrupo: List<SerieRegistro>, val previas: List<SerieRegistro>)

    /**
     * La última vez que este slot, con esta prescripción, tuvo series hechas en este grupo. En un programa con
     * semanas alcanza con que el grupo pida el mismo esfuerzo: sumar una serie no reinicia la progresión.
     */
    private fun vezDelSlot(c: Caso): Vez? {
        val d = c.d
        for ((sesion, item) in Calculos.apariciones(d.ej.id, d.sesiones, d.sesionId)) {
            if (item.slotId != d.slotId) continue
            if (item.prescripcion != d.prescripcion) {
                if (d.periodo == null) continue
                val g = (Notacion.interpretar(item.prescripcion) as? Resultado.Ok)?.valor?.grupos?.getOrNull(c.grupo)
                if (g == null || !Periodizacion.mismoEsfuerzo(g, c.g)) continue
            }
            val delGrupo = item.series.filter { it.grupo == c.grupo && it.tipo == null }
            val previas = delGrupo.filter { it.hecho != null }
            if (previas.isNotEmpty()) return Vez(sesion, delGrupo, previas)
        }
        return null
    }

    /** AMRAP, por repeticiones o por tiempo: la misma carga y una repetición más que la marca anterior. */
    private fun sugerirAmrap(c: Caso): Sugerencia {
        val d = c.d
        val ant = vezDelSlot(c)
        val marca = ant?.previas?.maxOf { it.hecho!!.reps }
        val previo = hechas(c.hoy, c.grupo).lastOrNull()?.hecho ?: ant?.previas?.lastOrNull()?.hecho
        val peso = d.ej.cargaFija ?: previo?.peso ?: (if (d.ej.corporal) 0.0 else null)
        if (marca == null) return Sugerencia(peso, null, "primera vez: esta es la marca para superar")
        return Sugerencia(peso, marca + 1, "superar las $marca de la vez anterior")
    }

    /** Cuánto sube una posición sostenida de una sesión a la otra, en segundos. */
    private const val PASO_SEGUNDOS = 5

    /** Isométrica: se progresa en segundos hasta el tope y ahí, en la variante; la tabla de RPE no la cubre. */
    private fun sugerirSosten(c: Caso, min: Int, maxR: Int, rpeMax: Double?): Sugerencia {
        val d = c.d
        val deHoy = hechas(c.hoy, c.grupo).lastOrNull()?.hecho
        val ant = vezDelSlot(c)
        val peso = d.ej.cargaFija ?: deHoy?.peso ?: ant?.previas?.lastOrNull()?.hecho?.peso ?: (if (d.ej.corporal) 0.0 else null)
        if (deHoy != null) {
            if (rpeMax != null && deHoy.rpe != null && deHoy.rpe > rpeMax)
                return Sugerencia(peso, max(1, deHoy.reps - PASO_SEGUNDOS), "la serie anterior pasó de RPE ${jsNum(rpeMax)}")
            return Sugerencia(peso, deHoy.reps, "lo mismo que la serie anterior")
        }
        if (ant == null) return Sugerencia(peso, min, if (rpeMax == null) "primera vez" else "primera vez: buscá una variante que dé esto")
        val peor = ant.previas.minOf { it.hecho!!.reps }
        val rpePeor = ant.previas.mapNotNull { it.hecho!!.rpe }.maxOrNull()
        if (rpeMax != null && rpePeor != null && rpePeor > rpeMax) return Sugerencia(peso, min(maxR, peor), "los mismos segundos, buscando menos RPE")
        if (ant.previas.size < ant.delGrupo.size) return Sugerencia(peso, min(maxR, peor), "los mismos segundos: la vez anterior no se completó")
        if (peor >= maxR) return Sugerencia(peso, maxR, if (rpeMax == null) "lo mismo que la vez anterior" else "tope alcanzado: probá una variante más difícil")
        return Sugerencia(peso, min(maxR, peor + PASO_SEGUNDOS), "unos segundos más que la vez anterior")
    }

    /** Con una sola carga posible, lo único que progresa son las repeticiones. */
    private fun sugerirFija(c: Caso, peso: Double, min: Int, maxR: Int, rpeMax: Double?): Sugerencia {
        val d = c.d
        val deHoy = hechas(c.hoy, c.grupo).lastOrNull()?.hecho
        if (deHoy != null) {
            if (rpeMax != null && deHoy.rpe != null && deHoy.rpe > rpeMax) {
                return Sugerencia(peso, max(min, deHoy.reps - 1), "la serie anterior pasó de RPE ${jsNum(rpeMax)}")
            }
            return Sugerencia(peso, deHoy.reps, "misma cantidad que la serie anterior")
        }
        val ant = vezDelSlot(c)
        if (ant != null) {
            val repsPeor = ant.previas.minOf { it.hecho!!.reps }
            val rpes = ant.previas.mapNotNull { it.hecho!!.rpe }
            if (rpeMax != null && rpes.isNotEmpty() && rpes.max() > rpeMax) return Sugerencia(peso, repsPeor, "mismas repeticiones, buscando menos RPE")
            if (repsPeor >= maxR) return Sugerencia(peso, maxR, "tope del rango: esta carga ya está quedando chica")
            return Sugerencia(peso, repsPeor + 1, "carga fija: una repetición más")
        }
        var reps = min
        // La marca más reciente en cualquier día vale más que la referencia manual.
        val reciente = Calculos.apariciones(d.ej.id, d.sesiones, d.sesionId)
            .firstNotNullOfOrNull { (sesion, item) -> mejorSerie(item.series, d.ej, sesion.pesoCorporal ?: d.pesoCorporal) }
        val unoRM = reciente?.e1rm ?: d.ej.e1rmRef
        if (unoRM != null && unoRM != 0.0 && rpeMax != null) {
            for (r in maxR downTo min) {
                if (unoRM * Rpe.fraccion(r, rpeMax) >= peso) {
                    reps = r
                    break
                }
            }
        }
        return Sugerencia(peso, reps, "carga fija: primera vez")
    }

    /** Sugerencia para las series pendientes de un grupo. Null si la prescripción no da para calcularla. */
    fun sugerir(d: DatosSugerencia, grupo: Int, g: Grupo, hoy: List<SerieRegistro>): Sugerencia? {
        val c = Caso(d, grupo, g, hoy)
        val ej = d.ej
        val incremento = d.incremento
        if (g.carga != null) return null
        val rango = g.reps ?: return sugerirAmrap(c)
        val min = rango.min.toInt()
        val maxR = rango.max.toInt()
        val rpeMax = g.rpe?.max
        if (g.segundos == true) return sugerirSosten(c, min, maxR, rpeMax)
        if (ej.cargaFija != null) return sugerirFija(c, ej.cargaFija, min, maxR, rpeMax)

        // Dentro de la sesión: lo que acaba de salir manda.
        val deHoy = hechas(hoy, grupo).lastOrNull()?.hecho
        if (deHoy != null) {
            val peso = deHoy.peso ?: 0.0
            if (rpeMax != null && deHoy.rpe != null && deHoy.rpe > rpeMax) {
                val total = if (ej.corporal) d.pesoCorporal + peso else peso
                val unoRM = total / Rpe.fraccion(deHoy.reps, deHoy.rpe)
                return Sugerencia(
                    min(aCargar(unoRM * Rpe.fraccion(deHoy.reps, rpeMax), d), peso - incremento),
                    deHoy.reps,
                    "la serie anterior pasó de RPE ${jsNum(rpeMax)}",
                )
            }
            return Sugerencia(peso, deHoy.reps, "misma carga que la serie anterior")
        }

        // La vez anterior en este mismo slot, con esta misma prescripción.
        val ant = vezDelSlot(c)
        if (ant != null) {
            val bw = ant.sesion.pesoCorporal ?: d.pesoCorporal
            val previas = ant.previas
            val peso = previas.maxOf { it.hecho!!.peso ?: 0.0 }
            val rpes = previas.mapNotNull { it.hecho!!.rpe }
            val rpePeor = rpes.maxOrNull()
            val repsPeor = previas.minOf { it.hecho!!.reps }
            val completa = previas.size == ant.delGrupo.size && previas.all { (it.hecho!!.peso ?: 0.0) == peso }
            val e1rms = previas.mapNotNull { Calculos.e1rmDeSerie(it, ej, bw) }

            if (rpeMax != null && rpePeor != null && rpePeor >= rpeMax + 1 && e1rms.isNotEmpty()) {
                return Sugerencia(
                    min(aCargar(e1rms.min() * Rpe.fraccion(maxR, rpeMax), d), peso - incremento),
                    maxR,
                    "la vez anterior llegó a RPE ${fmt(rpePeor)}",
                )
            }
            if (!completa) return Sugerencia(peso, min(maxR, repsPeor + 1), "misma carga: la vez anterior no se completó")
            if (repsPeor < maxR) return Sugerencia(peso, min(maxR, repsPeor + 1), "misma carga, una repetición más")
            if (rpeMax != null && rpePeor != null && rpePeor > rpeMax) return Sugerencia(peso, maxR, "misma carga, buscando menos RPE")

            // Tope alcanzado: se sube y se apunta a las repeticiones que da la tabla para el RPE máximo.
            val nueva = peso + incremento
            val total = if (ej.corporal) bw + nueva else nueva
            val unoRM = e1rms.maxOrNull()
            var reps = min
            if (unoRM != null && unoRM != 0.0 && rpeMax != null) {
                for (r in maxR downTo min) {
                    if (unoRM * Rpe.fraccion(r, rpeMax) >= total) {
                        reps = r
                        break
                    }
                }
            }
            return Sugerencia(nueva, reps, "tope del rango la vez anterior: sube la carga")
        }

        // Primera vez con esta prescripción: la tabla, en el extremo prudente (más reps, menos RPE).
        val rpe = g.rpe
        val base = if (rpe != null) e1rmPrudente(c, maxR) else null
        if (base == null || rpe == null) return Sugerencia(null, maxR, "primera vez: buscá la carga que dé esto")
        // En un corporal la tabla puede dar un lastre negativo: eso sería pedir asistencia.
        val carga = aCargar(base * Rpe.fraccion(maxR, rpe.min), d)
        return Sugerencia(if (ej.corporal) max(0.0, carga) else carga, maxR, if (d.periodo != null) "calculada con tu e1RM para el esfuerzo de esta semana" else "primera vez: calculada con tu e1RM, con margen")
    }

    /** Pone la sugerencia como objetivo de las series pendientes: si no, la app mostraría dos pesos distintos. */
    fun aplicarSugerencia(
        series: List<SerieRegistro>,
        grupos: List<Grupo>,
        d: DatosSugerencia,
        /** Los datos con la combinación de cada serie; sin esto, todas son `d.ej`. */
        propios: ((SerieRegistro) -> DatosSugerencia)? = null,
    ): List<SerieRegistro> {
        var ultima: Double? = null
        return series.map { s ->
            if (s.hecho != null) {
                ultima = s.hecho.peso
                return@map s
            }
            // Las myo-reps van con la carga de su serie; el drop ya trae la suya.
            if (s.tipo == TipoSerie.MYO) return@map ultima?.let { s.copy(objetivo = s.objetivo.copy(peso = it)) } ?: s
            if (s.tipo != null) return@map s
            val g = grupos.getOrNull(s.grupo)
            val hoy = series.filter { it.ejercicioId == s.ejercicioId }
            val sug = if (g != null) sugerir(propios?.invoke(s) ?: d, s.grupo, g, hoy) else null
            val salida = if (sug?.peso == null) s else s.copy(objetivo = s.objetivo.copy(peso = sug.peso))
            ultima = salida.objetivo.peso
            salida
        }
    }
}
