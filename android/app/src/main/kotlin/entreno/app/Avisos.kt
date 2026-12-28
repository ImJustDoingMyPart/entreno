package entreno.app

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.net.Uri
import android.os.PowerManager
import entreno.nucleo.Aviso
import entreno.nucleo.DescansoEnCurso
import entreno.nucleo.Formato
import entreno.nucleo.Sesiones

/**
 * El temporizador de descanso y las notificaciones (PLAN-nativo.md, "Temporizador de descanso"):
 *
 * 1. El fin del descanso ya está en la base cuando se llama a `actualizar`.
 * 2. `setAlarmClock()` para ese fin, con `USE_EXACT_ALARM` (en Android 12, `SCHEDULE_EXACT_ALARM`); `FinDescanso` suena (el triple pitido de la
 *    app) y vibra en el canal "Fin del descanso".
 * 3. La notificación de la sesión muestra la cuenta regresiva con el cronómetro del sistema.
 * 4. Pide promoción a Live Update con `ProgressStyle`: un tramo por ejercicio, en blanco y negro como la
 *    app, y el avance serie por serie. Antes de Android 16, la barra común (`Versiones.kt`).
 * 5. Lleva la próxima serie y el calentamiento que va antes; tocarla abre el play.
 * 6. Controla la sesión con hasta tres acciones (las que Android muestra), según el momento:
 *    - descansando: "+30 s", "Listo" y "Deshacer" si la serie se anotó desde acá;
 *    - con una serie por hacer: tres RPE ("@7", "@8", "@9"); tocar uno anota la serie con la carga y las
 *      reps sugeridas y ese RPE. Sin RPE (myo, drop, accesorios), "Hecha" y "Saltar". Corregir carga o
 *      reps es en la app (decisión del 2026-12-05);
 *    - en el calentamiento: "Calentada", que tilda la serie de calentamiento que sigue;
 *    - sin series pendientes: "Cerrar sesión".
 */
class Avisos(private val app: EntrenoApp) {
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val alarmas = app.getSystemService(AlarmManager::class.java)

    /** Lo último anotado desde la notificación, para mostrarlo con "Deshacer". */
    @Volatile var anotada: Pair<Sesiones.Paso, String>? = null
    /** Un error de "Anotar", para mostrarlo en la notificación hasta la próxima. */
    @Volatile var error: String? = null
    private var programado: Long? = null

    // Por nombre y no por número: el número de un recurso cambia entre compilaciones y el canal guarda el
    // sonido para siempre (así se perdió el pitido el 2026-12-05: "Resource does not exist").
    private val pitido: Uri = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${app.packageName}/raw/pitido")

