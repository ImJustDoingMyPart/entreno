package entreno.nucleo

/**
 * Parte una línea de prescripción en tramos para colorearla mientras se escribe (port de
 * `src/lib/resaltar.ts`). No valida: solo mira la forma, así que anda con la línea a medio escribir. Los
 * tramos juntos dan siempre la línea original, carácter por carácter.
 */
object Resaltar {
    enum class TipoTramo(val texto: String) { SERIES("series"), REPS("reps"), INTENSIDAD("intensidad"), NOTA("nota"), SIGNO("signo") }

    data class Tramo(val tipo: TipoTramo, val texto: String)

    private const val D = """\d+(?:[.,]\d+)?"""
    private val I = setOf(RegexOption.IGNORE_CASE)

    // Se prueban en este orden en cada posición.
    private val REGLAS = listOf(
        TipoTramo.NOTA to Regex("""#.*"""),
        // Las variantes van como las series, en el color del texto: así "tempo 0-0-2" no se lee como reps.
        TipoTramo.SERIES to Regex("""(?:sin\s+)?(?:cinto|cinturón|cinturon|pines|bloques|pausa|tempo(?:\s*\d+(?:-\d+)*)?|barra\s+alta|barra\s+baja|agarre\s+cerrado)""", I),
        TipoTramo.INTENSIDAD to Regex("""@(?:\s*$D(?:\s*-\s*$D)?(?:\s*(?:%(?:\s*ref)?|kg))?)?""", I),
        TipoTramo.INTENSIDAD to Regex("""(?:[+-]\s*)?$D\s*(?:%(?:\s*ref)?|kg)""", I),
        TipoTramo.SERIES to Regex("""\d+(?=\s*x)""", I),
        TipoTramo.REPS to Regex("""\d+\s*min\s*amrap|amrap|\d+(?:\s*-\s*\d+(?!\d|\s*(?:%|kg)))?(?:\s*s(?:eg)?(?![a-záéíóúñ]))?\+?""", I),
    )

    fun resaltar(linea: String): List<Tramo> {
        val out = mutableListOf<Tramo>()
        var i = 0
        while (i < linea.length) {
            val tramo = REGLAS.firstNotNullOfOrNull { (tipo, re) -> re.matchAt(linea, i)?.let { Tramo(tipo, it.value) } }
                ?: Tramo(TipoTramo.SIGNO, linea[i].toString())
            val ultimo = out.lastOrNull()
            if (tramo.tipo == TipoTramo.SIGNO && ultimo?.tipo == TipoTramo.SIGNO) out[out.lastIndex] = ultimo.copy(texto = ultimo.texto + tramo.texto)
            else out += tramo
            i += tramo.texto.length
        }
        return out
    }
}
