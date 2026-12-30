package com.frgorp.memories.domain

import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.WorkContext

/**
 * Structured response from an author or director grounded strictly in primary sources.
 */
data class CreatorReply(
    val replyText: String,
    val citations: List<SourceCitation> = emptyList(),
    val reasoningNote: String? = null,
    val modelUsed: String = "",
)

/** Compatibility alias for book-author replies. */
typealias AuthorReply = CreatorReply

/**
 * Generates multi-turn conversational replies as either a book's author ([WorkType.BOOK])
 * or a movie's director ([WorkType.MOVIE]), strictly extrapolating from primary sources
 * (books, letters, journals, films, screenplays, recorded creator interviews/essays)
 * and explicitly excluding forums, fan theories, and third-party interpretations.
 */
interface CreatorChatService {
    suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference? = null,
        apiKey: String,
        chatModel: String = GeminiModels.DEFAULT_CHAT_MODEL,
        strictPrimarySourceMode: Boolean = true,
    ): Result<CreatorReply>

    suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference? = null,
        apiKey: String,
        chatModel: String = GeminiModels.DEFAULT_CHAT_MODEL,
        strictPrimarySourceMode: Boolean = true,
        speakerPerspective: SpeakerPerspective,
    ): Result<CreatorReply> = generateCreatorReply(
        conversation = conversation,
        userMessage = userMessage,
        contextReference = contextReference,
        apiKey = apiKey,
        chatModel = chatModel,
        strictPrimarySourceMode = strictPrimarySourceMode,
    )

    suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference? = null,
        apiKey: String,
        chatModel: String = GeminiModels.DEFAULT_CHAT_MODEL,
        strictPrimarySourceMode: Boolean = true,
        speakerPerspective: SpeakerPerspective = conversation.activeSpeakerPerspective,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): Result<CreatorReply> = generateCreatorReply(
        conversation = conversation,
        userMessage = userMessage,
        contextReference = contextReference,
        apiKey = apiKey,
        chatModel = chatModel,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = speakerPerspective,
    )

    fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean = true,
    ): String

    fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean = true,
        speakerPerspective: SpeakerPerspective,
    ): String = buildSystemPrompt(
        creator = creator,
        work = work,
        strictPrimarySourceMode = strictPrimarySourceMode,
    )

    fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean = true,
        speakerPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): String = buildSystemPrompt(
        creator = creator,
        work = work,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speakerPerspective = speakerPerspective,
    )
}

/** Compatibility alias for book-oriented service references. */
typealias AuthorChatService = CreatorChatService
