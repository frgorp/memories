package com.frgorp.memories.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.frgorp.memories.di.AppContainer
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.CreatorResearchProfile
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.GeminiVoiceCatalog
import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.WorkAutocompleteSuggestion
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

/**
 * Bibliographic lookup state for scanned or manually entered book ISBNs.
 */
sealed interface IsbnLookupUiState {
    data object Idle : IsbnLookupUiState
    data class Loading(val isbn: String) : IsbnLookupUiState
    data class Found(val metadata: IsbnBookMetadata) : IsbnLookupUiState
    data class NotFound(val isbn: String, val message: String) : IsbnLookupUiState
}

/**
 * Keyless biographical & voice-casting research state for an author or director being entered.
 */
sealed interface CreatorResearchUiState {
    data object Idle : CreatorResearchUiState
    data class Loading(val creatorName: String) : CreatorResearchUiState
    data class Found(val queryName: String, val profile: CreatorResearchProfile) : CreatorResearchUiState
}

/**
 * One-shot prefill payload opening `+ New Work` in Book mode after scanning a non-curated ISBN.
 */
data class CustomWorkPrefill(
    val isbn: String = "",
    val requestToken: Long = 0L,
)

/**
 * Draft payload for creating or editing a Reading or Viewing Note ([SavedReference]).
 */
data class NoteDraftRequest(
    val existingId: String? = null,
    val workType: WorkType = WorkType.BOOK,
    val workTitle: String,
    val creatorName: String = "",
    val isbn: String = "",
    val sectionOrScene: String = "",
    val pageOrTimestamp: String = "",
    val excerptOrPlotline: String = "",
    val personalReflection: String = "",
)

/**
 * Draft payload for convening a Historical Figures Book Club roundtable around any Book or Film.
 */
data class BookClubSetupRequest(
    val work: WorkContext,
    val participants: List<CreatorPersona>,
    val title: String = "",
    val initialReference: ContextReference? = null,
    val responseLanguageOverride: ResponseLanguageMode? = null,
    val manuallySelectedGenderParticipantIds: Set<String> = emptySet(),
)

/**
 * Live queue state for sequential multi-voice Gemini TTS playback across Book Club turns.
 */
data class AudioQueueUiState(
    val activeConversationId: String? = null,
    val totalCount: Int = 0,
    val currentIndex: Int = 0,
    val currentMessageId: String? = null,
    val currentSpeakerName: String = "",
    val nextSpeakerName: String? = null,
    val isQueueActive: Boolean = false,
) {
    val hasNext: Boolean
        get() = isQueueActive && nextSpeakerName != null && currentIndex + 1 < totalCount
}

/**
 * Immutable UDF state rendered by [MemoriesApp] and its stateless screen composables.
 */
data class MemoriesUiState(
    val destination: MemoriesDestination = MemoriesDestination.Library,
    val libraryFilter: LibraryFilter = LibraryFilter.ALL,
    val libraryIsbnQuery: String = "",
    val conversations: List<Conversation> = emptyList(),
    val savedReferences: List<SavedReference> = emptyList(),
    val activeConversation: Conversation? = null,
    val settings: AppSettings = AppSettings(),
    val effectiveFirebaseConfig: FirebaseConfig = FirebaseConfig(),
    val isFirebaseConfigured: Boolean = false,
    val authUser: AuthUser? = null,
    val syncStatus: SyncStatus = SyncStatus.Disabled,
    val audioState: SpeechAudioState = SpeechAudioState.Idle,
    val audioQueueState: AudioQueueUiState = AudioQueueUiState(),
    val voiceInputState: VoiceInputState = VoiceInputState.Idle,
    val isVoiceRecognizerAvailable: Boolean = false,
    val composerText: String = "",
    val isGeneratingReply: Boolean = false,
    val pendingClubTargetIds: List<String> = emptyList(),
    val isDesigningVoice: Boolean = false,
    val pendingCustomWorkPrefill: CustomWorkPrefill? = null,
    val isbnLookupState: IsbnLookupUiState = IsbnLookupUiState.Idle,
    val workAutocompleteSuggestions: List<WorkAutocompleteSuggestion> = emptyList(),
    val isSearchingWorkAutocomplete: Boolean = false,
    val activeBookClubSeatSearchIndex: Int? = null,
    val figureAutocompleteSuggestions: List<CreatorResearchProfile> = emptyList(),
    val isSearchingFigureAutocomplete: Boolean = false,
    val creatorResearchState: CreatorResearchUiState = CreatorResearchUiState.Idle,
    val chatError: String? = null,
    val chatErrorRequiresSettings: Boolean = false,
    val hasEffectiveGeminiApiKey: Boolean = false,
    val returnToChatConversationId: String? = null,
    val infoMessage: String? = null,
    val authError: String? = null,
    val isAuthBusy: Boolean = false,
)

/**
 * Draft payload submitted from the "+ New Book or Movie" dialog.
 */
data class CustomWorkRequest(
    val workType: WorkType,
    val workTitle: String,
    val creatorName: String,
    val eraAndOrigin: String = "",
    val yearOrEra: String = "",
    val mediumSpecificNotes: String = "",
    val primarySourcesRaw: String = "",
    val isbn: String = "",
    val editionLabel: String = "",
    val originalLanguage: String = "",
    val translatorName: String = "",
    val translatorNotes: String = "",
    val coAuthorNames: List<String> = emptyList(),
    val forewordAuthorName: String = "",
    val forewordRoleLabel: String = "Foreword",
    val forewordNotes: String = "",
    val voiceGender: VoiceGender = VoiceGender.MALE,
    val preferredVoiceName: String? = null,
    val userSelectedVoiceManually: Boolean = false,
    val accentHint: String = "",
    val initialSectionOrScene: String = "",
    val initialPageOrTimestamp: String = "",
    val initialExcerptOrPlotline: String = "",
    val responseLanguageOverride: ResponseLanguageMode? = null,
    val coverImageUrl: String = "",
)

private data class LocalTransientState(
    val destination: MemoriesDestination = MemoriesDestination.Library,
    val libraryFilter: LibraryFilter = LibraryFilter.ALL,
    val libraryIsbnQuery: String = "",
    val composerDraftsByConversation: Map<String, String> = emptyMap(),
    val generatingConversationId: String? = null,
    val generatingConversationIds: Set<String> = emptySet(),
    val pendingClubTargetsByConversation: Map<String, List<String>> = emptyMap(),
    val isDesigningVoice: Boolean = false,
    val pendingCustomWorkPrefill: CustomWorkPrefill? = null,
    val isbnLookupState: IsbnLookupUiState = IsbnLookupUiState.Idle,
    val workAutocompleteSuggestions: List<WorkAutocompleteSuggestion> = emptyList(),
    val isSearchingWorkAutocomplete: Boolean = false,
    val activeBookClubSeatSearchIndex: Int? = null,
    val figureAutocompleteSuggestions: List<CreatorResearchProfile> = emptyList(),
    val isSearchingFigureAutocomplete: Boolean = false,
    val creatorResearchState: CreatorResearchUiState = CreatorResearchUiState.Idle,
    val chatError: String? = null,
    val chatErrorConversationId: String? = null,
    val chatErrorRequiresSettings: Boolean = false,
    val settingsReturnConversationId: String? = null,
    val infoMessage: String? = null,
    val authError: String? = null,
    val isAuthBusy: Boolean = false,
    val localAudioOverride: SpeechAudioState? = null,
    val audioQueueState: AudioQueueUiState = AudioQueueUiState(),
    val localVoiceError: VoiceInputState.Error? = null,
)

class MemoriesViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val initialTransient = restoreTransientState(savedStateHandle)
    private val transient = MutableStateFlow(initialTransient)
    private var activeConversationStartJob: Job? = null
    private var activeChatJob: Job? = null
    private val activeChatJobs = mutableMapOf<String, Job>()
    private val activeChatJobTokens = mutableMapOf<String, Long>()
    private var nextChatJobToken: Long = 0L
    private val lastFailedClubTargetsByConversation = mutableMapOf<String, List<String>>()
    private var activeTtsJob: Job? = null
    private var currentQueueItemJob: Job? = null
    private var activeAudioConversationId: String? = null
    private var audioQueueGeneration: Long = 0L
    private var skipCurrentQueueItemRequested: Boolean = false
    private var activeIsbnLookupJob: Job? = null
    private var activeWorkAutocompleteJob: Job? = null
    private var activeFigureAutocompleteJob: Job? = null
    private var activeCreatorResearchJob: Job? = null
    private var lastHandledVoiceFinalKey: String? = null

    private fun updateTransient(transform: (LocalTransientState) -> LocalTransientState) {
        var previousState = transient.value
        var nextState = transient.value
        transient.update { current ->
            previousState = current
            transform(current).also { nextState = it }
        }
        if (
            previousState.destination != nextState.destination ||
            previousState.settingsReturnConversationId != nextState.settingsReturnConversationId ||
            previousState.libraryFilter != nextState.libraryFilter ||
            previousState.libraryIsbnQuery != nextState.libraryIsbnQuery ||
            previousState.composerDraftsByConversation != nextState.composerDraftsByConversation
        ) {
            persistToSavedState(nextState)
        }
    }

    private fun persistToSavedState(state: LocalTransientState) {
        when (val dest = state.destination) {
            MemoriesDestination.Library -> {
                savedStateHandle[KEY_DESTINATION_TYPE] = DEST_LIBRARY
                savedStateHandle[KEY_DESTINATION_CONVERSATION_ID] = null
            }
            MemoriesDestination.BookClub -> {
                savedStateHandle[KEY_DESTINATION_TYPE] = DEST_BOOK_CLUB
                savedStateHandle[KEY_DESTINATION_CONVERSATION_ID] = null
            }
            MemoriesDestination.Settings -> {
                savedStateHandle[KEY_DESTINATION_TYPE] = DEST_SETTINGS
                savedStateHandle[KEY_DESTINATION_CONVERSATION_ID] = null
            }
            is MemoriesDestination.Chat -> {
                savedStateHandle[KEY_DESTINATION_TYPE] = DEST_CHAT
                savedStateHandle[KEY_DESTINATION_CONVERSATION_ID] = dest.conversationId
            }
        }
        savedStateHandle[KEY_RETURN_TO_CHAT_ID] = state.settingsReturnConversationId
        savedStateHandle[KEY_LIBRARY_FILTER] = state.libraryFilter.name
        savedStateHandle[KEY_LIBRARY_ISBN_QUERY] = state.libraryIsbnQuery
        val activeChatId = (state.destination as? MemoriesDestination.Chat)?.conversationId
        savedStateHandle[KEY_COMPOSER_TEXT] = if (activeChatId != null) {
            state.composerDraftsByConversation[activeChatId].orEmpty()
        } else {
            ""
        }
        savedStateHandle[KEY_COMPOSER_DRAFTS_JSON] = if (state.composerDraftsByConversation.isEmpty()) {
            ""
        } else {
            STATE_JSON.encodeToString(state.composerDraftsByConversation)
        }
    }

    private val coreFlows = combine(
        container.conversationRepository.conversations,
        container.conversationRepository.savedReferences,
        container.settingsRepository.settings,
        container.settingsRepository.effectiveFirebaseConfig,
        transient,
    ) { conversations, savedReferences, settings, firebaseConfig, local ->
        CoreSnapshot(conversations, savedReferences, settings, firebaseConfig, local)
    }

    private val liveServiceFlows = combine(
        container.cloudSyncService.authUser,
        container.cloudSyncService.syncStatus,
        container.audioPlayer.state,
        container.voiceRecognizer.state,
    ) { authUser, syncStatus, audioState, voiceState ->
        ServiceSnapshot(authUser, syncStatus, audioState, voiceState)
    }

    val uiState: StateFlow<MemoriesUiState> = combine(
        coreFlows,
        liveServiceFlows,
    ) { core, services ->
        val activeDestChatId = (core.local.destination as? MemoriesDestination.Chat)?.conversationId
        val activeConv = activeDestChatId?.let { chatId ->
            core.conversations.firstOrNull { it.id == chatId }
        }
        val activeConvId = activeConv?.id
        val isGeneratingForActive = activeConvId != null && (
            activeConvId in core.local.generatingConversationIds ||
                core.local.generatingConversationId == activeConvId
            )
        val pendingClubTargetsForActive = if (isGeneratingForActive) {
            core.local.pendingClubTargetsByConversation[activeConvId].orEmpty()
        } else {
            emptyList()
        }
        val hasEffectiveApiKey = core.settings.geminiApiKey
            .ifBlank { container.defaultGeminiApiKey }
            .isNotBlank()
        val isChatErrorForActive = activeConvId != null && (
            core.local.chatErrorConversationId == null ||
                core.local.chatErrorConversationId == activeConvId
            )
        val activeChatError = if (isChatErrorForActive) core.local.chatError else null
        val activeChatErrorRequiresSettings =
            isChatErrorForActive && !activeChatError.isNullOrBlank() && core.local.chatErrorRequiresSettings
        val activeComposerText = if (activeDestChatId != null) {
            core.local.composerDraftsByConversation[activeDestChatId].orEmpty()
        } else {
            ""
        }
        val validReturnToChatId = core.local.settingsReturnConversationId?.takeIf { retId ->
            core.conversations.any { it.id == retId }
        }
        val effectiveAudioState = core.local.localAudioOverride ?: services.audioState
        val effectiveVoiceState = core.local.localVoiceError ?: services.voiceState

        MemoriesUiState(
            destination = core.local.destination,
            libraryFilter = core.local.libraryFilter,
            libraryIsbnQuery = core.local.libraryIsbnQuery,
            conversations = core.conversations,
            savedReferences = core.savedReferences,
            activeConversation = activeConv,
            settings = core.settings,
            effectiveFirebaseConfig = core.firebaseConfig,
            isFirebaseConfigured = core.firebaseConfig.isConfigured || container.cloudSyncService.isConfigured,
            authUser = services.authUser,
            syncStatus = services.syncStatus,
            audioState = effectiveAudioState,
            audioQueueState = core.local.audioQueueState,
            voiceInputState = effectiveVoiceState,
            isVoiceRecognizerAvailable = container.voiceRecognizer.isAvailable,
            composerText = activeComposerText,
            isGeneratingReply = isGeneratingForActive,
            pendingClubTargetIds = pendingClubTargetsForActive,
            isDesigningVoice = core.local.isDesigningVoice,
            pendingCustomWorkPrefill = core.local.pendingCustomWorkPrefill,
            isbnLookupState = core.local.isbnLookupState,
            workAutocompleteSuggestions = core.local.workAutocompleteSuggestions,
            isSearchingWorkAutocomplete = core.local.isSearchingWorkAutocomplete,
            activeBookClubSeatSearchIndex = core.local.activeBookClubSeatSearchIndex,
            figureAutocompleteSuggestions = core.local.figureAutocompleteSuggestions,
            isSearchingFigureAutocomplete = core.local.isSearchingFigureAutocomplete,
            creatorResearchState = core.local.creatorResearchState,
            chatError = activeChatError,
            chatErrorRequiresSettings = activeChatErrorRequiresSettings,
            hasEffectiveGeminiApiKey = hasEffectiveApiKey,
            returnToChatConversationId = validReturnToChatId,
            infoMessage = core.local.infoMessage,
            authError = core.local.authError,
            isAuthBusy = core.local.isAuthBusy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = buildInitialUiState(),
    )

    private fun buildInitialUiState(): MemoriesUiState {
        val initialConversations = container.conversationRepository.conversations.value
        val initialDestChatId = (initialTransient.destination as? MemoriesDestination.Chat)?.conversationId
        val initialActiveConv = initialDestChatId?.let { chatId ->
            initialConversations.firstOrNull { it.id == chatId }
        }
        val initialComposerText = if (initialDestChatId != null) {
            initialTransient.composerDraftsByConversation[initialDestChatId].orEmpty()
        } else {
            ""
        }
        val initialReturnId = initialTransient.settingsReturnConversationId?.takeIf { retId ->
            initialConversations.any { it.id == retId }
        }
        return MemoriesUiState(
            destination = initialTransient.destination,
            libraryFilter = initialTransient.libraryFilter,
            libraryIsbnQuery = initialTransient.libraryIsbnQuery,
            conversations = initialConversations,
            savedReferences = container.conversationRepository.savedReferences.value,
            activeConversation = initialActiveConv,
            settings = container.settingsRepository.settings.value,
            effectiveFirebaseConfig = container.settingsRepository.effectiveFirebaseConfig.value,
            isFirebaseConfigured = container.settingsRepository.effectiveFirebaseConfig.value.isConfigured ||
                container.cloudSyncService.isConfigured,
            authUser = container.cloudSyncService.authUser.value,
            syncStatus = container.cloudSyncService.syncStatus.value,
            audioState = container.audioPlayer.state.value,
            voiceInputState = container.voiceRecognizer.state.value,
            isVoiceRecognizerAvailable = container.voiceRecognizer.isAvailable,
            composerText = initialComposerText,
            hasEffectiveGeminiApiKey = container.settingsRepository.settings.value.geminiApiKey
                .ifBlank { container.defaultGeminiApiKey }
                .isNotBlank(),
            returnToChatConversationId = initialReturnId,
        )
    }

    init {
        observeVoiceTranscripts()
        observeAudioPlayerReset()
    }

    private fun observeVoiceTranscripts() {
        viewModelScope.launch {
            container.voiceRecognizer.state.collect { state ->
                when (state) {
                    is VoiceInputState.Listening,
                    is VoiceInputState.PartialResult,
                    -> {
                        transient.update { it.copy(localVoiceError = null) }
                    }
                    is VoiceInputState.FinalResult -> {
                        val transcript = state.text.trim()
                        val dest = transient.value.destination
                        if (transcript.isNotEmpty() && dest is MemoriesDestination.Chat) {
                            val dedupKey = "${dest.conversationId}:$transcript:${System.currentTimeMillis() / 500}"
                            if (dedupKey != lastHandledVoiceFinalKey) {
                                lastHandledVoiceFinalKey = dedupKey
                                sendMessage(transcript)
                            }
                        }
                    }
                    is VoiceInputState.Idle -> {
                        lastHandledVoiceFinalKey = null
                    }
                    is VoiceInputState.Error -> Unit
                }
            }
        }
    }

    private fun observeAudioPlayerReset() {
        viewModelScope.launch {
            container.audioPlayer.state.collect { playerState ->
                when (playerState) {
                    is SpeechAudioState.Playing,
                    is SpeechAudioState.Paused,
                    -> transient.update { it.copy(localAudioOverride = null) }
                    is SpeechAudioState.Idle -> {
                        if (!transient.value.audioQueueState.isQueueActive && activeTtsJob?.isActive != true) {
                            activeAudioConversationId = null
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    // --- Navigation & Library ---

    fun navigateToLibrary() {
        stopActiveVoiceCapture()
        updateTransient {
            it.copy(
                destination = MemoriesDestination.Library,
                settingsReturnConversationId = null,
                localVoiceError = null,
            )
        }
    }

    fun navigateToBookClub() {
        stopActiveVoiceCapture()
        updateTransient {
            it.copy(
                destination = MemoriesDestination.BookClub,
                settingsReturnConversationId = null,
                localVoiceError = null,
            )
        }
    }

    /**
     * Leaves the active Chat destination, returning Book Club roundtables to
     * [MemoriesDestination.BookClub] and 1-on-1 dialogues to [MemoriesDestination.Library].
     */
    fun navigateBackFromChat() {
        val activeChatId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
        val activeConv = activeChatId?.let { id ->
            container.conversationRepository.conversations.value.firstOrNull { it.id == id }
        }
        if (activeConv?.isBookClub == true) {
            navigateToBookClub()
        } else {
            navigateToLibrary()
        }
    }

    fun navigateToSettings() {
        stopActiveVoiceCapture()
        updateTransient { current ->
            val returnChatId = (current.destination as? MemoriesDestination.Chat)?.conversationId
                ?: current.settingsReturnConversationId
            current.copy(
                destination = MemoriesDestination.Settings,
                settingsReturnConversationId = returnChatId,
                authError = null,
                localVoiceError = null,
            )
        }
    }

    fun returnFromSettingsToChat() {
        val returnChatId = transient.value.settingsReturnConversationId
        if (
            returnChatId != null &&
            container.conversationRepository.conversations.value.any { it.id == returnChatId }
        ) {
            stopActiveVoiceCapture()
            updateTransient {
                it.copy(
                    destination = MemoriesDestination.Chat(returnChatId),
                    settingsReturnConversationId = null,
                    localVoiceError = null,
                )
            }
        } else {
            navigateToLibrary()
        }
    }

    fun openConversation(conversationId: String) {
        stopActiveVoiceCapture()
        // Default back to the original Author when reopening a 1-on-1 book conversation that was
        // previously left on Translator, so readers naturally speak with the author unless they
        // explicitly select the translator for a specific turn.
        val existing = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId }
        if (
            existing != null &&
            !existing.isBookClub &&
            existing.activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR
        ) {
            viewModelScope.launch {
                container.conversationRepository.updateActiveEditionSpeaker(
                    conversationId = conversationId,
                    perspective = SpeakerPerspective.CREATOR,
                    coAuthorName = null,
                )
            }
        }
        updateTransient {
            it.copy(
                destination = MemoriesDestination.Chat(conversationId),
                settingsReturnConversationId = null,
                localVoiceError = null,
            )
        }
    }

    fun handleBackNavigation(): Boolean {
        return when (transient.value.destination) {
            is MemoriesDestination.Chat -> {
                navigateBackFromChat()
                true
            }
            MemoriesDestination.BookClub -> {
                navigateToLibrary()
                true
            }
            MemoriesDestination.Settings -> {
                val returnChatId = transient.value.settingsReturnConversationId
                if (
                    returnChatId != null &&
                    container.conversationRepository.conversations.value.any { it.id == returnChatId }
                ) {
                    returnFromSettingsToChat()
                } else {
                    navigateToLibrary()
                }
                true
            }
            MemoriesDestination.Library -> false
        }
    }

    fun selectLibraryFilter(filter: LibraryFilter) {
        updateTransient { it.copy(libraryFilter = filter) }
    }

    fun updateLibraryIsbnQuery(query: String) {
        updateTransient { it.copy(libraryIsbnQuery = query) }
    }

    /**
     * Handles an ISBN captured via the camera scanner from the Library screen:
     * 1. Reopens an existing conversation matching that normalized ISBN when present.
     * 2. Otherwise opens `+ New Work` in Book mode prefilled with the formatted ISBN and triggers
     *    automatic Open Library / Google Books metadata lookup.
     */
    fun onIsbnScannedFromLibrary(rawIsbn: String) {
        val normalized = IsbnUtils.extractIsbnFromBarcode(rawIsbn)
            ?: IsbnUtils.normalizeIsbn(rawIsbn)
        if (normalized.isEmpty()) return

        val existingConversation = container.conversationRepository.conversations.value.firstOrNull {
            it.work.workType == WorkType.BOOK && it.work.normalizedIsbn == normalized
        }
        if (existingConversation != null) {
            stopActiveVoiceCapture()
            updateTransient {
                it.copy(
                    destination = MemoriesDestination.Chat(existingConversation.id),
                    settingsReturnConversationId = null,
                    localVoiceError = null,
                    infoMessage = "Opened ${existingConversation.work.title} (ISBN ${IsbnUtils.formatIsbnDisplay(normalized)}).",
                )
            }
            return
        }

        val formatted = IsbnUtils.formatIsbnDisplay(normalized)
        transient.update {
            it.copy(
                pendingCustomWorkPrefill = CustomWorkPrefill(
                    isbn = formatted,
                    requestToken = System.nanoTime(),
                ),
            )
        }
        lookupBookByIsbn(normalized)
    }

    /**
     * Queries [AppContainer.isbnLookupService] (Open Library / Google Books) to prefill book
     * metadata for a scanned or manually typed ISBN-10 / ISBN-13.
     */
    fun lookupBookByIsbn(rawIsbn: String) {
        activeIsbnLookupJob?.cancel()
        val normalized = IsbnUtils.extractIsbnFromBarcode(rawIsbn)
            ?: IsbnUtils.normalizeIsbn(rawIsbn)
        if (!IsbnUtils.isValidIsbn(normalized)) {
            transient.update {
                it.copy(
                    isbnLookupState = IsbnLookupUiState.NotFound(
                        isbn = rawIsbn.trim(),
                        message = "Enter a valid 10- or 13-digit ISBN to look up.",
                    ),
                )
            }
            return
        }

        val formatted = IsbnUtils.formatIsbnDisplay(normalized)
        transient.update {
            it.copy(isbnLookupState = IsbnLookupUiState.Loading(formatted))
        }

        activeIsbnLookupJob = viewModelScope.launch {
            val result = container.isbnLookupService.lookupByIsbn(normalized)
            result.fold(
                onSuccess = { metadata ->
                    if (metadata != null && (metadata.title.isNotBlank() || metadata.authors.isNotEmpty())) {
                        transient.update {
                            it.copy(isbnLookupState = IsbnLookupUiState.Found(metadata))
                        }
                    } else {
                        transient.update {
                            it.copy(
                                isbnLookupState = IsbnLookupUiState.NotFound(
                                    isbn = formatted,
                                    message = "ISBN captured — fill in book details.",
                                ),
                            )
                        }
                    }
                },
                onFailure = {
                    transient.update {
                        it.copy(
                            isbnLookupState = IsbnLookupUiState.NotFound(
                                isbn = formatted,
                                message = "ISBN captured — fill in book details.",
                            ),
                        )
                    }
                },
            )
        }
    }

    fun consumeCustomWorkPrefill() {
        transient.update { it.copy(pendingCustomWorkPrefill = null) }
    }

    fun clearIsbnLookupState() {
        activeIsbnLookupJob?.cancel()
        activeIsbnLookupJob = null
        transient.update {
            it.copy(
                pendingCustomWorkPrefill = null,
                isbnLookupState = IsbnLookupUiState.Idle,
            )
        }
    }

    /**
     * Debounced keyless autocomplete query for manually entering a Book or Movie title.
     */
    fun searchWorkAutocomplete(query: String, workType: WorkType) {
        activeWorkAutocompleteJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            transient.update {
                it.copy(
                    workAutocompleteSuggestions = emptyList(),
                    isSearchingWorkAutocomplete = false,
                )
            }
            return
        }
        transient.update { it.copy(isSearchingWorkAutocomplete = true) }
        activeWorkAutocompleteJob = viewModelScope.launch {
            delay(WORK_AUTOCOMPLETE_DEBOUNCE_MS)
            val result = container.isbnLookupService.searchWorks(
                query = trimmed,
                workType = workType,
                limit = 6,
            )
            val suggestions = result.getOrDefault(emptyList())
            transient.update {
                it.copy(
                    workAutocompleteSuggestions = suggestions,
                    isSearchingWorkAutocomplete = false,
                )
            }
        }
    }

    fun clearWorkAutocomplete() {
        activeWorkAutocompleteJob?.cancel()
        activeWorkAutocompleteJob = null
        transient.update {
            it.copy(
                workAutocompleteSuggestions = emptyList(),
                isSearchingWorkAutocomplete = false,
            )
        }
    }

    /**
     * Debounced keyless historical figure autocomplete for Book Club seats (via Wikidata
     * structured human facts: gender, lifespan, origin, occupation/movement, notable works).
     */
    fun searchBookClubFigureAutocomplete(seatIndex: Int, query: String) {
        activeFigureAutocompleteJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            transient.update {
                it.copy(
                    activeBookClubSeatSearchIndex = null,
                    figureAutocompleteSuggestions = emptyList(),
                    isSearchingFigureAutocomplete = false,
                )
            }
            return
        }
        transient.update {
            it.copy(
                activeBookClubSeatSearchIndex = seatIndex,
                isSearchingFigureAutocomplete = true,
            )
        }
        activeFigureAutocompleteJob = viewModelScope.launch {
            delay(WORK_AUTOCOMPLETE_DEBOUNCE_MS)
            val suggestions = container.isbnLookupService
                .searchHistoricalFigures(trimmed, limit = 5)
                .getOrDefault(emptyList())
            transient.update {
                it.copy(
                    activeBookClubSeatSearchIndex = if (suggestions.isNotEmpty()) seatIndex else null,
                    figureAutocompleteSuggestions = suggestions,
                    isSearchingFigureAutocomplete = false,
                )
            }
        }
    }

    fun clearBookClubFigureAutocomplete() {
        activeFigureAutocompleteJob?.cancel()
        activeFigureAutocompleteJob = null
        transient.update {
            it.copy(
                activeBookClubSeatSearchIndex = null,
                figureAutocompleteSuggestions = emptyList(),
                isSearchingFigureAutocomplete = false,
            )
        }
    }

    /**
     * Debounced keyless research on an author or film director (via Wikidata structured person
     * facts) to resolve documented gender, lifespan, origin, native language, and notable primary
     * works before locking the conversation's voice profile.
     */
    fun researchCreatorProfile(creatorName: String, workType: WorkType) {
        activeCreatorResearchJob?.cancel()
        val trimmed = creatorName.trim()
        if (trimmed.length < 2) {
            transient.update { it.copy(creatorResearchState = CreatorResearchUiState.Idle) }
            return
        }
        transient.update { it.copy(creatorResearchState = CreatorResearchUiState.Loading(trimmed)) }
        activeCreatorResearchJob = viewModelScope.launch {
            delay(CREATOR_RESEARCH_DEBOUNCE_MS)
            val profile = container.isbnLookupService.researchCreator(trimmed, workType).getOrNull()
            transient.update {
                it.copy(
                    creatorResearchState = if (profile != null) {
                        CreatorResearchUiState.Found(queryName = trimmed, profile = profile)
                    } else {
                        CreatorResearchUiState.Idle
                    },
                )
            }
        }
    }

    fun clearCreatorResearch() {
        activeCreatorResearchJob?.cancel()
        activeCreatorResearchJob = null
        transient.update { it.copy(creatorResearchState = CreatorResearchUiState.Idle) }
    }

    fun dismissInfoMessage() {
        transient.update { it.copy(infoMessage = null) }
    }

    fun dismissChatError() {
        transient.update {
            it.copy(
                chatError = null,
                chatErrorConversationId = null,
                chatErrorRequiresSettings = false,
            )
        }
    }

    fun dismissAuthError() {
        transient.update { it.copy(authError = null) }
    }

    /**
     * Starts a new conversation with [creator] and [work], locking an immutable
     * [com.frgorp.memories.model.VoiceProfile] at creation time.
     */
    fun startConversation(
        creator: CreatorPersona,
        work: WorkContext = creator.defaultWorks.first(),
        initialReference: ContextReference? = null,
        bannerMessage: String? = null,
    ) {
        if (activeConversationStartJob?.isActive == true) return
        val activeChatId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
        if (activeChatId != null && initialReference == null) {
            val activeConv = container.conversationRepository.conversations.value
                .firstOrNull { it.id == activeChatId }
            if (
                activeConv != null &&
                !activeConv.isBookClub &&
                activeConv.messages.isEmpty() &&
                activeConv.creator.id == creator.id &&
                activeConv.work.disambiguationKey == work.disambiguationKey
            ) {
                return
            }
        }
        activeConversationStartJob = viewModelScope.launch {
            val conversationId = UUID.randomUUID().toString()
            val settings = container.settingsRepository.settings.value
            val lockedProfile = CuratedCatalog.resolveVoiceProfileForConversation(
                creator = creator,
                conversationId = conversationId,
                settings = settings,
            )
            val resolvedWork = if (initialReference != null && !initialReference.isEmpty) {
                work.copy(activeReference = initialReference)
            } else {
                work
            }
            val lockedTranslatorProfile = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
                work = resolvedWork,
                authorVoice = lockedProfile,
                settings = settings,
                conversationId = conversationId,
            )
            val lockedForewordProfile = CuratedCatalog.resolveForewordVoiceProfileForConversation(
                work = resolvedWork,
                authorVoice = lockedProfile,
                translatorVoice = lockedTranslatorProfile,
                settings = settings,
                conversationId = conversationId,
            )
            val lockedCoAuthorProfiles = CuratedCatalog.resolveCoAuthorVoiceProfilesForConversation(
                work = resolvedWork,
                authorVoice = lockedProfile,
                translatorVoice = lockedTranslatorProfile,
                forewordVoice = lockedForewordProfile,
                settings = settings,
                conversationId = conversationId,
            )
            val conversation = container.conversationRepository.createConversation(
                creator = creator,
                work = resolvedWork,
                lockedVoiceProfile = lockedProfile,
                lockedTranslatorVoiceProfile = lockedTranslatorProfile,
                lockedForewordVoiceProfile = lockedForewordProfile,
                lockedCoAuthorVoiceProfiles = lockedCoAuthorProfiles,
                title = resolvedWork.title,
                conversationId = conversationId,
            )
            updateTransient {
                it.copy(
                    destination = MemoriesDestination.Chat(conversation.id),
                    settingsReturnConversationId = null,
                    localVoiceError = null,
                    infoMessage = bannerMessage ?: it.infoMessage,
                )
            }
            triggerBackgroundConversationSync()
        }
    }

    /**
     * Creates a custom Book+Author or Movie+Director conversation with a locked voice profile
     * and optional starting passage or scene/plotline.
     */
    fun createCustomConversation(request: CustomWorkRequest) {
        viewModelScope.launch {
            val settings = container.settingsRepository.settings.value
            val splitAuthors = IsbnUtils.splitAuthorList(
                rawAuthors = listOf(request.creatorName) + request.coAuthorNames,
                excludeNames = listOf(request.translatorName, request.forewordAuthorName),
            ).ifEmpty { IsbnUtils.splitAuthorNames(request.creatorName) }
            val primaryCreatorName = splitAuthors.firstOrNull().orEmpty().ifBlank { request.creatorName.trim() }
            val coAuthors = splitAuthors.drop(1).take(3)
            val cleanTranslator = request.translatorName.trim()
            val cleanForeword = request.forewordAuthorName.trim()

            val cachedFound = (transient.value.creatorResearchState as? CreatorResearchUiState.Found)
                ?.takeIf {
                    it.queryName.equals(primaryCreatorName, ignoreCase = true) ||
                        it.profile.name.equals(primaryCreatorName, ignoreCase = true)
                }
                ?.profile

            // Concurrently research primary author, translator, foreword author, and co-authors
            // so each contributor receives an accurate voice gender, lifespan, and primary sources.
            val (researched, researchedTranslator, researchedForeword, researchedCoAuthors) = coroutineScope {
                val primaryDeferred = async {
                    cachedFound ?: if (primaryCreatorName.length >= 2) {
                        withTimeoutOrNull(CREATOR_RESEARCH_SUBMIT_TIMEOUT_MS) {
                            container.isbnLookupService.researchCreator(
                                creatorName = primaryCreatorName,
                                workType = request.workType,
                            ).getOrNull()
                        }
                    } else {
                        null
                    }
                }
                val translatorDeferred = async {
                    if (request.workType == WorkType.BOOK && cleanTranslator.length >= 2) {
                        withTimeoutOrNull(CREATOR_RESEARCH_SUBMIT_TIMEOUT_MS) {
                            container.isbnLookupService.researchCreator(
                                creatorName = cleanTranslator,
                                workType = WorkType.BOOK,
                            ).getOrNull()
                        }
                    } else {
                        null
                    }
                }
                val forewordDeferred = async {
                    if (request.workType == WorkType.BOOK && cleanForeword.length >= 2) {
                        withTimeoutOrNull(CREATOR_RESEARCH_SUBMIT_TIMEOUT_MS) {
                            container.isbnLookupService.researchCreator(
                                creatorName = cleanForeword,
                                workType = WorkType.BOOK,
                            ).getOrNull()
                        }
                    } else {
                        null
                    }
                }
                val coAuthorDeferreds = coAuthors.map { coName ->
                    async {
                        val profile = if (coName.length >= 2) {
                            withTimeoutOrNull(CREATOR_RESEARCH_SUBMIT_TIMEOUT_MS) {
                                container.isbnLookupService.researchCreator(
                                    creatorName = coName,
                                    workType = request.workType,
                                ).getOrNull()
                            }
                        } else {
                            null
                        }
                        coName.lowercase() to profile
                    }
                }
                val coMap = coAuthorDeferreds.awaitAll()
                    .mapNotNull { (k, v) -> v?.let { k to it } }
                    .toMap()
                Quadruple(
                    primaryDeferred.await(),
                    translatorDeferred.await(),
                    forewordDeferred.await(),
                    coMap,
                )
            }

            val effectiveVoiceGender = if (!request.userSelectedVoiceManually && researched?.voiceGender != null) {
                researched.voiceGender
            } else {
                request.voiceGender
            }
            val effectivePreferredVoiceName = if (!request.userSelectedVoiceManually && researched?.voiceGender != null) {
                val existingMatches = request.preferredVoiceName
                    ?.let { GeminiVoiceCatalog.byName(it)?.gender == effectiveVoiceGender }
                    ?: false
                if (existingMatches) {
                    request.preferredVoiceName
                } else {
                    GeminiVoiceCatalog.defaultForGender(effectiveVoiceGender).name
                }
            } else {
                request.preferredVoiceName
            }
            val userSources = request.primarySourcesRaw
                .split('\n', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val effectiveSources = userSources.ifEmpty {
                researched?.primarySources.orEmpty()
            }
            val effectiveEraAndOrigin = request.eraAndOrigin.trim().ifEmpty {
                researched?.eraAndOrigin.orEmpty()
            }
            val effectiveAccentHint = request.accentHint.trim().ifEmpty {
                researched?.accentHint.orEmpty()
            }
            val effectiveOriginalLanguage = request.originalLanguage.trim().ifEmpty {
                if (request.workType == WorkType.BOOK) {
                    researched?.nativeLanguage.orEmpty()
                } else {
                    ""
                }
            }
            val effectiveNativeLanguages = listOfNotNull(
                researched?.nativeLanguage?.takeIf { it.isNotBlank() },
                effectiveOriginalLanguage.takeIf { it.isNotBlank() },
            ).distinct()
            val effectiveForewordSources = if (cleanForeword.isNotEmpty()) {
                val roleLabel = request.forewordRoleLabel.trim().ifEmpty { "Foreword" }
                buildList {
                    add("$cleanForeword's $roleLabel to ${request.workTitle.trim()}")
                    researchedForeword?.primarySources?.forEach { add(it) }
                }.distinct()
            } else {
                emptyList()
            }

            val effectiveTranslatorNotes = request.translatorNotes.trim().ifEmpty {
                researchedTranslator?.let { tr ->
                    listOfNotNull(
                        tr.shortBio.takeIf { it.isNotBlank() },
                        tr.eraAndOrigin.takeIf { it.isNotBlank() && !tr.shortBio.contains(it, ignoreCase = true) }
                            ?.let { "Background: $it." },
                    ).joinToString(" ")
                }.orEmpty()
            }
            val effectiveForewordNotes = request.forewordNotes.trim().ifEmpty {
                researchedForeword?.let { fw ->
                    listOfNotNull(
                        fw.shortBio.takeIf { it.isNotBlank() },
                        fw.eraAndOrigin.takeIf { it.isNotBlank() && !fw.shortBio.contains(it, ignoreCase = true) }
                            ?.let { "Background: $it." },
                    ).joinToString(" ")
                }.orEmpty()
            }

            val (creator, work) = CuratedCatalog.createCustomCreatorAndWork(
                workType = request.workType,
                creatorName = primaryCreatorName,
                workTitle = request.workTitle,
                eraAndOrigin = effectiveEraAndOrigin,
                yearOrEra = request.yearOrEra,
                lifespan = researched?.lifespan.orEmpty(),
                shortBio = researched?.shortBio.orEmpty(),
                intellectualStyle = researched?.intellectualStyle.orEmpty(),
                nativeLanguages = effectiveNativeLanguages,
                mediumSpecificNotes = request.mediumSpecificNotes,
                primarySources = effectiveSources,
                voiceGender = effectiveVoiceGender,
                preferredVoiceName = effectivePreferredVoiceName,
                accentLabel = effectiveAccentHint,
                accentPolicy = settings.accentPolicy,
                accentIntensity = settings.accentIntensity,
                ttsModel = settings.ttsModel,
                isbn = request.isbn,
                editionLabel = request.editionLabel,
                originalLanguage = effectiveOriginalLanguage,
                translatorName = cleanTranslator,
                translatorNotes = effectiveTranslatorNotes,
                coAuthorNames = coAuthors,
                forewordAuthorName = cleanForeword,
                forewordRoleLabel = request.forewordRoleLabel,
                forewordNotes = effectiveForewordNotes,
                forewordPrimarySources = effectiveForewordSources,
                coverImageUrl = request.coverImageUrl,
            )

            val initialRef = ContextReference(
                workType = request.workType,
                workTitle = work.title,
                sectionOrScene = request.initialSectionOrScene.trim(),
                pageOrTimestamp = request.initialPageOrTimestamp.trim(),
                excerptOrPlotline = request.initialExcerptOrPlotline.trim(),
            ).takeUnless { it.isEmpty }

            val conversationId = UUID.randomUUID().toString()
            val lockedProfile = CuratedCatalog.resolveVoiceProfileForConversation(
                creator = creator,
                conversationId = conversationId,
                settings = settings,
                overridePrebuiltVoiceName = effectivePreferredVoiceName,
            )
            val resolvedWork = work.copy(activeReference = initialRef)
            val lockedTranslatorProfile = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
                work = resolvedWork,
                authorVoice = lockedProfile,
                settings = settings,
                conversationId = conversationId,
                preferredGender = researchedTranslator?.voiceGender,
            )
            val lockedForewordProfile = CuratedCatalog.resolveForewordVoiceProfileForConversation(
                work = resolvedWork,
                authorVoice = lockedProfile,
                translatorVoice = lockedTranslatorProfile,
                settings = settings,
                conversationId = conversationId,
                preferredGender = researchedForeword?.voiceGender,
                accentHint = researchedForeword?.accentHint.orEmpty(),
            )
            val lockedCoAuthorProfiles = CuratedCatalog.resolveCoAuthorVoiceProfilesForConversation(
                work = resolvedWork,
                authorVoice = lockedProfile,
                translatorVoice = lockedTranslatorProfile,
                forewordVoice = lockedForewordProfile,
                settings = settings,
                conversationId = conversationId,
                researchedGendersByLowerName = researchedCoAuthors
                    .mapNotNull { (k, v) -> v.voiceGender?.let { k to it } }
                    .toMap(),
                researchedAccentsByLowerName = researchedCoAuthors
                    .mapValues { (_, v) -> v.accentHint },
            )

            val conversation = container.conversationRepository.createConversation(
                creator = creator,
                work = resolvedWork,
                lockedVoiceProfile = lockedProfile,
                lockedTranslatorVoiceProfile = lockedTranslatorProfile,
                lockedForewordVoiceProfile = lockedForewordProfile,
                lockedCoAuthorVoiceProfiles = lockedCoAuthorProfiles,
                title = work.title,
                conversationId = conversationId,
            )
            val customLanguageOverride = request.responseLanguageOverride
            if (customLanguageOverride != null) {
                val updatedSettings = container.settingsRepository.setBookLanguageOverride(
                    workKey = resolvedWork.disambiguationKey,
                    mode = customLanguageOverride,
                )
                container.conversationRepository.updateResponseLanguageOverride(
                    conversationId = conversation.id,
                    mode = customLanguageOverride,
                )
                syncSettingsIfSignedIn(updatedSettings)
            }
            updateTransient {
                it.copy(
                    destination = MemoriesDestination.Chat(conversation.id),
                    settingsReturnConversationId = null,
                    localVoiceError = null,
                )
            }
            triggerBackgroundConversationSync()
        }
    }

    /**
     * Creates a Historical Figures Book Club roundtable seating 2–3 distinct figures around
     * [BookClubSetupRequest.work], locking guaranteed-distinct Gemini TTS voices per participant.
     */
    fun startBookClubConversation(request: BookClubSetupRequest) {
        val distinctParticipants = request.participants.distinctBy { it.id }.take(3)
        if (distinctParticipants.size < 2) return
        if (activeConversationStartJob?.isActive == true) return
        val activeChatId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
        if (activeChatId != null && request.initialReference == null) {
            val activeConv = container.conversationRepository.conversations.value
                .firstOrNull { it.id == activeChatId }
            if (
                activeConv != null &&
                activeConv.isBookClub &&
                activeConv.messages.isEmpty() &&
                activeConv.work.disambiguationKey == request.work.disambiguationKey &&
                activeConv.clubParticipants.map { it.id } == distinctParticipants.map { it.id }
            ) {
                return
            }
        }

        activeConversationStartJob = viewModelScope.launch {
            val conversationId = UUID.randomUUID().toString()
            val settings = container.settingsRepository.settings.value
            val enrichedParticipants = coroutineScope {
                distinctParticipants.map { participant ->
                    async {
                        if (!participant.isCustom) return@async participant
                        val researched = withTimeoutOrNull(CREATOR_RESEARCH_SUBMIT_TIMEOUT_MS) {
                            container.isbnLookupService.researchCreator(
                                creatorName = participant.name,
                                workType = request.work.workType,
                            ).getOrNull()
                        } ?: return@async participant
                        val manualGender = participant.id in request.manuallySelectedGenderParticipantIds
                        val resolvedGender = if (!manualGender && researched.voiceGender != null) {
                            researched.voiceGender
                        } else {
                            participant.defaultVoiceProfile.voiceGender
                        }
                        val preferredVoice = if (resolvedGender == participant.defaultVoiceProfile.voiceGender) {
                            participant.defaultVoiceProfile.prebuiltVoiceName
                        } else {
                            null
                        }
                        CuratedCatalog.createCustomHistoricalFigure(
                            name = participant.name,
                            eraAndOrigin = researched.eraAndOrigin.ifBlank { participant.eraAndOrigin },
                            lifespan = researched.lifespan.ifBlank { participant.lifespan },
                            shortBio = researched.shortBio.ifBlank { participant.shortBio },
                            intellectualStyle = researched.intellectualStyle.ifBlank { participant.intellectualStyle },
                            nativeLanguages = listOfNotNull(researched.nativeLanguage.takeIf { it.isNotBlank() })
                                .ifEmpty { participant.nativeLanguages },
                            primarySources = researched.primarySources.ifEmpty { participant.primarySources },
                            accentLabel = researched.accentHint.ifBlank { participant.defaultVoiceProfile.accentLabel },
                            workType = request.work.workType,
                            voiceGender = resolvedGender,
                            preferredVoiceName = preferredVoice,
                            accentPolicy = settings.accentPolicy,
                            accentIntensity = settings.accentIntensity,
                            ttsModel = settings.ttsModel,
                        )
                    }
                }.awaitAll()
            }
            val lockedVoices = CuratedCatalog.resolveClubVoiceProfiles(
                participants = enrichedParticipants,
                settings = settings,
                conversationId = conversationId,
            )
            val resolvedWork = if (request.initialReference != null && !request.initialReference.isEmpty) {
                request.work.copy(activeReference = request.initialReference)
            } else {
                request.work
            }
            val effectiveTitle = request.title.trim().ifEmpty {
                resolvedWork.title
            }
            val conversation = container.conversationRepository.createBookClubConversation(
                work = resolvedWork,
                participants = enrichedParticipants,
                lockedParticipantVoiceProfiles = lockedVoices,
                title = effectiveTitle,
                conversationId = conversationId,
            )
            val override = request.responseLanguageOverride
            if (override != null) {
                val updatedSettings = container.settingsRepository.setBookLanguageOverride(
                    workKey = resolvedWork.disambiguationKey,
                    mode = override,
                )
                container.conversationRepository.updateResponseLanguageOverride(
                    conversationId = conversation.id,
                    mode = override,
                )
                syncSettingsIfSignedIn(updatedSettings)
            }
            updateTransient {
                it.copy(
                    destination = MemoriesDestination.Chat(conversation.id),
                    settingsReturnConversationId = null,
                    localVoiceError = null,
                )
            }
            triggerBackgroundConversationSync()
        }
    }

    /**
     * Persists which seated Book Club figure receives the user's next question
     * (`null` = `All at Table`).
     */
    fun selectActiveClubSpeaker(speakerCreatorId: String?) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        if (!conversation.isBookClub) return
        val validatedId = speakerCreatorId?.takeIf { conversation.participantById(it) != null }
        viewModelScope.launch {
            container.conversationRepository.updateActiveClubSpeaker(conversationId, validatedId)
            triggerBackgroundConversationSync()
        }
    }

    /**
     * 1-tap salon moderation action inviting a specific seated Book Club figure to weigh in
     * on the latest turn or pinned passage.
     */
    fun inviteClubParticipant(participantId: String) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        if (!conversation.isBookClub) return
        val participant = conversation.participantById(participantId) ?: return

        val lastCreatorMsg = conversation.messages.lastOrNull { it.role == MessageRole.CREATOR }
        val lastSpeakerName = lastCreatorMsg?.let { msg ->
            msg.speakerDisplayName.ifBlank {
                msg.speakerCreatorId?.let { conversation.participantById(it)?.name }.orEmpty()
            }
        }.orEmpty()
        val prompt = if (lastSpeakerName.isNotBlank() && !lastSpeakerName.equals(participant.name, ignoreCase = true)) {
            "${participant.name}, how do you respond to what $lastSpeakerName just said about ${conversation.work.title}, speaking strictly from your own primary works and era?"
        } else {
            "${participant.name}, please weigh in on ${conversation.work.title} from your own primary works and era."
        }
        sendMessage(
            overrideText = prompt,
            overrideClubTargetIds = listOf(participant.id),
        )
    }

    /**
     * Plays the latest round of Book Club replies sequentially in each seated figure's
     * distinct locked Gemini TTS voice.
     */
    fun playBookClubTable() {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        if (!conversation.isBookClub) return

        val messages = conversation.messages
        val lastUserIndex = messages.indexOfLast { it.role == MessageRole.USER }
        val latestRound = if (lastUserIndex >= 0) {
            messages.drop(lastUserIndex + 1).filter { it.role == MessageRole.CREATOR }
        } else {
            emptyList()
        }.ifEmpty {
            messages.filter { it.role == MessageRole.CREATOR }.takeLast(conversation.clubParticipants.size)
        }
        if (latestRound.isEmpty()) return

        speakMessageQueue(
            conversationId = conversationId,
            messages = latestRound,
        )
    }

    /**
     * Advances immediately to the next speaker in an active sequential multi-voice TTS queue.
     */
    fun skipToNextQueuedAudio() {
        val queue = transient.value.audioQueueState
        if (!queue.hasNext) return
        skipCurrentQueueItemRequested = true
        currentQueueItemJob?.cancel()
        container.audioPlayer.stop()
    }

    fun deleteConversation(conversationId: String) {
        val convToDelete = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId }
        val currentAudioMessageId = when (val audio = uiState.value.audioState) {
            is SpeechAudioState.Synthesizing -> audio.messageId
            is SpeechAudioState.Playing -> audio.messageId
            is SpeechAudioState.Paused -> audio.messageId
            is SpeechAudioState.Error -> audio.messageId
            SpeechAudioState.Idle -> null
        }
        val isAudioActiveForConversation = activeAudioConversationId == conversationId ||
            transient.value.audioQueueState.activeConversationId == conversationId ||
            (currentAudioMessageId != null && convToDelete?.messages?.any { it.id == currentAudioMessageId } == true)
        if (isAudioActiveForConversation) {
            stopAudioPlayback()
        }
        if (
            conversationId in transient.value.generatingConversationIds ||
            transient.value.generatingConversationId == conversationId ||
            activeChatJobs.containsKey(conversationId)
        ) {
            cancelGeneratingReply(conversationId)
        }
        lastFailedClubTargetsByConversation.remove(conversationId)
        updateTransient { state ->
            state.copy(
                composerDraftsByConversation = state.composerDraftsByConversation - conversationId,
                chatError = if (state.chatErrorConversationId == conversationId) null else state.chatError,
                chatErrorConversationId = if (state.chatErrorConversationId == conversationId) null else state.chatErrorConversationId,
                chatErrorRequiresSettings = if (state.chatErrorConversationId == conversationId) false else state.chatErrorRequiresSettings,
                settingsReturnConversationId = if (state.settingsReturnConversationId == conversationId) null else state.settingsReturnConversationId,
            )
        }
        viewModelScope.launch {
            if ((transient.value.destination as? MemoriesDestination.Chat)?.conversationId == conversationId) {
                if (convToDelete?.isBookClub == true) {
                    navigateToBookClub()
                } else {
                    navigateToLibrary()
                }
            }
            container.conversationRepository.deleteConversation(conversationId)
            container.audioCache.deleteConversationAudio(conversationId)
            triggerBackgroundConversationSync()
        }
    }

    // --- Chat & Context Pinning ---

    fun updateComposerText(text: String) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        updateTransient {
            it.copy(
                composerDraftsByConversation = it.composerDraftsByConversation + (conversationId to text),
                localVoiceError = null,
            )
        }
    }

    /**
     * Switches the active speaker perspective (Author vs. Translator) for translated books
     * and persists it onto the conversation.
     */
    fun selectSpeakerPerspective(perspective: SpeakerPerspective) {
        selectEditionSpeaker(perspective = perspective, coAuthorName = null)
    }

    /**
     * Selects who receives the user's next question on an edition with multiple contributors:
     * primary Author, split Co-Author, edition Translator, or Foreword / Introduction Author.
     */
    fun selectEditionSpeaker(
        perspective: SpeakerPerspective,
        coAuthorName: String? = null,
    ) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        val target = when {
            perspective == SpeakerPerspective.TRANSLATOR && !conversation.supportsTranslatorPerspective ->
                SpeakerPerspective.CREATOR
            perspective == SpeakerPerspective.FOREWORD && !conversation.supportsForewordPerspective ->
                SpeakerPerspective.CREATOR
            else -> perspective
        }
        val targetCoAuthor = if (target == SpeakerPerspective.CREATOR) {
            coAuthorName?.trim()?.takeIf { candidate ->
                candidate.isNotEmpty() && conversation.work.coAuthorNames.any { it.equals(candidate, ignoreCase = true) }
            }
        } else {
            null
        }
        viewModelScope.launch {
            container.conversationRepository.updateActiveEditionSpeaker(
                conversationId = conversationId,
                perspective = target,
                coAuthorName = targetCoAuthor,
            )
            triggerBackgroundConversationSync()
        }
    }

    /**
     * Quick side-by-side comparison action: asks the Translator, Foreword / Introduction Author,
     * or primary Author about the current passage or latest exchange.
     */
    fun askPerspectiveAboutCurrentPassage(perspective: SpeakerPerspective) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        if (perspective == SpeakerPerspective.TRANSLATOR && !conversation.supportsTranslatorPerspective) return
        if (perspective == SpeakerPerspective.FOREWORD && !conversation.supportsForewordPerspective) return

        val work = conversation.work
        val origLang = work.originalLanguage.ifBlank { "original-language" }
        val prompt = when (perspective) {
            SpeakerPerspective.TRANSLATOR -> {
                val isbnPart = work.formattedIsbn.takeIf { it.isNotBlank() }?.let { " (ISBN $it)" }.orEmpty()
                "As the translator of this edition$isbnPart, why did you render this passage the way you did, what do you think ${conversation.creator.name} was thinking in the $origLang text, and where did the original leave things open?"
            }
            SpeakerPerspective.FOREWORD -> {
                val roleLabel = work.normalizedForewordRoleLabel.lowercase()
                "From the perspective of your $roleLabel and your own writings, how do you frame this passage in ${work.title}, and what tension does it highlight?"
            }
            SpeakerPerspective.CREATOR -> {
                if (work.isTranslation) {
                    "Returning to your original $origLang text, how does your intended meaning compare with how ${work.translatorName} rendered this passage—and where did you leave it open to the reader?"
                } else {
                    "Speaking directly from ${work.title}, how do you view this passage—and where did you leave it open to the reader?"
                }
            }
        }
        sendMessage(overrideText = prompt, overridePerspective = perspective)
    }

    fun updatePinnedReference(reference: ContextReference?) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        viewModelScope.launch {
            val cleaned = reference?.takeUnless { it.isEmpty }
            container.conversationRepository.updateActiveReference(conversationId, cleaned)
            triggerBackgroundConversationSync()
        }
    }

    fun bookmarkActiveReference() {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        val reference = conversation.work.activeReference?.takeUnless { it.isEmpty } ?: return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val saved = SavedReference(
                id = UUID.randomUUID().toString(),
                creatorId = conversation.creator.id,
                creatorName = conversation.creator.name,
                workType = conversation.work.workType,
                reference = reference,
                savedAtEpochMs = now,
                updatedAtIso = Instant.ofEpochMilli(now).toString(),
                isbn = if (conversation.work.workType == WorkType.BOOK) conversation.work.normalizedIsbn else "",
            )
            container.conversationRepository.saveReference(saved)
            val label = if (conversation.work.workType == WorkType.BOOK) "Passage" else "Scene"
            val section = if (conversation.work.workType == WorkType.BOOK) "Reading Notes" else "Viewing Notes"
            transient.update { it.copy(infoMessage = "$label saved to $section.") }
            triggerBackgroundReferenceSync()
        }
    }

    /**
     * Creates or updates a first-class Reading or Viewing Note ([SavedReference]), persisting
     * locally first and automatically syncing to Cloud Firestore when signed in with Google.
     */
    fun saveOrUpdateNote(draft: NoteDraftRequest) {
        val cleanTitle = draft.workTitle.trim()
        if (cleanTitle.isEmpty()) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val nowIso = Instant.ofEpochMilli(now).toString()
            val cleanCreator = draft.creatorName.trim().ifBlank {
                if (draft.workType == WorkType.BOOK) "Unknown Author" else "Unknown Director"
            }
            val normalizedIsbn = if (draft.workType == WorkType.BOOK) {
                IsbnUtils.normalizeIsbn(draft.isbn)
            } else {
                ""
            }
            val contextRef = ContextReference(
                workType = draft.workType,
                workTitle = cleanTitle,
                sectionOrScene = draft.sectionOrScene.trim(),
                pageOrTimestamp = draft.pageOrTimestamp.trim(),
                excerptOrPlotline = draft.excerptOrPlotline.trim(),
                readerQuestionContext = draft.personalReflection.trim(),
            )
            val existing = draft.existingId?.let { id ->
                container.conversationRepository.savedReferences.value.firstOrNull { it.id == id }
            }
            if (existing != null) {
                val updated = existing.copy(
                    creatorName = cleanCreator,
                    workType = draft.workType,
                    reference = contextRef,
                    updatedAtIso = nowIso,
                    isbn = normalizedIsbn,
                )
                container.conversationRepository.updateSavedReference(updated)
                transient.update { it.copy(infoMessage = "Note updated.") }
            } else {
                val created = SavedReference(
                    id = UUID.randomUUID().toString(),
                    creatorId = "note-${draft.workType.name.lowercase()}-${cleanCreator.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')}",
                    creatorName = cleanCreator,
                    workType = draft.workType,
                    reference = contextRef,
                    savedAtEpochMs = now,
                    updatedAtIso = nowIso,
                    isbn = normalizedIsbn,
                )
                container.conversationRepository.saveReference(created)
                transient.update { it.copy(infoMessage = "Note saved to your archive.") }
            }
            triggerBackgroundReferenceSync()
        }
    }

    fun deleteSavedReference(referenceId: String) {
        viewModelScope.launch {
            container.conversationRepository.deleteSavedReference(referenceId)
            triggerBackgroundReferenceSync()
        }
    }

    fun sendMessage(
        overrideText: String? = null,
        overridePerspective: SpeakerPerspective? = null,
        overrideClubTargetIds: List<String>? = null,
    ) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val rawText = overrideText ?: transient.value.composerDraftsByConversation[conversationId].orEmpty()
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || conversationId in transient.value.generatingConversationIds) return

        stopActiveVoiceCapture()

        launchChatTurn(
            conversationId = conversationId,
            userText = trimmed,
            appendUserMessage = true,
            clearComposer = overrideText == null,
            overridePerspective = overridePerspective,
            overrideClubTargetIds = overrideClubTargetIds,
            explicitContextReference = null,
        )
    }

    /**
     * Cancels an in-flight Gemini reply for the active conversation (or [conversationId] if specified),
     * supporting both 1-on-1 chats and Book Club roundtable calls cleanly.
     */
    fun cancelGeneratingReply(conversationId: String? = null) {
        val targetId = conversationId
            ?: (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: transient.value.generatingConversationId
            ?: return
        val job = activeChatJobs.remove(targetId)
        activeChatJobTokens.remove(targetId)
        if (job != null) {
            if (activeChatJob === job) {
                activeChatJob = activeChatJobs.values.lastOrNull()
            }
            job.cancel()
        } else if (transient.value.generatingConversationId == targetId) {
            activeChatJob?.cancel()
            activeChatJob = activeChatJobs.values.lastOrNull()
        }
        transient.update { state ->
            val nextIds = state.generatingConversationIds - targetId
            state.copy(
                generatingConversationIds = nextIds,
                generatingConversationId = nextIds.lastOrNull(),
                pendingClubTargetsByConversation = state.pendingClubTargetsByConversation - targetId,
            )
        }
    }

    /**
     * Retries the trailing failed [MessageRole.USER] message in the active conversation
     * (1-on-1 or Book Club) without duplicating the user bubble.
     */
    fun retryLastFailedTurn() {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        if (conversationId in transient.value.generatingConversationIds) return
        val currentConversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return
        val lastMessage = currentConversation.messages.lastOrNull() ?: return
        if (lastMessage.role != MessageRole.USER) return
        val trimmed = lastMessage.text.trim()
        if (trimmed.isEmpty()) return

        stopActiveVoiceCapture()

        launchChatTurn(
            conversationId = conversationId,
            userText = trimmed,
            appendUserMessage = false,
            clearComposer = false,
            overridePerspective = if (currentConversation.isBookClub) null else lastMessage.speakerPerspective,
            overrideClubTargetIds = if (currentConversation.isBookClub) {
                lastFailedClubTargetsByConversation[conversationId]
            } else {
                null
            },
            explicitContextReference = lastMessage.contextReference
                ?: currentConversation.work.activeReference?.takeUnless { it.isEmpty },
        )
    }

    private fun launchChatTurn(
        conversationId: String,
        userText: String,
        appendUserMessage: Boolean,
        clearComposer: Boolean,
        overridePerspective: SpeakerPerspective?,
        overrideClubTargetIds: List<String>?,
        explicitContextReference: ContextReference?,
    ) {
        val jobToken = ++nextChatJobToken
        activeChatJobTokens[conversationId] = jobToken

        lateinit var launchedJob: Job
        launchedJob = viewModelScope.launch {
            try {
                val currentConversation = container.conversationRepository.conversations.value
                    .firstOrNull { it.id == conversationId } ?: return@launch
                val settings = container.settingsRepository.settings.value
                val effectiveApiKey = settings.geminiApiKey.ifBlank { container.defaultGeminiApiKey }
                val pinnedRef = explicitContextReference
                    ?: currentConversation.work.activeReference?.takeUnless { it.isEmpty }

                if (currentConversation.isBookClub) {
                    val targetParticipantIds = when {
                        !overrideClubTargetIds.isNullOrEmpty() -> overrideClubTargetIds
                            .distinct()
                            .filter { currentConversation.participantById(it) != null }
                        currentConversation.activeClubSpeakerId != null -> listOfNotNull(
                            currentConversation.participantById(currentConversation.activeClubSpeakerId)?.id,
                        )
                        else -> currentConversation.clubParticipants.map { it.id }
                    }.ifEmpty { currentConversation.clubParticipants.map { it.id } }

                    lastFailedClubTargetsByConversation[conversationId] = targetParticipantIds

                    val conversationForCall = if (appendUserMessage) {
                        val userMsg = ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.USER,
                            text = userText,
                            createdAtEpochMs = System.currentTimeMillis(),
                            contextReference = pinnedRef,
                            speakerPerspective = SpeakerPerspective.CREATOR,
                        )
                        container.conversationRepository
                            .appendMessage(conversationId, userMsg) ?: currentConversation
                    } else {
                        currentConversation
                    }

                    updateTransient { state ->
                        val clearThisError = state.chatErrorConversationId == null ||
                            state.chatErrorConversationId == conversationId
                        state.copy(
                            composerDraftsByConversation = if (clearComposer) {
                                state.composerDraftsByConversation - conversationId
                            } else {
                                state.composerDraftsByConversation
                            },
                            generatingConversationIds = state.generatingConversationIds + conversationId,
                            generatingConversationId = conversationId,
                            pendingClubTargetsByConversation = state.pendingClubTargetsByConversation +
                                (conversationId to targetParticipantIds),
                            chatError = if (clearThisError) null else state.chatError,
                            chatErrorConversationId = if (clearThisError) null else state.chatErrorConversationId,
                            chatErrorRequiresSettings = if (clearThisError) false else state.chatErrorRequiresSettings,
                            localVoiceError = null,
                        )
                    }

                    val resolvedLanguage = LanguageCatalog.resolveResponseLanguage(
                        work = conversationForCall.work,
                        creator = conversationForCall.creator,
                        settings = settings,
                        conversationOverride = conversationForCall.responseLanguageOverride,
                    )

                    val clubReplyResult = container.creatorChatService.generateBookClubReplies(
                        conversation = conversationForCall,
                        userMessage = userText,
                        targetParticipantIds = targetParticipantIds,
                        contextReference = pinnedRef,
                        apiKey = effectiveApiKey,
                        chatModel = settings.chatModel,
                        strictPrimarySourceMode = settings.strictPrimarySourceMode,
                        resolvedLanguage = resolvedLanguage,
                    )

                    if (!isActive || activeChatJobTokens[conversationId] != jobToken) {
                        return@launch
                    }

                    clubReplyResult.fold(
                        onSuccess = { turns ->
                            if (!isActive || activeChatJobTokens[conversationId] != jobToken) {
                                return@fold
                            }
                            if (turns.isEmpty()) {
                                clearGeneratingStateFor(
                                    conversationId = conversationId,
                                    error = "No salon responses were returned by Gemini.",
                                    requiresSettings = false,
                                )
                                return@fold
                            }
                            val baseTimestamp = System.currentTimeMillis()
                            val generatedMessages = turns.mapIndexed { index, turn ->
                                val participant = currentConversation.participantById(turn.participantId)
                                ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    role = MessageRole.CREATOR,
                                    text = turn.reply.replyText,
                                    createdAtEpochMs = baseTimestamp + index,
                                    contextReference = pinnedRef,
                                    citations = turn.reply.citations,
                                    reasoningNote = turn.reply.reasoningNote,
                                    speakerPerspective = SpeakerPerspective.CREATOR,
                                    speakerDisplayName = turn.speakerName.ifBlank {
                                        participant?.name ?: currentConversation.creator.name
                                    },
                                    speakerCreatorId = participant?.id ?: turn.participantId,
                                    spokenText = turn.reply.spokenText?.takeIf { it.isNotBlank() },
                                )
                            }
                            for (msg in generatedMessages) {
                                container.conversationRepository.appendMessage(conversationId, msg)
                            }
                            lastFailedClubTargetsByConversation.remove(conversationId)
                            clearGeneratingStateFor(
                                conversationId = conversationId,
                                error = null,
                                requiresSettings = false,
                            )
                            val stillViewing =
                                (transient.value.destination as? MemoriesDestination.Chat)?.conversationId == conversationId
                            if (settings.autoSpeakReplies && stillViewing) {
                                speakMessageQueue(
                                    conversationId = conversationId,
                                    messages = generatedMessages,
                                    resolvedLanguageOverride = resolvedLanguage,
                                )
                            }
                            triggerBackgroundConversationSync()
                        },
                        onFailure = { error ->
                            if (
                                !isActive ||
                                activeChatJobTokens[conversationId] != jobToken ||
                                error is CancellationException ||
                                error.cause is CancellationException
                            ) {
                                return@fold
                            }
                            clearGeneratingStateFor(
                                conversationId = conversationId,
                                error = error.message ?: "Unable to generate Book Club responses right now.",
                                requiresSettings = isApiKeyError(error),
                            )
                        },
                    )
                    return@launch
                }

                val requestedPerspective = overridePerspective ?: currentConversation.activeSpeakerPerspective
                val effectivePerspective = when {
                    requestedPerspective == SpeakerPerspective.TRANSLATOR &&
                        currentConversation.supportsTranslatorPerspective ->
                        SpeakerPerspective.TRANSLATOR
                    requestedPerspective == SpeakerPerspective.FOREWORD &&
                        currentConversation.supportsForewordPerspective ->
                        SpeakerPerspective.FOREWORD
                    else -> SpeakerPerspective.CREATOR
                }

                if (effectivePerspective != currentConversation.activeSpeakerPerspective) {
                    container.conversationRepository.updateActiveEditionSpeaker(
                        conversationId = conversationId,
                        perspective = effectivePerspective,
                        coAuthorName = if (effectivePerspective == SpeakerPerspective.CREATOR) {
                            currentConversation.effectiveActiveCoAuthorName
                        } else {
                            null
                        },
                    )
                }

                val conversationForCall = if (appendUserMessage) {
                    val userMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.USER,
                        text = userText,
                        createdAtEpochMs = System.currentTimeMillis(),
                        contextReference = pinnedRef,
                        speakerPerspective = effectivePerspective,
                    )
                    container.conversationRepository
                        .appendMessage(conversationId, userMsg) ?: currentConversation
                } else {
                    currentConversation
                }

                updateTransient { state ->
                    val clearThisError = state.chatErrorConversationId == null ||
                        state.chatErrorConversationId == conversationId
                    state.copy(
                        composerDraftsByConversation = if (clearComposer) {
                            state.composerDraftsByConversation - conversationId
                        } else {
                            state.composerDraftsByConversation
                        },
                        generatingConversationIds = state.generatingConversationIds + conversationId,
                        generatingConversationId = conversationId,
                        chatError = if (clearThisError) null else state.chatError,
                        chatErrorConversationId = if (clearThisError) null else state.chatErrorConversationId,
                        chatErrorRequiresSettings = if (clearThisError) false else state.chatErrorRequiresSettings,
                        localVoiceError = null,
                    )
                }

                val resolvedLanguage = LanguageCatalog.resolveResponseLanguage(
                    work = conversationForCall.work,
                    creator = conversationForCall.creator,
                    settings = settings,
                    conversationOverride = conversationForCall.responseLanguageOverride,
                )

                val replyResult = container.creatorChatService.generateCreatorReply(
                    conversation = conversationForCall,
                    userMessage = userText,
                    contextReference = pinnedRef,
                    apiKey = effectiveApiKey,
                    chatModel = settings.chatModel,
                    strictPrimarySourceMode = settings.strictPrimarySourceMode,
                    speakerPerspective = effectivePerspective,
                    resolvedLanguage = resolvedLanguage,
                )

                if (!isActive || activeChatJobTokens[conversationId] != jobToken) {
                    return@launch
                }

                replyResult.fold(
                    onSuccess = { reply ->
                        if (!isActive || activeChatJobTokens[conversationId] != jobToken) {
                            return@fold
                        }
                        val speakerName = when {
                            effectivePerspective == SpeakerPerspective.TRANSLATOR ->
                                currentConversation.work.translatorName.ifBlank { "Translator" }
                            effectivePerspective == SpeakerPerspective.FOREWORD ->
                                currentConversation.work.forewordAuthorName.ifBlank {
                                    currentConversation.work.normalizedForewordRoleLabel
                                }
                            currentConversation.effectiveActiveCoAuthorName != null ->
                                currentConversation.effectiveActiveCoAuthorName!!
                            else -> currentConversation.creator.name
                        }
                        val creatorMsg = ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.CREATOR,
                            text = reply.replyText,
                            createdAtEpochMs = System.currentTimeMillis(),
                            contextReference = pinnedRef,
                            citations = reply.citations,
                            reasoningNote = reply.reasoningNote,
                            speakerPerspective = effectivePerspective,
                            speakerDisplayName = speakerName,
                            spokenText = reply.spokenText?.takeIf { it.isNotBlank() },
                        )
                        container.conversationRepository.appendMessage(conversationId, creatorMsg)
                        clearGeneratingStateFor(
                            conversationId = conversationId,
                            error = null,
                            requiresSettings = false,
                        )

                        val stillViewing =
                            (transient.value.destination as? MemoriesDestination.Chat)?.conversationId == conversationId
                        if (settings.autoSpeakReplies && stillViewing) {
                            speakMessage(
                                conversationId = conversationId,
                                message = creatorMsg,
                                resolvedLanguageOverride = resolvedLanguage,
                            )
                        }
                        triggerBackgroundConversationSync()
                    },
                    onFailure = { error ->
                        if (
                            !isActive ||
                            activeChatJobTokens[conversationId] != jobToken ||
                            error is CancellationException ||
                            error.cause is CancellationException
                        ) {
                            return@fold
                        }
                        clearGeneratingStateFor(
                            conversationId = conversationId,
                            error = error.message ?: "Unable to generate response right now.",
                            requiresSettings = isApiKeyError(error),
                        )
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (activeChatJobTokens[conversationId] == jobToken) {
                    activeChatJobs.remove(conversationId)
                    activeChatJobTokens.remove(conversationId)
                    if (activeChatJob === launchedJob) {
                        activeChatJob = activeChatJobs.values.lastOrNull()
                    }
                    transient.update { state ->
                        val nextIds = state.generatingConversationIds - conversationId
                        state.copy(
                            generatingConversationIds = nextIds,
                            generatingConversationId = nextIds.lastOrNull(),
                            pendingClubTargetsByConversation = state.pendingClubTargetsByConversation - conversationId,
                        )
                    }
                }
            }
        }
        activeChatJobs[conversationId] = launchedJob
        activeChatJob = launchedJob
    }

    private fun clearGeneratingStateFor(
        conversationId: String,
        error: String?,
        requiresSettings: Boolean,
    ) {
        transient.update { state ->
            val nextIds = state.generatingConversationIds - conversationId
            val shouldUpdateError = error != null ||
                state.chatErrorConversationId == null ||
                state.chatErrorConversationId == conversationId
            state.copy(
                generatingConversationIds = nextIds,
                generatingConversationId = nextIds.lastOrNull(),
                pendingClubTargetsByConversation = state.pendingClubTargetsByConversation - conversationId,
                chatError = if (shouldUpdateError) error else state.chatError,
                chatErrorConversationId = when {
                    error != null -> conversationId
                    shouldUpdateError -> null
                    else -> state.chatErrorConversationId
                },
                chatErrorRequiresSettings = when {
                    error != null -> requiresSettings
                    shouldUpdateError -> false
                    else -> state.chatErrorRequiresSettings
                },
            )
        }
    }

    private fun isApiKeyError(error: Throwable): Boolean =
        error is MemoriesException.MissingApiKey || error is MemoriesException.InvalidApiKey

    // --- Gemini TTS & Audio Playback ---

    fun toggleMessagePlayback(message: ChatMessage) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        val currentAudio = uiState.value.audioState
        when {
            currentAudio is SpeechAudioState.Playing && currentAudio.messageId == message.id -> {
                container.audioPlayer.pause()
            }
            currentAudio is SpeechAudioState.Paused && currentAudio.messageId == message.id -> {
                container.audioPlayer.resume()
            }
            currentAudio is SpeechAudioState.Synthesizing && currentAudio.messageId == message.id -> {
                stopAudioPlayback()
            }
            else -> {
                speakMessage(conversationId = conversationId, message = message)
            }
        }
    }

    fun replayMessage(message: ChatMessage) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        speakMessage(conversationId = conversationId, message = message, forceRegenerate = false)
    }

    fun retryMessageAudio(message: ChatMessage) {
        val conversationId = (transient.value.destination as? MemoriesDestination.Chat)?.conversationId
            ?: return
        speakMessage(conversationId = conversationId, message = message, forceRegenerate = true)
    }

    fun stopAudioPlayback() {
        audioQueueGeneration++
        skipCurrentQueueItemRequested = false
        currentQueueItemJob?.cancel()
        currentQueueItemJob = null
        activeTtsJob?.cancel()
        activeTtsJob = null
        activeAudioConversationId = null
        container.audioPlayer.stop()
        transient.update {
            it.copy(
                localAudioOverride = null,
                isDesigningVoice = false,
                audioQueueState = AudioQueueUiState(),
            )
        }
    }

    private fun speakMessage(
        conversationId: String,
        message: ChatMessage,
        forceRegenerate: Boolean = false,
        resolvedLanguageOverride: ResolvedResponseLanguage? = null,
    ) {
        speakMessageQueue(
            conversationId = conversationId,
            messages = listOf(message),
            forceRegenerate = forceRegenerate,
            resolvedLanguageOverride = resolvedLanguageOverride,
        )
    }

    private fun speakMessageQueue(
        conversationId: String,
        messages: List<ChatMessage>,
        forceRegenerate: Boolean = false,
        resolvedLanguageOverride: ResolvedResponseLanguage? = null,
    ) {
        if (messages.isEmpty()) return
        val generation = ++audioQueueGeneration
        skipCurrentQueueItemRequested = false
        currentQueueItemJob?.cancel()
        currentQueueItemJob = null
        activeTtsJob?.cancel()
        activeAudioConversationId = conversationId
        container.audioPlayer.stop()

        val isMultiTurnQueue = messages.size > 1

        activeTtsJob = viewModelScope.launch {
            try {
                for ((index, message) in messages.withIndex()) {
                    if (!isActive || audioQueueGeneration != generation) break
                    val conversationSnapshot = container.conversationRepository.conversations.value
                        .firstOrNull { it.id == conversationId } ?: break
                    val currentSpeakerName = resolveSpeakerNameForQueue(conversationSnapshot, message)
                    val nextSpeakerName = messages.getOrNull(index + 1)?.let { nextMsg ->
                        resolveSpeakerNameForQueue(conversationSnapshot, nextMsg)
                    }
                    transient.update {
                        it.copy(
                            audioQueueState = if (isMultiTurnQueue) {
                                AudioQueueUiState(
                                    activeConversationId = conversationId,
                                    totalCount = messages.size,
                                    currentIndex = index,
                                    currentMessageId = message.id,
                                    currentSpeakerName = currentSpeakerName,
                                    nextSpeakerName = nextSpeakerName,
                                    isQueueActive = true,
                                )
                            } else {
                                AudioQueueUiState()
                            },
                        )
                    }

                    skipCurrentQueueItemRequested = false
                    var startedPlayback = false
                    val itemJob = launch {
                        startedPlayback = synthesizeAndStartSingleMessage(
                            conversationId = conversationId,
                            message = message,
                            forceRegenerate = forceRegenerate,
                            resolvedLanguageOverride = resolvedLanguageOverride,
                            expectedGeneration = generation,
                        )
                        if (startedPlayback && isMultiTurnQueue && isActive && audioQueueGeneration == generation) {
                            container.audioPlayer.state.first { state ->
                                when (state) {
                                    is SpeechAudioState.Idle -> true
                                    is SpeechAudioState.Error -> state.messageId == message.id || state.messageId == null
                                    is SpeechAudioState.Playing -> state.messageId != message.id
                                    is SpeechAudioState.Paused -> state.messageId != message.id
                                    is SpeechAudioState.Synthesizing -> false
                                }
                            }
                        }
                    }
                    currentQueueItemJob = itemJob
                    itemJob.join()
                    if (audioQueueGeneration == generation) {
                        currentQueueItemJob = null
                    } else {
                        break
                    }

                    if (skipCurrentQueueItemRequested && audioQueueGeneration == generation) {
                        skipCurrentQueueItemRequested = false
                        transient.update { it.copy(localAudioOverride = null, isDesigningVoice = false) }
                        continue
                    }
                    if (!startedPlayback) {
                        break
                    }
                    val endedState = container.audioPlayer.state.value
                    if (endedState is SpeechAudioState.Error) {
                        break
                    }
                }
            } catch (e: CancellationException) {
                if (audioQueueGeneration == generation) {
                    activeAudioConversationId = null
                    transient.update {
                        it.copy(
                            localAudioOverride = null,
                            isDesigningVoice = false,
                            audioQueueState = AudioQueueUiState(),
                        )
                    }
                }
                throw e
            } finally {
                if (audioQueueGeneration == generation) {
                    currentQueueItemJob = null
                    skipCurrentQueueItemRequested = false
                    val playerState = container.audioPlayer.state.value
                    if (playerState !is SpeechAudioState.Playing && playerState !is SpeechAudioState.Paused) {
                        activeAudioConversationId = null
                    }
                    transient.update { it.copy(audioQueueState = AudioQueueUiState()) }
                }
            }
        }
    }

    private fun resolveSpeakerNameForQueue(
        conversation: Conversation,
        message: ChatMessage,
    ): String {
        if (message.speakerDisplayName.isNotBlank()) return message.speakerDisplayName
        if (conversation.isBookClub && !message.speakerCreatorId.isNullOrBlank()) {
            conversation.participantById(message.speakerCreatorId)?.name?.let { return it }
        }
        return when (message.speakerPerspective) {
            SpeakerPerspective.TRANSLATOR -> conversation.work.translatorName.ifBlank { "Translator" }
            SpeakerPerspective.FOREWORD -> conversation.work.forewordAuthorName.ifBlank {
                conversation.work.normalizedForewordRoleLabel
            }
            SpeakerPerspective.CREATOR -> conversation.creator.name
        }
    }

    private suspend fun synthesizeAndStartSingleMessage(
        conversationId: String,
        message: ChatMessage,
        forceRegenerate: Boolean,
        resolvedLanguageOverride: ResolvedResponseLanguage?,
        expectedGeneration: Long,
    ): Boolean {
        if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return false
        val conversation = container.conversationRepository.conversations.value
            .firstOrNull { it.id == conversationId } ?: return false
        val settings = container.settingsRepository.settings.value
        val effectiveApiKey = settings.geminiApiKey.ifBlank { container.defaultGeminiApiKey }
        val isBookClubSpeaker = conversation.isBookClub && !message.speakerCreatorId.isNullOrBlank()
        val isTranslatorSpeaker = !conversation.isBookClub &&
            message.speakerPerspective == SpeakerPerspective.TRANSLATOR &&
            conversation.lockedTranslatorVoiceProfile != null
        val isForewordSpeaker = !conversation.isBookClub &&
            message.speakerPerspective == SpeakerPerspective.FOREWORD &&
            conversation.lockedForewordVoiceProfile != null
        val messageCoAuthorName = if (
            !conversation.isBookClub &&
            message.speakerPerspective == SpeakerPerspective.CREATOR &&
            message.speakerDisplayName.isNotBlank() &&
            !message.speakerDisplayName.equals(conversation.creator.name, ignoreCase = true)
        ) {
            message.speakerDisplayName
        } else {
            null
        }
        var voiceProfile = when {
            conversation.isBookClub -> conversation.voiceProfileForParticipant(message.speakerCreatorId)
            else -> conversation.voiceProfileFor(
                perspective = message.speakerPerspective,
                coAuthorName = messageCoAuthorName,
            )
        }
        val speakerPersona = if (isBookClubSpeaker) {
            conversation.participantById(message.speakerCreatorId!!) ?: conversation.creator
        } else {
            conversation.creator
        }
        val resolvedLanguage = resolvedLanguageOverride ?: LanguageCatalog.resolveResponseLanguage(
            work = conversation.work,
            creator = speakerPersona,
            settings = settings,
            conversationOverride = conversation.responseLanguageOverride,
        )
        val samePrimaryLanguageAsProfile = LanguageCatalog.samePrimaryLanguage(
            resolvedLanguage.bcp47LanguageCode,
            voiceProfile.languageCode,
        )

        suspend fun persistVoiceDesign(designedId: String?, expiresAtIso: String?) {
            when {
                isBookClubSpeaker -> {
                    container.conversationRepository.updateLockedParticipantVoiceProfileDesign(
                        conversationId = conversationId,
                        creatorId = message.speakerCreatorId!!,
                        designedVoiceId = designedId,
                        expiresAtIso = expiresAtIso,
                    )
                }
                isTranslatorSpeaker -> {
                    container.conversationRepository.updateLockedTranslatorVoiceProfileDesign(
                        conversationId = conversationId,
                        designedVoiceId = designedId,
                        expiresAtIso = expiresAtIso,
                    )
                }
                isForewordSpeaker -> {
                    container.conversationRepository.updateLockedForewordVoiceProfileDesign(
                        conversationId = conversationId,
                        designedVoiceId = designedId,
                        expiresAtIso = expiresAtIso,
                    )
                }
                messageCoAuthorName != null -> Unit
                else -> {
                    container.conversationRepository.updateLockedVoiceProfileDesign(
                        conversationId = conversationId,
                        designedVoiceId = designedId,
                        expiresAtIso = expiresAtIso,
                    )
                }
            }
        }

        // Fast path: replay existing cached audio via unified AudioCache (touches LRU timestamp).
        val existingCachedPath = if (!forceRegenerate && !message.localAudioPath.isNullOrBlank()) {
            container.audioCache.resolveExistingPath(message.localAudioPath)
        } else {
            null
        }
        if (existingCachedPath != null) {
            if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return false
            transient.update { it.copy(localAudioOverride = null) }
            val replayResult = container.audioPlayer.playFile(
                messageId = message.id,
                filePath = existingCachedPath,
                voiceName = voiceProfile.effectiveVoiceName(),
            )
            if (replayResult.isSuccess) return true
        }

        if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return false
        transient.update {
            it.copy(
                localAudioOverride = SpeechAudioState.Synthesizing(
                    messageId = message.id,
                    voiceName = voiceProfile.effectiveVoiceName(),
                ),
            )
        }

        // Optional Gemini 3.8 Prompted Voice Design on first TTS turn (or when expired).
        val shouldDesignVoice = settings.usePromptedVoiceDesign &&
            samePrimaryLanguageAsProfile &&
            GeminiModels.isGemini38Tts(voiceProfile.ttsModel) &&
            voiceProfile.accentPolicy != AccentPolicy.NEUTRAL &&
            voiceProfile.accentIntensity != AccentIntensity.OFF &&
            (voiceProfile.designedVoiceId.isNullOrBlank() || voiceProfile.isDesignedVoiceExpired())

        if (shouldDesignVoice) {
            val designCreator = if (isTranslatorSpeaker) {
                val editionKey = conversation.work.normalizedIsbn.ifBlank { "ed" }
                conversation.creator.copy(
                    id = "${conversation.creator.id}-translator-$editionKey",
                    name = conversation.work.translatorName.ifBlank { "Translator" },
                    promptVoiceDesignHint = "",
                )
            } else {
                speakerPersona
            }
            transient.update { it.copy(isDesigningVoice = true) }
            val designResult = try {
                container.geminiTtsService.designPromptedVoice(
                    creator = designCreator,
                    voiceProfile = voiceProfile,
                    apiKey = effectiveApiKey,
                )
            } finally {
                if (audioQueueGeneration == expectedGeneration) {
                    transient.update { it.copy(isDesigningVoice = false) }
                }
            }
            if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return false
            designResult.onSuccess { designed ->
                persistVoiceDesign(designed.voiceId, designed.expiresAtIso)
                voiceProfile = voiceProfile.copy(
                    designedVoiceId = designed.voiceId,
                    designedVoiceExpiresAtIso = designed.expiresAtIso,
                )
            }
        }

        val spokenText = message.spokenText?.takeIf { it.isNotBlank() } ?: message.text

        var synthResult = container.geminiTtsService.synthesizeSpeech(
            text = spokenText,
            voiceProfile = voiceProfile,
            apiKey = effectiveApiKey,
            resolvedLanguage = resolvedLanguage,
        )
        if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return false

        // Safe fallback: if synthesis fails with an active designedVoiceId (e.g. expired or 400/404),
        // clear designedVoiceId while preserving the immutable base prebuiltVoiceName & retry once.
        if (synthResult.isFailure && !voiceProfile.designedVoiceId.isNullOrBlank()) {
            val failure = synthResult.exceptionOrNull()
            val isInvalidDesignCandidate = failure !is MemoriesException.MissingApiKey &&
                failure !is MemoriesException.InvalidApiKey &&
                failure !is MemoriesException.RateLimited &&
                failure !is CancellationException &&
                failure?.cause !is CancellationException
            if (isInvalidDesignCandidate) {
                if (samePrimaryLanguageAsProfile) {
                    persistVoiceDesign(null, null)
                }
                voiceProfile = voiceProfile.copy(
                    designedVoiceId = null,
                    designedVoiceExpiresAtIso = null,
                )
                synthResult = container.geminiTtsService.synthesizeSpeech(
                    text = spokenText,
                    voiceProfile = voiceProfile,
                    apiKey = effectiveApiKey,
                    resolvedLanguage = resolvedLanguage,
                )
                if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return false
            }
        }

        return synthResult.fold(
            onSuccess = { audio ->
                if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return@fold false
                // If GeminiTtsServiceImpl fell back internally from a dead/expired designedVoiceId
                // to the locked base prebuiltVoiceName on a matching-language turn, clear the stale
                // designedVoiceId before recording the message's voiceSignature. On cross-language
                // turns, keep any persisted designedVoiceId intact while recording the base signature.
                if (
                    !voiceProfile.designedVoiceId.isNullOrBlank() &&
                    audio.voiceNameUsed.equals(voiceProfile.prebuiltVoiceName, ignoreCase = true) &&
                    !audio.voiceNameUsed.equals(voiceProfile.designedVoiceId, ignoreCase = true)
                ) {
                    if (samePrimaryLanguageAsProfile) {
                        persistVoiceDesign(null, null)
                    }
                    voiceProfile = voiceProfile.copy(
                        designedVoiceId = null,
                        designedVoiceExpiresAtIso = null,
                    )
                }
                val cachedPath = container.audioCache.save(
                    conversationId = conversationId,
                    messageId = message.id,
                    audio = audio,
                )
                if (!currentCoroutineContext().isActive || audioQueueGeneration != expectedGeneration) return@fold false
                container.conversationRepository.updateMessageAudioPath(
                    conversationId = conversationId,
                    messageId = message.id,
                    localAudioPath = cachedPath.orEmpty(),
                    voiceSignature = voiceProfile.signature(),
                )
                transient.update { it.copy(localAudioOverride = null) }
                val playResult = if (!cachedPath.isNullOrBlank()) {
                    container.audioPlayer.playFile(
                        messageId = message.id,
                        filePath = cachedPath,
                        voiceName = audio.voiceNameUsed.ifBlank { voiceProfile.effectiveVoiceName() },
                    )
                } else {
                    container.audioPlayer.play(message.id, audio)
                }
                playResult.fold(
                    onSuccess = { true },
                    onFailure = { playErr ->
                        if (audioQueueGeneration == expectedGeneration) {
                            transient.update {
                                it.copy(
                                    localAudioOverride = SpeechAudioState.Error(
                                        messageId = message.id,
                                        message = playErr.message ?: "Unable to play audio.",
                                        isRetryable = true,
                                    ),
                                )
                            }
                        }
                        false
                    },
                )
            },
            onFailure = { error ->
                if (
                    !currentCoroutineContext().isActive ||
                    audioQueueGeneration != expectedGeneration ||
                    error is CancellationException ||
                    error.cause is CancellationException
                ) {
                    return@fold false
                }
                transient.update {
                    it.copy(
                        localAudioOverride = SpeechAudioState.Error(
                            messageId = message.id,
                            message = error.message ?: "Voice synthesis failed.",
                            isRetryable = (error as? MemoriesException)?.isRetryable ?: true,
                        ),
                    )
                }
                false
            },
        )
    }

    // --- Voice Recognition (Hold-to-Speak) ---

    fun startVoiceListening(hasRecordPermission: Boolean) {
        val currentState = container.voiceRecognizer.state.value
        if (currentState is VoiceInputState.Listening || currentState is VoiceInputState.PartialResult) {
            return
        }
        if (!container.voiceRecognizer.isAvailable) {
            transient.update {
                it.copy(
                    localVoiceError = VoiceInputState.Error(
                        message = "On-device speech recognition is unavailable here. Type your question below.",
                    ),
                )
            }
            return
        }
        if (!hasRecordPermission) {
            transient.update {
                it.copy(
                    localVoiceError = VoiceInputState.Error(
                        message = "Microphone permission is required for voice questions.",
                    ),
                )
            }
            return
        }
        stopAudioPlayback()
        transient.update { it.copy(localVoiceError = null) }
        val settings = container.settingsRepository.settings.value
        val activeConv = (transient.value.destination as? MemoriesDestination.Chat)?.let { dest ->
            container.conversationRepository.conversations.value.firstOrNull { it.id == dest.conversationId }
        }
        val locale = if (activeConv != null) {
            LanguageCatalog.resolveResponseLanguage(
                work = activeConv.work,
                creator = activeConv.creator,
                settings = settings,
                conversationOverride = activeConv.responseLanguageOverride,
            ).bcp47LanguageCode
        } else {
            LanguageCatalog.byCode(settings.preferredExplanationLanguageCode).bcp47Code
        }.ifBlank { settings.speechLocale.ifBlank { "en-US" } }
        container.voiceRecognizer.startListening(localeTag = locale, holdToSpeak = true)
    }

    fun stopVoiceListening() {
        val currentState = container.voiceRecognizer.state.value
        if (currentState is VoiceInputState.Listening || currentState is VoiceInputState.PartialResult) {
            container.voiceRecognizer.stopListening()
        }
    }

    fun toggleVoiceListening(hasRecordPermission: Boolean) {
        val currentState = container.voiceRecognizer.state.value
        if (currentState is VoiceInputState.Listening || currentState is VoiceInputState.PartialResult) {
            stopVoiceListening()
        } else {
            startVoiceListening(hasRecordPermission)
        }
    }

    fun onRecordPermissionResult(granted: Boolean) {
        if (granted) {
            transient.update {
                it.copy(
                    localVoiceError = null,
                    infoMessage = "Microphone ready — press and hold the mic button to speak.",
                )
            }
        } else {
            transient.update {
                it.copy(
                    localVoiceError = VoiceInputState.Error(
                        message = "Microphone permission denied. You can still type questions anytime.",
                    ),
                )
            }
        }
    }

    fun dismissVoiceError() {
        container.voiceRecognizer.cancel()
        transient.update { it.copy(localVoiceError = null) }
    }

    private fun stopActiveVoiceCapture() {
        val state = container.voiceRecognizer.state.value
        if (state is VoiceInputState.Listening || state is VoiceInputState.PartialResult) {
            container.voiceRecognizer.cancel()
        }
    }

    // --- Settings & Cloud Sync ---

    fun saveGeminiApiKey(apiKey: String) {
        viewModelScope.launch {
            container.settingsRepository.updateGeminiApiKey(apiKey)
            val trimmed = apiKey.trim()
            transient.update { state ->
                val clearStaleApiError = trimmed.isNotEmpty() && state.chatErrorRequiresSettings
                state.copy(
                    chatError = if (clearStaleApiError) null else state.chatError,
                    chatErrorConversationId = if (clearStaleApiError) null else state.chatErrorConversationId,
                    chatErrorRequiresSettings = if (clearStaleApiError) false else state.chatErrorRequiresSettings,
                    infoMessage = if (trimmed.isEmpty()) {
                        "Local Gemini API key cleared."
                    } else {
                        "Gemini API key saved locally (never synced to Firebase)."
                    },
                )
            }
        }
    }

    fun updateChatModel(model: String) {
        updateSyncableSetting(SyncableSettings.Keys.CHAT_MODEL) { it.copy(chatModel = model) }
    }

    fun updateTtsModel(model: String) {
        updateSyncableSetting(SyncableSettings.Keys.TTS_MODEL) { it.copy(ttsModel = model) }
    }

    fun updateAutoSpeakReplies(enabled: Boolean) {
        updateSyncableSetting(SyncableSettings.Keys.AUTO_SPEAK_REPLIES) {
            it.copy(autoSpeakReplies = enabled)
        }
    }

    fun updateStrictPrimarySourceMode(enabled: Boolean) {
        updateSyncableSetting(SyncableSettings.Keys.STRICT_PRIMARY_SOURCE_MODE) {
            it.copy(strictPrimarySourceMode = enabled)
        }
    }

    fun updateShowPrimarySourceCitations(enabled: Boolean) {
        updateSyncableSetting(SyncableSettings.Keys.SHOW_PRIMARY_SOURCE_CITATIONS) {
            it.copy(showPrimarySourceCitations = enabled)
        }
    }

    fun updateAccentPolicy(policy: AccentPolicy) {
        updateSyncableSetting(SyncableSettings.Keys.ACCENT_POLICY) {
            it.copy(accentPolicy = policy)
        }
    }

    fun updateAccentIntensity(intensity: AccentIntensity) {
        updateSyncableSetting(SyncableSettings.Keys.ACCENT_INTENSITY) {
            it.copy(accentIntensity = intensity)
        }
    }

    fun updateUsePromptedVoiceDesign(enabled: Boolean) {
        updateSyncableSetting(SyncableSettings.Keys.USE_PROMPTED_VOICE_DESIGN) {
            it.copy(usePromptedVoiceDesign = enabled)
        }
    }

    // --- Response Language (Global + Per-Book Override) ---

    fun updateDefaultResponseLanguageMode(mode: ResponseLanguageMode) {
        updateSyncableSetting(SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE) {
            it.copy(defaultResponseLanguageMode = mode)
        }
    }

    fun updatePreferredExplanationLanguage(bcp47Code: String) {
        val normalized = LanguageCatalog.byCode(bcp47Code).bcp47Code
        updateSyncableSetting(SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE) {
            it.copy(preferredExplanationLanguageCode = normalized)
        }
    }

    /**
     * Persists or clears (`null` = Follow Global Default) a per-book / per-work response language
     * override in both [SettingsRepository] (keyed by [WorkContext.disambiguationKey]) and, when
     * active in a chat, [ConversationRepository], auto-syncing to Firebase when signed in.
     */
    fun setBookResponseLanguageOverride(
        work: WorkContext,
        conversationId: String? = null,
        mode: ResponseLanguageMode?,
    ) {
        viewModelScope.launch {
            val updatedSettings = container.settingsRepository.setBookLanguageOverride(
                workKey = work.disambiguationKey,
                mode = mode,
            )
            if (conversationId != null) {
                container.conversationRepository.updateResponseLanguageOverride(
                    conversationId = conversationId,
                    mode = mode,
                )
            }
            syncSettingsIfSignedIn(updatedSettings)
            if (conversationId != null) {
                triggerBackgroundConversationSync()
            }
        }
    }

    /**
     * Clears all saved per-book response language overrides and conversation-level overrides so
     * every book and film follows the global Response Language setting.
     */
    fun clearAllBookLanguageOverrides() {
        viewModelScope.launch {
            val nowIso = Instant.now().toString()
            val updatedSettings = container.settingsRepository.updateSettings { current ->
                current.copy(
                    perBookLanguageOverrides = emptyMap(),
                    settingUpdatedAt = current.settingUpdatedAt +
                        (SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES to nowIso),
                    settingsUpdatedAt = nowIso,
                )
            }
            val overriddenConversations = container.conversationRepository.conversations.value
                .filter { it.responseLanguageOverride != null }
            for (conv in overriddenConversations) {
                container.conversationRepository.updateResponseLanguageOverride(conv.id, null)
            }
            transient.update {
                it.copy(infoMessage = "Reset all per-book language overrides to global default.")
            }
            syncSettingsIfSignedIn(updatedSettings)
            if (overriddenConversations.isNotEmpty()) {
                triggerBackgroundConversationSync()
            }
        }
    }

    fun updateFirebaseConfigOverride(config: FirebaseConfig?) {
        viewModelScope.launch {
            val cleaned = config?.let {
                FirebaseConfig(
                    apiKey = it.apiKey.trim(),
                    projectId = it.projectId.trim(),
                    appId = it.appId.trim(),
                    storageBucket = it.storageBucket.trim(),
                    messagingSenderId = it.messagingSenderId.trim(),
                    googleWebClientId = it.googleWebClientId.trim(),
                )
            }?.takeIf { it.isConfigured }

            container.settingsRepository.updateFirebaseConfigOverride(cleaned)
            val effective = container.settingsRepository.effectiveFirebaseConfig.value
            container.cloudSyncService.reconfigure(effective)
            transient.update {
                it.copy(
                    authError = null,
                    infoMessage = if (cleaned != null) {
                        "Runtime Firebase configuration applied."
                    } else {
                        "Reverted to build-time Firebase configuration."
                    },
                )
            }
        }
    }

    fun signInWithGoogle(
        requestGoogleIdToken: (suspend (String) -> Result<String>)? = null,
    ) {
        val firebaseConfig = container.settingsRepository.effectiveFirebaseConfig.value
        if (!firebaseConfig.isConfigured) {
            transient.update {
                it.copy(authError = MemoriesException.FirebaseNotConfigured().message)
            }
            return
        }
        val webClientId = firebaseConfig.googleWebClientId.trim()
        if (webClientId.isEmpty()) {
            transient.update {
                it.copy(
                    authError = "Add a Google Web Client ID in .env or Runtime Firebase Config to enable Google Sign-In.",
                )
            }
            return
        }
        if (requestGoogleIdToken == null) {
            transient.update {
                it.copy(authError = "Google Sign-In launcher is unavailable in this environment.")
            }
            return
        }

        viewModelScope.launch {
            transient.update { it.copy(isAuthBusy = true, authError = null) }
            val tokenResult = requestGoogleIdToken(webClientId)
            tokenResult.fold(
                onSuccess = { idToken ->
                    val signInResult = container.cloudSyncService.signInWithGoogleIdToken(idToken)
                    signInResult.fold(
                        onSuccess = {
                            transient.update {
                                it.copy(isAuthBusy = false, infoMessage = "Signed in with Google. Syncing archive…")
                            }
                            syncNow()
                        },
                        onFailure = { err ->
                            transient.update {
                                it.copy(
                                    isAuthBusy = false,
                                    authError = err.message ?: "Google Sign-In failed.",
                                )
                            }
                        },
                    )
                },
                onFailure = { err ->
                    transient.update {
                        it.copy(
                            isAuthBusy = false,
                            authError = err.message ?: "Google Sign-In was cancelled or failed.",
                        )
                    }
                },
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            transient.update { it.copy(isAuthBusy = true, authError = null) }
            container.cloudSyncService.signOut()
            transient.update {
                it.copy(isAuthBusy = false, infoMessage = "Signed out. Data remains saved locally.")
            }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            transient.update { it.copy(authError = null) }
            val result = container.cloudSyncService.syncAll()
            result.onFailure { err ->
                transient.update {
                    it.copy(authError = err.message ?: "Cloud sync failed. Changes remain saved locally.")
                }
            }
        }
    }

    private fun updateSyncableSetting(
        settingKey: String,
        transform: (AppSettings) -> AppSettings,
    ) {
        viewModelScope.launch {
            val nowIso = Instant.now().toString()
            val updated = container.settingsRepository.updateSettings { current ->
                val next = transform(current)
                next.copy(
                    settingUpdatedAt = next.settingUpdatedAt + (settingKey to nowIso),
                    settingsUpdatedAt = nowIso,
                )
            }
            syncSettingsIfSignedIn(updated)
        }
    }

    private suspend fun syncSettingsIfSignedIn(updatedSettings: AppSettings) {
        if (container.cloudSyncService.authUser.value == null || !updatedSettings.firebaseSyncEnabled) return
        container.cloudSyncService.syncSettings(updatedSettings)
    }

    private fun triggerBackgroundConversationSync() {
        val settings = container.settingsRepository.settings.value
        if (container.cloudSyncService.authUser.value == null || !settings.firebaseSyncEnabled) return
        viewModelScope.launch {
            container.cloudSyncService.syncConversations(
                container.conversationRepository.conversations.value,
            )
        }
    }

    private fun triggerBackgroundReferenceSync() {
        val settings = container.settingsRepository.settings.value
        if (container.cloudSyncService.authUser.value == null || !settings.firebaseSyncEnabled) return
        viewModelScope.launch {
            container.cloudSyncService.syncSavedReferences(
                container.conversationRepository.savedReferences.value,
            )
        }
    }

    override fun onCleared() {
        activeConversationStartJob?.cancel()
        activeConversationStartJob = null
        activeChatJobs.values.forEach { it.cancel() }
        activeChatJobs.clear()
        activeChatJobTokens.clear()
        activeChatJob?.cancel()
        activeChatJob = null
        skipCurrentQueueItemRequested = false
        currentQueueItemJob?.cancel()
        activeTtsJob?.cancel()
        activeAudioConversationId = null
        activeIsbnLookupJob?.cancel()
        activeWorkAutocompleteJob?.cancel()
        container.audioPlayer.stop()
        container.voiceRecognizer.cancel()
        super.onCleared()
    }

    private data class CoreSnapshot(
        val conversations: List<Conversation>,
        val savedReferences: List<SavedReference>,
        val settings: AppSettings,
        val firebaseConfig: FirebaseConfig,
        val local: LocalTransientState,
    )

    private data class ServiceSnapshot(
        val authUser: AuthUser?,
        val syncStatus: SyncStatus,
        val audioState: SpeechAudioState,
        val voiceState: VoiceInputState,
    )

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
    )

    companion object {
        internal const val KEY_DESTINATION_TYPE = "memories_dest_type"
        internal const val KEY_DESTINATION_CONVERSATION_ID = "memories_dest_conv_id"
        internal const val KEY_RETURN_TO_CHAT_ID = "memories_return_chat_id"
        internal const val KEY_LIBRARY_FILTER = "memories_library_filter"
        internal const val KEY_LIBRARY_ISBN_QUERY = "memories_library_isbn_query"
        internal const val KEY_COMPOSER_DRAFTS_JSON = "memories_composer_drafts_json"
        internal const val KEY_COMPOSER_TEXT = "memories_composer_text"

        private const val DEST_LIBRARY = "library"
        private const val DEST_BOOK_CLUB = "book_club"
        private const val DEST_CHAT = "chat"
        private const val DEST_SETTINGS = "settings"
        private const val WORK_AUTOCOMPLETE_DEBOUNCE_MS = 280L
        private const val CREATOR_RESEARCH_DEBOUNCE_MS = 320L
        private const val CREATOR_RESEARCH_SUBMIT_TIMEOUT_MS = 2_500L

        private val STATE_JSON = Json { ignoreUnknownKeys = true }

        private fun restoreTransientState(handle: SavedStateHandle): LocalTransientState {
            val destType = handle.get<String>(KEY_DESTINATION_TYPE)
            val destConvId = handle.get<String>(KEY_DESTINATION_CONVERSATION_ID)?.takeIf { it.isNotBlank() }
            val destination = when {
                destType == DEST_CHAT && destConvId != null -> MemoriesDestination.Chat(destConvId)
                destType == DEST_BOOK_CLUB -> MemoriesDestination.BookClub
                destType == DEST_SETTINGS -> MemoriesDestination.Settings
                else -> MemoriesDestination.Library
            }
            val returnChatId = handle.get<String>(KEY_RETURN_TO_CHAT_ID)?.takeIf { it.isNotBlank() }
            val filterName = handle.get<String>(KEY_LIBRARY_FILTER)
            val libraryFilter = LibraryFilter.entries.firstOrNull { it.name == filterName } ?: LibraryFilter.ALL
            val libraryIsbnQuery = handle.get<String>(KEY_LIBRARY_ISBN_QUERY).orEmpty()

            val draftsJson = handle.get<String>(KEY_COMPOSER_DRAFTS_JSON).orEmpty()
            val parsedDrafts = if (draftsJson.isNotBlank()) {
                runCatching { STATE_JSON.decodeFromString<Map<String, String>>(draftsJson) }
                    .getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val activeComposerFallback = handle.get<String>(KEY_COMPOSER_TEXT).orEmpty()
            val mergedDrafts = if (
                destination is MemoriesDestination.Chat &&
                activeComposerFallback.isNotEmpty() &&
                !parsedDrafts.containsKey(destination.conversationId)
            ) {
                parsedDrafts + (destination.conversationId to activeComposerFallback)
            } else {
                parsedDrafts
            }

            return LocalTransientState(
                destination = destination,
                settingsReturnConversationId = returnChatId,
                libraryFilter = libraryFilter,
                libraryIsbnQuery = libraryIsbnQuery,
                composerDraftsByConversation = mergedDrafts,
            )
        }
    }
}

class MemoriesViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>,
        extras: CreationExtras,
    ): T {
        if (modelClass.isAssignableFrom(MemoriesViewModel::class.java)) {
            val savedStateHandle = runCatching { extras.createSavedStateHandle() }
                .getOrElse { SavedStateHandle() }
            return MemoriesViewModel(
                container = container,
                savedStateHandle = savedStateHandle,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MemoriesViewModel::class.java)) {
            return MemoriesViewModel(
                container = container,
                savedStateHandle = SavedStateHandle(),
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
