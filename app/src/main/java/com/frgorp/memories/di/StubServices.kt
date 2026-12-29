package com.frgorp.memories.di

import com.frgorp.memories.domain.AudioPlayer
import com.frgorp.memories.domain.CloudSyncService
import com.frgorp.memories.domain.ConversationRepository
import com.frgorp.memories.domain.CreatorChatService
import com.frgorp.memories.domain.CreatorReply
import com.frgorp.memories.domain.DesignedVoiceResult
import com.frgorp.memories.domain.GeminiTtsService
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.domain.VoiceRecognizer
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.SynthesizedAudio
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/**
 * Minimal Phase 1 placeholder implementations wired into [DefaultAppContainer] until
 * Wave 2 layers (`data/gemini`, `data/audio`, `data/firebase`, `data/local`) are integrated.
 */
internal class StubCreatorChatService : CreatorChatService {
    override suspend fun generateCreatorReply(
        conversation: Conversation,
        userMessage: String,
        contextReference: ContextReference?,
        apiKey: String,
        chatModel: String,
        strictPrimarySourceMode: Boolean,
    ): Result<CreatorReply> = Result.failure(
        MemoriesException.ApiError(
            statusCode = 501,
            message = "Gemini chat client not yet wired (Phase 1 scaffold).",
            isRetryable = false,
        ),
    )

    override fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
    ): String = "Primary-source persona prompt placeholder for ${creator.name} (${work.title})."
}

internal class StubGeminiTtsService : GeminiTtsService {
    override suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<SynthesizedAudio> = Result.failure(
        MemoriesException.AudioSynthesisError(
            message = "Gemini TTS client not yet wired (Phase 1 scaffold).",
            isRetryable = false,
        ),
    )

    override suspend fun designPromptedVoice(
        creator: CreatorPersona,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<DesignedVoiceResult> = Result.failure(
        MemoriesException.AudioSynthesisError(
            message = "Gemini voice design client not yet wired (Phase 1 scaffold).",
            isRetryable = false,
        ),
    )

    override fun buildStyleDirective(voiceProfile: VoiceProfile): String = voiceProfile.accentDirective
}

internal class StubAudioPlayer : AudioPlayer {
    private val _state = MutableStateFlow<SpeechAudioState>(SpeechAudioState.Idle)
    override val state: StateFlow<SpeechAudioState> = _state.asStateFlow()

    override suspend fun play(messageId: String, audio: SynthesizedAudio): Result<Unit> =
        Result.failure(MemoriesException.AudioPlaybackError("Audio engine not yet wired (Phase 1 scaffold)."))

    override suspend fun playFile(messageId: String, filePath: String, voiceName: String): Result<Unit> =
        Result.failure(MemoriesException.AudioPlaybackError("Audio engine not yet wired (Phase 1 scaffold)."))

    override fun pause() = Unit
    override fun resume() = Unit
    override fun stop() {
        _state.value = SpeechAudioState.Idle
    }
    override fun release() {
        _state.value = SpeechAudioState.Idle
    }
}

internal class StubVoiceRecognizer : VoiceRecognizer {
    private val _state = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    override val state: StateFlow<VoiceInputState> = _state.asStateFlow()
    override val isAvailable: Boolean = false

    override fun startListening(localeTag: String) {
        _state.value = VoiceInputState.Error("Voice recognizer not yet wired (Phase 1 scaffold).")
    }

    override fun stopListening() {
        _state.value = VoiceInputState.Idle
    }

    override fun cancel() {
        _state.value = VoiceInputState.Idle
    }

    override fun release() {
        _state.value = VoiceInputState.Idle
    }
}

internal class InMemorySettingsRepository(
    private val defaultApiKey: String,
    private val defaultFirebaseConfig: FirebaseConfig,
) : SettingsRepository {
    private val _settings = MutableStateFlow(AppSettings(geminiApiKey = defaultApiKey))
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _effectiveFirebaseConfig = MutableStateFlow(defaultFirebaseConfig)
    override val effectiveFirebaseConfig: StateFlow<FirebaseConfig> = _effectiveFirebaseConfig.asStateFlow()

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        var updated = _settings.value
        _settings.update { current ->
            updated = transform(current)
            updated
        }
        _effectiveFirebaseConfig.value = updated.firebaseConfigOverride ?: defaultFirebaseConfig
        return updated
    }

    override suspend fun updateGeminiApiKey(apiKey: String) {
        updateSettings { it.copy(geminiApiKey = apiKey.trim()) }
    }

    override suspend fun updateFirebaseConfigOverride(config: FirebaseConfig?) {
        updateSettings { it.copy(firebaseConfigOverride = config) }
    }

    override suspend fun mergeCloudSettings(cloudSettings: SyncableSettings): AppSettings =
        updateSettings { it.applySyncableSettings(cloudSettings) }

    override suspend fun resetToDefaults(preserveApiKey: Boolean) {
        updateSettings { current ->
            AppSettings(
                geminiApiKey = if (preserveApiKey) current.geminiApiKey else defaultApiKey,
            )
        }
    }
}

internal class InMemoryConversationRepository : ConversationRepository {
    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _savedReferences = MutableStateFlow<List<SavedReference>>(emptyList())
    override val savedReferences: StateFlow<List<SavedReference>> = _savedReferences.asStateFlow()

    override fun observeConversation(conversationId: String): Flow<Conversation?> =
        _conversations.map { list -> list.firstOrNull { it.id == conversationId } }

