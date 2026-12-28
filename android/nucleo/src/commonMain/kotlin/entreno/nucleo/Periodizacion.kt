package entreno.nucleo

import kotlin.math.max
import kotlin.math.min

/**
 * Las semanas de un programa. Los días y los ejercicios se escriben una vez y lo que cambia de una semana a
 * otra es la prescripción de cada slot. La semana es una vuelta a la rotación, no una del calendario, y al
 * terminar la última empieza otro ciclo. Solo de la app: la PWA guarda estos campos sin usarlos.
 */
object Periodizacion {
    const val MAX_SEMANAS = 16

    /** La prescripción del slot en una semana (desde 1). Vacía: esa semana no se hace. */
    fun de(s: Slot, semana: Int?): String =
        if (semana == null) s.prescripcion else s.semanas?.let { it.getOrNull(semana - 1) ?: it.lastOrNull() } ?: s.prescripcion

    private fun conSemanas(s: Slot, l: List<String>) = s.copy(prescripcion = l.firstOrNull { it.isNotBlank() } ?: s.prescripcion, semanas = l)

    /** Escribe la prescripción de una semana sin tocar las otras. */
    fun escribir(s: Slot, semana: Int?, total: Int?, v: String): Slot {
        if (semana == null || total == null) return s.copy(prescripcion = v, semanas = s.semanas?.let { listOf(v) + it.drop(1) })
        val largo = max(total, s.semanas?.size ?: 0)
        return conSemanas(s, List(largo) { i -> if (i == semana - 1) v else de(s, i + 1) })
    }

    /** Cambia la prescripción de todas las semanas en que se hace. */
    fun enTodas(s: Slot, f: (String) -> String): Slot =
        s.copy(prescripcion = f(s.prescripcion), semanas = s.semanas?.map { if (it.isBlank()) it else f(it) })

    fun aplicar(s: Slot, semanas: List<String>): Slot = conSemanas(s, semanas)

    /** El día como toca esa semana: con sus prescripciones y sin lo que no se hace. */
    fun enSemana(p: Plantilla, semana: Int?): Plantilla {
        if (semana == null) return p
        val puesta = p.copy(slots = p.slots.map { it.copy(prescripcion = de(it, semana)) })
        return Sesiones.sinSlots(puesta) { it.prescripcion.isBlank() }
    }

    /** Cuánto cambia cada semana respecto de la anterior. Se combinan: más series y más peso, por ejemplo. */
    data class Avance(
        val series: Int = 0,
        /** Repeticiones, o segundos si la serie se sostiene. */
        val reps: Int = 0,
        val rpe: Double = 0.0,
        /** En la unidad de la carga escrita: kilos o puntos de porcentaje. */
        val carga: Double = 0.0,
        /** La última semana baja series, esfuerzo y carga. */
        val descarga: Boolean = false,
    )

    private fun Rango.mas(n: Double, tope: Double = Double.MAX_VALUE) = Rango(min(tope, max(1.0, min + n)), min(tope, max(1.0, max + n)))

    private fun conCarga(c: Carga?, f: (Double) -> Double): Carga? = when (c) {
        is Carga.Kg -> c.copy(valor = f(c.valor))
        is Carga.Pct -> c.copy(valor = f(c.valor))
        else -> c
    }

    /** Las semanas que salen de la primera. Las series se suman al último grupo: con un top, a las back-off. */
    fun generar(primera: String, semanas: Int, a: Avance, incremento: Double): List<String> {
        val p = (Notacion.interpretar(primera) as? Resultado.Ok)?.valor ?: return List(semanas) { primera }
        return List(semanas) { i ->
            val baja = a.descarga && semanas > 1 && i == semanas - 1
            if (i == 0) return@List primera
            Escritura.escribir(p.copy(grupos = p.grupos.mapIndexed { gi, g ->
                if (baja) g.copy(
                    series = (g.series + 1) / 2,
                    rpe = g.rpe?.mas(-2.0)?.let { Rango(max(5.0, it.min), max(5.0, it.max)) },
                    carga = when (val c = g.carga) {
                        is Carga.Kg -> c.copy(valor = Cargas.redondear(c.valor * 0.9, incremento))
                        is Carga.Pct -> c.copy(valor = jsRound(c.valor * 0.9))
                        else -> c
                    },
                    extra = null,
                ) else g.copy(
                    series = if (gi == p.grupos.lastIndex && g.tiempo == null) max(1, g.series + a.series * i) else g.series,
                    reps = g.reps?.mas(a.reps.toDouble() * i),
                    rpe = g.rpe?.mas(a.rpe * i, 10.0),
                    carga = conCarga(g.carga) { max(0.0, it + a.carga * i) },
                )
            }))
        }
    }

