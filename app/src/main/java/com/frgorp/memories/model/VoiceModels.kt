package com.frgorp.memories.model

import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
enum class VoiceGender(val apiValue: String) {
    MALE("male"),
    FEMALE("female"),
}

/**
 * Controls how accents are applied when synthesizing an author's or director's voice.
 */
@Serializable
enum class AccentPolicy(
    val displayName: String,
    val description: String,
) {
    HISTORICAL_AUTHENTIC(
        displayName = "Historically Grounded",
        description = "Apply a natural, dignified accent suited to the creator's origin and era when reasonable.",
    ),
    SUBTLE_HINT(
        displayName = "Subtle Hint",
        description = "Keep clear standard pronunciation with only a gentle cadence and regional coloring.",
    ),
    NEUTRAL(
        displayName = "Neutral",
        description = "Clear standard pronunciation without accent coloring.",
    ),
}

/**
 * Fine-grained control over accent strength when [AccentPolicy] is not [AccentPolicy.NEUTRAL].
 */
@Serializable
enum class AccentIntensity(val displayName: String) {
    OFF("Off"),
    SUBTLE("Subtle"),
    MODERATE("Moderate"),
    EXPRESSIVE("Expressive"),
}

@Serializable
data class PrebuiltVoice(
    val name: String,
    val gender: VoiceGender,
    val timbre: String,
)

/**
 * Verified Gemini Developer API models and constants (late-2026 active catalog).
 */
object GeminiModels {
    const val API_BASE_URL: String = "https://generativelanguage.googleapis.com/v1beta"

    const val DEFAULT_CHAT_MODEL: String = "gemini-3.5-flash-lite"
    const val HIGH_REASONING_CHAT_MODEL: String = "gemini-3.6-flash"
    const val ADVANCED_CHAT_MODEL: String = "gemini-3.8-flash"

    const val DEFAULT_TTS_MODEL: String = "gemini-3.8-flash-lite-tts"
    const val STUDIO_TTS_MODEL: String = "gemini-3.8-flash-tts"

    const val DEFAULT_PCM_SAMPLE_RATE_HZ: Int = 24_000

    val CHAT_MODEL_OPTIONS: List<String> = listOf(
        DEFAULT_CHAT_MODEL,
        HIGH_REASONING_CHAT_MODEL,
        ADVANCED_CHAT_MODEL,
    )

    val TTS_MODEL_OPTIONS: List<String> = listOf(
        DEFAULT_TTS_MODEL,
        STUDIO_TTS_MODEL,
    )

    fun isGemini38Tts(model: String): Boolean =
        model.trim().startsWith("gemini-3.8-", ignoreCase = true)
}

/**
 * Complete catalog of the 30 verified Gemini TTS prebuilt studio voices (16 male, 14 female).
 */
object GeminiVoiceCatalog {
    val maleVoices: List<PrebuiltVoice> = listOf(
        PrebuiltVoice("Puck", VoiceGender.MALE, "Upbeat"),
        PrebuiltVoice("Charon", VoiceGender.MALE, "Informative"),
        PrebuiltVoice("Fenrir", VoiceGender.MALE, "Excitable"),
        PrebuiltVoice("Orus", VoiceGender.MALE, "Firm"),
        PrebuiltVoice("Enceladus", VoiceGender.MALE, "Breathy"),
        PrebuiltVoice("Iapetus", VoiceGender.MALE, "Clear"),
        PrebuiltVoice("Umbriel", VoiceGender.MALE, "Easy-going"),
        PrebuiltVoice("Algieba", VoiceGender.MALE, "Smooth"),
        PrebuiltVoice("Algenib", VoiceGender.MALE, "Gravelly"),
        PrebuiltVoice("Rasalgethi", VoiceGender.MALE, "Informative"),
        PrebuiltVoice("Alnilam", VoiceGender.MALE, "Firm"),
        PrebuiltVoice("Schedar", VoiceGender.MALE, "Even"),
        PrebuiltVoice("Achird", VoiceGender.MALE, "Friendly"),
        PrebuiltVoice("Zubenelgenubi", VoiceGender.MALE, "Casual"),
        PrebuiltVoice("Sadachbia", VoiceGender.MALE, "Lively"),
        PrebuiltVoice("Sadaltager", VoiceGender.MALE, "Knowledgeable"),
    )

