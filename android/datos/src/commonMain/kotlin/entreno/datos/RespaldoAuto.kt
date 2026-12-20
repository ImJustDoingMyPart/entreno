package entreno.datos

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** La carpeta elegida para el respaldo automático; en Android, un árbol del Storage Access Framework. */
interface Carpeta {
    fun nombres(): List<String>
    /** Crea el archivo; si falla, no deja uno a medias. */
    fun escribir(nombre: String, contenido: String)
    fun borrar(nombre: String)
}

/** Lo que Ajustes y Hoy muestran del respaldo automático. `ultimo` es el último que salió bien. */
data class EstadoRespaldo(val carpeta: String? = null, val ultimo: Long? = null, val error: String? = null)

/**
 * Un archivo por respaldo, con fecha y hora, y se conservan los últimos 30: los folders de Syncthing no
 * versionan y un respaldo roto se propagaría solo (PLAN-nativo.md, "Respaldo automático").
 */
object RespaldoAuto {
    const val CONSERVAR = 30

    /** Solo se borra lo que se llama así: las exportaciones a mano y lo demás de la carpeta no se tocan. */
    private val PROPIO = Regex("""entreno-auto-\d{4}-\d{2}-\d{2}_\d{6}\.json""")

    fun nombre(t: Long, zona: TimeZone): String {
        val f = Instant.fromEpochMilliseconds(t).toLocalDateTime(zona)
        fun dos(n: Int) = n.toString().padStart(2, '0')
        return "entreno-auto-${f.year}-${dos(f.month.number)}-${dos(f.day)}_${dos(f.hour)}${dos(f.minute)}${dos(f.second)}.json"
    }

    /** Escribe el respaldo y recién entonces borra los que sobran. */
    suspend fun escribir(d: Datos, carpeta: Carpeta, t: Long, zona: TimeZone) {
        val nuevo = nombre(t, zona)
        carpeta.escribir(nuevo, d.exportar(Instant.fromEpochMilliseconds(t).toString()).escribir())
        carpeta.nombres()
            .filter { PROPIO.matches(it) && it != nuevo }
            .sortedDescending()
            .drop(CONSERVAR - 1)
            .forEach(carpeta::borrar)
    }
}
