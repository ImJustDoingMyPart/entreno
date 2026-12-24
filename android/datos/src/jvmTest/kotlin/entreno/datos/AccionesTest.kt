package entreno.datos

import entreno.nucleo.Respaldo
import entreno.nucleo.Sesiones
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccionesTest {
    private val respaldo = AccionesTest::class.java.getResource("/vectores/respaldo.json")!!.readText()

    @Test
    fun unaSesionDePuntaAPunta() = runTest {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        var reloj = 1_800_000_000_000L
        var n = 0
        val a = Acciones(d, { reloj }, { "nueva${++n}" }, { TimeZone.of("America/Argentina/Buenos_Aires") })
        try {
            d.importar(Respaldo.leer(respaldo))
            val hoy = a.hoy()!!
            // El respaldo cerró seis sesiones de un programa de cuatro días: toca el Día 3.
            assertEquals("Día 3", hoy.plantilla.nombre)
            val s = a.empezar(hoy.plantilla, conOpcionales = true)!!
            assertEquals(s.id, d.sesionAbierta()?.id)
            // Empezar de nuevo devuelve la misma: no se abren dos.
            assertEquals(s.id, a.empezar(hoy.plantilla, true)!!.id)

            val p = Sesiones.pendiente(s)!!
            reloj += 60_000
            val r = a.registrar(p, 140.0, 3, 8.0)!!
            assertNotNull(r.sesion.items[p.item].series[p.serie].hecho)
            val desc = r.descanso!!
            assertEquals(reloj + desc.total * 1000L, desc.fin)
            assertEquals(desc, d.leerDescanso())

            // Corregir la misma serie no arranca otro descanso.
            reloj += 5_000
            assertEquals(desc, a.registrar(p, 140.0, 2, 8.5)!!.descanso)

            assertEquals(desc.fin + 30_000, a.correrDescanso(30)!!.fin)
            a.deshacer(p)
            assertNull(d.sesionAbierta()!!.items[p.item].series[p.serie].hecho)

            // Una tanda entera: queda todo registrado y un solo descanso, el de después de la última.
            val dos = Sesiones.orden(d.sesionAbierta()!!).take(2)
            val t = a.registrar(dos.map { Acciones.Anotacion(it, 100.0, 5, null) })!!
            assertTrue(dos.all { Sesiones.serie(t.sesion, it).hecho != null })
            assertEquals(reloj + t.descanso!!.total * 1000L, t.descanso!!.fin)
            a.deshacer(dos)
            assertTrue(dos.all { Sesiones.serie(d.sesionAbierta()!!, it).hecho == null })

            reloj += 3_600_000
            val cerrada = a.terminar()!!
            assertEquals(reloj, cerrada.fin)
            assertNull(d.sesionAbierta())
            assertNull(d.leerDescanso())
            assertTrue(d.todasLasSesiones().any { it.id == s.id && it.fin != null })
        } finally {
            d.cerrar(); f.delete()
        }
    }
}
