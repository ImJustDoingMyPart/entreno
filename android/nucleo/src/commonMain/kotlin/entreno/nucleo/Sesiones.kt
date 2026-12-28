package entreno.nucleo

/** La rotación, el armado de la sesión y el orden de las series (port de la parte pura de `src/lib/sesion.ts`). */
object Sesiones {
    data class Ultimo(val plantillaId: String, val salto: Salto?, val semana: Int? = null, val ciclo: Int? = null)

    /** Dónde está la rotación: el día y, si el programa tiene semanas, la semana y el ciclo. */
    data class Posicion(val plantilla: Plantilla, val semana: Int?, val ciclo: Int?)

    /** Lo último que corrió la rotación del programa: una sesión cerrada o un salto, el más reciente. */
    fun ultimoPaso(programa: Programa, sesiones: List<Sesion>, saltos: List<Salto> = emptyList()): Ultimo? {
        val ses = sesiones.filter { it.programaId == programa.id && it.fin != null }.maxByOrNull { it.inicio }
        val sal = saltos.filter { it.programaId == programa.id }.maxByOrNull { it.ts }
        if (sal != null && (ses == null || sal.ts > ses.inicio)) return Ultimo(sal.plantillaId, sal, sal.semana, sal.ciclo)
        return ses?.let { Ultimo(it.plantillaId, null, it.semana, it.ciclo) }
    }

    /** La próxima plantilla de la rotación: la que sigue a la última sesión cerrada (o salteada) del programa. */
    fun siguientePlantilla(programa: Programa, sesiones: List<Sesion>, saltos: List<Salto> = emptyList()): Plantilla? =
        siguiente(programa, sesiones, saltos)?.plantilla

    /** Lo mismo con la semana: cambia al dar la vuelta a la rotación, y después de la última empieza otro ciclo. */
    fun siguiente(programa: Programa, sesiones: List<Sesion>, saltos: List<Salto> = emptyList()): Posicion? {
        val ps = programa.plantillas
        if (ps.isEmpty()) return null
        val total = programa.semanas
        val ultimo = ultimoPaso(programa, sesiones, saltos) ?: return Posicion(ps[0], total?.let { 1 }, total?.let { 1 })
        val i = ps.indexOfFirst { it.id == ultimo.plantillaId }
        val dia = ps[(i + 1) % ps.size]
        if (total == null) return Posicion(dia, null, null)
        // Lo de antes de tener semanas cuenta como la primera.
        val semana = (ultimo.semana ?: 1).coerceIn(1, total)
        val ciclo = ultimo.ciclo ?: 1
        return when {
            i != ps.lastIndex -> Posicion(dia, semana, ciclo)
            semana < total -> Posicion(dia, semana + 1, ciclo)
            else -> Posicion(dia, 1, ciclo + 1)
        }
    }

    /**
     * La plantilla sin sus slots opcionales. Un slot que queda conserva la superserie solo si sigue
     * teniendo con quién alternar: sacar el primero de un bloque deja al segundo como cabeza.
     */
    fun sinOpcionales(plantilla: Plantilla): Plantilla = sinSlots(plantilla) { it.opcional == true }

    internal fun sinSlots(plantilla: Plantilla, afuera: (Slot) -> Boolean): Plantilla {
        val slots = mutableListOf<Slot>()
        var bloqueConAlguien = false
        for (s in plantilla.slots) {
            if (!s.superserie) bloqueConAlguien = false
            if (afuera(s)) continue
            slots += s.copy(superserie = s.superserie && bloqueConAlguien)
            bloqueConAlguien = true
        }
        return plantilla.copy(slots = slots)
    }

    private fun contexto(ej: Ejercicio, sesiones: List<Sesion>, bw: Double, ajustes: Ajustes, excepto: String?, periodo: Periodo?): ContextoBase {
        val (ref, ultimo) = Calculos.e1rmsDelPeriodo(ej, sesiones, bw, excepto, null, periodo)
        return ContextoBase(ref, ultimo, ej.corporal, bw, ajustes.incremento)
    }

    /** Las combinaciones que pide una plantilla y todavía no existen. Hay que guardarlas al empezar. */
    fun combinacionesNuevas(plantilla: Plantilla, ejercicios: Map<String, Ejercicio>): List<Ejercicio> {
        val nuevas = linkedMapOf<String, Ejercicio>()
        for (slot in plantilla.slots) {
            val ej = ejercicios[slot.ejercicioId] ?: continue
            val p = (Notacion.interpretar(slot.prescripcion) as? Resultado.Ok)?.valor ?: continue
            for (g in p.grupos) {
                val c = Variantes.combinacion(ej, g, ejercicios)
                if (c.id !in ejercicios) nuevas[c.id] = c
            }
        }
        return nuevas.values.toList()
    }

    /** La combinación de una serie: la suya, o la del ítem. */
    fun suya(s: SerieRegistro, ej: Ejercicio, ejercicios: Map<String, Ejercicio>): Ejercicio = s.ejercicioId?.let { ejercicios[it] } ?: ej

