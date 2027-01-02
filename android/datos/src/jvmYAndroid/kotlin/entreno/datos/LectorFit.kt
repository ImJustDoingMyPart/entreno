package entreno.datos

import com.garmin.fit.Decode
import com.garmin.fit.LapMesg
import com.garmin.fit.Mesg
import com.garmin.fit.MesgNum
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import entreno.nucleo.MensajesFit
import entreno.nucleo.RegistroFit
import entreno.nucleo.SesionFit
import entreno.nucleo.VueltaFit
import java.io.ByteArrayInputStream

/**
 * Lee un FIT con el SDK de Garmin y devuelve los mensajes que usa `ResumenFit`. Los nombres de deporte
 * quedan en minúsculas, como los da el SDK de JavaScript de la PWA ("running", "treadmill").
 */
object LectorFit {
    fun leer(bytes: ByteArray): MensajesFit {
        val d = Decode()
        if (!d.isFileFit(ByteArrayInputStream(bytes))) throw IllegalArgumentException("No es un archivo FIT.")
        if (!Decode().checkFileIntegrity(ByteArrayInputStream(bytes))) throw IllegalArgumentException("El archivo FIT está incompleto o dañado.")
        val sesiones = mutableListOf<SesionFit>()
        val vueltas = mutableListOf<VueltaFit>()
        val registros = mutableListOf<RegistroFit>()
        runCatching {
            Decode().read(ByteArrayInputStream(bytes)) { m: Mesg ->
                when (m.num) {
                    MesgNum.SESSION -> sesiones += sesion(SessionMesg(m))
                    MesgNum.LAP -> LapMesg(m).let { l ->
                        vueltas += VueltaFit(l.totalDistance?.d(), l.totalTimerTime?.d(), l.totalElapsedTime?.d(), l.avgHeartRate?.d())
                    }
                    MesgNum.RECORD -> RecordMesg(m).let { r ->
                        val ts = r.timestamp ?: return@let
                        registros += RegistroFit(ts.date.time, r.distance?.d(), r.positionLat != null, r.positionLat?.grados(), r.positionLong?.grados())
                    }
                }
            }
        }.onFailure { throw IllegalArgumentException("No se pudo leer el FIT: ${it.message}") }
        return MensajesFit(sesiones, vueltas, registros)
    }

    /** El SDK de Java da `Float` y `Short`: 452,4 s llega como 452,39999… Se toma el decimal que escribió el reloj. */
    private fun Number.d(): Double = if (this is Float) toString().toDouble() else toDouble()

    /** El FIT guarda los ángulos en semicírculos: 2^31 son 180 grados. */
    private fun Int.grados(): Double = this * (180.0 / 2147483648.0)

    private fun sesion(s: SessionMesg): SesionFit {
        // El FIT guarda zancadas por minuto (y la fracción aparte): los pasos son el doble.
        val zancadas = s.avgCadence?.d()?.let { it + (s.avgFractionalCadence?.d() ?: 0.0) }
        return SesionFit(
            sport = s.sport?.name?.lowercase(),
            subSport = s.subSport?.name?.lowercase(),
            inicio = s.startTime?.date?.time,
            distancia = s.totalDistance?.d(),
            tiempoCrono = s.totalTimerTime?.d(),
            tiempoTotal = s.totalElapsedTime?.d(),
            fcMedia = s.avgHeartRate?.d(),
            fcMax = s.maxHeartRate?.d(),
            cadencia = zancadas?.takeIf { it > 0 }?.let { it * 2 },
        )
    }
}
