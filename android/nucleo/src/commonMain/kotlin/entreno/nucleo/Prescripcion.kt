package entreno.nucleo

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * Lenguaje de prescripción: la notación del Excel, interpretada. Es el port de `src/lib/prescripcion.ts`
 * y la gramática se documenta allá; todo caso nuevo entra primero como test en la PWA y llega acá por
 * los vectores dorados.
 *
 *   línea      := grupo ( ("," | ";") grupo )*  [ "#" nota ]
 *   grupo      := elemento+                      (en cualquier orden)
 *   elemento   := series-reps | "@" objetivo | carga | extra
 *   variantes  := ( ["sin"] palabra )*           (solo al final del grupo)
 *
 * Las reglas de la PWA son regex con la flag `y` (sticky): acá cada una se prueba con `matchAt` en la
 * posición actual, en el mismo orden.
 */

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("tipo")
sealed interface Carga {
    val valor: Double

    @Serializable @SerialName("pct")
    data class Pct(override val valor: Double, val base: Base) : Carga

    @Serializable @SerialName("rel")
    data class Rel(override val valor: Double) : Carga

    @Serializable @SerialName("kg")
    data class Kg(override val valor: Double) : Carga

    @Serializable
    enum class Base { @SerialName("dia") DIA, @SerialName("ref") REF }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("tipo")
sealed interface Extra {
    @Serializable @SerialName("myo")
    data class Myo(val series: Int, val reps: Int) : Extra

    @Serializable @SerialName("drop")
    data class Drop(val veces: Int, val pct: Double) : Extra

    @Serializable @SerialName("cluster")
    data class Cluster(val pausa: Int) : Extra

    /** Series con la carga bajada un `pct` hasta perder ese porcentaje ([entreno.nucleo.Fatiga]). */
    @Serializable @SerialName("fatiga")
    data class Fatiga(val pct: Double, val max: Int = entreno.nucleo.Fatiga.MAX) : Extra
}

@Serializable
data class Grupo(
    val series: Int = 1,
    /** null = AMRAP */
    val reps: Rango? = null,
    /** "8+": al menos 8 */
    val alMenos: Boolean = false,
    /** AMRAP con tiempo, en segundos: se registra el total de repeticiones. */
    val tiempo: Int? = null,
    /** Isométrica: `reps` son segundos sosteniendo la posición, no repeticiones. */
    val segundos: Boolean? = null,
    val rpe: Rango? = null,
    val carga: Carga? = null,
    val extra: Extra? = null,
    /** Variantes que este grupo suma a las del ejercicio, en su forma canónica. */
    val variantes: List<String>? = null,
    /** Variantes del ejercicio que este grupo quita. */
    val sin: List<String>? = null,
    val texto: String,
)

@Serializable
data class Prescripcion(val grupos: List<Grupo>, val nota: String?)

sealed interface Resultado {
    data class Ok(val valor: Prescripcion) : Resultado
    data class Error(val error: String) : Resultado
}

enum class Rol(val texto: String) { TOP("top"), BACKOFF("back-off"), SERIES("series") }

object Notacion {
    private fun num(s: String) = s.replaceFirst(',', '.').toDouble()
    private fun rango(a: String, b: String?) = Rango(num(a), num(b ?: a))

    private const val D = """\d+(?:[.,]\d+)?"""
    private val I = setOf(RegexOption.IGNORE_CASE)
    // El segundo número de un rango no puede ser una carga: en "3x5 -10%", el "-10%" es relativo al top.
    private const val NO_CARGA = """(?![\d]|[.,]\d|\s*(?:%|kg))"""

    // La "s" de los segundos sostenidos; "5 sin cinto" no la tiene.
    private const val SEG = """(?:\s*(s)(?:eg)?(?![a-záéíóúñ]))?"""

    private enum class Tipo { MYO, DROP, CLUSTER, FATIGA, SERIES, ARROBA, REL, PCT, KG, TIEMPO, AMRAP, NUMERO }

