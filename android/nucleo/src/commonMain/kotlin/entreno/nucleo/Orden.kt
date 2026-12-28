package entreno.nucleo

/**
 * Mover y quitar ejercicios de un día sin romper las superseries. `Slot.superserie` dice "alterna con el
 * anterior", así que al cambiar los vecinos hay que volver a escribirla: si no, un ejercicio queda atado a otro.
 */
object Orden {
    /** El bloque de cada slot: los que alternan entre sí llevan el mismo número. */
    fun bloques(slots: List<Slot>): List<Int> {
        var n = -1
        return slots.mapIndexed { i, s -> if (i == 0 || !s.superserie) ++n else n }
    }

    private fun escribir(l: List<Pair<Slot, Int>>): List<Slot> =
        l.mapIndexed { i, (s, b) -> s.copy(superserie = i > 0 && l[i - 1].second == b) }

    fun mover(slots: List<Slot>, de: Int, a: Int): List<Slot> {
        if (de !in slots.indices || a !in slots.indices || de == a) return slots
        val l = (slots zip bloques(slots)).toMutableList()
        val (s, suyo) = l.removeAt(de)
        val antes = l.getOrNull(a - 1)?.second
        val despues = l.getOrNull(a)?.second
        val b = when {
            // Al lado de los suyos sigue con ellos; en el medio de otra superserie se suma; si no, queda solo.
            antes == suyo || despues == suyo -> suyo
            antes != null && antes == despues -> antes
            else -> -1
        }
        l.add(a, s to b)
        return escribir(l)
    }

    fun quitar(slots: List<Slot>, id: String): List<Slot> = escribir((slots zip bloques(slots)).filter { it.first.id != id })
}
