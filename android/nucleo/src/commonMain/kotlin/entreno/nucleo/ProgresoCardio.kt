package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * El progreso de Cardio (PLAN-nativo.md, "Cardio"): metros a ritmo de la específica, distancia de la larga
 * a igual tiempo, los tests de 2.400 m y la meta con fecha. Todo sale del historial; nada se guarda.
 */
object ProgresoCardio {
    data class Punto(val fecha: String, val valor: Double, val detalle: String)

    /** Metros a ritmo de cada específica: tramos completos por su largo, más lo del cortado. */
    fun especifica(carreras: List<Carrera>): List<Punto> = carreras
        .filter { it.tipo == TipoCarrera.ESPECIFICA && it.tramos != null }
        .sortedBy { it.fecha }
        .map { c ->
            val t = c.tramos!!
            val metros = t.reps * t.metros + (t.cortado ?: 0)
            Punto(c.fecha, metros.toDouble(), "${t.reps} × ${t.metros} m" + (t.cortado?.let { " + $it" } ?: "") + " · pausa ${Cardio.duracion(t.pausa)}")
        }

    /**
     * La distancia de cada larga llevada al tiempo de la última: como cada larga dura 5 min más, comparar
     * kilómetros a secas mostraría progreso aunque el ritmo empeore.
     */
    fun larga(carreras: List<Carrera>): Pair<Int, List<Punto>>? {
        val l = carreras.filter { it.tipo == TipoCarrera.LARGA && it.distancia > 0 && it.tiempo > 0 }.sortedBy { it.fecha }
        val ultima = l.lastOrNull() ?: return null
        val minutos = jsRound(ultima.tiempo / 60).toInt()
        return minutos to l.map { c ->
            val metros = jsRound(c.distancia / c.tiempo * minutos * 60 / 10) * 10
            Punto(c.fecha, metros, "${Cardio.km(c.distancia)} en ${Formato.reloj(c.tiempo)}" + (c.rpe?.let { " · RPE ${fmt(it)}" } ?: ""))
        }
    }

    /** Los tests de 2.400 m, del más viejo al más nuevo, en segundos. */
    fun tests(carreras: List<Carrera>): List<Punto> = carreras
        .filter { it.tipo == TipoCarrera.TEST && it.tiempo > 0 }
        .sortedBy { it.fecha }
        .map { Punto(it.fecha, it.tiempo, Formato.ritmo(if (it.distancia > 0) it.distancia else METROS_TEST, it.tiempo)) }

    const val METROS_TEST = 2400.0

    data class EstadoMeta(
        val dias: Int,
        /** "11:40 · 4:52/km". */
        val objetivo: String,
        /** El último test: tiempo y ritmo, y cuánto le falta para la meta. */
        val ultimo: String?,
        val falta: String?,
    )

    fun meta(m: MetaCardio, carreras: List<Carrera>, hoy: LocalDate): EstadoMeta {
        val dias = hoy.daysUntil(LocalDate.parse(m.fecha))
        val ultimo = tests(carreras).lastOrNull()
        // Llevado a la distancia de la meta con el mismo ritmo.
        val proyectado = ultimo?.let { p ->
            val c = carreras.filter { it.tipo == TipoCarrera.TEST && it.fecha == p.fecha }.last()
            val metros = if (c.distancia > 0) c.distancia else METROS_TEST
            c.tiempo / metros * m.metros
        }
        return EstadoMeta(
            dias = dias,
            objetivo = "${Formato.reloj(m.segundos.toDouble())} · ${Formato.ritmo(m.metros.toDouble(), m.segundos.toDouble())}",
            ultimo = ultimo?.let { "${Formato.reloj(it.valor)} · ${it.detalle} (${it.fecha})" },
            falta = proyectado?.let { p ->
                val d = jsRound(p - m.segundos).toInt()
                if (d <= 0) "El último test ya está en la meta." else "Faltan ${Formato.reloj(d.toDouble())} para la meta."
            },
        )
    }
}
