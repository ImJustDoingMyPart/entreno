package entreno.nucleo

import entreno.nucleo.Salida.Decir
import entreno.nucleo.Salida.Sonar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardioTest {
    private fun paso(nombre: String, seg: Int, kmh: Double? = null, cuenta: Boolean = false, calma: Boolean = false) =
        Paso(nombre, Fin.Tiempo(seg), kmh = kmh, cuenta = cuenta, calma = calma)

    private val guion = Guion(
        "g", "Prueba",
        bloques = listOf(
            paso("Rampa", 120, 8.0),
            Repetir(3, listOf(paso("Tramo", 140, 10.3, cuenta = true), paso("Pausa", 120, 6.0)), sinUltimo = true),
            paso("Vuelta a la calma", 180, 6.0, calma = true),
        ),
    )
    private val calle = plano(guion, Lugar.CALLE, 10)
    private val cinta = plano(guion, Lugar.CINTA, 10)

    private fun ev(seg: Double, tipo: TipoEvento) = EventoMarcha((seg * 1000).toLong(), tipo)
    private val inicio = ev(0.0, TipoEvento.INICIO)
    private fun en(p: List<PasoPlano>, seg: Double, vararg e: EventoMarcha) = posicion(p, listOf(inicio, *e), (seg * 1000).toLong())
    private fun textos(l: List<Salida>) = l.filterIsInstance<Decir>().map { it.texto }

    @Test
    fun elPlanoDespliegaYNumeraSinLaUltimaPausa() {
        assertEquals(listOf("Rampa", "Tramo", "Pausa", "Tramo", "Pausa", "Tramo", "Vuelta a la calma"), calle.map { it.paso.nombre })
        assertEquals(listOf(null, 1, null, 2, null, 3, null), calle.map { it.numero })
        assertEquals(3, calle[1].total)
    }

    @Test
    fun enCintaHayUnaLlegadaAntesDeCadaCambioDeVelocidad() {
        // La rampa, los 3 tramos, las 2 pausas y la calma cambian de velocidad.
        assertEquals(14, cinta.size)
        assertEquals(listOf(true, true, false, true, false, true, false), cinta.filter { it.llegada }.map { it.sube })
        assertEquals(calle.map { it.paso }, cinta.filterNot { it.llegada }.map { it.paso })
        assertEquals(calle, plano(guion, Lugar.CINTA, 0))
    }

    @Test
    fun unPasoPorMetrosNoTieneDuracion() {
        val p = plano(Guion("d", "d", bloques = listOf(Paso("x", Fin.Distancia(400)))), Lugar.CALLE, 0).single()
        assertEquals(null to 400, p.segundos to p.metros)
    }

    @Test
    fun reproducirLosEventosDaLoMismoQueUnRelojEnVivo() {
        val total = calle.sumOf { it.segundos!! }
        var paso = 0
        var dentro = 0
        for (s in 0 until total) {
            val p = en(calle, s.toDouble())
            assertEquals(paso to dentro, p.paso to p.transcurrido, "segundo $s")
            if (++dentro == calle[paso].segundos) { paso++; dentro = 0 }
        }
        en(calle, total.toDouble()).let { assertTrue(it.extra && !it.terminada) }
    }

    @Test
    fun elGuionNoTerminaLaSalida() {
        val total = calle.sumOf { it.segundos!! }
        // Al acabarse el guion el reloj sigue de extra, con su pausa, hasta «Terminar».
        val p = en(calle, total + 100.0, ev(total + 30.0, TipoEvento.PAUSA), ev(total + 50.0, TipoEvento.SIGUE))
        assertEquals(Triple(calle.lastIndex, 80, total + 80), Triple(p.paso, p.segundosExtra, p.totalActivo))
        assertEquals(calle.last().segundos, p.transcurrido)
        val fin = en(calle, total + 500.0, ev(total + 120.0, TipoEvento.FIN))
        assertTrue(fin.terminada)
        assertEquals(120, fin.segundosExtra)
        // Saltar o cortar en el extra no hacen nada; «Terminar» se deshace como un salto.
        assertEquals(en(calle, total + 60.0), en(calle, total + 60.0, ev(total + 10.0, TipoEvento.SALTAR), ev(total + 20.0, TipoEvento.CORTAR)))
        assertFalse(en(calle, total + 200.0, ev(total + 120.0, TipoEvento.FIN), ev(total + 123.0, TipoEvento.DESHACER)).terminada)
        // Saltar el último paso también pasa al extra (el 13-12-2026 eso terminaba la salida); cortar sin calma, no.
        en(calle, 1000.0, ev(900.0, TipoEvento.SALTAR)).let { assertTrue(it.extra && !it.terminada) }
        val sin = plano(Guion("s", "s", bloques = listOf(paso("Trote", 60))), Lugar.CALLE, 0)
        assertTrue(en(sin, 11.0, ev(10.0, TipoEvento.CORTAR)).terminada)
    }

    @Test
    fun laPausaNoSuma() {
        val p = en(calle, 200.0, ev(50.0, TipoEvento.PAUSA), ev(150.0, TipoEvento.SIGUE))
        assertEquals(0 to 100, p.paso to p.transcurrido)
        assertEquals(100, p.totalActivo)
        assertTrue(en(calle, 500.0, ev(50.0, TipoEvento.PAUSA)).enPausa)
    }

    @Test
    fun cortarVaALaCalmaConSuLlegada() {
        val p = en(cinta, 151.0, ev(150.0, TipoEvento.CORTAR))
        assertTrue(cinta[p.paso].llegada && cinta[p.paso].paso.calma && p.cortada)
        // Sin paso de calma, cortar termina; dentro de la calma, también.
        val sin = plano(Guion("s", "s", bloques = listOf(paso("Trote", 60))), Lugar.CALLE, 0)
        assertTrue(en(sin, 11.0, ev(10.0, TipoEvento.CORTAR)).terminada)
        assertTrue(en(calle, 202.0, ev(100.0, TipoEvento.CORTAR), ev(200.0, TipoEvento.CORTAR)).terminada)
    }

    @Test
    fun deshacerALos4SegundosAnulaYALos6No() {
        val corte = ev(150.0, TipoEvento.CORTAR)
        assertEquals(en(calle, 170.0), en(calle, 170.0, corte, ev(154.0, TipoEvento.DESHACER)))
        assertTrue(en(calle, 170.0, corte, ev(156.0, TipoEvento.DESHACER)).cortada)
        assertTrue(puedeDeshacer(listOf(inicio, corte), 154_000))
        assertFalse(puedeDeshacer(listOf(inicio, corte), 156_000))
    }

    @Test
    fun losMetrosDeLaCintaSalenDeLasVelocidades() {
        // Sin llegadas: 120 s a 8 y 60 s a 10,3 = 266,7 + 171,7 = 438 m, redondeado a 440.
        val sinMargen = plano(guion, Lugar.CINTA, 0)
        assertEquals(440.0, metrosEnCinta(sinMargen, listOf(inicio, ev(180.0, TipoEvento.FIN))))
        // La pausa no suma metros.
        assertEquals(440.0, metrosEnCinta(sinMargen, listOf(inicio, ev(100.0, TipoEvento.PAUSA), ev(400.0, TipoEvento.SIGUE), ev(480.0, TipoEvento.FIN))))
        // El extra va a la velocidad del último paso: 60 s más a 10,3 = 171,7 m, 438 + 172 = 610.
        val corto = plano(guion.copy(bloques = listOf(paso("Rampa", 120, 8.0), paso("Tramo", 60, 10.3))), Lugar.CINTA, 0)
        assertEquals(610.0, metrosEnCinta(corto, listOf(inicio, ev(240.0, TipoEvento.FIN))))
        // En la calle no hay de dónde sacarlos.
        assertEquals(null, metrosEnCinta(plano(guion.copy(bloques = listOf(Paso("Trote", Fin.Tiempo(60)))), Lugar.CALLE, 0), listOf(inicio, ev(30.0, TipoEvento.FIN))))
    }

    @Test
    fun hechoCuentaLosTramosYElCortado() {
        // Rampa 120, tramo 140, pausa 120 y 87 s del segundo tramo: 87 s × 10,3 / 3,6 = 249 m.
        val h = hecho(calle.toList(), listOf(inicio, ev(467.0, TipoEvento.CORTAR), ev(700.0, TipoEvento.FIN)))
        assertEquals(Hecho(1, 87, 250), h)
        val sinKmh = calle.map { it.copy(paso = it.paso.copy(kmh = null)) }
        assertEquals(Hecho(1, 87, null), hecho(sinKmh, listOf(inicio, ev(467.0, TipoEvento.CORTAR))))
        // Cortar en la pausa deja el tramo anterior entero y nada cortado.
        assertEquals(Hecho(1), hecho(calle, listOf(inicio, ev(300.0, TipoEvento.CORTAR))))
        assertEquals(Hecho(0), hecho(calle, listOf(inicio, ev(130.0, TipoEvento.SALTAR), ev(131.0, TipoEvento.FIN))))
    }

    @Test
    fun lasFrases() {
        fun al(i: Int, velocidades: Boolean = true) = Locucion.anuncio(cinta, i, velocidades)
        assertEquals("Rampa. Subí a 8.", al(0))
        assertEquals("Ya. 2 minutos.", al(1))
        assertEquals("Tramo 1 de 3. Subí a 10 coma 3.", al(2))
        assertEquals("Ya. 2 minutos 20.", al(3))
        assertEquals("Pausa. Bajá a 6.", al(4))
        assertEquals("Tramo 1 de 3. Cambiá la velocidad.", al(2, false))
        assertEquals("Tramo 1 de 3. 2 minutos 20, a 10 coma 3.", Locucion.anuncio(calle, 1, true))
        assertEquals("Tramo 1 de 3. 2 minutos 20.", Locucion.anuncio(calle, 1, false))
        val otros = plano(
            Guion(
                "o", "o",
                bloques = listOf(
                    Paso("Trote", Fin.Tiempo(480), rpe = 7.0, texto = "oraciones cortas"),
                    Paso("Test", Fin.Abierto),
                    Paso("Acelerá", Fin.Tiempo(7)),
                ),
            ),
            Lugar.CALLE, 0,
        )
        assertEquals("Trote. 8 minutos, RPE 7. Oraciones cortas.", Locucion.anuncio(otros, 0, true))
        assertEquals("Test. Terminás vos.", Locucion.anuncio(otros, 1, true))
        assertEquals("Acelerá.", Locucion.anuncio(otros, 2, true))
    }

    @Test
    fun lasDuracionesYVelocidadesHabladas() {
        assertEquals("20 segundos", Formato.duracionHablada(20))
        assertEquals("1 minuto", Formato.duracionHablada(60))
        assertEquals("1 minuto 15", Formato.duracionHablada(75))
        assertEquals("8", Formato.velocidadHablada(8.0))
        assertEquals("8 coma 5", Formato.velocidadHablada(8.5))
        assertEquals("a 5 minutos 50 el kilómetro", Formato.ritmoHablado(10.3))
    }

    @Test
    fun unTicAtrasadoEmiteTodoLoSaltado() {
        val l = Locucion.cruces(calle, en(calle, 117.5), en(calle, 120.5), true)
        assertEquals(
            listOf(Sonar(Sonido.TIC, 2500), Sonar(Sonido.TIC, 1500), Sonar(Sonido.FIN, 500), Decir("Tramo 1 de 3. 2 minutos 20, a 10 coma 3.", 500)),
            l,
        )
    }

    @Test
    fun deAUnTicNoSeRepiteNiSePierdeNada() {
        var antes = Posicion.ANTES
        val salen = mutableListOf<Salida>()
        val total = calle.sumOf { it.segundos!! }
        for (t in 0..total * 4) {
            val ahora = en(calle, t / 4.0)
            salen += Locucion.cruces(calle, antes, ahora, true)
            antes = ahora
        }
        assertEquals(Locucion.cruces(calle, Posicion.ANTES, en(calle, total.toDouble()), true).map { it.javaClass to (it as? Decir)?.texto }, salen.map { it.javaClass to (it as? Decir)?.texto })
        assertEquals(calle.size, salen.count { it is Sonar && it.sonido == Sonido.FIN })
        assertEquals("Terminaste el guion. El reloj sigue hasta que toques Terminar.", textos(salen).last())
        assertTrue(salen.all { it.atraso < 250 })
    }

    @Test
    fun laVozDelExtra() {
        val total = calle.sumOf { it.segundos!! }.toDouble()
        assertEquals(listOf("Van 5 minutos de más."), textos(Locucion.cruces(calle, en(calle, total + 299.5), en(calle, total + 300.0), true)))
        assertEquals(emptyList(), textos(Locucion.cruces(calle, en(calle, total + 300.0), en(calle, total + 300.5), true)))
        val fin = ev(total + 400, TipoEvento.FIN)
        val terminada = en(calle, total + 401, fin)
        assertEquals(listOf("Terminaste. Guardá la carrera en la app."), textos(Locucion.cruces(calle, en(calle, total + 399), terminada, true)))
        assertEquals(listOf("Seguimos."), textos(Locucion.cruces(calle, terminada, en(calle, total + 403, fin, ev(total + 402, TipoEvento.DESHACER)), true)))
        // Saltar el último paso no lo vuelve a anunciar.
        val ultimo = en(calle, 900.0)
        assertEquals(listOf("Terminaste el guion. El reloj sigue hasta que toques Terminar."), textos(Locucion.cruces(calle, ultimo, en(calle, 900.5, ev(900.2, TipoEvento.SALTAR)), true)))
    }

    @Test
    fun losAvisosDeUnPasoLargo() {
        val p = plano(Guion("l", "l", bloques = listOf(paso("Trote", 2400))), Lugar.CALLE, 0)
        val t = textos(Locucion.cruces(p, Posicion.ANTES, en(p, 2400.0), true))
        assertTrue("Van 15 minutos. Quedan 25." in t)
        assertTrue("Quedan 30 segundos." in t)
    }

    @Test
    fun pausaCorteYDeshacer() {
        val antes = en(calle, 150.0)
        assertEquals(listOf("En pausa."), textos(Locucion.cruces(calle, antes, en(calle, 151.0, ev(150.5, TipoEvento.PAUSA)), true)))
        val corte = ev(150.5, TipoEvento.CORTAR)
        val cortada = en(calle, 151.0, corte)
        assertEquals(listOf("Cortaste.", "Vuelta a la calma. 3 minutos, a 6."), textos(Locucion.cruces(calle, antes, cortada, true)))
        val vuelta = en(calle, 153.0, corte, ev(152.0, TipoEvento.DESHACER))
        assertEquals(listOf("Seguimos con tramo 1 de 3."), textos(Locucion.cruces(calle, cortada, vuelta, true)))
    }

    /** Recorre una salida como la guía: despertando cada `cada` ms o cuando dice `espera`. */
    private fun recorrida(p: List<PasoPlano>, eventos: List<EventoMarcha>, hasta: Long, cada: Long?): Pair<List<String>, Int> {
        val dichas = mutableListOf<String>()
        var antes = Posicion.ANTES
        var ahora = 0L
        var vueltas = 0
        while (ahora <= hasta) {
            vueltas++
            val vistos = eventos.filter { it.ts <= ahora }
            val pos = posicion(p, vistos, ahora)
            Locucion.cruces(p, antes, pos, true).mapTo(dichas) { if (it is Decir) it.texto else (it as Sonar).sonido.name }
            antes = pos
            val proximo = eventos.firstOrNull { it.ts > ahora }?.ts ?: Long.MAX_VALUE
            ahora = if (cada != null) ahora + cada else minOf(proximo, Locucion.espera(p, vistos, pos, ahora)?.let { ahora + it } ?: Long.MAX_VALUE)
        }
        return dichas to vueltas
    }

    @Test
    fun dormirHastaLoProximoDiceLoMismoQueMirarCadaCuartoDeSegundo() {
        val eventos = listOf(inicio, ev(300.0, TipoEvento.PAUSA), ev(420.0, TipoEvento.SIGUE), ev(500.0, TipoEvento.SALTAR), ev(503.0, TipoEvento.DESHACER), ev(700.0, TipoEvento.CORTAR), ev(1600.0, TipoEvento.FIN))
        for (p in listOf(calle, cinta)) {
            val (cadaCuarto, muchas) = recorrida(p, eventos, 1_700_000, 250)
            val (durmiendo, pocas) = recorrida(p, eventos, 1_700_000, null)
            assertEquals(cadaCuarto, durmiendo)
            assertTrue(pocas * 50 < muchas, "$pocas vueltas contra $muchas")
        }
    }

    @Test
    fun loOlvidadoTieneTope() {
        val total = calle.sumOf { it.segundos!! }.toDouble()
        val tope = MS_OLVIDO / 1000.0
        fun que(seg: Double, vararg e: EventoMarcha) = olvido(en(calle, seg, *e), listOf(inicio, *e), (seg * 1000).toLong())
        assertEquals(null, que(total + tope - 1))
        assertEquals(Olvido.EXTRA, que(total + tope))
        val pausa = ev(100.0, TipoEvento.PAUSA)
        assertEquals(null, que(100 + tope - 1, pausa))
        assertEquals(Olvido.PAUSA, que(100 + tope, pausa))
        assertEquals(null, que(100 + tope + 1, pausa, ev(100 + tope, TipoEvento.SIGUE)))
        // En un paso abierto no hay nada que decir ni tope: solo se espera una acción.
        val abierto = plano(Guion("a", "a", bloques = listOf(Paso("Test", Fin.Abierto))), Lugar.CALLE, 0)
        assertEquals(null, Locucion.espera(abierto, listOf(inicio), posicion(abierto, listOf(inicio), 9_000_000), 9_000_000))
    }
}
