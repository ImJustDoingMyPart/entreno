package entreno.datos

import entreno.nucleo.Ejercicio
import entreno.nucleo.Nivel
import entreno.nucleo.Periodizacion
import entreno.nucleo.Plantilla
import entreno.nucleo.Programa
import entreno.nucleo.Respaldo
import entreno.nucleo.Sesiones
import entreno.nucleo.Slot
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

    @Test
    fun unProgramaConSemanas() = runTest {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        var reloj = 1_800_000_000_000L
        var n = 0
        val a = Acciones(d, { reloj }, { "s${++n}" }, { TimeZone.of("America/Argentina/Buenos_Aires") })
        suspend fun entrenar() {
            val h = a.hoy()!!
            val s = a.empezar(h.plantilla, true)!!
            for (p in Sesiones.orden(s)) a.registrar(p, 60.0, 5, 7.0)
            a.terminar()
            reloj += 86_400_000
        }
        suspend fun toca() = a.hoy()!!.let { "${it.plantilla.nombre} s${it.semana} c${it.ciclo}" }
        try {
            fun dia(w: Int, k: Int, x: String) = Plantilla("$w$k", "$w.$k", listOf(Slot("$w$k-a", if (k == 1) "sq" else "bp", x, false)))
            val viejo = Programa("p", "P", true, listOf(dia(1, 1, "2x5 60kg"), dia(1, 2, "2x5@7"), dia(2, 1, "3x5 60kg"), dia(2, 2, "3x5@7")))
            fun ej(id: String) = Ejercicio(id, id, Nivel.BASICO, null, emptyList(), false, emptyMap(), null)
            d.guardarEjercicios(listOf(ej("sq"), ej("bp")))
            d.guardar(viejo)
            entrenar()
            a.juntarSemanas(Periodizacion.juntar(viejo)!!)
            assertEquals("Día 2 s1 c1", toca())
            assertEquals("Día 1 · semana 1", d.todasLasSesiones().single().nombre)
            entrenar()
            assertEquals("Día 1 s2 c1", toca())
            assertEquals(3, a.previa(a.hoy()!!.plantilla, true)!!.items[0].series.size)
            // Elegir otra semana mueve la rotación; saltear también avanza.
            a.saltear(a.hoy()!!.programa, a.hoy()!!.plantilla, 1)
            assertEquals("Día 2 s1 c1", toca())
            a.deshacerSalto(a.hoy()!!.salto!!)
            entrenar(); entrenar()
            assertEquals("Día 1 s1 c2", toca())
            val h = a.hoy()!!
            assertEquals(listOf("sq"), h.subidas!!.map { it.ejercicioId })
            a.revisarCiclo(h.programa, h.ciclo!!, h.subidas)
            assertNull(a.hoy()!!.subidas)
            assertEquals(62.5, a.previa(a.hoy()!!.plantilla, true)!!.items[0].series[0].objetivo.peso)
            // Va y vuelve en el respaldo.
            assertEquals(d.exportar("x"), Respaldo.leer(d.exportar("x").escribir()))
        } finally {
            d.cerrar(); f.delete()
        }
    }

    /** 2027-01-15 es viernes: toca el del viernes, queda el del lunes, y dejarlo pasar se puede deshacer. */
    @Test
    fun diasFijos() = runTest {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        var reloj = 1_800_000_000_000L
        var n = 0
        val a = Acciones(d, { reloj }, { "s${++n}" }, { TimeZone.of("America/Argentina/Buenos_Aires") })
        try {
            d.guardarEjercicios(listOf(Ejercicio("sq", "sq", Nivel.BASICO, null, emptyList(), false, emptyMap(), null)))
            fun dia(id: String, vararg cuando: Int) = Plantilla(id, id, listOf(Slot("$id-a", "sq", "1x5@7", false)), cuando.toList())
            d.guardar(Programa("p", "P", true, listOf(dia("lun", 1), dia("vie", 5)), semanas = 2, fijos = true))
            fun ver(h: Acciones.Hoy) = "${h.plantilla.id} s${h.semana} toca=${h.calendario!!.tocan.map { it.plantilla.id }} quedo=${h.calendario!!.quedaron.map { it.plantilla.id }}"
            assertEquals("vie s1 toca=[vie] quedo=[lun]", ver(a.hoy()!!))
            val h = a.hoy()!!
            a.saltear(h.programa, h.calendario!!.quedaron[0].plantilla, h.semana, h.calendario!!.quedaron[0].fecha.toString())
            assertEquals("vie s1 toca=[vie] quedo=[]", ver(a.hoy()!!))
            a.deshacerSalto(a.hoy()!!.salto!!)
            assertEquals(1, a.hoy()!!.calendario!!.quedaron.size)
            val s = a.empezar(a.hoy()!!.plantilla, true)!!
            for (p in Sesiones.orden(s)) a.registrar(p, 60.0, 5, 7.0)
            a.terminar()
            assertEquals("lun s1 toca=[] quedo=[lun]", ver(a.hoy()!!))
            // El lunes siguiente cambia la semana del ciclo, y en el respaldo va y vuelve igual.
            reloj += 3 * 86_400_000L
            assertEquals("lun s2 toca=[lun] quedo=[]", ver(a.hoy()!!))
            assertEquals(d.exportar("x"), Respaldo.leer(d.exportar("x").escribir()))
        } finally {
            d.cerrar(); f.delete()
        }
    }
}
