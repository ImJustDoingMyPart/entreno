package entreno.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import entreno.nucleo.Locucion
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.PasoPlano
import entreno.nucleo.Posicion
import entreno.nucleo.Salida
import entreno.nucleo.plano
import entreno.nucleo.posicion
import entreno.nucleo.puedeDeshacer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * La guía de voz de Cardio (PLAN-cardio.md, "El servicio"). No lleva estado de la salida: cada 250 ms lee
 * la marcha guardada, calcula la posición y dice lo que quedó atrás. Si Android lo mata, al abrir la app
 * arranca de nuevo y sigue en el paso que corresponde.
 */
class GuiaVoz : Service() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var guia: Job? = null
    private var metronomo: Job? = null
    private var cadencia: Int? = null

    private lateinit var audio: AudioManager
    private lateinit var tts: TextToSpeech
    private val lista = CompletableDeferred<Boolean>()
    private lateinit var cerrojo: PowerManager.WakeLock
    private val aviso by lazy { AvisoCardio(this) }

    /** Frases en la cola del TTS, con la hora a la que tocaban: para el registro y para soltar el foco. */
    private val pendientes = ConcurrentHashMap<String, Long>()
    private var numero = 0

    private val voz = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // La música baja mientras habla y vuelve después. Si se pierde el foco, la voz calla y el reloj sigue.
    private val foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(voz)
        .setOnAudioFocusChangeListener { cambio ->
            if (cambio == AudioManager.AUDIOFOCUS_LOSS || cambio == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                tts.stop()
                pendientes.clear()
            }
        }
        .build()

    private val clics = SoundPool.Builder().setMaxStreams(1)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private var clic = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        clic = clics.load(this, R.raw.clic, 1)
        cerrojo = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "entreno:cardio")
        aviso.crearCanal()
        aviso.retirarTerminada()
        tts = TextToSpeech(this) { estado -> lista.complete(estado == TextToSpeech.SUCCESS) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(AvisoCardio.ID, preparando(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (guia == null) {
            cerrojo.acquire(TOPE_MS)
            guia = alcance.launch { guiar() }
        }
        return START_STICKY
    }

    private fun prepararVoz() {
        val argentina = Locale.forLanguageTag("es-AR")
        if (tts.setLanguage(argentina) < TextToSpeech.LANG_AVAILABLE) tts.setLanguage(Locale.forLanguageTag("es"))
        tts.setAudioAttributes(voz)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {
                val prevista = pendientes[id] ?: return
                val real = System.currentTimeMillis()
                entreno.registro.anotar("voz", "id" to id, "prevista" to prevista, "real" to real, "desvio" to (real - prevista))
            }

            override fun onDone(id: String) = soltar(id)

            @Deprecated("Deprecated in Java")
            override fun onError(id: String) = soltar(id)

            private fun soltar(id: String) {
                pendientes.remove(id)
                if (pendientes.isEmpty()) audio.abandonAudioFocusRequest(foco)
            }
        })
        val elegida = tts.voice
        entreno.vozActual.value = elegida?.let { "Voz ${it.name}" + if (it.isNetworkConnectionRequired) ", que necesita internet." else ", sin internet." }
            ?: "No hay una voz en español."
    }

    private fun decir(texto: String, prevista: Long) {
        // En una llamada no se habla.
        if (audio.mode != AudioManager.MODE_NORMAL || audio.requestAudioFocus(foco) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            entreno.registro.anotar("voz-callada", "texto" to texto, "prevista" to prevista)
            return
        }
        val id = "frase${++numero}"
        pendientes[id] = prevista
        entreno.registro.anotar("frase", "id" to id, "texto" to texto, "prevista" to prevista)
        tts.speak(texto, TextToSpeech.QUEUE_ADD, null, id)
    }

    private suspend fun guiar() {
        val hayVoz = lista.await()
        if (hayVoz) prepararVoz() else entreno.vozActual.value = "No se pudo iniciar la voz del teléfono."

        var inicio = 0L
        var pasos: List<PasoPlano> = emptyList()
        var antes = Posicion.ANTES
        var mostrado: AvisoCardio.Clave? = null
        var ultima: MarchaEnCurso? = null
        while (alcance.isActive) {
            val m: MarchaEnCurso = entreno.datos.leerMarcha() ?: break
            ultima = m
            val ahora = System.currentTimeMillis()
            val nueva = m.eventos.first().ts != inicio
            if (nueva) {
                inicio = m.eventos.first().ts
                pasos = plano(m.guion, m.lugar, m.margen)
            }
            val donde = posicion(pasos, m.eventos, ahora)
            if (nueva) {
                // Recién empezada se anuncia desde el principio; retomada, solo dónde va.
                antes = if (donde.totalActivo < RECIEN_S) Posicion.ANTES else donde
                if (antes !== Posicion.ANTES && !donde.terminada && !donde.extra) {
                    entreno.registro.anotar("retomada", "paso" to donde.paso, "transcurrido" to donde.transcurrido)
                    if (m.voz && hayVoz) decir(Locucion.anuncio(pasos, donde.paso, m.velocidades), ahora)
                }
            }
            for (salida in Locucion.cruces(pasos, antes, donde, m.velocidades)) when (salida) {
                is Salida.Decir -> if (m.voz && hayVoz) decir(salida.texto, ahora - salida.atraso)
                is Salida.Sonar -> entreno.plataforma.sonar(salida.sonido)
            }
            antes = donde
            // Un corte que terminó la salida se puede deshacer: hasta entonces, la guía espera.
            if (donde.terminada && !puedeDeshacer(m.eventos, ahora)) break

            val paso = pasos[donde.paso]
            marcar(paso.paso.cadencia?.takeIf { !donde.enPausa && !donde.terminada && !donde.extra && !paso.llegada })
            val clave = aviso.clave(m, donde, ahora)
            // Terminada se redibuja durante la ventana de «Deshacer».
            if (clave != mostrado) {
                mostrado = clave
                getSystemService(NotificationManager::class.java).notify(AvisoCardio.ID, aviso.mientras(m, pasos, donde, ahora))
            }
            delay(CADA_MS)
        }
        marcar(null)
        // Terminada y sin guardar: la notificación lleva a la pantalla final.
        if (entreno.datos.leerMarcha() != null) ultima?.let(aviso::mostrarTerminada)
        // Que termine de hablar antes de irse.
        var espera = 0L
        while (pendientes.isNotEmpty() && espera < ESPERA_MS) {
            delay(CADA_MS)
            espera += CADA_MS
        }
        stopSelf()
    }

    /** Un clic cada dos pasos: cae siempre en el mismo pie. */
    private fun marcar(pasosPorMinuto: Int?) {
        if (pasosPorMinuto == cadencia) return
        cadencia = pasosPorMinuto
        metronomo?.cancel()
        metronomo = pasosPorMinuto?.takeIf { it > 0 }?.let { c ->
            alcance.launch {
                val periodo = 60_000.0 * PASOS_POR_CLIC / c
                val desde = SystemClock.elapsedRealtime()
                var n = 0
                while (isActive) {
                    clics.play(clic, 1f, 1f, 1, 0, 1f)
                    n++
                    delay(maxOf(0L, desde + (n * periodo).toLong() - SystemClock.elapsedRealtime()))
                }
            }
        }
    }

    private fun preparando(): Notification = Notification.Builder(this, AvisoCardio.CANAL)
        .setSmallIcon(R.drawable.icono)
        .setContentTitle("Cardio")
        .setContentText("Preparando la voz…")
        .setOngoing(true)
        .setCategory(Notification.CATEGORY_WORKOUT)
        .build()

    override fun onDestroy() {
        alcance.cancel()
        tts.shutdown()
        clics.release()
        audio.abandonAudioFocusRequest(foco)
        if (cerrojo.isHeld) cerrojo.release()
        super.onDestroy()
    }

    companion object {
        private const val CADA_MS = 250L
        private const val ESPERA_MS = 15_000L
        private const val RECIEN_S = 3
        private const val PASOS_POR_CLIC = 2
        /** El cerrojo se suelta solo si algo queda colgado. */
        private const val TOPE_MS = 5 * 3_600_000L

        /** Arranca la guía si hay una salida sin terminar. Se puede llamar de más. */
        suspend fun siHaceFalta(ctx: Context) {
            val m = ctx.entreno.datos.leerMarcha() ?: return
            if (posicion(plano(m.guion, m.lugar, m.margen), m.eventos, System.currentTimeMillis()).terminada) return
            // Android no deja arrancarlo con la app fuera de la vista; se retoma al abrirla.
            runCatching { ctx.startForegroundService(Intent(ctx, GuiaVoz::class.java)) }
                .onFailure { ctx.entreno.registro.anotar("voz-sin-servicio", "error" to it.message) }
        }
    }
}
