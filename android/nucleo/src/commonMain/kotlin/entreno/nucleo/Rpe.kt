package entreno.nucleo

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Tabla RPE de RTS (Mike Tuchscherer): qué fracción del 1RM se mueve para N repeticiones a un RPE.
 *
 * La tabla publicada (1–12 reps, RPE 6,5–10) es una sola sucesión: bajar medio punto de RPE equivale a
 * sumar media repetición. Por eso se guarda como una lista indexada en medios pasos,
 *   índice = 2·(reps − 1) + 2·(10 − RPE),
 * y cada celda de la tabla sale de ahí (8 @ 8 → índice 18 → 73,9 %).
 *
 * Valores cotejados el 2026-10-08 contra dos implementaciones independientes (ver `src/lib/rpe.ts`).
 * Más allá del índice 29 (12 reps @ 6,5) se extrapola en línea recta con el paso del tramo final.
 */
object Rpe {
    private val SUCESION = doubleArrayOf(
        1.0, 0.978, 0.955, 0.939, 0.922, 0.907, 0.892, 0.878, 0.863, 0.85,
        0.837, 0.824, 0.811, 0.799, 0.786, 0.774, 0.762, 0.751, 0.739, 0.723,
        0.707, 0.694, 0.68, 0.667, 0.653, 0.64, 0.626, 0.613, 0.599, 0.586,
    )
    private const val PASO_EXTRAPOLADO = 0.0135
    private const val PISO = 0.2

    private fun indice(reps: Double, rpe: Double) = 2 * (reps - 1) + 2 * (10 - rpe)

    /** ¿El par (reps, RPE) cae dentro de la tabla publicada? */
    fun enTabla(reps: Int, rpe: Double): Boolean {
        val i = indice(reps.toDouble(), rpe)
        return reps >= 1 && rpe <= 10 && i >= 0 && i <= SUCESION.size - 1
    }

    /** Fracción del 1RM para `reps` a `rpe`. Interpola índices no enteros (RPE en cuartos). */
    fun fraccion(reps: Int, rpe: Double): Double {
        val i = max(0.0, indice(max(1, reps).toDouble(), min(10.0, rpe)))
        val ultimo = SUCESION.size - 1
        if (i > ultimo) return max(PISO, SUCESION[ultimo] - (i - ultimo) * PASO_EXTRAPOLADO)
        val a = floor(i).toInt()
        val b = min(ultimo, a + 1)
        return SUCESION[a] + (SUCESION[b] - SUCESION[a]) * (i - a)
    }

    /** e1RM a partir de una serie. `peso` es la carga total movida (en los corporales, peso + lastre). */
    fun e1rm(peso: Double, reps: Int, rpe: Double) = peso / fraccion(reps, rpe)

    /** RPE que predice la tabla para mover `peso` por `reps` con un 1RM dado (para los desvíos). */
    fun rpeEsperado(peso: Double, reps: Int, unoRM: Double): Double {
        val objetivo = peso / unoRM
        var mejor = 10.0
        var error = Double.POSITIVE_INFINITY
        var r = 10.0
        while (r >= 1) {
            val d = abs(fraccion(reps, r) - objetivo)
            if (d < error) {
                error = d
                mejor = r
            }
            r -= 0.5
        }
        return mejor
    }
}
