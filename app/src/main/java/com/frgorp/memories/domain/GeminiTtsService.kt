package com.frgorp.memories.domain

import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.SynthesizedAudio
import com.frgorp.memories.model.VoiceProfile

/**
 * Result of optionally creating a custom prompted voice via Gemini 3.8 `/v1beta/voices`.
 */
data class DesignedVoiceResult(
    val voiceId: String,
    val expiresAtIso: String? = null,
)

/**
 * Synthesizes speech using the Gemini Developer API TTS endpoint while upholding
 * strict per-conversation voice consistency via the locked [VoiceProfile].
 */
interface GeminiTtsService {
    suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<SynthesizedAudio>

    /**
     * Synthesizes speech honoring [resolvedLanguage] (updating `speechConfig.languageCode` and
     * native vs. cross-language cadence) while preserving the locked [VoiceProfile.prebuiltVoiceName],
     * [VoiceProfile.voiceSeed], and [VoiceProfile.ttsModel].
     */
    suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): Result<SynthesizedAudio> = synthesizeSpeech(
        text = text,
        voiceProfile = voiceProfile,
        apiKey = apiKey,
    )

    /**
     * Optional Gemini 3.8 prompted voice design (`POST /v1beta/voices`).
     * Callers must treat failure as non-fatal and fall back cleanly to [VoiceProfile.prebuiltVoiceName].
     */
    suspend fun designPromptedVoice(
        creator: CreatorPersona,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<DesignedVoiceResult>

    fun buildStyleDirective(voiceProfile: VoiceProfile): String

    fun buildStyleDirective(
        voiceProfile: VoiceProfile,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): String = buildStyleDirective(voiceProfile)
}
