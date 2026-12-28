package entreno.datos

import entreno.nucleo.Calendario
import entreno.nucleo.Carrera
import entreno.nucleo.DescansoEnCurso
import entreno.nucleo.Estres
import entreno.nucleo.Periodizacion
import entreno.nucleo.Plantilla
import entreno.nucleo.Programa
import entreno.nucleo.Salto
import entreno.nucleo.SaltoCarrera
import entreno.nucleo.TipoRot
import entreno.nucleo.Sesion
import entreno.nucleo.SerieHecha
import entreno.nucleo.Sesiones
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Lo que se hace con una sesión, igual desde el play que desde la notificación. Cada acción lee la
 * sesión abierta una vez y trabaja sobre esa copia: en la PWA, leerla de nuevo después de poner `fin`
 * daba null y así se perdió el cierre de una sesión.
 */
class Acciones(
    private val d: Datos,
    private val ahora: () -> Long,
    private val nuevoId: () -> String,
    private val zona: () -> TimeZone = { TimeZone.currentSystemDefault() },
    /** Corre al cerrar una sesión o guardar una carrera, venga del play o de la notificación: el respaldo automático. */
    private val alCerrar: suspend () -> Unit = {},
) {
    data class Hoy(val programa: Programa, val plantilla: Plantilla, val recortarBackoff: Boolean, val avisos: List<Estres.Aviso>, val salto: Salto?, val semana: Int? = null, val ciclo: Int? = null, val subidas: List<Periodizacion.Subida>? = null, /** Con días fijos, qué toca y qué quedó; null en rotación. */ val calendario: Calendario.Estado? = null)

    /** El programa activo (o el primero) y la plantilla que toca, con el protocolo de guardia aplicado. */
    suspend fun hoy(): Hoy? {
        val programas = d.programas.first()
        val programa = programas.find { it.activo } ?: programas.firstOrNull() ?: return null
        val sesiones = d.todasLasSesiones()
        val saltos = d.leerSaltos()
        val hoy = Instant.fromEpochMilliseconds(ahora()).toLocalDateTime(zona()).date
        val calendario = if (programa.fijos == true) Calendario.estado(programa, sesiones, saltos, hoy, zona()) else null
        val pos = if (calendario == null) Sesiones.siguiente(programa, sesiones, saltos) ?: return null else {
            val dia = (calendario.tocan + calendario.quedaron + calendario.proximos).firstOrNull()?.plantilla ?: programa.plantillas.firstOrNull() ?: return null
            val semana = Calendario.semana(programa, sesiones, hoy, zona())
            Sesiones.Posicion(dia, semana?.first, semana?.second)
        }
        val estado = Estres.evaluar(d.estres.first(), sesiones, hoy, zona())
        // Al empezar un ciclo se pregunta una vez si subir las cargas.
        val ciclo = pos.ciclo ?: 1
        val subidas = if (ciclo > (programa.revisado ?: 1)) Periodizacion.subidas(programa, ciclo, d.todosLosEjercicios(), sesiones, d.leerAjustes()) else null
        return Hoy(programa, pos.plantilla, estado.recortarBackoff, estado.avisos, Sesiones.ultimoPaso(programa, sesiones, saltos)?.salto, pos.semana, pos.ciclo, subidas, calendario)
    }

    /** La sesión de hoy, armada pero sin guardar: la vista previa de Hoy usa la misma función que el play. */
    suspend fun previa(plantilla: Plantilla, conOpcionales: Boolean, semana: Int? = null): Sesion? {
        val h = hoy() ?: return null
        val sem = if (h.semana == null) null else semana ?: h.semana
        val pl = delDia(plantilla, conOpcionales, sem)
        return Sesiones.armarSesion(h.programa, pl, d.todosLosEjercicios(), d.todasLasSesiones(), d.leerAjustes(), h.recortarBackoff, nuevoId(), ahora(), sem, h.ciclo)
    }

    private fun delDia(plantilla: Plantilla, conOpcionales: Boolean, semana: Int?): Plantilla =
        Periodizacion.enSemana(plantilla, semana).let { if (conOpcionales) it else Sesiones.sinOpcionales(it) }

    /** Empieza la sesión (o devuelve la que ya está abierta). */
    suspend fun empezar(plantilla: Plantilla, conOpcionales: Boolean, semana: Int? = null): Sesion? {
        d.sesionAbierta()?.let { return it }
        val s = previa(plantilla, conOpcionales, semana)?.copy(inicio = ahora()) ?: return null
        // Las combinaciones de variantes que pide el día y todavía no existían.
        val pl = delDia(plantilla, conOpcionales, s.semana)
        d.guardarEjercicios(Sesiones.combinacionesNuevas(pl, d.todosLosEjercicios()))
        d.guardar(s)
        return s
    }

    /** Saltear un día: la rotación sigue con el próximo. Se guardan los últimos 30. */
    suspend fun saltear(programa: Programa, plantilla: Plantilla, semana: Int? = null, fecha: String? = null) {
        val h = hoy()?.takeIf { it.programa.id == programa.id }
        val sem = if (h?.semana == null) null else semana ?: h.semana
        d.guardarSaltos(d.leerSaltos() + Salto(programa.id, plantilla.id, ahora(), sem, h?.ciclo, fecha))
    }

    /** La respuesta al cierre de un ciclo: sube lo aceptado (nada, si se deja igual) y no vuelve a preguntar. */
    suspend fun revisarCiclo(programa: Programa, ciclo: Int, l: List<Periodizacion.Subida>): Programa {
        val (nuevo, ejercicios) = Periodizacion.subir(programa, l, d.todosLosEjercicios())
        return nuevo.copy(revisado = ciclo).also { d.guardarCambioDePrograma(it, ejercicios = ejercicios) }
    }

    /** Un programa con una copia de cada día por semana pasa a tener semanas, con lo entrenado en su lugar. */
    suspend fun juntarSemanas(j: Periodizacion.Juntado) {
        val (sesiones, saltos) = Periodizacion.mudar(j, d.todasLasSesiones(), d.leerSaltos())
        d.guardarCambioDePrograma(j.programa, sesiones = sesiones, saltos = saltos)
    }

    suspend fun deshacerSalto(salto: Salto) = d.guardarSaltos(d.leerSaltos().filter { it.ts != salto.ts })

    private fun conSerie(s: Sesion, p: Sesiones.Paso, cambio: (entreno.nucleo.SerieRegistro) -> entreno.nucleo.SerieRegistro): Sesion {
        val items = s.items.toMutableList()
        val it = items[p.item]
        items[p.item] = it.copy(series = it.series.toMutableList().also { l -> l[p.serie] = cambio(l[p.serie]) })
        return s.copy(items = items)
    }

    private suspend fun recalculada(s: Sesion, item: Int): Sesion {
        val ejercicios = d.todosLosEjercicios()
        val ej = ejercicios[s.items[item].ejercicioId] ?: return s
        return Sesiones.recalcular(s, item, ej, d.todasLasSesiones(), d.leerAjustes(), ejercicios)
    }

    data class Registrada(val sesion: Sesion, val descanso: DescansoEnCurso?)

    /** Lo que se anota de una serie. */
    data class Anotacion(val paso: Sesiones.Paso, val peso: Double?, val reps: Int, val rpe: Double?)

    /**
     * Registra una tanda entera (o una serie suelta) de una vez y, si había algo nuevo y queda alguna serie
     * pendiente, guarda el descanso que corresponde después de la última (antes de que la plataforma
     * programe la alarma). Corregir lo ya registrado no arranca otro descanso.
     */
    suspend fun registrar(tanda: List<Anotacion>): Registrada? {
        val abierta = d.sesionAbierta() ?: return null
        if (tanda.isEmpty()) return null
        val yaEstaba = tanda.all { Sesiones.serie(abierta, it.paso).hecho != null }
        val t = ahora()
        var s = tanda.fold(abierta) { s, a -> conSerie(s, a.paso) { it.copy(hecho = SerieHecha(a.peso, a.reps, a.rpe, t), saltada = false) } }
        for (item in tanda.map { it.paso.item }.distinct()) s = recalculada(s, item)
        d.guardar(s)
        if (yaEstaba) return Registrada(s, d.leerDescanso())
        val siguiente = Sesiones.pendiente(s)
        val descanso = siguiente?.let {
            val pausa = Sesiones.segundosDescanso(s, tanda.last().paso, it, d.todosLosEjercicios(), d.leerAjustes().descanso)
            DescansoEnCurso(t + pausa.seg * 1000L, pausa.seg, pausa.motivo)
        }
        d.guardarDescanso(descanso)
        return Registrada(s, descanso)
    }

    suspend fun registrar(p: Sesiones.Paso, peso: Double?, reps: Int, rpe: Double?): Registrada? = registrar(listOf(Anotacion(p, peso, reps, rpe)))

    suspend fun saltar(p: Sesiones.Paso): Sesion? = saltar(listOf(p))

    suspend fun deshacer(p: Sesiones.Paso): Sesion? = deshacer(listOf(p))

    /** Saltea las que no estén registradas. */
    suspend fun saltar(pasos: List<Sesiones.Paso>): Sesion? {
        val abierta = d.sesionAbierta() ?: return null
        val s = pasos.filter { Sesiones.serie(abierta, it).hecho == null }.fold(abierta) { s, p -> conSerie(s, p) { it.copy(saltada = true) } }
            // Saltear una serie por fatiga termina el ejercicio; saltear el top la deja sin referencia.
            .let { pasos.map { p -> p.item }.distinct().fold(it) { x, item -> recalculada(x, item) } }
        d.guardar(s)
        return s
    }

    suspend fun deshacer(pasos: List<Sesiones.Paso>): Sesion? {
        val abierta = d.sesionAbierta() ?: return null
        var s = pasos.fold(abierta) { s, p -> conSerie(s, p) { it.copy(hecho = null, saltada = false) } }
        for (item in pasos.map { it.item }.distinct()) s = recalculada(s, item)
        d.guardar(s)
        return s
    }

    /** Peso corporal del día: recalcula los corporales. */
    suspend fun pesoCorporal(kg: Double): Sesion? {
        var s = d.sesionAbierta()?.copy(pesoCorporal = kg) ?: return null
        val ejs = d.todosLosEjercicios()
        s.items.forEachIndexed { i, it -> if (ejs[it.ejercicioId]?.corporal == true) s = recalculada(s, i) }
        d.guardar(s)
        return s
    }

    suspend fun terminar(): Sesion? {
        val s = d.sesionAbierta()?.copy(fin = ahora()) ?: return null
        d.guardar(s)
        d.guardarDescanso(null)
        alCerrar()
        return s
    }

    suspend fun guardarCarrera(c: Carrera) {
        d.guardar(c)
        alCerrar()
    }

    /** Saltear una sesión de running: la rotación sigue con la próxima. Se guardan los últimos 30. */
    suspend fun saltearCarrera(tipo: TipoRot) = d.guardarSaltosCarrera(d.leerSaltosCarrera() + SaltoCarrera(tipo, ahora()))

    suspend fun deshacerSaltoCarrera(salto: SaltoCarrera) = d.guardarSaltosCarrera(d.leerSaltosCarrera().filter { it.ts != salto.ts })

    suspend fun descartar() {
        val s = d.sesionAbierta() ?: return
        d.borrarSesion(s.id)
        d.guardarDescanso(null)
    }

    /** Mueve el fin del descanso (−15 s, +30 s); devuelve el nuevo para reprogramar la alarma. */
    suspend fun correrDescanso(segundos: Int): DescansoEnCurso? {
        val x = d.leerDescanso() ?: return null
        val nuevo = x.copy(fin = x.fin + segundos * 1000L, total = maxOf(0, x.total + maxOf(0, segundos)))
        d.guardarDescanso(nuevo)
        return nuevo
    }

    suspend fun terminarDescanso() = d.guardarDescanso(null)
}
