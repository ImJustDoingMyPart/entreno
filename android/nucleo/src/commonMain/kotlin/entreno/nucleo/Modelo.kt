package entreno.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * El modelo, igual al de `src/lib/db.ts`. Regla de la especificación (principio 4): solo se guardan
 * hechos. Nada de e1RM, porcentajes ni volúmenes acá: todo eso se calcula en `Calculos.kt`.
 *
 * El JSON es el del respaldo de la PWA: un campo opcional en TypeScript (`x?: T`) es acá nullable con
 * `null` por defecto, y uno obligatorio que admite null (`x: T | null`) es nullable sin defecto. Con
 * `explicitNulls = false` los null no se escriben; la PWA lee igual un campo ausente que uno en null.
 */
val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    // Un tipo o una medida de una versión más nueva se lee como ausente: no hace fallar la importación.
    coerceInputValues = true
}

@Serializable
enum class Nivel { @SerialName("basico") BASICO, @SerialName("secundario") SECUNDARIO, @SerialName("accesorio") ACCESORIO }

@Serializable
enum class Clase {
    @SerialName("yoga") YOGA,
    @SerialName("estiramiento") ESTIRAMIENTO,
    @SerialName("jiujitsu") JIUJITSU,
    @SerialName("otro") OTRO,
}

/** Qué se anota de una serie. Que se cuente en segundos lo dice la prescripción; esto decide con qué arranca. */
@Serializable
enum class Medida {
    /** Kilos y repeticiones. */
    @SerialName("peso") PESO,
    /** Repeticiones, y el lastre si se lleva. */
    @SerialName("cuerpo") CUERPO,
    /** Cuánto dura, sin peso. */
    @SerialName("segundos") SEGUNDOS,
    /** Solo cuántas, sin peso. */
    @SerialName("repeticiones") REPETICIONES,
}

/** El movimiento de un ejercicio de fuerza: agrupa las listas y dice qué variantes tienen sentido. */
@Serializable
enum class Patron(val nombre: String) {
    @SerialName("sentadilla") SENTADILLA("Sentadilla y piernas"),
    @SerialName("bisagra") BISAGRA("Bisagra de cadera"),
    @SerialName("empuje") EMPUJE("Empuje"),
    @SerialName("traccion") TRACCION("Tracción"),
    @SerialName("aislado") AISLADO("Brazos, gemelos y abdomen"),
}

@Serializable
data class Ejercicio(
    val id: String,
    val nombre: String,
    val nivel: Nivel,
    /** Secundario o variante que cuelga de un básico (sentadilla con pines → sentadilla). */
    val padreId: String?,
    /** Modificadores: pausa, tempo 0-0-2, pines, agarre cerrado, cinto… */
    val variantes: List<String>,
    /** Peso corporal + lastre: la carga registrada es el lastre (negativa si es asistido). */
    val corporal: Boolean,
    /** Estímulo por músculo, con conteo fraccional: 1 el objetivo, 0,5 los indirectos. */
    val musculos: Map<String, Double>,
    /** e1RM de referencia fijado a mano; si es null, se toma del historial. */
    val e1rmRef: Double?,
    /** La única carga que hay (la kettlebell de 18 kg): se progresa solo en repeticiones. */
    val cargaFija: Double? = null,
    /** Primera carga del calentamiento; sin valor, la barra vacía. */
    val calentarDesde: Double? = null,
    val archivado: Boolean? = null,
    /** Solo en un básico: la combinación de la familia que da el registro general. Ausente, él mismo. */
    val referenciaId: String? = null,
    /** De qué tipo es; ausente, fuerza. Agrupa y filtra las listas, y el nivel solo cuenta en fuerza. */
    val clase: Clase? = null,
    /** Cómo se hace, para leer antes de la serie. */
    val indicaciones: String? = null,
    /** Qué se anota. Ausente en lo de antes: se lee con [anota]. */
    val medida: Medida? = null,
    val patron: Patron? = null,
) {
    val anota: Medida get() = medida ?: when {
        clase == Clase.YOGA -> Medida.SEGUNDOS
        corporal -> Medida.CUERPO
        else -> Medida.PESO
    }
    val pidePeso: Boolean get() = anota == Medida.PESO || anota == Medida.CUERPO

    /** Lo que se anota sin peso cuenta como el cuerpo sin lastre, y en repeticiones no se le sugiere sumarlo. */
    fun anotando(m: Medida) = copy(
        medida = m, corporal = m != Medida.PESO,
        cargaFija = if (m == Medida.REPETICIONES) 0.0 else cargaFija.takeIf { medida != Medida.REPETICIONES },
    )
}

