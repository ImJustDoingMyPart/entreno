package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Registro en Markdown para pegarle a una IA (port de `src/lib/paraIA.ts`): una línea por serie que se
 * entiende sola, cada número con su unidad, lo pedido y lo hecho juntos, y la prescripción en palabras.
 */
object ParaIA {
    data class Datos(
        val sesiones: List<Sesion>,
        /** En el orden de la base: así salen las referencias al final. */
        val ejercicios: Map<String, Ejercicio>,
        val carreras: List<Carrera>,
        val estres: List<DiaEstres>,
        val chequeos: List<Chequeo>,
        val programa: Programa?,
        val pesoCorporal: Double,
        /** 'aaaa-mm-dd' inclusive; null = todo el historial. */
        val desde: String?,
        val hoy: LocalDate,
        val zona: TimeZone,
    )

    private val CONVENCIONES = """
## Convenciones
- Pesos en kg. Las fechas van en formato año-mes-día.
- RPE (esfuerzo percibido, escala 1–10): 10 = máximo esfuerzo manteniendo la técnica, no fallo absoluto. 9 = quedaba 1 repetición, 8 = quedaban 2, etc.
- Cada ejercicio tiene un nivel. Básico: levantamiento principal con barra, se registra peso, reps y RPE de cada serie. Secundario: variante o ejercicio con barra menos pesado, el RPE es opcional. Accesorio: a veces solo se registran las reps.
- "Top" es la serie principal del ejercicio en esa sesión; las "back-off" son las series que vienen después, más livianas, con la carga calculada a partir del top.
- "Pedido" es lo que prescribía el programa para esa serie y "hecho" lo que efectivamente se levantó. La diferencia entre ambos es información, no un error de registro.
- Ejercicios con peso corporal (dominadas, fondos): el peso registrado es el lastre agregado (negativo si es asistido). El e1RM de esos ejercicios se calcula sobre peso corporal + lastre.
- e1RM = 1RM estimado. Lo calcula la app con la tabla RPE de RTS (Tuchscherer) a partir de peso, reps y RPE; no es un dato medido. Más allá de 12 reps la tabla se extrapola y el valor se marca como estimado.
- Las series de calentamiento no se registran.
- "No registrada" = la serie estaba prescrita pero no se cargó (puede haberse hecho o no). "Saltada" = se decidió no hacerla.
""".trim('\n')

    private val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

    private fun nivel(n: Nivel) = when (n) {
        Nivel.BASICO -> "básico"
        Nivel.SECUNDARIO -> "secundario"
        Nivel.ACCESORIO -> "accesorio"
    }

    private fun tipoCarrera(t: TipoCarrera) = when (t) {
        TipoCarrera.LARGA -> "larga"
        TipoCarrera.ESPECIFICA -> "específica de 2.400 m"
        TipoCarrera.FACIL -> "fácil"
        TipoCarrera.UMBRAL -> "umbral"
        TipoCarrera.TEST -> "test de 2.400 m"
        TipoCarrera.CALIDAD -> "calidad"
        TipoCarrera.LIBRE -> "libre"
    }

    private fun diaDe(iso: String) = DIAS[LocalDate.parse(iso).dayOfWeek.isoDayNumber % 7]
    private fun plural(n: Int, uno: String, varios: String) = "$n ${if (n == 1) uno else varios}"
    private fun textoRango(r: Rango) = if (r.min == r.max) fmt(r.min) else "${fmt(r.min)} a ${fmt(r.max)}"
    private fun reps(r: Rango, alMenos: Boolean, unidad: String) = "${textoRango(r)}${if (alMenos) " o más" else ""} $unidad"
    private fun minutos(seg: Int) = jsNum(seg / 60.0)