    private fun normal(linea: String) = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor?.let(Escritura::escribir) ?: linea

    private fun carga(p: Prescripcion): Double? = p.grupos.firstNotNullOfOrNull { g -> (g.carga as? Carga.Kg)?.valor ?: (g.carga as? Carga.Pct)?.valor }

    /** El avance que da estas semanas, para mostrarlo sin guardarlo aparte. Todo en cero: son iguales. Null: escritas a mano. */
    fun leer(semanas: List<String>, incremento: Double): Avance? {
        val a = (semanas.firstOrNull()?.let(Notacion::interpretar) as? Resultado.Ok)?.valor ?: return null
        val b = (semanas.getOrNull(1) ?: return Avance()).let { (Notacion.interpretar(it) as? Resultado.Ok)?.valor } ?: return null
        val paso = Avance(
            series = b.grupos.last().series - a.grupos.last().series,
            reps = a.grupos.zip(b.grupos).firstNotNullOfOrNull { (x, y) -> x.reps?.let { r -> y.reps?.let { (it.max - r.max).toInt() } } } ?: 0,
            rpe = a.grupos.zip(b.grupos).firstNotNullOfOrNull { (x, y) -> x.rpe?.let { r -> y.rpe?.let { it.min - r.min } } } ?: 0.0,
            carga = (carga(b) ?: 0.0) - (carga(a) ?: 0.0),
        )
        val escritas = semanas.map(::normal)
        return listOf(paso, paso.copy(descarga = true), Avance(descarga = true)).firstOrNull { generar(semanas[0], semanas.size, it, incremento).map(::normal) == escritas }
    }

    /** "+1 serie y +2,5 kg por semana, y descarga en la última". `linea` dice si son segundos o porcentajes. */
    fun resumen(a: Avance, linea: String): String {
        val gs = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor?.grupos.orEmpty()
        fun mas(n: Double, unidad: String) = if (n == 0.0) null else (if (n > 0) "+" else "−") + fmt(kotlin.math.abs(n)) + "\u00a0" + unidad
        fun una(n: Int, si: String, no: String) = if (kotlin.math.abs(n) == 1) si else no
        val partes = listOfNotNull(
            mas(a.carga, if (gs.any { it.carga is Carga.Pct }) "%" else "kg"),
            mas(a.series.toDouble(), una(a.series, "serie", "series")),
            mas(a.reps.toDouble(), if (gs.any { it.segundos == true }) "segundos" else una(a.reps, "repetición", "repeticiones")),
            mas(a.rpe, "de RPE"),
        )
        val sube = if (partes.isEmpty()) null else (if (partes.size == 1) partes[0] else partes.dropLast(1).joinToString(", ") + " y " + partes.last()) + " por semana"
        return listOfNotNull(sube, "descarga en la última".takeIf { a.descarga }).joinToString(", ").replaceFirstChar(Char::uppercase)
    }

    /** Lo que progresa de una sesión a la otra sin que cambien las semanas: las reglas de [Sugerencias], dichas. */
    fun automatica(ej: Ejercicio?, linea: String, incremento: Double): String {
        val g = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor?.grupos?.firstOrNull() ?: return ""
        val r = g.reps
        val sube = "${fmt(incremento)}\u00a0kg"
        return when {
            g.carga is Carga.Kg -> "Siempre ${fmt(g.carga.valor)}\u00a0kg"
            g.carga is Carga.Pct -> if (g.carga.base == Carga.Base.DIA) "El peso sigue a tu máximo del día" else "El peso sigue a tu máximo estimado"
            r == null -> "Una repetición más que la vez anterior"
            g.segundos == true -> if (r.min < r.max) "5 segundos más por sesión, hasta ${fmt(r.max)}" else "Siempre ${fmt(r.max)} segundos"
            ej?.cargaFija != null || ej?.pidePeso == false -> if (r.min < r.max) "Una repetición más por sesión, hasta ${fmt(r.max)}" else "Siempre ${fmt(r.max)} repeticiones"
            r.min < r.max -> "Suben las repeticiones hasta ${fmt(r.max)} y ahí, $sube más"
            else -> "$sube más cuando completás todas las series"
        }
    }

