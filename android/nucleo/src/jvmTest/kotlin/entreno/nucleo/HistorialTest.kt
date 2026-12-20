package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val zona = TimeZone.of("America/Argentina/Buenos_Aires")
private fun local(fecha: String, hora: Int = 8) =
    LocalDateTime.parse("${fecha}T${hora.toString().padStart(2, '0')}:00:00").toInstant(zona).toEpochMilliseconds()

/** `calculos.test.ts`. */
class CalculosTest {
    private fun item(slotId: String, peso: Double) = ItemSesion(slotId, "sq", "5@8", false, listOf(serie(peso, 5, 8.0)))
    // Lunes y viernes tienen sentadilla; el lunes es más reciente que el viernes pasado.
    private val sesiones = listOf(
        sesion(listOf(item("vie-sq", 100.0)), id = "vie-1", plantillaId = "viernes", inicio = 1),
        sesion(listOf(item("lun-sq", 120.0), item("lun-sq2", 90.0)), id = "lun", plantillaId = "lunes", inicio = 2),
    )
    private fun anterior(plantillaId: String, slotId: String, excepto: String? = null) =
        Calculos.vezAnterior("sq", sesiones, plantillaId, slotId, excepto)

    @Test
    fun mismoDiaDeLaRotacion() = assertEquals("vie-1", anterior("viernes", "vie-sq")?.sesion?.id)

    @Test
    fun prefiereElMismoSlot() = assertEquals(90.0, anterior("lunes", "lun-sq2")?.item?.series?.get(0)?.hecho?.peso)

    @Test
    fun slotNuevoCaeEnElDia() = assertEquals("vie-1", anterior("viernes", "nuevo")?.sesion?.id)

    @Test
    fun nuncaEnEseDia() = assertNull(anterior("miercoles", "x"))

    @Test
    fun noCuentaLaSesionEnCurso() = assertNull(anterior("viernes", "vie-sq", "vie-1"))
}

/** `chequeo.test.ts`. */
class ChequeoTest {
    private val hoy = local("2026-10-09")
    private val sesionAyer = sesion(emptyList(), nombre = "Día 1", inicio = local("2026-10-08", 19), fin = 1)
    private val carreraAyer = Carrera("c", "2026-10-08", TipoCarrera.FACIL, 5000.0, 1800.0, "", null, "")
    private fun ch(agujetas: Double = 0.0, zonas: List<String> = emptyList(), descartado: Boolean? = null) =
        Chequeo("2026-10-09", 7.0, agujetas, zonas, "", descartado)
    private fun toca(c: List<Chequeo>, s: List<Sesion>, k: List<Carrera> = emptyList()) = Chequeos.toca(c, s, k, hoy, zona)

    @Test
    fun seHaceSiAyerHuboActividad() {
        assertTrue(toca(emptyList(), listOf(sesionAyer)))
        assertTrue(toca(emptyList(), emptyList(), listOf(carreraAyer)))
        assertFalse(toca(emptyList(), emptyList()))
    }

    @Test
    fun noSeRepite() {
        assertFalse(toca(listOf(ch()), listOf(sesionAyer)))
        assertFalse(toca(listOf(ch(descartado = true)), listOf(sesionAyer)))
    }

    @Test
    fun agujetas() {
        val a = Chequeos.avisos(listOf(ch(6.0, listOf("aductores"))), hoy, zona)
        assertTrue(a.sinCalidad)
        assertTrue(a.avisos.any { "aductores" in it.texto })
        assertFalse(Chequeos.avisos(listOf(ch(5.0)), hoy, zona).sinCalidad)
    }

    @Test
    fun unDescarteNoAvisa() = assertEquals(emptyList(), Chequeos.avisos(listOf(ch(8.0, descartado = true)), hoy, zona).avisos)
}

/** `plancarrera.test.ts`. */
class PlanCarreraTest {
    private val jueves = local("2026-11-05")
    private fun c(fecha: String, tipo: TipoCarrera, min: Int = 30, tramos: Tramos? = null) =
        Carrera(fecha + tipo, fecha, tipo, 5000.0, min * 60.0, "", tramos, "")
    private fun salto(tipo: TipoRot, fecha: String) = SaltoCarrera(tipo, local(fecha, 20))
    private fun cola(carreras: List<Carrera>, saltos: List<SaltoCarrera> = emptyList()) = PlanCarrera.cola(carreras, saltos, zona)
    private fun estado(
        carreras: List<Carrera>,
        opciones: PlanCarrera.Opciones = PlanCarrera.Opciones(),
        saltos: List<SaltoCarrera> = emptyList(),
    ) = PlanCarrera.estadoRotacion(carreras, saltos, opciones, jueves, zona)