    /** El sentido de una carga prescrita, en palabras. */
    private fun cargaEnPalabras(c: Carga, corporal: Boolean): String = when (c) {
        is Carga.Kg -> if (corporal) "con ${fmt(c.valor)} kg de lastre" else "con ${fmt(c.valor)} kg"
        is Carga.Rel -> "con un peso ${fmt(abs(c.valor))} % ${if (c.valor < 0) "menor" else "mayor"} que el del top de ese día"
        is Carga.Pct ->
            if (c.base == Carga.Base.REF) "al ${fmt(c.valor)} % del e1RM de referencia del ejercicio"
            else "al ${fmt(c.valor)} % del e1RM calculado con el top de ese día"
    }

    private fun grupoEnPalabras(g: Grupo, papel: String, corporal: Boolean): String {
        val tiempo = g.tiempo ?: 0
        val cuantas = when {
            tiempo != 0 -> "tantas reps como se pueda en ${minutos(tiempo)} min, con las pausas que hagan falta (AMRAP; el total va como una sola serie)"
            g.reps != null -> reps(g.reps, g.alMenos, if (g.segundos == true) "segundos sosteniendo la posición" else "reps")
            else -> "tantas reps como se pueda (AMRAP)"
        }
        val partes = mutableListOf("${if (papel.isNotEmpty()) "$papel: " else ""}${plural(g.series, "serie", "series")} de $cuantas")
        if (g.rpe != null) partes += "a RPE ${textoRango(g.rpe)}"
        if (g.carga != null) partes += cargaEnPalabras(g.carga, corporal)
        when (val x = g.extra) {
            is Extra.Myo -> partes += "seguida de ${x.series} miniseries de ${x.reps} reps con el mismo peso (myo-reps)"
            is Extra.Drop -> partes += "seguida de ${x.veces} bajadas de ${fmt(x.pct)} % del peso cada una, al fallo técnico (dropset)"
            is Extra.Cluster -> partes += "con pausas de ${x.pausa} s dentro de la serie (cluster)"
            is Extra.Fatiga -> partes += "seguida de series con ${fmt(x.pct)} % menos de carga hasta que el e1RM caiga ${fmt(x.pct)} % (máximo ${x.max})"
            null -> {}
        }
        return partes.joinToString(" ")
    }

    private fun papel(p: Prescripcion, i: Int) = Notacion.rol(p, i).let { if (it == Rol.SERIES) "" else it.texto }

    private fun prescripcionEnPalabras(texto: String, corporal: Boolean): String {
        val p = (Notacion.interpretar(texto) as? Resultado.Ok)?.valor ?: return "`$texto`"
        val grupos = p.grupos.mapIndexed { i, g -> grupoEnPalabras(g, papel(p, i), corporal) }
        val nota = if (p.nota != null) "; nota: ${p.nota}" else ""
        return "`$texto` (${grupos.joinToString("; ")}$nota)"
    }

    private fun pesoEnPalabras(peso: Double?, corporal: Boolean, pc: Double): String? {
        val sinLastre = "sin lastre (peso corporal ${Formato.kg(pc)} kg)"
        if (peso == null) return if (corporal) sinLastre else null
        if (!corporal) return "${Formato.kg(peso)} kg"
        if (peso == 0.0) return sinLastre
        return "lastre ${if (peso > 0) "+" else "−"}${Formato.kg(abs(peso))} kg (total ${Formato.kg(pc + peso)} kg con el peso corporal)"
    }

    private fun pedido(o: Objetivo, corporal: Boolean, pc: Double): String {
        val tiempo = o.tiempo ?: 0
        val partes = mutableListOf(
            when {
                tiempo != 0 -> "AMRAP de ${minutos(tiempo)} min"
                o.reps != null -> reps(o.reps, o.alMenos, if (o.segundos == true) "segundos" else "reps")
                else -> "AMRAP"
            },
        )
        if (o.rpe != null) partes += "RPE ${textoRango(o.rpe)}"
        if (o.peso != null) pesoEnPalabras(o.peso, corporal, pc)?.let { partes += it }
        return partes.joinToString(", ")
    }

