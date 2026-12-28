package entreno.nucleo

/**
 * Los ejercicios que la app ya trae, de todos los tipos. No se siembran: aparecen al elegir y se guardan
 * recién cuando se usan, con un id fijo; desde ahí son del usuario. Sumar un tipo es sumar una lista acá.
 *
 * Ninguno es variante de otro: una variante toma prestado el máximo de su raíz, y un rumano no arranca con
 * el del peso muerto. Pausa, pines, bloques y demás se tildan en cada uno.
 */
object Catalogo {
    /** `alias` son otros nombres: sirven para buscar y para reconocer uno que ya estaba cargado. */
    data class Entrada(val ejercicio: Ejercicio, val alias: List<String> = emptyList(), val estira: String? = null)

    data class Opcion(val ejercicio: Ejercicio, val grupo: String, val detalle: String?, private val busqueda: String) {
        fun coincide(texto: String) = llano(texto).split(' ').all { it in busqueda }
    }

    private val TILDES = "áéíóúü".zip("aeiouu").toMap()

    /** Para comparar y buscar: minúsculas y sin tildes. */
    fun llano(s: String): String = s.trim().lowercase().map { TILDES[it] ?: it }.joinToString("")

    /** Los músculos que se ofrecen, escritos siempre igual: el volumen se suma por nombre. */
    val MUSCULOS = listOf(
        "pecho", "deltoides", "deltoides anterior", "tríceps", "dorsales", "espalda alta", "bíceps", "abdominales",
        "espalda baja", "glúteos", "cuádriceps", "isquiotibiales", "aductores", "gemelos",
    )

    /** "pecho, tríceps ½" */
    private fun leer(m: String) = m.split(", ").associate { it.removeSuffix(" ½") to if (it.endsWith(" ½")) 0.5 else 1.0 }

    private fun fuerza(clave: String, nombre: String, patron: Patron, nivel: Nivel, musculos: String, vararg alias: String, cuerpo: Boolean = false) = Entrada(
        Ejercicio(
            "fuerza-$clave", nombre, nivel, null, emptyList(), cuerpo, leer(musculos), null,
            medida = if (cuerpo) Medida.CUERPO else Medida.PESO, patron = patron,
        ),
        alias.toList(),
    )

