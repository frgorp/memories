package com.frgorp.memories.data.gemini

import com.frgorp.memories.data.audio.PcmWavCodec
import com.frgorp.memories.domain.DesignedVoiceResult
import com.frgorp.memories.domain.GeminiTtsService
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SynthesizedAudio
import com.frgorp.memories.model.VoiceProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient

/**
 * Gemini Developer API TTS implementation (`v1beta/models/{ttsModel}:generateContent`
 * and optional `v1beta/voices` prompted voice design) upholding strict per-conversation
 * voice consistency via the locked [VoiceProfile].
 */
class GeminiTtsServiceImpl(
    internal val httpClient: OkHttpClient = GeminiHttpSupport.createDefaultClient(
        readTimeoutMs = 30_000L,
        callTimeoutMs = 35_000L,
    ),
    private val baseUrl: String = GeminiModels.API_BASE_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxRetries: Int = 1,
    private val initialRetryDelayMs: Long = GeminiHttpSupport.DEFAULT_INITIAL_RETRY_DELAY_MS,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val logger: GeminiLogger = GeminiLogger.Default,
) : GeminiTtsService {

    /**
     * Deterministically constructs the TTS acting/accent directive strictly from [voiceProfile].
     * Suppresses all regional accent coloring when [AccentPolicy.NEUTRAL] or [AccentIntensity.OFF].
     */
    override fun buildStyleDirective(voiceProfile: VoiceProfile): String =
        buildStyleDirective(voiceProfile = voiceProfile, resolvedLanguage = null)

    /**
     * Deterministically constructs the TTS acting/accent directive honoring [resolvedLanguage]:
     * - Suppresses regional accent coloring when [AccentPolicy.NEUTRAL] or [AccentIntensity.OFF].
     * - In [ResponseLanguageMode.NATIVE_WORK_LANGUAGE] for non-English works, uses natural dignified
     *   native cadence matching the creator's timbre and pacing instead of a foreign-accent-in-English directive.
     * - In cross-language [ResponseLanguageMode.EXPLANATION_LANGUAGE], preserves dignified historically
     *   grounded accent coloring (honoring [AccentPolicy] and [AccentIntensity]).
     */
    override fun buildStyleDirective(
        voiceProfile: VoiceProfile,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): String {
        val rateNote = voiceProfile.speakingRateNote.trim().ifEmpty { "measured, thoughtful, unhurried" }
        val effectiveLanguageCode = resolveEffectiveLanguageCode(voiceProfile, resolvedLanguage)
        val isTargetEnglish = LanguageCatalog.samePrimaryLanguage(effectiveLanguageCode, "en")

        if (isAccentSuppressed(voiceProfile)) {
            val langLabel = if (resolvedLanguage == null || isTargetEnglish) {
                "English"
            } else {
                resolvedLanguage.targetLanguageName
            }
            return "Speak in clear, neutral standard $langLabel ($effectiveLanguageCode) with no regional accent coloring and no dialect inflection. Keep delivery $rateNote and consistent."
        }

        if (resolvedLanguage != null) {
            if (resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE && !isTargetEnglish) {
                return if (resolvedLanguage.isClassicalFallback) {
                    "Speak naturally and fluently in ${resolvedLanguage.targetLanguageName} ($effectiveLanguageCode) with a dignified, scholarly native cadence and clear pronunciation of classical ${resolvedLanguage.workNativeLanguageName} terms—never caricature. Maintain identical voice timbre and $rateNote pacing throughout."
                } else {
                    "Speak naturally and fluently in ${resolvedLanguage.targetLanguageName} ($effectiveLanguageCode) with a dignified, authentic native cadence and clear literary diction—never caricature. Maintain identical voice timbre and $rateNote pacing throughout."
                }
            }

            if (resolvedLanguage.mode == ResponseLanguageMode.EXPLANATION_LANGUAGE && !isTargetEnglish) {
                if (!resolvedLanguage.isCrossLanguage) {
                    return "Speak naturally and fluently in ${resolvedLanguage.targetLanguageName} ($effectiveLanguageCode) with a dignified, authentic native cadence and clear diction—never caricature. Maintain identical voice timbre and $rateNote pacing throughout."
                }
                val crossStrength = when {
                    voiceProfile.accentPolicy == AccentPolicy.SUBTLE_HINT ||
                        voiceProfile.accentIntensity == AccentIntensity.SUBTLE ->
                        "with a very subtle, dignified cadence reflecting the speaker's ${resolvedLanguage.workNativeLanguageName} literary voice, prioritizing effortless intelligibility"

                    voiceProfile.accentIntensity == AccentIntensity.EXPRESSIVE ->
                        "with a dignified, authentic cadence reflecting the speaker's ${resolvedLanguage.workNativeLanguageName} literary voice while remaining natural and completely intelligible"

                    else ->
                        "with a subtle, dignified, natural cadence reflecting the speaker's ${resolvedLanguage.workNativeLanguageName} literary voice, prioritizing clarity"
                }
                return "Speak in clear, fluent ${resolvedLanguage.targetLanguageName} ($effectiveLanguageCode) $crossStrength—never caricature. Maintain identical voice timbre and $rateNote pacing throughout."
            }
        }

        val base = voiceProfile.accentDirective.trim().ifEmpty {
            val label = voiceProfile.accentLabel.trim().ifEmpty { "dignified, historically grounded cadence" }
            "Speak in clear English with a dignified, natural $label."
        }

        val intensityClause = when {
            voiceProfile.accentPolicy == AccentPolicy.SUBTLE_HINT ||
                voiceProfile.accentIntensity == AccentIntensity.SUBTLE ->
                "Keep regional accent coloring very subtle and effortlessly intelligible, prioritizing clarity and dignity."

            voiceProfile.accentIntensity == AccentIntensity.EXPRESSIVE ->
                "Let the authentic historically and culturally grounded cadence come through clearly while remaining dignified, natural, and completely intelligible—never caricature."

            else ->
                "Keep the historically and culturally grounded accent natural, dignified, and completely clear—never exaggerated."
        }

        val consistencyClause = "Maintain identical timbre and $rateNote pacing throughout."

        val parts = mutableListOf(ensureSentenceEnd(base))
        if (!base.contains("intelligib", ignoreCase = true) && !base.contains("caricature", ignoreCase = true)) {
            parts += intensityClause
        }
        if (!base.contains(rateNote, ignoreCase = true)) {
            parts += consistencyClause
        }
        return parts.joinToString(" ")
    }

    override suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<SynthesizedAudio> = synthesizeSpeech(
        text = text,
        voiceProfile = voiceProfile,
        apiKey = apiKey,
        resolvedLanguage = null,
    )

    override suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): Result<SynthesizedAudio> {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return Result.failure(MemoriesException.MissingApiKey())
        }

        val sanitizedText = SpeechTextSanitizer.sanitizeForSpeech(text)
        if (sanitizedText.isEmpty()) {
            return Result.failure(
                MemoriesException.AudioSynthesisError(
                    message = "Cannot synthesize empty speech text.",
                    isRetryable = false,
                ),
            )
        }

        val requestedModel = voiceProfile.ttsModel.trim().ifEmpty { GeminiModels.DEFAULT_TTS_MODEL }
        val effectiveLanguageCode = resolveEffectiveLanguageCode(voiceProfile, resolvedLanguage)
        val styleDirective = buildStyleDirective(voiceProfile, resolvedLanguage)
        val nowMs = clockEpochMs()

        val initialVoiceName = resolveVoiceNameForModel(
            voiceProfile = voiceProfile,
            model = requestedModel,
            nowEpochMs = nowMs,
            effectiveLanguageCode = effectiveLanguageCode,
        )

        var activeModel = requestedModel
        var activeVoiceName = initialVoiceName
        var fellBackToPrebuilt = false

        val firstAttempt = performSingleTtsRequest(
            model = activeModel,
            voiceName = activeVoiceName,
            spokenText = sanitizedText,
            styleDirective = styleDirective,
            voiceProfile = voiceProfile,
            effectiveLanguageCode = effectiveLanguageCode,
            apiKey = trimmedKey,
        )

        val finalAttempt = firstAttempt.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                // 1. If a designed voice ID failed with HTTP 400 or 404 (not model-not-found / invalid key),
                // automatically retry once with the locked base prebuilt voice on the same model.
                val apiError = err as? MemoriesException.ApiError
                val is38Model = GeminiModels.isGemini38Tts(activeModel)
                val usedDesignedVoice = is38Model &&
                    activeVoiceName != voiceProfile.prebuiltVoiceName
                val shouldFallbackToPrebuilt = usedDesignedVoice &&
                    apiError != null &&
                    (apiError.statusCode == 400 || apiError.statusCode == 404) &&
                    !isModelNotFoundError(apiError)

                // 1b. If a legacy non-3.8 TTS model rejects speechConfig.languageCode with HTTP 400,
                // retry once without languageCode while keeping the explicit style directive.
                val shouldRetryLegacyWithoutLanguageCode = !is38Model &&
                    apiError != null &&
                    apiError.statusCode == 400 &&
                    effectiveLanguageCode.isNotBlank()

                var intermediateResult: Result<SynthesizedAudio> = Result.failure(err)
                if (shouldFallbackToPrebuilt) {
                    fellBackToPrebuilt = true
                    activeVoiceName = voiceProfile.prebuiltVoiceName
                    logger.log(
                        GeminiLogger.Level.WARN,
                        TAG,
                        "Designed voice rejected (${apiError?.statusCode}); retrying with locked prebuilt voice ${voiceProfile.prebuiltVoiceName}",
                    )
                    intermediateResult = performSingleTtsRequest(
                        model = activeModel,
                        voiceName = activeVoiceName,
                        spokenText = sanitizedText,
                        styleDirective = styleDirective,
                        voiceProfile = voiceProfile,
                        effectiveLanguageCode = effectiveLanguageCode,
                        apiKey = trimmedKey,
                    )
                } else if (shouldRetryLegacyWithoutLanguageCode) {
                    logger.log(
                        GeminiLogger.Level.WARN,
                        TAG,
                        "Legacy TTS model $activeModel returned HTTP 400; retrying once without speechConfig.languageCode",
                    )
                    intermediateResult = performSingleTtsRequest(
                        model = activeModel,
                        voiceName = activeVoiceName,
                        spokenText = sanitizedText,
                        styleDirective = styleDirective,
                        voiceProfile = voiceProfile,
                        effectiveLanguageCode = effectiveLanguageCode,
                        apiKey = trimmedKey,
                        includeLegacyLanguageCode = false,
                    )
                }

                // 2. If default gemini-3.8-flash-lite-tts failed with 404, 429 (RateLimited), or 5xx,
                // failover once to gemini-3.8-flash-tts keeping the exact same locked voice & seed.
                intermediateResult.fold(
                    onSuccess = { Result.success(it) },
                    onFailure = { secondErr ->
                        val secondApiErr = secondErr as? MemoriesException.ApiError
                        val canFailoverModel = requestedModel.equals(
                            GeminiModels.DEFAULT_TTS_MODEL,
                            ignoreCase = true,
                        ) && (
                            secondErr is MemoriesException.RateLimited ||
                                (secondApiErr != null && (secondApiErr.statusCode == 404 || secondApiErr.statusCode in 500..599))
                            )

                        if (canFailoverModel) {
                            activeModel = GeminiModels.STUDIO_TTS_MODEL
                            if (fellBackToPrebuilt) {
                                activeVoiceName = voiceProfile.prebuiltVoiceName
                            }
                            logger.log(
                                GeminiLogger.Level.WARN,
                                TAG,
                                "Failing over TTS from $requestedModel to $activeModel with locked voice=$activeVoiceName seed=${voiceProfile.voiceSeed} lang=$effectiveLanguageCode",
                            )
                            performSingleTtsRequest(
                                model = activeModel,
                                voiceName = activeVoiceName,
                                spokenText = sanitizedText,
                                styleDirective = styleDirective,
                                voiceProfile = voiceProfile,
                                effectiveLanguageCode = effectiveLanguageCode,
                                apiKey = trimmedKey,
                            )
                        } else {
                            Result.failure(secondErr)
                        }
                    },
                )
            },
        )

        return finalAttempt
    }

    override suspend fun designPromptedVoice(
        creator: CreatorPersona,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<DesignedVoiceResult> {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return Result.failure(MemoriesException.MissingApiKey())
        }

        if (isAccentSuppressed(voiceProfile)) {
            return Result.failure(
                MemoriesException.AudioSynthesisError(
                    message = "Prompted voice design is skipped when accent policy is Neutral or accent intensity is Off.",
                    isRetryable = false,
                ),
            )
        }

        val effectiveModel = voiceProfile.ttsModel.trim().ifEmpty { GeminiModels.DEFAULT_TTS_MODEL }
        if (!GeminiModels.isGemini38Tts(effectiveModel)) {
            return Result.failure(
                MemoriesException.AudioSynthesisError(
                    message = "Prompted voice design is only supported on Gemini 3.8 TTS models.",
                    isRetryable = false,
                ),
            )
        }

        val promptInput = buildVoiceDesignPrompt(creator, voiceProfile)
        val displayName = "Memories - ${creator.name.trim().ifEmpty { creator.id }}".take(80)
        val languageCode = voiceProfile.languageCode.trim().ifEmpty { "en-US" }

        val requestPayload = buildJsonObject {
            put("store", true)
            put(
                "voice",
                buildJsonObject {
                    put("model", GeminiModels.STUDIO_TTS_MODEL)
                    put("type", "prompted")
                    put("display_name", displayName)
                    put("gender", voiceProfile.voiceGender.apiValue)
                    put("language_code", languageCode)
                    put(
                        "prompted",
                        buildJsonObject {
                            put("input", promptInput)
                        },
                    )
                },
            )
        }

        val requestJson = GeminiHttpSupport.json.encodeToString(JsonObject.serializer(), requestPayload)
        val endpointUrl = GeminiHttpSupport.buildVoicesUrl(baseUrl, trimmedKey)

        return try {
            logger.log(
                GeminiLogger.Level.DEBUG,
                TAG,
                "Designing Gemini 3.8 prompted voice for creator=${creator.id} lang=$languageCode gender=${voiceProfile.voiceGender.apiValue}",
            )

            val response = GeminiHttpSupport.executePostJsonWithRetry(
                httpClient = httpClient,
                url = endpointUrl,
                requestJson = requestJson,
                apiKey = trimmedKey,
                operationName = "prompted voice design",
                tag = TAG,
                ioDispatcher = ioDispatcher,
                maxRetries = maxRetries,
                initialRetryDelayMs = initialRetryDelayMs,
                delayFn = delayFn,
                logger = logger,
            )

            val root = GeminiHttpSupport.json.parseToJsonElement(response.body).jsonObject
            val voiceId = root["id"]?.jsonPrimitive?.content
                ?: root["voice"]?.jsonObject?.get("id")?.jsonPrimitive?.content
                ?: ""
            val expireTime = root["expire_time"]?.jsonPrimitive?.content
                ?: root["expireTime"]?.jsonPrimitive?.content
                ?: root["voice"]?.jsonObject?.get("expire_time")?.jsonPrimitive?.content
                ?: root["voice"]?.jsonObject?.get("expireTime")?.jsonPrimitive?.content

            if (voiceId.isBlank()) {
                return Result.failure(
                    MemoriesException.AudioSynthesisError(
                        message = "Gemini voice design response omitted the designed voice id.",
                        isRetryable = true,
                    ),
                )
            }

            Result.success(
                DesignedVoiceResult(
                    voiceId = voiceId.trim(),
                    expiresAtIso = expireTime?.trim()?.takeIf { it.isNotEmpty() },
                ),
            )
        } catch (e: MemoriesException) {
            Result.failure(e)
        } catch (e: Exception) {
            val safeMsg = GeminiHttpSupport.sanitizeSecrets(e.message ?: "Unexpected error", trimmedKey)
            Result.failure(
                MemoriesException.AudioSynthesisError(
                    message = "Failed to design prompted voice: $safeMsg",
                    isRetryable = true,
                    cause = e,
                ),
            )
        }
    }

    internal fun buildTtsRequestJson(
        model: String,
        voiceName: String,
        spokenText: String,
        styleDirective: String,
        voiceProfile: VoiceProfile,
        effectiveLanguageCode: String = voiceProfile.languageCode.trim().ifEmpty { "en-US" },
        includeLegacyLanguageCode: Boolean = true,
    ): String {
        val is38 = GeminiModels.isGemini38Tts(model)
        val languageCode = effectiveLanguageCode.trim().ifEmpty { "en-US" }

        val payload = if (is38) {
            buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(
                                            buildJsonObject {
                                                put("text", spokenText)
                                                put(
                                                    "speechMetadata",
                                                    buildJsonObject {
                                                        put("style", styleDirective)
                                                    },
                                                )
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("seed", voiceProfile.voiceSeed)
                        put(
                            "responseModalities",
                            buildJsonArray {
                                add(kotlinx.serialization.json.JsonPrimitive("AUDIO"))
                            },
                        )
                        put(
                            "speechConfig",
                            buildJsonObject {
                                put("languageCode", languageCode)
                                put(
                                    "voiceConfig",
                                    buildJsonObject {
                                        put(
                                            "prebuiltVoiceConfig",
                                            buildJsonObject {
                                                put("voiceName", voiceName)
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    },
                )
            }
        } else {
            val legacyVoiceName = mapLegacyVoiceName(voiceName, voiceProfile.prebuiltVoiceName)
            buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(
                                            buildJsonObject {
                                                put("text", "$styleDirective\n$spokenText")
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put(
                            "responseModalities",
                            buildJsonArray {
                                add(kotlinx.serialization.json.JsonPrimitive("AUDIO"))
                            },
                        )
                        put(
                            "speechConfig",
                            buildJsonObject {
                                if (includeLegacyLanguageCode && languageCode.isNotEmpty()) {
                                    put("languageCode", languageCode)
                                }
                                put(
                                    "voiceConfig",
                                    buildJsonObject {
                                        put(
                                            "prebuiltVoiceConfig",
                                            buildJsonObject {
                                                put("voiceName", legacyVoiceName)
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    },
                )
            }
        }

        return GeminiHttpSupport.json.encodeToString(JsonObject.serializer(), payload)
    }

    private suspend fun performSingleTtsRequest(
        model: String,
        voiceName: String,
        spokenText: String,
        styleDirective: String,
        voiceProfile: VoiceProfile,
        effectiveLanguageCode: String,
        apiKey: String,
        includeLegacyLanguageCode: Boolean = true,
    ): Result<SynthesizedAudio> {
        val effectiveVoiceForModel = if (GeminiModels.isGemini38Tts(model)) {
            voiceName
        } else {
            mapLegacyVoiceName(voiceName, voiceProfile.prebuiltVoiceName)
        }

        val requestJson = buildTtsRequestJson(
            model = model,
            voiceName = effectiveVoiceForModel,
            spokenText = spokenText,
            styleDirective = styleDirective,
            voiceProfile = voiceProfile,
            effectiveLanguageCode = effectiveLanguageCode,
            includeLegacyLanguageCode = includeLegacyLanguageCode,
        )

        val endpointUrl = GeminiHttpSupport.buildGenerateContentUrl(
            baseUrl = baseUrl,
            model = model,
            apiKey = apiKey,
        )

        return try {
            logger.log(
                GeminiLogger.Level.DEBUG,
                TAG,
                "Synthesizing TTS model=$model voice=$effectiveVoiceForModel seed=${voiceProfile.voiceSeed} lang=$effectiveLanguageCode",
            )

            val response = GeminiHttpSupport.executePostJsonWithRetry(
                httpClient = httpClient,
                url = endpointUrl,
                requestJson = requestJson,
                apiKey = apiKey,
                operationName = "TTS synthesis ($model)",
                tag = TAG,
                ioDispatcher = ioDispatcher,
                maxRetries = maxRetries,
                initialRetryDelayMs = initialRetryDelayMs,
                delayFn = delayFn,
                logger = logger,
            )

            val inlineAudio = extractInlineAudio(response.body)
            val decoded = PcmWavCodec.decodeToPlayableAudio(
                base64Data = inlineAudio.base64Data,
                mimeType = inlineAudio.mimeType,
            )

            Result.success(
                SynthesizedAudio(
                    audioBytes = decoded.audioBytes,
                    mimeType = decoded.mimeType,
                    sampleRateHz = decoded.sampleRateHz,
                    voiceNameUsed = effectiveVoiceForModel,
                    ttsModelUsed = model,
                    voiceSeedUsed = voiceProfile.voiceSeed,
                    isWavEncoded = decoded.isWavEncoded,
                ),
            )
        } catch (e: MemoriesException) {
            Result.failure(e)
        } catch (e: Exception) {
            val safeMsg = GeminiHttpSupport.sanitizeSecrets(e.message ?: "Audio decoding error", apiKey)
            Result.failure(
                MemoriesException.AudioSynthesisError(
                    message = "Failed to decode Gemini TTS audio: $safeMsg",
                    isRetryable = true,
                    cause = e,
                ),
            )
        }
    }

    private data class InlineAudioPart(
        val mimeType: String,
        val base64Data: String,
    )

    private fun extractInlineAudio(responseBody: String): InlineAudioPart {
        val root = runCatching {
            GeminiHttpSupport.json.parseToJsonElement(responseBody).jsonObject
        }.getOrElse { err ->
            throw MemoriesException.AudioSynthesisError(
                message = "Invalid JSON received from Gemini TTS API.",
                isRetryable = true,
                cause = err,
            )
        }

        val candidates = root["candidates"]?.jsonArray
        if (candidates.isNullOrEmpty()) {
            throw MemoriesException.AudioSynthesisError(
                message = "Gemini TTS returned no audio candidates.",
                isRetryable = true,
            )
        }

        val parts = candidates[0].jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray
        if (parts.isNullOrEmpty()) {
            throw MemoriesException.AudioSynthesisError(
                message = "Gemini TTS candidate contained no content parts.",
                isRetryable = true,
            )
        }

        for (partElement in parts) {
            val partObj = partElement.jsonObject
            val inlineData = partObj["inlineData"]?.jsonObject
                ?: partObj["inline_data"]?.jsonObject
                ?: continue
            val data = inlineData["data"]?.jsonPrimitive?.content.orEmpty().trim()
            if (data.isNotEmpty()) {
                val mimeType = inlineData["mimeType"]?.jsonPrimitive?.content
                    ?: inlineData["mime_type"]?.jsonPrimitive?.content
                    ?: "audio/L16;codec=pcm;rate=${GeminiModels.DEFAULT_PCM_SAMPLE_RATE_HZ}"
                return InlineAudioPart(mimeType = mimeType, base64Data = data)
            }
        }

        throw MemoriesException.AudioSynthesisError(
            message = "Gemini TTS response did not contain inline audio data.",
            isRetryable = true,
        )
    }

    internal fun resolveEffectiveLanguageCode(
        voiceProfile: VoiceProfile,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): String {
        val profileLang = voiceProfile.languageCode.trim().ifEmpty { "en-US" }
        if (resolvedLanguage == null) return profileLang
        val targetLang = resolvedLanguage.bcp47LanguageCode.trim().ifEmpty { return profileLang }
        // Preserve regional variant on locked profile (e.g. Jane Austen's en-GB) when target shares primary language.
        return if (LanguageCatalog.samePrimaryLanguage(targetLang, profileLang)) {
            profileLang
        } else {
            targetLang
        }
    }

    private fun resolveVoiceNameForModel(
        voiceProfile: VoiceProfile,
        model: String,
        nowEpochMs: Long,
        effectiveLanguageCode: String,
    ): String {
        if (!GeminiModels.isGemini38Tts(model)) {
            return mapLegacyVoiceName(voiceProfile.effectiveVoiceName(nowEpochMs), voiceProfile.prebuiltVoiceName)
        }
        if (isAccentSuppressed(voiceProfile)) {
            return voiceProfile.prebuiltVoiceName
        }
        // If a prompted designedVoiceId was created for a different language (e.g. en-US) than the
        // current turn's effectiveLanguageCode (e.g. zh-CN), fall back cleanly to the locked
        // prebuiltVoiceName (keeping the exact same voiceSeed) to avoid a language-mismatch 400.
        val designedId = voiceProfile.designedVoiceId?.trim().orEmpty()
        if (designedId.isNotEmpty() && !LanguageCatalog.samePrimaryLanguage(effectiveLanguageCode, voiceProfile.languageCode)) {
            return voiceProfile.prebuiltVoiceName
        }
        return voiceProfile.effectiveVoiceName(nowEpochMs)
    }

    private fun mapLegacyVoiceName(candidate: String, fallbackPrebuilt: String): String {
        val trimmed = candidate.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("voice_", ignoreCase = true) || trimmed.contains('-')) {
            return fallbackPrebuilt
        }
        return trimmed
    }

    private fun isAccentSuppressed(voiceProfile: VoiceProfile): Boolean =
        voiceProfile.accentPolicy == AccentPolicy.NEUTRAL ||
            voiceProfile.accentIntensity == AccentIntensity.OFF

    private fun buildVoiceDesignPrompt(
        creator: CreatorPersona,
        voiceProfile: VoiceProfile,
    ): String {
        val hint = creator.promptVoiceDesignHint.trim()
        val base = if (hint.isNotEmpty()) hint else buildStyleDirective(voiceProfile)
        return when {
            voiceProfile.accentPolicy == AccentPolicy.SUBTLE_HINT ||
                voiceProfile.accentIntensity == AccentIntensity.SUBTLE ->
                "${ensureSentenceEnd(base)} Keep the accent subtle, natural, and effortlessly clear."
            else -> ensureSentenceEnd(base)
        }
    }

    private fun isModelNotFoundError(error: MemoriesException.ApiError): Boolean {
        if (error.statusCode != 404) return false
        val msg = error.message.lowercase()
        return msg.contains("models/") || (msg.contains("model") && msg.contains("not found"))
    }

    private fun ensureSentenceEnd(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed
        return if (trimmed.last() in charArrayOf('.', '!', '?')) trimmed else "$trimmed."
    }

    companion object {
        private const val TAG = "GeminiTtsService"
    }
}
