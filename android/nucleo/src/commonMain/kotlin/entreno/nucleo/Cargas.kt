package entreno.nucleo

import kotlin.math.floor
import kotlin.math.max

/**
 * De la prescripción a los objetivos concretos de cada serie (port de `src/lib/carga.ts`).
 *
 * Todas las cargas se calculan como carga TOTAL movida (en un corporal: peso corporal + lastre) y recién
 * al final se convierten al número que se carga en la barra o en el cinturón.
 */

/** `Math.round` de JavaScript: la mitad redondea hacia arriba (`kotlin.math.round` va al par). */
fun jsRound(x: Double): Double = floor(x + 0.5)

data class ContextoBase(
    /** e1RM fijo de referencia (el del ejercicio, o si no tiene, el último). Carga total. Lo usa "%ref". */
    val e1rmRef: Double?,
    /** El último e1RM del historial (o el fijo, si todavía no hay historial). Carga total. */
    val e1rmUltimo: Double?,
    val corporal: Boolean,
    val pesoCorporal: Double,
    val incremento: Double,
)

data class Contexto(
    val base: ContextoBase,
    /** e1RM del día, sacado del top ya registrado en esta sesión. Carga total. */
    val e1rmDia: Double?,
    /** Carga total del top de esta sesión, registrada o, si no, prescrita. */
    val pesoTop: Double?,
)

object Cargas {
    fun redondear(kg: Double, incremento: Double): Double = jsRound(kg / incremento) * incremento

    /** Carga total sugerida para un grupo; null si no hay con qué calcularla. */
    fun cargaTotal(g: Grupo, ctx: Contexto): Double? {
        val b = ctx.base
        return when (val c = g.carga) {
            is Carga.Kg -> if (b.corporal) b.pesoCorporal + c.valor else c.valor
            is Carga.Pct -> {
                val base = if (c.base == Carga.Base.REF) b.e1rmRef else (ctx.e1rmDia ?: b.e1rmUltimo)
                if (base == null) null else (base * c.valor) / 100
            }
            is Carga.Rel -> if (ctx.pesoTop == null) null else ctx.pesoTop * (1 + c.valor / 100)
            null -> {
                // Solo RPE: la tabla sugiere una carga (los segundos sostenidos no están en la tabla). Se apunta al extremo prudente: más reps, menos RPE.
                val reps = g.reps
                val rpe = g.rpe
                if (rpe != null && reps != null && g.segundos != true) {
                    val base = ctx.e1rmDia ?: b.e1rmUltimo
                    if (base == null) null else base * Rpe.fraccion(reps.max.toInt(), rpe.min)
                } else null
            }
        }
    }

    /** Del total al número que se carga: redondeado, y en un corporal, solo el lastre. */
    fun aCargar(total: Double?, b: ContextoBase): Double? {
        if (total == null) return null
        val neto = if (b.corporal) total - b.pesoCorporal else total
        return redondear(neto, b.incremento)
    }

    /** Las series planas de una prescripción (con myo y drops desplegados), sin cargas todavía. */
    fun desplegar(p: Prescripcion): List<SerieRegistro> {
        val out = mutableListOf<SerieRegistro>()
        p.grupos.forEachIndexed { gi, g ->
            repeat(g.series) {
                out += SerieRegistro(gi, null, Objetivo(g.reps, g.alMenos, g.tiempo?.takeIf { it != 0 }, g.rpe, null, g.segundos), null)
                when (val x = g.extra) {
                    is Extra.Myo -> repeat(x.series) {
                        out += SerieRegistro(gi, TipoSerie.MYO, Objetivo(Rango(x.reps.toDouble()), false, rpe = null, peso = null), null)
                    }
                    is Extra.Drop -> repeat(x.veces) {
                        out += SerieRegistro(gi, TipoSerie.DROP, Objetivo(null, false, rpe = null, peso = null), null)
                    }
                    else -> {}
                }
            }
            // Una sola: las demás aparecen al anotar ([Fatiga.ajustar]).
            if (g.extra is Extra.Fatiga) out += SerieRegistro(gi, TipoSerie.FATIGA, Objetivo(g.reps, false, rpe = g.rpe, peso = null), null)
        }
        return out
    }

    /**
     * Recalcula el peso objetivo de las series pendientes con lo que ya se hizo en la sesión: cuando se
     * registra el top, las back-offs al % pasan a calcularse contra el e1RM del día.
     */
    fun asignarCargas(
        p: Prescripcion,
        series: List<SerieRegistro>,
        b: ContextoBase,
        /** Los e1RM (referencia, último) de la combinación de cada serie; sin esto, todas usan los de `b`. */
        propios: ((SerieRegistro) -> Pair<Double?, Double?>)? = null,
        e1rmDe: (SerieRegistro) -> Double?,
    ): List<SerieRegistro> {
        val top = series.filter { it.grupo == 0 && it.hecho != null }
        val e1rmsTop = top.mapNotNull(e1rmDe)
        val e1rmDia = e1rmsTop.maxOrNull()
        var ctx = Contexto(b, e1rmDia, null)

        val hechoTop = top.lastOrNull()?.hecho
        val totalTop = if (hechoTop?.peso != null) (if (b.corporal) b.pesoCorporal + hechoTop.peso else hechoTop.peso)
        else cargaTotal(p.grupos[0], ctx)
        ctx = ctx.copy(pesoTop = totalTop)
        // El e1RM del día es de la combinación del top: en otra (con pausa, sin cinto) no vale.
        val delTop = series.find { it.grupo == 0 }?.ejercicioId
        fun de(s: SerieRegistro): Contexto {
            val suyos = propios?.invoke(s)
            val base = if (suyos == null) b else b.copy(e1rmRef = suyos.first, e1rmUltimo = suyos.second)
            return ctx.copy(base = base, e1rmDia = if (s.ejercicioId == delTop) e1rmDia else null)
        }

        var ultimaTotal: Double? = null
        return series.map { s ->
            val g = p.grupos[s.grupo]
            val extra = g.extra
            val anterior = ultimaTotal
            val total: Double? = if (s.tipo == TipoSerie.DROP && extra is Extra.Drop && anterior != null) {
                // En un corporal lo que baja es el lastre: el cuerpo no se puede sacar. 100 % es quedar sin cinto.
                if (b.corporal) b.pesoCorporal + max(0.0, anterior - b.pesoCorporal) * (1 - extra.pct / 100)
                else anterior * (1 - extra.pct / 100)
            } else if (s.tipo == TipoSerie.MYO) anterior
            else cargaTotal(g, de(s))
            val pesoHecho = s.hecho?.peso
            ultimaTotal = if (pesoHecho != null) (if (b.corporal) b.pesoCorporal + pesoHecho else pesoHecho) else total
            if (s.hecho != null) s else s.copy(objetivo = s.objetivo.copy(peso = aCargar(total, b)))
        }
    }
}