    val femaleVoices: List<PrebuiltVoice> = listOf(
        PrebuiltVoice("Zephyr", VoiceGender.FEMALE, "Bright"),
        PrebuiltVoice("Kore", VoiceGender.FEMALE, "Firm"),
        PrebuiltVoice("Leda", VoiceGender.FEMALE, "Youthful"),
        PrebuiltVoice("Aoede", VoiceGender.FEMALE, "Breezy"),
        PrebuiltVoice("Callirrhoe", VoiceGender.FEMALE, "Easy-going"),
        PrebuiltVoice("Autonoe", VoiceGender.FEMALE, "Bright"),
        PrebuiltVoice("Despina", VoiceGender.FEMALE, "Smooth"),
        PrebuiltVoice("Erinome", VoiceGender.FEMALE, "Clear"),
        PrebuiltVoice("Laomedeia", VoiceGender.FEMALE, "Upbeat"),
        PrebuiltVoice("Achernar", VoiceGender.FEMALE, "Soft"),
        PrebuiltVoice("Gacrux", VoiceGender.FEMALE, "Mature"),
        PrebuiltVoice("Pulcherrima", VoiceGender.FEMALE, "Forward"),
        PrebuiltVoice("Vindemiatrix", VoiceGender.FEMALE, "Gentle"),
        PrebuiltVoice("Sulafat", VoiceGender.FEMALE, "Warm"),
    )

    val allVoices: List<PrebuiltVoice> = maleVoices + femaleVoices

    private val byNameMap: Map<String, PrebuiltVoice> =
        allVoices.associateBy { it.name.lowercase() }

    fun byName(name: String): PrebuiltVoice? = byNameMap[name.trim().lowercase()]

    fun isValidPrebuiltVoice(name: String): Boolean = byName(name) != null

    fun defaultForGender(gender: VoiceGender): PrebuiltVoice = when (gender) {
        VoiceGender.MALE -> PrebuiltVoice("Charon", VoiceGender.MALE, "Informative")
        VoiceGender.FEMALE -> PrebuiltVoice("Gacrux", VoiceGender.FEMALE, "Mature")
    }
}

/**
 * Immutable per-conversation voice specification locked onto [Conversation.lockedVoiceProfile]
 * at creation time to guarantee strict acoustic, accent, and timbre consistency across every turn.
 */
@Serializable
data class VoiceProfile(
    val prebuiltVoiceName: String,
    val designedVoiceId: String? = null,
    val designedVoiceExpiresAtIso: String? = null,
    val voiceGender: VoiceGender = VoiceGender.MALE,
    val languageCode: String = "en-US",
    val voiceSeed: Int,
    val accentLabel: String,
    val accentDirective: String,
    val accentPolicy: AccentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
    val accentIntensity: AccentIntensity = AccentIntensity.MODERATE,
    val ttsModel: String = GeminiModels.DEFAULT_TTS_MODEL,
    val speakingRateNote: String = "measured, thoughtful, unhurried",
) {
    /**
     * Resolves the voice identifier to pass in `speechConfig.voiceConfig.prebuiltVoiceConfig.voiceName`.
     * Uses [designedVoiceId] only for Gemini 3.8 TTS models when non-expired; otherwise falls back
     * strictly to the locked [prebuiltVoiceName].
     */
    fun effectiveVoiceName(nowEpochMs: Long = System.currentTimeMillis()): String {
        val customId = designedVoiceId?.trim().orEmpty()
        if (customId.isNotEmpty() && GeminiModels.isGemini38Tts(ttsModel) && !isDesignedVoiceExpired(nowEpochMs)) {
            return customId
        }
        return prebuiltVoiceName
    }

    fun isDesignedVoiceExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val expiry = designedVoiceExpiresAtIso?.trim().orEmpty()
        if (expiry.isEmpty()) return false
        return runCatching {
            Instant.parse(expiry).toEpochMilli() <= nowEpochMs
        }.getOrDefault(true)
    }

    /**
     * Deterministic signature recorded on synthesized [ChatMessage] turns for auditing
     * full locked voice + accent directive consistency across every turn.
     */
    fun signature(nowEpochMs: Long = System.currentTimeMillis()): String =
        "voice=${effectiveVoiceName(nowEpochMs)}|base=$prebuiltVoiceName|seed=$voiceSeed|model=$ttsModel|lang=$languageCode|accent=${accentPolicy.name}:${accentIntensity.name}|dir=${deterministicSeedFrom(accentDirective)}"

    companion object {
        /**
         * Derives a stable, deterministic positive 31-bit integer seed (`1..Int.MAX_VALUE`)
         * from a conversation/creator key using 64-bit FNV-1a hashing.
         */
        fun deterministicSeedFrom(key: String): Int {
            var hash = -3750763034362895579L // 0xcbf29ce484222325
            val prime = 1099511628211L       // 0x100000001b3
            for (ch in key) {
                hash = hash xor ch.code.toLong()
                hash *= prime
            }
            val positive31Bit = ((hash xor (hash ushr 32)).toInt()) and 0x7FFFFFFF
            return if (positive31Bit == 0) 1 else positive31Bit
        }
    }
}
