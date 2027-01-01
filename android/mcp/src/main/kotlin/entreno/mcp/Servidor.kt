package entreno.mcp

import entreno.nucleo.ParaIA
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.*
import java.io.File
import java.io.PrintStream
import kotlin.system.exitProcess

/**
 * El protocolo MCP por stdio: un mensaje JSON-RPC por línea. Son cuatro métodos, así que va a mano y sin
 * SDK. Solo lee: ninguna herramienta escribe nada.
 */
class Servidor(private val registro: () -> Registro) {
    private class Parametro(val nombre: String, val tipo: String, val descripcion: String)

    private class Herramienta(val nombre: String, val descripcion: String, val parametros: List<Parametro>, val usar: (Registro, JsonObject) -> String)

    private val desde = Parametro("desde", "string", "Fecha aaaa-mm-dd desde la que mirar, inclusive.")

    private val herramientas = listOf(
        Herramienta(
            "resumen", "Panorama del entrenamiento: programa activo y qué toca, frecuencia, series por músculo, e1RM de cada ejercicio, señales de fatiga. Empezar por acá.",
            emptyList(),
        ) { r, _ -> Herramientas.resumen(r) },
        Herramienta(
            "sesiones", "Las sesiones de fuerza de un período, serie por serie, con lo pedido, lo hecho, el RPE y las notas, junto con guardias y chequeos. Sin fechas, las últimas 3 semanas.",
            listOf(desde, Parametro("hasta", "string", "Fecha aaaa-mm-dd hasta la que mirar, inclusive.")),
        ) { r, a -> Herramientas.sesiones(r, a.fecha("desde"), a.fecha("hasta")) },
        Herramienta(
            "ejercicio", "La historia de un ejercicio y de sus variantes: e1RM por sesión, mejor marca, desvíos de RPE y reps, y las últimas veces. Sin nombre, lista los registrados.",
            listOf(
                Parametro("nombre", "string", "Nombre o parte del nombre, p. ej. «banca»."),
                Parametro("ultimas", "integer", "Cuántas veces detallar (10 por defecto)."),
            ),
        ) { r, a -> Herramientas.ejercicio(r, a.texto("nombre"), (a.texto("ultimas")?.toIntOrNull() ?: 10).coerceIn(1, 100)) },
        Herramienta(
            "cardio", "Running y otro cardio: qué toca en la rotación, meta, tests de 2.400 m, progreso y el detalle de las salidas. Sin fecha, las salidas de las últimas 8 semanas.",
            listOf(desde),
        ) { r, a -> Herramientas.cardio(r, a.fecha("desde")) },
        Herramienta(
            "contexto", "Una línea por día con entrenamientos, guardias (horas de estrés y sueño) y cómo se amaneció. Para cruzar el rendimiento con lo que pasó alrededor. Sin fecha, las últimas 8 semanas.",
            listOf(desde),
        ) { r, a -> Herramientas.contexto(r, a.fecha("desde")) },
    )

    private fun JsonObject.texto(clave: String) = (this[clave] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.fecha(clave: String): String? = texto(clave)?.takeIf { it.isNotBlank() }?.let {
        requireNotNull(runCatching { LocalDate.parse(it).toString() }.getOrNull()) { "\"$clave\" tiene que ser una fecha aaaa-mm-dd, no «$it»." }
    }

    /** La respuesta a un mensaje, o null si no lleva (las notificaciones). */
    fun atender(linea: String): String? {
        val m = runCatching { Json.parseToJsonElement(linea) as JsonObject }.getOrNull()
            ?: return error(JsonNull, -32700, "No es JSON.")
        val id = m["id"] ?: return null
        val metodo = m.texto("method") ?: return null
        val params = m["params"] as? JsonObject ?: JsonObject(emptyMap())
        return when (metodo) {
            "initialize" -> ok(id, buildJsonObject {
                put("protocolVersion", params.texto("protocolVersion") ?: PROTOCOLO)
                putJsonObject("capabilities") { putJsonObject("tools") {} }
                putJsonObject("serverInfo") { put("name", "entreno"); put("version", "1") }
                put("instructions", INSTRUCCIONES)
            })
            "ping" -> ok(id, JsonObject(emptyMap()))
            "tools/list" -> ok(id, buildJsonObject { put("tools", JsonArray(herramientas.map(::describir))) })
            "tools/call" -> llamar(id, params)
            else -> error(id, -32601, "Método desconocido: $metodo")
        }
    }

    private fun describir(h: Herramienta) = buildJsonObject {
        put("name", h.nombre)
        put("description", h.descripcion)
        putJsonObject("inputSchema") {
            put("type", "object")
            putJsonObject("properties") {
                for (p in h.parametros) putJsonObject(p.nombre) { put("type", p.tipo); put("description", p.descripcion) }
            }
        }
        putJsonObject("annotations") { put("readOnlyHint", true); put("openWorldHint", false) }
    }

    private fun llamar(id: JsonElement, params: JsonObject): String {
        val h = herramientas.find { it.nombre == params.texto("name") } ?: return error(id, -32602, "No existe esa herramienta.")
        val argumentos = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        // El respaldo se lee en cada llamada: así una sesión recién cerrada aparece sin reiniciar nada.
        val (texto, fallo) = try {
            val r = registro()
            "${Herramientas.procedencia(r)}\n\n${h.usar(r, argumentos)}" to false
        } catch (e: Exception) {
            (e.message ?: e.javaClass.simpleName) to true
        }
        return ok(id, buildJsonObject {
            putJsonArray("content") { addJsonObject { put("type", "text"); put("text", texto) } }
            put("isError", fallo)
        })
    }

    private fun ok(id: JsonElement, resultado: JsonObject) =
        buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", resultado) }.toString()

    private fun error(id: JsonElement, codigo: Int, mensaje: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        putJsonObject("error") { put("code", codigo); put("message", mensaje) }
    }.toString()

    private companion object {
        const val PROTOCOLO = "2025-06-18"
        val INSTRUCCIONES = "Registro de entrenamiento de la app Entreno, de solo lectura. El e1RM, el volumen y los " +
            "desvíos ya vienen calculados como los muestra la app: no recalcularlos. Cada respuesta dice de cuándo " +
            "son los datos.\n\n" + ParaIA.CONVENCIONES
    }
}

/** El argumento, o `ENTRENO_RESPALDOS`, es la carpeta de respaldos (o un archivo suelto). */
fun main(args: Array<String>) {
    val ruta = args.firstOrNull() ?: System.getenv("ENTRENO_RESPALDOS")
    if (ruta == null) {
        System.err.println("Uso: entreno-mcp CARPETA_DE_RESPALDOS (o un archivo de respaldo)")
        exitProcess(2)
    }
    val donde = File(ruta)
    val servidor = Servidor { Registro.leer(donde) }
    // UTF-8 explícito: Claude Code puede lanzar el proceso sin locale.
    val salida = PrintStream(System.out, true, Charsets.UTF_8)
    System.`in`.bufferedReader(Charsets.UTF_8).forEachLine { linea ->
        if (linea.isNotBlank()) servidor.atender(linea)?.let { salida.println(it) }
    }
}