    val FUERZA: List<Entrada> = listOf(
        fuerza("sentadilla", "Sentadilla", Patron.SENTADILLA, Nivel.BASICO, "cuádriceps, glúteos, aductores, espalda baja ½", "sentadilla barra baja", "sentadilla trasera", "squat"),
        fuerza("sentadilla-frontal", "Sentadilla frontal", Patron.SENTADILLA, Nivel.SECUNDARIO, "cuádriceps, glúteos, aductores ½, espalda alta ½", "front squat"),
        fuerza("bulgara", "Sentadilla búlgara con barra", Patron.SENTADILLA, Nivel.ACCESORIO, "cuádriceps, glúteos, aductores ½", "split squat"),
        fuerza("zancadas", "Zancadas con barra", Patron.SENTADILLA, Nivel.ACCESORIO, "cuádriceps, glúteos, aductores ½", "estocadas", "lunges"),
        fuerza("peso-muerto", "Peso muerto", Patron.BISAGRA, Nivel.BASICO, "glúteos, espalda baja, isquiotibiales ½, aductores ½, cuádriceps ½", "peso muerto convencional", "deadlift"),
        fuerza("sumo", "Peso muerto sumo", Patron.BISAGRA, Nivel.SECUNDARIO, "glúteos, cuádriceps, aductores, isquiotibiales ½, espalda baja ½"),
        fuerza("rumano", "Peso muerto rumano", Patron.BISAGRA, Nivel.SECUNDARIO, "isquiotibiales, glúteos, espalda baja ½", "rumano", "rdl"),
        fuerza("piernas-rigidas", "Peso muerto piernas rígidas", Patron.BISAGRA, Nivel.SECUNDARIO, "isquiotibiales, glúteos ½, espalda baja ½", "stiff leg"),
        fuerza("buenos-dias", "Buenos días", Patron.BISAGRA, Nivel.SECUNDARIO, "isquiotibiales, espalda baja, glúteos ½", "good morning"),
        fuerza("hip-thrust", "Hip thrust con barra", Patron.BISAGRA, Nivel.SECUNDARIO, "glúteos, isquiotibiales ½", "hip thrust", "empuje de cadera"),
        fuerza("puente-gluteos", "Puente de glúteos con barra", Patron.BISAGRA, Nivel.ACCESORIO, "glúteos, isquiotibiales ½", "glute bridge", "puente de glúteos"),
        fuerza("banca", "Press banca", Patron.EMPUJE, Nivel.BASICO, "pecho, tríceps ½, deltoides anterior ½", "banca", "press de banca", "press plano", "bench press"),
        fuerza("inclinado", "Press inclinado con barra", Patron.EMPUJE, Nivel.SECUNDARIO, "pecho, deltoides anterior, tríceps ½", "banca inclinada", "press inclinado"),
        fuerza("militar", "Press militar", Patron.EMPUJE, Nivel.SECUNDARIO, "deltoides, tríceps ½", "press de hombros con barra", "overhead press", "ohp"),
        fuerza("push-press", "Push press", Patron.EMPUJE, Nivel.SECUNDARIO, "deltoides, tríceps ½, cuádriceps ½", "press con impulso"),
        fuerza("fondos", "Fondos en paralelas", Patron.EMPUJE, Nivel.ACCESORIO, "pecho, tríceps, deltoides anterior ½", "fondos", "dips", cuerpo = true),
        fuerza("flexiones", "Flexiones", Patron.EMPUJE, Nivel.ACCESORIO, "pecho, tríceps ½", "flexiones de brazos", "lagartijas", "push ups", cuerpo = true),
        fuerza("remo", "Remo con barra", Patron.TRACCION, Nivel.SECUNDARIO, "espalda alta, dorsales, bíceps ½, espalda baja ½", "remo", "row"),
        fuerza("pendlay", "Remo Pendlay", Patron.TRACCION, Nivel.SECUNDARIO, "espalda alta, dorsales, bíceps ½, espalda baja ½", "pendlay"),
        fuerza("dominadas", "Dominadas", Patron.TRACCION, Nivel.ACCESORIO, "dorsales, bíceps ½, espalda alta ½", "dominadas pronas", "pull ups", cuerpo = true),
        fuerza("dominadas-supinas", "Dominadas supinas", Patron.TRACCION, Nivel.ACCESORIO, "dorsales, bíceps ½", "chin ups", cuerpo = true),
        fuerza("dominadas-neutras", "Dominadas neutras", Patron.TRACCION, Nivel.ACCESORIO, "dorsales, bíceps ½, espalda alta ½", cuerpo = true),
        fuerza("remo-invertido", "Remo invertido", Patron.TRACCION, Nivel.ACCESORIO, "espalda alta, dorsales, bíceps ½", "remo australiano", cuerpo = true),
        fuerza("encogimientos", "Encogimientos con barra", Patron.TRACCION, Nivel.ACCESORIO, "espalda alta", "shrugs", "trapecio"),
        fuerza("curl", "Curl con barra", Patron.AISLADO, Nivel.ACCESORIO, "bíceps", "curl de bíceps", "curl"),
        fuerza("curl-prono", "Curl prono con barra", Patron.AISLADO, Nivel.ACCESORIO, "bíceps", "curl de bíceps prono", "curl invertido"),
        fuerza("press-frances", "Press francés con barra", Patron.AISLADO, Nivel.ACCESORIO, "tríceps", "press francés", "skullcrusher"),
        fuerza("talones", "Elevación de talones con barra", Patron.AISLADO, Nivel.ACCESORIO, "gemelos", "calf raise"),
        fuerza("piernas-colgado", "Elevación de piernas colgado", Patron.AISLADO, Nivel.ACCESORIO, "abdominales", "leg raises", cuerpo = true),
        fuerza("rueda", "Rueda abdominal", Patron.AISLADO, Nivel.ACCESORIO, "abdominales", "ab wheel", cuerpo = true),
    )

    private fun estirar(clave: String, nombre: String, estira: String, indicaciones: String, vararg alias: String) = Entrada(
        Ejercicio(
            "estirar-$clave", nombre, Nivel.ACCESORIO, null, emptyList(), true, emptyMap(), null,
            clase = Clase.ESTIRAMIENTO, indicaciones = indicaciones, medida = Medida.SEGUNDOS,
        ),
        alias.toList(), estira,
    )

