package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Día estresante (especificación, sección 7), con el protocolo de guardia del autor como reglas (port de
 * `src/lib/estres.ts`). Una guardia es una jornada de 20 h o más; una jornada larga, de 10 a 20 h.
 */
object Estres {
    const val GUARDIA = 20.0
    const val JORNADA_LARGA = 10.0

    @Serializable
    data class Aviso(val nivel: NivelAviso, val texto: String)

    @Serializable
    enum class NivelAviso { @SerialName("alto") ALTO, @SerialName("medio") MEDIO, @SerialName("info") INFO }

    @Serializable
    data class Estado(
        val avisos: List<Aviso>,
        /** La próxima sesión de fuerza saca una back-off por ejercicio. */
        val recortarBackoff: Boolean,
        /** Calidad de running prohibida hoy (menos de 48 h desde el fin de una guardia). */
        val sinCalidad: Boolean,
        /** Hubo guardia en los últimos 7 días. */
        val semanaConGuardia: Boolean,
        /** Día de guardia, día siguiente o jornada larga de hoy: no se entrena. */
        val noSeEntrena: Boolean,
    )

    fun evaluar(estres: List<DiaEstres>, sesiones: List<Sesion>, hoy: LocalDate, zona: TimeZone): Estado {
        val avisos = mutableListOf<Aviso>()
        var recortarBackoff = false
        var sinCalidad = false
        var semanaConGuardia = false
        var noSeEntrena = false

        fun dias(fecha: String) = LocalDate.parse(fecha).daysUntil(hoy)
        val recientes = estres.filter { dias(it.fecha) in 0..7 }
        // Una sesión de fuerza cerrada que empezó desde el día siguiente al estresante.
        fun fuerzaDesde(fecha: String): Boolean {
            val desde = LocalDate.parse(fecha).let { LocalDate.fromEpochDays(it.toEpochDays() + 1) }.atStartOfDayIn(zona).toEpochMilliseconds()
            return sesiones.any { it.fin != null && it.inicio >= desde }
        }

        for (e in recientes.sortedByDescending { it.fecha }) {
            val d = dias(e.fecha)
            if (e.horas >= GUARDIA) {
                if (d <= 1) noSeEntrena = true
                if (d <= 6) semanaConGuardia = true
                if (d == 0) avisos += Aviso(NivelAviso.ALTO, "Día de guardia: hoy no se entrena.")
                else if (d == 1) avisos += Aviso(NivelAviso.ALTO, "Día después de la guardia: recuperación. Como mucho, trote muy suave 20–30 min.")
                // La guardia termina al día siguiente de empezar: 48 h desde ahí son dos días más.
                if (d <= 2) sinCalidad = true
                if (d >= 1 && !fuerzaDesde(e.fecha)) recortarBackoff = true
            } else if (e.horas >= JORNADA_LARGA) {
                if (d == 0) {
                    noSeEntrena = true
                    avisos += Aviso(NivelAviso.ALTO, "Jornada de ${jsNum(e.horas)} h: hoy no se entrena.")
                } else if (d == 1 && e.sueno != null && e.sueno < 7 && !fuerzaDesde(e.fecha)) recortarBackoff = true
            }
        }

        if (recortarBackoff) avisos += Aviso(NivelAviso.MEDIO, "Primera sesión de fuerza después de la guardia: una back-off menos por ejercicio.")
        if (sinCalidad) avisos += Aviso(NivelAviso.MEDIO, "Running: hasta pasadas 48 h de la guardia, solo sesiones suaves y acortadas.")

        // Sin duplicados (dos guardias en la semana repetirían el aviso semanal).
        return Estado(avisos.distinctBy { it.texto }, recortarBackoff, sinCalidad, semanaConGuardia, noSeEntrena)
    }
}
