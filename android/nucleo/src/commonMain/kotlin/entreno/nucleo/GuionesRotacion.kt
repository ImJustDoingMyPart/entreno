package entreno.nucleo

/**
 * Los guiones de las sesiones de la rotación, en cinta y en la calle, como están en "Programa de running"
 * (vault conocimiento, 02-Vida/Entrenamiento, "Las sesiones", cerradas el 2026-12-07). No se guardan: se
 * generan cada vez. El test no tiene versión de cinta y devuelve null ahí.
 *
 * Ningún número va suelto: sale de `PlanCarrera` o de una constante con nombre (GuionesRotacionTest).
 */
object GuionesRotacion {
    // Específica: "Rampa de 2, 2 y 2 min a 7, 8 y 8,5 km/h."
    private const val RAMPA_SEG = 120
    private val RAMPA_KMH = listOf(7.0, 8.0, 8.5)

    // "Una pasada de 20 s a 10,3 km/h y 2 min a ≤6 km/h antes del primer tramo."
    private const val PASADA_SEG = 20
    private const val RITMO_KMH = 10.3
    private const val SUAVE_KMH = 6.0

    // "Entre tramos, 2 min a ≤6 km/h" (la pausa de cada tramo la pone el escalón).
    private const val ENTRE_SEG = 120

    // "3 min de vuelta a la calma a ≤6 km/h."
    private const val CALMA_SEG = 180

    // Umbral: "8 min @ RPE 7"; "Afuera, la rampa son 10 min […] y la vuelta a la calma, 5 min."
    private const val RPE_UMBRAL = 7.0
    private const val RAMPA_CALLE_SEG = 600
    private const val CALMA_CALLE_SEG = 300
    private const val RAMPA_CALLE = "trote que va apurando hasta el ritmo de la fácil"

    // Específica en la calle: "en la rampa, las pausas y la vuelta a la calma da la indicación ("trote muy
    // suave o caminata")".
    private const val SUAVE_CALLE = "trote muy suave o caminata"

    // Larga y fácil: "@ RPE 6, con los primeros 5 min más lentos".
    private const val RPE_SUAVE = 6.0
    private const val ENTRADA_MIN = 5

    // Fácil: "1–2 min caminando" y "4–6 aceleraciones: 5–8 s para llegar, 10 s, 3–5 s para soltar",
    // con "60–90 s" entre una y otra. De cada rango, el punto medio o el tope (PLAN-nativo.md, "Cardio").
    private const val CAMINATA_SEG = 90
    private const val ACELERACIONES = 6
    private const val ACELERA_SEG = 7
    private const val SOSTIENE_SEG = 10
    private const val SUELTA_SEG = 4
    private const val RECUPERA_SEG = 75

    // Fácil y larga en cinta: "5 min a 7 km/h, el resto del trote a 8 km/h @ RPE 6 y 1:30 a 7 km/h.
    // Después, 6 aceleraciones de 10 s a 12 km/h […] con 1:15 a 7 km/h entre una y otra."
    private const val LENTO_KMH = 7.0
    private const val TROTE_KMH = 8.0
    private const val ACELERACION_KMH = 12.0

    // Progresiva: "los últimos 10 min @ RPE 7".
    private const val FINAL_PROGRESIVA_MIN = 10

    // Test: "2 pasadas de 20 s a 5:50/km con 1:30 suaves entre ellas y 2 min suaves antes del test",
    // "5 min caminando o trotando muy suave".
    private const val PASADAS_TEST = 2
    private const val ENTRE_PASADAS_SEG = 90
    private const val ANTES_TEST_SEG = 120
    private const val TEST = "2.400 metros a fondo"
    private const val TEST_GPS = "a fondo"

    private const val POR_MINUTO = 60
    private const val MS_POR_KMH = 3.6

    /** Sin un umbral en cinta anterior, la voz arranca en el tope de la rampa ("la primera, 8,5 km/h"). */
    val UMBRAL_INICIAL_KMH = RAMPA_KMH.last()

    /** Dónde pone el programa cada sesión: ahí arranca el selector Cinta / Calle. El test va en la calle. */
    fun lugarDe(tipo: TipoRot, p: PlanCarrera.ParametrosRotacion? = null): Lugar = when (tipo) {
        TipoRot.ESPECIFICA -> if (p?.tocaTest == true) Lugar.CALLE else Lugar.CINTA
        TipoRot.UMBRAL -> Lugar.CINTA
        TipoRot.FACIL, TipoRot.LARGA -> Lugar.CALLE
    }

