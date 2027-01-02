package entreno.ui

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.coroutines.flow.first
import java.util.UUID
import entreno.ui.vistas.HojaProblemas
import entreno.nucleo.ParaIA
import entreno.nucleo.PedidoIA
import entreno.nucleo.RutinaIA
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import entreno.datos.Acciones
import entreno.datos.AccionesCardio
import entreno.datos.Datos
import entreno.datos.EstadoRespaldo
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import entreno.nucleo.OpcionesPrograma
import entreno.nucleo.Periodizacion
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.runtime.mutableStateListOf
import entreno.nucleo.Ajustes
import entreno.nucleo.Cardio
import entreno.nucleo.Guion
import entreno.nucleo.Importada
import entreno.nucleo.MetaCardio
import entreno.nucleo.PreferenciasCardio
import entreno.nucleo.PuntoPista
import entreno.nucleo.ResumenFit
import entreno.nucleo.TipoRot
import entreno.nucleo.Carrera
import entreno.nucleo.Chequeo
import entreno.nucleo.DescansoEnCurso
import entreno.nucleo.DiaEstres
import entreno.nucleo.Ejercicio
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.Programa
import entreno.nucleo.Respaldo
import entreno.nucleo.Rutina
import entreno.ui.vistas.HojaRutina
import entreno.nucleo.Salto
import entreno.nucleo.SaltoCarrera
import entreno.nucleo.Sesion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

typealias Sonido = entreno.nucleo.Sonido

/** Si el teléfono puede grabar el recorrido. `APAGADO`: la ubicación está apagada en los ajustes del teléfono. */
enum class EstadoGps { SIN_PERMISO, APAGADO, LISTO }

/** El mapa lo dibuja la plataforma, con los colores del tema. */
data class ColoresMapa(val linea: Color, val fondo: Color, val oscuro: Boolean)

const val ATRIBUCION_MAPA = "© OpenStreetMap · OpenMapTiles · OpenFreeMap"

/** Lo que la interfaz común le pide a Android. */
interface Plataforma {
    /** Los sonidos de la app (los mismos pitidos de la PWA); respetan Ajustes → sonido. */
    fun sonar(s: Sonido)
    /** Respeta Ajustes → vibración. */
    fun vibrar()
    /** Pantalla encendida mientras se ve la sesión, como el wake lock de la PWA. */
    fun pantallaEncendida(si: Boolean)

    /** La sesión o el descanso cambiaron: reprogramar la alarma y redibujar la notificación. */
    fun alCambiar()
    /** Abre el selector de archivos; lo elegido vuelve por `Estado.importar`. */
    fun elegirRespaldo()
    fun copiar(texto: String)
    /** El texto del portapapeles, si hay. */
    fun pegar(): String?
    fun guardarRespaldo(nombre: String, contenido: String)
    /** El respaldo automático: dónde va y cómo salió el último. */
    val respaldoAuto: StateFlow<EstadoRespaldo>
    fun elegirCarpeta()
    fun respaldarAhora()
    fun pedirPermisos()
    /** Qué falta para que el aviso funcione (permiso de notificaciones, Live Updates…); vacío si nada. */
    fun faltantes(): List<String>
    /** Qué voz está usando la guía de Cardio y si necesita red; null si todavía no habló. */
    val voz: StateFlow<String?>
    val version: String
    /** Inter, cargada de los recursos de `:app`. */
    val fuente: androidx.compose.ui.text.font.FontFamily
    /** Dónde queda el registro de la puerta técnica (descansos y "Anotar"). */
    val rutaRegistro: String
    /** Abre el selector de archivos para un FIT del reloj; lo leído vuelve por `Estado.alLeerFit`. */
    fun elegirFit()
    /** Dice las frases con la voz de la guía, para aprobarlas en el editor de guiones. Vacío la calla. */
    fun escuchar(frases: List<String>)
    val gps: StateFlow<EstadoGps>
    /** Pide el permiso de ubicación precisa o abre los ajustes de ubicación, según lo que falte. */
    fun pedirGps()
    /** El recorrido de una carrera (`AccionesCardio.recorrido`) sobre el mapa. */
    @Composable
    fun Mapa(lineas: List<List<PuntoPista>>, colores: ColoresMapa, interactivo: Boolean, modifier: Modifier)
}

