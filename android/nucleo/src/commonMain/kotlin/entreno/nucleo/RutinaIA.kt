package entreno.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * El formato corto de rutina, el que escribe una IA: ejercicios por nombre y series en la notación. La app
 * completa el resto y lo convierte en una [Rutina] suelta. El pedido que lo explica está en [PedidoIA].
 */
object RutinaIA {
    const val FORMATO = "entreno-rutina"

    @Serializable
    data class Archivo(val formato: String, val nombre: String, val semanas: Int? = null, val dias: List<Dia>)

    @Serializable
    data class Dia(val nombre: String, val ejercicios: List<Linea>, @SerialName("dias_fijos") val fijos: List<Int>? = null)

    /** `nivel`, `tipo`, `anota`, `musculos` e `indicaciones` solo cuentan en un ejercicio que la app no conoce. */
    @Serializable
    data class Linea(
        val ejercicio: String,
        val series: String? = null,
        val semanas: List<String>? = null,
        val superserie: Boolean = false,
        val opcional: Boolean = false,
        val nivel: Nivel? = null,
        val tipo: Clase? = null,
        val anota: Medida? = null,
        val musculos: List<String>? = null,
        val indicaciones: String? = null,
    )

    /** `nuevos` son los ejercicios que no estaban ni en el teléfono ni en el catálogo. */
    data class Leida(val respaldo: Respaldo, val nuevos: List<String>)

    /** Todo lo que no se entendió, junto, para que se pueda corregir de una vez. */
    class Problemas(val lista: List<String>) : IllegalArgumentException(lista.joinToString("\n"))

    // Estricto a propósito: una clave mal escrita tiene que avisar y no perderse.
    private val estricto = Json { ignoreUnknownKeys = false }

    /** El JSON dentro de lo pegado, que puede venir con texto alrededor o en un bloque de código. */
    fun recortar(texto: String): String {
        val desde = texto.indexOf('{')
        val hasta = texto.lastIndexOf('}')
        if (desde < 0 || hasta < desde) throw Problemas(listOf("No hay ningún JSON en el texto."))
        return texto.substring(desde, hasta + 1)
    }

    fun es(texto: String) = "\"$FORMATO\"" in texto

    fun leer(texto: String, guardados: Map<String, Ejercicio>, id: () -> String): Leida {
        val a = try {
            estricto.decodeFromString(Archivo.serializer(), recortar(texto))
        } catch (x: Problemas) {
            throw x
        } catch (x: IllegalArgumentException) {
            throw Problemas(listOf("El JSON no se pudo leer: ${x.message?.lineSequence()?.first()}"))
        }
        val mal = mutableListOf<String>()
        if (a.formato != FORMATO) mal += "\"formato\" tiene que ser \"$FORMATO\"."
        if (a.nombre.isBlank()) mal += "La rutina no tiene nombre."
        if (a.dias.isEmpty()) mal += "La rutina no tiene días."
        val semanas = a.semanas ?: 1
        if (semanas !in 1..Periodizacion.MAX_SEMANAS) mal += "\"semanas\" va de 1 a ${Periodizacion.MAX_SEMANAS}."

        val usados = linkedMapOf<String, Ejercicio>()
        val nuevos = mutableListOf<String>()

        fun ejercicio(l: Linea): Ejercicio {
            val clave = Catalogo.llano(l.ejercicio)
            usados[clave]?.let { return it }
            val homonimos = guardados.values.filter { it.archivado != true && Catalogo.llano(it.nombre) == clave }
            val propio = homonimos.find { it.clase == l.tipo } ?: homonimos.singleOrNull()
            val delCatalogo = Catalogo.porNombre(l.ejercicio, l.tipo)
            val x = propio ?: delCatalogo?.let { guardados[it.id] ?: it } ?: run {
                nuevos += l.ejercicio.trim()
                val medida = l.anota ?: Catalogo.medida(l.tipo)
                val musculos = l.musculos.orEmpty().associate { m ->
                    val nombre = m.removeSuffix("½").trim()
                    if (nombre !in Catalogo.MUSCULOS) mal += "${l.ejercicio}: el músculo \"$nombre\" no está en la lista."
                    nombre to if (m.endsWith("½")) 0.5 else 1.0
                }
                Ejercicio(
                    id(), l.ejercicio.trim(), l.nivel ?: Nivel.ACCESORIO, null, emptyList(), medida != Medida.PESO, musculos, null,
                    clase = l.tipo, indicaciones = l.indicaciones, medida = medida,
                )
            }
            usados[clave] = x
            return x
        }

        val plantillas = a.dias.map { d ->
            if (d.ejercicios.isEmpty()) mal += "${d.nombre}: no tiene ejercicios."
            if (d.fijos.orEmpty().any { it !in 1..7 }) mal += "${d.nombre}: \"dias_fijos\" va de 1 (lunes) a 7 (domingo)."
            val slots = d.ejercicios.mapIndexed { i, l ->
                val donde = "${d.nombre}, ${l.ejercicio}"
                val lineas = l.semanas ?: listOfNotNull(l.series)
                if (l.ejercicio.isBlank()) mal += "${d.nombre}: hay un ejercicio sin nombre."
                if ((l.series == null) == (l.semanas == null)) mal += "$donde: va \"series\" o \"semanas\", una de las dos."
                if (l.semanas != null && l.semanas.size != semanas) mal += "$donde: \"semanas\" tiene ${l.semanas.size} líneas y la rutina dura $semanas."
                if (l.series?.isBlank() == true || l.semanas?.all { it.isBlank() } == true) mal += "$donde: no tiene series."
                for (linea in lineas.filter { it.isNotBlank() }.distinct()) {
                    (Notacion.interpretar(linea) as? Resultado.Error)?.let { mal += "$donde, \"$linea\": ${it.error}" }
                }
                Slot(
                    id(), ejercicio(l).id, lineas.firstOrNull().orEmpty(), l.superserie && i > 0,
                    opcional = l.opcional.takeIf { it }, semanas = l.semanas?.takeIf { semanas > 1 },
                )
            }
            Plantilla(id(), d.nombre.trim(), slots, dias = d.fijos?.distinct()?.sorted()?.ifEmpty { null })
        }
        if (mal.isNotEmpty()) throw Problemas(mal.distinct())

        val programa = Programa(
            id(), a.nombre.trim(), true, plantillas,
            semanas = semanas.takeIf { it > 1 },
            fijos = plantillas.any { it.dias != null }.takeIf { it },
        )
        return Leida(Respaldo("entreno", 1, ejercicios = usados.values.distinctBy { it.id }, programas = listOf(programa)), nuevos.distinct())
    }
}
