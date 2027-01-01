package entreno.mcp

import entreno.nucleo.*
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlin.time.Instant

/** Lo que responde cada herramienta: Markdown, con todo lo derivado ya calculado por `:nucleo`. */
object Herramientas {
    /** De cuándo son los datos: va arriba de cada respuesta. */
    fun procedencia(r: Registro): String {
        val t = r.respaldo.exportado?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
        if (t == null) return "Datos del respaldo ${r.archivo} (sin fecha de exportación)."
        val dia = Calculos.diaLocal(t, r.zona)
        val dias = dia.daysUntil(r.hoy)
        val hace = when (dias) { 0 -> "hoy"; 1 -> "ayer"; else -> "hace $dias días" }
        return "Datos del respaldo exportado el $dia ($hace). Hoy es ${r.hoy}. Lo entrenado después no está."
    }

    private fun fecha(s: Sesion, r: Registro) = Calculos.fechaLocal(s.inicio, r.zona)
    private fun desdeSemanas(r: Registro, semanas: Int) = r.hoy.minus(DatePeriod(days = 7 * semanas)).toString()
    private fun pc(s: Sesion, r: Registro) = s.pesoCorporal ?: r.ajustes.pesoCorporal
    private fun e1(x: Double?) = x?.let { "${Formato.kg(jsRound(it))} kg" } ?: "—"

    fun resumen(r: Registro): String = buildString {
        appendLine("# Panorama")
        val p = r.programa
        if (p == null) appendLine("No hay un programa activo.")
        else {
            appendLine("Programa: ${p.nombre}.")
            if (p.fijos == true) {
                val c = Calendario.estado(p, r.sesiones, r.saltos, r.hoy, r.zona)
                appendLine("Esta semana: ${c.hechos} de ${c.total} hechos.")
                Calendario.semana(p, r.sesiones, r.hoy, r.zona)?.let { appendLine("Semana ${it.first} de ${p.semanas}, ciclo ${it.second}.") }
                val toca = c.tocan + c.quedaron
                if (toca.isNotEmpty()) appendLine("Pendiente: ${toca.joinToString { "${it.plantilla.nombre} (${it.fecha})" }}.")
                if (c.proximos.isNotEmpty()) appendLine("Próximo: ${c.proximos.joinToString { "${it.plantilla.nombre} (${it.fecha})" }}.")
            } else Sesiones.siguiente(p, r.sesiones, r.saltos)?.let { s ->
                val semana = s.semana?.let { " (semana $it de ${p.semanas}, ciclo ${s.ciclo})" } ?: ""
                appendLine("Toca: ${s.plantilla.nombre}$semana.")
            }
        }
        Estres.evaluar(r.respaldo.estres, r.respaldo.sesiones, r.hoy, r.zona).avisos.forEach { appendLine("Aviso: ${it.texto}") }

        // Semanas de lunes a domingo: las tres anteriores y la que está en curso.
        val semanas = (3 downTo 0).map { Calculos.semanaDe(r.ahora - it * 7 * 86_400_000L, r.zona) }
        appendLine("\n## Frecuencia (semanas desde el lunes; la última está en curso)")
        for (s in semanas) {
            val fuerza = r.sesiones.count { Calculos.semanaDe(it.inicio, r.zona) == s }
            val carreras = r.respaldo.carreras.count { lunesDe(it.fecha) == s }
            appendLine("- $s: $fuerza de fuerza, $carreras de cardio")
        }

        val volumen = semanas.map { Calculos.volumenSemanal(r.sesiones, r.ejercicios, it, r.zona) }
        val musculos = volumen.flatMap { it.keys }.distinct().sortedByDescending { m -> volumen.sumOf { it[m] ?: 0.0 } }
        if (musculos.isNotEmpty()) {
            appendLine("\n## Series por músculo (directas 1, indirectas 0,5)")
            appendLine("| Músculo | ${semanas.joinToString(" | ")} |")
            appendLine("|---|${"---|".repeat(semanas.size)}")
            for (m in musculos) appendLine("| $m | ${volumen.joinToString(" | ") { fmt(it[m] ?: 0.0) }} |")
        }

        appendLine("\n## Ejercicios con e1RM (entrenados en las últimas 12 semanas)")
        val corte = desdeSemanas(r, 12)
        val filas = r.ejercicios.values.mapNotNull { ej ->
            val puntos = Calculos.serieE1rm(ej, r.sesiones, r.ajustes.pesoCorporal)
            val ultimo = puntos.lastOrNull() ?: return@mapNotNull null
            if (Calculos.fechaLocal(ultimo.fecha, r.zona) < corte) return@mapNotNull null
            // Contra el mejor de antes de las últimas cuatro semanas, si hay.
            val antes = puntos.filter { ultimo.fecha - it.fecha >= 28 * 86_400_000L }.maxOfOrNull { it.e1rm }
            val senales = Calculos.senalesFatiga(ej, r.sesiones, r.ajustes.pesoCorporal)
            ej to "- ${ej.nombre}: último ${e1(ultimo.e1rm)} (${Calculos.fechaLocal(ultimo.fecha, r.zona)}), " +
                "mejor ${e1(puntos.maxOf { it.e1rm })}" + (antes?.let { ", mejor de hace 4 semanas o más ${e1(it)}" } ?: "") +
                (if (senales.isEmpty()) "" else ". Señales: ${senales.joinToString("; ")}")
        }.sortedWith(compareBy({ it.first.nivel }, { it.first.nombre }))
        if (filas.isEmpty()) appendLine("Ninguno todavía.") else filas.forEach { appendLine(it.second) }

        if (p != null) appendLine("\n" + ParaIA.bloquePrograma(p, r.ejercicios))
    }

