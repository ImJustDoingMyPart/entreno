package entreno.nucleo

/**
 * Variantes como modificadores de un básico (port de `src/lib/variantes.ts`): el catálogo de casillas, la
 * comparación y la resolución de una combinación al ejercicio de la familia que la tiene.
 */
object Variantes {
    /** Las casillas que se ofrecen siempre. Tempo lleva su valor: se guarda como "tempo 0-0-2". */
    val CATALOGO = listOf("cinturón", "pines", "bloques", "pausa", "tempo", "barra alta", "barra baja", "agarre cerrado")

    /** Se excluyen entre sí: marcar una desmarca la otra. */
    private val EXCLUYENTES = listOf(listOf("barra alta", "barra baja"))

    private val ESPACIOS = Regex("""\s+""")
    private val TEMPO = Regex("""^tempo\b""")

    /** Forma canónica para comparar: minúsculas, espacios simples, "cinto" es el cinturón. */
    fun normal(v: String): String {
        val x = v.trim().lowercase().replace(ESPACIOS, " ")
        return if (x == "cinto") "cinturón" else x
    }

    /** La casilla a la que pertenece una variante: "tempo 0-0-2" → "tempo". */
    fun casilla(v: String): String = if (TEMPO.containsMatchIn(normal(v))) "tempo" else normal(v)

    fun tieneCinturon(vs: List<String>) = vs.any { casilla(it) == "cinturón" }

    /** Marca o desmarca una casilla, respetando las excluyentes. `valor` solo cuenta para tempo. */
    fun alternar(vs: List<String>, c: String, valor: String = ""): List<String> {
        val resto = vs.filter { casilla(it) != c }
        if (resto.size < vs.size) return resto
        val fuera = EXCLUYENTES.find { c in it }?.filter { it != c } ?: emptyList()
        val sin = resto.filter { casilla(it) !in fuera }
        return sin + if (c == "tempo" && valor.trim().isNotEmpty()) "tempo ${valor.trim()}" else c
    }

    fun mismas(a: List<String>, b: List<String>) = a.map(::normal).toSet() == b.map(::normal).toSet()

    /** La raíz de la familia: el básico del que cuelga, o el propio ejercicio. */
    fun raiz(ej: Ejercicio, todos: Map<String, Ejercicio>): Ejercicio = ej.padreId?.let { todos[it] } ?: ej

    fun familia(r: Ejercicio, todos: Iterable<Ejercicio>): List<Ejercicio> =
        listOf(r) + todos.filter { it.padreId == r.id && it.archivado != true }

    /**
     * El ejercicio de la familia con exactamente esas variantes, si existe. El cinturón cuenta: con y sin
     * cinto son dos combinaciones, cada una con su historial.
     */
    fun resolver(r: Ejercicio, vs: List<String>, todos: Iterable<Ejercicio>): Ejercicio? =
        familia(r, todos).find { mismas(it.variantes, vs) }

    /** Nombre para una combinación nueva, relativo a la raíz: "Sentadilla con pausa, sin barra baja". */
    fun nombrar(r: Ejercicio, vs: List<String>): String {
        val base = r.variantes.map(::normal).distinct()
        val propias = vs.map(::normal)
        val nuevas = propias.filter { it !in base }
        val cubiertas = nuevas.flatMap { v -> EXCLUYENTES.find { casilla(v) in it } ?: emptyList() }.toSet()
        val quitadas = base.filter { it !in propias && casilla(it) !in cubiertas }
        fun y(xs: List<String>) = if (xs.size < 2) xs.joinToString() else xs.dropLast(1).joinToString(", ") + " y " + xs.last()
        val partes = listOfNotNull(
            if (nuevas.isNotEmpty()) "con ${y(nuevas)}" else null,
            if (quitadas.isNotEmpty()) "sin ${y(quitadas)}" else null,
        )
        return if (partes.isNotEmpty()) "${r.nombre} ${partes.joinToString(", ")}" else r.nombre
    }

    /** La variante nueva hereda de la raíz lo que es del movimiento; el e1RM arranca de cero. */
    fun derivar(r: Ejercicio, vs: List<String>, id: String) = Ejercicio(
        id = id,
        nombre = nombrar(r, vs),
        nivel = if (r.nivel == Nivel.ACCESORIO) Nivel.ACCESORIO else Nivel.SECUNDARIO,
        padreId = r.id,
        variantes = vs,
        corporal = r.corporal,
        musculos = r.musculos.toMap(),
        e1rmRef = null,
        calentarDesde = r.calentarDesde,
        medida = r.medida,
        patron = r.patron,
    )

    /** Casillas a mostrar para una familia: el catálogo más lo que ya usen sus ejercicios. */
    fun casillas(fam: List<Ejercicio>): List<String> =
        CATALOGO + fam.flatMap { e -> e.variantes.map(::casilla) }.filter { it !in CATALOGO }.distinct()

    /** Las casillas que tienen sentido en ese movimiento, más las que la familia ya use. */
    fun ofrecidas(r: Ejercicio, fam: List<Ejercicio>): List<String> {
        val usadas = fam.flatMap { e -> e.variantes.map(::casilla) }.toSet()
        val p = Catalogo.patron(r) ?: return casillas(fam)
        return casillas(fam).filter { c ->
            c in usadas || when (c) {
                "barra alta", "barra baja" -> p == Patron.SENTADILLA
                "agarre cerrado" -> p == Patron.EMPUJE || p == Patron.TRACCION || p == Patron.AISLADO
                else -> true
            }
        }
    }

    /** ¿Es la raíz con casillas marcadas? Entonces no hace falta ofrecerla aparte: se llega tildando. */
    fun soloCasillas(ej: Ejercicio): Boolean = ej.padreId != null && ej.variantes.all { casilla(it) in CATALOGO }

    /** Las variantes de un grupo aplicadas sobre las del ejercicio del slot. */
    fun aplicar(base: List<String>, g: Grupo): List<String> {
        var vs = base.filter { v -> g.sin.orEmpty().none { casilla(it) == casilla(v) } }
        for (v in g.variantes.orEmpty()) {
            val c = casilla(v)
            if (vs.any { normal(it) == v }) continue
            val fuera = listOf(c) + (EXCLUYENTES.find { c in it } ?: emptyList())
            vs = vs.filter { casilla(it) !in fuera } + v
        }
        return vs
    }

    /**
     * El ejercicio de un grupo: el del slot si sus variantes no cambian nada; si no, el de la familia con
     * esa combinación, y si no existe, uno nuevo con un id que sale de la raíz y las variantes.
     */
    fun combinacion(ej: Ejercicio, g: Grupo, todos: Map<String, Ejercicio>): Ejercicio {
        val vs = aplicar(ej.variantes, g)
        if (mismas(vs, ej.variantes)) return ej
        val r = raiz(ej, todos)
        val id = (listOf(r.id) + vs.map(::normal).sorted()).joinToString("+")
        return resolver(r, vs, todos.values) ?: todos[id] ?: derivar(r, vs, id)
    }

    /** La combinación de referencia de la familia: la elegida en el básico, o el básico. */
    fun referencia(ej: Ejercicio, todos: Map<String, Ejercicio>): Ejercicio {
        val r = raiz(ej, todos)
        return r.referenciaId?.let { todos[it] } ?: r
    }
}