/** Las pestañas: cada una es la raíz de la pila de pantallas. */
enum class Vista { HOY, PLAY, PROGRAMA, PROGRESO, CARDIO, AJUSTES, MUESTRARIO }

/** Las pantallas a las que se navega (Navigation 3): la pila es una lista de estas. */
sealed interface Destino {
    data class Raiz(val vista: Vista) : Destino
    /** Antes de empezar: una sesión de la rotación (`tipo`) o un guion propio (`guion`). */
    data class Antes(val tipo: TipoRot? = null, val guion: String? = null) : Destino
    /** El editor de un guion propio; null es uno nuevo. */
    data class Editor(val guion: String?) : Destino
    /** Registrar a mano; `tipo` lo precarga desde la rotación y `reloj` toma lo último importado. */
    data class Registrar(val tipo: TipoRot? = null, val reloj: Boolean = false) : Destino
    data object Meta : Destino
    /** Un ejercicio de un día del programa. */
    data class Slot(val dia: String, val slot: String) : Destino
    data object Ejercicios : Destino
    /** Elegir ejercicios para un día; con `slot`, el que reemplaza al de ese lugar. */
    data class Elegir(val dia: String, val slot: String? = null) : Destino
    /** Las rutinas guardadas y la que está en uso. */
    data object Rutinas : Destino
    /** En rotación o en días fijos. */
    data class Cuando(val programa: String) : Destino
    /** El editor de un ejercicio; `id` null es uno nuevo, y `para`, el día (o el lugar de un día) que lo va a usar. */
    data class EditarEjercicio(val id: String?, val para: Elegir? = null) : Destino
    data object Notacion : Destino
    data object Opciones : Destino
    data object Progreso : Destino
}

/** El estado de la app: las tablas como flujos, la vista y las acciones. */
private const val DIAS_DE_HISTORIAL = 56

