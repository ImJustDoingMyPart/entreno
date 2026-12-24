package entreno.nucleo

/**
 * Posturas de yoga comunes para programar como cualquier ejercicio, en segundos (`3x30s@7`). No se
 * siembran: aparecen al elegir un ejercicio y se guardan recién cuando se usan, con un id fijo para que no
 * se dupliquen. Desde ahí son del usuario, que les puede cambiar todo.
 *
 * El estímulo por músculo es una heurística, como en el resto de los ejercicios. Las de
 * equilibrio, estiramiento y descanso van sin músculos: no suman volumen y entran sin RPE.
 */
object Posturas {
    /** Con qué arranca al agregarla a un día una postura que no trabaja un músculo. */
    const val PRESCRIPCION_SUAVE = "1x60s"

    /** Con qué arranca una de las que sí. */
    const val PRESCRIPCION = "3x30s@7"

    private fun postura(clave: String, nombre: String, musculos: Map<String, Double>, indicaciones: String) = Ejercicio(
        id = "yoga-$clave", nombre = nombre, nivel = Nivel.ACCESORIO, padreId = null, variantes = emptyList(),
        corporal = true, musculos = musculos, e1rmRef = null, clase = Clase.YOGA, indicaciones = indicaciones,
    )

    val CATALOGO: List<Ejercicio> = listOf(
        postura("utkatasana", "Silla (Utkatasana)", mapOf("cuádriceps" to 1.0, "glúteos" to 0.5),
            "Pies juntos o al ancho de la cadera. Bajá la cadera como para sentarte, con los muslos lo más paralelos al piso que puedas y los brazos estirados arriba. Más difícil: más abajo, o pulsos cortos al final."),
        postura("utkata-konasana", "Diosa (Utkata Konasana)", mapOf("aductores" to 1.0, "cuádriceps" to 1.0, "glúteos" to 0.5),
            "Pies bien separados con las puntas hacia afuera. Bajá con el torso vertical y las rodillas en la dirección de los pies. Más difícil: más abajo, o con los talones levantados."),
        postura("virabhadrasana-2", "Guerrero II (Virabhadrasana II)", mapOf("cuádriceps" to 1.0, "glúteos" to 0.5, "aductores" to 0.5),
            "Paso largo, rodilla de adelante a 90° sobre el tobillo, pierna de atrás estirada y brazos abiertos en línea. Se cuenta por lado: los segundos con una pierna y después con la otra."),
        postura("virabhadrasana-3", "Guerrero III (Virabhadrasana III)", mapOf("glúteos" to 1.0, "isquiotibiales" to 0.5, "espalda baja" to 0.5),
            "En una pierna, torso y pierna libre paralelos al piso y la cadera sin abrirse. Se cuenta por lado. Más fácil: con las manos en una pared."),
        postura("setu-bandha", "Puente (Dwi Pada Pitham)", mapOf("glúteos" to 1.0, "isquiotibiales" to 0.5, "espalda alta" to 0.5),
            "Boca arriba, pies apoyados y cadera arriba. Brazos a los lados empujando el piso, con las escápulas juntas y abajo. Más difícil: con un pie levantado."),
        postura("salabhasana", "Langosta (Salabhasana)", mapOf("espalda baja" to 1.0, "glúteos" to 0.5, "espalda alta" to 0.5),
            "Boca abajo, levantá el pecho, los brazos y las piernas mirando al piso. Alargá el cuerpo antes que subir más. Más fácil: solo el torso o solo las piernas."),
        postura("phalakasana", "Plancha (Phalakasana)", mapOf("abdominales" to 1.0, "deltoides anterior" to 0.5),
            "Manos bajo los hombros y el cuerpo recto de la cabeza a los talones. Se corta cuando la cadera se cae. Más difícil: pies elevados o un pie en el aire."),
        postura("chaturanga", "Chaturanga Dandasana", mapOf("pecho" to 1.0, "tríceps" to 1.0, "deltoides anterior" to 0.5, "abdominales" to 0.5),
            "Plancha baja: codos a 90° pegados al torso y el cuerpo recto. Más fácil: rodillas apoyadas. Más difícil: pies elevados."),
        postura("vasisthasana", "Plancha lateral (Vasisthasana)", mapOf("abdominales" to 1.0, "deltoides" to 0.5),
            "Sobre una mano, con el hombro encima de la muñeca y la cadera alta. Se cuenta por lado. Más fácil: antebrazo o rodilla de abajo apoyados."),
        postura("navasana", "Barco (Navasana)", mapOf("abdominales" to 1.0),
            "Sentado en equilibrio, piernas en el aire y pecho abierto, sin redondear la espalda baja. Más fácil: rodillas dobladas."),
        postura("ashta-chandrasana", "Zancada alta (Ashta Chandrasana)", mapOf("cuádriceps" to 1.0, "glúteos" to 1.0, "aductores" to 0.5),
            "Paso largo, rodilla de adelante a 90°, talón de atrás en el aire, torso vertical y brazos arriba. Se cuenta por lado. Más fácil: con la rodilla de atrás apoyada."),
        postura("dhanurasana", "Arco (Dhanurasana)", mapOf("espalda baja" to 1.0, "glúteos" to 0.5, "isquiotibiales" to 0.5),
            "Boca abajo, agarrate los tobillos y empujalos hacia atrás para levantar el pecho y los muslos. Más fácil: una pierna por vez."),
        postura("purvottanasana", "Plancha invertida (Purvottanasana)", mapOf("glúteos" to 1.0, "espalda alta" to 0.5, "tríceps" to 0.5, "isquiotibiales" to 0.5),
            "Boca arriba sobre las manos y los talones, con la cadera arriba, el cuerpo recto y las escápulas juntas. Más fácil: rodillas dobladas, en mesa."),
        postura("delfin", "Delfín (Ardha Pincha Mayurasana)", mapOf("deltoides" to 1.0, "espalda alta" to 0.5),
            "Antebrazos en el piso, cadera arriba y cabeza en el aire, empujando el piso con los antebrazos. Más difícil: pies más cerca de los codos."),
        postura("vrksasana", "Árbol (Vrksasana)", emptyMap(),
            "En una pierna, la planta del otro pie contra el muslo o la pantorrilla, nunca contra la rodilla. Es de equilibrio. Se cuenta por lado."),
        postura("bhujangasana", "Cobra (Bhujangasana)", mapOf("espalda baja" to 0.5),
            "Boca abajo, manos bajo los hombros. Subí el pecho con la espalda, casi sin empujar con las manos, y los hombros lejos de las orejas."),
        postura("adho-mukha", "Perro boca abajo (Adho Mukha Svanasana)", mapOf("deltoides" to 0.5),
            "Manos y pies en el piso, cadera arriba y atrás. Primero la espalda larga, después las piernas estiradas; los talones no tienen que tocar."),
        postura("kapotasana", "Paloma (Eka Pada Rajakapotasana)", emptyMap(),
            "Pierna de adelante doblada en el piso y la de atrás estirada, con la cadera pareja. Es de estiramiento: sin dolor en la rodilla. Se cuenta por lado."),
        postura("balasana", "Niño (Balasana)", emptyMap(),
            "De rodillas, sentado sobre los talones, torso adelante y frente al piso. Es de descanso: respiración lenta."),
        postura("virabhadrasana-1", "Guerrero I (Virabhadrasana I)", mapOf("cuádriceps" to 1.0, "glúteos" to 0.5),
            "Paso largo, rodilla de adelante a 90°, pie de atrás apoyado y girado, cadera hacia adelante y brazos arriba. Se cuenta por lado."),
        postura("parsvakonasana", "Ángulo lateral (Utthita Parsvakonasana)", mapOf("cuádriceps" to 1.0, "aductores" to 0.5, "abdominales" to 0.5),
            "Desde el guerrero II, antebrazo sobre el muslo y el otro brazo estirado en línea con la pierna de atrás. Se cuenta por lado. Más difícil: la mano al piso."),
        postura("trikonasana", "Triángulo (Utthita Trikonasana)", emptyMap(),
            "Piernas abiertas y estiradas, torso hacia un lado con una mano en la pierna o un bloque y la otra al techo. Se cuenta por lado."),
        postura("ardha-chandrasana", "Media luna (Ardha Chandrasana)", mapOf("glúteos" to 1.0, "isquiotibiales" to 0.5),
            "En una pierna, la mano de ese lado al piso o a un bloque, la otra pierna en el aire y la cadera abierta. Se cuenta por lado. Más fácil: con la espalda contra una pared."),
        postura("garudasana", "Águila (Garudasana)", mapOf("cuádriceps" to 0.5, "aductores" to 0.5),
            "De pie, rodillas dobladas, una pierna cruzada sobre la otra y los brazos entrelazados adelante. Se cuenta por lado. Más fácil: la punta del pie al piso."),
        postura("natarajasana", "Bailarín (Natarajasana)", emptyMap(),
            "En una pierna, agarrate el pie de atrás y empujalo contra la mano mientras el torso va adelante. Se cuenta por lado. Más fácil: con una mano en la pared."),
        postura("bakasana", "Cuervo (Bakasana)", mapOf("abdominales" to 1.0, "deltoides anterior" to 1.0, "tríceps" to 0.5),
            "En cuclillas, manos al piso y rodillas contra los brazos. Llevá el peso adelante hasta despegar los pies, mirando adelante. Más fácil: un pie por vez."),
        postura("urdhva-dhanurasana", "Rueda (Urdhva Dhanurasana)", mapOf("espalda baja" to 1.0, "glúteos" to 1.0, "deltoides" to 0.5, "tríceps" to 0.5),
            "Boca arriba, manos junto a las orejas y pies apoyados, empujá hasta arquear todo el cuerpo. Pide hombros y espalda en calor. Más fácil: el puente."),
        postura("ustrasana", "Camello (Ustrasana)", mapOf("espalda baja" to 0.5, "glúteos" to 0.5),
            "De rodillas, cadera adelante y pecho arriba, con las manos en la cintura o en los talones. Abrí desde el pecho, sin colapsar la espalda baja."),
        postura("urdhva-mukha", "Perro boca arriba (Urdhva Mukha Svanasana)", mapOf("espalda baja" to 0.5, "tríceps" to 0.5),
            "Boca abajo, brazos estirados, pecho adelante y muslos en el aire: solo tocan el piso las manos y los empeines."),
        postura("malasana", "Guirnalda (Malasana)", emptyMap(),
            "En cuclillas profundas, con los codos abriendo las rodillas y la espalda larga. Más fácil: algo bajo los talones."),
        postura("uttanasana", "Flexión de pie (Uttanasana)", emptyMap(),
            "De pie, doblate desde la cadera y dejá caer el torso. Las rodillas se pueden doblar para no tironear."),
        postura("paschimottanasana", "Pinza sentada (Paschimottanasana)", emptyMap(),
            "Sentado con las piernas estiradas, llevá el torso adelante desde la cadera, sin redondear la espalda para llegar más lejos."),
        postura("baddha-konasana", "Mariposa (Baddha Konasana)", emptyMap(),
            "Sentado, plantas de los pies juntas y rodillas hacia afuera, con la espalda larga. No empujes las rodillas con las manos."),
        postura("matsyendrasana", "Torsión sentada (Ardha Matsyendrasana)", emptyMap(),
            "Sentado, un pie del otro lado del muslo contrario y el torso girado hacia la rodilla de arriba. Alargá al inhalar y girá al exhalar. Se cuenta por lado."),
        postura("sarvangasana", "Vela (Salamba Sarvangasana)", emptyMap(),
            "Boca arriba, piernas al techo y manos sosteniendo la espalda; el peso va en los hombros, no en el cuello, y la cabeza no se gira. Con molestias de cuello, mejor las piernas contra la pared."),
        postura("tadasana", "Montaña (Tadasana)", emptyMap(),
            "De pie, peso parejo en los dos pies, piernas activas y coronilla al techo. Es la base de las posturas de pie."),
        postura("savasana", "Savasana", emptyMap(),
            "Boca arriba, brazos y piernas sueltos, sin hacer nada. Es el descanso del final."),
    )

