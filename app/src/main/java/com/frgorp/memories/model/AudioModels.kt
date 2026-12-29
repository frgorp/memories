package com.frgorp.memories.model

/**
 * Real-time playback and synthesis state for spoken creator replies.
 */
sealed interface SpeechAudioState {
    data object Idle : SpeechAudioState

    data class Synthesizing(
        val messageId: String,
        val voiceName: String,
    ) : SpeechAudioState

    data class Playing(
        val messageId: String,
        val voiceName: String,
        val progressFraction: Float = 0f,
        val durationMs: Long = 0L,
    ) : SpeechAudioState

    data class Paused(
        val messageId: String,
        val voiceName: String,
        val progressFraction: Float = 0f,
        val durationMs: Long = 0L,
    ) : SpeechAudioState

    data class Error(
        val messageId: String?,
        val message: String,
        val isRetryable: Boolean = true,
    ) : SpeechAudioState
}

/**
 * Decoded audio payload returned by [com.frgorp.memories.domain.GeminiTtsService].
 */
data class SynthesizedAudio(
    val audioBytes: ByteArray,
    val mimeType: String,
    val sampleRateHz: Int = GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ,
    val voiceNameUsed: String,
    val ttsModelUsed: String,
    val voiceSeedUsed: Int,
    val isWavEncoded: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SynthesizedAudio) return false
        return audioBytes.contentEquals(other.audioBytes) &&
            mimeType == other.mimeType &&
            sampleRateHz == other.sampleRateHz &&
            voiceNameUsed == other.voiceNameUsed &&
            ttsModelUsed == other.ttsModelUsed &&
            voiceSeedUsed == other.voiceSeedUsed &&
            isWavEncoded == other.isWavEncoded
    }

    override fun hashCode(): Int {
        var result = audioBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + voiceNameUsed.hashCode()
        result = 31 * result + ttsModelUsed.hashCode()
        result = 31 * result + voiceSeedUsed
        result = 31 * result + isWavEncoded.hashCode()
        return result
    }
}

/**
 * Real-time microphone speech recognition state for voice chat input.
 */
sealed interface VoiceInputState {
    data object Idle : VoiceInputState
    data object Listening : VoiceInputState
    data class PartialResult(val text: String) : VoiceInputState
    data class FinalResult(val text: String) : VoiceInputState
    data class Error(val message: String, val errorCode: Int = -1) : VoiceInputState
}
