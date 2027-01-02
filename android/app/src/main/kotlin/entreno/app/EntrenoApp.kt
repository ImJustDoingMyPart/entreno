package entreno.app

import android.app.Application
import androidx.core.content.edit
import entreno.datos.Acciones
import entreno.datos.AccionesCardio
import entreno.datos.Recorridos
import entreno.datos.abrirBase
import entreno.ui.Estado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Lo que vive mientras vive el proceso: la base, las acciones, el estado de la interfaz y los avisos.
 * Los receptores de la alarma y de la notificación lo toman de acá, con la app abierta o sin ella.
 */
class EntrenoApp : Application() {
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val datos by lazy { abrirBase(getDatabasePath("entreno.db").absolutePath) }
    val respaldo by lazy { RespaldoAndroid(this) }
    val acciones by lazy { Acciones(datos, System::currentTimeMillis, { UUID.randomUUID().toString() }, alCerrar = { respaldo.guardar() }) }
    /** Las coordenadas de las salidas, en la carpeta interna: no van al respaldo ni a `registro.jsonl`. */
    val recorridos by lazy { Recorridos(filesDir) { registro.anotar("recorrido-sin-escribir", "error" to it.message) } }
    val accionesCardio by lazy { AccionesCardio(datos, System::currentTimeMillis, { UUID.randomUUID().toString() }, alCerrar = { respaldo.guardar() }, recorridos = recorridos) }
    /** La voz que eligió `GuiaVoz`, para mostrarla. */
    val vozActual = MutableStateFlow<String?>(null)
    /** La última vez que se usó la voz no había ninguna en español que ande sin red: se avisa en Ajustes. */
    var faltaVoz: Boolean
        get() = getSharedPreferences("voz", MODE_PRIVATE).getBoolean("falta", false)
        set(v) = getSharedPreferences("voz", MODE_PRIVATE).edit { putBoolean("falta", v) }
    val registro by lazy { Registro(File(getExternalFilesDir(null), "registro.jsonl")) }
    val avisos by lazy { Avisos(this) }
    val plataforma by lazy { PlataformaAndroid(this) }
    val estado by lazy { Estado(datos, acciones, accionesCardio, plataforma, CoroutineScope(SupervisorJob() + Dispatchers.Main), System::currentTimeMillis) }

    override fun onCreate() {
        super.onCreate()
        avisos.crearCanales()
        // Si Android mató el proceso con un descanso en curso, la alarma se reprograma desde la base.
        alcance.launch { avisos.actualizar() }
        alcance.launch { accionesCardio.limpiarRecorridos() }
    }
}

val android.content.Context.entreno get() = applicationContext as EntrenoApp
