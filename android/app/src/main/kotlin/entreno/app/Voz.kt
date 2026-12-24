package entreno.app

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * Pone la voz en español, la misma para la guía y para «Escuchar»: la que tenga elegida el teléfono si anda
 * sin red; si no, otra instalada que ande sin red, primero de Argentina. Devuelve la que quedó.
 */
fun TextToSpeech.enEspanol(app: EntrenoApp): Voice? {
    if (setLanguage(Locale.forLanguageTag("es-AR")) < TextToSpeech.LANG_AVAILABLE) setLanguage(Locale.forLanguageTag("es"))
    if (voice?.sirveSinRed() != true) {
        runCatching { voices }.getOrNull().orEmpty().filter { it.sirveSinRed() }
            .minWithOrNull(compareBy({ it.locale.country != "AR" }, { -it.quality }, { it.name }))
            ?.let { voice = it }
    }
    val elegida = voice
    app.vozActual.value = elegida?.let { "Voz ${it.name}" + if (it.isNetworkConnectionRequired) ", que necesita internet." else ", sin internet." }
        ?: "No hay una voz en español."
    app.faltaVoz = elegida?.sirveSinRed() != true
    return elegida
}

private fun Voice.sirveSinRed() =
    locale.language == "es" && !isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()
