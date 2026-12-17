package com.labteto.dshmobile.ui.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.labteto.dshmobile.ui.components.SpeechSpeaker
import java.util.Locale

/** Reads assistant messages with the phone's own text-to-speech engine. */
internal class AndroidSpeechSpeaker(
    context: Context,
    private val locale: Locale,
) : SpeechSpeaker {
    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = null
    private var ready = false
    private var released = false
    private var pending: String? = null

    override fun speak(text: String) {
        if (text.isBlank() || released) return
        ensureEngine()
        if (ready) speakNow(text) else pending = text
    }

    override fun stop() {
        pending = null
        engine?.stop()
    }

    private fun ensureEngine() {
        if (engine != null || released) return
        engine = TextToSpeech(appContext) { status ->
            if (released) return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = locale
                ready = true
                pending?.let { queued ->
                    pending = null
                    speakNow(queued)
                }
            }
        }
    }

    private fun speakNow(text: String) {
        engine?.stop()
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dsh-message")
    }

    fun shutdown() {
        released = true
        pending = null
        ready = false
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}

@Composable
internal fun rememberAndroidSpeechSpeaker(): SpeechSpeaker {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val tag = configuration.locales[0].toLanguageTag()
    val speaker = remember(context, tag) {
        AndroidSpeechSpeaker(context, Locale.forLanguageTag(tag))
    }
    DisposableEffect(speaker) {
        onDispose { speaker.shutdown() }
    }
    return speaker
}
