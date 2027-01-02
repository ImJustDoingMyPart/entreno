package entreno.nucleo

/** Qué se dice y qué suena al pasar de una posición a otra. Las frases son las de PLAN-cardio.md, "La voz". */

enum class Sonido { TIC, FIN }

/** `atraso`: milisegundos entre el momento en que tocaba y la posición desde la que se emite. */
sealed interface Salida {
    val atraso: Long

    data class Decir(val texto: String, override val atraso: Long = 0) : Salida
    data class Sonar(val sonido: Sonido, override val atraso: Long = 0) : Salida
}

object Locucion {
    /** Desde cuántos segundos un paso avisa "Quedan 30 segundos". */
    private const val CON_AVISO = 90
    private const val AVISO = 30
    private const val LARGO = 600
    private const val CADA = 300
    private const val CUENTA_ATRAS = 3

    /** Cuántos segundos antes se avisa un paso por metros, que larga con el pitido final. */
    private const val LARGADA = 10

    /** Un paso más corto que esto solo se nombra: la frase entera no entraría ("Acelerá."). */
    private const val CORTO = 15

    /** Una pasada se dice "Empieza pasada": sola, "Pasada" no deja claro que ya hay que acelerar. */
    private fun titulo(p: PasoPlano) = (if (p.paso.nombre == "Pasada") "Empieza pasada" else p.paso.nombre) + (p.numero?.let { " $it de ${p.total}" } ?: "")

    private fun frase(s: String) = s.trim().replaceFirstChar { it.uppercase() }.let { if (it.last() in ".!?") it else "$it." }

    private fun rpe(p: PasoPlano) = p.paso.rpe?.let { "RPE " + Formato.velocidadHablada(it) }

    fun anuncio(plano: List<PasoPlano>, i: Int, velocidades: Boolean): String {
        val p = plano[i]
        val extra = p.paso.texto?.takeIf { it.isNotBlank() }?.let { " " + frase(it) } ?: ""
        if (p.llegada) {
            val pedido = if (!velocidades) "Cambiá la velocidad."
            else "${if (p.sube) "Subí" else "Bajá"} a ${Formato.velocidadHablada(p.paso.kmh!!)}."
            return "${titulo(p)}. $pedido"
        }
        if (p.metros != null) return "${titulo(p)}.$extra"
        val segundos = p.segundos ?: return "${titulo(p)}. Terminás vos.$extra"
        if (plano.getOrNull(i - 1)?.llegada == true) {
            val sensacion = rpe(p)?.let { ", $it" } ?: ""
            return "Ya. ${Formato.duracionHablada(segundos)}$sensacion.$extra"
        }
        if (segundos < CORTO) return "${titulo(p)}.$extra"
        val velocidad = p.paso.kmh?.takeIf { velocidades }?.let { ", a ${Formato.velocidadHablada(it)}" } ?: ""
        val sensacion = rpe(p)?.let { ", $it" } ?: ""
        return "${titulo(p)}. ${Formato.duracionHablada(segundos)}$velocidad$sensacion.$extra"
    }

    /** Al completar una vuelta de 400 m del test: dónde va y cuánto tardó esa vuelta. */
    fun parcial(metros: Int, segundos: Double): String = "${Formato.kg(metros.toDouble())} metros, ${Formato.duracionHablada(jsRound(segundos).toInt())}."

    const val SIN_SENAL = "Sin señal de GPS. Terminá el test vos."
    const val SENAL_PERDIDA = "Se perdió la señal de GPS."

    private class Marca(val ms: Long, val salida: Salida)

    /** Las marcas de un paso, en milisegundos desde que empieza. */
    private fun marcas(plano: List<PasoPlano>, i: Int, velocidades: Boolean): List<Marca> {
        val l = mutableListOf(Marca(0, Salida.Decir(anuncio(plano, i, velocidades))))
        val p = plano[i]
        val d = p.segundos
        if (d == null || p.llegada) return l
        if (d >= CON_AVISO) l += Marca((d - AVISO) * 1000L, Salida.Decir("Quedan $AVISO segundos."))
        if (d >= LARGO) for (van in CADA until d step CADA) {
            val quedan = d - van
            val cuanto = if (quedan % 60 == 0) "${quedan / 60}" else Formato.duracionHablada(quedan)
            l += Marca(van * 1000L, Salida.Decir("Van ${Formato.duracionHablada(van)}. Quedan $cuanto."))
        }
        plano.getOrNull(i + 1)?.takeIf { it.metros != null && d > LARGADA }?.let { s ->
            l += Marca((d - LARGADA) * 1000L, Salida.Decir("En $LARGADA segundos, el ${s.paso.nombre.lowercase()}. Largás con el pitido final."))
        }
        for (falta in CUENTA_ATRAS downTo 1) if (d > falta) l += Marca((d - falta) * 1000L, Salida.Sonar(Sonido.TIC))
        l += Marca(d * 1000L, Salida.Sonar(Sonido.FIN))
        return l.sortedBy { it.ms }
    }

