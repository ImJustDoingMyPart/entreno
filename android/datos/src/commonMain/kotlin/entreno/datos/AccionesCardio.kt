package entreno.datos

import entreno.nucleo.Calculos
import entreno.nucleo.Carrera
import entreno.nucleo.EventoMarcha
import entreno.nucleo.Guiada
import entreno.nucleo.Guion
import entreno.nucleo.Lugar
import entreno.nucleo.MS_OLVIDO
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.MetaCardio
import entreno.nucleo.PreferenciasCardio
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoEvento
import entreno.nucleo.Tramos
import entreno.nucleo.hecho
import entreno.nucleo.olvido
import entreno.nucleo.Olvido
import entreno.nucleo.plano
import entreno.nucleo.posicion
import entreno.nucleo.puedeDeshacer
import entreno.nucleo.segundosAbiertos
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

/**
 * Lo que se hace con una salida en curso, igual desde la pantalla que desde la notificación. Cada acción
 * lee la marcha una vez y agrega un evento; la posición sale siempre de los eventos.
 */
class AccionesCardio(
    private val d: Datos,
    private val ahora: () -> Long,
    private val nuevoId: () -> String,
    private val zona: () -> TimeZone = { TimeZone.currentSystemDefault() },
    /** El respaldo automático, al guardar la carrera. */
    private val alCerrar: suspend () -> Unit = {},
) {
    /**
     * Leer la marcha y volver a guardarla es un solo paso: la pantalla, la notificación y la guía escriben
     * desde hilos distintos, y sin esto la segunda borraría el evento de la primera.
     */
    private val cerrojo = Mutex()

    /** Empieza la salida (o devuelve la que ya está en curso). */
    suspend fun empezar(guion: Guion, lugar: Lugar, tipo: TipoCarrera, intervalos: String = ""): MarchaEnCurso = cerrojo.withLock {
        d.leerMarcha()?.let { return@withLock it }
        val p = d.leerCardio()
        // Un guion que no se puede guiar falla acá, antes de guardar nada.
        require(plano(guion, lugar, p.margen).isNotEmpty()) { "El guion no tiene pasos." }
        val m = MarchaEnCurso(guion, lugar, tipo, p.margen, p.voz, p.velocidades, listOf(EventoMarcha(ahora(), TipoEvento.INICIO)), intervalos)
        d.guardarMarcha(m)
        m
    }

    private suspend fun anotar(tipo: TipoEvento, vale: (MarchaEnCurso, Long) -> Boolean): MarchaEnCurso? = cerrojo.withLock {
        val m = d.leerMarcha() ?: return@withLock null
        val t = ahora()
        if (!vale(m, t)) return@withLock m
        m.copy(eventos = m.eventos + EventoMarcha(t, tipo)).also { d.guardarMarcha(it) }
    }

    private fun donde(m: MarchaEnCurso, t: Long) = posicion(plano(m.guion, m.lugar, m.margen), m.eventos, t)

    suspend fun pausar() = anotar(TipoEvento.PAUSA) { m, t -> donde(m, t).let { !it.enPausa && !it.terminada } }
    suspend fun seguir() = anotar(TipoEvento.SIGUE) { m, t -> donde(m, t).let { it.enPausa && !it.terminada } }
    suspend fun saltar() = anotar(TipoEvento.SALTAR) { m, t -> donde(m, t).let { !it.terminada && !it.extra } }
    suspend fun cortar() = anotar(TipoEvento.CORTAR) { m, t -> donde(m, t).let { !it.terminada && !it.extra } }

    /** «Terminar»: el guion no termina la salida, el reloj sigue de extra hasta acá. Se puede deshacer. */
    suspend fun parar() = anotar(TipoEvento.FIN) { m, t -> !donde(m, t).terminada }
    suspend fun deshacer() = anotar(TipoEvento.DESHACER) { m, t -> puedeDeshacer(m.eventos, t) }

    /**
     * Un extra que llegó al tope sin «Terminar» se cierra a la hora del tope, aunque la app lo vea más tarde.
     * Devuelve la marcha como queda, se haya cerrado o no.
     */
    suspend fun cerrarOlvidada(): MarchaEnCurso? = cerrojo.withLock {
        val m = d.leerMarcha() ?: return@withLock null
        val t = ahora()
        val pos = donde(m, t)
        if (olvido(pos, m.eventos, t) != Olvido.EXTRA) return@withLock m
        val fin = maxOf(m.eventos.last().ts, t - (pos.msExtra - MS_OLVIDO))
        m.copy(eventos = m.eventos + EventoMarcha(fin, TipoEvento.FIN)).also { d.guardarMarcha(it) }
    }

    /**
     * Guarda la carrera con lo hecho; `tramosCorregidos`, `distancia` y `velocidad` (la del final del umbral
     * en cinta) vienen de la pantalla final.
     */
    suspend fun terminar(rpe: Double?, nota: String, tramosCorregidos: Tramos? = null, distancia: Double = 0.0, velocidad: Double? = null): Carrera? {
        val c = cerrojo.withLock { cerrar(rpe, nota, tramosCorregidos, distancia, velocidad) } ?: return null
        alCerrar()
        return c
    }

    private suspend fun cerrar(rpe: Double?, nota: String, tramosCorregidos: Tramos?, distancia: Double, velocidad: Double?): Carrera? {
        val m = d.leerMarcha() ?: return null
        val eventos = m.eventos + EventoMarcha(ahora(), TipoEvento.FIN)
        val pasos = plano(m.guion, m.lugar, m.margen)
        val lo = hecho(pasos, eventos)
        val tramos = tramosCorregidos
            ?: m.guion.escalon?.takeIf { m.tipo == TipoCarrera.ESPECIFICA }?.copy(reps = lo.completos, cortado = lo.cortadoMetros)
        val c = Carrera(
            id = nuevoId(),
            fecha = Calculos.fechaLocal(eventos.first().ts, zona()),
            tipo = m.tipo,
            distancia = distancia,
            // Del test se anota el tiempo del paso abierto (los 2.400 m), no el de toda la salida.
            tiempo = (segundosAbiertos(pasos, eventos)?.takeIf { m.tipo == TipoCarrera.TEST } ?: posicion(pasos, eventos, eventos.last().ts).totalActivo).toDouble(),
            intervalos = m.intervalos,
            tramos = tramos,
            nota = nota,
            rpe = rpe,
            lugar = m.lugar,
            deporte = m.guion.deporte,
            guiada = Guiada(m.guion, eventos, m.margen),
            velocidad = velocidad,
        )
        d.guardar(c)
        d.guardarMarcha(null)
        return c
    }

    suspend fun descartar() = cerrojo.withLock { d.guardarMarcha(null) }

    /** Una carrera registrada a mano (o completada desde el reloj). */
    suspend fun registrar(c: Carrera) {
        d.guardar(c)
        alCerrar()
    }

    suspend fun borrar(c: Carrera) {
        d.borrarCarrera(c.id)
        alCerrar()
    }

    /** Guarda un guion libre: reemplaza al del mismo id o se suma al final. */
    suspend fun guardarGuion(g: Guion) {
        val l = d.leerGuiones()
        d.guardarGuiones(if (l.any { it.id == g.id }) l.map { if (it.id == g.id) g else it } else l + g)
    }

    suspend fun borrarGuion(id: String) = d.guardarGuiones(d.leerGuiones().filter { it.id != id })

    suspend fun preferencias(f: (PreferenciasCardio) -> PreferenciasCardio) = d.guardarCardio(f(d.leerCardio()))

    suspend fun meta(m: MetaCardio?) = d.guardarMetaCardio(m)
}
