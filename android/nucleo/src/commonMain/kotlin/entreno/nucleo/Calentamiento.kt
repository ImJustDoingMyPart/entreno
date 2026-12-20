package entreno.nucleo

import kotlinx.serialization.Serializable
import kotlin.math.max

/**
 * Series de calentamiento sugeridas (port de `src/lib/calentamiento.ts`, con sus fuentes): se calienta en
 * el mismo ejercicio, subiendo de carga mientras bajan las reps hasta quedar cerca del top, con la barra
 * más pares de un mismo disco. Es una heurística: no se registra y se puede ignorar.
 */
@Serializable
data class SerieCalentamiento(
    val peso: Double,
    val reps: Int,
    /** Discos por lado (todos del mismo peso); 0 es la barra sola. */
    val porLado: Double,
    /** Primera serie con cinto (solo en ejercicios con la variante "cinto"). */
    val cinto: Boolean,
)

object Calentamiento {
    /** Fracción del top → reps. Las fracciones que redondean a la misma carga se funden. */
    private val ESCALERA = listOf(0.5 to 5, 0.7 to 3, 0.85 to 2)
    private val ESCALERA_SECUNDARIO = listOf(0.55 to 5, 0.8 to 3)

    /** A partir de qué fracción del top se ajusta el cinto. */
    private const val UMBRAL_CINTO = 0.8

    fun calentamiento(top: Double, barra: Double, disco: Double, desde: Double? = null, conCinto: Boolean = false, prioritario: Boolean = true): List<SerieCalentamiento> {
        val salto = 2 * disco
        fun redondear(kg: Double) = barra + jsRound((kg - barra) / salto) * salto
        // La última de calentamiento no puede quedar pegada al top (ni igual, ni a menos de un cuarto de salto).
        fun cabe(kg: Double) = kg <= top - salto / 4

        val inicio = max(barra, if (desde != null) redondear(desde) else barra)
        if (!cabe(inicio)) return emptyList()

        val out = mutableListOf<Pair<Double, Int>>()
        // Un básico arranca en la barra (o en `desde`); un secundario, ya caliente, va directo a la escalera.
        if (prioritario) out += inicio to (if (inicio == barra) 8 else 5)
        for ((f, reps) in if (prioritario) ESCALERA else ESCALERA_SECUNDARIO) {
            val peso = max(inicio, redondear(top * f))
            if (peso > (out.lastOrNull()?.first ?: 0.0) && cabe(peso)) out += peso to reps
        }

        val iCinto = if (conCinto) out.indexOfFirst { it.first >= top * UMBRAL_CINTO } else -1
        return out.mapIndexed { i, (peso, reps) -> SerieCalentamiento(peso, reps, (peso - barra) / salto, i == iCinto) }
    }

    /**
     * El calentamiento que corresponde antes de una serie: solo en la primera de un ejercicio con barra (no
     * corporal ni accesorio), si todavía no se hizo ninguna y la serie tiene carga.
     */
    fun antes(ej: Ejercicio, item: ItemSesion, serie: Int, a: Ajustes, suya: Ejercicio = ej): List<SerieCalentamiento> {
        if (ej.corporal || ej.nivel == Nivel.ACCESORIO) return emptyList()
        val peso = item.series[serie].objetivo.peso
        if (serie != 0 || item.series.any { it.hecho != null } || peso == null) return emptyList()
        return calentamiento(peso, a.barra, a.discoCalentamiento, ej.calentarDesde, Variantes.tieneCinturon(suya.variantes), ej.nivel == Nivel.BASICO)
    }
}