@Serializable
data class Slot(
    val id: String,
    val ejercicioId: String,
    val prescripcion: String,
    /** En superserie con el slot anterior: el play alterna entre los dos. */
    val superserie: Boolean,
    /** Se puede dejar afuera desde Hoy sin tocar la plantilla. */
    val opcional: Boolean? = null,
    /** La prescripción de cada semana del ciclo ([Periodizacion]); `prescripcion` repite la primera. Ausente: igual todas. */
    val semanas: List<String>? = null,
)

@Serializable
data class Plantilla(
    val id: String,
    val nombre: String,
    val slots: List<Slot>,
    /** En un programa con días fijos, cuáles de la semana (1 es lunes). */
    val dias: List<Int>? = null,
)

@Serializable
data class Programa(
    val id: String,
    val nombre: String,
    val activo: Boolean,
    /** La rotación: Día 1 → 2 → 3 → 1… Secuencia, no calendario. */
    val plantillas: List<Plantilla>,
    /** Cuántas semanas (vueltas a la rotación) dura el ciclo; ausente, no tiene semanas. */
    val semanas: Int? = null,
    /** Los días van en días fijos de la semana ([Calendario]) y no en rotación. */
    val fijos: Boolean? = null,
    /** El último ciclo para el que ya se contestó si subir las cargas. */
    val revisado: Int? = null,
)

/** Un día de la rotación que se salteó a propósito. Se guarda en el ajuste `saltos`. */
@Serializable
data class Salto(val programaId: String, val plantillaId: String, val ts: Long, val semana: Int? = null, val ciclo: Int? = null, /** Con días fijos, la fecha que se dejó pasar. */ val fecha: String? = null)

@Serializable
data class Rango(val min: Double, val max: Double) {
    constructor(v: Double) : this(v, v)
}

@Serializable
data class SerieHecha(val peso: Double?, val reps: Int, val rpe: Double?, val ts: Long)

@Serializable
enum class TipoSerie { @SerialName("myo") MYO, @SerialName("drop") DROP, @SerialName("fatiga") FATIGA }

/** Fotografía del objetivo al momento de prescribirlo. `peso` es el lastre en un corporal. */
@Serializable
data class Objetivo(
    val reps: Rango?,
    val alMenos: Boolean,
    /** AMRAP con tiempo, en segundos. */
    val tiempo: Int? = null,
    val rpe: Rango?,
    val peso: Double?,
    /** Isométrica: `reps`, acá y en lo hecho, son segundos sosteniendo la posición. */
    val segundos: Boolean? = null,
)

/** Lo prescrito y lo hecho, por separado (principio 5). */
@Serializable
data class SerieRegistro(
    val grupo: Int,
    /** Miniserie de myo-reps o bajada de un dropset; ausente en una serie común. */
    val tipo: TipoSerie? = null,
    val objetivo: Objetivo,
    val hecho: SerieHecha?,
    /** Saltada a propósito (al cerrar, las no registradas quedan sin `hecho` y sin `saltada`). */
    val saltada: Boolean? = null,
    /** La combinación de esta serie, si no es la del ítem. */
    val ejercicioId: String? = null,
) {
    val sostenida: Boolean get() = objetivo.segundos == true
}

@Serializable
data class ItemSesion(
    val slotId: String,
    val ejercicioId: String,
    val prescripcion: String,
    val superserie: Boolean,
    val series: List<SerieRegistro>,
    /** El máximo de series por fatiga, recortado ese día; sin esto, el de la prescripción. */
    val topeFatiga: Int? = null,
)

@Serializable
data class Sesion(
    val id: String,
    val programaId: String,
    val plantillaId: String,
    val nombre: String,
    val inicio: Long,
    val fin: Long?,
    /** Peso corporal del día, si se cargó: hace falta para el e1RM de los corporales. */
    val pesoCorporal: Double?,
    val nota: String,
    val items: List<ItemSesion>,
    /** En un programa con semanas, la que tocó y en qué ciclo, las dos desde 1. */
    val semana: Int? = null,
    val ciclo: Int? = null,
)

/** Día estresante (sección 7): horas de estrés sostenido y, opcional, de sueño. */
@Serializable
data class DiaEstres(val fecha: String, val horas: Double, val sueno: Double?, val nota: String)

@Serializable
enum class TipoCarrera {
    @SerialName("larga") LARGA,
    @SerialName("especifica") ESPECIFICA,
    @SerialName("facil") FACIL,
    @SerialName("umbral") UMBRAL,
    @SerialName("test") TEST,
    /** Del plan del 2026-10-05; la rotación vigente ya no la usa. */
    @SerialName("calidad") CALIDAD,
    /** Un guion propio u otro cardio: no cuenta para la rotación. */
    @SerialName("libre") LIBRE,
}

/** Los tipos que rotan. El test ocupa el lugar de la específica. */
@Serializable
enum class TipoRot {
    @SerialName("larga") LARGA,
    @SerialName("especifica") ESPECIFICA,
    @SerialName("facil") FACIL,
    @SerialName("umbral") UMBRAL,
}

