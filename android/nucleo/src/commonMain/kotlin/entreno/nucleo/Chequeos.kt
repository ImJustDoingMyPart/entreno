package entreno.nucleo

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.serialization.Serializable

/** La pregunta del día siguiente (port de `src/lib/chequeo.ts`). */
object Chequeos {
    /** A partir de este valor de agujetas, la sesión exigente de running se posterga. */
    const val UMBRAL_AGUJETAS = 6.0

    private fun nombreDe(t: TipoCarrera) = when (t) {
        TipoCarrera.LARGA -> "larga"
        TipoCarrera.ESPECIFICA -> "especifica"
        TipoCarrera.FACIL -> "fácil"
        TipoCarrera.UMBRAL -> "umbral"
        TipoCarrera.TEST -> "test"
        TipoCarrera.CALIDAD -> "calidad"
        TipoCarrera.LIBRE -> "libre"
    }

    /** ¿Qué se hizo ayer? */
    fun actividadDeAyer(sesiones: List<Sesion>, carreras: List<Carrera>, hoy: Long, zona: TimeZone): List<String> {
        val ayer = Calculos.diaLocal(hoy, zona).minus(1, DateTimeUnit.DAY).toString()
        return sesiones.filter { it.fin != null && Calculos.fechaLocal(it.inicio, zona) == ayer }.map { it.nombre } +
            carreras.filter { it.fecha == ayer }.map { "carrera ${nombreDe(it.tipo)}" }
    }

    /** Se pregunta si ayer hubo fuerza o carrera y hoy todavía no se contestó ni se descartó. */
    fun toca(chequeos: List<Chequeo>, sesiones: List<Sesion>, carreras: List<Carrera>, hoy: Long, zona: TimeZone): Boolean {
        val hoyStr = Calculos.fechaLocal(hoy, zona)
        if (chequeos.any { it.fecha == hoyStr }) return false
        return actividadDeAyer(sesiones, carreras, hoy, zona).isNotEmpty()
    }

    fun deHoy(chequeos: List<Chequeo>, hoy: Long, zona: TimeZone): Chequeo? {
        val fecha = Calculos.fechaLocal(hoy, zona)
        return chequeos.find { it.fecha == fecha }?.takeIf { it.descartado != true }
    }

    @Serializable
    data class DelDia(val avisos: List<Estres.Aviso>, val sinCalidad: Boolean)

    /** Lo que la respuesta de hoy cambia del día. */
    fun avisos(chequeos: List<Chequeo>, hoy: Long, zona: TimeZone): DelDia {
        val c = deHoy(chequeos, hoy, zona) ?: return DelDia(emptyList(), false)
        val out = mutableListOf<Estres.Aviso>()
        var sinCalidad = false
        val agujetas = c.agujetas
        val recuperacion = c.recuperacion
        if (agujetas != null && agujetas >= UMBRAL_AGUJETAS) {
            sinCalidad = true
            out += Estres.Aviso(Estres.NivelAviso.MEDIO, "Agujetas de ${jsNum(agujetas)}/10: la sesión exigente de running se posterga. Hoy va la suave que sigue, o descanso.")
        }
        if (agujetas != null && agujetas > 0 && "aductores" in c.zonas)
            out += Estres.Aviso(Estres.NivelAviso.ALTO, "Agujetas en los aductores: es la única condición en la que apareció el pinchazo. Sentadilla con cuidado.")
        if (recuperacion != null && recuperacion <= 3)
            out += Estres.Aviso(Estres.NivelAviso.MEDIO, "Recuperación de ${jsNum(recuperacion)}/10. El RPE baja las cargas solo; el volumen no se ajusta solo.")
        return DelDia(out, sinCalidad)
    }
}