    private fun e1rmDelDia(item: ItemSesion, ej: Ejercicio, pc: Double) =
        item.series.filter { it.grupo == 0 }.fold(0.0) { m, s -> max(m, Calculos.e1rmDeSerie(s, ej, pc) ?: 0.0) }

    private fun lineaSerie(s: SerieRegistro, n: Int, papel: String, ej: Ejercicio, pc: Double, e1Dia: Double): String {
        val etiqueta = when (s.tipo) {
            TipoSerie.MYO -> "miniserie de myo-reps"
            TipoSerie.DROP -> "bajada de dropset"
            TipoSerie.FATIGA -> "por fatiga"
            null -> papel
        }
        val cabeza = "- Serie $n${if (etiqueta.isNotEmpty()) " · $etiqueta" else ""} · pedido: ${pedido(s.objetivo, ej.corporal, pc)}"
        val h = s.hecho ?: return "$cabeza · hecho: ${if (s.saltada == true) "saltada" else "no registrada"}"

        val partes = listOfNotNull(pesoEnPalabras(h.peso, ej.corporal, pc), "${h.reps} ${if (s.sostenida) "segundos" else "reps"}", if (h.rpe != null) "RPE ${fmt(h.rpe)}" else "sin RPE")
        var linea = "$cabeza · hecho: ${partes.joinToString(", ")}"

        val e1 = Calculos.e1rmDeSerie(s, ej, pc)
        if (e1 != null) linea += " · e1RM calculado ${Formato.kg(jsRound(e1))} kg${if (Rpe.enTabla(h.reps, h.rpe!!)) "" else " (estimado, fuera de tabla)"}"
        // En las back-offs, el RPE que la tabla predice con el e1RM del top del día.
        val total = Calculos.totalHecho(s, ej, pc)
        if (s.grupo > 0 && s.tipo == null && e1Dia > 0 && total != null && total != 0.0 && !s.sostenida && h.rpe != null)
            linea += " · RPE que predice la tabla para esta carga: ${fmt(Rpe.rpeEsperado(total, h.reps, e1Dia))}"
        return linea
    }

    private fun bloqueEjercicio(item: ItemSesion, anterior: ItemSesion?, ejercicios: Map<String, Ejercicio>, pc: Double): List<String> {
        val ej = ejercicios[item.ejercicioId] ?: return listOf("### Ejercicio desconocido (${item.ejercicioId})")
        val datos = mutableListOf(nivel(ej.nivel))
        ej.padreId?.let { ejercicios[it] }?.let { datos += "variante de ${it.nombre}" }
        if (ej.variantes.isNotEmpty()) datos += "modificadores: ${ej.variantes.joinToString(", ")}"
        if (ej.corporal) datos += "con peso corporal"
        if (item.superserie && anterior != null) datos += "en superserie con ${ejercicios[anterior.ejercicioId]?.nombre ?: "el anterior"}"

        val p = (Notacion.interpretar(item.prescripcion) as? Resultado.Ok)?.valor
        val e1Dia = e1rmDelDia(item, ej, pc)
        val delTop = item.series.find { it.grupo == 0 }?.ejercicioId

        val lineas = mutableListOf("### ${ej.nombre} (${datos.joinToString(" · ")})", "Prescripción: ${prescripcionEnPalabras(item.prescripcion, ej.corporal)}")
        item.series.forEachIndexed { i, s ->
            val papel = if (p != null) papel(p, min(s.grupo, p.grupos.size - 1)) else ""
            // El e1RM del top no predice nada de otra combinación.
            val linea = lineaSerie(s, i + 1, papel, ej, pc, if (s.ejercicioId == delTop) e1Dia else 0.0)
            lineas += s.ejercicioId?.let { id -> "$linea · como ${ejercicios[id]?.nombre ?: "otra variante"}" } ?: linea
        }
        return lineas
    }