/** Una sesión de la rotación de running que se salteó a propósito. Se guarda en el ajuste `saltosCarrera`. */
@Serializable
data class SaltoCarrera(val tipo: TipoRot, val ts: Long)

/** Tramos a ritmo objetivo de la específica: metros de cada uno, cuántos salieron y segundos de pausa. */
@Serializable
data class Tramos(
    val metros: Int,
    val reps: Int,
    val pausa: Int,
    /** Metros del tramo cortado, además de los completos. */
    val cortado: Int? = null,
)

@Serializable
data class Pulso(val media: Double, val max: Double)

/** Una vuelta tal como la cerró el reloj: metros, segundos de cronómetro y pulso medio. */
@Serializable
data class Vuelta(val distancia: Double, val tiempo: Double, val fc: Double?)

/** Con qué se midió la distancia. Ausente en lo de antes: del reloj o a mano. */
@Serializable
enum class MedidoCon { @SerialName("telefono") TELEFONO, @SerialName("reloj") RELOJ }

@Serializable
data class Carrera(
    val id: String,
    val fecha: String,
    val tipo: TipoCarrera,
    val distancia: Double,
    val tiempo: Double,
    val intervalos: String,
    val tramos: Tramos? = null,
    val nota: String,
    /** RPE de la sesión entera (0–10). */
    val rpe: Double? = null,
    val fc: Pulso? = null,
    val vueltas: List<Vuelta>? = null,
    // Lo de abajo lo escribe solo la app nativa; la PWA lo conserva tal cual.
    val lugar: Lugar? = null,
    /** null es correr. */
    val deporte: Deporte? = null,
    /** Pasos por minuto, del reloj. */
    val cadencia: Double? = null,
    val guiada: Guiada? = null,
    /** Umbral en cinta: la velocidad con la que se terminó, para arrancar ahí la próxima vez. */
    val velocidad: Double? = null,
    val medidoCon: MedidoCon? = null,
)

/**
 * Cómo se amaneció al día siguiente de entrenar, con dos escalas 0–10: recuperación (0 destruido, 10
 * como nuevo) y agujetas (6 o más posterga la calidad).
 */
@Serializable
data class Chequeo(
    val fecha: String,
    val recuperacion: Double?,
    val agujetas: Double?,
    val zonas: List<String>,
    val nota: String,
    /** Se cerró la tarjeta sin contestar: no se vuelve a preguntar ese día. */
    val descartado: Boolean? = null,
)

/** Zonas de agujetas que se preguntan; aductores primero. */
val ZONAS = listOf("aductores", "isquiotibiales", "cuádriceps", "glúteos", "espalda baja", "pecho", "brazos")

@Serializable
data class Ajuste(val clave: String, val valor: JsonElement)

/**
 * Descanso en segundos por nivel. `superserie` es la pausa al pasar al otro ejercicio de una superserie,
 * y `cambio`, el tiempo entre el último set de un ejercicio y el primero del siguiente.
 */
@Serializable
data class Descansos(
    val basico: Int = 240,
    val secundario: Int = 180,
    val accesorio: Int = 120,
    val superserie: Int = 30,
    val cambio: Int = 300,
) {
    fun de(n: Nivel) = when (n) {
        Nivel.BASICO -> basico
        Nivel.SECUNDARIO -> secundario
        Nivel.ACCESORIO -> accesorio
    }
}

/**
 * Los ajustes, con los valores iniciales de `AJUSTES_INICIALES`. Un ajuste guardado antes de que
 * existiera una clave nueva la toma del defecto (también dentro de `descanso`).
 */
@Serializable
data class Ajustes(
    val pesoCorporal: Double = 79.0,
    /** Salto mínimo de carga: los objetivos se redondean a esto. */
    val incremento: Double = 2.5,
    /** Calentamiento: la barra y el único disco con que se arma (pares por lado). */
    val barra: Double = 20.0,
    val discoCalentamiento: Double = 10.0,
    val tema: String = "sistema",
    // Barbell Medicine: 4–5 min en los compuestos pesados, 2–3 en los monoarticulares. El cambio de
    // ejercicio es una heurística propia, ajustable.
    val descanso: Descansos = Descansos(),
    val sonido: Boolean = true,
    val vibracion: Boolean = true,
    /** Notificación con la serie pendiente mientras hay una sesión abierta. */
    val aviso: Boolean = true,
    /** Que esa notificación incluya las series de calentamiento antes de la primera de trabajo. */
    val avisoCalentamiento: Boolean = true,
)

/**
 * El descanso en curso, guardado en el ajuste `descanso`: sobrevive a que Android mate el proceso.
 * `fin` es la hora de la alarma, en milisegundos.
 */
@Serializable
data class DescansoEnCurso(val fin: Long, val total: Int, val motivo: String)