class Estado(
    val datos: Datos,
    val acciones: Acciones,
    val accionesCardio: AccionesCardio,
    val plataforma: Plataforma,
    private val scope: CoroutineScope,
    val ahora: () -> Long,
) {
    private fun <T> CoroutineScope.estado(f: kotlinx.coroutines.flow.Flow<T>, inicial: T): StateFlow<T> = f.stateIn(this, SharingStarted.Eagerly, inicial)

    val ejercicios: StateFlow<Map<String, Ejercicio>> = scope.estado(datos.ejercicios.map { l -> l.associateBy { it.id } }, emptyMap())
    val programas: StateFlow<List<Programa>> = scope.estado(datos.programas, emptyList())
    val sesiones: StateFlow<List<Sesion>> = scope.estado(datos.sesiones, emptyList())
    val ajustes: StateFlow<Ajustes> = scope.estado(datos.ajustes, Ajustes())
    val saltos: StateFlow<List<Salto>> = scope.estado(datos.saltos, emptyList())
    val estres: StateFlow<List<DiaEstres>> = scope.estado(datos.estres, emptyList())
    val descanso: StateFlow<DescansoEnCurso?> = scope.estado(datos.descanso, null)
    val abierta: StateFlow<Sesion?> = scope.estado(datos.sesiones.map { l -> l.firstOrNull { it.fin == null } }, null)

    val marcha: StateFlow<MarchaEnCurso?> = scope.estado(datos.marcha, null)
    val carreras: StateFlow<List<Carrera>> = scope.estado(datos.carreras, emptyList())
    val saltosCarrera: StateFlow<List<SaltoCarrera>> = scope.estado(datos.saltosCarrera, emptyList())
    val chequeos: StateFlow<List<Chequeo>> = scope.estado(datos.chequeos, emptyList())

    val opciones: StateFlow<OpcionesPrograma> = scope.estado(datos.opciones, OpcionesPrograma())

    /** El día a la vista en Programa. */
    var dia by mutableStateOf(0)

    /** La semana que se mira en Programa, desde 1. */
    var semana by mutableStateOf(1)

    /** La semana en edición, o null si el programa no tiene semanas. */
    fun semanaDe(p: Programa?): Int? = p?.semanas?.let { semana.coerceIn(1, it) }

    /** El programa como lo dejó el último cambio, sin esperar a que vuelva de la base. */
    private var editado by mutableStateOf<Programa?>(null)
    private val escritura = Mutex()

    init {
        scope.launch { escritura.withLock { datos.juntarSemanas() } }
    }

    @Composable
    fun programaEnEdicion(): Programa? {
        val todos by programas.collectAsState()
        return editado ?: todos.find { it.activo } ?: todos.firstOrNull()
    }

    private fun enUso(): Programa? = editado ?: programas.value.find { it.activo } ?: programas.value.firstOrNull()

    fun cambiarPrograma(f: (Programa) -> Programa) {
        guardarPrograma(f(enUso() ?: return))
        deshacer = null
    }

    /** Lo último que se quitó del programa, con cómo estaba antes. Otro cambio lo suelta. */
    class Deshacer(val que: String, val antes: Programa, val dia: Int)
    var deshacer by mutableStateOf<Deshacer?>(null)

    /** Un cambio que saca algo: se hace sin preguntar y se puede volver. */
    fun quitar(que: String, f: (Programa) -> Programa) {
        val antes = enUso() ?: return
        val d = dia
        cambiarPrograma(f)
        deshacer = Deshacer(que, antes, d)
    }

    fun volverAtras() {
        val x = deshacer ?: return
        guardarPrograma(x.antes)
        dia = x.dia
        deshacer = null
    }

    /** Una rutina por su id: la que está en uso, como quedó en el último cambio. */
    @Composable
    fun rutina(id: String): Programa? {
        val todos by programas.collectAsState()
        return programaEnEdicion()?.takeIf { it.id == id } ?: todos.find { it.id == id }
    }

    fun cambiarRutina(id: String, f: (Programa) -> Programa) {
        if (enUso()?.id == id) return cambiarPrograma(f)
        scope.launch { escritura.withLock { datos.todosLosProgramas().find { it.id == id }?.let { datos.guardar(f(it)) } } }
    }

    /** Suma una rutina; con `usar`, pasa a ser la que está en uso. */
    fun agregarRutina(p: Programa, usar: Boolean) {
        if (usar) cambiarDePrograma { datos.guardar(p.copy(activo = false)); datos.usarPrograma(p.id) }
        else scope.launch { escritura.withLock { datos.guardar(p.copy(activo = false)) } }
    }

    fun borrarRutina(id: String) = scope.launch { escritura.withLock { datos.borrarPrograma(id) } }

    /** Los marcados para un día que todavía no se agregaron: ir a crear uno no los pierde. */
    var elegidos by mutableStateOf(emptyList<String>())

    /** Un ejercicio nuevo a medio cargar: salir del editor no lo pierde. */
    var borrador by mutableStateOf<Ejercicio?>(null)

    fun guardarPrograma(p: Programa) {
        editado = p
        scope.launch { escritura.withLock { datos.guardar(p) } }
    }

    /** Contesta el cierre de un ciclo: sube lo propuesto, o nada. */
    fun revisarCiclo(p: Programa, ciclo: Int, l: List<Periodizacion.Subida>) = hacer { editado = revisarCiclo(p, ciclo, l) }

    fun guardarEjercicio(x: Ejercicio) = guardarEjercicios(listOf(x))

    fun guardarEjercicios(l: List<Ejercicio>) = scope.launch { escritura.withLock { datos.guardarEjercicios(l) } }

    fun guardarOpciones(o: OpcionesPrograma) = scope.launch { datos.guardarOpciones(o) }

    val guiones: StateFlow<List<Guion>> = scope.estado(datos.guiones, emptyList())
    val cardio: StateFlow<PreferenciasCardio> = scope.estado(datos.cardio, PreferenciasCardio())
    val metaCardio: StateFlow<MetaCardio?> = scope.estado(datos.metaCardio, null)

    /** La pila de pantallas: la primera es la pestaña. */
    val pila = mutableStateListOf<Destino>(Destino.Raiz(Vista.HOY))

    /** La pestaña a la vista; cambiarla vacía la pila. */
    var vista: Vista
        get() = (pila.first() as Destino.Raiz).vista
        set(v) {
            pila.clear()
            pila += Destino.Raiz(v)
        }

    fun ir(d: Destino) {
        pila += d
    }

    fun volver() {
        if (pila.size > 1) pila.removeAt(pila.lastIndex)
    }

    /** La hoja abierta sobre todo, o null. La dibuja `Raiz`; atrás la cierra. */
    var hoja by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)

    var mensaje by mutableStateOf<String?>(null)

    /** Lo último que llegó del reloj y no completó una carrera guiada: lo toma "Registrar". */
    var delReloj by mutableStateOf<Importada?>(null)

    /**
     * Un FIT leído: si hay una carrera guiada de ese día sin datos del reloj, la completa; si no, abre
     * "Registrar" con lo del reloj. Si el archivo ya se había importado, solo recupera su recorrido.
     */
    fun alLeerFit(r: Result<Importada>) = scope.launch {
        val f = r.getOrElse {
            mensaje = it.message ?: it.toString()
            return@launch
        }
        val estaba = ResumenFit.yaImportada(carreras.value, f)
        if (estaba != null) {
            val conMapa = accionesCardio.guardarRecorrido(estaba, f)
            mensaje = "Esa carrera ya estaba importada." + if (conMapa) " Quedó guardado su recorrido." else ""
            vista = Vista.CARDIO
            return@launch
        }
        val guiada = carreras.value.lastOrNull { it.fecha == f.fecha && it.guiada != null && it.fc == null && it.vueltas.isNullOrEmpty() }
        if (guiada != null) {
            accionesCardio.completar(guiada, f)
            mensaje = "Completé ${Cardio.nombre(guiada).lowercase()} del ${guiada.fecha} con lo del reloj."
            vista = Vista.CARDIO
        } else {
            delReloj = f
            vista = Vista.CARDIO
            ir(Destino.Registrar(reloj = true))
        }
    }

    /** Series de calentamiento tildadas, por slot. No se guardan: no son un hecho del entrenamiento. */
    val calentadas = mutableStateMapOf<String, Int>()

    /** Corre una acción y avisa a la plataforma; un error queda como mensaje en pantalla. */
    fun hacer(bloque: suspend Acciones.() -> Unit) {
        scope.launch {
            runCatching { acciones.bloque() }.onFailure { mensaje = it.message ?: it.toString() }
            plataforma.alCambiar()
        }
    }

    /** Como `hacer`, para la salida en curso: la plataforma arranca la guía si hace falta. */
    fun hacerCardio(bloque: suspend AccionesCardio.() -> Unit) {
        scope.launch {
            runCatching { accionesCardio.bloque() }.onFailure { mensaje = it.message ?: it.toString() }
            plataforma.alCambiar()
        }
    }

    /** Un archivo elegido: una rutina suelta se muestra antes de sumarla; un respaldo reemplaza todo. */
    fun importar(texto: String) = scope.launch {
        runCatching {
            if (RutinaIA.es(texto)) return@launch mostrarRutinaIA(texto)
            val r = Respaldo.leer(texto)
            if (Rutina.esRutina(r)) return@launch mostrarRutina(r)
            datos.importar(r)
            calentadas.clear()
            editado = null
            deshacer = null
            dia = 0
            mensaje = "Respaldo importado."
        }.onFailure { mensaje = "No se pudo importar: ${it.message}" }
        plataforma.alCambiar()
    }

    private suspend fun mostrarRutina(r: Respaldo, nuevos: List<String> = emptyList()) {
        val suma = Rutina.sumar(r, datos.todosLosEjercicios(), datos.todosLosProgramas())
        hoja = { HojaRutina(suma, nuevos, { hoja = null }) { sumarRutina(r) } }
    }

    private suspend fun mostrarRutinaIA(texto: String) {
        try {
            val leida = RutinaIA.leer(texto, datos.todosLosEjercicios()) { UUID.randomUUID().toString() }
            mostrarRutina(leida.respaldo, leida.nuevos)
        } catch (x: RutinaIA.Problemas) {
            hoja = { HojaProblemas(x.lista, { plataforma.copiar(PedidoIA.correccion(x.lista)); hoja = null }) { hoja = null } }
        }
    }

    /** Lo que se copia para una IA: el pedido y, si se quiere, lo entrenado en las últimas semanas. */
    fun copiarPedido(conHistorial: Boolean) = scope.launch {
        val ejercicios = datos.todosLosEjercicios()
        val registro = if (!conHistorial) null else {
            val zona = TimeZone.currentSystemDefault()
            val hoy = Instant.fromEpochMilliseconds(ahora()).toLocalDateTime(zona).date
            ParaIA.exportarMarkdown(
                ParaIA.Datos(
                    datos.sesiones.first(), ejercicios, datos.carreras.first(), datos.estres.first(), datos.chequeos.first(),
                    datos.todosLosProgramas().find { it.activo }, datos.leerAjustes().pesoCorporal,
                    hoy.minus(DIAS_DE_HISTORIAL, DateTimeUnit.DAY).toString(), hoy, zona,
                ),
            )
        }
        plataforma.copiar(PedidoIA.texto(ejercicios, datos.opciones.first(), registro))
        mensaje = "Pedido copiado. Pegalo en el chat de tu IA."
    }

    /** Lo que se pega es siempre una rutina: un respaldo entero reemplaza todo y solo entra por archivo. */
    fun pegarRutina() = scope.launch {
        val texto = plataforma.pegar()
        if (texto.isNullOrBlank()) {
            mensaje = "No hay texto copiado."
            return@launch
        }
        runCatching {
            if (RutinaIA.es(texto) || "\"formato\"" !in texto) return@launch mostrarRutinaIA(texto)
            val r = Respaldo.leer(RutinaIA.recortar(texto))
            require(Rutina.esRutina(r)) { "es un respaldo completo; se importa desde Ajustes, con el archivo" }
            mostrarRutina(r)
        }.onFailure { mensaje = "No se pudo pegar: ${it.message}" }
    }

    private fun sumarRutina(r: Respaldo) {
        hoja = null
        cambiarDePrograma { datos.sumarRutina(r) }
    }

    fun usarPrograma(id: String) = cambiarDePrograma { datos.usarPrograma(id) }

    /** Lo que cambia cuál es el programa en uso: espera a que se escriba la última edición y suelta la copia. */
    private fun cambiarDePrograma(f: suspend () -> Unit) {
        scope.launch {
            runCatching {
                escritura.withLock { f() }
                val enUso = datos.todosLosProgramas().find { it.activo }
                editado = enUso
                deshacer = null
                dia = 0
                semana = 1
                vista = Vista.PROGRAMA
            }.onFailure { mensaje = "No se pudo cambiar de rutina: ${it.message}" }
            plataforma.alCambiar()
        }
    }

    fun exportar(nombre: String, iso: String) = scope.launch {
        plataforma.guardarRespaldo(nombre, datos.exportar(iso).escribir())
    }

    fun guardarAjustes(a: Ajustes) = scope.launch { datos.guardarAjustes(a) }
}
