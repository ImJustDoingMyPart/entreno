package entreno.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import entreno.nucleo.Sesiones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Corre `bloque` fuera del hilo principal y le avisa al sistema cuando termina. */
private fun BroadcastReceiver.enSegundoPlano(ctx: Context, bloque: suspend (EntrenoApp) -> Unit) {
    val app = ctx.entreno
    val pendiente = goAsync()
    app.alcance.launch {
        try { bloque(app) } finally { pendiente.finish() }
    }
}

/** Sonó la alarma del descanso: anota cuándo, suena y redibuja la notificación de la sesión. */
class FinDescanso : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = enSegundoPlano(ctx) { app ->
        val ahora = System.currentTimeMillis()
        val fin = intent.getLongExtra(Avisos.EXTRA_FIN, 0)
        app.registro.anotar(
            "sono", "fin" to fin, "ahora" to ahora, "atraso" to (ahora - fin),
            "bloqueada" to app.avisos.bloqueada(), "pantalla" to app.avisos.pantallaEncendida(),
        )
        val ajustes = app.datos.leerAjustes()
        // Con el play a la vista el pitido ya sonó en la app (Play.kt): la notificación sonaría dos veces.
        val enElPlay = app.plataforma.enElPlay
        app.registro.anotar("aviso", "fin" to fin, "por" to if (enElPlay) "app" else "notificacion")
        if (!enElPlay && ajustes.aviso && (ajustes.sonido || ajustes.vibracion)) app.avisos.sonar()
        app.avisos.anotada = null
        app.avisos.actualizar()
    }
}

/** Las acciones de la notificación (RPE, "Hecha", "Calentada", "Deshacer", "+30 s", "Listo", "Saltar", "Cerrar sesión"), con la pantalla bloqueada o no. */
class DesdeNotificacion : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = enSegundoPlano(ctx) { app ->
        val paso = Sesiones.Paso(intent.getIntExtra(Avisos.EXTRA_ITEM, -1), intent.getIntExtra(Avisos.EXTRA_SERIE, -1))
        when (intent.action) {
            Avisos.HECHA -> hecha(app, intent, paso)
            Avisos.CALENTADA -> {
                // La serie de calentamiento que sigue queda tildada, igual que tocarla en el play.
                val s = app.datos.sesionAbierta()
                val slot = s?.items?.getOrNull(paso.item)?.slotId
                // Es estado de Compose: se toca en el hilo principal.
                if (slot != null) withContext(Dispatchers.Main) { app.estado.calentadas[slot] = (app.estado.calentadas[slot] ?: 0) + 1 }
            }
            Avisos.MAS30 -> app.acciones.correrDescanso(30)
            Avisos.LISTO -> {
                app.acciones.terminarDescanso()
                app.avisos.anotada = null
            }
            Avisos.SALTAR -> {
                app.acciones.saltar(paso)
                app.avisos.anotada = null
                app.avisos.retirarFin()
            }
            Avisos.CERRAR -> {
                app.acciones.terminar()
                app.avisos.anotada = null
            }
            Avisos.DESHACER -> {
                app.acciones.deshacer(paso)
                app.acciones.terminarDescanso()
                app.avisos.anotada = null
            }
        }
        app.avisos.actualizar()
    }

    /**
     * Confirma la serie con la carga y las reps que proponía la notificación y el RPE del botón tocado
     * (sin RPE en "Hecha"). Queda en el registro de la puerta con `bloqueada`.
     */
    private suspend fun hecha(app: EntrenoApp, intent: Intent, paso: Sesiones.Paso) {
        val bloqueada = app.avisos.bloqueada()
        val rpe = if (intent.hasExtra(Avisos.EXTRA_RPE)) intent.getDoubleExtra(Avisos.EXTRA_RPE, 0.0) else null
        val s = app.datos.sesionAbierta()
        // Si la serie ya no está pendiente (se anotó en la app mientras tanto), no se pisa.
        val pendiente = s != null && paso.item in s.items.indices && paso.serie in s.items[paso.item].series.indices &&
            Sesiones.serie(s, paso).let { it.hecho == null && it.saltada != true }
        val v = if (pendiente) app.avisos.valores(paso) else null
        val reps = v?.reps
        val ej = s?.let { app.datos.todosLosEjercicios()[it.items[paso.item].ejercicioId] }
        if (v == null || reps == null || ej == null) {
            app.avisos.error = "la serie ya no está pendiente"
            app.registro.anotar("anotar", "bloqueada" to bloqueada, "rpe" to rpe, "guardada" to false, "error" to "no pendiente")
            return
        }
        app.acciones.registrar(paso, v.peso, reps, rpe)
        app.avisos.error = null
        app.avisos.anotada = paso to app.avisos.hecha(v.peso, reps, rpe, ej.corporal)
        app.avisos.retirarFin()
        app.registro.anotar("anotar", "bloqueada" to bloqueada, "rpe" to rpe, "guardada" to true)
    }
}

/** Al reiniciar el teléfono se pierden las alarmas: se reprograma la del descanso, si quedó una. */
class AlArrancar : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        enSegundoPlano(ctx) { it.avisos.actualizar() }
    }
}