    /**
     * `kmhUmbral` es la velocidad con la que terminó el último umbral en cinta (`Cardio.velocidadUmbral`):
     * la voz pide esa para los tramos y para el final de la progresiva. Es una ayuda para guiar y no
     * cambia qué toca. Con `gps`, el test termina solo al cruzar los 2.400 m.
     */
    fun guionDe(tipo: TipoRot, lugar: Lugar, p: PlanCarrera.ParametrosRotacion, kmhUmbral: Double? = null, gps: Boolean = false): Guion? = when (tipo) {
        TipoRot.ESPECIFICA -> if (!p.tocaTest) especifica(lugar, p.escalon) else if (lugar == Lugar.CALLE) test(gps) else null
        TipoRot.UMBRAL -> if (p.progresiva) progresiva(lugar, p.minFacil, kmhUmbral ?: UMBRAL_INICIAL_KMH) else umbral(lugar, p.pasoUmbral, kmhUmbral ?: UMBRAL_INICIAL_KMH)
        TipoRot.FACIL -> facil(lugar, p.minFacil)
        TipoRot.LARGA -> larga(lugar, p.minLarga)
    }

    /** Un paso a una velocidad: en cinta la lleva; en la calle se dice como ritmo. */
    private fun aVelocidad(lugar: Lugar, nombre: String, segundos: Int, kmh: Double, cuenta: Boolean = false, calma: Boolean = false) =
        Paso(
            nombre, Fin.Tiempo(segundos),
            kmh = kmh.takeIf { lugar == Lugar.CINTA },
            texto = if (lugar == Lugar.CALLE) Formato.ritmoHablado(kmh) else null,
            cuenta = cuenta, calma = calma,
        )

    /** Un paso suave: en cinta a ≤6 km/h; en la calle, con la indicación y no con un ritmo. */
    private fun suave(lugar: Lugar, nombre: String, segundos: Int, calma: Boolean = false) =
        if (lugar == Lugar.CINTA) aVelocidad(lugar, nombre, segundos, SUAVE_KMH, calma = calma)
        else Paso(nombre, Fin.Tiempo(segundos), texto = SUAVE_CALLE, calma = calma)

    private fun rampa(lugar: Lugar) =
        if (lugar == Lugar.CINTA) RAMPA_KMH.map { aVelocidad(lugar, "Rampa", RAMPA_SEG, it) }
        else listOf(Paso("Rampa", Fin.Tiempo(RAMPA_CALLE_SEG), texto = RAMPA_CALLE))

    private fun calma(lugar: Lugar) = suave(lugar, "Vuelta a la calma", if (lugar == Lugar.CINTA) CALMA_SEG else CALMA_CALLE_SEG, calma = true)

    private fun especifica(lugar: Lugar, e: PlanCarrera.Escalon): Guion {
        val tramo = jsRound(e.metros / (RITMO_KMH / MS_POR_KMH)).toInt()
        return Guion(
            "rotacion-especifica", "Específica",
            bloques = rampa(lugar) + listOf(
                aVelocidad(lugar, "Pasada", PASADA_SEG, RITMO_KMH),
                suave(lugar, "Pausa", ENTRE_SEG),
                Repetir(
                    e.meta,
                    listOf(aVelocidad(lugar, "Tramo", tramo, RITMO_KMH, cuenta = true), suave(lugar, "Pausa", e.pausa)),
                    sinUltimo = true,
                ),
                calma(lugar),
            ),
            escalon = Tramos(e.metros, e.meta, e.pausa),
        )
    }

    /** El test de 2.400 m, solo en la calle: el test termina al cruzar los metros o, sin GPS, lo termina el corredor. */
    private fun test(gps: Boolean) = Guion(
        "rotacion-test", "Test de 2.400 m",
        bloques = rampa(Lugar.CALLE) + listOf(
            Repetir(PASADAS_TEST, listOf(aVelocidad(Lugar.CALLE, "Pasada", PASADA_SEG, RITMO_KMH), suave(Lugar.CALLE, "Suave", ENTRE_PASADAS_SEG)), sinUltimo = true),
            suave(Lugar.CALLE, "Suave", ANTES_TEST_SEG),
            if (gps) Paso("Test", Fin.Distancia(ProgresoCardio.METROS_TEST.toInt()), texto = TEST_GPS) else Paso("Test", Fin.Abierto, texto = TEST),
            calma(Lugar.CALLE),
        ),
    )

