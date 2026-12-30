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
    val speakerPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
    val speakerDisplayName: String = "",
    val speakerCreatorId: String? = null,
    val spokenText: String? = null,
)

/**
 * Persistent conversation with a single [CreatorPersona] (and optional edition translator
 * for translated books) or a Historical Figures Book Club roundtable ([clubParticipants])
 * about a specific [WorkContext] (book or film).
 *
 * Voice Consistency Invariant:
 * [lockedVoiceProfile] (and [lockedTranslatorVoiceProfile] when the work is a translation,
 * or [lockedParticipantVoiceProfiles] for a Book Club roundtable) is assigned once at
 * conversation creation and persisted so every Gemini TTS call in this conversation uses
 * the exact same voice name, seed, language code, sticky TTS model, and accent directive
 * for that speaker.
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
    val lockedTranslatorVoiceProfile: VoiceProfile? = null,
    val lockedForewordVoiceProfile: VoiceProfile? = null,
    val lockedCoAuthorVoiceProfiles: Map<String, VoiceProfile> = emptyMap(),
    val activeSpeakerPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
    val activeCoAuthorName: String? = null,
    val responseLanguageOverride: ResponseLanguageMode? = null,
    val clubParticipants: List<CreatorPersona> = emptyList(),
    val lockedParticipantVoiceProfiles: Map<String, VoiceProfile> = emptyMap(),
    val activeClubSpeakerId: String? = null,
) {
    val isBookClub: Boolean
        get() = clubParticipants.size >= 2

    val supportsTranslatorPerspective: Boolean
        get() = !isBookClub && work.isTranslation && lockedTranslatorVoiceProfile != null

    val supportsForewordPerspective: Boolean
        get() = !isBookClub && work.hasForewordAuthor && lockedForewordVoiceProfile != null

    val supportsCoAuthorSelector: Boolean
        get() = !isBookClub && work.coAuthorNames.isNotEmpty() && lockedCoAuthorVoiceProfiles.isNotEmpty()

    val supportsEditionSpeakerSelector: Boolean
        get() = !isBookClub && (supportsTranslatorPerspective || supportsForewordPerspective || supportsCoAuthorSelector)

    val effectiveActiveCoAuthorName: String?
        get() = if (activeSpeakerPerspective == SpeakerPerspective.CREATOR) {
            activeCoAuthorName?.trim()?.takeIf { candidate ->
                candidate.isNotEmpty() && work.coAuthorNames.any { it.equals(candidate, ignoreCase = true) }
            }
        } else {
            null
        }

    fun participantById(id: String): CreatorPersona? =
        clubParticipants.firstOrNull { it.id == id }

    fun voiceProfileForParticipant(creatorId: String?): VoiceProfile =
        creatorId?.let { lockedParticipantVoiceProfiles[it] } ?: lockedVoiceProfile

    fun voiceProfileForCoAuthor(coAuthorName: String?): VoiceProfile {
        val clean = coAuthorName?.trim().orEmpty()
        if (clean.isEmpty()) return lockedVoiceProfile
        return lockedCoAuthorVoiceProfiles.entries
            .firstOrNull { it.key.equals(clean, ignoreCase = true) }
            ?.value
            ?: lockedVoiceProfile
    }

    fun voiceProfileFor(
        perspective: SpeakerPerspective = activeSpeakerPerspective,
        coAuthorName: String? = if (perspective == SpeakerPerspective.CREATOR) effectiveActiveCoAuthorName else null,
    ): VoiceProfile = when {
        perspective == SpeakerPerspective.TRANSLATOR && lockedTranslatorVoiceProfile != null ->
            lockedTranslatorVoiceProfile
        perspective == SpeakerPerspective.FOREWORD && lockedForewordVoiceProfile != null ->
            lockedForewordVoiceProfile
        perspective == SpeakerPerspective.CREATOR && !coAuthorName.isNullOrBlank() ->
            voiceProfileForCoAuthor(coAuthorName)
        else -> lockedVoiceProfile
    }

    fun activeSpeakerDisplayName(): String = when {
        activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR && supportsTranslatorPerspective ->
            work.translatorName.trim().ifEmpty { "Translator" }
        activeSpeakerPerspective == SpeakerPerspective.FOREWORD && supportsForewordPerspective ->
            work.forewordAuthorName.trim().ifEmpty { work.normalizedForewordRoleLabel }
        effectiveActiveCoAuthorName != null -> effectiveActiveCoAuthorName!!
        else -> creator.name
    }

    fun activeSpeakerRoleLabel(): String = when {
        activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR && supportsTranslatorPerspective ->
            "Translator"
        activeSpeakerPerspective == SpeakerPerspective.FOREWORD && supportsForewordPerspective ->
            work.normalizedForewordRoleLabel
        effectiveActiveCoAuthorName != null ->
            if (work.workType == WorkType.BOOK) "Co-Author" else "Co-Director"
        else -> work.workType.creatorRoleLabel
    }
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
 * Bookmarked reading/viewing note or primary-source book passage / movie scene reference.
 */
@Serializable
data class SavedReference(
    val id: String,
    val creatorId: String,
    val creatorName: String,
    val workType: WorkType = WorkType.BOOK,
    val reference: ContextReference,
    val savedAtEpochMs: Long,
    val updatedAtIso: String = "",
    val isbn: String = "",
) {
    val normalizedIsbn: String
        get() = IsbnUtils.normalizeIsbn(isbn)

    val formattedIsbn: String
        get() = IsbnUtils.formatIsbnDisplay(isbn)
}

/** Compatibility alias for saved book passages. */
typealias SavedPassage = SavedReference