    private val larga = TipoRot.LARGA
    private val especifica = TipoRot.ESPECIFICA
    private val facil = TipoRot.FACIL
    private val umbral = TipoRot.UMBRAL

    @Test
    fun arrancaPorLaLarga() = assertEquals(listOf(larga, especifica, facil, umbral), cola(emptyList()))

    @Test
    fun elPlanAnteriorNoCuenta() =
        assertEquals(larga, cola(listOf(c("2026-10-27", TipoCarrera.FACIL), c("2026-10-22", TipoCarrera.CALIDAD)))[0])

    @Test
    fun sigueLaSecuencia() {
        val hechas = listOf(
            c("2026-11-01", TipoCarrera.LARGA), c("2026-11-03", TipoCarrera.ESPECIFICA),
            c("2026-11-05", TipoCarrera.FACIL), c("2026-11-07", TipoCarrera.UMBRAL),
        )
        assertEquals(larga, cola(hechas)[0])
        assertEquals(facil, cola(hechas.take(2))[0])
    }

    @Test
    fun elTestOcupaLaEspecifica() =
        assertEquals(facil, cola(listOf(c("2026-11-01", TipoCarrera.LARGA), c("2026-11-03", TipoCarrera.TEST)))[0])

    @Test
    fun unSaltoLaSaca() =
        assertEquals(facil, cola(listOf(c("2026-11-01", TipoCarrera.LARGA)), listOf(salto(especifica, "2026-11-02")))[0])

    @Test
    fun laExigentePostergadaQuedaPrimera() = assertEquals(
        listOf(especifica, umbral, larga, especifica),
        cola(listOf(c("2026-11-01", TipoCarrera.LARGA), c("2026-11-03", TipoCarrera.FACIL))),
    )

    @Test
    fun tocaLaPrimera() = assertEquals(especifica, estado(listOf(c("2026-11-02", TipoCarrera.LARGA))).sugerida)

    @Test
    fun conAgujetasCede() {
        val s = estado(listOf(c("2026-11-02", TipoCarrera.LARGA)), PlanCarrera.Opciones(sinExigentePorAgujetas = true))
        assertEquals("agujetas de 6/10 o más", s.bloqueo)
        assertEquals(facil, s.sugerida)
    }

    @Test
    fun nadaSiYaCorrioONoSeEntrena() {
        assertNull(estado(listOf(c("2026-11-05", TipoCarrera.LARGA))).sugerida)
        assertNull(estado(emptyList(), PlanCarrera.Opciones(noSeEntrena = true)).sugerida)
    }

    @Test
    fun semanaYUltimoSalto() {
        val s = estado(
            listOf(c("2026-10-30", TipoCarrera.LARGA), c("2026-11-03", TipoCarrera.ESPECIFICA)),
            saltos = listOf(salto(facil, "2026-11-04")),
        )
        assertEquals(1, s.enLaSemana)
        assertEquals(facil, s.ultimoSalto?.tipo)
        assertEquals(umbral, s.cola[0])
    }

    private val conTest = listOf(c("2026-11-01", TipoCarrera.TEST, 15))
    private fun p(carreras: List<Carrera>, t: TipoRot, guardia: Boolean = false, hoy: Long = jueves) =
        PlanCarrera.propuestas(carreras, guardia, hoy, zona).getValue(t)

    @Test
    fun sinTestLaEspecificaEsElTest() = assertEquals(TipoCarrera.TEST, p(emptyList(), especifica).tipo)

    @Test
    fun escalones() {
        assertEquals(Tramos(400, 6, 120), p(conTest, especifica).tramos)
        val cinco = c("2026-11-03", TipoCarrera.ESPECIFICA, tramos = Tramos(400, 5, 120))
        assertEquals(400, p(conTest + cinco, especifica).tramos?.metros)
        val seis = c("2026-11-04", TipoCarrera.ESPECIFICA, tramos = Tramos(400, 6, 120))
        assertEquals(Tramos(600, 4, 120), p(conTest + cinco + seis, especifica).tramos)
        for (e in PlanCarrera.ESCALONES) assertEquals(2400, e.metros * e.meta)
    }

    @Test
    fun cintaCorta() {
        val texto = p(conTest, especifica).contenido
        assertTrue("Rampa de 2, 2 y 2 min a 7, 8 y 8,5 km/h" in texto)
        assertTrue(texto.contains("una pasada de 20 s", ignoreCase = true))
        assertTrue("3 min de vuelta a la calma" in texto)
        assertTrue(Regex("Rampa de 2, 2 y 2 min.*3 min de vuelta a la calma").containsMatchIn(p(conTest, umbral).contenido))
    }

