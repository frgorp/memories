package com.frgorp.memories.domain

import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SynthesizedAudio
import kotlinx.coroutines.flow.StateFlow

/**
 * Plays synthesized Gemini TTS audio (WAV or 24kHz 16-bit LE mono PCM) and exposes playback state.
 */
interface AudioPlayer {
    val state: StateFlow<SpeechAudioState>

    suspend fun play(messageId: String, audio: SynthesizedAudio): Result<Unit>

    suspend fun playFile(messageId: String, filePath: String, voiceName: String): Result<Unit>

    fun pause()

    fun resume()

    fun stop()

    fun release()
}
