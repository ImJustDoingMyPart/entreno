package entreno.app

import android.app.ForegroundServiceStartNotAllowedException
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
import android.os.IBinder
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import entreno.nucleo.Locucion
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.Olvido
import entreno.nucleo.PasoPlano
import entreno.nucleo.Pista
import entreno.nucleo.Posicion
import entreno.nucleo.Salida
import entreno.nucleo.olvido
import entreno.nucleo.plano
import entreno.nucleo.posicion
import entreno.nucleo.puedeDeshacer
import entreno.ui.EstadoGps
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * La guía de voz de Cardio (PLAN-cardio.md, "El servicio"). No lleva estado de la salida: lee la
 * marcha guardada, calcula la posición, dice lo que quedó atrás y duerme hasta lo próximo que toque
 * (`Locucion.espera`) o hasta que algo cambie. Si Android lo mata, al abrir la app arranca de nuevo y sigue
 * en el paso que corresponde.
 */
class GuiaVoz : Service() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var guia: Job? = null
    private val metronomo by lazy { Metronomo(this) }
    /** Despierta a la guía: cambió la marcha, empezó o terminó una llamada, o se abrió la app. */
    private val senal = Channel<Unit>(Channel.CONFLATED)
    /** Lo que muestra la notificación, para no pisarla cuando el servicio se vuelve a llamar. */
    private var mostrada: Notification? = null
    /**
     * Lo reinició el sistema con la app fuera de la vista: Android 17 puede negarle el audio (no hay error,
     * solo falla el pedido de foco). `muda` es que lo negó, y la notificación pide abrir la app.
     */
    private var reiniciada = false
    private var muda = false

    /**
     * Si el servicio corre con el tipo `location`. Android solo lo da con la app a la vista: reiniciado por el
     * sistema sigue sin GPS hasta que se abre la app.
     */
    private var conUbicacion = false
    private val ubicacion by lazy { Ubicacion(this) { p -> entreno.recorridos.sumar(p); alPunto() } }
    /** El paso por metros en curso: con cada punto se mira si hay algo que decir, sin leer la base. */
    private var midiendo: Pair<MarchaEnCurso, List<PasoPlano>>? = null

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

    private val alCambiarModo = AudioManager.OnModeChangedListener { senal.trySend(Unit) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        audio.addOnModeChangedListener(mainExecutor, alCambiarModo)
        cerrojo = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "entreno:cardio")
        aviso.crearCanal()
        aviso.retirarTerminada()
        tts = TextToSpeech(this) { estado -> lista.complete(estado == TextToSpeech.SUCCESS) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            alFrente(intent?.getBooleanExtra(GPS, false) == true)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // Se retoma al abrir la app.
            entreno.registro.anotar("voz-sin-servicio", "error" to e.message)
            stopSelf()
            return START_NOT_STICKY
        }
        // Sin intent es un reinicio del sistema; con intent, la app a la vista o la notificación.
        reiniciada = intent == null
        if (reiniciada) entreno.registro.anotar("reiniciada") else muda = false
        if (guia == null) {
            cerrojo.acquire(TOPE_MS)
            alcance.launch { entreno.datos.marcha.collect { senal.trySend(Unit) } }
            guia = alcance.launch { guiar() }
        } else senal.trySend(Unit)
        return START_STICKY
    }

    /** Sin permiso, o si Android no da la ubicación desde el segundo plano, la guía sigue y el test queda abierto. */
    private fun alFrente(gps: Boolean) {
        val voz = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        val aviso = mostrada ?: preparando()
        conUbicacion = gps && Ubicacion.estado(this) != EstadoGps.SIN_PERMISO && runCatching {
            startForeground(AvisoCardio.ID, aviso, voz or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        }.onFailure {
            if (it !is SecurityException) throw it
            entreno.registro.anotar("gps-sin-servicio", "error" to it.message)
        }.isSuccess
        if (!conUbicacion) startForeground(AvisoCardio.ID, aviso, voz)
    }

    private fun alPunto() {
        val (m, pasos) = midiendo ?: return
        val x = Pista.medir(pasos, m.eventos, entreno.recorridos.pista(), m.guion.deporte, System.currentTimeMillis()) ?: return
        if (x.cruce != null || x.parciales.size > (m.parciales?.size ?: 0)) senal.trySend(Unit)
    }

    private fun prepararVoz() {
        tts.enEspanol(entreno)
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
    }

    /** En una llamada callan la voz, los pitidos y el metrónomo; el reloj sigue. */
    private fun enLlamada() = audio.mode != AudioManager.MODE_NORMAL

    private fun decir(texto: String, prevista: Long) {
        val foco = if (enLlamada()) null else audio.requestAudioFocus(foco)
        muda = reiniciada && foco == AudioManager.AUDIOFOCUS_REQUEST_FAILED
        if (foco != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            entreno.registro.anotar("voz-callada", "texto" to texto, "prevista" to prevista, "llamada" to (foco == null), "reiniciada" to reiniciada)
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
        /** El paso al que ya se le avisó que no hay señal, y si se avisó que se perdió. */
        var sinSenal = -1
        var perdida = false
        // Recién arrancada no hay puntos todavía: eso no es haber perdido la señal.
        val arranque = System.currentTimeMillis()
        while (alcance.isActive) {
            val m: MarchaEnCurso = entreno.accionesCardio.cerrarOlvidada() ?: break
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
            if (m.gps && conUbicacion && !donde.terminada) ubicacion.prender() else ubicacion.apagar()
            val medicion = if (m.gps) Pista.medir(pasos, m.eventos, entreno.recorridos.pista(), m.guion.deporte, ahora) else null
            midiendo = if (medicion == null) null else m to pasos
            if (medicion?.cruce != null) {
                entreno.registro.anotar("meta", "cruce" to medicion.cruce, "metros" to medicion.recorrido, "parciales" to medicion.parciales.joinToString(" "))
                val tras = entreno.accionesCardio.meta(medicion.cruce!!, medicion.parciales)
                // La vuelta que sigue la lee de la base y la anuncia.
                if (tras != null && tras.eventos.size > m.eventos.size) continue
            }
            for (salida in Locucion.cruces(pasos, antes, donde, m.velocidades)) when (salida) {
                is Salida.Decir -> if (m.voz && hayVoz) decir(salida.texto, ahora - salida.atraso)
                is Salida.Sonar -> if (!enLlamada()) entreno.plataforma.sonar(salida.sonido)
            }
            if (medicion != null) {
                val vueltas = medicion.parciales
                if (vueltas.size > (m.parciales?.size ?: 0)) {
                    entreno.accionesCardio.parciales(vueltas)
                    val van = vueltas.size * Pista.METROS_PARCIAL
                    // La última la dice el cruce, con el tiempo del test.
                    if (van < medicion.metros && m.voz && hayVoz) decir(Locucion.parcial(van, vueltas.last()), ahora)
                }
                val sinPuntos = !medicion.conSenal && ahora - arranque > Pista.MS_HUECO
                val callada = if (!medicion.senalAlEmpezar) Locucion.SIN_SENAL.takeIf { sinSenal != medicion.paso }
                else Locucion.SENAL_PERDIDA.takeIf { sinPuntos && !perdida && !donde.enPausa }
                if (!medicion.senalAlEmpezar) sinSenal = medicion.paso
                perdida = sinPuntos
                if (callada != null) {
                    entreno.registro.anotar("sin-senal", "paso" to medicion.paso, "metros" to medicion.recorrido)
                    if (m.voz && hayVoz) decir(callada, ahora)
                }
            }
            if (donde.paso != antes.paso || donde.enPausa != antes.enPausa) entreno.recorridos.bajar()
            antes = donde
            // Un corte que terminó la salida se puede deshacer: hasta entonces, la guía espera.
            if (donde.terminada && !puedeDeshacer(m.eventos, ahora)) break

            // Una pausa olvidada: la notificación queda con «Seguir», que vuelve a arrancar la guía.
            if (olvido(donde, m.eventos, ahora) == Olvido.PAUSA) {
                entreno.registro.anotar("pausa-olvidada")
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
                return
            }

            val paso = pasos[donde.paso]
            metronomo.marcar(paso.paso.cadencia?.takeIf { !donde.enPausa && !donde.terminada && !donde.extra && !paso.llegada && !enLlamada() })
            val falta = if (muda) "la voz" else if (m.gps && !conUbicacion && !donde.terminada) "el GPS" else null
            val clave = aviso.clave(m, donde, ahora, falta)
            // Terminada se redibuja durante la ventana de «Deshacer».
            if (clave != mostrado) {
                mostrado = clave
                getSystemService(NotificationManager::class.java).notify(AvisoCardio.ID, aviso.mientras(m, pasos, donde, ahora, falta).also { mostrada = it })
            }
            val proximo = Locucion.espera(pasos, m.eventos, donde, System.currentTimeMillis())
            // Que se perdió la señal no lo avisa nadie: en un paso por metros se mira cada tanto.
            val tope = if (medicion?.senalAlEmpezar == true && !donde.enPausa) Pista.MS_HUECO else SIN_NOVEDAD_MS
            withTimeoutOrNull(minOf(proximo ?: tope, tope)) { senal.receive() }
        }
        metronomo.marcar(null)
        midiendo = null
        ubicacion.apagar()
        entreno.recorridos.bajar()
        // Terminada y sin guardar: la notificación lleva a la pantalla final.
        ultima?.takeIf { entreno.datos.leerMarcha()?.eventos?.first() == it.eventos.first() }?.let(aviso::mostrarTerminada)
        // Que termine de hablar antes de irse.
        var espera = 0L
        while (pendientes.isNotEmpty() && espera < ESPERA_MS) {
            delay(CADA_MS)
            espera += CADA_MS
        }
        // Mientras se despedía pudo empezar otra salida, que encontró el servicio andando: la guía sigue con ella.
        val otra = entreno.datos.leerMarcha()
        if (otra != null && !posicion(plano(otra.guion, otra.lugar, otra.margen), otra.eventos, System.currentTimeMillis()).terminada) {
            aviso.retirarTerminada()
            return guiar()
        }
        stopSelf()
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
        ubicacion.apagar()
        entreno.recorridos.bajar()
        tts.shutdown()
        metronomo.callar()
        audio.removeOnModeChangedListener(alCambiarModo)
        audio.abandonAudioFocusRequest(foco)
        if (cerrojo.isHeld) cerrojo.release()
        super.onDestroy()
    }

    companion object {
        private const val GPS = "gps"
        private const val CADA_MS = 250L
        /** Aunque no toque nada, se vuelve a mirar: el reloj del teléfono puede haberse corregido. */
        private const val SIN_NOVEDAD_MS = 60_000L
        private const val ESPERA_MS = 15_000L
        private const val RECIEN_S = 3
        /** El cerrojo se suelta solo si algo queda colgado. */
        private const val TOPE_MS = 5 * 3_600_000L

        /** Arranca la guía si hay una salida sin terminar. Se puede llamar de más. */
        suspend fun siHaceFalta(ctx: Context) {
            val m = ctx.entreno.accionesCardio.cerrarOlvidada() ?: return
            val ahora = System.currentTimeMillis()
            val donde = posicion(plano(m.guion, m.lugar, m.margen), m.eventos, ahora)
            if (donde.terminada) return AvisoCardio(ctx).retirarEnPausa()
            // Una pausa olvidada no necesita la guía hasta «Seguir».
            if (olvido(donde, m.eventos, ahora) != null) return
            // Android no deja arrancarlo con la app fuera de la vista; se retoma al abrirla.
            runCatching { ctx.startForegroundService(Intent(ctx, GuiaVoz::class.java).putExtra(GPS, m.gps)) }
                .onFailure { ctx.entreno.registro.anotar("voz-sin-servicio", "error" to it.message) }
        }
    }
}
