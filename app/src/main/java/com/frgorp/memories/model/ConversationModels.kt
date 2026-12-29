package com.frgorp.memories.model

import kotlinx.serialization.Serializable

@Serializable
enum class MessageRole {
    USER,
    CREATOR,
    SYSTEM,
}

/**
 * Single turn in a conversation with an author or director.
 *
 * Device-local [localAudioPath] MUST be stripped via [Conversation.sanitizedForCloud]
 * before uploading to Cloud Firestore.
 */
@Serializable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val createdAtEpochMs: Long,
    val contextReference: ContextReference? = null,
    val citations: List<SourceCitation> = emptyList(),
    val reasoningNote: String? = null,
    val localAudioPath: String? = null,
    val voiceSignature: String? = null,
)

/**
 * Persistent conversation with a single [CreatorPersona] about a specific [WorkContext] (book or film).
 *
 * Voice Consistency Invariant:
 * [lockedVoiceProfile] is assigned once at conversation creation and persisted so every
 * Gemini TTS call in this conversation uses the exact same voice name, seed, language code,
 * sticky TTS model, and accent directive.
 */
@Serializable
data class Conversation(
    val id: String,
    val title: String,
    val creator: CreatorPersona,
    val work: WorkContext,
    val lockedVoiceProfile: VoiceProfile,
    val messages: List<ChatMessage> = emptyList(),
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String,
    val isArchived: Boolean = false,
) {
    /**
     * Returns a copy safe to upload to Firestore, stripping all device-local audio cache paths
     * while preserving conversation text, citations, context references, and locked voice settings.
     */
    fun sanitizedForCloud(): Conversation = copy(
        messages = messages.map { msg ->
            if (msg.localAudioPath != null) msg.copy(localAudioPath = null) else msg
        },
    )

    /**
     * Restores device-local [ChatMessage.localAudioPath] values from an existing local copy
     * after merging remote Firestore messages.
     */
    fun restoreLocalAudioPathsFrom(localCopy: Conversation?): Conversation {
        if (localCopy == null) return this
        val localPathsById = localCopy.messages
            .mapNotNull { msg -> msg.localAudioPath?.let { path -> msg.id to path } }
            .toMap()
        if (localPathsById.isEmpty()) return this
        return copy(
            messages = messages.map { msg ->
                if (msg.localAudioPath == null) {
                    val restored = localPathsById[msg.id]
                    if (restored != null) msg.copy(localAudioPath = restored) else msg
                } else {
                    msg
                }
            },
        )
    }
}

/**
 * Bookmarked primary-source book passage or movie scene/plotline note.
 */
@Serializable
data class SavedReference(
    val id: String,
    val creatorId: String,
    val creatorName: String,
    val workType: WorkType = WorkType.BOOK,
    val reference: ContextReference,
    val savedAtEpochMs: Long,
    val updatedAtIso: String,
)

/** Compatibility alias for saved book passages. */
typealias SavedPassage = SavedReference
