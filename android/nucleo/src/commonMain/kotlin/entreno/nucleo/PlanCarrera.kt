package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable

/**
 * El programa de running (port de `src/lib/plancarrera.ts`, donde está su historia). Dos salidas por
 * semana con una rotación de cuatro sesiones que alterna suave y exigente. La rotación es una cola: cada
 * carrera (o salto) saca la primera sesión de su tipo, así que la exigente postergada queda primera.
 */
object PlanCarrera {
    val ROTACION = listOf(TipoRot.LARGA, TipoRot.ESPECIFICA, TipoRot.FACIL, TipoRot.UMBRAL)
    val EXIGENTE = mapOf(TipoRot.LARGA to false, TipoRot.ESPECIFICA to true, TipoRot.FACIL to false, TipoRot.UMBRAL to true)

    /** Lo anterior es del plan de tres sesiones y no cuenta para la rotación. */
    const val INICIO = "2026-10-29"

    data class Escalon(val metros: Int, val pausa: Int, val meta: Int)

    /** Escalones de la específica: se pasa al siguiente al completar la meta de tramos a ritmo. */
    val ESCALONES = listOf(
        Escalon(400, 120, 6),
        Escalon(600, 120, 4),
        Escalon(800, 120, 3),
        Escalon(800, 90, 3),
        Escalon(800, 60, 3),
    )

    /** La progresiva reemplaza al umbral la tercera de cada tres ("Programa de running", 2026-12-07). */
    const val UMBRALES_POR_PROGRESIVA = 2

    /** Una progresiva se registra como umbral y se reconoce por sus intervalos. */
    fun esProgresiva(c: Carrera) = c.tipo == TipoCarrera.UMBRAL && c.intervalos.trimStart().startsWith("progresiva", ignoreCase = true)

    val PASOS_UMBRAL = listOf("2 × 8 min", "2 × 10 min", "2 × 12 min", "3 × 10 min", "20 min continuos", "25 min continuos")

    /** Cada cuántos días toca el test de 2.400 m en lugar de la específica. */
    const val DIAS_TEST = 42

    private const val RITMO_OBJETIVO = "5:50/km (10,3 km/h)"
    private const val RAMPA = "Rampa de 2, 2 y 2 min a 7, 8 y 8,5 km/h (si 8,5 ya cuesta, terminá en 8)"

    @Serializable
    data class Propuesta(
        /** Lo que se registra: la específica se vuelve test cuando toca. */
        val tipo: TipoCarrera,
        val nombre: String,
        val donde: String,
        val contenido: String,
        val progresion: String,
        /** Para precargar el formulario de registro. */
        val intervalos: String,
        val km: Double?,
        val tramos: Tramos?,
    )

    private fun tipoRot(c: Carrera): TipoRot? = when (c.tipo) {
        TipoCarrera.LARGA -> TipoRot.LARGA
        TipoCarrera.ESPECIFICA, TipoCarrera.TEST -> TipoRot.ESPECIFICA
        TipoCarrera.FACIL -> TipoRot.FACIL
        TipoCarrera.UMBRAL -> TipoRot.UMBRAL
        TipoCarrera.CALIDAD, TipoCarrera.LIBRE -> null
    }

    private fun desde(carreras: List<Carrera>) = carreras.filter { it.fecha >= INICIO && tipoRot(it) != null }
    private fun delTipo(carreras: List<Carrera>, t: TipoCarrera) = desde(carreras).filter { it.tipo == t }.sortedByDescending { it.fecha }
    private fun minutos(c: Carrera): Int = jsRound(c.tiempo / 60 / 5).toInt() * 5
    private fun mmss(s: Int) = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"

    /** Kilómetros con hasta dos decimales, redondeando sobre los metros enteros: 1005 m → "1,01". */
    private fun km(metros: Double): String = Formato.kg(jsRound(metros / 10) / 100)

    /** La carrera solo tiene fecha: cuenta al mediodía, que ordena bien contra los saltos de ese día. */
    private fun mediodia(fecha: String, zona: TimeZone) =
        LocalDateTime(LocalDate.parse(fecha), LocalTime(12, 0)).toInstant(zona).toEpochMilliseconds()

    private class Evento(val tipo: TipoRot, val t: Long, val salto: SaltoCarrera?)

    private fun eventos(carreras: List<Carrera>, saltos: List<SaltoCarrera>, zona: TimeZone): List<Evento> =
        (desde(carreras).map { Evento(tipoRot(it)!!, mediodia(it.fecha, zona), null) } +
            saltos.filter { Calculos.fechaLocal(it.ts, zona) >= INICIO }.map { Evento(it.tipo, it.ts, it) })
            .sortedBy { it.t }

    /** Las próximas cuatro sesiones de la rotación, en orden. */
    fun cola(carreras: List<Carrera>, saltos: List<SaltoCarrera>, zona: TimeZone): List<TipoRot> {
        val q = ROTACION.toMutableList()
        for (e in eventos(carreras, saltos, zona)) {
            if (q.size < 8) q.addAll(ROTACION)
            q.remove(e.tipo)
        }
        if (q.size < 4) q.addAll(ROTACION)
        return q.take(4)
    }