    /** Sin músculos, para que no sumen volumen; qué estira cada uno va en `estira`. */
    val ESTIRAMIENTOS: List<Entrada> = listOf(
        estirar("pancake", "Pancake", "aductores e isquiotibiales", "Sentado con las piernas abiertas y estiradas, llevá el pecho hacia el piso inclinando la cadera, sin redondear la espalda. Más fácil: sentado sobre un almohadón.", "straddle"),
        estirar("spagat-lateral", "Apertura lateral (middle split)", "aductores", "Piernas abiertas hacia los costados, manos en el piso y la cadera bajando de a poco. Más fácil: con los antebrazos en un banco.", "spagat lateral"),
        estirar("spagat-frontal", "Apertura frontal (front split)", "isquiotibiales y flexores de cadera", "Una pierna adelante y la otra atrás, con la cadera mirando al frente. Se cuenta por lado. Más fácil: con las manos en bloques.", "spagat"),
        estirar("rana", "Rana", "aductores", "En cuatro apoyos con las rodillas bien abiertas y los pies en línea con ellas. Llevá la cadera hacia atrás.", "frog"),
        estirar("couch", "Couch stretch", "cuádriceps y flexores de cadera", "Rodilla de atrás contra la pared con el empeine apoyado, el otro pie adelante. Apretá el glúteo y levantá el torso. Se cuenta por lado.", "psoas"),
        estirar("zancada", "Flexor de cadera en zancada", "flexores de cadera", "Rodilla de atrás en el piso. Apretá el glúteo de ese lado y llevá la cadera hacia adelante sin arquear la espalda. Se cuenta por lado.", "psoas"),
        estirar("noventa", "90/90", "glúteos y rotadores de cadera", "Sentado, las dos piernas a 90°, una adelante y otra al costado. Inclinate sobre la de adelante con la espalda larga. Se cuenta por lado."),
        estirar("figura-4", "Figura 4 acostado", "glúteos", "Boca arriba, un tobillo sobre la rodilla contraria. Traé esa pierna hacia el pecho. Se cuenta por lado.", "piriforme"),
        estirar("isquios-banda", "Isquiotibiales acostado con banda", "isquiotibiales", "Boca arriba, una banda en la planta del pie. Subí la pierna estirada sin despegar la cadera. Se cuenta por lado."),
        estirar("cuadriceps", "Cuádriceps de pie", "cuádriceps", "De pie, talón al glúteo, rodillas juntas y cadera hacia adelante. Se cuenta por lado."),
        estirar("gemelos", "Gemelos en la pared", "gemelos", "Manos en la pared, pierna de atrás estirada y talón en el piso. Se cuenta por lado."),
        estirar("soleo", "Sóleo en la pared", "sóleo y tobillo", "Como el de gemelos, con la rodilla de atrás doblada y el talón en el piso. Se cuenta por lado."),
        estirar("pectoral", "Pectoral en el marco", "pecho y deltoides anterior", "Antebrazo en el marco de una puerta, codo a la altura del hombro. Girá el torso hacia el otro lado. Se cuenta por lado."),
        estirar("dorsal-banco", "Dorsales en el banco", "dorsales y tríceps", "De rodillas, codos en un banco y manos hacia la nuca. Bajá el pecho hacia el piso."),
        estirar("colgarse", "Colgarse de la barra", "dorsales y hombros", "Colgado con los brazos estirados y el cuerpo suelto. Más fácil: con los pies apenas apoyados.", "dead hang"),
        estirar("hombro", "Hombro cruzado", "deltoides posterior", "Un brazo estirado por delante del pecho; el otro lo acerca. Se cuenta por lado."),
        estirar("munecas", "Muñecas en el piso", "antebrazos", "En cuatro apoyos, con los dedos hacia las rodillas. Llevá el peso hacia atrás con las palmas apoyadas.", "antebrazos"),
        estirar("cuello", "Cuello lateral", "trapecio y cuello", "Llevá una oreja hacia el hombro, con el otro hombro abajo. La mano acompaña, no tira. Se cuenta por lado."),
    )

    val TODO: List<Entrada> = FUERZA + Posturas.CATALOGO.map { Entrada(it) } + ESTIRAMIENTOS

    private val porId = TODO.associateBy { it.ejercicio.id }
    private val porNombre = TODO.flatMap { e -> (listOf(e.ejercicio.nombre) + e.alias).map { (e.ejercicio.clase to llano(it)) to e } }
        .groupBy({ it.first }, { it.second }).filterValues { it.size == 1 }.mapValues { it.value.single() }

    /** El del catálogo que se llama así, o tiene ese alias. Si con ese tipo no está, sirve el de otro cuando es uno solo. */
    fun porNombre(nombre: String, clase: Clase?): Ejercicio? {
        val n = llano(nombre)
        porNombre[clase to n]?.let { return it.ejercicio }
        return porNombre.filterKeys { it.second == n }.values.singleOrNull()?.ejercicio
    }

    /** La entrada que corresponde a un ejercicio, sea del catálogo o uno propio que se llama igual. */
    fun entrada(x: Ejercicio): Entrada? = porId[x.id] ?: porNombre[x.clase to llano(x.nombre)]

