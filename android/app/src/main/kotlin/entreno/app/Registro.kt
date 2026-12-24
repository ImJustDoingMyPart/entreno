package entreno.app

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * El registro de la puerta técnica de la etapa 2 (PLAN-nativo.md): una línea JSON por evento.
 *
 * - `programado`: se programó la alarma de un descanso (`fin`, en ms).
 * - `sono`: sonó la alarma (`fin` programado, `ahora`, `atraso` en ms, `bloqueada`, `pantalla`).
 * - `aviso`: con qué se avisó ese fin: `app` (el play estaba a la vista y pitó la app) o `notificacion`.
 * - `cancelado`: se canceló una alarma antes de vencer (`faltaban` ms, `motivo`: "sin descanso" es
 *   "Listo" o una serie registrada; "sin sesión", el cierre; "reemplazado", ±30 s o un descanso nuevo).
 * - `anotar`: se confirmó una serie desde la notificación (`bloqueada` al recibirla, `rpe`, `guardada`,
 *   `error`). Si el sistema hubiera pedido desbloquear, llegaría ya desbloqueada: `bloqueada: true` es la
 *   prueba de que se anotó sin desbloquear.
 * - `frase`, `voz`, `voz-callada`, `retomada`: la guía de voz de Cardio. `voz` es cuando el teléfono
 *   empezó a decir la frase `id`, con `desvio` en ms respecto de la hora en que tocaba (`prevista`).
 * - `reiniciada`, `voz-sin-servicio`, `pausa-olvidada`: el sistema reinició la guía, no la dejó arrancar, o
 *   la guía se apagó por una pausa de 30 minutos.
 *
 * Se baja con `adb pull /sdcard/Android/data/ar.entreno.prueba/files/registro.jsonl`.
 */
class Registro(val archivo: File) {
    @Synchronized
    fun anotar(evento: String, vararg campos: Pair<String, Any?>) {
        val m = mutableMapOf<String, kotlinx.serialization.json.JsonElement>("evento" to JsonPrimitive(evento), "t" to JsonPrimitive(System.currentTimeMillis()))
        for ((k, v) in campos) m[k] = when (v) {
            null -> kotlinx.serialization.json.JsonNull
            is Number -> JsonPrimitive(v)
            is Boolean -> JsonPrimitive(v)
            else -> JsonPrimitive(v.toString())
        }
        runCatching { archivo.appendText(JsonObject(m).toString() + "\n") }
    }
}
