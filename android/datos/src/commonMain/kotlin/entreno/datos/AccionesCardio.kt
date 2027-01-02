package entreno.datos

import entreno.nucleo.Calculos
import entreno.nucleo.Carrera
import entreno.nucleo.Deporte
import entreno.nucleo.EventoMarcha
import entreno.nucleo.Guiada
import entreno.nucleo.Guion
import entreno.nucleo.Importada
import entreno.nucleo.Lugar
import entreno.nucleo.MS_OLVIDO
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.MedidoCon
import entreno.nucleo.MetaCardio
import entreno.nucleo.Pista
import entreno.nucleo.PreferenciasCardio
import entreno.nucleo.PuntoPista
import entreno.nucleo.ResumenFit
import entreno.nucleo.TipoCarrera
import entreno.nucleo.TipoEvento
import entreno.nucleo.Tramos
import entreno.nucleo.hecho
import entreno.nucleo.jsRound
import entreno.nucleo.olvido
import entreno.nucleo.Olvido
import entreno.nucleo.plano
import entreno.nucleo.posicion
import entreno.nucleo.puedeDeshacer
import entreno.nucleo.segundosAbiertos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.math.abs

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
    /** Dónde van las coordenadas; sin esto no se graba ni se mide con el teléfono. */
    private val recorridos: Recorridos? = null,
) {
    /**
     * Leer la marcha y volver a guardarla es un solo paso: la pantalla, la notificación y la guía escriben
     * desde hilos distintos, y sin esto la segunda borraría el evento de la primera.
     */
    private val cerrojo = Mutex()

    /** Empieza la salida (o devuelve la que ya está en curso). Con `gps`, en la calle, graba el recorrido. */
    suspend fun empezar(guion: Guion, lugar: Lugar, tipo: TipoCarrera, intervalos: String = "", gps: Boolean = false): MarchaEnCurso = cerrojo.withLock {
        d.leerMarcha()?.let { return@withLock it }
        val p = d.leerCardio()
        // Un guion que no se puede guiar falla acá, antes de guardar nada.
        require(plano(guion, lugar, p.margen).isNotEmpty()) { "El guion no tiene pasos." }
        val m = MarchaEnCurso(guion, lugar, tipo, p.margen, p.voz, p.velocidades, listOf(EventoMarcha(ahora(), TipoEvento.INICIO)), intervalos, gps = gps && lugar == Lugar.CALLE && recorridos != null)
        recorridos?.empezar()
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

    /** Las vueltas de 400 m que ya se completaron: se guardan para no decirlas dos veces y para la carrera. */
    suspend fun parciales(l: List<Double>): MarchaEnCurso? = cerrojo.withLock {
        val m = d.leerMarcha() ?: return@withLock null
        if (l.size <= (m.parciales?.size ?: 0)) return@withLock m
        m.copy(parciales = l).also { d.guardarMarcha(it) }
    }

    /**
     * Se cruzaron los metros del paso a la hora `ts`, que puede ser anterior a ahora (es la interpolada, o
     * la guía estuvo muerta). Si después de esa hora pasó algo, manda lo que hizo el corredor.
     */
    suspend fun meta(ts: Long, l: List<Double>): MarchaEnCurso? = cerrojo.withLock {
        val m = d.leerMarcha() ?: return@withLock null
        val pos = donde(m, ts)
        val vale = ts >= m.eventos.last().ts && ts <= ahora() && !pos.enPausa && !pos.terminada && !pos.extra &&
            plano(m.guion, m.lugar, m.margen)[pos.paso].metros != null
        if (!vale) return@withLock m
        m.copy(eventos = m.eventos + EventoMarcha(ts, TipoEvento.META), parciales = l).also { d.guardarMarcha(it) }
    }

    /**
     * Los metros de la salida según el teléfono; null si no se está grabando, no hubo señal o faltó un pedazo.
     * `hasta` son los eventos con el cierre, que puede llegar mucho después de que se apagó el GPS.
     */
    fun metrosMedidos(m: MarchaEnCurso, hasta: List<EventoMarcha> = m.eventos): Double? {
        if (!m.gps) return null
        val p = recorridos?.pista() ?: return null
        if (Pista.incompleta(p, m.eventos, m.guion.deporte)) return null
        return Pista.distancia(p, hasta, m.guion.deporte).takeIf { it > 0 }
    }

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
        // El test que terminó por sus metros queda como lo midió el teléfono, aunque después llegue el FIT.
        val cruzada = posicion(pasos, eventos, eventos.last().ts).meta?.takeIf { m.tipo == TipoCarrera.TEST }
        // La pista mide toda la salida: del test sin META no dice nada.
        val medida = if (m.tipo == TipoCarrera.TEST) null else metrosMedidos(m, eventos)
        val metros = cruzada?.metros?.toDouble() ?: distancia.takeIf { it > 0 } ?: medida?.let { jsRound(it) } ?: 0.0
        val delTelefono = cruzada != null || medida != null && abs(metros - medida) < REDONDEO_M
        val c = Carrera(
            id = nuevoId(),
            fecha = Calculos.fechaLocal(eventos.first().ts, zona()),
            tipo = m.tipo,
            distancia = metros,
            // Del test se anota el tiempo del paso abierto (los 2.400 m), no el de toda la salida.
            tiempo = (segundosAbiertos(pasos, eventos)?.takeIf { m.tipo == TipoCarrera.TEST } ?: posicion(pasos, eventos, eventos.last().ts).totalActivo).toDouble(),
            intervalos = m.intervalos,
            tramos = tramos,
            nota = nota,
            rpe = rpe,
            lugar = m.lugar,
            deporte = m.guion.deporte,
            guiada = Guiada(m.guion, eventos, m.margen, parciales = m.parciales),
            velocidad = velocidad,
            medidoCon = MedidoCon.TELEFONO.takeIf { delTelefono },
        )
        d.guardar(c)
        recorridos?.cerrar(c.id)
        d.guardarMarcha(null)
        return c
    }

    suspend fun descartar() = cerrojo.withLock {
        // Primero las coordenadas: si la app muere en el medio, no quedan sin salida.
        recorridos?.descartar()
        d.guardarMarcha(null)
    }

    /**
     * Se corre al abrir la app y no al importar un respaldo: si se importó uno viejo por error, importar
     * enseguida el bueno conserva los recorridos.
     */
    suspend fun limpiarRecorridos() = cerrojo.withLock {
        recorridos?.limpiar(d.carreras.first().map { it.id }, d.leerMarcha() != null)
    }

    /** Una carrera registrada a mano o con lo del reloj (`r`), que trae su recorrido. */
    suspend fun registrar(c: Carrera, r: Importada? = null) {
        d.guardar(c)
        if (r != null) guardarRecorrido(c, r)
        alCerrar()
    }

    /** Una carrera guiada a la que le llegó el FIT. */
    suspend fun completar(c: Carrera, r: Importada) = registrar(ResumenFit.completar(c, r), r)

    /** Solo el recorrido: el FIT es de una carrera que ya estaba. Devuelve si quedó guardado. */
    suspend fun guardarRecorrido(c: Carrera, r: Importada): Boolean = withContext(Dispatchers.Default) {
        recorridos?.guardarReloj(c.id, ResumenFit.recorrido(r)) == true
    }

    /** Por dónde fue, para el mapa: una línea por cada tramo con señal. Vacío si no hay recorrido. */
    suspend fun recorrido(c: Carrera): List<List<PuntoPista>> = withContext(Dispatchers.Default) {
        Pista.lineas(recorridos?.leer(c.id) ?: emptyList(), c.deporte ?: Deporte.CORRER)
    }

    suspend fun borrar(c: Carrera) {
        d.borrarCarrera(c.id)
        recorridos?.borrar(c.id)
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

    private companion object {
        /** La pantalla final muestra la distancia en kilómetros con dos decimales: hasta acá es la misma. */
        const val REDONDEO_M = 10.0
    }
}
