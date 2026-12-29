package entreno.nucleo

/**
 * Una rutina suelta: el mismo JSON del respaldo, pero solo con programas y ejercicios. Se suma a lo que
 * hay en vez de reemplazarlo; las sesiones, las carreras y los ajustes no se tocan.
 */
object Rutina {
    /** Lo que cambia al sumarla. `programas` son todos los que hay que escribir, con uno solo activo. */
    data class Suma(
        val principal: Programa,
        val programas: List<Programa>,
        /** Solo los que faltaban: uno que ya está queda como lo tiene el teléfono, con su máximo y su historial. */
        val ejercicios: List<Ejercicio>,
        /** Cuántos de los que trae el archivo ya estaban. */
        val conocidos: Int,
        /** Los programas del archivo que ya estaban (mismo id) y se pisan. */
        val pisados: List<Programa>,
        /** El que estaba en uso, si deja de estarlo. */
        val anterior: Programa?,
        /** Líneas que la app no entiende, con su error. */
        val dudosas: List<String>,
    )

    /** Un respaldo de verdad trae algo más; sin nada más, reemplazar todo solo podría borrar historial. */
    fun esRutina(r: Respaldo) = r.programas.isNotEmpty() &&
        r.sesiones.isEmpty() && r.estres.isEmpty() && r.carreras.isEmpty() && r.ajustes.isEmpty() && r.chequeos.isEmpty()

    fun sumar(r: Respaldo, ejercicios: Map<String, Ejercicio>, programas: List<Programa>): Suma {
        // El mismo movimiento con otro id usa el del teléfono, para que siga su historial.
        val igual = r.ejercicios.associate { x -> x.id to (ejercicios[x.id] ?: ejercicios.values.find { mismo(it, x) })?.id }
        fun id(x: String) = igual[x] ?: x
        val nuevos = r.ejercicios.filter { igual[it.id] == null }
            .map { it.copy(padreId = it.padreId?.let(::id), referenciaId = it.referenciaId?.let(::id)) }
        val todos = ejercicios + nuevos.associateBy { it.id }

        val enUso = programas.find { it.activo } ?: programas.firstOrNull()
        val elegido = (r.programas.find { it.activo } ?: r.programas.first()).id
        val traidos = r.programas.map { p ->
            p.copy(
                activo = p.id == elegido,
                // Un ciclo ya contestado en el teléfono no se vuelve a preguntar.
                revisado = listOfNotNull(p.revisado, programas.find { it.id == p.id }?.revisado).maxOrNull(),
                plantillas = p.plantillas.map { d ->
                    d.copy(slots = d.slots.map { s ->
                        require(id(s.ejercicioId) in todos) { "«${d.nombre}» usa un ejercicio que no viene en el archivo (${s.ejercicioId})" }
                        s.copy(ejercicioId = id(s.ejercicioId))
                    })
                },
            ).let { Periodizacion.juntar(it)?.programa ?: it }
        }
        val ids = traidos.map { it.id }.toSet()
        return Suma(
            principal = traidos.first { it.activo },
            programas = programas.filter { it.id !in ids && it.activo }.map { it.copy(activo = false) } + traidos,
            ejercicios = nuevos,
            conocidos = r.ejercicios.size - nuevos.size,
            pisados = programas.filter { it.id in ids },
            anterior = enUso?.takeIf { it.id !in ids },
            dudosas = traidos.flatMap { p -> p.plantillas.flatMap { d -> d.slots.flatMap { s -> dudosas(d, s, todos) } } },
        )
    }

    /** Deja en uso el programa `id`; devuelve los que cambian. */
    fun usar(id: String, programas: List<Programa>): List<Programa> =
        if (programas.none { it.id == id }) emptyList()
        else programas.filter { it.activo != (it.id == id) }.map { it.copy(activo = it.id == id) }

    private fun mismo(a: Ejercicio, b: Ejercicio) = a.archivado != true &&
        Variantes.normal(a.nombre) == Variantes.normal(b.nombre) &&
        a.corporal == b.corporal && a.anota == b.anota && a.clase == b.clase && Variantes.mismas(a.variantes, b.variantes)

    private fun dudosas(d: Plantilla, s: Slot, todos: Map<String, Ejercicio>): List<String> =
        (s.semanas ?: listOf(s.prescripcion)).filter { it.isNotBlank() }.distinct().mapNotNull { linea ->
            (Notacion.interpretar(linea) as? Resultado.Error)?.let { "${d.nombre}, ${todos.getValue(s.ejercicioId).nombre}: ${it.error}" }
        }
}