    /** La línea con kilos escritos donde el peso lo calculaba la app: para sumar por semana hace falta de dónde partir. */
    fun conKilos(linea: String, kilos: Map<Int, Double>, primero: Double): String {
        val p = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor ?: return linea
        if (carga(p) != null) return linea
        return Escritura.escribir(p.copy(grupos = p.grupos.mapIndexed { i, g -> if (g.carga != null) g else g.copy(carga = Carga.Kg(if (i == 0) primero else kilos[i] ?: primero)) }))
    }

    /** ¿Piden el mismo esfuerzo, aunque cambie la cantidad de series? Entonces la carga sigue progresando. */
    fun mismoEsfuerzo(a: Grupo, b: Grupo) = a.copy(series = 1, texto = "") == b.copy(series = 1, texto = "")

    // --- El cierre de un ciclo ---

    /** Lo que se propone subir para el ciclo que empieza: la referencia de un ejercicio o los kilos escritos de un slot. */
    data class Subida(val ejercicioId: String, val slotId: String?, val de: Double?, val a: Double?, val suma: Double)

    private fun grupos(s: Slot): List<Grupo> =
        (s.semanas ?: listOf(s.prescripcion)).flatMap { (Notacion.interpretar(it) as? Resultado.Ok)?.valor?.grupos.orEmpty() }

    /** `ciclo` es el que empieza; se mira lo hecho en el que cerró. */
    fun subidas(p: Programa, ciclo: Int, ejercicios: Map<String, Ejercicio>, sesiones: List<Sesion>, ajustes: Ajustes): List<Subida> {
        val delCiclo = sesiones.filter { it.programaId == p.id && it.fin != null && (it.ciclo ?: 1) == ciclo - 1 }
        val slots = p.plantillas.flatMap { it.slots }
        val refs = slots.filter { s -> grupos(s).any { (it.carga as? Carga.Pct)?.base == Carga.Base.REF } }.map { it.ejercicioId }.distinct().mapNotNull { id ->
            val ej = ejercicios[id] ?: return@mapNotNull null
            // Sin referencia fijada, el porcentaje ya sale del mejor e1RM reciente y sube solo.
            val ref = ej.e1rmRef ?: return@mapNotNull null
            val mejor = Calculos.apariciones(id, delCiclo).mapNotNull { Calculos.mejorE1rm(it.item, ej, it.sesion.pesoCorporal ?: ajustes.pesoCorporal) }.maxOrNull()
            val nueva = mejor?.let { Cargas.redondear(it, ajustes.incremento) } ?: return@mapNotNull null
            if (nueva > ref) Subida(id, null, ref, nueva, nueva - ref) else null
        }
        val kilos = slots.filter { s ->
            ejercicios[s.ejercicioId]?.let { it.cargaFija == null } == true && grupos(s).any { it.carga is Carga.Kg } &&
                delCiclo.any { x -> x.items.any { it.slotId == s.id && it.series.any { r -> r.hecho != null } } }
        }.map { Subida(it.ejercicioId, it.id, null, null, ajustes.incremento) }
        return refs + kilos
    }

    /** El programa con los kilos subidos, y los ejercicios con su referencia nueva. */
    fun subir(p: Programa, l: List<Subida>, ejercicios: Map<String, Ejercicio>): Pair<Programa, List<Ejercicio>> {
        val porSlot = l.filter { it.slotId != null }.associateBy { it.slotId }
        fun mas(linea: String, suma: Double): String {
            val x = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor ?: return linea
            return Escritura.escribir(x.copy(grupos = x.grupos.map { g -> (g.carga as? Carga.Kg)?.let { g.copy(carga = Carga.Kg(it.valor + suma)) } ?: g }))
        }
        val nuevo = p.copy(plantillas = p.plantillas.map { d ->
            d.copy(slots = d.slots.map { s -> porSlot[s.id]?.let { u -> enTodas(s) { mas(it, u.suma) } } ?: s })
        })
        return nuevo to l.filter { it.slotId == null }.mapNotNull { u -> ejercicios[u.ejercicioId]?.copy(e1rmRef = u.a) }
    }

    // --- Un programa con una copia de cada día por semana ---

    class Juntado(
        val programa: Programa,
        val lugar: Map<String, Lugar>,
        val slots: Map<String, String>,
        /** Los nombres también dicen semana y día (2.1, "Semana 2 · Día 1"): no hay duda de que son semanas. */
        val porNombre: Boolean,
    )

