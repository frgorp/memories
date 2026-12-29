package com.frgorp.memories.domain

import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * Local-first repository for conversations (with locked per-conversation [VoiceProfile]s)
 * and saved primary-source passages/scenes.
 */
interface ConversationRepository {
    val conversations: StateFlow<List<Conversation>>

    val savedReferences: StateFlow<List<SavedReference>>

    fun observeConversation(conversationId: String): Flow<Conversation?>

    suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        title: String = "${creator.name} — ${work.title}",
        conversationId: String = UUID.randomUUID().toString(),
    ): Conversation

    suspend fun appendMessage(conversationId: String, message: ChatMessage): Conversation?

    suspend fun updateMessageAudioPath(
        conversationId: String,
        messageId: String,
        localAudioPath: String,
        voiceSignature: String? = null,
    )

    suspend fun updateActiveReference(
        conversationId: String,
        reference: ContextReference?,
    )

    /**
     * Records or clears (when [designedVoiceId] is `null`) an optional Gemini 3.8 prompted voice
     * design ID/expiry onto the locked profile without mutating the immutable base prebuilt voice,
     * seed, accent directive, or TTS model.
     */
    suspend fun updateLockedVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    )

    suspend fun deleteConversation(conversationId: String)

    /**
     * Merges remote Firestore conversations into local storage while preserving device-local
     * cached audio paths via [Conversation.restoreLocalAudioPathsFrom].
     */
    suspend fun upsertFromCloud(cloudConversations: List<Conversation>)

    suspend fun saveReference(reference: SavedReference)

    suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>)

    suspend fun deleteSavedReference(referenceId: String)
}
