package entreno.nucleo

/**
 * El texto de la notificación de la sesión: la próxima serie sin registrar y, si toca, el calentamiento que
 * va antes (de `textoPendiente` de `src/lib/aviso.ts`, con otro reparto). Android corta el título en un renglón:
 * ahí va solo el ejercicio, y el primer renglón del cuerpo dice qué serie es, porque plegada se ve hasta ese.
 */
object Aviso {
    /** `paso` es la serie a la que apunta (en el calentamiento, la del ejercicio que se calienta). */
    data class Texto(val titulo: String, val cuerpo: String, val paso: Sesiones.Paso, val tanda: Sesiones.Tanda, val calentamiento: Boolean = false)

    /** Título y cuerpo para la primera tanda sin registrar, o null si no queda ninguna. */
    fun pendiente(s: Sesion, ejercicios: Map<String, Ejercicio>, ajustes: Ajustes, calentadas: Map<String, Int>): Texto? {
        val primero = Sesiones.pendiente(s) ?: return null
        val tanda = Sesiones.tandaDe(s, primero) ?: return null
        fun serie(p: Sesiones.Paso) = Sesiones.serie(s, p)
        fun ej(p: Sesiones.Paso) = ejercicios[s.items[p.item].ejercicioId]
        fun nombre(p: Sesiones.Paso) = (serie(p).ejercicioId?.let { ejercicios[it] } ?: ej(p))?.nombre ?: "¿ejercicio borrado?"
        fun trabajo(p: Sesiones.Paso) = Formato.objetivo(serie(p).objetivo, ej(p)?.corporal ?: false)

        // El calentamiento de todos los ejercicios de la tanda va antes de arrancarla.
        if (ajustes.avisoCalentamiento) {
            for (p in tanda.pasos) {
                val e = ej(p) ?: continue
                val item = s.items[p.item]
                val suya = serie(p).ejercicioId?.let { ejercicios[it] } ?: e
                val cal = Calentamiento.antes(e, item, p.serie, ajustes, suya)
                val hechas = calentadas[item.slotId] ?: 0
                val faltan = cal.drop(hechas)
                if (faltan.isEmpty()) continue
                fun serieCal(k: SerieCalentamiento) =
                    "${if (k.porLado != 0.0) Formato.kg(k.peso) + " kg" else "barra"} × ${k.reps}${if (k.cinto) " (cinturón)" else ""}"
                return Texto(
                    nombre(p),
                    "Calentamiento ${hechas + 1} de ${cal.size} · ${faltan.joinToString(" · ") { k -> serieCal(k) }}\nDespués: ${trabajo(p)}",
                    p, tanda, calentamiento = true,
                )
            }
        }

        val nombres = tanda.pasos.distinctBy { it.item }.joinToString(" + ") { nombre(it) }
        return when (tanda.cadena) {
            Sesiones.Cadena.SUPERSERIE -> Texto(
                "Superserie: $nombres",
                tanda.pasos.joinToString("\n") { "${nombre(it)}: ${trabajo(it)}" },
                primero, tanda,
            )
            Sesiones.Cadena.DROPSET -> Texto("Dropset: $nombres", "${trabajo(tanda.pasos[0])}, ${tanda.pasos.size - 1} bajadas", primero, tanda)
            Sesiones.Cadena.MYO -> Texto("Myo-reps: $nombres", "${trabajo(tanda.pasos[0])}, ${tanda.pasos.size - 1} miniseries", primero, tanda)
            Sesiones.Cadena.SERIE -> {
                // Por posición y no por igualdad: dos series pendientes del mismo grupo son iguales como datos.
                val series = s.items[primero.item].series
                val comunes = series.count { it.tipo == null }
                val antes = series.take(primero.serie).count { it.tipo == null }
                val turno = Mixtas.turno(s, primero, ejercicios)
                val cual = if (series[primero.serie].tipo == TipoSerie.FATIGA) Entradas.etiqueta(s, primero) else "serie ${antes + 1} de $comunes"
                val renglon = listOfNotNull(turno?.lleva?.uppercase(), cual, trabajo(primero)).joinToString(" · ")
                Texto(turno?.nombre ?: nombres, renglon + (turno?.antes?.let { "\nCambia: la anterior fue $it" } ?: ""), primero, tanda)
            }
        }
    }
}
