package com.frgorp.memories.data.local

import android.content.Context
import com.frgorp.memories.data.firebase.SyncMergeEngine
import com.frgorp.memories.domain.ConversationRepository
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID

/**
 * Lightweight persisted deletion tombstones (`memories_store/tombstones.json`) mapping deleted
 * conversation and saved-reference IDs to their UTC deletion epoch milliseconds so deleted items
 * propagate to Firestore and never resurrect from stale remote snapshots.
 */
@Serializable
internal data class DeletionTombstones(
    val deletedConversations: Map<String, Long> = emptyMap(),
    val deletedReferences: Map<String, Long> = emptyMap(),
)

/**
 * Local-first atomic JSON implementation of [ConversationRepository] backed by files under
 * [storageDir] (`context.filesDir/memories_store` by default) and serialized via a coroutine [Mutex].
 *
 * Initial disk hydration runs asynchronously on [ioDispatcher] (zero Main-thread blocking), while
 * [awaitLoaded] and every mutator/query await hydration under [mutex] so write-before-load clobber
 * is impossible. Corrupt JSON files are quarantined to `<filename>.corrupt.<epochMs>.bak` before
 * falling back to empty state so recoverable user data is never silently overwritten.
 */
class LocalConversationRepository(
    private val storageDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Instant = { Instant.now() },
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
    private val maxTombstonesPerType: Int = DEFAULT_MAX_TOMBSTONES_PER_TYPE,
    private val tombstoneRetentionMs: Long = DEFAULT_TOMBSTONE_RETENTION_MS,
) : ConversationRepository {

    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        clock: () -> Instant = { Instant.now() },
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
    ) : this(
        storageDir = File(context.applicationContext.filesDir, DEFAULT_STORAGE_DIR_NAME),
        ioDispatcher = ioDispatcher,
        clock = clock,
        scope = scope,
    )

    init {
        require(maxTombstonesPerType > 0) { "maxTombstonesPerType must be positive." }
        require(tombstoneRetentionMs > 0L) { "tombstoneRetentionMs must be positive." }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()

    @Volatile
    private var isHydrated: Boolean = false

    private val conversationsFile: File
        get() = File(storageDir, CONVERSATIONS_FILE_NAME)

    private val referencesFile: File
        get() = File(storageDir, SAVED_REFERENCES_FILE_NAME)

    private val tombstonesFile: File
        get() = File(storageDir, TOMBSTONES_FILE_NAME)

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _savedReferences = MutableStateFlow<List<SavedReference>>(emptyList())
    override val savedReferences: StateFlow<List<SavedReference>> = _savedReferences.asStateFlow()

    private var deletedConversations: MutableMap<String, Long> = LinkedHashMap()
    private var deletedReferences: MutableMap<String, Long> = LinkedHashMap()

    init {
        scope.launch(ioDispatcher) {
            awaitLoaded()
        }
    }

    override suspend fun awaitLoaded() {
        if (isHydrated) return
        mutex.withLock {
            ensureHydratedLocked()
        }
    }

    override fun observeConversation(conversationId: String): Flow<Conversation?> =
        conversations
            .onStart { awaitLoaded() }
            .map { list -> list.firstOrNull { it.id == conversationId } }
            .distinctUntilChanged()

    override suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        title: String,
        conversationId: String,
    ): Conversation = createConversation(
        creator = creator,
        work = work,
        lockedVoiceProfile = lockedVoiceProfile,
        lockedTranslatorVoiceProfile = null,
        title = title,
        conversationId = conversationId,
    )

    override suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        lockedTranslatorVoiceProfile: VoiceProfile?,
        title: String,
        conversationId: String,
    ): Conversation = createConversation(
        creator = creator,
        work = work,
        lockedVoiceProfile = lockedVoiceProfile,
        lockedTranslatorVoiceProfile = lockedTranslatorVoiceProfile,
        lockedForewordVoiceProfile = null,
        lockedCoAuthorVoiceProfiles = emptyMap(),
        title = title,
        conversationId = conversationId,
    )

    override suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        lockedTranslatorVoiceProfile: VoiceProfile?,
        lockedForewordVoiceProfile: VoiceProfile?,
        lockedCoAuthorVoiceProfiles: Map<String, VoiceProfile>,
        title: String,
        conversationId: String,
    ): Conversation = mutex.withLock {
        ensureHydratedLocked()
        val now = clock()
        val nowMs = now.toEpochMilli()
        val conversation = Conversation(
            id = conversationId,
            title = title,
            creator = creator,
            work = work,
            lockedVoiceProfile = lockedVoiceProfile,
            messages = emptyList(),
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            updatedAtIso = now.toString(),
            lockedTranslatorVoiceProfile = lockedTranslatorVoiceProfile,
            lockedForewordVoiceProfile = lockedForewordVoiceProfile,
            lockedCoAuthorVoiceProfiles = lockedCoAuthorVoiceProfiles,
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
            activeCoAuthorName = null,
        )
        val updated = (listOf(conversation) + _conversations.value.filterNot { it.id == conversationId })
            .sortedByDescending { it.updatedAtEpochMs }
        persistConversations(updated)
        _conversations.value = updated
        if (deletedConversations.remove(conversationId) != null) {
            persistTombstonesLocked()
        }
        conversation
    }

    override suspend fun createBookClubConversation(
        work: WorkContext,
        participants: List<CreatorPersona>,
        lockedParticipantVoiceProfiles: Map<String, VoiceProfile>,
        title: String,
        conversationId: String,
    ): Conversation = mutex.withLock {
        ensureHydratedLocked()
        val distinctParticipants = participants.distinctBy { it.id }
        require(distinctParticipants.size >= 2) {
            "Book Club conversation requires at least 2 distinct participants."
        }
        val lead = distinctParticipants.first()
        val normalizedProfiles = LinkedHashMap<String, VoiceProfile>(distinctParticipants.size)
        for (participant in distinctParticipants) {
            normalizedProfiles[participant.id] =
                lockedParticipantVoiceProfiles[participant.id] ?: participant.defaultVoiceProfile
        }
        val leadVoice = normalizedProfiles[lead.id] ?: lead.defaultVoiceProfile
        val effectiveTitle = title.trim().ifEmpty { work.title }

        val now = clock()
        val nowMs = now.toEpochMilli()
        val conversation = Conversation(
            id = conversationId,
            title = effectiveTitle,
            creator = lead,
            work = work,
            lockedVoiceProfile = leadVoice,
            messages = emptyList(),
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            updatedAtIso = now.toString(),
            lockedTranslatorVoiceProfile = null,
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
            clubParticipants = distinctParticipants,
            lockedParticipantVoiceProfiles = normalizedProfiles,
            activeClubSpeakerId = null,
        )
        val updated = (listOf(conversation) + _conversations.value.filterNot { it.id == conversationId })
            .sortedByDescending { it.updatedAtEpochMs }
        persistConversations(updated)
        _conversations.value = updated
        if (deletedConversations.remove(conversationId) != null) {
            persistTombstonesLocked()
        }
        conversation
    }

    override suspend fun appendMessage(
        conversationId: String,
        message: ChatMessage,
    ): Conversation? = mutex.withLock {
        ensureHydratedLocked()
        val now = clock()
        val nowMs = now.toEpochMilli()
        var target: Conversation? = null
        val updated = _conversations.value.map { conv ->
            if (conv.id != conversationId) {
                conv
            } else {
                val existingIndex = conv.messages.indexOfFirst { it.id == message.id }
                val nextMessages = if (existingIndex >= 0) {
                    conv.messages.toMutableList().apply { set(existingIndex, message) }
                } else {
                    conv.messages + message
                }
                val nextUpdatedMs = maxOf(nowMs, message.createdAtEpochMs)
                val nextConv = conv.copy(
                    messages = nextMessages,
                    updatedAtEpochMs = nextUpdatedMs,
                    updatedAtIso = Instant.ofEpochMilli(nextUpdatedMs).toString(),
                )
                target = nextConv
                nextConv
            }
        }
        if (target == null) return@withLock null
        val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
        persistConversations(sorted)
        _conversations.value = sorted
        target
    }

    override suspend fun updateMessageAudioPath(
        conversationId: String,
        messageId: String,
        localAudioPath: String,
        voiceSignature: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            var changed = false
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId) {
                    conv
                } else {
                    conv.copy(
                        messages = conv.messages.map { msg ->
                            if (msg.id == messageId) {
                                changed = true
                                msg.copy(
                                    localAudioPath = localAudioPath,
                                    voiceSignature = voiceSignature ?: msg.voiceSignature,
                                )
                            } else {
                                msg
                            }
                        },
                    )
                }
            }
            if (changed) {
                persistConversations(updated)
                _conversations.value = updated
            }
        }
    }

    override suspend fun updateActiveReference(
        conversationId: String,
        reference: ContextReference?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId) {
                    conv
                } else {
                    changed = true
                    conv.copy(
                        work = conv.work.copy(activeReference = reference),
                        updatedAtEpochMs = nowMs,
                        updatedAtIso = now.toString(),
                    )
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateLockedVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId) {
                    conv
                } else {
                    changed = true
                    val normalizedId = designedVoiceId?.trim()?.takeIf { it.isNotEmpty() }
                    val updatedLeadVoice = conv.lockedVoiceProfile.copy(
                        designedVoiceId = normalizedId,
                        designedVoiceExpiresAtIso = if (normalizedId == null) null else expiresAtIso,
                    )
                    val updatedParticipantVoices = if (conv.lockedParticipantVoiceProfiles.containsKey(conv.creator.id)) {
                        LinkedHashMap(conv.lockedParticipantVoiceProfiles).apply {
                            val existing = get(conv.creator.id)
                            if (existing != null) {
                                put(
                                    conv.creator.id,
                                    existing.copy(
                                        designedVoiceId = normalizedId,
                                        designedVoiceExpiresAtIso = if (normalizedId == null) null else expiresAtIso,
                                    ),
                                )
                            }
                        }
                    } else {
                        conv.lockedParticipantVoiceProfiles
                    }
                    conv.copy(
                        lockedVoiceProfile = updatedLeadVoice,
                        lockedParticipantVoiceProfiles = updatedParticipantVoices,
                        updatedAtEpochMs = nowMs,
                        updatedAtIso = now.toString(),
                    )
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateLockedTranslatorVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                val translatorProfile = conv.lockedTranslatorVoiceProfile
                if (conv.id != conversationId || translatorProfile == null) {
                    conv
                } else {
                    changed = true
                    val normalizedId = designedVoiceId?.trim()?.takeIf { it.isNotEmpty() }
                    conv.copy(
                        lockedTranslatorVoiceProfile = translatorProfile.copy(
                            designedVoiceId = normalizedId,
                            designedVoiceExpiresAtIso = if (normalizedId == null) null else expiresAtIso,
                        ),
                        updatedAtEpochMs = nowMs,
                        updatedAtIso = now.toString(),
                    )
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateLockedForewordVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                val forewordProfile = conv.lockedForewordVoiceProfile
                if (conv.id != conversationId || forewordProfile == null) {
                    conv
                } else {
                    changed = true
                    val normalizedId = designedVoiceId?.trim()?.takeIf { it.isNotEmpty() }
                    conv.copy(
                        lockedForewordVoiceProfile = forewordProfile.copy(
                            designedVoiceId = normalizedId,
                            designedVoiceExpiresAtIso = if (normalizedId == null) null else expiresAtIso,
                        ),
                        updatedAtEpochMs = nowMs,
                        updatedAtIso = now.toString(),
                    )
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateActiveSpeakerPerspective(
        conversationId: String,
        perspective: SpeakerPerspective,
    ) {
        updateActiveEditionSpeaker(
            conversationId = conversationId,
            perspective = perspective,
            coAuthorName = null,
        )
    }

    override suspend fun updateActiveEditionSpeaker(
        conversationId: String,
        perspective: SpeakerPerspective,
        coAuthorName: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId) {
                    conv
                } else {
                    val effective = when {
                        perspective == SpeakerPerspective.TRANSLATOR && !conv.work.isTranslation ->
                            SpeakerPerspective.CREATOR
                        perspective == SpeakerPerspective.FOREWORD && !conv.work.hasForewordAuthor ->
                            SpeakerPerspective.CREATOR
                        else -> perspective
                    }
                    val effectiveCoAuthor = if (effective == SpeakerPerspective.CREATOR) {
                        coAuthorName?.trim()?.takeIf { candidate ->
                            candidate.isNotEmpty() && conv.work.coAuthorNames.any { it.equals(candidate, ignoreCase = true) }
                        }
                    } else {
                        null
                    }
                    if (conv.activeSpeakerPerspective == effective && conv.activeCoAuthorName == effectiveCoAuthor) {
                        conv
                    } else {
                        changed = true
                        conv.copy(
                            activeSpeakerPerspective = effective,
                            activeCoAuthorName = effectiveCoAuthor,
                            updatedAtEpochMs = nowMs,
                            updatedAtIso = now.toString(),
                        )
                    }
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateResponseLanguageOverride(
        conversationId: String,
        mode: ResponseLanguageMode?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId || conv.responseLanguageOverride == mode) {
                    conv
                } else {
                    changed = true
                    conv.copy(
                        responseLanguageOverride = mode,
                        updatedAtEpochMs = nowMs,
                        updatedAtIso = now.toString(),
                    )
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateActiveClubSpeaker(
        conversationId: String,
        speakerCreatorId: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val trimmedId = speakerCreatorId?.trim()?.takeIf { it.isNotEmpty() }
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId) {
                    conv
                } else {
                    val effective = when {
                        !conv.isBookClub -> null
                        trimmedId == null -> null
                        conv.participantById(trimmedId) != null -> trimmedId
                        else -> return@map conv
                    }
                    if (conv.activeClubSpeakerId == effective) {
                        conv
                    } else {
                        changed = true
                        conv.copy(
                            activeClubSpeakerId = effective,
                            updatedAtEpochMs = nowMs,
                            updatedAtIso = now.toString(),
                        )
                    }
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun updateLockedParticipantVoiceProfileDesign(
        conversationId: String,
        creatorId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                val existingProfile = conv.lockedParticipantVoiceProfiles[creatorId]
                if (conv.id != conversationId || existingProfile == null) {
                    conv
                } else {
                    changed = true
                    val normalizedId = designedVoiceId?.trim()?.takeIf { it.isNotEmpty() }
                    val normalizedExpiry = if (normalizedId == null) null else expiresAtIso
                    val updatedProfile = existingProfile.copy(
                        designedVoiceId = normalizedId,
                        designedVoiceExpiresAtIso = normalizedExpiry,
                    )
                    val updatedProfiles = LinkedHashMap(conv.lockedParticipantVoiceProfiles).apply {
                        put(creatorId, updatedProfile)
                    }
                    val updatedLeadVoice = if (conv.creator.id == creatorId) {
                        conv.lockedVoiceProfile.copy(
                            designedVoiceId = normalizedId,
                            designedVoiceExpiresAtIso = normalizedExpiry,
                        )
                    } else {
                        conv.lockedVoiceProfile
                    }
                    conv.copy(
                        lockedVoiceProfile = updatedLeadVoice,
                        lockedParticipantVoiceProfiles = updatedProfiles,
                        updatedAtEpochMs = nowMs,
                        updatedAtIso = now.toString(),
                    )
                }
            }
            if (changed) {
                val sorted = updated.sortedByDescending { it.updatedAtEpochMs }
                persistConversations(sorted)
                _conversations.value = sorted
            }
        }
    }

    override suspend fun deleteConversation(conversationId: String) {
        val cleanId = conversationId.trim()
        if (cleanId.isEmpty()) return
        mutex.withLock {
            ensureHydratedLocked()
            val nowMs = clock().toEpochMilli()
            val updated = _conversations.value.filterNot { it.id == cleanId }
            if (updated.size != _conversations.value.size) {
                persistConversations(updated)
                _conversations.value = updated
            }
            deletedConversations[cleanId] = nowMs
            pruneTombstonesLocked(nowMs)
            persistTombstonesLocked()
        }
    }

    override suspend fun upsertFromCloud(cloudConversations: List<Conversation>) {
        if (cloudConversations.isEmpty()) return
        mutex.withLock {
            ensureHydratedLocked()
            val mergeResult = SyncMergeEngine.mergeConversations(
                local = _conversations.value,
                remote = cloudConversations,
                deletedTombstones = deletedConversations,
            )
            var tombstonesChanged = false
            for (id in mergeResult.tombstonesToClear) {
                if (deletedConversations.remove(id) != null) {
                    tombstonesChanged = true
                }
            }
            if (tombstonesChanged) {
                persistTombstonesLocked()
            }
            if (mergeResult.mergedLocal != _conversations.value) {
                persistConversations(mergeResult.mergedLocal)
                _conversations.value = mergeResult.mergedLocal
            }
        }
    }

    override suspend fun saveReference(reference: SavedReference) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val stamped = reference.copy(
                savedAtEpochMs = if (reference.savedAtEpochMs > 0L) reference.savedAtEpochMs else now.toEpochMilli(),
                updatedAtIso = reference.updatedAtIso.trim().ifEmpty { now.toString() },
            )
            val updated = sortReferences(
                listOf(stamped) + _savedReferences.value.filterNot { it.id == stamped.id },
            )
            persistReferences(updated)
            _savedReferences.value = updated
            if (deletedReferences.remove(stamped.id) != null) {
                persistTombstonesLocked()
            }
        }
    }

    override suspend fun updateSavedReference(reference: SavedReference) {
        mutex.withLock {
            ensureHydratedLocked()
            val now = clock()
            val existing = _savedReferences.value.firstOrNull { it.id == reference.id }
            val preservedSavedAt = when {
                existing != null && existing.savedAtEpochMs > 0L -> existing.savedAtEpochMs
                reference.savedAtEpochMs > 0L -> reference.savedAtEpochMs
                else -> now.toEpochMilli()
            }
            val stamped = reference.copy(
                savedAtEpochMs = preservedSavedAt,
                updatedAtIso = now.toString(),
            )
            val updated = sortReferences(
                listOf(stamped) + _savedReferences.value.filterNot { it.id == stamped.id },
            )
            persistReferences(updated)
            _savedReferences.value = updated
            if (deletedReferences.remove(stamped.id) != null) {
                persistTombstonesLocked()
            }
        }
    }

    override suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>) {
        if (cloudReferences.isEmpty()) return
        mutex.withLock {
            ensureHydratedLocked()
            val mergeResult = SyncMergeEngine.mergeSavedReferencesDetailed(
                local = _savedReferences.value,
                remote = cloudReferences,
                deletedTombstones = deletedReferences,
            )
            var tombstonesChanged = false
            for (id in mergeResult.tombstonesToClear) {
                if (deletedReferences.remove(id) != null) {
                    tombstonesChanged = true
                }
            }
            if (tombstonesChanged) {
                persistTombstonesLocked()
            }
            if (mergeResult.merged != _savedReferences.value) {
                persistReferences(mergeResult.merged)
                _savedReferences.value = mergeResult.merged
            }
        }
    }

    override suspend fun deleteSavedReference(referenceId: String) {
        val cleanId = referenceId.trim()
        if (cleanId.isEmpty()) return
        mutex.withLock {
            ensureHydratedLocked()
            val nowMs = clock().toEpochMilli()
            val updated = _savedReferences.value.filterNot { it.id == cleanId }
            if (updated.size != _savedReferences.value.size) {
                persistReferences(updated)
                _savedReferences.value = updated
            }
            deletedReferences[cleanId] = nowMs
            pruneTombstonesLocked(nowMs)
            persistTombstonesLocked()
        }
    }

    override suspend fun deletedConversationTombstones(): Map<String, Long> = mutex.withLock {
        ensureHydratedLocked()
        if (pruneTombstonesLocked(clock().toEpochMilli())) {
            persistTombstonesLocked()
        }
        LinkedHashMap(deletedConversations)
    }

    override suspend fun deletedReferenceTombstones(): Map<String, Long> = mutex.withLock {
        ensureHydratedLocked()
        if (pruneTombstonesLocked(clock().toEpochMilli())) {
            persistTombstonesLocked()
        }
        LinkedHashMap(deletedReferences)
    }

    override suspend fun clearConversationTombstone(conversationId: String) {
        val cleanId = conversationId.trim()
        if (cleanId.isEmpty()) return
        mutex.withLock {
            ensureHydratedLocked()
            if (deletedConversations.remove(cleanId) != null) {
                persistTombstonesLocked()
            }
        }
    }

    override suspend fun clearReferenceTombstone(referenceId: String) {
        val cleanId = referenceId.trim()
        if (cleanId.isEmpty()) return
        mutex.withLock {
            ensureHydratedLocked()
            if (deletedReferences.remove(cleanId) != null) {
                persistTombstonesLocked()
            }
        }
    }

    private data class HydratedSnapshot(
        val conversations: List<Conversation>,
        val references: List<SavedReference>,
        val tombstones: DeletionTombstones,
    )

    private suspend fun ensureHydratedLocked() {
        if (isHydrated) return
        val loaded = withContext(ioDispatcher) {
            HydratedSnapshot(
                conversations = loadConversationsFromDisk(),
                references = loadReferencesFromDisk(),
                tombstones = loadTombstonesFromDisk(),
            )
        }
        _conversations.value = loaded.conversations
        _savedReferences.value = loaded.references
        deletedConversations = LinkedHashMap(loaded.tombstones.deletedConversations)
        deletedReferences = LinkedHashMap(loaded.tombstones.deletedReferences)
        isHydrated = true
    }

    private fun pruneTombstonesLocked(nowMs: Long): Boolean {
        val convPruned = pruneTombstoneMap(deletedConversations, nowMs)
        val refPruned = pruneTombstoneMap(deletedReferences, nowMs)
        return convPruned || refPruned
    }

    private fun pruneTombstoneMap(map: MutableMap<String, Long>, nowMs: Long): Boolean {
        if (map.isEmpty()) return false
        var changed = false
        if (nowMs > tombstoneRetentionMs) {
            val cutoffMs = nowMs - tombstoneRetentionMs
            val iter = map.entries.iterator()
            while (iter.hasNext()) {
                if (iter.next().value < cutoffMs) {
                    iter.remove()
                    changed = true
                }
            }
        }
        if (map.size > maxTombstonesPerType) {
            val kept = map.entries
                .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
                .take(maxTombstonesPerType)
            map.clear()
            for ((k, v) in kept) {
                map[k] = v
            }
            changed = true
        }
        return changed
    }

    private fun sortReferences(references: List<SavedReference>): List<SavedReference> =
        references.sortedWith(
            compareByDescending<SavedReference> { SyncMergeEngine.effectiveReferenceUpdatedEpochMs(it) }
                .thenByDescending { it.savedAtEpochMs }
                .thenBy { it.id },
        )

    private fun loadConversationsFromDisk(): List<Conversation> {
        val file = conversationsFile
        if (!file.isFile) return emptyList()
        return try {
            json.decodeFromString<List<Conversation>>(file.readText(Charsets.UTF_8))
                .sortedByDescending { it.updatedAtEpochMs }
        } catch (_: Exception) {
            quarantineCorruptFile(file)
            emptyList()
        }
    }

    private fun loadReferencesFromDisk(): List<SavedReference> {
        val file = referencesFile
        if (!file.isFile) return emptyList()
        return try {
            sortReferences(json.decodeFromString<List<SavedReference>>(file.readText(Charsets.UTF_8)))
        } catch (_: Exception) {
            quarantineCorruptFile(file)
            emptyList()
        }
    }

    private fun loadTombstonesFromDisk(): DeletionTombstones {
        val file = tombstonesFile
        if (!file.isFile) return DeletionTombstones()
        return try {
            json.decodeFromString<DeletionTombstones>(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            quarantineCorruptFile(file)
            DeletionTombstones()
        }
    }

    private fun quarantineCorruptFile(file: File): File? {
        if (!file.isFile) return null
        val epochMs = clock().toEpochMilli()
        val parent = file.parentFile ?: storageDir
        var backup = File(parent, "${file.name}.corrupt.$epochMs.bak")
        var suffix = 1
        while (backup.exists()) {
            backup = File(parent, "${file.name}.corrupt.${epochMs}_$suffix.bak")
            suffix += 1
        }
        return runCatching {
            try {
                Files.move(
                    file.toPath(),
                    backup.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    file.toPath(),
                    backup.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            backup
        }.getOrNull()
    }

    private suspend fun persistConversations(conversations: List<Conversation>) {
        val payload = json.encodeToString(conversations)
        withContext(ioDispatcher) {
            writeAtomically(conversationsFile, payload)
        }
    }

    private suspend fun persistReferences(references: List<SavedReference>) {
        val payload = json.encodeToString(references)
        withContext(ioDispatcher) {
            writeAtomically(referencesFile, payload)
        }
    }

    private suspend fun persistTombstonesLocked() {
        val payload = json.encodeToString(
            DeletionTombstones(
                deletedConversations = LinkedHashMap(deletedConversations),
                deletedReferences = LinkedHashMap(deletedReferences),
            ),
        )
        withContext(ioDispatcher) {
            writeAtomically(tombstonesFile, payload)
        }
    }

    private fun writeAtomically(target: File, content: String) {
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
        val tmpFile = File(storageDir, "${target.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tmpFile).use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    companion object {
        const val DEFAULT_STORAGE_DIR_NAME: String = "memories_store"
        const val CONVERSATIONS_FILE_NAME: String = "conversations.json"
        const val SAVED_REFERENCES_FILE_NAME: String = "saved_references.json"
        const val TOMBSTONES_FILE_NAME: String = "tombstones.json"
        const val DEFAULT_MAX_TOMBSTONES_PER_TYPE: Int = 500
        const val DEFAULT_TOMBSTONE_RETENTION_MS: Long = 90L * 24L * 60L * 60L * 1000L
    }
}