    // Las alternativas se prueban en este orden en cada posición.
    private val REGLAS = listOf(
        Regex("""\+myo\s*(\d+)\s*x\s*(\d+)""", I) to Tipo.MYO,
        Regex("""\+drop\s*(\d+)\s*x\s*-?($D)\s*%""", I) to Tipo.DROP,
        Regex("""\+cluster\s*(\d+)\s*s?""", I) to Tipo.CLUSTER,
        Regex("""\+fatiga\s*($D)\s*%(?:\s*max\s*(\d+))?""", I) to Tipo.FATIGA,
        Regex("""(\d+)?\s*x\s*(?:(amrap)|(\d+)(?:\s*-\s*(\d+)$NO_CARGA)?$SEG(\+)?)""", I) to Tipo.SERIES,
        Regex("""@""") to Tipo.ARROBA,
        Regex("""([+-])\s*($D)\s*%""") to Tipo.REL,
        Regex("""($D)\s*%\s*(ref)?""", I) to Tipo.PCT,
        Regex("""($D)\s*kg""", I) to Tipo.KG,
        Regex("""(\d+)\s*min\s*amrap""", I) to Tipo.TIEMPO,
        Regex("""amrap""", I) to Tipo.AMRAP,
        Regex("""($D)(?:\s*-\s*($D)$NO_CARGA)?$SEG(\+)?""", I) to Tipo.NUMERO,
    )

    private fun MatchResult.g(i: Int): String? = groups[i]?.value

    private fun cargaDe(tipo: Tipo, m: MatchResult): Carga? = when (tipo) {
        Tipo.REL -> Carga.Rel((if (m.g(1) == "-") -1 else 1) * num(m.g(2)!!))
        Tipo.PCT -> Carga.Pct(num(m.g(1)!!), if (m.g(2) != null) Carga.Base.REF else Carga.Base.DIA)
        Tipo.KG -> Carga.Kg(num(m.g(1)!!))
        else -> null
    }

    private sealed interface Paso {
        data class Bien(val g: Grupo) : Paso
        data class Mal(val error: String) : Paso
    }

    private const val VARIANTE =
        """(sin\s+)?(cinto|cinturón|cinturon|pines|bloques|pausa|tempo\s*\d+(?:-\d+)+|barra\s+alta|barra\s+baja|agarre\s+cerrado)(?![a-záéíóúñ])"""
    private val PRIMERA_VARIANTE = Regex("(?<![a-záéíóúñ])$VARIANTE", I)
    private val OTRA_VARIANTE = Regex("\\s*$VARIANTE", I)

    private class Partes(val resto: String, val variantes: List<String>, val sin: List<String>, val error: String? = null)

    /** Separa las variantes del final del grupo. Si después de la primera hay otra cosa, es un error. */
    private fun partirVariantes(texto: String): Partes {
        val inicio = PRIMERA_VARIANTE.find(texto) ?: return Partes(texto, emptyList(), emptyList())
        val variantes = mutableListOf<String>()
        val sin = mutableListOf<String>()
        var i = inicio.range.first
        while (i < texto.length) {
            val m = OTRA_VARIANTE.matchAt(texto, i)
                ?: return Partes("", variantes, sin, "no entiendo \"${texto.substring(i).trim()}\": las variantes van al final del grupo")
            val v = Variantes.normal(
                m.g(2)!!.replace(Regex("^cinturon$", RegexOption.IGNORE_CASE), "cinturón").replace(Regex("^tempo\\s*", RegexOption.IGNORE_CASE), "tempo "),
            )
            (if (m.g(1) != null) sin else variantes).add(v)
            i = m.range.last + 1
        }
        return Partes(texto.substring(0, inicio.range.first), variantes, sin)
    }

