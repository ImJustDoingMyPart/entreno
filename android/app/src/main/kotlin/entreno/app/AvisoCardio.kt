package entreno.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import entreno.nucleo.Cardio
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.PasoPlano
import entreno.nucleo.Posicion
import entreno.nucleo.puedeDeshacer
import kotlinx.coroutines.launch

/**
 * La notificación de la salida en curso (PLAN-cardio.md, "La notificación"): Live Update con
 * `ProgressStyle`, un tramo por paso del plano, la cuenta regresiva del paso actual con el cronómetro del
 * sistema y, como mucho, tres acciones: «Pausar»/«Seguir», «Saltar» y «Cortar». Durante los 5 s después
 * de saltar o cortar, «Deshacer» reemplaza a «Saltar».
 */
class AvisoCardio(private val ctx: Context) {
    private val nm = ctx.getSystemService(NotificationManager::class.java)

    fun crearCanal() {
        nm.deleteNotificationChannel("cardio")
        nm.createNotificationChannel(NotificationChannel(CANAL, "Cardio en curso", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "El paso de la salida guiada y su cuenta regresiva."
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    private fun abrir(): PendingIntent = PendingIntent.getActivity(
        ctx, 2, Intent(ctx, Principal::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * `desbloquear`: el sistema pide desbloquear antes de mandarla. Va en las que no tienen vuelta después de
     * 5 s («Saltar», «Cortar» y «Terminar»): el 13-12-2026, con el teléfono en la riñonera, "Tocar para ver el teléfono"
     * encendió la pantalla 15 veces en media hora y un roce tocó «Saltar» en el último paso, que terminó
     * la salida a los 22 de 35 minutos de trote.
     */
    private fun accion(texto: String, nombre: String, codigo: Int, desbloquear: Boolean = false) = Notification.Action.Builder(
        null, texto,
        PendingIntent.getBroadcast(ctx, codigo, Intent(ctx, DesdeCardio::class.java).setAction(nombre), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
    ).setAuthenticationRequired(desbloquear).build()

    /** Lo que se redibuja cuando cambia: el paso, la pausa y la ventana de «Deshacer». */
    data class Clave(val paso: Int, val pausa: Boolean, val deshacer: Boolean, val extra: Boolean, val terminada: Boolean, val muda: Boolean)

    fun clave(m: MarchaEnCurso, pos: Posicion, ahora: Long, muda: Boolean) = Clave(pos.paso, pos.enPausa, puedeDeshacer(m.eventos, ahora), pos.extra, pos.terminada, muda)

    fun mientras(m: MarchaEnCurso, pasos: List<PasoPlano>, pos: Posicion, ahora: Long, muda: Boolean): Notification {
        val p = pasos[pos.paso]
        val estilo = Notification.ProgressStyle().setStyledByProgress(true)
        for (x in pasos) estilo.addProgressSegment(Notification.ProgressStyle.Segment(maxOf(1, x.segundos ?: 1)).setColor(TRAMO))
        estilo.setProgress(pasos.take(pos.paso).sumOf { it.segundos ?: 1 } + pos.transcurrido)
        val enGuion = !pos.extra && !pos.terminada

        val detalle = Cardio.detalle(p.paso, conDuracion = false).ifEmpty { null }
        val b = Notification.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.icono)
            .setContentTitle((if (pos.terminada) "Terminado" else if (pos.extra) "Extra" else Cardio.titulo(p)) + if (pos.enPausa) " · en pausa" else "")
            .setContentText(if (muda) "Abrí la app para que vuelva la voz" else listOfNotNull(if (!enGuion) "El guion ya terminó" else if (p.llegada) "Cambiá la velocidad" else detalle, m.guion.nombre).joinToString(" · "))
            .setStyle(estilo)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_WORKOUT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(ACENTO)
            .setContentIntent(abrir())
        if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) b.setRequestPromotedOngoing(true)
        val d = p.segundos
        if (pos.extra && !pos.enPausa && !pos.terminada) {
            // De extra el cronómetro cuenta para arriba.
            b.setUsesChronometer(true).setWhen(ahora - pos.segundosExtra * 1000L).setShowWhen(true)
        } else if (enGuion && d != null && !pos.enPausa) {
            b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(ahora + (d * 1000L - pos.msEnPaso)).setShowWhen(true)
        } else {
            b.setShowWhen(false).setShortCriticalText(if (pos.enPausa) "pausa" else if (enGuion) Cardio.titulo(p) else "fin")
        }
        val deshacer = puedeDeshacer(m.eventos, ahora)
        if (!pos.terminada) b.addAction(if (pos.enPausa) accion("Seguir", SEGUIR, 21) else accion("Pausar", PAUSAR, 22))
        if (deshacer) b.addAction(accion("Deshacer", DESHACER, 23))
        if (enGuion) {
            if (!deshacer) b.addAction(accion("Saltar", SALTAR, 24, desbloquear = true))
            b.addAction(accion("Cortar", CORTAR, 25, desbloquear = true))
        } else if (!pos.terminada) {
            b.addAction(accion("Terminar", TERMINAR, 26, desbloquear = true))
        }
        return b.build()
    }

    /** Terminada: la carrera se guarda en la app, así que la notificación lleva ahí. */
    fun terminada(m: MarchaEnCurso): Notification = Notification.Builder(ctx, CANAL)
        .setSmallIcon(R.drawable.icono)
        .setContentTitle("Terminaste ${m.guion.nombre.lowercase()}")
        .setContentText("Tocá para guardar la carrera.")
        .setCategory(Notification.CATEGORY_WORKOUT)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setColor(ACENTO)
        .setContentIntent(abrir())
        .setAutoCancel(true)
        .build()

    fun mostrarTerminada(m: MarchaEnCurso) = nm.notify(ID_TERMINADA, terminada(m))

    fun retirarTerminada() = nm.cancel(ID_TERMINADA)

    /** La que deja una pausa olvidada. Con la guía andando no hace nada: esa notificación es del servicio. */
    fun retirarEnPausa() = nm.cancel(ID)

    companion object {
        const val CANAL = "cardio-en-curso"
        const val ID = 3
        const val ID_TERMINADA = 4
        const val PAUSAR = "entreno.cardio.PAUSAR"
        const val SEGUIR = "entreno.cardio.SEGUIR"
        const val SALTAR = "entreno.cardio.SALTAR"
        const val CORTAR = "entreno.cardio.CORTAR"
        const val DESHACER = "entreno.cardio.DESHACER"
        const val TERMINAR = "entreno.cardio.TERMINAR"

        /** Los colores de la notificación de fuerza (`Avisos`): blanco y negro como la app. */
        private const val TRAMO = 0xFFE5E5E5.toInt()
        private const val ACENTO = 0xFF232323.toInt()
    }
}

/** Las acciones de la notificación de Cardio, con la pantalla bloqueada o no. La guía las toma de la base. */
class DesdeCardio : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.entreno
        val pendiente = goAsync()
        app.alcance.launch {
            try {
                val a = app.accionesCardio
                when (intent.action) {
                    AvisoCardio.PAUSAR -> a.pausar()
                    AvisoCardio.SEGUIR -> a.seguir()
                    AvisoCardio.SALTAR -> a.saltar()
                    AvisoCardio.CORTAR -> a.cortar()
                    AvisoCardio.DESHACER -> a.deshacer()
                    AvisoCardio.TERMINAR -> a.parar()
                }
                app.registro.anotar("cardio-notificacion", "accion" to intent.action, "bloqueada" to app.avisos.bloqueada())
                GuiaVoz.siHaceFalta(app)
            } finally {
                pendiente.finish()
            }
        }
    }
}