    fun patron(x: Ejercicio): Patron? = if (x.clase != null) null else x.patron ?: entrada(x)?.ejercicio?.patron

    fun nombre(c: Clase?): String = when (c) {
        null -> "Fuerza"
        Clase.YOGA -> "Yoga"
        Clase.ESTIRAMIENTO -> "Estiramiento"
        Clase.JIUJITSU -> "Jiu-jitsu"
        Clase.OTRO -> "Otro"
    }

    /** Lo que suele anotarse de cada tipo. */
    fun medida(c: Clase?): Medida = when (c) {
        null -> Medida.PESO
        Clase.OTRO -> Medida.REPETICIONES
        else -> Medida.SEGUNDOS
    }

    fun grupo(x: Ejercicio, todos: Map<String, Ejercicio>): String = when (x.clase) {
        null -> (patron(x) ?: patron(Variantes.raiz(x, todos)))?.nombre ?: "Otros de fuerza"
        Clase.YOGA -> if (x.musculos.isEmpty()) "Yoga: equilibrio, estiramiento y descanso" else "Yoga: trabajan músculo"
        else -> nombre(x.clase)
    }

    /** El orden de los grupos en las listas. */
    val GRUPOS: List<String> = Patron.entries.map { it.nombre } + "Otros de fuerza" +
        listOf("Yoga: trabajan músculo", "Yoga: equilibrio, estiramiento y descanso") + listOf(Clase.ESTIRAMIENTO, Clase.JIUJITSU, Clase.OTRO).map(::nombre)

    fun musculos(x: Ejercicio): String? = x.musculos.entries.joinToString(", ") { (m, f) -> if (f == 1.0) m else if (f == 0.5) "$m ½" else "$m ${fmt(f)}" }.ifEmpty { null }

    private fun opcion(x: Ejercicio, todos: Map<String, Ejercicio>): Opcion {
        val e = entrada(x)
        val detalle = musculos(x) ?: e?.estira
        return Opcion(x, grupo(x, todos), detalle, llano((listOf(x.nombre) + e?.alias.orEmpty() + listOfNotNull(detalle, x.variantes.joinToString(" "))).joinToString(" ")))
    }

    fun coincide(x: Ejercicio, todos: Map<String, Ejercicio>, texto: String) = opcion(x, todos).coincide(texto)

    /** Todo lo que se puede poner en un día: lo guardado sin archivar y lo del catálogo que todavía no se usó. */
    fun elegibles(guardados: Map<String, Ejercicio>): List<Opcion> {
        val ya = guardados.values.mapNotNull { entrada(it)?.ejercicio?.id }.toSet()
        return (guardados.values.filter { it.archivado != true } + TODO.map { it.ejercicio }.filter { it.id !in guardados && it.id !in ya })
            .map { opcion(it, guardados) }.sortedWith(compareBy({ GRUPOS.indexOf(it.grupo) }, { it.ejercicio.nivel.ordinal }, { llano(it.ejercicio.nombre) }))
    }

    private fun buscar(id: String, guardados: Map<String, Ejercicio>) = guardados[id] ?: porId[id]?.ejercicio

    /** La prescripción con que entra un ejercicio nuevo en un día. */
    fun inicial(id: String, guardados: Map<String, Ejercicio>): String {
        val x = buscar(id, guardados) ?: return "3x8@8"
        return when (x.anota) {
            Medida.PESO, Medida.CUERPO -> "3x8@8"
            Medida.REPETICIONES -> "3x10"
            Medida.SEGUNDOS -> when {
                x.clase == Clase.ESTIRAMIENTO -> "2x45s"
                x.clase == Clase.JIUJITSU -> "3x60s"
                x.musculos.isEmpty() -> Posturas.PRESCRIPCION_SUAVE
                else -> Posturas.PRESCRIPCION
            }
        }
    }

    /** Al cambiar el ejercicio de un lugar queda lo prescrito, salvo al pasar de repeticiones a segundos o al revés. */
    fun alCambiar(slot: Slot, id: String, guardados: Map<String, Ejercicio>): String {
        fun enSegundos(x: String) = buscar(x, guardados)?.anota == Medida.SEGUNDOS
        val escrita = (Notacion.interpretar(slot.prescripcion) as? Resultado.Ok)?.valor?.grupos?.all { it.segundos == true } == true
        val cambia = if (enSegundos(id)) !escrita else escrita && enSegundos(slot.ejercicioId)
        return if (cambia) inicial(id, guardados) else slot.prescripcion
    }
}
