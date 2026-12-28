package entreno.nucleo

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Los días fijos: cada día del programa, en los de la semana que diga. Lo hecho sale de las sesiones y los
 * saltos, y no se guarda nada más. Solo de la app: la PWA sigue en rotación.
 */
object Calendario {
    val CORTOS = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
    val LARGOS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

    /** Un día del programa en una fecha. */
    data class Turno(val plantilla: Plantilla, val fecha: LocalDate)

    data class Estado(
        /** Lo de hoy sin hacer. */
        val tocan: List<Turno>,
        /** Lo que quedó de esta semana. */
        val quedaron: List<Turno>,
        /** Lo próximo, si es de otro día: todo lo de esa fecha. */
        val proximos: List<Turno>,
        val hechos: Int,
        val total: Int,
    )

    fun lunes(f: LocalDate): LocalDate = f.minus(f.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

    fun enPalabras(dias: List<Int>?): String? = lista(dias, LARGOS)
    fun enCorto(dias: List<Int>?): String? = lista(dias, CORTOS)

    private fun lista(dias: List<Int>?, nombres: List<String>): String? {
        val l = dias.orEmpty().filter { it in 1..7 }.distinct().sorted().map { nombres[it - 1] }
        return if (l.isEmpty()) null else if (l.size == 1) l[0] else l.dropLast(1).joinToString(", ") + " y " + l.last()
    }

    fun nombre(f: LocalDate) = LARGOS[f.dayOfWeek.isoDayNumber - 1]

    private fun turnos(p: Programa, lunes: LocalDate): List<Turno> = (1..7).flatMap { d ->
        p.plantillas.filter { d in it.dias.orEmpty() }.map { Turno(it, lunes.plus(d - 1, DateTimeUnit.DAY)) }
    }

    fun estado(p: Programa, sesiones: List<Sesion>, saltos: List<Salto>, hoy: LocalDate, zona: TimeZone): Estado {
        val lunes = lunes(hoy)
        val todos = turnos(p, lunes)
        val hechos = mutableSetOf<Turno>()
        val pasados = saltos.filter { it.programaId == p.id }.mapNotNull { s -> todos.find { it.plantilla.id == s.plantillaId && it.fecha.toString() == s.fecha } }.toSet()
        // Una sesión cumple con el turno de su fecha; si no hay, con lo que quedó de antes, y si no, adelanta el que sigue.
        for (s in sesiones.filter { it.programaId == p.id && it.fin != null }.sortedBy { it.inicio }) {
            val f = Calculos.diaLocal(s.inicio, zona)
            if (lunes.daysUntil(f) !in 0..6) continue
            val suyos = todos.filter { it.plantilla.id == s.plantillaId && it !in hechos && it !in pasados }
            (suyos.find { it.fecha == f } ?: suyos.lastOrNull { it.fecha < f } ?: suyos.firstOrNull())?.let { hechos += it }
        }
        val faltan = todos.filter { it !in hechos && it !in pasados }
        // Lo que quedó se ofrece mientras ese día no vuelva a tocar en la semana.
        val quedaron = faltan.filter { t -> t.fecha < hoy && todos.none { it.plantilla.id == t.plantilla.id && it.fecha > t.fecha && it.fecha <= hoy } }
        val siguen = faltan.filter { it.fecha > hoy }.ifEmpty { turnos(p, lunes.plus(7, DateTimeUnit.DAY)) }
        return Estado(faltan.filter { it.fecha == hoy }, quedaron, siguen.filter { it.fecha == siguen.first().fecha }, hechos.size, todos.size)
    }

    /**
     * La semana del ciclo y el ciclo. Cambia el lunes, y solo si en la última hubo alguna sesión: una semana
     * entera sin entrenar no cuenta.
     */
    fun semana(p: Programa, sesiones: List<Sesion>, hoy: LocalDate, zona: TimeZone): Pair<Int, Int>? {
        val total = p.semanas ?: return null
        val u = sesiones.filter { it.programaId == p.id && it.fin != null }.maxByOrNull { it.inicio } ?: return 1 to 1
        val semana = (u.semana ?: 1).coerceIn(1, total)
        val ciclo = u.ciclo ?: 1
        return when {
            lunes(Calculos.diaLocal(u.inicio, zona)) >= lunes(hoy) -> semana to ciclo
            semana < total -> semana + 1 to ciclo
            else -> 1 to ciclo + 1
        }
    }
}
