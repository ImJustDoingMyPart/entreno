package entreno.nucleo

/** Lo que las pantallas de Cardio muestran de un guion y de las salidas: renglones, duraciones y nombres. */
object Cardio {
    /** "2 min", "2:20", "20 s". */
    fun duracion(seg: Int): String = when {
        seg < 60 -> "$seg s"
        seg % 60 == 0 -> "${seg / 60} min"
        else -> Formato.reloj(seg.toDouble())
    }

    /** "unos 35 min", redondeado al minuto. */
    fun aproximado(seg: Int): String = "unos ${jsRound(seg / 60.0).toInt()} min"

    /** Segundos de un plano sin contar los pasos abiertos. */
    fun total(plano: List<PasoPlano>): Int = plano.sumOf { it.segundos ?: 0 }

    fun titulo(p: PasoPlano): String = p.paso.nombre + (p.numero?.let { " $it de ${p.total}" } ?: "")

    /** "2:20 · 10,3 km/h · RPE 7 · 172 ppm", o lo que tenga el paso. */
    fun detalle(p: Paso, conDuracion: Boolean = true): String = listOfNotNull(
        when (val f = p.fin) {
            is Fin.Tiempo -> duracion(f.segundos).takeIf { conDuracion }
            Fin.Abierto -> "lo terminás vos"
            is Fin.Distancia -> "${Formato.kg(f.metros.toDouble())} m, con el GPS"
        },
        p.kmh?.let { "${fmt(it)} km/h" },
        p.rpe?.let { "RPE ${fmt(it)}" },
        p.texto?.takeIf { it.isNotBlank() },
        p.cadencia?.let { "$it ppm" },
    ).joinToString(" · ")

    data class Renglon(val titulo: String, val detalle: String)

    /** Un renglón por bloque, como en la lámina de "Antes": la repetición va en uno solo. */
    fun renglones(g: Guion): List<Renglon> = g.bloques.map { b ->
        when (b) {
            is Paso -> Renglon(b.nombre, detalle(b))
            is Repetir -> Renglon(
                "${b.veces} × " + b.pasos.joinToString(" y ") { it.nombre.lowercase() },
                b.pasos.joinToString(" / ") { detalle(it) },
            )
        }
    }

    /** Los pasos que se corren: los tramos que cuentan y los que van por RPE. Ahí suena el metrónomo. */
    private fun seCorre(p: Paso) = p.cuenta || p.rpe != null

    /** El metrónomo en los pasos que se corren; null lo saca de todos. */
    fun conCadencia(g: Guion, ppm: Int?): Guion {
        fun poner(p: Paso) = if (seCorre(p) || ppm == null) p.copy(cadencia = ppm) else p
        return g.copy(bloques = g.bloques.map { b ->
            when (b) {
                is Paso -> poner(b)
                is Repetir -> b.copy(pasos = b.pasos.map(::poner))
            }
        })
    }

    /** Lo que sigue después del paso `i`, sin las llegadas: para "Sigue" en la salida en curso. */
    fun siguientes(plano: List<PasoPlano>, i: Int, cuantos: Int): List<PasoPlano> =
        plano.drop(i + 1).filter { !it.llegada }.take(cuantos)

    /** La carrera más reciente primero; a igual fecha, la última guardada. */
    fun recientes(carreras: List<Carrera>): List<Carrera> = carreras.withIndex()
        .sortedWith(compareByDescending<IndexedValue<Carrera>> { it.value.fecha }.thenByDescending { it.index })
        .map { it.value }

    /** La velocidad con la que terminó el último umbral en cinta: ahí arranca el próximo. */
    fun velocidadUmbral(carreras: List<Carrera>): Double? = recientes(carreras)
        .firstOrNull { it.tipo == TipoCarrera.UMBRAL && it.lugar == Lugar.CINTA && it.velocidad != null }?.velocidad

    val NOMBRES = mapOf(
        TipoCarrera.LARGA to "Larga",
        TipoCarrera.ESPECIFICA to "Específica",
        TipoCarrera.FACIL to "Fácil",
        TipoCarrera.UMBRAL to "Umbral",
        TipoCarrera.TEST to "Test",
        TipoCarrera.CALIDAD to "Calidad",
        TipoCarrera.LIBRE to "Libre",
    )

    val DEPORTES = mapOf(Deporte.CORRER to "Correr", Deporte.CAMINAR to "Caminar", Deporte.BICI to "Bici", Deporte.OTRO to "Otro")

    /** Cómo se nombra una carrera en una lista: el tipo, o el deporte si no es correr. */
    fun nombre(c: Carrera): String =
        if (c.deporte != null && c.deporte != Deporte.CORRER) DEPORTES.getValue(c.deporte) else NOMBRES.getValue(c.tipo)

    /** "6,2 km", con hasta dos decimales. */
    fun km(metros: Double): String = "${Formato.kg(jsRound(metros / 10) / 100)} km"
}