    private fun bloqueSesion(s: Sesion, datos: Datos): String {
        val iso = Calculos.fechaLocal(s.inicio, datos.zona)
        val pc = s.pesoCorporal ?: datos.pesoCorporal
        val lineas = mutableListOf("## $iso (${diaDe(iso)}) · fuerza · ${s.nombre} · peso corporal ${Formato.kg(pc)} kg")
        if (s.fin != null && s.fin != 0L) lineas += "Duración: ${Formato.reloj((s.fin - s.inicio) / 1000.0)}."
        s.items.forEachIndexed { i, item ->
            lineas += ""
            lineas += bloqueEjercicio(item, s.items.getOrNull(i - 1), datos.ejercicios, pc)
        }
        if (s.nota.isNotEmpty()) lineas += listOf("", "Nota de la sesión: ${s.nota}")
        return lineas.joinToString("\n")
    }

    private fun bloqueCarrera(c: Carrera): String {
        val lineas = mutableListOf("## ${c.fecha} (${diaDe(c.fecha)}) · carrera · ${tipoCarrera(c.tipo)}")
        val partes = mutableListOf(
            "distancia ${fmt(jsRound(c.distancia / 10) / 100)} km",
            "tiempo ${Formato.reloj(c.tiempo)}",
            "ritmo medio ${Formato.ritmo(c.distancia, c.tiempo)}",
        )
        if (c.fc != null) partes += listOf("pulso medio ${jsNum(c.fc.media)} lpm", "pulso máximo ${jsNum(c.fc.max)} lpm")
        if (c.rpe != null) partes += "RPE de la sesión ${fmt(c.rpe)}"
        lineas += "- ${partes.joinToString(" · ")}"
        if (c.tramos != null) lineas += "- Tramos a ritmo objetivo: ${c.tramos.reps} × ${c.tramos.metros} m con ${c.tramos.pausa} s de pausa"
        if (c.intervalos.isNotEmpty()) lineas += "- Intervalos: ${c.intervalos}"
        c.vueltas?.forEachIndexed { i, v ->
            val pulso = if (v.fc != null && v.fc != 0.0) ", pulso medio ${jsNum(v.fc)} lpm" else ""
            lineas += "- Vuelta ${i + 1}: ${fmt(jsRound(v.distancia))} m en ${Formato.reloj(v.tiempo)} (${Formato.ritmo(v.distancia, v.tiempo)})$pulso"
        }
        if (c.nota.isNotEmpty()) lineas += "- Nota: ${c.nota}"
        return lineas.joinToString("\n")
    }

    private fun conNota(nota: String) = if (nota.isNotEmpty()) "\n- Nota: $nota" else ""

    private fun bloqueEstres(d: DiaEstres): String {
        val partes = mutableListOf("${fmt(d.horas)} h de estrés sostenido (guardia o jornada larga)")
        if (d.sueno != null) partes += "${fmt(d.sueno)} h de sueño"
        return "## ${d.fecha} (${diaDe(d.fecha)}) · día estresante\n- ${partes.joinToString(" · ")}${conNota(d.nota)}"
    }

    private fun bloqueChequeo(c: Chequeo): String {
        val partes = mutableListOf<String>()
        if (c.recuperacion != null) partes += "recuperación ${fmt(c.recuperacion)}/10 (0 destruido, 10 como nuevo)"
        if (c.agujetas != null) partes += "agujetas ${fmt(c.agujetas)}/10"
        if (c.zonas.isNotEmpty()) partes += "zonas con agujetas: ${c.zonas.joinToString(", ")}"
        return "## ${c.fecha} (${diaDe(c.fecha)}) · cómo amaneció al día siguiente de entrenar\n- ${partes.joinToString(" · ")}${conNota(c.nota)}"
    }

