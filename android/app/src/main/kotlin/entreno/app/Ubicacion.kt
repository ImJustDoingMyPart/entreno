package entreno.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.SystemClock
import entreno.nucleo.PuntoPista
import entreno.ui.EstadoGps

/**
 * El receptor GPS del teléfono (PLAN-cardio.md, "El servicio y la batería"): solo el proveedor `gps` de
 * `LocationManager`, sin Play Services ni ubicación por red, a un punto por segundo. Lo prende y lo apaga
 * `GuiaVoz`, que es quien tiene el permiso de seguir con la pantalla apagada.
 */
class Ubicacion(private val ctx: Context, private val alPunto: (PuntoPista) -> Unit) {
    private val lm = ctx.getSystemService(LocationManager::class.java)
    private val oyente = object : LocationListener {
        override fun onLocationChanged(l: Location) = alPunto(punto(l))
        // Sin esto, Android 12 cae al apagar la ubicación a mitad de la salida.
        override fun onProviderDisabled(proveedor: String) = ctx.entreno.registro.anotar("gps-apagado")
        override fun onProviderEnabled(proveedor: String) = ctx.entreno.registro.anotar("gps-prendido")
    }
    private var prendida = false

    /** Se puede llamar de más. */
    @SuppressLint("MissingPermission") // `estado` lo comprueba.
    fun prender() {
        if (prendida || estado(ctx) == EstadoGps.SIN_PERMISO) return
        val pedido = LocationRequest.Builder(CADA_MS).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
        runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, pedido, ctx.mainExecutor, oyente) }
            .onSuccess { prendida = true }
            .onFailure { ctx.entreno.registro.anotar("gps-sin-arrancar", "error" to it.message) }
    }

    fun apagar() {
        if (!prendida) return
        lm.removeUpdates(oyente)
        prendida = false
    }

    companion object {
        private const val CADA_MS = 1_000L
        private const val NS_POR_MS = 1_000_000L

        /** La hora de los eventos: ahora menos la antigüedad del punto. `Location.time` es otro reloj. */
        private fun punto(l: Location) = PuntoPista(
            System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / NS_POR_MS,
            l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy.toDouble() else null,
        )

        /** Con solo la ubicación aproximada no alcanza: cuenta como sin permiso. */
        fun estado(ctx: Context): EstadoGps = when {
            ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED -> EstadoGps.SIN_PERMISO
            !ctx.getSystemService(LocationManager::class.java).let { it.isLocationEnabled && it.hasProvider(LocationManager.GPS_PROVIDER) && it.isProviderEnabled(LocationManager.GPS_PROVIDER) } -> EstadoGps.APAGADO
            else -> EstadoGps.LISTO
        }
    }
}