    data class Opciones(
        val sinExigentePorGuardia: Boolean = false,
        val sinExigentePorAgujetas: Boolean = false,
        val noSeEntrena: Boolean = false,
    )

    @Serializable
    data class EstadoRotacion(
        val cola: List<TipoRot>,
        /** La que conviene hoy, o null si hoy ya se corrió o no se entrena. */
        val sugerida: TipoRot?,
        /** Por qué las exigentes no van hoy, si no van. */
        val bloqueo: String?,
        /** Salidas de la rotación en la semana (lunes a domingo); la meta son dos. */
        val enLaSemana: Int,
        /** El salto más reciente, si es lo último que movió la rotación: se puede deshacer. */
        val ultimoSalto: SaltoCarrera?,
    )

    /**
     * Qué toca hoy: la primera de la cola, salvo que sea exigente y haya bloqueo (menos de 48 h desde la
     * guardia, o agujetas de 6 o más); entonces, la primera suave de la cola.
     */
    fun estadoRotacion(carreras: List<Carrera>, saltos: List<SaltoCarrera>, opts: Opciones, hoy: Long, zona: TimeZone): EstadoRotacion {
        val q = cola(carreras, saltos, zona)
        val bloqueo = when {
            opts.sinExigentePorGuardia -> "menos de 48 h desde la guardia"
            opts.sinExigentePorAgujetas -> "agujetas de 6/10 o más"
            else -> null
        }
        val fecha = Calculos.fechaLocal(hoy, zona)
        val yaHoy = carreras.any { it.fecha == fecha }
        val sugerida = if (opts.noSeEntrena || yaHoy) null else q.find { !(EXIGENTE.getValue(it) && bloqueo != null) }
        val semana = Calculos.semanaDe(hoy, zona)
        val enLaSemana = desde(carreras).count { Calculos.semanaDe(mediodia(it.fecha, zona), zona) == semana }
        return EstadoRotacion(q, sugerida, bloqueo, enLaSemana, eventos(carreras, saltos, zona).lastOrNull()?.salto)
    }

    /** Lo que decide cada sesión de hoy: lo usan las propuestas en texto y los guiones de la voz. */
    data class ParametrosRotacion(
        val minLarga: Int,
        val minFacil: Int,
        val escalon: Escalon,
        val pasoUmbral: String,
        val tocaTest: Boolean,
        /** Días desde el último test; null si no hay ninguno. */
        val diasTest: Int?,
        /** El umbral de hoy es la progresiva. */
        val progresiva: Boolean = false,
    )

    fun parametros(carreras: List<Carrera>, guardiaReciente: Boolean, hoy: Long, zona: TimeZone): ParametrosRotacion {
        // Larga: 40 min la primera vez y +5 cada vez, hasta 75.
        val larga = delTipo(carreras, TipoCarrera.LARGA).firstOrNull()
        val minLarga = if (guardiaReciente) 30 else if (larga != null) minOf(75, minutos(larga) + 5) else 40

        // Fácil: 30 min, +5 cada dos vueltas (cuando las dos últimas duraron lo mismo).
        val faciles = delTipo(carreras, TipoCarrera.FACIL)
        val f1 = faciles.getOrNull(0)
        val f2 = faciles.getOrNull(1)
        val minFacil = when {
            guardiaReciente -> 20
            f1 == null -> 30
            f2 != null && minutos(f1) == minutos(f2) -> minutos(f1) + 5
            else -> minutos(f1)
        }

        // Específica: el escalón de la última; si completó la meta, el siguiente.
        val esp = ultimosTramos(carreras)
        var i = if (esp != null) maxOf(0, ESCALONES.indexOfFirst { it.metros == esp.metros && it.pausa == esp.pausa }) else 0
        if (esp != null && esp.reps >= ESCALONES[i].meta && i < ESCALONES.size - 1) i++

        // Test: cada 6 semanas en el lugar de la específica (y el primero, si no hay ninguno).
        val test = carreras.filter { it.tipo == TipoCarrera.TEST }.sortedByDescending { it.fecha }.firstOrNull()
        val diasTest = test?.let { jsRound((hoy - mediodia(it.fecha, zona)) / 86_400_000.0).toInt() }

        // Umbral: un paso por cada umbral hecho; la progresiva no avanza. Va la tercera de cada tres, o sea
        // cuando los dos últimos umbrales fueron con tramos.
        val umbrales = delTipo(carreras, TipoCarrera.UMBRAL)
        val paso = PASOS_UMBRAL[minOf(umbrales.count { !esProgresiva(it) }, PASOS_UMBRAL.size - 1)]
        val ultimaProgresiva = umbrales.indexOfFirst(::esProgresiva)
        val progresiva = (if (ultimaProgresiva == -1) umbrales.size else ultimaProgresiva) >= UMBRALES_POR_PROGRESIVA

        return ParametrosRotacion(minLarga, minFacil, ESCALONES[i], paso, diasTest == null || diasTest >= DIAS_TEST, diasTest, progresiva)
    }

