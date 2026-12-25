package entreno.nucleo

/**
 * Series mixtas: un ejercicio cuyos grupos llevan variantes distintas (una serie con pausa y otra sin). Es un
 * solo ítem, y cada combinación conserva su historial como cualquier variante. Se reconocen por lo que está
 * escrito, así que valen también para una rutina importada. Solo de la app: la PWA muestra el nombre entero.
 */
object Mixtas {
    /** `nombre` es el del ejercicio sin lo que cambia; `porGrupo`, qué tiene cada grupo que no tengan los demás. */
    data class Mezcla(val nombre: String, val porGrupo: Map<Int, String>)

    private fun grupos(linea: String) = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor?.grupos.orEmpty()

    private fun y(l: Collection<String>) = if (l.size < 2) l.joinToString("") else l.toList().dropLast(1).joinToString(", ") + " y " + l.last()

    /** Null si todas las series van con la misma combinación. `cuales`: los grupos que quedaron en la sesión. */
    fun de(ej: Ejercicio, linea: String, ejercicios: Map<String, Ejercicio>, cuales: Set<Int>? = null): Mezcla? {
        val combos = grupos(linea).withIndex().filter { cuales == null || it.index in cuales }
            .associate { (i, g) -> i to Variantes.aplicar(ej.variantes, g).map(Variantes::normal).toSet() }
        if (combos.values.distinct().size < 2) return null
        val comunes = combos.values.reduce { a, b -> a intersect b }
        val propias = combos.mapValues { it.value - comunes }
        // Al que no agrega nada se lo nombra por lo que les sobra a los otros, si es una sola cosa.
        val ajenas = propias.values.flatten().map(Variantes::casilla).distinct()
        val sinNada = if (ajenas.size == 1) "sin ${ajenas[0]}" else "sin variantes"
        val base = if (comunes.containsAll(ej.variantes.map(Variantes::normal))) ej else Variantes.raiz(ej, ejercicios)
        return Mezcla(base.nombre, propias.mapValues { (_, v) -> if (v.isEmpty()) sinNada else "con ${y(v)}" })
    }

    fun de(item: ItemSesion, ejercicios: Map<String, Ejercicio>): Mezcla? =
        ejercicios[item.ejercicioId]?.let { ej -> de(ej, item.prescripcion, ejercicios, item.series.map { it.grupo }.toSet()) }

    /** Una serie dentro de la mezcla: qué lleva y, si la anterior llevaba otra cosa, cuál. */
    data class Turno(val nombre: String, val lleva: String, val antes: String?, val primera: Boolean) {
        val cambia: Boolean get() = antes != null
    }

    fun turno(s: Sesion, p: Sesiones.Paso, ejercicios: Map<String, Ejercicio>): Turno? {
        val item = s.items[p.item]
        val m = de(item, ejercicios) ?: return null
        val lleva = m.porGrupo[item.series[p.serie].grupo] ?: return null
        val previa = item.series.take(p.serie).lastOrNull { it.tipo == null }?.let { m.porGrupo[it.grupo] }
        return Turno(m.nombre, lleva, previa.takeIf { it != lleva }, previa == null)
    }

    /** "serie 2/3" contando todas: los grupos de una mezcla no son un top y sus back-off, salvo que el peso salga del primero. */
    fun etiqueta(s: Sesion, p: Sesiones.Paso, ejercicios: Map<String, Ejercicio>): String {
        val item = s.items[p.item]
        val delTop = grupos(item.prescripcion).any { val c = it.carga; c is Carga.Rel || (c is Carga.Pct && c.base == Carga.Base.DIA) }
        if (item.series[p.serie].tipo != null || delTop || de(item, ejercicios) == null) return Entradas.etiqueta(s, p)
        return "serie ${item.series.take(p.serie).count { it.tipo == null } + 1}/${item.series.count { it.tipo == null }}"
    }
}
