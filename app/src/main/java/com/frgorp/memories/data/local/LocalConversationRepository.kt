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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID

/**
 * Local-first atomic JSON implementation of [ConversationRepository] backed by files under
 * [storageDir] (`context.filesDir/memories_store` by default) and serialized via a coroutine [Mutex].
 */
class LocalConversationRepository(
    private val storageDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Instant = { Instant.now() },
) : ConversationRepository {

    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        clock: () -> Instant = { Instant.now() },
    ) : this(
        storageDir = File(context.applicationContext.filesDir, DEFAULT_STORAGE_DIR_NAME),
        ioDispatcher = ioDispatcher,
        clock = clock,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()

    private val conversationsFile: File
        get() = File(storageDir, CONVERSATIONS_FILE_NAME)

    private val referencesFile: File
        get() = File(storageDir, SAVED_REFERENCES_FILE_NAME)

    private val _conversations = MutableStateFlow(loadConversationsFromDisk())
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _savedReferences = MutableStateFlow(loadReferencesFromDisk())
    override val savedReferences: StateFlow<List<SavedReference>> = _savedReferences.asStateFlow()

    override fun observeConversation(conversationId: String): Flow<Conversation?> =
        conversations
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
    ): Conversation = mutex.withLock {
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
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
        )
        val updated = (listOf(conversation) + _conversations.value.filterNot { it.id == conversationId })
            .sortedByDescending { it.updatedAtEpochMs }
        persistConversations(updated)
        _conversations.value = updated
        conversation
    }

    override suspend fun createBookClubConversation(
        work: WorkContext,
        participants: List<CreatorPersona>,
        lockedParticipantVoiceProfiles: Map<String, VoiceProfile>,
        title: String,
        conversationId: String,
    ): Conversation = mutex.withLock {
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
        val effectiveTitle = title.trim().ifEmpty { "Book Club — ${work.title}" }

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
        conversation
    }

    override suspend fun appendMessage(
        conversationId: String,
        message: ChatMessage,
    ): Conversation? = mutex.withLock {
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

    override suspend fun updateActiveSpeakerPerspective(
        conversationId: String,
        perspective: SpeakerPerspective,
    ) {
        mutex.withLock {
            val now = clock()
            val nowMs = now.toEpochMilli()
            var changed = false
            val updated = _conversations.value.map { conv ->
                if (conv.id != conversationId) {
                    conv
                } else {
                    val effective = if (perspective == SpeakerPerspective.TRANSLATOR && !conv.work.isTranslation) {
                        SpeakerPerspective.CREATOR
                    } else {
                        perspective
                    }
                    if (conv.activeSpeakerPerspective == effective) {
                        conv
                    } else {
                        changed = true
                        conv.copy(
                            activeSpeakerPerspective = effective,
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
        mutex.withLock {
            val updated = _conversations.value.filterNot { it.id == conversationId }
            if (updated.size != _conversations.value.size) {
                persistConversations(updated)
                _conversations.value = updated
            }
        }
    }

    override suspend fun upsertFromCloud(cloudConversations: List<Conversation>) {
        if (cloudConversations.isEmpty()) return
        mutex.withLock {
            val merged = SyncMergeEngine.mergeConversations(
                local = _conversations.value,
                remote = cloudConversations,
            ).mergedLocal
            persistConversations(merged)
            _conversations.value = merged
        }
    }

    override suspend fun saveReference(reference: SavedReference) {
        mutex.withLock {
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
        }
    }

    override suspend fun updateSavedReference(reference: SavedReference) {
        mutex.withLock {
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
        }
    }

    override suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>) {
        if (cloudReferences.isEmpty()) return
        mutex.withLock {
            val merged = SyncMergeEngine.mergeSavedReferences(
                local = _savedReferences.value,
                remote = cloudReferences,
            )
            persistReferences(merged)
            _savedReferences.value = merged
        }
    }

    override suspend fun deleteSavedReference(referenceId: String) {
        mutex.withLock {
            val updated = _savedReferences.value.filterNot { it.id == referenceId }
            if (updated.size != _savedReferences.value.size) {
                persistReferences(updated)
                _savedReferences.value = updated
            }
        }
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
        return runCatching {
            json.decodeFromString<List<Conversation>>(file.readText(Charsets.UTF_8))
                .sortedByDescending { it.updatedAtEpochMs }
        }.getOrDefault(emptyList())
    }

    private fun loadReferencesFromDisk(): List<SavedReference> {
        val file = referencesFile
        if (!file.isFile) return emptyList()
        return runCatching {
            sortReferences(json.decodeFromString<List<SavedReference>>(file.readText(Charsets.UTF_8)))
        }.getOrDefault(emptyList())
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
    }
}