    private fun cargar(p: Prescripcion, series: List<SerieRegistro>, ej: Ejercicio, ejercicios: Map<String, Ejercicio>, d: DatosSugerencia, ctx: ContextoBase, tope: Int?): List<SerieRegistro> {
        val propios = { s: SerieRegistro ->
            val c = suya(s, ej, ejercicios)
            Calculos.e1rmsDelPeriodo(c, d.sesiones, d.pesoCorporal, d.sesionId, Variantes.referencia(c, ejercicios), d.periodo)
        }
        val conCargas = Cargas.asignarCargas(p, series, ctx, propios) { Calculos.e1rmDeSerie(it, ej, d.pesoCorporal) }
        val sugeridas = Sugerencias.aplicarSugerencia(conCargas, p.grupos, d) { s ->
            val c = suya(s, ej, ejercicios)
            d.copy(ej = c, referencia = Variantes.referencia(c, ejercicios))
        }
        return Fatiga.ajustar(p, sugeridas, { suya(it, ej, ejercicios) }, d.pesoCorporal, d.incremento, tope)
    }

    /** Arma la sesión a registrar a partir de una plantilla. */
    fun armarSesion(
        programa: Programa,
        plantilla: Plantilla,
        ejercicios: Map<String, Ejercicio>,
        sesiones: List<Sesion>,
        ajustes: Ajustes,
        recortarBackoff: Boolean,
        id: String,
        inicio: Long,
        /** La semana y el ciclo, si el programa los tiene. La plantilla ya viene con lo de esa semana. */
        semana: Int? = null,
        ciclo: Int? = null,
    ): Sesion {
        val periodo = semana?.let { Periodo(programa.id, ciclo ?: 1) }
        val todos = ejercicios + combinacionesNuevas(plantilla, ejercicios).associateBy { it.id }
        val items = plantilla.slots.mapNotNull { slot ->
            val ej = ejercicios[slot.ejercicioId] ?: return@mapNotNull null
            var p = (Notacion.interpretar(slot.prescripcion) as? Resultado.Ok)?.valor ?: return@mapNotNull null
            // Protocolo de guardia: una back-off menos (la última serie del último grupo de back-off).
            // Por fatiga, lo que se recorta es el máximo: las series las decide el rendimiento.
            val fatiga = p.grupos.firstNotNullOfOrNull { it.extra as? Extra.Fatiga }
            val tope = fatiga?.takeIf { recortarBackoff }?.let { maxOf(1, it.max - 1) }
            if (recortarBackoff && fatiga == null && p.grupos.size > 1) {
                val ult = p.grupos.last()
                p = p.copy(grupos = if (ult.series > 1) p.grupos.dropLast(1) + ult.copy(series = ult.series - 1) else p.grupos.dropLast(1))
            }
            val series = Cargas.desplegar(p).map { s ->
                val c = Variantes.combinacion(ej, p.grupos[s.grupo], todos)
                if (c.id != ej.id) s.copy(ejercicioId = c.id) else s
            }
            val ctx = contexto(ej, sesiones, ajustes.pesoCorporal, ajustes, null, periodo)
            val d = DatosSugerencia(ej, slot.id, slot.prescripcion, null, sesiones, ajustes.pesoCorporal, ajustes.incremento, periodo = periodo)
            ItemSesion(slot.id, ej.id, slot.prescripcion, slot.superserie, cargar(p, series, ej, todos, d, ctx, tope), tope)
        }
        return Sesion(id, programa.id, plantilla.id, Periodizacion.nombre(plantilla.nombre, semana), inicio, null, ajustes.pesoCorporal, "", items, semana, semana?.let { ciclo ?: 1 })
    }

    /** Recalcula los objetivos pendientes de un ítem con lo registrado hasta ahora (top → e1RM del día). */
    fun recalcular(
        sesion: Sesion,
        i: Int,
        ej: Ejercicio,
        sesiones: List<Sesion>,
        ajustes: Ajustes,
        ejercicios: Map<String, Ejercicio> = mapOf(ej.id to ej),
    ): Sesion {
        val item = sesion.items[i]
        val p = (Notacion.interpretar(item.prescripcion) as? Resultado.Ok)?.valor ?: return sesion
        val bw = sesion.pesoCorporal ?: ajustes.pesoCorporal
        // Si la sesión recortó back-offs, el registro tiene menos series que la prescripción. No importa:
        // cada serie busca su grupo por índice.
        val ctx = contexto(ej, sesiones, bw, ajustes, sesion.id, Periodo.de(sesion))
        val d = DatosSugerencia(ej, item.slotId, item.prescripcion, sesion.id, sesiones, bw, ajustes.incremento, periodo = Periodo.de(sesion))
        val nuevo = item.copy(series = cargar(p, item.series, ej, ejercicios, d, ctx, item.topeFatiga))
        return sesion.copy(items = sesion.items.toMutableList().also { it[i] = nuevo })
    }

