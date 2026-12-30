package com.frgorp.memories.domain

import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SpeakerPerspective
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
        title: String = work.title,
        conversationId: String = UUID.randomUUID().toString(),
    ): Conversation

    suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        lockedTranslatorVoiceProfile: VoiceProfile?,
        title: String = work.title,
        conversationId: String = UUID.randomUUID().toString(),
    ): Conversation = createConversation(
        creator = creator,
        work = work,
        lockedVoiceProfile = lockedVoiceProfile,
        title = title,
        conversationId = conversationId,
    )

    suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        lockedTranslatorVoiceProfile: VoiceProfile?,
        lockedForewordVoiceProfile: VoiceProfile?,
        lockedCoAuthorVoiceProfiles: Map<String, VoiceProfile> = emptyMap(),
        title: String = work.title,
        conversationId: String = UUID.randomUUID().toString(),
    ): Conversation = createConversation(
        creator = creator,
        work = work,
        lockedVoiceProfile = lockedVoiceProfile,
        lockedTranslatorVoiceProfile = lockedTranslatorVoiceProfile,
        title = title,
        conversationId = conversationId,
    ).copy(
        lockedForewordVoiceProfile = lockedForewordVoiceProfile,
        lockedCoAuthorVoiceProfiles = lockedCoAuthorVoiceProfiles,
    )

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

    /**
     * Records or clears (when [designedVoiceId] is `null`) an optional Gemini 3.8 prompted voice
     * design ID/expiry onto the locked translator voice profile without mutating its immutable
     * base prebuilt voice, seed, accent directive, or TTS model.
     */
    suspend fun updateLockedTranslatorVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) = Unit

    /**
     * Persists which speaker perspective ([SpeakerPerspective.CREATOR] vs [SpeakerPerspective.TRANSLATOR])
     * is currently active in the conversation.
     */
    suspend fun updateActiveSpeakerPerspective(
        conversationId: String,
        perspective: SpeakerPerspective,
    ) = Unit

    suspend fun updateActiveEditionSpeaker(
        conversationId: String,
        perspective: SpeakerPerspective,
        coAuthorName: String? = null,
    ) {
        updateActiveSpeakerPerspective(conversationId, perspective)
    }

    suspend fun updateLockedForewordVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) = Unit

    /**
     * Persists or clears (`null`) a conversation-level response language override.
     */
    suspend fun updateResponseLanguageOverride(
        conversationId: String,
        mode: ResponseLanguageMode?,
    ) = Unit

    /**
     * Creates a Historical Figures Book Club conversation seating 2–3 [participants] around
     * [work], locking a distinct immutable [VoiceProfile] per participant.
     */
    suspend fun createBookClubConversation(
        work: WorkContext,
        participants: List<CreatorPersona>,
        lockedParticipantVoiceProfiles: Map<String, VoiceProfile>,
        title: String = "",
        conversationId: String = UUID.randomUUID().toString(),
    ): Conversation {
        val distinctParticipants = participants.distinctBy { it.id }
        require(distinctParticipants.size >= 2) {
            "Book Club conversation requires at least 2 distinct participants."
        }
        val lead = distinctParticipants.first()
        val leadVoice = lockedParticipantVoiceProfiles[lead.id] ?: lead.defaultVoiceProfile
        val effectiveTitle = title.trim().ifEmpty { work.title }
        return createConversation(
            creator = lead,
            work = work,
            lockedVoiceProfile = leadVoice,
            title = effectiveTitle,
            conversationId = conversationId,
        ).copy(
            clubParticipants = distinctParticipants,
            lockedParticipantVoiceProfiles = lockedParticipantVoiceProfiles,
            activeClubSpeakerId = null,
        )
    }

    /**
     * Persists which seated Book Club participant is currently addressed (`null` = All at Table).
     */
    suspend fun updateActiveClubSpeaker(
        conversationId: String,
        speakerCreatorId: String?,
    ) = Unit

    /**
     * Records or clears (when [designedVoiceId] is `null`) an optional Gemini 3.8 prompted voice
     * design ID/expiry onto a specific Book Club participant's locked profile without mutating
     * their immutable base prebuilt voice, seed, accent directive, or TTS model.
     */
    suspend fun updateLockedParticipantVoiceProfileDesign(
        conversationId: String,
        creatorId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) = Unit

    suspend fun deleteConversation(conversationId: String)

    /**
     * Merges remote Firestore conversations into local storage while preserving device-local
     * cached audio paths via [Conversation.restoreLocalAudioPathsFrom].
     */
    suspend fun upsertFromCloud(cloudConversations: List<Conversation>)

    suspend fun saveReference(reference: SavedReference)

    suspend fun updateSavedReference(reference: SavedReference) = saveReference(reference)

    suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>)

    suspend fun deleteSavedReference(referenceId: String)

    /**
     * Suspends until initial local storage hydration completes.
     */
    suspend fun awaitLoaded() = Unit

    /**
     * Returns local conversation deletion tombstones mapping `conversationId -> deletedEpochMs`.
     */
    suspend fun deletedConversationTombstones(): Map<String, Long> = emptyMap()

    /**
     * Returns local saved-reference deletion tombstones mapping `referenceId -> deletedEpochMs`.
     */
    suspend fun deletedReferenceTombstones(): Map<String, Long> = emptyMap()

    /**
     * Clears a persisted conversation deletion tombstone (e.g. when re-created with a newer timestamp).
     */
    suspend fun clearConversationTombstone(conversationId: String) = Unit

    /**
     * Clears a persisted saved-reference deletion tombstone (e.g. when re-created with a newer timestamp).
     */
    suspend fun clearReferenceTombstone(referenceId: String) = Unit
}
