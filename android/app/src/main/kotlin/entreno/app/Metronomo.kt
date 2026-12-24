package entreno.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * El metrónomo de Cardio: un período entero (el clic y su silencio) que el sistema de audio repite solo. El
 * compás lo lleva el reloj del audio, no las esperas de un hilo.
 */
class Metronomo(private val ctx: Context) {
    private val clic by lazy { leerClic() }
    private var pista: AudioTrack? = null
    private var cadencia: Int? = null

    /** Suena a `pasosPorMinuto`, o se calla con null. Se puede llamar de más. */
    fun marcar(pasosPorMinuto: Int?) {
        val c = pasosPorMinuto?.takeIf { it > 0 }
        if (c == cadencia) return
        callar()
        if (c == null) return
        cadencia = c
        val periodo = ShortArray((60.0 * HZ * PASOS_POR_CLIC / c).roundToInt())
        clic.copyInto(periodo, endIndex = minOf(clic.size, periodo.size))
        pista = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(HZ).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(periodo.size * Short.SIZE_BYTES)
            .build()
            .apply {
                write(periodo, 0, periodo.size)
                setLoopPoints(0, periodo.size, -1)
                play()
            }
    }

    fun callar() {
        cadencia = null
        pista?.release()
        pista = null
    }

    /** Las muestras de `clic.wav` (PCM de 16 bits, mono, 44.100 Hz; lo escribe `sonidos.py`). */
    private fun leerClic(): ShortArray {
        val b = ByteBuffer.wrap(ctx.resources.openRawResource(R.raw.clic).use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
        b.position(CABECERA_RIFF)
        while (true) {
            val nombre = ByteArray(4).also { b.get(it) }.decodeToString()
            val largo = b.getInt()
            if (nombre == "data") return ShortArray(minOf(largo, b.remaining()) / Short.SIZE_BYTES) { b.getShort() }
            b.position(b.position() + largo + largo % 2)
        }
    }

    private companion object {
        const val HZ = 44_100
        /** Un clic cada dos pasos: cae siempre en el mismo pie. */
        const val PASOS_POR_CLIC = 2
        const val CABECERA_RIFF = 12
    }
}
