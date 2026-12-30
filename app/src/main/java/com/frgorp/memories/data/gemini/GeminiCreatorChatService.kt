package com.frgorp.memories.data.gemini

import com.frgorp.memories.domain.CreatorChatService
import com.frgorp.memories.domain.CreatorReply
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient

/**
 * Structured payload returned by Gemini `generateContent` when `responseMimeType = "application/json"`.
 */
@Serializable
data class StructuredCreatorCitationDto(
    val sourceTitle: String = "",
    val sectionOrMoment: String = "",
    val relevanceNote: String = "",
    val sourceType: String? = null,
)

@Serializable
data class StructuredCreatorReplyPayload(
    val replyText: String = "",
    val spokenText: String = "",
    val citations: List<StructuredCreatorCitationDto> = emptyList(),
    val extrapolationNote: String? = null,
)

/**
 * Gemini Developer API (`v1beta/models/{chatModel}:generateContent`) implementation of [CreatorChatService].
 *
 * Enforces strict primary-source grounding and no invented interpretations / explicit intentional
 * ambiguity handling for both book authors and film directors, requests structured JSON
 * (`replyText`, `spokenText`, `citations`, `extrapolationNote`) with a resilient plain-text
 * fallback parser, and never logs raw API keys.
 */
class GeminiCreatorChatService(
    private val httpClient: OkHttpClient = GeminiHttpSupport.createDefaultClient(),
    private val baseUrl: String = GeminiModels.API_BASE_URL,
    private val promptBuilder: PrimarySourcePromptBuilder = PrimarySourcePromptBuilder(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxRetries: Int = GeminiHttpSupport.DEFAULT_MAX_RETRIES,
    private val initialRetryDelayMs: Long = GeminiHttpSupport.DEFAULT_INITIAL_RETRY_DELAY_MS,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val logger: GeminiLogger = GeminiLogger.Default,
) : CreatorChatService {

    override fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
    ): String = buildSystemPrompt(
        creator = creator,
        work = work,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = SpeakerPerspective.CREATOR,
        resolvedLanguage = null,
    )

    override fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
        speakerPerspective: SpeakerPerspective,
    ): String = buildSystemPrompt(
        creator = creator,
        work = work,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = speakerPerspective,
        resolvedLanguage = null,
    )

    override fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
        speakerPerspective: SpeakerPerspective,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): String = promptBuilder.buildSystemPrompt(
        creator = creator,
        work = work,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = speakerPerspective,
        resolvedLanguage = resolvedLanguage,
    )

    override suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference?,
        apiKey: String,
        chatModel: String,
        strictPrimarySourceMode: Boolean,
    ): Result<CreatorReply> = generateCreatorReply(
        conversation = conversation,
        userMessage = userMessage,
        contextReference = contextReference,
        apiKey = apiKey,
        chatModel = chatModel,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = conversation.activeSpeakerPerspective,
        resolvedLanguage = null,
    )

    override suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference?,
        apiKey: String,
        chatModel: String,
        strictPrimarySourceMode: Boolean,
        speakerPerspective: SpeakerPerspective,
    ): Result<CreatorReply> = generateCreatorReply(
        conversation = conversation,
        userMessage = userMessage,
        contextReference = contextReference,
        apiKey = apiKey,
        chatModel = chatModel,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = speakerPerspective,
        resolvedLanguage = null,
    )

    override suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference?,
        apiKey: String,
        chatModel: String,
        strictPrimarySourceMode: Boolean,
        speakerPerspective: SpeakerPerspective,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): Result<CreatorReply> {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return Result.failure(MemoriesException.MissingApiKey())
        }

        val cleanUserMessage = userMessage.trim()
        if (cleanUserMessage.isEmpty()) {
            return Result.failure(
                MemoriesException.ApiError(
                    statusCode = 400,
                    message = "Please enter a question before sending.",
                    isRetryable = false,
                ),
            )
        }

        val effectiveModel = chatModel.trim().ifEmpty { GeminiModels.DEFAULT_CHAT_MODEL }
        val effectiveReference = contextReference?.takeUnless { it.isEmpty }
            ?: conversation.work.activeReference?.takeUnless { it.isEmpty }
        val effectivePerspective = if (
            speakerPerspective == SpeakerPerspective.TRANSLATOR && conversation.work.isTranslation
        ) {
            SpeakerPerspective.TRANSLATOR
        } else {
            SpeakerPerspective.CREATOR
        }

        val systemPrompt = buildSystemPrompt(
            creator = conversation.creator,
            work = conversation.work,
            strictPrimarySourceMode = strictPrimarySourceMode,
            speakerPerspective = effectivePerspective,
            resolvedLanguage = resolvedLanguage,
        )

        val requestBodyJson = buildRequestJson(
            conversation = conversation,
            systemPrompt = systemPrompt,
            userMessage = cleanUserMessage,
            contextReference = effectiveReference,
            strictPrimarySourceMode = strictPrimarySourceMode,
            speakerPerspective = effectivePerspective,
        )

        val endpointUrl = GeminiHttpSupport.buildGenerateContentUrl(
            baseUrl = baseUrl,
            model = effectiveModel,
            apiKey = trimmedKey,
        )

        return try {
            logger.log(
                GeminiLogger.Level.DEBUG,
                TAG,
                "Sending Gemini chat request model=$effectiveModel workType=${conversation.work.workType} perspective=$effectivePerspective lang=${resolvedLanguage?.bcp47LanguageCode ?: "default"} langMode=${resolvedLanguage?.mode?.name ?: "DEFAULT"} historyTurns=${conversation.messages.size}",
            )

            val response = GeminiHttpSupport.executePostJsonWithRetry(
                httpClient = httpClient,
                url = endpointUrl,
                requestJson = requestBodyJson,
                apiKey = trimmedKey,
                operationName = "chat generation ($effectiveModel)",
                tag = TAG,
                ioDispatcher = ioDispatcher,
                maxRetries = maxRetries,
                initialRetryDelayMs = initialRetryDelayMs,
                delayFn = delayFn,
                logger = logger,
            )

            val candidateText = extractCandidateText(response.body, trimmedKey)
            val parsed = parseStructuredPayload(candidateText, conversation.work.workType)
            val finalReplyText = parsed.replyText.trim().ifEmpty {
                parsed.spokenText.trim()
            }
            if (finalReplyText.isEmpty()) {
                return Result.failure(
                    MemoriesException.ApiError(
                        statusCode = 502,
                        message = "Gemini returned an empty reply.",
                        isRetryable = true,
                    ),
                )
            }

            val mappedCitations = parsed.citations
                .filter { it.sourceTitle.isNotBlank() }
                .map { dto ->
                    SourceCitation(
                        workTitle = dto.sourceTitle.trim(),
                        location = dto.sectionOrMoment.trim(),
                        note = dto.relevanceNote.trim(),
                        sourceType = resolveSourceType(
                            rawType = dto.sourceType,
                            workType = conversation.work.workType,
                            sourceTitle = dto.sourceTitle,
                            note = dto.relevanceNote,
                        ),
                    )
                }

            Result.success(
                CreatorReply(
                    replyText = finalReplyText,
                    citations = mappedCitations,
                    reasoningNote = parsed.extrapolationNote?.trim()?.takeIf { it.isNotEmpty() },
                    modelUsed = effectiveModel,
                ),
            )
        } catch (e: MemoriesException) {
            Result.failure(e)
        } catch (e: Exception) {
            val safeMsg = GeminiHttpSupport.sanitizeSecrets(e.message ?: "Unexpected error", trimmedKey)
            Result.failure(
                MemoriesException.ApiError(
                    statusCode = 500,
                    message = "Failed to process Gemini chat response: $safeMsg",
                    isRetryable = false,
                    cause = e,
                ),
            )
        }
    }

    internal fun buildRequestJson(
        conversation: Conversation,
        systemPrompt: String,
        userMessage: String,
        contextReference: ContextReference?,
        strictPrimarySourceMode: Boolean,
        speakerPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
    ): String {
        val contentsArray = buildContentsArray(
            conversation = conversation,
            userMessage = userMessage,
            contextReference = contextReference,
            speakerPerspective = speakerPerspective,
        )

        val payload = buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", systemPrompt) })
                        },
                    )
                },
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", if (strictPrimarySourceMode) 0.35 else 0.55)
                    put("maxOutputTokens", MAX_OUTPUT_TOKENS)
                    put("responseMimeType", "application/json")
                    put("responseSchema", buildResponseSchema())
                },
            )
        }

        return GeminiHttpSupport.json.encodeToString(JsonObject.serializer(), payload)
    }

    private fun buildContentsArray(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference?,
        speakerPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
    ): JsonArray {
        val historyMessages = conversation.messages.filter {
            it.role != MessageRole.SYSTEM && it.text.isNotBlank()
        }

        // If the caller already persisted the new user turn into conversation.messages,
        // replace that final turn with the context-enriched prompt rather than duplicating it.
        val lastIsSameUserTurn = historyMessages.lastOrNull()?.let { last ->
            last.role == MessageRole.USER && last.text.trim() == userMessage.trim()
        } == true

        val priorTurns = if (lastIsSameUserTurn) {
            historyMessages.dropLast(1)
        } else {
            historyMessages
        }

        val effectivePerspective = if (
            speakerPerspective == SpeakerPerspective.TRANSLATOR && conversation.work.isTranslation
        ) {
            SpeakerPerspective.TRANSLATOR
        } else {
            SpeakerPerspective.CREATOR
        }

        val needsSpeakerLabels = conversation.work.isTranslation && (
            effectivePerspective == SpeakerPerspective.TRANSLATOR ||
                priorTurns.any { it.role == MessageRole.CREATOR && it.speakerPerspective != effectivePerspective }
            )

        val currentUserText = promptBuilder.formatUserTurnWithContext(
            userMessage = userMessage,
            contextReference = contextReference,
            work = conversation.work,
        )

        return buildJsonArray {
            for (msg in priorTurns) {
                val apiRole = when (msg.role) {
                    MessageRole.USER -> "user"
                    MessageRole.CREATOR -> "model"
                    MessageRole.SYSTEM -> continue
                }
                val turnText = if (msg.role == MessageRole.USER) {
                    promptBuilder.formatUserTurnWithContext(
                        userMessage = msg.text,
                        contextReference = msg.contextReference,
                        work = conversation.work,
                    )
                } else {
                    val trimmed = msg.text.trim()
                    if (needsSpeakerLabels && trimmed.isNotEmpty()) {
                        val speakerLabel = when (msg.speakerPerspective) {
                            SpeakerPerspective.TRANSLATOR -> {
                                val name = msg.speakerDisplayName.trim().ifEmpty { conversation.work.translatorName.trim() }
                                val isbnPart = conversation.work.formattedIsbn.takeIf { it.isNotEmpty() }?.let { ", ISBN $it" }.orEmpty()
                                "$name (Translator$isbnPart)"
                            }
                            SpeakerPerspective.CREATOR -> {
                                val name = msg.speakerDisplayName.trim().ifEmpty { conversation.creator.name }
                                "$name (${conversation.work.workType.creatorRoleLabel})"
                            }
                        }
                        "[Speaker: $speakerLabel] $trimmed"
                    } else {
                        trimmed
                    }
                }
                if (turnText.isNotEmpty()) {
                    add(
                        buildJsonObject {
                            put("role", apiRole)
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", turnText) })
                                },
                            )
                        },
                    )
                }
            }

            add(
                buildJsonObject {
                    put("role", "user")
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", currentUserText) })
                        },
                    )
                },
            )
        }
    }

    internal fun buildResponseSchema(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        put(
            "properties",
            buildJsonObject {
                put(
                    "replyText",
                    buildJsonObject {
                        put("type", "STRING")
                        put(
                            "description",
                            "First-person reply grounded strictly in attested primary sources (and, when speaking as a book's translator, scoped strictly to this translator's own ISBN edition and notes). Never invent interpretations, hidden meanings, canon backstories, or definitive answers; whenever a passage, scene, motive, symbol, or plotline is intentionally vague or not settled by primary sources, explicitly tell the reader/viewer that it was left open to their own interpretation and point only to concrete primary evidence.",
                        )
                    },
                )
                put(
                    "spokenText",
                    buildJsonObject {
                        put("type", "STRING")
                        put(
                            "description",
                            "Clean plain prose of replyText for voice synthesis with no markdown, URLs, or citation brackets. Must faithfully preserve any statement that something was left vague or open to the reader's/viewer's own interpretation (or reflects a translator's lexical choice) without adding invented interpretations.",
                        )
                    },
                )
                put(
                    "citations",
                    buildJsonObject {
                        put("type", "ARRAY")
                        put(
                            "items",
                            buildJsonObject {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    buildJsonObject {
                                        put("sourceTitle", buildJsonObject { put("type", "STRING") })
                                        put("sectionOrMoment", buildJsonObject { put("type", "STRING") })
                                        put("relevanceNote", buildJsonObject { put("type", "STRING") })
                                        put(
                                            "sourceType",
                                            buildJsonObject {
                                                put("type", "STRING")
                                                put(
                                                    "enum",
                                                    buildJsonArray {
                                                        PrimarySourceType.entries.forEach {
                                                            add(JsonPrimitive(it.name))
                                                        }
                                                    },
                                                )
                                            },
                                        )
                                    },
                                )
                                put(
                                    "required",
                                    buildJsonArray {
                                        add(JsonPrimitive("sourceTitle"))
                                        add(JsonPrimitive("sectionOrMoment"))
                                        add(JsonPrimitive("relevanceNote"))
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "extrapolationNote",
                    buildJsonObject {
                        put("type", "STRING")
                        put("nullable", true)
                        put(
                            "description",
                            "Concise note explicitly distinguishing attested primary evidence from deliberate ambiguity left open to the reader's/viewer's own interpretation, translator lexical nuance or cross-translation differences, unsettled primary-source boundaries, or cautious extrapolation from documented habits of thought. Must be null ONLY when the answer is directly settled by primary sources.",
                        )
                    },
                )
            },
        )
        put(
            "required",
            buildJsonArray {
                add(JsonPrimitive("replyText"))
                add(JsonPrimitive("spokenText"))
                add(JsonPrimitive("citations"))
            },
        )
    }

    internal fun extractCandidateText(responseBody: String, apiKey: String): String {
        val root = runCatching {
            GeminiHttpSupport.json.parseToJsonElement(responseBody).jsonObject
        }.getOrElse { err ->
            throw MemoriesException.ApiError(
                statusCode = 502,
                message = "Invalid JSON received from Gemini chat API.",
                isRetryable = true,
                cause = err,
            )
        }

        val candidates = root["candidates"]?.jsonArray
        if (candidates.isNullOrEmpty()) {
            val blockReason = root["promptFeedback"]
                ?.jsonObject
                ?.get("blockReason")
                ?.jsonPrimitive
                ?.content
            val msg = if (!blockReason.isNullOrBlank()) {
                "Gemini blocked the response ($blockReason)."
            } else {
                "Gemini returned no response candidates."
            }
            throw MemoriesException.ApiError(
                statusCode = 502,
                message = GeminiHttpSupport.sanitizeSecrets(msg, apiKey),
                isRetryable = blockReason.isNullOrBlank(),
            )
        }

        val firstCandidate = candidates[0].jsonObject
        val parts = firstCandidate["content"]?.jsonObject?.get("parts")?.jsonArray
        val textParts = parts.orEmpty().mapNotNull { partElement ->
            val partObj = partElement.jsonObject
            val text = partObj["text"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val isThought = partObj["thought"]?.jsonPrimitive?.booleanOrNull == true
            isThought to text
        }
        val nonThoughtJoined = textParts
            .filterNot { (isThought, _) -> isThought }
            .joinToString("\n") { (_, text) -> text }
            .trim()
        val joined = nonThoughtJoined.ifEmpty {
            textParts.joinToString("\n") { (_, text) -> text }.trim()
        }

        if (joined.isEmpty()) {
            val finishReason = firstCandidate["finishReason"]?.jsonPrimitive?.content.orEmpty()
            val detail = if (finishReason.isNotBlank()) {
                "Gemini returned empty content (finishReason=$finishReason)."
            } else {
                "Gemini returned empty content."
            }
            throw MemoriesException.ApiError(
                statusCode = 502,
                message = detail,
                isRetryable = true,
            )
        }

        return joined
    }

    /**
     * Parses structured JSON replies and gracefully falls back to plain-text parsing if
     * the model emitted unwrapped prose or markdown-fenced JSON.
     */
    fun parseStructuredPayload(
        rawText: String,
        workType: WorkType = WorkType.BOOK,
    ): StructuredCreatorReplyPayload {
        val candidateJson = unwrapCodeFence(rawText)

        // 1. Try strict/lenient structured JSON decode.
        runCatching {
            val parsed = GeminiHttpSupport.json.decodeFromString(
                StructuredCreatorReplyPayload.serializer(),
                candidateJson,
            )
            if (parsed.replyText.isNotBlank() || parsed.spokenText.isNotBlank()) {
                val reply = parsed.replyText.trim().ifEmpty { parsed.spokenText.trim() }
                val spoken = SpeechTextSanitizer.sanitizeForSpeech(
                    parsed.spokenText.trim().ifEmpty { reply },
                )
                return parsed.copy(
                    replyText = reply,
                    spokenText = spoken,
                    extrapolationNote = parsed.extrapolationNote?.trim()?.takeIf { it.isNotEmpty() },
                )
            }
        }

        // 2. If surrounded by conversational prose, attempt to extract an embedded JSON object.
        extractJsonObjectSubstring(candidateJson)?.let { embedded ->
            runCatching {
                val parsed = GeminiHttpSupport.json.decodeFromString(
                    StructuredCreatorReplyPayload.serializer(),
                    embedded,
                )
                if (parsed.replyText.isNotBlank() || parsed.spokenText.isNotBlank()) {
                    val reply = parsed.replyText.trim().ifEmpty { parsed.spokenText.trim() }
                    val spoken = SpeechTextSanitizer.sanitizeForSpeech(
                        parsed.spokenText.trim().ifEmpty { reply },
                    )
                    return parsed.copy(
                        replyText = reply,
                        spokenText = spoken,
                        extrapolationNote = parsed.extrapolationNote?.trim()?.takeIf { it.isNotEmpty() },
                    )
                }
            }
        }

        // 3. Resilient plain-text fallback.
        val plainReply = candidateJson.trim()
        return StructuredCreatorReplyPayload(
            replyText = plainReply,
            spokenText = SpeechTextSanitizer.sanitizeForSpeech(plainReply),
            citations = emptyList(),
            extrapolationNote = null,
        )
    }

    private fun unwrapCodeFence(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed
        val closingFence = trimmed.lastIndexOf("```")
        if (closingFence <= firstNewline) return trimmed
        return trimmed.substring(firstNewline + 1, closingFence).trim()
    }

    private fun extractJsonObjectSubstring(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun resolveSourceType(
        rawType: String?,
        workType: WorkType,
        sourceTitle: String,
        note: String,
    ): PrimarySourceType {
        val normalized = rawType?.trim()?.uppercase()
        if (!normalized.isNullOrEmpty()) {
            PrimarySourceType.entries.firstOrNull { it.name == normalized }?.let { return it }
        }

        val combined = "$sourceTitle $note".lowercase()
        return when {
            combined.contains("extrapolat") -> PrimarySourceType.EXTRAPOLATION_FROM_CORPUS
            workType == WorkType.MOVIE -> when {
                combined.contains("screenplay") || combined.contains("script") -> PrimarySourceType.SCREENPLAY
                combined.contains("interview") || combined.contains("commentary") -> PrimarySourceType.DIRECTOR_INTERVIEW
                combined.contains("sculpting") || combined.contains("autobiography") || combined.contains("essay") || combined.contains("book") ->
                    PrimarySourceType.DIRECTOR_ESSAY_OR_BOOK
                combined.contains("storyboard") || combined.contains("production note") || combined.contains("notebook") ->
                    PrimarySourceType.PRODUCTION_NOTE
                else -> PrimarySourceType.FILM_SCENE
            }
            else -> when {
                combined.contains("translator") || combined.contains("translation note") || combined.contains("glossary") || combined.contains("introduction to") ->
                    PrimarySourceType.TRANSLATOR_NOTES
                combined.contains("original language") || combined.contains("original text") || combined.contains("koine greek") || combined.contains("classical japanese") || combined.contains("lexicon") ->
                    PrimarySourceType.ORIGINAL_LANGUAGE_TEXT
                combined.contains("letter") || combined.contains("epistul") || combined.contains("correspondence") ->
                    PrimarySourceType.LETTER
                combined.contains("journal") || combined.contains("diary") || combined.contains("notebook") ->
                    PrimarySourceType.JOURNAL_OR_NOTEBOOK
                combined.contains("speech") || combined.contains("treatise") || combined.contains("edict") ->
                    PrimarySourceType.SPEECH_OR_TREATISE
                combined.contains("historical") || combined.contains("chronicle") ->
                    PrimarySourceType.HISTORICAL_RECORD
                else -> PrimarySourceType.BOOK_PASSAGE
            }
        }
    }

    companion object {
        private const val TAG = "GeminiCreatorChat"
        private const val MAX_OUTPUT_TOKENS = 2048
    }
}