    private fun bloquePrograma(prog: Programa, ejercicios: Map<String, Ejercicio>): String {
        val lineas = mutableListOf(
            "# Programa vigente: ${prog.nombre}",
            if (prog.fijos == true) "Días fijos de la semana: ${prog.plantillas.joinToString("; ") { "${it.nombre}, ${Calendario.enPalabras(it.dias) ?: "sin día"}" }}."
            else "Rotación por secuencia, no por calendario: se hace el día que sigue (Día 1 → 2 → 3 → 1…) cuando se puede entrenar.",
        )
        val semanas = prog.semanas
        if (semanas != null) lineas += "Ciclo de $semanas semanas: ${if (prog.fijos == true) "cada semana con entrenamiento cuenta como una" else "cada vuelta completa a la rotación es una semana"}, y después de la última se vuelve a la primera."
        for (pl in prog.plantillas) {
            lineas += listOf("", "## ${pl.nombre}")
            pl.slots.forEachIndexed { i, slot ->
                val ej = ejercicios[slot.ejercicioId]
                val ss = if (slot.superserie && i > 0) " (en superserie con ${ejercicios[pl.slots[i - 1].ejercicioId]?.nombre ?: "el anterior"})" else ""
                lineas += "- ${ej?.nombre ?: "?"} (${ej?.let { nivel(it.nivel) } ?: "?"})$ss: ${if (semanas != null && slot.semanas != null) "" else prescripcionEnPalabras(slot.prescripcion, ej?.corporal == true)}".trimEnd()
                if (semanas != null && slot.semanas != null) for (n in 1..semanas) {
                    val linea = Periodizacion.de(slot, n)
                    lineas += "  - Semana $n: ${if (linea.isBlank()) "no se hace" else prescripcionEnPalabras(linea, ej?.corporal == true)}"
                }
            }
        }
        val refs = ejercicios.values.filter { it.archivado != true && it.e1rmRef != null }
        if (refs.isNotEmpty()) {
            lineas += listOf("", "## e1RM de referencia fijados a mano")
            for (e in refs) lineas += "- ${e.nombre}: ${Formato.kg(e.e1rmRef)} kg${if (e.corporal) " (peso corporal + lastre)" else ""}"
        }
        return lineas.joinToString("\n")
    }

    private class Evento(val fecha: String, val orden: Long, val texto: String)

    fun exportarMarkdown(datos: Datos): String {
        val desde = datos.desde?.takeIf { it.isNotEmpty() }
        fun enRango(iso: String) = datos.desde == null || iso >= datos.desde
        val hoy = datos.hoy.toString()

        // Todo lo que pasó, en un solo orden cronológico: así se ve qué vino antes de qué.
        val eventos = mutableListOf<Evento>()
        for (s in datos.sesiones) {
            val iso = Calculos.fechaLocal(s.inicio, datos.zona)
            if (s.fin != null && enRango(iso)) eventos += Evento(iso, s.inicio, bloqueSesion(s, datos))
        }
        for (c in datos.carreras) if (enRango(c.fecha)) eventos += Evento(c.fecha, 1, bloqueCarrera(c))
        for (d in datos.estres) if (enRango(d.fecha)) eventos += Evento(d.fecha, 0, bloqueEstres(d))
        for (c in datos.chequeos)
            if (c.descartado != true && enRango(c.fecha) && (c.recuperacion != null || c.agujetas != null || c.nota.isNotEmpty()))
                eventos += Evento(c.fecha, 0, bloqueChequeo(c))
        eventos.sortWith(compareBy<Evento> { it.fecha }.thenBy { it.orden })

        val titulo = if (desde != null) "del $desde al $hoy" else "completo, exportado el $hoy"
        val partes = mutableListOf("# Registro de entrenamiento $titulo", CONVENCIONES)
        partes += if (eventos.isNotEmpty()) eventos.joinToString("\n\n") { it.texto } else "_No hay nada registrado en este período._"
        if (datos.programa != null) partes += bloquePrograma(datos.programa, datos.ejercicios)
        return partes.joinToString("\n\n") + "\n"
    }
}