    @Test
    fun alasSeisSemanasVuelveElTest() =
        assertEquals(TipoCarrera.TEST, p(conTest, especifica, hoy = local("2026-12-14")).tipo)

    @Test
    fun progresiones() {
        assertTrue(p(emptyList(), larga).contenido.startsWith("40 min"))
        assertTrue(p(listOf(c("2026-11-01", TipoCarrera.LARGA, 41)), larga).contenido.startsWith("45 min"))
        val una = c("2026-11-01", TipoCarrera.FACIL)
        assertTrue(p(listOf(una), facil).contenido.startsWith("30 min"))
        assertTrue(p(listOf(una, c("2026-11-03", TipoCarrera.FACIL)), facil).contenido.startsWith("35 min"))
        assertTrue(p(emptyList(), umbral).intervalos.startsWith("2 × 8 min"))
        assertTrue(p(listOf(c("2026-11-01", TipoCarrera.UMBRAL)), umbral).intervalos.startsWith("2 × 10 min"))
        val guardia = p(emptyList(), larga, guardia = true).contenido
        assertTrue(guardia.startsWith("30 min") && "acortada" in guardia)
    }
}

/** `paraIA.test.ts`. */
class ParaIATest {
    private val ejercicios = listOf(
        ejercicio("sq", nombre = "Sentadilla barra baja"),
        ejercicio("dom", Nivel.ACCESORIO, "Dominada", corporal = true),
    ).associateBy { it.id }

    private fun obj(reps: Int, rpe: Double?, peso: Double?) = Objetivo(Rango(reps.toDouble()), false, null, rpe?.let { Rango(it) }, peso)

    private val sesionDia3 = sesion(
        listOf(
            ItemSesion(
                "a", "sq", "6-8@7, 2x8@62.5%", false,
                listOf(
                    SerieRegistro(0, null, Objetivo(Rango(6.0, 8.0), false, null, Rango(7.0), 137.5), SerieHecha(137.5, 8, 7.5, 1)),
                    SerieRegistro(1, null, obj(8, null, 112.5), SerieHecha(112.5, 8, 6.0, 2)),
                    SerieRegistro(1, null, obj(8, null, 112.5), null),
                ),
            ),
            ItemSesion("b", "dom", "3x8@8", false, listOf(SerieRegistro(0, null, obj(8, 8.0, 15.0), SerieHecha(15.0, 8, 8.0, 3)))),
        ),
        nombre = "Día 3", inicio = local("2026-10-17", 10), fin = local("2026-10-17", 11) + 20 * 60_000, pesoCorporal = 79.0,
    )

    private val md = ParaIA.exportarMarkdown(
        ParaIA.Datos(
            listOf(sesionDia3), ejercicios, emptyList(), listOf(DiaEstres("2026-10-15", 24.0, 4.0, "")), emptyList(), null, 79.0,
            "2026-09-20", LocalDate(2026, 10, 19), zona,
        ),
    )

    private fun contiene(texto: String) = assertTrue(texto in md, texto)

    @Test
    fun traduceLaPrescripcion() =
        contiene("`6-8@7, 2x8@62.5%` (top: 1 serie de 6 a 8 reps a RPE 7; back-off: 2 series de 8 reps al 62,5 % del e1RM calculado con el top de ese día)")

    @Test
    fun cadaSerieDiceSuPapel() {
        contiene("- Serie 1 · top · pedido: 6 a 8 reps, RPE 7, 137,5 kg · hecho: 137,5 kg, 8 reps, RPE 7,5 · e1RM calculado")
        assertTrue(Regex("""- Serie 2 · back-off · pedido: 8 reps, 112,5 kg · hecho: 112,5 kg, 8 reps, RPE 6 · e1RM calculado \d+ kg · RPE que predice la tabla""").containsMatchIn(md))
        contiene("- Serie 3 · back-off · pedido: 8 reps, 112,5 kg · hecho: no registrada")
    }

    @Test
    fun sinTopNoInventaPapel() {
        contiene("`3x8@8` (3 series de 8 reps a RPE 8)")
        contiene("- Serie 1 · pedido: 8 reps, RPE 8, lastre +15 kg")
    }

    @Test
    fun separaLastreYTotal() = contiene("lastre +15 kg (total 94 kg con el peso corporal)")

    @Test
    fun laGuardiaAntesDeLaSesion() {
        val guardia = md.indexOf("2026-10-15 (jueves) · día estresante")
        val fuerza = md.indexOf("2026-10-17 (sábado) · fuerza")
        assertTrue(guardia in 0 until fuerza)
    }
}
