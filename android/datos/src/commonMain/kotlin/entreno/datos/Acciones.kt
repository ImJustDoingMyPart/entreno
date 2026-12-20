package entreno.datos

import entreno.nucleo.Carrera
import entreno.nucleo.DescansoEnCurso
import entreno.nucleo.Estres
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
    data class Hoy(val programa: Programa, val plantilla: Plantilla, val recortarBackoff: Boolean, val avisos: List<Estres.Aviso>, val salto: Salto?)

    /** El programa activo (o el primero) y la plantilla que toca, con el protocolo de guardia aplicado. */
    suspend fun hoy(): Hoy? {
        val programas = d.programas.first()
        val programa = programas.find { it.activo } ?: programas.firstOrNull() ?: return null
        val sesiones = d.todasLasSesiones()
        val saltos = d.saltos.first()
        val plantilla = Sesiones.siguientePlantilla(programa, sesiones, saltos) ?: return null
        val hoy = Instant.fromEpochMilliseconds(ahora()).toLocalDateTime(zona()).date
        val estado = Estres.evaluar(d.estres.first(), sesiones, hoy, zona())
        return Hoy(programa, plantilla, estado.recortarBackoff, estado.avisos, Sesiones.ultimoPaso(programa, sesiones, saltos)?.salto)
    }

    /** La sesión de hoy, armada pero sin guardar: la vista previa de Hoy usa la misma función que el play. */
    suspend fun previa(plantilla: Plantilla, conOpcionales: Boolean): Sesion? {
        val h = hoy() ?: return null
        val pl = if (conOpcionales) plantilla else Sesiones.sinOpcionales(plantilla)
        return Sesiones.armarSesion(h.programa, pl, d.todosLosEjercicios(), d.todasLasSesiones(), d.leerAjustes(), h.recortarBackoff, nuevoId(), ahora())
    }

    /** Empieza la sesión (o devuelve la que ya está abierta). */
    suspend fun empezar(plantilla: Plantilla, conOpcionales: Boolean): Sesion? {
        d.sesionAbierta()?.let { return it }
        val s = previa(plantilla, conOpcionales)?.copy(inicio = ahora()) ?: return null
        // Las combinaciones de variantes que pide el día y todavía no existían.
        val pl = if (conOpcionales) plantilla else Sesiones.sinOpcionales(plantilla)
        d.guardarEjercicios(Sesiones.combinacionesNuevas(pl, d.todosLosEjercicios()))
        d.guardar(s)
        return s
    }

    /** Saltear un día: la rotación sigue con el próximo. Se guardan los últimos 30. */
    suspend fun saltear(programa: Programa, plantilla: Plantilla) =
        d.guardarSaltos(d.saltos.first() + Salto(programa.id, plantilla.id, ahora()))

    suspend fun deshacerSalto(salto: Salto) = d.guardarSaltos(d.saltos.first().filter { it.ts != salto.ts })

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

    /**
     * Registra lo hecho en una serie y, si era nueva y queda alguna pendiente, guarda el descanso que
     * corresponde (antes de que la plataforma programe la alarma). Corregir una ya registrada no arranca
     * otro descanso.
     */
    suspend fun registrar(p: Sesiones.Paso, peso: Double?, reps: Int, rpe: Double?): Registrada? {
        val abierta = d.sesionAbierta() ?: return null
        val yaEstaba = Sesiones.serie(abierta, p).hecho != null
        val t = ahora()
        var s = conSerie(abierta, p) { it.copy(hecho = SerieHecha(peso, reps, rpe, t), saltada = false) }
        s = recalculada(s, p.item)
        d.guardar(s)
        if (yaEstaba) return Registrada(s, d.leerDescanso())
        val siguiente = Sesiones.pendiente(s)
        val descanso = siguiente?.let {
            val pausa = Sesiones.segundosDescanso(s, p, it, d.todosLosEjercicios(), d.leerAjustes().descanso)
            DescansoEnCurso(t + pausa.seg * 1000L, pausa.seg, pausa.motivo)
        }
        d.guardarDescanso(descanso)
        return Registrada(s, descanso)
    }

    suspend fun saltar(p: Sesiones.Paso): Sesion? {
        val abierta = d.sesionAbierta() ?: return null
        return conSerie(abierta, p) { it.copy(saltada = true) }.also { d.guardar(it) }
    }

    suspend fun deshacer(p: Sesiones.Paso): Sesion? {
        val abierta = d.sesionAbierta() ?: return null
        val s = recalculada(conSerie(abierta, p) { it.copy(hecho = null, saltada = false) }, p.item)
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
    suspend fun saltearCarrera(tipo: TipoRot) = d.guardarSaltosCarrera(d.saltosCarrera.first() + SaltoCarrera(tipo, ahora()))

    suspend fun deshacerSaltoCarrera(salto: SaltoCarrera) = d.guardarSaltosCarrera(d.saltosCarrera.first().filter { it.ts != salto.ts })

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