    /** "2 × 8 min" son dos tramos de ocho minutos; "20 min continuos", uno de veinte. */
    private fun tramosUmbral(paso: String): Pair<Int, Int> {
        val n = Regex("\\d+").findAll(paso).map { it.value.toInt() }.toList()
        return if ('×' in paso) n.first() to n.last() else 1 to n.first()
    }

    private fun umbral(lugar: Lugar, paso: String, kmh: Double): Guion {
        val (veces, minutos) = tramosUmbral(paso)
        val tramo = Paso("Tramo", Fin.Tiempo(minutos * POR_MINUTO), kmh = kmh.takeIf { lugar == Lugar.CINTA }, rpe = RPE_UMBRAL)
        val pausa = if (lugar == Lugar.CINTA) aVelocidad(lugar, "Pausa", ENTRE_SEG, SUAVE_KMH) else Paso("Pausa", Fin.Tiempo(ENTRE_SEG))
        val salida = if (lugar == Lugar.CINTA) calma(lugar) else Paso("Vuelta a la calma", Fin.Tiempo(CALMA_CALLE_SEG), calma = true)
        return Guion(
            "rotacion-umbral", "Umbral",
            bloques = rampa(lugar) + Repetir(veces, listOf(tramo, pausa), sinUltimo = true) + salida,
        )
    }

    /** Los primeros 5 min más lentos: en cinta a 7 km/h, en la calle con la indicación. */
    private fun entrada(lugar: Lugar) =
        if (lugar == Lugar.CINTA) Paso("Rampa", Fin.Tiempo(ENTRADA_MIN * POR_MINUTO), kmh = LENTO_KMH)
        else Paso("Rampa", Fin.Tiempo(ENTRADA_MIN * POR_MINUTO), texto = "más lento que el resto")

    /** El trote @ RPE 6 (en cinta, a 8 km/h). */
    private fun trote(lugar: Lugar, minutos: Int) =
        Paso("Trote", Fin.Tiempo(minutos * POR_MINUTO), kmh = TROTE_KMH.takeIf { lugar == Lugar.CINTA }, rpe = RPE_SUAVE)

    /** Dura lo mismo que la fácil: 5 más lentos, el trote y los últimos 10 @ RPE 7, sin rampa ni pausas. */
    private fun progresiva(lugar: Lugar, minFacil: Int, kmh: Double) = Guion(
        "rotacion-progresiva", "Progresiva",
        bloques = listOf(
            entrada(lugar),
            trote(lugar, maxOf(0, minFacil - ENTRADA_MIN - FINAL_PROGRESIVA_MIN)),
            Paso("Final", Fin.Tiempo(FINAL_PROGRESIVA_MIN * POR_MINUTO), kmh = kmh.takeIf { lugar == Lugar.CINTA }, rpe = RPE_UMBRAL),
            if (lugar == Lugar.CINTA) calma(lugar) else Paso("Vuelta a la calma", Fin.Tiempo(CALMA_CALLE_SEG), calma = true),
        ),
    )

    private fun facil(lugar: Lugar, minutos: Int): Guion {
        val cinta = lugar == Lugar.CINTA
        val aceleraciones =
            if (cinta) Repetir(
                ACELERACIONES,
                listOf(Paso("Aceleración", Fin.Tiempo(SOSTIENE_SEG), kmh = ACELERACION_KMH), Paso("Suave", Fin.Tiempo(RECUPERA_SEG), kmh = LENTO_KMH)),
            ) else Repetir(
                ACELERACIONES,
                listOf(
                    Paso("Acelerá", Fin.Tiempo(ACELERA_SEG)),
                    Paso("Sostené", Fin.Tiempo(SOSTIENE_SEG)),
                    Paso("Soltá", Fin.Tiempo(SUELTA_SEG)),
                    Paso("Suave", Fin.Tiempo(RECUPERA_SEG)),
                ),
            )
        return Guion(
            "rotacion-facil", "Fácil",
            bloques = listOf(
                entrada(lugar),
                trote(lugar, minutos - ENTRADA_MIN),
                if (cinta) Paso("Suave", Fin.Tiempo(CAMINATA_SEG), kmh = LENTO_KMH) else Paso("Caminata", Fin.Tiempo(CAMINATA_SEG)),
                aceleraciones,
            ),
        )
    }

    private fun larga(lugar: Lugar, minutos: Int) = Guion("rotacion-larga", "Larga", bloques = listOf(entrada(lugar), trote(lugar, minutos - ENTRADA_MIN)))
}