    private fun lunesDe(iso: String) = Calendario.lunes(LocalDate.parse(iso)).toString()

    /** El registro del período, en el mismo formato que «Copiar para IA»: fuerza, guardias y chequeos en orden. */
    fun sesiones(r: Registro, desde: String?, hasta: String?): String {
        val d = desde ?: desdeSemanas(r, 3)
        val h = hasta ?: r.hoy.toString()
        return ParaIA.exportarMarkdown(
            ParaIA.Datos(
                sesiones = r.sesiones.filter { fecha(it, r) <= h },
                ejercicios = r.ejercicios,
                carreras = emptyList(),
                estres = r.respaldo.estres.filter { it.fecha <= h },
                chequeos = r.respaldo.chequeos.filter { it.fecha <= h },
                programa = null,
                pesoCorporal = r.ajustes.pesoCorporal,
                desde = d,
                hoy = LocalDate.parse(h),
                zona = r.zona,
            ),
        )
    }

    private fun vecesDe(r: Registro, ej: Ejercicio) = Calculos.apariciones(ej.id, r.sesiones)

    private fun lista(r: Registro): String = buildString {
        appendLine("## Ejercicios registrados")
        r.ejercicios.values.map { it to vecesDe(r, it) }.filter { it.second.isNotEmpty() }
            .sortedByDescending { it.second.first().sesion.inicio }
            .forEach { (ej, v) -> appendLine("- ${ej.nombre}: ${v.size} veces, la última el ${fecha(v.first().sesion, r)}") }
    }

    fun ejercicio(r: Registro, nombre: String?, ultimas: Int): String {
        if (nombre.isNullOrBlank()) return lista(r)
        val buscado = Catalogo.llano(nombre)
        val exactos = r.ejercicios.values.filter { Catalogo.llano(it.nombre) == buscado }
        val parecidos = exactos.ifEmpty { r.ejercicios.values.filter { buscado in Catalogo.llano(it.nombre) } }
        if (parecidos.isEmpty()) return "No hay ningún ejercicio que se llame «$nombre».\n\n${lista(r)}"
        // La familia entera: las variantes tienen e1RM propio pero se leen juntas.
        val familia = parecidos.map { Variantes.raiz(it, r.ejercicios) }.distinct()
            .flatMap { Variantes.familia(it, r.ejercicios.values) }.distinct()
        val conHistoria = (familia + parecidos).distinct().filter { vecesDe(r, it).isNotEmpty() }
        if (conHistoria.isEmpty()) return "«$nombre» está en la app pero todavía no tiene series registradas."

        return conHistoria.joinToString("\n\n") { ej -> historia(r, ej, ultimas) }
    }

