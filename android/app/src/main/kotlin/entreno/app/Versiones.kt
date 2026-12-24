package entreno.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast

/**
 * Lo que cambia según la versión de Android (desde la 12, API 31). Las Live Updates y la barra por tramos
 * son de Android 16: antes, la misma notificación lleva la barra de avance común.
 */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.BAKLAVA)
private fun hayProgressStyle() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

/** Los tramos de la barra: `primario` del oscuro de la app (`Escala.kt`). */
private const val TRAMO = 0xFFE5E5E5.toInt()

/**
 * El cuerpo y la barra de avance: un tramo por cada valor de `tramos`, todos del mismo color; lo hecho va pleno
 * y lo que falta, apagado. Pide la promoción a Live Update donde existe.
 */
fun Notification.Builder.conAvance(cuerpo: String, tramos: List<Int>, hecho: Int): Notification.Builder {
    setContentText(cuerpo)
    if (!hayProgressStyle()) {
        // Sin `BigTextStyle` el cuerpo queda cortado en un renglón.
        return setStyle(Notification.BigTextStyle().bigText(cuerpo)).setProgress(tramos.sum(), hecho, false)
    }
    val estilo = Notification.ProgressStyle().setStyledByProgress(true)
    for (t in tramos) estilo.addProgressSegment(Notification.ProgressStyle.Segment(t).setColor(TRAMO))
    setStyle(estilo.setProgress(hecho))
    // La promoción se pide desde Android 16 QPR2 (36.1). `SDK_INT_FULL` no existe antes de la 16: va después del corte.
    if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) setRequestPromotedOngoing(true)
    return this
}

/** El texto del chip de la Live Update; antes de Android 16 no hay chip. */
fun Notification.Builder.conTextoCorto(texto: String): Notification.Builder =
    if (hayProgressStyle()) setShortCriticalText(texto) else this

/** Las Live Updates existen y están apagadas para la app. */
fun liveUpdatesApagadas(ctx: Context) =
    hayProgressStyle() && !ctx.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
