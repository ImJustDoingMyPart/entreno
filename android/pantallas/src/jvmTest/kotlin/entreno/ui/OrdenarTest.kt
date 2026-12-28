package entreno.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.ListaOrdenable
import entreno.ui.piezas.destino
import entreno.ui.tema.ConTema
import kotlin.test.Test
import kotlin.test.assertEquals

class OrdenarTest {
    @Test
    fun pasaAlCruzarLaMitad() {
        val altos = listOf(100, 60, 200)
        assertEquals(0, destino(altos, 0, 30f))
        assertEquals(1, destino(altos, 0, 31f))
        assertEquals(1, destino(altos, 0, 160f))
        assertEquals(2, destino(altos, 0, 161f))
        assertEquals(2, destino(altos, 0, 9000f))
        assertEquals(0, destino(altos, 2, -9000f))
        assertEquals(1, destino(altos, 2, -31f))
    }

    /** Arrastrar de verdad el asa de la primera fila hasta abajo de todo, y tocar una fila sin arrastrar. */
    @Test
    fun arrastrarDelAsa() {
        val movidas = mutableListOf<Pair<Int, Int>>()
        val tocadas = mutableListOf<String>()
        ImageComposeScene(824, 1000, Density(2f)) {
            ConTema(inter, false) {
                ListaOrdenable(listOf("a", "b", "c"), { it }, { de, a -> movidas += de to a }) { x, asa -> FilaLista(x, alTocar = { tocadas += x }) { asa() } }
            }
        }.use { s ->
            var t = 0L
            fun cuadro() { t += 16; s.render(t * 1_000_000) }
            fun mandar(tipo: PointerEventType, x: Float, y: Float) { s.sendPointerEvent(tipo, Offset(x, y), timeMillis = t); cuadro() }
            cuadro(); cuadro()
            mandar(PointerEventType.Press, 770f, 48f)
            for (y in 60..700 step 40) mandar(PointerEventType.Move, 770f, y.toFloat())
            mandar(PointerEventType.Release, 770f, 700f)
            assertEquals(listOf(0 to 2), movidas)
            assertEquals(emptyList(), tocadas)
            mandar(PointerEventType.Press, 100f, 48f)
            mandar(PointerEventType.Release, 100f, 48f)
            assertEquals(listOf("a"), tocadas)
        }
    }
}
