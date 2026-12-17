package com.labteto.dshmobile.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** On-device text-to-speech, supplied by the platform that has one. */
interface SpeechSpeaker {
    fun speak(text: String)
    fun stop()
}

/** Null on a platform or screen without a speech engine; the read-aloud action is then absent. */
val LocalSpeechSpeaker = staticCompositionLocalOf<SpeechSpeaker?> { null }
