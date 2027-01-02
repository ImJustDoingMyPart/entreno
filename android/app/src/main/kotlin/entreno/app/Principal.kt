package entreno.app

import android.content.ClipboardManager
import android.content.ClipData
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import entreno.datos.LectorFit
import entreno.nucleo.PuntoPista
import entreno.nucleo.ResumenFit
import entreno.ui.ColoresMapa
import entreno.ui.EstadoGps
import entreno.ui.Plataforma
import entreno.ui.Sonido
import entreno.ui.Vista
import entreno.ui.vistas.Raiz
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class Principal : ComponentActivity() {
    private var porGuardar: String? = null

    val abrir = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val texto = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@registerForActivityResult
        entreno.estado.importar(texto)
    }

    val crear = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val contenido = porGuardar
        porGuardar = null
        if (uri == null || contenido == null) return@registerForActivityResult
        contentResolver.openOutputStream(uri)?.use { it.write(contenido.toByteArray()) }
        entreno.estado.mensaje = "Respaldo guardado."
    }

    val carpeta = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@registerForActivityResult
        entreno.alcance.launch { entreno.respaldo.elegir(uri) }
    }

    val permiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) { entreno.plataforma.alCambiar() }

    /** La precisa se pide junto con la aproximada: Android deja elegir, y con la aproximada sola no se graba. */
    val permisoGps = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { dados ->
        entreno.plataforma.alCambiar()
        // Negado para siempre, Android ya no muestra el pedido: queda ir a los ajustes de la app.
        if (dados[Manifest.permission.ACCESS_FINE_LOCATION] != true && !preguntable && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null)))
        }
    }
    private var preguntable = true

    fun pedirGps() {
        val prefs = getSharedPreferences("gps", MODE_PRIVATE)
        preguntable = !prefs.getBoolean("pedido", false) || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
        prefs.edit { putBoolean("pedido", true) }
        permisoGps.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    val fit = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::leerFit) }

    /** Un FIT del reloj, elegido o compartido desde Zepp: se lee fuera del hilo principal. */
    fun leerFit(uri: android.net.Uri) {
        entreno.alcance.launch {
            val r = runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("No se pudo abrir el archivo.")
                ResumenFit.resumir(LectorFit.leer(bytes), kotlinx.datetime.TimeZone.currentSystemDefault())
            }
            entreno.registro.anotar("fit", "ok" to r.isSuccess, "error" to r.exceptionOrNull()?.message)
            runOnUiThread { entreno.estado.alLeerFit(r) }
        }
    }

    /** Zepp comparte el FIT con "Compartir": llega como ACTION_SEND o ACTION_VIEW. */
    private fun recibir(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return
        leerFit(uri)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recibir(intent)
    }

    fun guardar(nombre: String, contenido: String) {
        porGuardar = contenido
        crear.launch(nombre)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        entreno.plataforma.actividad = this
        // Sin este permiso no hay aviso del descanso: se pide al abrir, no a mitad de la primera sesión.
        // Hasta Android 12 no existe: las notificaciones vienen prendidas.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Se toma antes de componer: `EntrenoApp` también lo usa desde el hilo de fondo, y si se crea a mitad de la
        // primera composición, Compose no puede leerlo y la app se cae al abrir con una sesión en curso.
        val estado = entreno.estado
        setContent { Raiz(estado) }
        if (savedInstanceState == null) recibir(intent)
    }

    override fun onResume() {
        super.onResume()
        entreno.plataforma.alCambiar()
    }

    override fun onDestroy() {
        if (entreno.plataforma.actividad === this) entreno.plataforma.actividad = null
        super.onDestroy()
    }
}

/** Lo que la interfaz común le pide a Android, resuelto con la actividad que esté abierta. */
class PlataformaAndroid(private val app: EntrenoApp) : Plataforma {
    var actividad: Principal? = null

