package entreno.nucleo

import kotlinx.serialization.Serializable

/**
 * El camino de vuelta de [Notacion.interpretar], para el editor con botones: lo armado se guarda escrito,
 * igual que si se hubiera tipeado. Y la misma prescripción dicha en palabras, para las listas. Solo de la
 * app (la PWA edita texto), así que no lleva vector dorado; lo controla `EscrituraTest` yendo y volviendo.
 */
object Escritura {
    fun escribir(p: Prescripcion): String {
        val grupos = p.grupos.joinToString(", ") { grupo(it) }
        return if (p.nota != null) "$grupos # ${p.nota}" else grupos
    }

    fun grupo(g: Grupo): String {
        val partes = mutableListOf<String>()
        val t = g.tiempo
        val r = g.reps
        partes += when {
            t != null && t > 0 -> "${t / 60}min amrap"
            r == null -> "${g.series}xamrap"
            else -> "${g.series}x" + rango(r, "-") + (if (g.segundos == true) "s" else "") + (if (g.alMenos) "+" else "")
        }
        g.rpe?.let { partes[0] = partes[0] + "@" + rango(it, "-") }
        when (val c = g.carga) {
            null -> {}
            is Carga.Kg -> partes += "${fmt(c.valor)}kg"
            is Carga.Pct -> partes += "${fmt(c.valor)}%" + if (c.base == Carga.Base.REF) "ref" else ""
            is Carga.Rel -> partes += (if (c.valor > 0) "+" else "-") + "${fmt(kotlin.math.abs(c.valor))}%"
        }
        when (val x = g.extra) {
            null -> {}
            is Extra.Myo -> partes += "+myo ${x.series}x${x.reps}"
            is Extra.Drop -> partes += "+drop ${x.veces}x${fmt(x.pct)}%"
            is Extra.Cluster -> partes += "+cluster ${x.pausa}s"
            is Extra.Fatiga -> partes += "+fatiga ${fmt(x.pct)}%" + if (x.max != Fatiga.MAX) " max ${x.max}" else ""
        }
        partes += g.variantes.orEmpty()
        partes += g.sin.orEmpty().map { "sin $it" }
        return partes.joinToString(" ")
    }

    private fun rango(r: Rango, entre: String) = if (r.min == r.max) fmt(r.min) else fmt(r.min) + entre + fmt(r.max)

    private fun series(n: Int) = if (n == 1) "1 serie" else "$n series"

    private fun reps(g: Grupo): String {
        val t = g.tiempo
        val r = g.reps
        return when {
            t != null && t > 0 -> "las que salgan en ${t / 60} min"
            r == null -> "al fallo"
            // Una ronda larga se dice en minutos.
            g.segundos == true && r.min == r.max && r.min >= 120 && r.min % 60 == 0.0 -> "de ${fmt(r.min / 60)} minutos" + (if (g.alMenos) " o más" else "")
            else -> "de " + rango(r, " a ") + (if (g.segundos == true) " segundos" else "") + (if (g.alMenos) " o más" else "")
        }
    }

    /** "3 series de 8"; con `corto`, sin la palabra "series" (para el segundo grupo de una línea). */
    fun cuantas(g: Grupo, corto: Boolean = false): String {
        val cuantas = if (corto) "${g.series}" else series(g.series)
        return if (g.tiempo != null && g.tiempo > 0) reps(g) else "$cuantas ${reps(g)}"
    }

    fun peso(c: Carga?): String? = when (c) {
        null -> null
        is Carga.Kg -> "con ${fmt(c.valor)} kg"
        is Carga.Pct -> "al ${fmt(c.valor)} %" + if (c.base == Carga.Base.REF) " de tu referencia" else " del máximo de hoy"
        is Carga.Rel -> "${fmt(kotlin.math.abs(c.valor))} % ${if (c.valor < 0) "menos" else "más"} que la principal"
    }

    fun tecnica(x: Extra?): String? = when (x) {
        null -> null
        is Extra.Myo -> "con myo-reps"
        is Extra.Drop -> "con dropset"
        is Extra.Cluster -> "en cluster"
        is Extra.Fatiga -> "y más hasta ${fmt(x.pct)} % de fatiga"
    }

    fun variantes(g: Grupo): String? {
        val partes = listOfNotNull(
            g.variantes?.takeIf { it.isNotEmpty() }?.let { "con " + it.joinToString(" y ") },
            g.sin?.takeIf { it.isNotEmpty() }?.let { "sin " + it.joinToString(" ni ") },
        )
        return partes.joinToString(", ").ifEmpty { null }
    }

    /** La línea entera en palabras: "1 serie de 1 a 3 y 3 de 3 a 5". Lo que no se entiende se muestra escrito. */
    fun enPalabras(linea: String): String {
        val p = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor ?: return linea
        val partes = p.grupos.mapIndexed { i, g ->
            listOfNotNull(cuantas(g, corto = i > 0), peso(g.carga), tecnica(g.extra), variantes(g)).joinToString(", ")
        }
        return if (partes.size < 2) partes.joinToString() else partes.dropLast(1).joinToString(", ") + " y " + partes.last()
    }

    fun rpe(r: Rango?): String? = r?.let { "RPE " + rango(it, " a ") }

    /** La fila de un ejercicio en el día, un renglón por grupo: "3 series de 1 a 3 · RPE 7 a 9 · 160 kg". `kilos`, por grupo. */
    fun resumen(linea: String, kilos: Map<Int, Double> = emptyMap(), corporal: Boolean = false): String {
        val p = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor ?: return linea
        return p.grupos.mapIndexed { i, g ->
            val kg = kilos[i]?.takeIf { !(corporal && it == 0.0) }?.let { if (corporal) (if (it > 0) "+" else "") + "${fmt(it)}\u00a0kg" else "${fmt(it)}\u00a0kg" }
            listOfNotNull(cuantas(g), rpe(g.rpe), kg ?: peso(g.carga), tecnica(g.extra), variantes(g)).joinToString(" · ")
        }.joinToString("\n")
    }
}

/** Qué se puede poner en un ejercicio desde los botones. Lo apagado se muestra igual donde ya se usa. */
@Serializable
data class OpcionesPrograma(
    val rangos: Boolean = false,
    /** Al fallo, mínimo o por tiempo. */
    val fallo: Boolean = false,
    val kilos: Boolean = false,
    val porcentajes: Boolean = false,
    val tecnicas: Boolean = false,
    val superseries: Boolean = false,
    val salteables: Boolean = false,
    val variantes: Boolean = false,
    val texto: Boolean = false,
    /** Series con variantes distintas dentro de un ejercicio ([Mixtas]). Prenderla no cambia el nivel. */
    val mixtas: Boolean = false,
) {
    val nivel: NivelPrograma get() = NivelPrograma.entries.firstOrNull { it.opciones == copy(mixtas = false) } ?: NivelPrograma.PERSONALIZADO
}

enum class NivelPrograma(val opciones: OpcionesPrograma?) {
    INICIAL(OpcionesPrograma()),
    INTERMEDIO(OpcionesPrograma(rangos = true, kilos = true, superseries = true, salteables = true, variantes = true)),
    AVANZADO(OpcionesPrograma(true, true, true, true, true, true, true, true, true)),
    PERSONALIZADO(null),
}
