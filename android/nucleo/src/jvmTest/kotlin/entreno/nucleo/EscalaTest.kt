package entreno.nucleo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * El control de la escala de la interfaz (PLAN-nativo.md, "Control"): fuera de `ui/tema/` no se escribe
 * un `.dp`, un `.sp` ni un `Color(0x…)`, y ninguna pieza ni pantalla importa Material. Vive acá porque
 * `:pantallas` compila solo para Android y este test corre en la JVM; lee los fuentes como texto.
 */
class EscalaTest {
    private val raiz = File("../pantallas/src").canonicalFile
    private val sueltos = Regex("""\d(\.\d+)?\.(dp|sp)\b|Color\(0x""")
    private val material = Regex("""import androidx\.compose\.material3?\.""")

    private val movimiento = Regex("""\b(tween|spring|snap|keyframes|CubicBezierEasing)\s*(<[^>]*>)?\(""")

    private fun fuentes() = raiz.walkTopDown().filter { it.extension == "kt" }.toList()

    @Test
    fun hayFuentes() = assertTrue(fuentes().size > 3, "no encontré los fuentes de :pantallas en $raiz")

    @Test
    fun sinValoresSueltos() {
        val malos = fuentes().filter { "/ui/tema/" !in it.path }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l -> if (sueltos.containsMatchIn(l.substringBefore("//"))) "${f.relativeTo(raiz)}:${i + 1}: ${l.trim()}" else null }
        }
        if (malos.isNotEmpty()) fail("valores sueltos fuera de ui/tema (van como token en Escala.kt):\n" + malos.joinToString("\n"))
    }

    /** Las duraciones y curvas son de la escala: una animación nueva sale de `Mov`. */
    @Test
    fun sinMovimientoSuelto() {
        val malos = fuentes().filter { "/ui/tema/" !in it.path }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l -> if (movimiento.containsMatchIn(l.substringBefore("//"))) "${f.relativeTo(raiz)}:${i + 1}: ${l.trim()}" else null }
        }
        if (malos.isNotEmpty()) fail("animaciones armadas fuera de ui/tema (van en Movimiento.kt):\n" + malos.joinToString("\n"))
    }

    @Test
    fun sinMaterial() {
        val malos = fuentes().filter { f -> f.readLines().any { material.containsMatchIn(it) } }
        if (malos.isNotEmpty()) fail("estas usan Material en vez de las piezas de ui/piezas:\n" + malos.joinToString("\n") { it.relativeTo(raiz).path })
    }
}