    private val SEMANA_Y_DIA = Regex("""(?:semana|sem|s)?\s*(\d+)\s*[.,:/·–-]?\s*(?:día|dia|d)?\s*(\d+)""", RegexOption.IGNORE_CASE)
    data class Lugar(val plantillaId: String, val nombre: String, val semana: Int)

    /**
     * Si el programa son los mismos días repetidos semana tras semana (1.1, 1.2, 1.3, 2.1…), el mismo programa
     * con esos días una sola vez. Null si los ejercicios no se repiten en el mismo orden.
     */
    fun juntar(p: Programa): Juntado? {
        val ps = p.plantillas
        if (p.semanas != null) return null
        fun forma(x: Plantilla) = x.slots.map { Triple(it.ejercicioId, it.superserie, it.opcional == true) }
        val dias = (2..ps.size / 2).firstOrNull { k -> ps.size % k == 0 && ps.size / k <= MAX_SEMANAS && ps.indices.all { forma(ps[it]) == forma(ps[it % k]) } } ?: return null
        val total = ps.size / dias
        val porNombre = ps.indices.all { i ->
            SEMANA_Y_DIA.matchEntire(ps[i].nombre.trim())?.let { it.groupValues[1].toIntOrNull() == i / dias + 1 && it.groupValues[2].toIntOrNull() == i % dias + 1 } == true
        }
        val nuevas = ps.take(dias).mapIndexed { d, base ->
            base.copy(
                nombre = if (porNombre) "Día ${d + 1}" else base.nombre,
                slots = base.slots.mapIndexed { j, s -> aplicar(s, List(total) { w -> ps[w * dias + d].slots[j].prescripcion }) },
            )
        }
        // Días iguales también en lo que piden son una rotación, no semanas.
        if (nuevas.all { d -> d.slots.all { it.semanas!!.distinct().size == 1 } }) return null
        return Juntado(
            p.copy(plantillas = nuevas, semanas = total),
            ps.indices.associate { ps[it].id to Lugar(nuevas[it % dias].id, nuevas[it % dias].nombre, it / dias + 1) },
            ps.indices.flatMap { i -> ps[i].slots.mapIndexed { j, s -> s.id to nuevas[i % dias].slots[j].id } }.toMap(),
            porNombre,
        )
    }

    /** Lo ya entrenado y salteado, llevado a los días juntados. Cada repetición de un día viejo es otro ciclo. */
    fun mudar(j: Juntado, sesiones: List<Sesion>, saltos: List<Salto>): Pair<List<Sesion>, List<Salto>> {
        val veces = mutableMapOf<String, Int>()
        val ciclo = mutableMapOf<Any, Int>()
        val eventos = sesiones.filter { it.programaId == j.programa.id && it.plantillaId in j.lugar }.map { Triple(it.inicio, it.plantillaId, it as Any) } +
            saltos.filter { it.programaId == j.programa.id && it.plantillaId in j.lugar }.map { Triple(it.ts, it.plantillaId, it as Any) }
        for ((_, dia, x) in eventos.sortedBy { it.first }) {
            veces[dia] = (veces[dia] ?: 0) + 1
            ciclo[x] = veces.getValue(dia)
        }
        val nuevasSesiones = sesiones.filter { it in ciclo }.map { s ->
            val l = j.lugar.getValue(s.plantillaId)
            s.copy(
                plantillaId = l.plantillaId, nombre = nombre(l.nombre, l.semana), semana = l.semana, ciclo = ciclo[s],
                items = s.items.map { it.copy(slotId = j.slots[it.slotId] ?: it.slotId) },
            )
        }
        val nuevosSaltos = saltos.map { s -> if (s in ciclo) j.lugar.getValue(s.plantillaId).let { s.copy(plantillaId = it.plantillaId, semana = it.semana, ciclo = ciclo[s]) } else s }
        return nuevasSesiones to nuevosSaltos
    }

    fun nombre(dia: String, semana: Int?) = if (semana == null) dia else "$dia · semana $semana"
}

/**
 * En qué ciclo de qué programa cae una sesión. Con esto, el historial de referencia es lo mejor de este ciclo
 * y el anterior: lo último puede ser una descarga, que dice poco de la fuerza.
 */
data class Periodo(val programaId: String, val ciclo: Int) {
    fun incluye(s: Sesion) = s.programaId == programaId && s.semana != null && (s.ciclo ?: 1) >= ciclo - 1

    companion object {
        fun de(s: Sesion): Periodo? = if (s.semana == null) null else Periodo(s.programaId, s.ciclo ?: 1)
    }
}