    // Los pitidos van por el canal de medios, como en la PWA: con auriculares suenan en los auriculares.
    private val sonidos = SoundPool.Builder().setMaxStreams(2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val tic = sonidos.load(app, R.raw.tic, 1)
    private val pitido = sonidos.load(app, R.raw.pitido, 1)

    /** La app a la vista y en el play: el fin del descanso suena acá y no hace falta la notificación. */
    val enElPlay: Boolean
        get() = actividad?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true && app.estado.vista == Vista.PLAY

    override fun sonar(s: Sonido) {
        if (!app.estado.ajustes.value.sonido) return
        sonidos.play(if (s == Sonido.TIC) tic else pitido, 1f, 1f, 1, 0, 1f)
    }

    override fun vibrar() {
        if (!app.estado.ajustes.value.vibracion) return
        app.getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 100, 200), -1))
    }

    override fun pantallaEncendida(si: Boolean) {
        val w = actividad?.window ?: return
        if (si) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override val gps = MutableStateFlow(Ubicacion.estado(app))

    override fun pedirGps() {
        val a = actividad ?: return
        when (Ubicacion.estado(app)) {
            EstadoGps.SIN_PERMISO -> a.pedirGps()
            EstadoGps.APAGADO -> a.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            EstadoGps.LISTO -> Unit
        }
    }

    @Composable
    override fun Mapa(lineas: List<List<PuntoPista>>, colores: ColoresMapa, interactivo: Boolean, modifier: Modifier) = MapaRecorrido(lineas, colores, interactivo, modifier)

    override fun alCambiar() {
        gps.value = Ubicacion.estado(app)
        app.alcance.launch {
            app.avisos.actualizar()
            GuiaVoz.siHaceFalta(app)
            if (app.datos.leerMarcha() == null) AvisoCardio(app).run {
                retirarTerminada()
                retirarEnPausa()
            }
        }
    }

    override fun elegirFit() {
        // Zepp no le pone un tipo propio al FIT: se acepta cualquier archivo y lo valida el lector.
        actividad?.fit?.launch(arrayOf("*/*"))
    }

    // La voz de «Escuchar» en el editor: la misma configuración que la guía, sin servicio.
    private var tts: android.speech.tts.TextToSpeech? = null

    override fun escuchar(frases: List<String>) {
        val t = tts
        if (t == null) {
            tts = android.speech.tts.TextToSpeech(app) { estado ->
                if (estado == android.speech.tts.TextToSpeech.SUCCESS) {
                    tts?.let { v ->
                        v.enEspanol(app)
                        hablar(v, frases)
                    }
                }
            }
        } else hablar(t, frases)
    }

    private fun hablar(t: android.speech.tts.TextToSpeech, frases: List<String>) {
        t.stop()
        frases.forEachIndexed { i, f -> t.speak(f, android.speech.tts.TextToSpeech.QUEUE_ADD, null, "escuchar$i") }
    }

    override fun elegirRespaldo() {
        actividad?.abrir?.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }

    private fun portapapeles() = app.getSystemService(ClipboardManager::class.java)

    override fun copiar(texto: String) {
        portapapeles().setPrimaryClip(ClipData.newPlainText("Entreno", texto))
    }

    override fun pegar(): String? = portapapeles().primaryClip?.getItemAt(0)?.coerceToText(app)?.toString()

    override fun guardarRespaldo(nombre: String, contenido: String) {
        actividad?.runOnUiThread { actividad?.guardar(nombre, contenido) }
    }

    override val respaldoAuto get() = app.respaldo.estado

    override fun elegirCarpeta() {
        actividad?.carpeta?.launch(null)
    }

    override fun respaldarAhora() {
        app.alcance.launch { app.respaldo.guardar() }
    }

    override fun pedirPermisos() {
        val a = actividad ?: return
        when {
            !notificaciones() ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) a.permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                else a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName))
            // Solo puede faltar en Android 12: desde el 13, `USE_EXACT_ALARM` no se puede apagar.
            !alarmasExactas() ->
                a.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.fromParts("package", a.packageName, null)))
            liveUpdatesApagadas(a) ->
                a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName))
        }
    }

    private fun notificaciones() = app.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun alarmasExactas() = app.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    override fun faltantes(): List<String> {
        val out = mutableListOf<String>()
        if (!notificaciones()) out += "Falta el permiso de notificaciones."
        if (liveUpdatesApagadas(app)) out += "Las Live Updates están apagadas para Entreno."
        if (!alarmasExactas()) out += "Android no deja programar alarmas exactas."
        if (app.faltaVoz) out += "No hay una voz en español que ande sin internet para la guía de Cardio."
        return out
    }

    // Inter es variable: cada peso que usa la escala pide su instancia por el eje wght.
    override val fuente = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
            Font(R.font.inter, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
        },
    )

    override val voz get() = app.vozActual

    override val version: String
        // La fecha de instalación: la forma de saber qué versión corre en el teléfono (la trampa de la PWA).
        get() = app.packageManager.getPackageInfo(app.packageName, 0).let {
            "${it.versionName}, instalada el ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date(it.lastUpdateTime))}"
        }

    override val rutaRegistro: String get() = app.registro.archivo.absolutePath
}
