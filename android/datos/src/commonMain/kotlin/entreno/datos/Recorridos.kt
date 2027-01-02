package entreno.datos

import entreno.nucleo.Pista
import entreno.nucleo.PuntoPista
import java.io.File
import java.io.IOException

/**
 * Por dónde fue cada salida (PLAN-cardio.md, "Datos y privacidad"). Las coordenadas viven solo acá, en la
 * carpeta interna de la app: no entran en Room, en `Carrera` ni en el respaldo.
 *
 * La salida en curso va a `pista.jsonl`, en memoria y por tandas al disco. Al guardar la carrera pasa a
 * `recorridos/<id>.telefono`; lo que trae el FIT va a `recorridos/<id>.reloj`.
 *
 * Que no se pueda escribir (sin espacio) no corta la salida: los puntos siguen en memoria y se avisa por
 * `alFallar`, una vez hasta que se vuelva a poder.
 */
class Recorridos(carpeta: File, private val alFallar: (IOException) -> Unit = {}) {
    private val enCurso = File(carpeta, "pista.jsonl")
    private val guardados = File(carpeta, "recorridos")

    /** Null hasta que alguien la pide: después de una muerte del proceso se retoma del disco. */
    private var puntos: MutableList<PuntoPista>? = null
    private val sinBajar = mutableListOf<PuntoPista>()
    /** Guardada o descartada: un punto que llega tarde no vuelve a crear el archivo. */
    private var cerrada = false
    private var fallando = false

    private fun intentar(f: () -> Unit): Boolean = try {
        f()
        fallando = false
        true
    } catch (e: IOException) {
        if (!fallando) alFallar(e)
        fallando = true
        false
    }

    private fun cargados(): MutableList<PuntoPista> = puntos ?: run {
        val texto = if (enCurso.isFile) enCurso.readText() else ""
        // Un renglón cortado se cierra para no arruinar el que sigue.
        if (texto.isNotEmpty() && !texto.endsWith("\n")) intentar { enCurso.appendText("\n") }
        Pista.leer(texto).toMutableList().also { puntos = it }
    }

    @Synchronized
    fun empezar() {
        olvidar()
        cerrada = false
    }

    @Synchronized
    fun sumar(p: PuntoPista) {
        if (cerrada) return
        cargados() += p
        sinBajar += p
        if (sinBajar.size >= TANDA) bajar()
    }

    /** Escribe lo que falta: al cambiar de paso, al pausar y al parar la guía. */
    @Synchronized
    fun bajar() {
        if (sinBajar.isEmpty()) return
        if (intentar { enCurso.appendText(Pista.escribir(sinBajar)) }) sinBajar.clear()
    }

    /** La salida en curso. */
    @Synchronized
    fun pista(): List<PuntoPista> = if (cerrada) emptyList() else cargados().toList()

    /** La salida se guardó como la carrera `id`. */
    @Synchronized
    fun cerrar(id: String) {
        val p = pista()
        // Mudar el archivo de la salida no pide espacio: le falta, a lo sumo, la última tanda.
        if (p.isNotEmpty() && !intentar { escribir(archivo(id, TELEFONO), p) }) enCurso.renameTo(archivo(id, TELEFONO))
        olvidar()
    }

    @Synchronized
    fun descartar() = olvidar()

    private fun olvidar() {
        enCurso.delete()
        puntos = null
        sinBajar.clear()
        cerrada = true
    }

    @Synchronized
    fun guardarReloj(id: String, p: List<PuntoPista>): Boolean = p.isNotEmpty() && intentar { escribir(archivo(id, RELOJ), p) }

    /** El del reloj, que es el que registra la salida; si no hay, el del teléfono. Null sin ninguno. */
    @Synchronized
    fun leer(id: String): List<PuntoPista>? =
        listOf(RELOJ, TELEFONO).map { archivo(id, it) }.firstOrNull { it.exists() }?.let { Pista.leer(it.readText()) }

    @Synchronized
    fun borrar(id: String) {
        archivo(id, RELOJ).delete()
        archivo(id, TELEFONO).delete()
    }

    /**
     * Borra lo que ya no es de ninguna carrera (se importó un respaldo sin ella, o la app murió a mitad de una
     * escritura) y, sin una salida en curso, la pista que haya quedado.
     */
    @Synchronized
    fun limpiar(ids: List<String>, enMarcha: Boolean) {
        val quedan = ids.flatMap { listOf(archivo(it, RELOJ), archivo(it, TELEFONO)) }.toSet()
        guardados.listFiles()?.filter { it !in quedan }?.forEach { it.delete() }
        if (!enMarcha) olvidar()
    }

    private fun escribir(f: File, p: List<PuntoPista>) {
        guardados.mkdirs()
        val nuevo = File(guardados, f.name + ".nuevo")
        nuevo.writeText(Pista.escribir(p))
        nuevo.renameTo(f)
    }

    /** El id puede venir de un respaldo: no se deja que nombre otra carpeta ni pase el largo de un nombre. */
    private fun archivo(id: String, fuente: String) = File(guardados, id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(LARGO_ID) + "." + fuente)

    private companion object {
        /** A un punto por segundo, una escritura cada 15 s. */
        const val TANDA = 15
        const val LARGO_ID = 100
        const val TELEFONO = "telefono"
        const val RELOJ = "reloj"
    }
}
