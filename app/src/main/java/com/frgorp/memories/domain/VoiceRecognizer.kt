package com.frgorp.memories.domain

import com.frgorp.memories.model.VoiceInputState
import kotlinx.coroutines.flow.StateFlow

/**
 * Captures spoken user questions via Android SpeechRecognizer (with graceful fallback when unavailable).
 */
interface VoiceRecognizer {
    val state: StateFlow<VoiceInputState>

    val isAvailable: Boolean

    fun startListening(
        localeTag: String = "en-US",
        holdToSpeak: Boolean = false,
    )

    fun stopListening()

    fun cancel()

    fun release()
}