    /** Las guardadas sin archivar y, de las del catálogo, las que todavía no se usaron. */
    fun elegibles(guardados: Map<String, Ejercicio>): List<Ejercicio> =
        (guardados.values.filter { it.clase == Clase.YOGA && it.archivado != true } + CATALOGO.filter { it.id !in guardados }).sortedBy { it.nombre.replace('Á', 'A').replace('Í', 'I') }

    private fun postura(id: String, guardados: Map<String, Ejercicio>) = (guardados[id] ?: CATALOGO.find { it.id == id })?.takeIf { it.clase == Clase.YOGA }

    /** La prescripción con que entra un ejercicio nuevo en un día. */
    fun inicial(id: String, guardados: Map<String, Ejercicio>): String {
        val x = postura(id, guardados) ?: return "3x8@8"
        return if (x.musculos.isEmpty()) PRESCRIPCION_SUAVE else PRESCRIPCION
    }

    /** Al cambiar el ejercicio de un lugar queda lo prescrito, salvo al pasar de repeticiones a una postura o al revés. */
    fun alCambiar(slot: Slot, id: String, guardados: Map<String, Ejercicio>): String {
        val enSegundos = (Notacion.interpretar(slot.prescripcion) as? Resultado.Ok)?.valor?.grupos?.all { it.segundos == true } == true
        val aPostura = postura(id, guardados) != null
        val cambia = if (aPostura) !enSegundos else enSegundos && postura(slot.ejercicioId, guardados) != null
        return if (cambia) inicial(id, guardados) else slot.prescripcion
    }
}