    private fun grupo(texto: String): Paso {
        var g = Grupo(texto = texto)
        var tieneReps = false
        var tieneSeries = false
        var trasArroba = false
        var i = 0
        val partes = partirVariantes(texto)
        partes.error?.let { return Paso.Mal(it) }
        g = g.copy(variantes = partes.variantes.ifEmpty { null }, sin = partes.sin.ifEmpty { null })
        val cuerpo = partes.resto.trimEnd()

        while (i < cuerpo.length) {
            if (cuerpo[i].isWhitespace()) {
                i++
                continue
            }
            var hecho = false
            for ((re, tipo) in REGLAS) {
                val m = re.matchAt(cuerpo, i) ?: continue
                val todo = m.value

                if (trasArroba) {
                    // Después de "@" solo vale un objetivo: carga o RPE.
                    val c = cargaDe(tipo, m)
                    if (c != null) g = g.copy(carga = c)
                    else if (tipo == Tipo.NUMERO && m.g(3) == null && m.g(4) == null) g = g.copy(rpe = rango(m.g(1)!!, m.g(2)))
                    else return Paso.Mal("después de \"@\" va un RPE o una carga, no \"$todo\"")
                    trasArroba = false
                } else when (tipo) {
                    Tipo.ARROBA -> trasArroba = true
                    Tipo.SERIES -> {
                        if (tieneSeries || tieneReps) return Paso.Mal("repeticiones duplicadas en \"$texto\"")
                        tieneSeries = true
                        tieneReps = true
                        m.g(1)?.let { g = g.copy(series = it.toInt()) }
                        g = if (m.g(2) != null) g.copy(reps = null)
                        else g.copy(reps = rango(m.g(3)!!, m.g(4)), segundos = if (m.g(5) != null) true else null, alMenos = m.g(6) != null)
                    }
                    Tipo.NUMERO -> {
                        if (tieneReps) return Paso.Mal("no sé qué es \"$todo\" en \"$texto\"")
                        tieneReps = true
                        g = g.copy(reps = rango(m.g(1)!!, m.g(2)), segundos = if (m.g(3) != null) true else null, alMenos = m.g(4) != null)
                    }
                    Tipo.TIEMPO -> {
                        if (tieneReps) return Paso.Mal("repeticiones duplicadas en \"$texto\"")
                        tieneReps = true
                        g = g.copy(reps = null, tiempo = m.g(1)!!.toInt() * 60)
                    }
                    Tipo.AMRAP -> {
                        if (tieneReps) return Paso.Mal("repeticiones duplicadas en \"$texto\"")
                        tieneReps = true
                        g = g.copy(reps = null)
                    }
                    Tipo.MYO -> g = g.copy(extra = Extra.Myo(m.g(1)!!.toInt(), m.g(2)!!.toInt()))
                    Tipo.DROP -> g = g.copy(extra = Extra.Drop(m.g(1)!!.toInt(), num(m.g(2)!!)))
                    Tipo.CLUSTER -> g = g.copy(extra = Extra.Cluster(m.g(1)!!.toInt()))
                    Tipo.FATIGA -> g = g.copy(extra = Extra.Fatiga(num(m.g(1)!!), m.g(2)?.toInt() ?: Fatiga.MAX))
                    else -> {
                        val c = cargaDe(tipo, m) ?: return Paso.Mal("no sé qué es \"$todo\"")
                        if (g.carga != null) return Paso.Mal("dos cargas en \"$texto\"")
                        g = g.copy(carga = c)
                    }
                }
                i = m.range.last + 1
                hecho = true
                break
            }
            if (!hecho) return Paso.Mal("no entiendo \"${cuerpo.substring(i)}\"")
        }

        if (trasArroba) return Paso.Mal("falta el objetivo después de \"@\" en \"$texto\"")
        if (!tieneReps) return Paso.Mal("faltan las repeticiones en \"$texto\"")
        if (g.segundos == true && g.extra != null) return Paso.Mal("una serie en segundos no lleva técnica: \"$texto\"")
        if (g.segundos == true && g.carga is Carga.Pct) return Paso.Mal("una serie en segundos no tiene e1RM: la carga va en kilos en \"$texto\"")
        val f = g.extra
        if (f is Extra.Fatiga) {
            if (g.reps == null || g.rpe == null) return Paso.Mal("por fatiga hacen falta repeticiones y RPE, como \"x5@8 +fatiga 5%\"")
            if (f.pct <= 0 || f.pct > 30 || f.max < 1) return Paso.Mal("la fatiga va de 0 a 30 % y con al menos una serie en \"$texto\"")
        }
        if (g.series < 1) return Paso.Mal("cero series en \"$texto\"")
        val r = g.reps
        if (r != null && r.min > r.max) return Paso.Mal("rango de reps al revés en \"$texto\"")
        val e = g.rpe
        if (e != null && (e.min > e.max || e.max > 10)) return Paso.Mal("RPE fuera de escala en \"$texto\"")
        return Paso.Bien(g)
    }

