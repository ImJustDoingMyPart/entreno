package entreno.nucleo

import kotlinx.datetime.TimeZone

/**
 * El registro en texto plano, legible desde Obsidian (port de `exportarTexto` de `src/lib/respaldo.ts`).
 * Una sesión por bloque, la prescripción entre corchetes y debajo lo hecho.
 */
object TextoPlano {
    fun exportar(sesiones: List<Sesion>, ejercicios: Map<String, Ejercicio>, zona: TimeZone): String =
        sesiones.filter { it.fin != null }.sortedBy { it.inicio }.joinToString("\n\n") { s ->
            // La PWA fecha el encabezado en UTC (`toISOString`) y el comentario en la hora local.
            val iso = Calculos.fechaLocal(s.inicio, TimeZone.UTC)
            val pc = s.pesoCorporal?.takeIf { it != 0.0 }?.let { " · PC ${jsNum(it)}" } ?: ""
            val lineas = mutableListOf("$iso ${s.nombre}$pc  ; ${Formato.fecha(Calculos.diaLocal(s.inicio, zona))}")
            for (it in s.items) {
                val ej = ejercicios[it.ejercicioId]
                lineas += "  ${ej?.nombre ?: "?"} [${it.prescripcion}]"
                for (x in it.series) {
                    val h = x.hecho
                    val hecho = if (h != null) Formato.hecha(h, ej?.corporal == true, x.sostenida) else if (x.saltada == true) "(saltada)" else "(sin registrar)"
                    val tipo = when (x.tipo) {
                        TipoSerie.MYO -> "myo"
                        TipoSerie.DROP -> "drop"
                        TipoSerie.FATIGA -> "fatiga"
                        null -> null
                    }
                    val aparte = listOfNotNull(tipo, x.ejercicioId?.let { id -> ejercicios[id]?.nombre ?: "?" }).joinToString(" · ")
                    lineas += "    $hecho${if (aparte.isEmpty()) "" else "  ; $aparte"}"
                }
            }
            if (s.nota.isNotEmpty()) lineas += "  ; ${s.nota}"
            lineas.joinToString("\n")
        }
}