    /** Las miniseries y las bajadas van pegadas a su serie; las de fatiga se descansan como cualquiera. */
    private fun pegada(t: TipoSerie?) = t == TipoSerie.MYO || t == TipoSerie.DROP

    data class Paso(val item: Int, val serie: Int)

    enum class Cadena { SERIE, SUPERSERIE, DROPSET, MYO }

    /**
     * Lo que se hace de corrido, sin tocar el teléfono: una ronda de superserie, o una serie con sus bajadas
     * o miniseries. Se muestra entera antes de arrancar y se anota de una vez. `ronda` cuenta desde 1.
     */
    data class Tanda(val pasos: List<Paso>, val cadena: Cadena, val ronda: Int, val rondas: Int)

    /**
     * Las tandas en el orden en que se hacen. Los ítems en superserie con el anterior forman un bloque, y
     * dentro del bloque se alterna. Las miniseries de myo-reps y las bajadas de un drop van pegadas a su serie.
     */
    fun tandas(sesion: Sesion): List<Tanda> {
        val bloques = mutableListOf<MutableList<Int>>()
        sesion.items.forEachIndexed { i, it ->
            if (it.superserie && bloques.isNotEmpty()) bloques.last() += i else bloques += mutableListOf(i)
        }
        val tandas = mutableListOf<Tanda>()
        for (b in bloques) {
            val rondas = b.map { i ->
                val out = mutableListOf<MutableList<Int>>()
                sesion.items[i].series.forEachIndexed { j, s ->
                    if (pegada(s.tipo) && out.isNotEmpty()) out.last() += j else out += mutableListOf(j)
                }
                out
            }
            val max = rondas.maxOf { it.size }
            for (r in 0 until max) {
                val pasos = b.flatMapIndexed { k, i -> rondas[k].getOrNull(r).orEmpty().map { Paso(i, it) } }
                if (pasos.isEmpty()) continue
                val tipos = pasos.map { sesion.items[it.item].series[it.serie].tipo }
                val cadena = when {
                    pasos.distinctBy { it.item }.size > 1 -> Cadena.SUPERSERIE
                    TipoSerie.DROP in tipos -> Cadena.DROPSET
                    TipoSerie.MYO in tipos -> Cadena.MYO
                    else -> Cadena.SERIE
                }
                tandas += Tanda(pasos, cadena, r + 1, max)
            }
        }
        return tandas
    }

    fun orden(sesion: Sesion): List<Paso> = tandas(sesion).flatMap { it.pasos }

    fun tandaDe(sesion: Sesion, p: Paso): Tanda? = tandas(sesion).find { p in it.pasos }

    fun serie(s: Sesion, p: Paso) = s.items[p.item].series[p.serie]

    /** La primera serie sin registrar ni saltear, en el orden del play. */
    fun pendiente(s: Sesion): Paso? = orden(s).find { serie(s, it).hecho == null && serie(s, it).saltada != true }

    /** ¿El ítem está en un bloque de superserie (como primero o como siguiente)? */
    fun enSuperserie(sesion: Sesion, i: Int) = sesion.items[i].superserie || sesion.items.getOrNull(i + 1)?.superserie == true

    /** Los ítems del bloque de superserie de `i` (él solo, si no está en uno). */
    fun bloque(s: Sesion, i: Int): List<Int> {
        var a = i
        while (a > 0 && s.items[a].superserie) a--
        var b = i
        while (s.items.getOrNull(b + 1)?.superserie == true) b++
        return (a..b).toList()
    }

    data class Pausa(val seg: Int, val motivo: String)

    /**
     * Cuánto descansar entre la serie `de` y la siguiente `a` (antes en `Play.svelte`). Una miniserie o una
     * bajada sigue casi sin pausa; dentro de una superserie, la pausa corta; al fin de una ronda, el
     * descanso del ejercicio más exigente del bloque; al cambiar de ejercicio, nunca menos que `cambio`.
     */
    fun segundosDescanso(s: Sesion, de: Paso, a: Paso?, ejercicios: Map<String, Ejercicio>, d: Descansos): Pausa {
        if (a != null) {
            val tipo = serie(s, a).tipo
            if (pegada(tipo)) return Pausa(20, if (tipo == TipoSerie.MYO) "pausa de myo-reps" else "bajada: sacá peso y seguí")
        }
        val b = bloque(s, de.item)
        if (a != null && a.item != de.item && a.item in b && a.item > de.item) return Pausa(d.superserie, "al otro ejercicio de la superserie")
        val seg = b.maxOf { d.de(ejercicios[s.items[it].ejercicioId]?.nivel ?: Nivel.ACCESORIO) }
        if (a != null && a.item !in b) return Pausa(maxOf(seg, d.cambio), "cambio de ejercicio")
        return Pausa(seg, "descanso")
    }
}
