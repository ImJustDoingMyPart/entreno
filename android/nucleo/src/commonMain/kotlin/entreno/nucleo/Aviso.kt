package entreno.nucleo

/**
 * El texto de la notificación de la sesión: la próxima serie sin registrar y, si toca, el calentamiento que
 * va antes (port de `textoPendiente` de `src/lib/aviso.ts`).
 */
object Aviso {
    data class Texto(val titulo: String, val cuerpo: String, val paso: Sesiones.Paso)

    /** Título y cuerpo para la primera serie sin registrar, o null si no queda ninguna. */
    fun pendiente(s: Sesion, ejercicios: Map<String, Ejercicio>, ajustes: Ajustes, calentadas: Map<String, Int>): Texto? {
        val p = Sesiones.pendiente(s) ?: return null
        val it = s.items[p.item]
        val x = it.series[p.serie]
        val ej = ejercicios[it.ejercicioId]
        val suya = x.ejercicioId?.let { id -> ejercicios[id] } ?: ej
        val nombre = suya?.nombre ?: "¿ejercicio borrado?"
        val corporal = ej?.corporal ?: false
        val trabajo = Formato.objetivo(x.objetivo, corporal)

        if (ej != null && ajustes.avisoCalentamiento) {
            val cal = Calentamiento.antes(ej, it, p.serie, ajustes, suya ?: ej)
            val hechas = calentadas[it.slotId] ?: 0
            val faltan = cal.drop(hechas)
            if (faltan.isNotEmpty()) {
                fun serieCal(k: SerieCalentamiento) =
                    "${if (k.porLado != 0.0) Formato.kg(k.peso) + " kg" else "barra"} × ${k.reps}${if (k.cinto) " (cinturón)" else ""}"
                return Texto(
                    "Calentamiento: $nombre, ${hechas + 1} de ${cal.size}",
                    "${faltan.joinToString(" · ") { k -> serieCal(k) }}\nDespués: $trabajo",
                    p,
                )
            }
        }

        // Por posición y no por igualdad: dos series pendientes del mismo grupo son iguales como datos.
        val comunes = it.series.count { y -> y.tipo == null }
        val antes = it.series.take(p.serie).count { y -> y.tipo == null }
        val cual = when (x.tipo) {
            TipoSerie.MYO -> "myo-rep"
            TipoSerie.DROP -> "drop"
            null -> "serie ${antes + 1} de $comunes"
        }
        return Texto("Pendiente: $nombre, $cual", trabajo, p)
    }
}