    private fun Salida.con(atraso: Long): Salida = when (this) {
        is Salida.Decir -> copy(atraso = atraso)
        is Salida.Sonar -> copy(atraso = atraso)
    }

    /**
     * Milisegundos hasta lo próximo que pasa sin que nadie toque nada: una frase, un pitido, el paso que sigue,
     * el cierre de «Deshacer» o el tope de un olvido. Null si solo queda esperar una acción.
     */
    fun espera(plano: List<PasoPlano>, eventos: List<EventoMarcha>, pos: Posicion, ahora: Long): Long? {
        val faltan = mutableListOf<Long>()
        if (puedeDeshacer(eventos, ahora)) faltan += eventos.last().ts + MS_DESHACER - ahora
        when {
            pos.terminada -> Unit
            pos.enPausa -> faltan += inicioDePausa(eventos, ahora) + MS_OLVIDO - ahora
            pos.extra -> {
                val cada = CADA * 1000L
                faltan += cada - pos.msExtra % cada
                faltan += MS_OLVIDO - pos.msExtra
            }
            else -> {
                marcas(plano, pos.paso, velocidades = false).mapTo(faltan) { it.ms - pos.msEnPaso }
                plano[pos.paso].segundos?.let { faltan += it * 1000L - pos.msEnPaso }
            }
        }
        return faltan.filter { it > 0 }.minOrNull()
    }

    /** Todo lo que quedó atrás entre `antes` y `ahora`: un tic atrasado del servicio no pierde frases. */
    fun cruces(plano: List<PasoPlano>, antes: Posicion, ahora: Posicion, velocidades: Boolean): List<Salida> {
        val salen = mutableListOf<Salida>()
        val empieza = antes.paso < 0
        when {
            !empieza && ahora.saltos < antes.saltos -> salen += Salida.Decir("Seguimos con ${titulo(plano[ahora.paso]).lowercase()}.")
            !empieza && ahora.saltos > antes.saltos -> {
                if (ahora.cortada && !antes.cortada) salen += Salida.Decir("Cortaste.")
                ahora.meta?.takeIf { it != antes.meta }?.let { salen += Salida.Decir(parcial(it.metros, it.segundos.toDouble())) }
                if (!ahora.terminada && !ahora.extra) salen += Salida.Decir(anuncio(plano, ahora.paso, velocidades))
            }
            else -> {
                val primero = maxOf(0, antes.paso)
                for (i in primero..ahora.paso) {
                    val desde = if (i == antes.paso) antes.msEnPaso else -1L
                    val hasta = if (i == ahora.paso) ahora.msEnPaso else Long.MAX_VALUE
                    // Lo que pasó desde este punto del paso hasta la posición actual.
                    val despues = (i until ahora.paso).sumOf { (plano[it].segundos ?: 0) * 1000L } + ahora.msEnPaso
                    for (m in marcas(plano, i, velocidades)) {
                        if (m.ms > desde && m.ms <= hasta) salen += m.salida.con(maxOf(0, despues - m.ms))
                    }
                }
            }
        }
        if (ahora.extra && !antes.extra) salen += Salida.Decir("Terminaste el guion. El reloj sigue hasta que toques Terminar.")
        // De extra, cada 5 minutos.
        if (ahora.extra && !ahora.terminada) {
            val desde = if (antes.extra) antes.segundosExtra else 0
            for (van in (desde / CADA + 1) * CADA..ahora.segundosExtra step CADA) salen += Salida.Decir("Van ${Formato.duracionHablada(van)} de más.")
        }
        if (!empieza && ahora.enPausa != antes.enPausa) salen += Salida.Decir(if (ahora.enPausa) "En pausa." else "Seguimos.")
        if (ahora.terminada && !antes.terminada) salen += Salida.Decir("Terminaste. Guardá la carrera en la app.")
        if (antes.terminada && !ahora.terminada) salen += Salida.Decir("Seguimos.")
        return salen
    }
}
