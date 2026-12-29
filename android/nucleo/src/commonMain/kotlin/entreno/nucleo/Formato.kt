package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** Formato de números, cargas y tiempos (port de `src/lib/formato.ts`, que usa `es-AR`). */
object Formato {
    /**
     * Kilos con hasta dos decimales, coma decimal y punto de miles: 1234.5 → "1.234,5". Primero el
     * redondeo de la PWA (`Math.round(n * 100) / 100`) y después el de `toLocaleString`.
     */
    fun kg(n: Double?): String {
        if (n == null) return "—"
        val r = jsRound(n * 100) / 100
        val centesimos = jsRound(abs(r) * 100).toLong()
        val entero = centesimos / 100
        val dec = (centesimos % 100).toInt()
        val miles = entero.toString().reversed().chunked(3).joinToString(".").reversed()
        val decimales = when {
            dec == 0 -> ""
            dec % 10 == 0 -> "," + (dec / 10)
            else -> "," + dec.toString().padStart(2, '0')
        }
        val signo = if (r < 0 && centesimos != 0L) "-" else ""
        return signo + miles + decimales
    }

    /** Peso tal como se carga: en un corporal, "PC +15" o "PC −10" (asistido) o "PC" sin lastre. */
    fun carga(n: Double?, corporal: Boolean): String {
        if (n == null) return if (corporal) "PC" else "—"
        if (!corporal) return "${kg(n)} kg"
        if (n == 0.0) return "PC"
        return "PC ${if (n > 0) "+" else "−"}${kg(abs(n))}"
    }

    /** Con `segundos`, lo hecho es una posición sostenida: "40 s @8"; sin lastre, el cuerpo no se nombra. */
    fun hecha(h: SerieHecha, corporal: Boolean, segundos: Boolean = false): String {
        if (segundos) {
            val con = if (h.peso == null || (corporal && h.peso == 0.0)) "" else "${carga(h.peso, corporal)} × "
            return "$con${h.reps} s${if (h.rpe != null) " @" + kg(h.rpe) else ""}"
        }
        val peso = if (h.peso == null && !corporal) "" else "${carga(h.peso, corporal)} × "
        return "$peso${h.reps}${if (h.rpe != null) " @" + kg(h.rpe) else ""}"
    }

    fun objetivo(o: Objetivo, corporal: Boolean): String {
        val base = Notacion.textoReps(o.reps, o.alMenos, o.tiempo, o.segundos) + (if (o.rpe != null) " " + Notacion.textoRpe(o.rpe) else "")
        return if (o.peso == null || (o.segundos == true && corporal && o.peso == 0.0)) base else "$base → ${carga(o.peso, corporal)}"
    }

    /**
     * Las series de un ejercicio como se van a hacer, una línea por tanda de iguales: "3 × 5 @6 → 100 kg".
     * Los drops, las miniseries y las de fatiga no cuentan: cuántas son se ve recién al hacerlas.
     */
    fun tandas(series: List<SerieRegistro>, corporal: Boolean): List<String> {
        val tandas = mutableListOf<Pair<String, Int>>()
        for (s in series) {
            if (s.tipo != null) continue
            val texto = objetivo(s.objetivo, corporal)
            if (tandas.lastOrNull()?.first == texto) tandas[tandas.lastIndex] = texto to tandas.last().second + 1
            else tandas.add(texto to 1)
        }
        return tandas.map { (texto, n) -> "$n × $texto" }
    }

    fun reloj(seg: Double): String {
        val s = max(0L, jsRound(seg).toLong())
        val h = s / 3600
        val m = (s % 3600) / 60
        val r = s % 60
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${r.toString().padStart(2, '0')}" else "$m:${r.toString().padStart(2, '0')}"
    }

    private val DIAS = listOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")

    /** "lun 2/11". */
    fun fecha(d: LocalDate) = "${DIAS[d.dayOfWeek.isoDayNumber % 7]} ${d.day}/${d.month.number}"

    /** "14:30" o "1:02:10" → segundos; null si no se entiende. */
    fun aSegundos(txt: String): Double? {
        // `Number("")` es 0 en JavaScript.
        val partes = txt.trim().split(':').map { p -> if (p.isBlank()) 0.0 else p.trim().toDoubleOrNull() }
        if (partes.any { it == null || !it.isFinite() || it < 0 }) return null
        return partes.fold(0.0) { acc, n -> acc * 60 + n!! }
    }

    fun ritmo(metros: Double, seg: Double): String {
        if (metros == 0.0 || seg == 0.0) return "—"
        return "${reloj((seg / metros) * 1000)}/km"
    }

    private fun cuantos(n: Int, uno: String) = "$n $uno${if (n == 1) "" else "s"}"

    /** Una duración para la voz: "2 minutos 20", "1 minuto", "20 segundos". */
    fun duracionHablada(seg: Int): String {
        val m = seg / 60
        val s = seg % 60
        if (m == 0) return cuantos(s, "segundo")
        return cuantos(m, "minuto") + if (s == 0) "" else " $s"
    }

    /** Con un decimal como mucho: "10 coma 3", "8". */
    fun velocidadHablada(kmh: Double): String {
        val decimos = jsRound(kmh * 10).toInt()
        return if (decimos % 10 == 0) "${decimos / 10}" else "${decimos / 10} coma ${decimos % 10}"
    }

    /** El ritmo de una velocidad, para decirlo en la calle: "a 5 minutos 50 el kilómetro". Nada de "5:50": el TTS lo lee como una hora ("cinco cincuenta a. m."). */
    fun ritmoHablado(kmh: Double): String = "a ${duracionHablada(jsRound(3600 / kmh).toInt())} el kilómetro"

    /** "+1,5", "−0,3" o "±0,0": el desvío con su signo y un decimal, redondeado como `toFixed(1)`. */
    fun signo(n: Double?): String {
        if (n == null) return "—"
        val s = if (n > 0) "+" else if (n < 0) "−" else "±"
        return s + unDecimal(abs(n)).replace('.', ',')
    }

    /**
     * `toFixed(1)` mira el valor binario exacto: 0,25 sube a 0,3 y 0,35 (que es 0,34999…) queda en 0,3.
     * 10·x se arma como 8x + 2x, que son exactos, y `e` recupera lo que la suma redondeó.
     */
    private fun unDecimal(x: Double): String {
        val a = x * 8
        val b = x * 2
        val suma = a + b
        val e = b - (suma - a)
        var k = floor(suma)
        val resto = (suma - k) - 0.5
        if (resto > 0 || (resto == 0.0 && e >= 0)) k += 1
        val t = k.toLong()
        return "${t / 10}.${t % 10}"
    }
}
