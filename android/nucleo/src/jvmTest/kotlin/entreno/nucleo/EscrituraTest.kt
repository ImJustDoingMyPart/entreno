package entreno.nucleo

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EscrituraTest {
    private fun leer(linea: String) = (Notacion.interpretar(linea) as Resultado.Ok).valor
    private fun sinTexto(p: Prescripcion) = p.copy(grupos = p.grupos.map { it.copy(texto = "") })

    /** Todo lo que el intérprete entiende se puede volver a escribir sin cambiar lo que dice. */
    @Test
    fun idaYVueltaConLosCasosDelVector() {
        val casos = json.parseToJsonElement(File("src/jvmTest/resources/vectores/prescripcion.json").readText()).jsonArray
        val lineas = casos.map { it.jsonObject.getValue("linea").jsonPrimitive.content }.filter { Notacion.interpretar(it) is Resultado.Ok } +
            listOf("3x5 pausa sin cinto", "7min amrap", "3x5+ @8", "1x6-8@7-9 62,5kg", "3x8@80%ref +cluster 20s", "8@9 +drop 2x20% # dormí mal", "2x3 tempo 0-0-2", "3x20-40s+ @8 10kg")
        assertTrue(lineas.size > 20)
        for (l in lineas) {
            val escrita = Escritura.escribir(leer(l))
            val vuelta = Notacion.interpretar(escrita)
            assertTrue(vuelta is Resultado.Ok, "«$l» se reescribió «$escrita»: $vuelta")
            assertEquals(sinTexto(leer(l)), sinTexto(vuelta.valor), "«$l» → «$escrita»")
        }
    }

    @Test
    fun enPalabras() {
        assertEquals("1 serie de 1 a 3 y 3 de 3 a 5", Escritura.enPalabras("1x1-3 @7-9, 3x3-5 @7-9"))
        assertEquals("1 serie de 5 a 8, con dropset", Escritura.enPalabras("5-8@8 +drop 1x100%"))
        assertEquals("1 serie al fallo, con 20 kg", Escritura.enPalabras("amrap 20kg"))
        assertEquals("4 series de 40 segundos y 2 de 20 a 30 segundos", Escritura.enPalabras("4x40s@8, 2x20-30s"))
        assertEquals("esto no", Escritura.enPalabras("esto no"))
    }

    @Test
    fun niveles() {
        assertEquals(NivelPrograma.INICIAL, OpcionesPrograma().nivel)
        assertEquals(NivelPrograma.PERSONALIZADO, OpcionesPrograma(texto = true).nivel)
    }
}