    override suspend fun createConversation(
        creator: CreatorPersona,
        work: WorkContext,
        lockedVoiceProfile: VoiceProfile,
        title: String,
        conversationId: String,
    ): Conversation {
        val now = System.currentTimeMillis()
        val conversation = Conversation(
            id = conversationId,
            title = title,
            creator = creator,
            work = work,
            lockedVoiceProfile = lockedVoiceProfile,
            messages = emptyList(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            updatedAtIso = Instant.ofEpochMilli(now).toString(),
        )
        _conversations.update { listOf(conversation) + it.filterNot { existing -> existing.id == conversationId } }
        return conversation
    }

    override suspend fun appendMessage(conversationId: String, message: ChatMessage): Conversation? {
        val now = System.currentTimeMillis()
        var result: Conversation? = null
        _conversations.update { list ->
            list.map { conversation ->
                if (conversation.id == conversationId) {
                    val updated = conversation.copy(
                        messages = conversation.messages + message,
                        updatedAtEpochMs = now,
                        updatedAtIso = Instant.ofEpochMilli(now).toString(),
                    )
                    result = updated
                    updated
                } else {
                    conversation
                }
            }
        }
        return result
    }

    override suspend fun updateMessageAudioPath(
        conversationId: String,
        messageId: String,
        localAudioPath: String,
        voiceSignature: String?,
    ) {
        _conversations.update { list ->
            list.map { conversation ->
                if (conversation.id != conversationId) {
                    conversation
                } else {
                    conversation.copy(
                        messages = conversation.messages.map { msg ->
                            if (msg.id == messageId) {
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
        }
    }

    override suspend fun updateActiveReference(
        conversationId: String,
        reference: ContextReference?,
    ) {
        val now = System.currentTimeMillis()
        _conversations.update { list ->
            list.map { conversation ->
                if (conversation.id != conversationId) {
                    conversation
                } else {
                    conversation.copy(
                        work = conversation.work.copy(activeReference = reference),
                        updatedAtEpochMs = now,
                        updatedAtIso = Instant.ofEpochMilli(now).toString(),
                    )
                }
            }
        }
    }

    override suspend fun updateLockedVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        val now = System.currentTimeMillis()
        _conversations.update { list ->
            list.map { conversation ->
                if (conversation.id != conversationId) {
                    conversation
                } else {
                    conversation.copy(
                        lockedVoiceProfile = conversation.lockedVoiceProfile.copy(
                            designedVoiceId = designedVoiceId,
                            designedVoiceExpiresAtIso = if (designedVoiceId == null) null else expiresAtIso,
                        ),
                        updatedAtEpochMs = now,
                        updatedAtIso = Instant.ofEpochMilli(now).toString(),
                    )
                }
            }
        }
    }

    override suspend fun deleteConversation(conversationId: String) {
        _conversations.update { list -> list.filterNot { it.id == conversationId } }
    }

    override suspend fun upsertFromCloud(cloudConversations: List<Conversation>) {
        _conversations.update { local ->
            val localById = local.associateBy { it.id }
            val merged = LinkedHashMap<String, Conversation>(localById)
            for (remote in cloudConversations) {
                merged[remote.id] = remote.restoreLocalAudioPathsFrom(localById[remote.id])
            }
            merged.values.sortedByDescending { it.updatedAtEpochMs }
        }
    }

    override suspend fun saveReference(reference: SavedReference) {
        _savedReferences.update { list ->
            (listOf(reference) + list.filterNot { it.id == reference.id })
                .sortedByDescending { it.savedAtEpochMs }
        }
    }

    override suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>) {
        _savedReferences.update { local ->
            val merged = LinkedHashMap<String, SavedReference>(local.associateBy { it.id })
            for (remote in cloudReferences) {
                merged[remote.id] = remote
            }
            merged.values.sortedByDescending { it.savedAtEpochMs }
        }
    }

    override suspend fun deleteSavedReference(referenceId: String) {
        _savedReferences.update { list -> list.filterNot { it.id == referenceId } }
    }
}

internal class NoOpCloudSyncService(
    initialConfig: FirebaseConfig,
) : CloudSyncService {
    private var config: FirebaseConfig = initialConfig

    private val _authUser = MutableStateFlow<AuthUser?>(null)
    override val authUser: StateFlow<AuthUser?> = _authUser.asStateFlow()

    private val _syncStatus = MutableStateFlow<SyncStatus>(
        if (initialConfig.isConfigured) SyncStatus.SignedOut else SyncStatus.Disabled,
    )
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    override val isConfigured: Boolean
        get() = config.isConfigured

    override fun reconfigure(config: FirebaseConfig) {
        this.config = config
        _syncStatus.value = if (config.isConfigured) SyncStatus.SignedOut else SyncStatus.Disabled
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUser> =
        Result.failure(MemoriesException.FirebaseNotConfigured())

    override suspend fun signInAnonymously(): Result<AuthUser> =
        Result.failure(MemoriesException.FirebaseNotConfigured())

    override suspend fun signOut() {
        _authUser.value = null
        _syncStatus.value = if (config.isConfigured) SyncStatus.SignedOut else SyncStatus.Disabled
    }

    override suspend fun syncSettings(localSettings: AppSettings): Result<SyncableSettings> =
        Result.success(localSettings.toSyncableSettings())

    override suspend fun syncConversations(localConversations: List<Conversation>): Result<List<Conversation>> =
        Result.success(localConversations)

    override suspend fun syncSavedReferences(localReferences: List<SavedReference>): Result<List<SavedReference>> =
        Result.success(localReferences)

    override suspend fun syncAll(): Result<Unit> = Result.success(Unit)
}
