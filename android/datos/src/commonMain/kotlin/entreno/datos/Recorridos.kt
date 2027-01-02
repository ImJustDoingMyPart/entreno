package entreno.datos

import entreno.nucleo.Pista
import entreno.nucleo.PuntoPista
import java.io.File

/**
 * Por dónde fue cada salida (PLAN-cardio.md, "Datos y privacidad"). Las coordenadas viven solo acá, en la
 * carpeta interna de la app: no entran en Room, en `Carrera` ni en el respaldo.
 *
 * La salida en curso va a `pista.jsonl`, en memoria y por tandas al disco. Al guardar la carrera pasa a
 * `recorridos/<id>.telefono`; lo que trae el FIT va a `recorridos/<id>.reloj`.
 */
class Recorridos(carpeta: File) {
    private val enCurso = File(carpeta, "pista.jsonl")
    private val guardados = File(carpeta, "recorridos")

    /** Null hasta que alguien la pide: después de una muerte del proceso se retoma del disco. */
    private var puntos: MutableList<PuntoPista>? = null
    private val sinBajar = mutableListOf<PuntoPista>()
    /** Guardada o descartada: un punto que llega tarde no vuelve a crear el archivo. */
    private var cerrada = false

    private fun cargados(): MutableList<PuntoPista> = puntos ?: run {
        val texto = if (enCurso.exists()) enCurso.readText() else ""
        // Un renglón cortado se cierra para no arruinar el que sigue.
        if (texto.isNotEmpty() && !texto.endsWith("\n")) enCurso.appendText("\n")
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
        enCurso.appendText(Pista.escribir(sinBajar))
        sinBajar.clear()
    }

    /** La salida en curso. */
    @Synchronized
    fun pista(): List<PuntoPista> = if (cerrada) emptyList() else cargados().toList()

    /** La salida se guardó como la carrera `id`. */
    @Synchronized
    fun cerrar(id: String) {
        val p = pista()
        if (p.isNotEmpty()) escribir(archivo(id, TELEFONO), p)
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
    fun guardarReloj(id: String, p: List<PuntoPista>) {
        if (p.isNotEmpty()) escribir(archivo(id, RELOJ), p)
    }

    /** El del reloj, que es el que registra la salida; si no hay, el del teléfono. Null sin ninguno. */
    @Synchronized
    fun leer(id: String): List<PuntoPista>? =
        listOf(RELOJ, TELEFONO).map { archivo(id, it) }.firstOrNull { it.exists() }?.let { Pista.leer(it.readText()) }

    @Synchronized
    fun borrar(id: String) {
        archivo(id, RELOJ).delete()
        archivo(id, TELEFONO).delete()
    }

    private fun escribir(f: File, p: List<PuntoPista>) {
        guardados.mkdirs()
        val nuevo = File(guardados, f.name + ".nuevo")
        nuevo.writeText(Pista.escribir(p))
        nuevo.renameTo(f)
    }

    /** El id puede venir de un respaldo: no se deja que nombre otra carpeta. */
    private fun archivo(id: String, fuente: String) = File(guardados, id.replace(Regex("[^A-Za-z0-9_-]"), "_") + "." + fuente)

    private companion object {
        /** A un punto por segundo, una escritura cada 15 s. */
        const val TANDA = 15
        const val TELEFONO = "telefono"
        const val RELOJ = "reloj"
    }
}