    private val SEPARADOR = Regex(""";|,(?!\d)""")

    fun interpretar(linea: String): Resultado {
        val partes = linea.split('#')
        val cuerpo = partes[0]
        val nota = if (partes.size > 1) partes.drop(1).joinToString("#").trim().ifEmpty { null } else null
        val trozos = cuerpo.split(SEPARADOR).map { it.trim() }.filter { it.isNotEmpty() }
        if (trozos.isEmpty()) return Resultado.Error("prescripción vacía")

        val grupos = mutableListOf<Grupo>()
        for (t in trozos) {
            when (val g = grupo(t)) {
                is Paso.Mal -> return Resultado.Error(g.error)
                is Paso.Bien -> grupos += g.g
            }
        }
        if (grupos[0].carga is Carga.Rel) return Resultado.Error("una carga relativa necesita un top antes")
        return Resultado.Ok(Prescripcion(grupos, nota))
    }

    /** El rol de un grupo dentro de la línea: el primero es el top si después vienen back-offs. */
    fun rol(p: Prescripcion, i: Int): Rol {
        if (p.grupos.size == 1) return Rol.SERIES
        // Una segunda ronda al fallo o con técnica no es una back-off.
        if (i > 0 && (p.grupos[i].reps == null || p.grupos[i].extra != null)) return Rol.SERIES
        return if (i == 0) Rol.TOP else Rol.BACKOFF
    }

    fun fmtRango(r: Rango) = if (r.min == r.max) fmt(r.min) else "${fmt(r.min)}–${fmt(r.max)}"

    fun textoReps(reps: Rango?, alMenos: Boolean, tiempo: Int?, segundos: Boolean? = null): String {
        if (tiempo != null && tiempo != 0) return "AMRAP ${fmt(tiempo / 60.0)} min"
        return if (reps != null) fmtRango(reps) + (if (segundos == true) " s" else "") + (if (alMenos) "+" else "") else "AMRAP"
    }

    fun textoRpe(r: Rango?) = if (r != null) "@" + fmtRango(r) else ""

    fun textoCarga(c: Carga?): String = when (c) {
        null -> ""
        is Carga.Kg -> "${fmt(c.valor)} kg"
        is Carga.Rel -> "${if (c.valor > 0) "+" else "−"}${fmt(kotlin.math.abs(c.valor))} % del top"
        is Carga.Pct -> "${fmt(c.valor)} %${if (c.base == Carga.Base.REF) " ref" else ""}"
    }

    /** Descripción legible de un grupo, para la vista previa del editor. */
    fun describir(g: Grupo): String {
        val partes = mutableListOf("${g.series} × ${textoReps(g.reps, g.alMenos, g.tiempo, g.segundos)}")
        if (g.rpe != null) partes += textoRpe(g.rpe)
        if (g.carga != null) partes += textoCarga(g.carga)
        when (val x = g.extra) {
            is Extra.Myo -> partes += "+ myo ${x.series} × ${x.reps}"
            is Extra.Drop -> partes += "+ ${x.veces} drops de −${fmt(x.pct)} %"
            is Extra.Cluster -> partes += "cluster, ${x.pausa} s"
            is Extra.Fatiga -> partes += "+ fatiga ${fmt(x.pct)} % (máximo ${x.max})"
            null -> {}
        }
        partes += g.variantes.orEmpty()
        partes += g.sin.orEmpty().map { "sin $it" }
        return partes.joinToString(" ")
    }
}

/** Un número como lo escribe `String(n)` de JavaScript, con coma decimal: 62.5 → "62,5", 8.0 → "8". */
fun fmt(n: Double): String = jsNum(n).replace('.', ',')

/** `String(n)` de JavaScript para los números que usa la app (sin notación exponencial). */
fun jsNum(n: Double): String {
    if (n == kotlin.math.floor(n) && kotlin.math.abs(n) < 1e15) return n.toLong().toString()
    return n.toString()
}
