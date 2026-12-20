package entreno.nucleo

/** Armado de datos para los tests que vienen de vitest. */
internal fun prescripcion(linea: String): Prescripcion = when (val r = Notacion.interpretar(linea)) {
    is Resultado.Ok -> r.valor
    is Resultado.Error -> throw AssertionError("\"$linea\": ${r.error}")
}

internal fun ejercicio(
    id: String,
    nivel: Nivel = Nivel.BASICO,
    nombre: String = id,
    corporal: Boolean = false,
    e1rmRef: Double? = null,
    cargaFija: Double? = null,
    variantes: List<String> = emptyList(),
    padreId: String? = null,
) = Ejercicio(id, nombre, nivel, padreId, variantes, corporal, emptyMap(), e1rmRef, cargaFija)

internal val SIN_OBJETIVO = Objetivo(null, false, null, null, null)

internal fun serie(peso: Double?, reps: Int, rpe: Double?, grupo: Int = 0) = SerieRegistro(grupo, null, SIN_OBJETIVO, SerieHecha(peso, reps, rpe, 0))

internal fun sesion(
    items: List<ItemSesion>,
    id: String = "s",
    plantillaId: String = "d",
    inicio: Long = 1,
    fin: Long? = inicio + 1,
    pesoCorporal: Double? = null,
    programaId: String = "p",
    nombre: String = plantillaId,
) = Sesion(id, programaId, plantillaId, nombre, inicio, fin, pesoCorporal, "", items)

internal fun Sesion.conHecho(item: Int, serie: Int, h: SerieHecha) = copy(
    items = items.mapIndexed { i, it ->
        if (i != item) it else it.copy(series = it.series.mapIndexed { j, s -> if (j == serie) s.copy(hecho = h) else s })
    },
)
