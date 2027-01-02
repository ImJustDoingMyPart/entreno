package entreno.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** El guion de una salida de Cardio: pasos y repeticiones que la voz va anunciando (PLAN-cardio.md). */

@Serializable
enum class Lugar {
    @SerialName("cinta") CINTA,
    @SerialName("calle") CALLE,
}

@Serializable
enum class Deporte {
    @SerialName("correr") CORRER,
    @SerialName("caminar") CAMINAR,
    @SerialName("bici") BICI,
    @SerialName("otro") OTRO,
}

@Serializable
sealed interface Fin {
    @Serializable @SerialName("tiempo") data class Tiempo(val segundos: Int) : Fin

    /** Termina al cruzar los metros, medidos con el GPS (`Pista`). Solo lo usa el test; el editor no lo ofrece. */
    @Serializable @SerialName("distancia") data class Distancia(val metros: Int) : Fin

    /** Termina con "Saltar paso" (el test, cuando se diseñe). */
    @Serializable @SerialName("abierto") data object Abierto : Fin
}

@Serializable
sealed interface Bloque

@Serializable
@SerialName("paso")
data class Paso(
    /** "Tramo", "Pausa", "Rampa", "Vuelta a la calma". */
    val nombre: String,
    val fin: Fin,
    /** En cinta. */
    val kmh: Double? = null,
    /** Por sensación. */
    val rpe: Double? = null,
    /** Indicación libre; la voz la dice después del anuncio. */
    val texto: String? = null,
    /** Pasos por minuto; null = sin metrónomo. */
    val cadencia: Int? = null,
    /** Tramo a ritmo: entra en "tramos completos". */
    val cuenta: Boolean = false,
    /** Destino de "Cortar". */
    val calma: Boolean = false,
) : Bloque

/** Un solo nivel de repetición. Con `sinUltimo`, la última vuelta omite su último paso (la pausa). */
@Serializable
@SerialName("repetir")
data class Repetir(val veces: Int, val pasos: List<Paso>, val sinUltimo: Boolean = false) : Bloque

@Serializable
data class Guion(
    val id: String,
    val nombre: String,
    val deporte: Deporte = Deporte.CORRER,
    val bloques: List<Bloque>,
    /** El escalón de la específica (metros, meta de tramos y pausa), para anotar lo hecho. */
    val escalon: Tramos? = null,
)

/**
 * Un paso del guion ya desplegado. `numero` y `total` van en el primer paso de cada repetición ("tramo 3
 * de 6"). Una `llegada` es el margen para que la cinta alcance la velocidad del paso que sigue.
 */
data class PasoPlano(
    val paso: Paso,
    /** Duración; null en un paso abierto y en uno por metros. */
    val segundos: Int?,
    val numero: Int? = null,
    val total: Int? = null,
    val llegada: Boolean = false,
    /** En una llegada: si la velocidad nueva es mayor que la anterior. */
    val sube: Boolean = false,
    /** El paso termina con una META al cruzarlos; sin señal, como uno abierto. */
    val metros: Int? = null,
)

fun plano(g: Guion, lugar: Lugar, margen: Int): List<PasoPlano> {
    val pasos = mutableListOf<PasoPlano>()
    fun sumar(p: Paso, numero: Int?, total: Int?) {
        val segundos = when (val f = p.fin) {
            is Fin.Tiempo -> f.segundos
            Fin.Abierto, is Fin.Distancia -> null
        }
        pasos += PasoPlano(p, segundos, numero, total, metros = (p.fin as? Fin.Distancia)?.metros)
    }
    for (b in g.bloques) when (b) {
        is Paso -> sumar(b, null, null)
        is Repetir -> for (vuelta in 1..b.veces) b.pasos.forEachIndexed { i, p ->
            if (b.sinUltimo && vuelta == b.veces && i == b.pasos.lastIndex) return@forEachIndexed
            val numerado = i == 0 && b.veces > 1
            sumar(p, if (numerado) vuelta else null, if (numerado) b.veces else null)
        }
    }
    if (lugar != Lugar.CINTA || margen <= 0) return pasos
    val conLlegadas = mutableListOf<PasoPlano>()
    var ultima: Double? = null
    pasos.forEachIndexed { i, p ->
        val kmh = p.paso.kmh
        if (kmh != null) {
            if (kmh != pasos.getOrNull(i - 1)?.paso?.kmh) {
                conLlegadas += p.copy(segundos = margen, metros = null, llegada = true, sube = ultima.let { it == null || kmh > it })
            }
            ultima = kmh
        }
        conLlegadas += p
    }
    return conLlegadas
}