    private fun historia(r: Registro, ej: Ejercicio, ultimas: Int): String = buildString {
        val veces = vecesDe(r, ej)
        val bw = r.ajustes.pesoCorporal
        appendLine("## ${ej.nombre}")
        appendLine("Registrado ${veces.size} veces, desde el ${fecha(veces.last().sesion, r)}." + (ej.e1rmRef?.let { " e1RM de referencia fijado a mano: ${Formato.kg(it)} kg." } ?: ""))
        if (ej.corporal) appendLine("Peso corporal: las cargas son el lastre, y el e1RM incluye el cuerpo.")

        val puntos = Calculos.serieE1rm(ej, r.sesiones, bw)
        if (puntos.isNotEmpty()) {
            val mejor = puntos.maxBy { it.e1rm }
            appendLine("Mejor e1RM: ${e1(mejor.e1rm)} el ${Calculos.fechaLocal(mejor.fecha, r.zona)}.")
            appendLine("e1RM por sesión: " + puntos.joinToString(", ") { "${Calculos.fechaLocal(it.fecha, r.zona)} ${Formato.kg(jsRound(it.e1rm))}" })
        }
        val d = Calculos.desvios(ej, r.sesiones, bw)
        for ((rol, x) in listOf("Top" to d.top, "Back-offs" to d.backoff)) {
            val partes = listOfNotNull(
                x.rpe?.let { "RPE ${Formato.signo(it)} sobre lo pedido" },
                x.reps?.let { "reps ${Formato.signo(it)} sobre el centro del rango" },
                x.contraTabla?.let { "RPE ${Formato.signo(it)} contra la tabla" },
            )
            if (partes.isNotEmpty()) appendLine("$rol, promedio de las últimas 6 veces (${x.n} series): ${partes.joinToString(", ")}.")
        }
        Calculos.senalesFatiga(ej, r.sesiones, bw).forEach { appendLine("Señal de fatiga: $it.") }

        appendLine("\n### Últimas ${minOf(ultimas, veces.size)} veces (pedido y hecho)")
        for ((sesion, item) in veces.take(ultimas)) {
            val series = item.series.joinToString("; ") { s ->
                val hecho = s.hecho?.let { Formato.hecha(it, ej.corporal, s.sostenida) } ?: if (s.saltada == true) "saltada" else "sin registrar"
                "pedido ${Formato.objetivo(s.objetivo, ej.corporal).replace(" → ", " con ")}, hecho $hecho"
            }
            appendLine("- ${fecha(sesion, r)} · ${sesion.nombre} · ${e1(Calculos.mejorE1rm(item, ej, pc(sesion, r)))}: $series" + if (sesion.nota.isNotEmpty()) " · nota: ${sesion.nota}" else "")
        }
    }

