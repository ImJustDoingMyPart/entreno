package entreno.nucleo

/**
 * El formato corto con que se anota una serie desde la notificación (PLAN-nativo.md, "Temporizador de
 * descanso", punto 6):
 *
 *   anotación := [ carga ("x" | "×") ] reps [ "@" rpe ]
 *
 * "4 @8" son 4 repeticiones a RPE 8 con la carga sugerida; "147,5 x 4 @8" cambia la carga. En un
 * corporal la carga es el lastre ("-10 x 6" es asistido). El RPE nunca se completa solo: sin "@", la
 * serie queda sin RPE, porque la base guarda hechos.
 */
object Anotacion {
    data class Leida(val peso: Double?, val reps: Int, val rpe: Double?, val cambiaCarga: Boolean)

    private const val D = """-?\d+(?:[.,]\d+)?"""
    private val FORMA = Regex("""^\s*(?:($D)\s*[x×*]\s*)?(\d+)\s*(?:@\s*(\d+(?:[.,]\d+)?))?\s*$""", RegexOption.IGNORE_CASE)

    private fun num(s: String) = s.replace(',', '.').toDouble()

    /** Lo anotado, o el error en castellano para mostrar en la misma notificación. */
    fun leer(texto: String, pesoSugerido: Double?): Result<Leida> {
        val m = FORMA.find(texto) ?: return Result.failure(IllegalArgumentException("no entiendo \"${texto.trim()}\": va como 4 @8 o 147,5 x 4 @8"))
        val reps = m.groupValues[2].toInt()
        if (reps < 0) return Result.failure(IllegalArgumentException("repeticiones negativas"))
        val rpe = m.groups[3]?.value?.let(::num)
        if (rpe != null && (rpe < 1 || rpe > 10)) return Result.failure(IllegalArgumentException("el RPE va de 1 a 10"))
        val peso = m.groups[1]?.value?.let(::num)
        return Result.success(Leida(peso ?: pesoSugerido, reps, rpe, peso != null))
    }
}
