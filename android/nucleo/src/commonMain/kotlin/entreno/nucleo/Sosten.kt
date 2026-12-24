package entreno.nucleo

/**
 * La cuenta de una posición sostenida: unos segundos para acomodarse y la cuenta regresiva hasta el
 * objetivo. Con "al menos" (30s+) sigue corriendo hasta que se suelta. Solo de la app, sin vector dorado.
 */
object Sosten {
    /** Segundos para dejar el teléfono y armar la postura. */
    const val PREPARACION = 5

    enum class Fase { PREPARAR, SOSTENER, LISTO }

    /** `reloj` es lo que se muestra; `llevados`, los segundos sostenidos hasta ahora. */
    data class Cuenta(val fase: Fase, val reloj: Int, val llevados: Int, val fraccion: Double)

    fun cuenta(ms: Long, objetivo: Int, sigue: Boolean): Cuenta {
        val previo = PREPARACION * 1000L - ms
        if (previo > 0) return Cuenta(Fase.PREPARAR, ((previo + 999) / 1000).toInt(), 0, 0.0)
        val corridos = -previo
        val llevados = (corridos / 1000).toInt()
        if (llevados >= objetivo) {
            return if (sigue) Cuenta(Fase.SOSTENER, llevados, llevados, 1.0) else Cuenta(Fase.LISTO, 0, objetivo, 1.0)
        }
        return Cuenta(Fase.SOSTENER, ((objetivo * 1000L - corridos + 999) / 1000).toInt(), llevados, corridos / (objetivo * 1000.0))
    }
}