    fun crearCanales() {
        // El sonido de un canal no se puede cambiar después de creado: cada cambio de sonido es un canal nuevo.
        for (viejo in listOf("fin-descanso", "fin-descanso-pitido")) nm.deleteNotificationChannel(viejo)
        nm.createNotificationChannel(NotificationChannel(CANAL_SESION, "Sesión en curso", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "La próxima serie y la cuenta regresiva del descanso."
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CANAL_FIN, "Fin del descanso", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Suena y vibra cuando termina el descanso."
            setSound(pitido, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 200, 100, 200)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    fun bloqueada() = app.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    fun pantallaEncendida() = app.getSystemService(PowerManager::class.java).isInteractive

    private fun abrirPlay(): PendingIntent = PendingIntent.getActivity(
        app, 0, Intent(app, Principal::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun alFin(fin: Long): PendingIntent = PendingIntent.getBroadcast(
        app, 1, Intent(app, FinDescanso::class.java).putExtra(EXTRA_FIN, fin),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun accion(nombre: String, p: Sesiones.Paso?, codigo: Int, mutable: Boolean = false): PendingIntent = PendingIntent.getBroadcast(
        app, codigo,
        Intent(app, DesdeNotificacion::class.java).setAction(nombre).putExtra(EXTRA_ITEM, p?.item ?: -1).putExtra(EXTRA_SERIE, p?.serie ?: -1),
        (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * Las acciones para la serie que toca: tres RPE, o "Hecha" y "Saltar" si no lleva RPE; en el
     * calentamiento, "Calentada". Sin reps sugeridas (series por tiempo) no hay cómo confirmar: solo "Saltar".
     */
    private suspend fun accionesSerie(texto: Aviso.Texto, calentando: Boolean): List<Notification.Action> {
        val p = texto.paso
        if (calentando) return listOf(boton("Calentada", accion(CALENTADA, p, 11)))
        // En una tanda con RPE en más de un ejercicio no hay un solo RPE que elegir: "Hecha" anota el sugerido de cada uno.
        if (texto.tanda.pasos.size > 1) {
            val vs = texto.tanda.pasos.map { valores(it) }
            val conRpe = texto.tanda.pasos.indices.filter { vs[it]?.rpe != null || vs[it]?.meta != null }
            val saltarTanda = boton("Saltar", accion(SALTAR, p, 6))
            if (vs.any { it?.reps == null }) return listOf(saltarTanda)
            val opciones = if (conRpe.size == 1) opciones(vs[conRpe[0]]!!) else emptyList()
            // Por fatiga no se anota sin RPE: si no hay un solo RPE que elegir, se anota en la app.
            if (opciones.isEmpty() && vs.any { it?.meta != null }) return listOf(saltarTanda)
            if (opciones.isEmpty()) return listOf(boton("Hecha", accion(HECHA, p, 8)), saltarTanda)
            return opciones.mapIndexed { i, rpe -> boton("@${Formato.kg(rpe)}", accionRpe(p, rpe, 8 + i)) }
        }
        val v = valores(p) ?: return listOf(boton("Saltar", accion(SALTAR, p, 6)))
        val saltar = boton("Saltar", accion(SALTAR, p, 6))
        if (v.reps == null) return listOf(saltar)
        val opciones = opciones(v)
        if (opciones.isEmpty()) return listOf(boton("Hecha", accion(HECHA, p, 8)), saltar)
        return opciones.mapIndexed { i, rpe -> boton("@${Formato.kg(rpe)}", accionRpe(p, rpe, 8 + i)) }
    }

    private fun opciones(v: entreno.nucleo.Entradas.Valores) =
        v.meta?.let { entreno.nucleo.Entradas.opcionesFatiga(it) } ?: entreno.nucleo.Entradas.opcionesRpe(v.rpe)

    private fun accionRpe(p: Sesiones.Paso, rpe: Double, codigo: Int): PendingIntent = PendingIntent.getBroadcast(
        app, codigo,
        Intent(app, DesdeNotificacion::class.java).setAction(HECHA).putExtra(EXTRA_ITEM, p.item).putExtra(EXTRA_SERIE, p.serie).putExtra(EXTRA_RPE, rpe),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Lo que se anota al confirmar desde la notificación: lo mismo que propone el play. */
    suspend fun valores(p: Sesiones.Paso): entreno.nucleo.Entradas.Valores? {
        val d = app.datos
        val s = d.sesionAbierta() ?: return null
        val item = s.items.getOrNull(p.item) ?: return null
        if (p.serie !in item.series.indices) return null
        val ejercicios = d.todosLosEjercicios()
        val ej = ejercicios[item.ejercicioId] ?: return null
        return entreno.nucleo.Entradas.iniciales(s, p, ej, d.todasLasSesiones(), d.leerAjustes(), ejercicios)
    }

    /** "Tocá el RPE para anotar 18 kg × 8": lo que va a quedar guardado, a la vista antes de tocar. */
    private suspend fun queSeAnota(texto: Aviso.Texto, corporal: Boolean): String? {
        val s = app.datos.sesionAbierta() ?: return null
        val vs = texto.tanda.pasos.map { valores(it) ?: return null }
        val hecha = vs.mapIndexed { i, v -> hecha(v.peso, v.reps ?: return null, null, corporal, Sesiones.serie(s, texto.tanda.pasos[i]).sostenida) }.joinToString(" → ")
        return if (vs.count { it.rpe != null || it.meta != null } != 1) "Hecha anota $hecha" else "Tocá el RPE para anotar $hecha"
    }

    /** Reprograma la alarma y redibuja la notificación a partir de la base. Se puede llamar de más. */
    suspend fun actualizar() {
        val d = app.datos
        val s = d.sesionAbierta()
        val ajustes = d.leerAjustes()
        val descanso = d.leerDescanso()
        val ahora = System.currentTimeMillis()
        val corriendo = s != null && descanso != null && descanso.fin > ahora

        if (corriendo && descanso != null) programar(descanso)
        else cancelar(ahora, if (s == null) "sin sesión" else if (descanso == null) "sin descanso" else "vencido")

        if (s == null || !ajustes.aviso) {
            nm.cancel(ID_SESION)
            nm.cancel(ID_FIN)
            return
        }

        val ejercicios = d.todosLosEjercicios()
        val texto = Aviso.pendiente(s, ejercicios, ajustes, app.estado.calentadas.toMap())
        val pasos = Sesiones.orden(s)
        val resueltas = { x: entreno.nucleo.SerieRegistro -> x.hecho != null || x.saltada == true }
        val hechas = pasos.count { resueltas(Sesiones.serie(s, it)) }

        val titulo = texto?.titulo ?: "${s.nombre}: sin series pendientes"
        val calentando = texto?.calentamiento == true
        val corporal = texto?.let { ejercicios[s.items[it.paso.item].ejercicioId]?.corporal } ?: false
        val instruccion = if (texto != null && !calentando && !corriendo) queSeAnota(texto, corporal) else null
        // Android 16 muestra dos renglones de cuerpo. El error va primero, para que se vea plegada; lo anotado va en el
        // segundo y, si ese ya está ocupado, en el renglón chico, en lugar del motivo del descanso.
        val fallo = error?.let { "No se anotó: $it" }
        val anotado = anotada?.takeIf { corriendo && fallo == null }?.let { "Anotado: ${it.second}" }
        val base = texto?.cuerpo ?: "Tocá para cerrar la sesión."
        val anotadoArriba = anotado?.takeIf { '\n' in base }
        val cuerpo = listOfNotNull(fallo, base, anotado.takeIf { anotadoArriba == null }, instruccion.takeIf { fallo == null }).joinToString("\n")
        val b = Notification.Builder(app, CANAL_SESION)
            .setSmallIcon(R.drawable.icono)
            .setContentTitle(titulo)
            // Un tramo por ejercicio, en el orden de la sesión; el avance cuenta las series resueltas (hechas o saltadas).
            .conAvance(cuerpo, s.items.map { maxOf(1, it.series.size) }, s.items.sumOf { it.series.count(resueltas) })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_WORKOUT)
            .setColor(ACENTO)
            .setContentIntent(abrirPlay())

        if (corriendo && descanso != null) {
            b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(descanso.fin).setShowWhen(true)
            b.setSubText("${anotadoArriba ?: descanso.motivo} · $hechas/${pasos.size}")
        } else {
            b.setShowWhen(false).setSubText("${s.nombre} · $hechas/${pasos.size} series").conTextoCorto("$hechas/${pasos.size}")
        }
        val deshacer = anotada?.let { (p, _) -> boton("Deshacer", accion(DESHACER, p, 3)) }
        val acciones = when {
            corriendo -> listOfNotNull(boton("+30 s", accion(MAS30, null, 4)), boton("Listo", accion(LISTO, null, 5)), deshacer)
            texto != null -> accionesSerie(texto, calentando)
            else -> listOf(boton("Cerrar sesión", accion(CERRAR, null, 7)))
        }
        acciones.forEach(b::addAction)
        nm.notify(ID_SESION, b.build())
    }

    private fun boton(texto: String, intento: PendingIntent) = Notification.Action.Builder(null, texto, intento).build()

    private fun programar(descanso: DescansoEnCurso) {
        // Con USE_EXACT_ALARM (Android 13) siempre se puede; en Android 12 es un permiso que se puede apagar.
        if (!alarmas.canScheduleExactAlarms()) {
            app.registro.anotar("sin-alarma", "fin" to descanso.fin)
            return
        }
        alarmas.setAlarmClock(AlarmManager.AlarmClockInfo(descanso.fin, abrirPlay()), alFin(descanso.fin))
        if (programado != descanso.fin) {
            programado?.let { app.registro.anotar("cancelado", "fin" to it, "motivo" to "reemplazado") }
            programado = descanso.fin
            app.registro.anotar("programado", "fin" to descanso.fin, "total" to descanso.total)
        }
    }

    /** Cancela la alarma; si había una pendiente sin vencer, deja en el registro cuánto faltaba y por qué. */
    private fun cancelar(ahora: Long, motivo: String) {
        alarmas.cancel(alFin(0))
        val fin = programado ?: return
        programado = null
        // "Listo" o el cierre de la sesión terminan el descanso a propósito: no es un aviso perdido.
        if (ahora < fin) app.registro.anotar("cancelado", "fin" to fin, "faltaban" to (fin - ahora), "motivo" to motivo)
    }

    /** Lo que suena al terminar el descanso: notificación aparte, de prioridad alta, con "Anotar". */
    suspend fun sonar() {
        val d = app.datos
        val s = d.sesionAbierta() ?: return
        val texto = Aviso.pendiente(s, d.todosLosEjercicios(), d.leerAjustes(), app.estado.calentadas.toMap())
        val sigue = texto?.let { "${it.titulo}\n${it.cuerpo}" } ?: "Sin series pendientes"
        val b = Notification.Builder(app, CANAL_FIN)
            .setSmallIcon(R.drawable.icono)
            .setContentTitle("Fin del descanso")
            .setContentText(sigue.replace("\n", " · "))
            .setStyle(Notification.BigTextStyle().bigText(sigue))
            .setCategory(Notification.CATEGORY_ALARM)
            .setColor(ACENTO)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(abrirPlay())
            .setAutoCancel(true)
            .setTimeoutAfter(120_000)
        texto?.let { accionesSerie(it, it.calentamiento).forEach(b::addAction) }
        nm.notify(ID_FIN, b.build())
    }

    fun retirarFin() = nm.cancel(ID_FIN)

    fun hecha(peso: Double?, reps: Int, rpe: Double?, corporal: Boolean, segundos: Boolean) =
        Formato.hecha(entreno.nucleo.SerieHecha(peso, reps, rpe, 0), corporal, segundos)

    companion object {
        const val CANAL_SESION = "sesion"
        const val CANAL_FIN = "fin-descanso-raw-pitido"
        const val ID_SESION = 1
        const val ID_FIN = 2
        const val EXTRA_FIN = "fin"
        const val EXTRA_ITEM = "item"
        const val EXTRA_SERIE = "serie"
        const val EXTRA_RPE = "rpe"
        const val HECHA = "entreno.HECHA"
        const val CALENTADA = "entreno.CALENTADA"
        const val DESHACER = "entreno.DESHACER"
        const val MAS30 = "entreno.MAS30"
        const val LISTO = "entreno.LISTO"
        const val SALTAR = "entreno.SALTAR"
        const val CERRAR = "entreno.CERRAR"

        /** El círculo del ícono: `apagado` del oscuro de la app, para que la mancuerna blanca se vea. */
        private const val ACENTO = 0xFF232323.toInt()
    }
}
