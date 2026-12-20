package entreno.datos

import entreno.nucleo.Respaldo
import entreno.nucleo.TipoRot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RespaldoAutoTest {
    private val respaldo = RespaldoAutoTest::class.java.getResource("/vectores/respaldo.json")!!.readText()
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")
    private val t0 = 1_800_000_000_000L

    private class EnMemoria : Carpeta {
        val archivos = mutableMapOf<String, String>()
        var falla = false
        override fun nombres() = archivos.keys.toList()
        override fun escribir(nombre: String, contenido: String) {
            if (falla) error("sin lugar")
            archivos[nombre] = contenido
        }
        override fun borrar(nombre: String) { archivos.remove(nombre) }
    }

    private fun conBase(prueba: suspend (Datos) -> Unit) = runTest {
        val f = File.createTempFile("entreno", ".db").also { it.delete() }
        val d = abrirBase(f.absolutePath)
        try { d.importar(Respaldo.leer(respaldo)); prueba(d) } finally { d.cerrar(); f.delete() }
    }

    @Test
    fun elNombreLlevaLaFechaLocal() =
        // 2026-12-08 00:30 UTC es todavía el 7 en Buenos Aires.
        assertEquals("entreno-auto-2026-12-07_213000.json", RespaldoAuto.nombre(1_796_689_800_000, zona))

    @Test
    fun quedanLosUltimosTreintaYLoAjenoNoSeToca() = conBase { d ->
        val c = EnMemoria()
        val ajenos = listOf("entreno-2026-12-05.json", "notas.md", "entreno-auto-2020-01-01_000000.sync-conflict-1.json")
        for (a in ajenos) c.archivos[a] = "x"
        for (i in 0 until 33) RespaldoAuto.escribir(d, c, t0 + i * 86_400_000L, zona)
        val propios = c.archivos.keys - ajenos.toSet()
        assertEquals((3 until 33).map { RespaldoAuto.nombre(t0 + it * 86_400_000L, zona) }.toSet(), propios)
        assertTrue(ajenos.all { it in c.archivos })
        // Lo escrito se puede volver a importar.
        assertEquals(d.todasLasSesiones().size, Respaldo.leer(c.archivos.getValue(propios.max())).sesiones.size)
    }

    @Test
    fun siNoSePudoEscribirNoSeBorraNada() = conBase { d ->
        val c = EnMemoria()
        for (i in 0 until 30) c.archivos[RespaldoAuto.nombre(t0 + i * 1000L, zona)] = "x"
        c.falla = true
        assertFailsWith<IllegalStateException> { RespaldoAuto.escribir(d, c, t0 + 100_000, zona) }
        assertEquals(30, c.archivos.size)
    }

    @Test
    fun cerrarYGuardarUnaCarreraRespaldan() = conBase { d ->
        var veces = 0
        val a = Acciones(d, { t0 }, { "nueva" }, { zona }, alCerrar = { veces++ })
        a.empezar(a.hoy()!!.plantilla, true)
        assertEquals(0, veces)
        a.terminar()
        assertEquals(1, veces)
        // Sin sesión abierta no hay nada que cerrar.
        a.terminar()
        assertEquals(1, veces)
        a.guardarCarrera(d.carreras.first().first().copy(id = "otra"))
        assertEquals(2, veces)
        assertEquals(2, d.carreras.first().size)

        a.saltearCarrera(TipoRot.LARGA)
        val salto = d.saltosCarrera.first().single()
        a.deshacerSaltoCarrera(salto)
        assertTrue(d.saltosCarrera.first().isEmpty())
    }
}