    private fun ultimosTramos(carreras: List<Carrera>) = delTipo(carreras, TipoCarrera.ESPECIFICA).find { it.tramos != null }?.tramos

    /** La sesión de cada tipo con su progresión, a partir de lo registrado desde el inicio del programa. */
    fun propuestas(carreras: List<Carrera>, guardiaReciente: Boolean, hoy: Long, zona: TimeZone): Map<TipoRot, Propuesta> {
        val acortada = if (guardiaReciente) ", acortada por la guardia" else ""
        val p = parametros(carreras, guardiaReciente, hoy, zona)
        val minLarga = p.minLarga
        val minFacil = p.minFacil
        val paso = p.pasoUmbral
        val tocaTest = p.tocaTest
        val diasTest = p.diasTest
        val e = p.escalon
        val sig = ESCALONES.getOrNull(ESCALONES.indexOf(e) + 1)
        val esp = ultimosTramos(carreras)
        val larga = delTipo(carreras, TipoCarrera.LARGA).firstOrNull()

        val especifica = if (tocaTest) {
            val cuando = if (diasTest != null) "el último fue hace ${jsRound(diasTest / 7.0).toInt()} semanas" else "no hay ninguno registrado"
            Propuesta(
                TipoCarrera.TEST, "Test de 2.400 m", "siempre en el mismo lugar",
                "Toca el test en el lugar de la específica ($cuando). Rampa corta y 2.400 m a fondo.",
                "Cada 6 semanas, en el lugar de la específica.", "", 2.4, null,
            )
        } else {
            val ultima = if (esp != null) "La última: ${esp.reps} × ${esp.metros} m. " else ""
            val despues = if (sig != null) "Con ${e.meta} × ${e.metros} m completos pasa a ${sig.metros} m con ${mmss(sig.pausa)} de pausa."
            else "Último escalón: ${e.meta} × ${e.metros} m con ${mmss(e.pausa)} de pausa."
            Propuesta(
                TipoCarrera.ESPECIFICA, "Específica", "cinta, 1 %",
                "$RAMPA. Una pasada de 20 s a 10,3 km/h y 2 min a 6 km/h o menos. Después tramos de ${e.metros} m a $RITMO_OBJETIVO con ${mmss(e.pausa)} a 6 km/h o menos, hasta que uno cueste RPE 9 (ese cuenta) o no sostengas el ritmo, con tope de ${e.meta}. 3 min de vuelta a la calma$acortada.",
                ultima + despues,
                "${e.metros} m a 5:50/km, ${mmss(e.pausa)} de pausa",
                null, Tramos(e.metros, e.meta, e.pausa),
            )
        }

        val laUltima = if (larga != null) " (la última, ${km(larga.distancia)} km en ${minutos(larga)} min)" else ""
        val entreTramos = if ('×' in paso) ", con 2 min a 6 km/h o menos entre tramos" else ""
        return mapOf(
            TipoRot.LARGA to Propuesta(
                TipoCarrera.LARGA, "Larga", "aire libre",
                "$minLarga min @ RPE 6 por la prueba del habla (oraciones completas), con los primeros 5 min más lentos y caminando si hace falta$acortada. Registrá el pulso; no hay tope.",
                "+5 min cada vez hasta 60–75; el progreso es más distancia con el mismo tiempo y RPE$laUltima.",
                "", null, null,
            ),
            TipoRot.ESPECIFICA to especifica,
            TipoRot.FACIL to Propuesta(
                TipoCarrera.FACIL, "Fácil", "aire libre (o cinta)",
                "$minFacil min @ RPE 6, con los primeros 5 min más lentos, y 1–2 min caminando. Después 4–6 aceleraciones de unos 20 s (5–8 s para llegar, 10 s rápido y suelto, 3–5 s para soltar), con 60–90 s suaves entre una y otra$acortada.",
                "+5 min de trote cada dos vueltas. Las aceleraciones se cortan si el aductor avisa.",
                "", null, null,
            ),
            TipoRot.UMBRAL to if (p.progresiva) Propuesta(
                TipoCarrera.UMBRAL, "Progresiva", "cinta, 1 % (o afuera, por RPE)",
                "$minFacil min sin rampa ni pausas: los primeros 5 más lentos, el trote @ RPE 6 y los últimos 10 @ RPE 7 (oraciones cortas). Después, 3 min de vuelta a la calma (5 afuera)$acortada.",
                "Va la tercera de cada tres umbrales y no avanza la progresión: el próximo umbral es $paso.",
                "Progresiva: $minFacil min con los últimos 10 @ RPE 7", null, null,
            ) else Propuesta(
                TipoCarrera.UMBRAL, "Umbral", "cinta, 1 % (o afuera, por RPE)",
                "$RAMPA. $paso @ RPE 7 (oraciones cortas)$entreTramos. 3 min de vuelta a la calma. Afuera, 10 min de rampa y 5 de vuelta a la calma.",
                "Pasos: ${PASOS_UMBRAL.joinToString(", ")}. Cada tres umbrales, una progresiva.",
                "$paso @ RPE 7", null, null,
            ),
        )
    }
}