    fun cardio(r: Registro, desde: String?): String = buildString {
        val carreras = r.respaldo.carreras.sortedBy { it.fecha }
        appendLine("# Cardio")
        if (carreras.isEmpty()) {
            appendLine("No hay salidas registradas.")
            return@buildString
        }
        val d = Estres.evaluar(r.respaldo.estres, r.respaldo.sesiones, r.hoy, r.zona)
        val agujetas = Chequeos.avisos(r.respaldo.chequeos, r.ahora, r.zona).sinCalidad
        val rot = PlanCarrera.estadoRotacion(carreras, r.saltosCarrera, PlanCarrera.Opciones(d.sinCalidad, agujetas, d.noSeEntrena), r.ahora, r.zona)
        val propuestas = PlanCarrera.propuestas(carreras, d.semanaConGuardia, r.ahora, r.zona)
        appendLine("\n## Rotación de running")
        appendLine("Orden que sigue: ${rot.cola.joinToString { it.name.lowercase() }}. Salidas esta semana: ${rot.enLaSemana}.")
        rot.bloqueo?.let { appendLine("Las exigentes no van hoy: $it.") }
        rot.sugerida?.let { propuestas[it] }?.let { appendLine("Hoy convendría: ${it.nombre} (${it.donde}). ${it.contenido} ${it.progresion}") }

        r.meta?.let { m ->
            val e = ProgresoCardio.meta(m, carreras, r.hoy)
            appendLine("\n## Meta: ${m.nombre}, ${m.fecha} (faltan ${e.dias} días)")
            appendLine("Objetivo ${m.metros} m en ${e.objetivo}. ${e.ultimo?.let { "Último test: $it. " } ?: ""}${e.falta ?: ""}")
        }
        fun puntos(titulo: String, l: List<ProgresoCardio.Punto>, valor: (Double) -> String) {
            if (l.isEmpty()) return
            appendLine("\n## $titulo")
            l.forEach { appendLine("- ${it.fecha}: ${valor(it.valor)} · ${it.detalle}") }
        }
        puntos("Tests de 2.400 m", ProgresoCardio.tests(carreras)) { Formato.reloj(it) }
        puntos("Metros a ritmo en la específica", ProgresoCardio.especifica(carreras)) { "${fmt(it)} m" }
        ProgresoCardio.larga(carreras)?.let { (min, l) -> puntos("Larga, llevada a $min min", l) { "${fmt(it)} m" } }

        val corte = desde ?: desdeSemanas(r, 8)
        val salidas = carreras.filter { it.fecha >= corte }
        appendLine("\n# Salidas desde el $corte")
        if (salidas.isEmpty()) appendLine("Ninguna.")
        salidas.forEach { appendLine("\n" + ParaIA.bloqueCarrera(it)) }
    }

    /** Qué rodeó a cada entrenamiento, una línea por día: para cruzar caídas con guardias, sueño o agujetas. */
    fun contexto(r: Registro, desde: String?): String = buildString {
        val corte = desde ?: desdeSemanas(r, 8)
        val lineas = mutableListOf<Pair<String, String>>()
        for (s in r.sesiones) {
            val f = fecha(s, r)
            val hechas = s.items.flatMap { it.series }.mapNotNull { it.hecho }
            val rpe = hechas.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.let { ", RPE medio ${fmt(jsRound(it.average() * 10) / 10)}" } ?: ""
            lineas += f to "fuerza · ${s.nombre}: ${hechas.size} series$rpe" + if (s.nota.isNotEmpty()) " · nota: ${s.nota}" else ""
        }
        for (c in r.respaldo.carreras) lineas += c.fecha to "cardio · ${c.tipo.name.lowercase()}: ${Formato.reloj(c.tiempo)}" + (c.rpe?.let { ", RPE ${fmt(it)}" } ?: "")
        for (e in r.respaldo.estres) lineas += e.fecha to "estrés · ${fmt(e.horas)} h" + (e.sueno?.let { ", ${fmt(it)} h de sueño" } ?: "") + if (e.nota.isNotEmpty()) " · ${e.nota}" else ""
        for (c in r.respaldo.chequeos) {
            if (c.descartado == true) continue
            val partes = listOfNotNull(
                c.recuperacion?.let { "recuperación ${fmt(it)}/10" },
                c.agujetas?.let { "agujetas ${fmt(it)}/10" },
                c.zonas.takeIf { it.isNotEmpty() }?.joinToString(),
                c.nota.takeIf { it.isNotEmpty() },
            )
            if (partes.isNotEmpty()) lineas += c.fecha to "amaneció · ${partes.joinToString(", ")}"
        }
        appendLine("# Contexto desde el $corte")
        val enRango = lineas.filter { it.first >= corte }.sortedBy { it.first }
        if (enRango.isEmpty()) appendLine("Nada registrado.")
        enRango.forEach { appendLine("- ${it.first} · ${it.second}") }
    }
}
