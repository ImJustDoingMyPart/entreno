package entreno.mcp

import entreno.nucleo.*
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File

/** Un respaldo leído, con lo que las herramientas necesitan a mano. */
class Registro(val respaldo: Respaldo, val archivo: String, val ahora: Long, val zona: TimeZone) {
    val hoy = Calculos.diaLocal(ahora, zona)
    val ejercicios: Map<String, Ejercicio> = respaldo.ejercicios.associateBy { it.id }
    val sesiones = Calculos.cerradas(respaldo.sesiones)
    val programa = respaldo.programas.find { it.activo }

    private fun ajuste(clave: String) = respaldo.ajustes.find { it.clave == clave }?.valor

    val ajustes = ajustesDe(ajuste("ajustes"))
    val saltos = ajuste("saltos")?.let { json.decodeFromJsonElement(ListSerializer(Salto.serializer()), it) }.orEmpty()
    val saltosCarrera = ajuste("saltosCarrera")?.let { json.decodeFromJsonElement(ListSerializer(SaltoCarrera.serializer()), it) }.orEmpty()
    val meta = ajuste("metaCardio")?.let { json.decodeFromJsonElement<MetaCardio>(it) }

    companion object {
        private val NOMBRE = Regex("""entreno-(auto-)?.*\.json""")

        /**
         * El respaldo más nuevo de la carpeta, según cuándo se exportó y no según su nombre: Syncthing
         * puede traerlos en cualquier orden, y uno a medias o en conflicto no tapa al anterior.
         */
        fun leer(donde: File, ahora: Long = System.currentTimeMillis(), zona: TimeZone = TimeZone.currentSystemDefault()): Registro {
            val candidatos = if (donde.isFile) listOf(donde)
            else donde.listFiles { f -> f.isFile && NOMBRE.matches(f.name) && "sync-conflict" !in f.name }.orEmpty().toList()
            require(candidatos.isNotEmpty()) {
                "No hay ningún respaldo en $donde. En el teléfono: Entreno → Ajustes → Respaldo automático, elegir la carpeta " +
                    "que llega ahí y tocar «Respaldar ahora»."
            }
            val leidos = candidatos.mapNotNull { f -> runCatching { f to Respaldo.leer(f.readText()) }.getOrNull() }
            require(leidos.isNotEmpty()) { "Ningún archivo de $donde se pudo leer como respaldo de Entreno." }
            val (archivo, respaldo) = leidos.maxBy { (f, r) -> r.exportado ?: f.name }
            return Registro(respaldo, archivo.name, ahora, zona)
        }
    }
}
