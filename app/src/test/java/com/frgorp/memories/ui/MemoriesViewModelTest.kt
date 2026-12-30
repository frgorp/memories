package com.frgorp.memories.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.frgorp.memories.TestFixtures
import com.frgorp.memories.di.AppContainer
import com.frgorp.memories.domain.AudioCache
import com.frgorp.memories.domain.AudioPlayer
import com.frgorp.memories.domain.CloudSyncService
import com.frgorp.memories.domain.ClubSpeakerTurn
import com.frgorp.memories.domain.ConversationRepository
import com.frgorp.memories.domain.CreatorChatService
import com.frgorp.memories.domain.CreatorReply
import com.frgorp.memories.domain.DesignedVoiceResult
import com.frgorp.memories.domain.GeminiTtsService
import com.frgorp.memories.domain.IsbnLookupService
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.domain.VoiceRecognizer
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
import com.frgorp.memories.model.GeminiVoiceCatalog
import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.SynthesizedAudio
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkAutocompleteSuggestion
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MemoriesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startCuratedConversationLocksVoiceAndNavigatesToChat() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.destination is MemoriesDestination.Chat)
        val active = state.activeConversation
        assertNotNull(active)
        assertEquals("Marcus Aurelius", active!!.creator.name)
        assertEquals("Meditations", active.work.title)
        assertEquals("Charon", active.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(
            VoiceProfile.deterministicSeedFrom("marcus-aurelius:${active.id}"),
            active.lockedVoiceProfile.voiceSeed,
        )

        collectJob.cancel()
    }

    @Test
    fun sendMessageAppendsCitedReplyTriggersAutoSpeakAndRecordsVoiceSignature() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        viewModel.startConversation(kurosawa, kurosawa.defaultWorks.first())
        advanceUntilIdle()

        val pinnedScene = ContextReference(
            workType = WorkType.MOVIE,
            workTitle = "Rashomon",
            sectionOrScene = "Grove Testimony",
            pageOrTimestamp = "00:38:10",
            excerptOrPlotline = "Why do all four accounts contradict each other?",
        )
        viewModel.updatePinnedReference(pinnedScene)
        advanceUntilIdle()

        viewModel.updateComposerText("Is there a hidden factual truth in the grove?")
        viewModel.sendMessage()
        advanceUntilIdle()

        val conv = viewModel.uiState.value.activeConversation!!
        assertEquals(2, conv.messages.size)
        assertEquals(MessageRole.USER, conv.messages[0].role)
        assertEquals(pinnedScene, conv.messages[0].contextReference)

        val creatorMsg = conv.messages[1]
        assertEquals(MessageRole.CREATOR, creatorMsg.role)
        assertEquals(1, creatorMsg.citations.size)
        assertEquals(conv.lockedVoiceProfile.signature(), creatorMsg.voiceSignature)
        assertEquals(1, fakeContainer.fakeTts.synthesizeCalls.size)
        assertEquals(1, fakeContainer.fakeAudio.playedMessageIds.size)

        collectJob.cancel()
    }

    @Test
    fun promptedVoiceDesignFallsBackSafelyToLockedPrebuiltVoiceOnInvalidDesignError() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings {
            it.copy(
                usePromptedVoiceDesign = true,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            )
        }
        fakeContainer.fakeTts.failWhenDesignedVoicePresent = true

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        viewModel.sendMessage("Speak to me of inner retreat.")
        advanceUntilIdle()

        // First call attempted designed voice, failed, cleared design ID, and retried with locked base voice.
        assertEquals(1, fakeContainer.fakeTts.designCalls)
        assertEquals(2, fakeContainer.fakeTts.synthesizeCalls.size)
        assertEquals("voice_designed_123", fakeContainer.fakeTts.synthesizeCalls[0].designedVoiceId)
        assertNull(fakeContainer.fakeTts.synthesizeCalls[1].designedVoiceId)
        assertEquals("Charon", fakeContainer.fakeTts.synthesizeCalls[1].prebuiltVoiceName)

        val conv = viewModel.uiState.value.activeConversation!!
        assertNull(conv.lockedVoiceProfile.designedVoiceId)
        assertEquals("Charon", conv.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(1, fakeContainer.fakeAudio.playedMessageIds.size)

        collectJob.cancel()
    }

    @Test
    fun syncableSettingTriggersCloudSyncWhenSignedInButApiKeyNeverSyncs() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeCloud.setSignedIn(AuthUser(uid = "uid-42"))

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.saveGeminiApiKey("AIza-secret-local-only")
        advanceUntilIdle()
        assertEquals("AIza-secret-local-only", fakeContainer.fakeSettings.settings.value.geminiApiKey)
        assertEquals(0, fakeContainer.fakeCloud.syncSettingsCalls)

        viewModel.updateAccentIntensity(AccentIntensity.SUBTLE)
        advanceUntilIdle()
        assertEquals(1, fakeContainer.fakeCloud.syncSettingsCalls)
        assertEquals(AccentIntensity.SUBTLE, fakeContainer.fakeSettings.settings.value.accentIntensity)
        assertTrue(
            fakeContainer.fakeSettings.settings.value.settingUpdatedAt
                .containsKey(SyncableSettings.Keys.ACCENT_INTENSITY),
        )

        collectJob.cancel()
    }

    @Test
    fun customWorkCreationLocksVoiceAndPinsInitialReference() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.createCustomConversation(
            CustomWorkRequest(
                workType = WorkType.MOVIE,
                workTitle = "Persona",
                creatorName = "Ingmar Bergman",
                eraAndOrigin = "Fårö, Sweden",
                yearOrEra = "1966",
                voiceGender = VoiceGender.MALE,
                preferredVoiceName = "Schedar",
                initialSectionOrScene = "Opening projector sequence",
                initialExcerptOrPlotline = "Why does the film strip appear to burn mid-movie?",
            ),
        )
        advanceUntilIdle()

        val active = viewModel.uiState.value.activeConversation!!
        assertEquals(WorkType.MOVIE, active.work.workType)
        assertEquals("Persona", active.work.title)
        assertEquals("Schedar", active.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals("Opening projector sequence", active.work.activeReference?.sectionOrScene)

        collectJob.cancel()
    }

    @Test
    fun unavailableVoiceRecognizerSurfacesGracefulInlineError() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.toggleVoiceListening(hasRecordPermission = true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.voiceInputState is VoiceInputState.Error)
        collectJob.cancel()
    }

    @Test
    fun unifiedAudioCachePersistsSynthesizedClipsAndPlaysDirectlyViaPlayFile() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val mp3Payload = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x11, 0x22)
        fakeContainer.fakeTts.nextMimeType = "audio/mpeg"
        fakeContainer.fakeTts.nextAudioBytes = mp3Payload
        fakeContainer.fakeTts.nextIsWavEncoded = false

        val viewModel = MemoriesViewModel(container = fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        viewModel.sendMessage("First question (MP3 response)")
        advanceUntilIdle()

        val firstCreatorMsg = viewModel.uiState.value.activeConversation!!.messages.last()
        val mp3Path = firstCreatorMsg.localAudioPath
        assertNotNull(mp3Path)
        assertTrue("Expected .mp3 extension, got $mp3Path", mp3Path!!.endsWith(".mp3"))
        assertEquals(1, fakeContainer.fakeAudioCache.savedCalls.size)
        assertEquals(listOf(mp3Path), fakeContainer.fakeAudio.playedFilePaths)
        assertTrue(
            "Expected playFile() instead of play(bytes) to avoid double temp-file write",
            fakeContainer.fakeAudio.playedBytesMessageIds.isEmpty(),
        )

        // Replaying the message resolves existing cached path (touching LRU) without re-synthesizing
        viewModel.replayMessage(firstCreatorMsg)
        advanceUntilIdle()
        assertEquals(1, fakeContainer.fakeTts.synthesizeCalls.size)
        assertEquals(listOf(mp3Path), fakeContainer.fakeAudioCache.resolvedPaths)
        assertEquals(2, fakeContainer.fakeAudio.playedFilePaths.size)

        // Raw PCM turn delegates to AudioCache as .wav and plays directly via playFile()
        fakeContainer.fakeTts.nextMimeType = "audio/L16;codec=pcm;rate=24000"
        fakeContainer.fakeTts.nextAudioBytes = byteArrayOf(1, 2, 3, 4)
        fakeContainer.fakeTts.nextIsWavEncoded = false

        viewModel.sendMessage("Second question (raw PCM response)")
        advanceUntilIdle()

        val secondCreatorMsg = viewModel.uiState.value.activeConversation!!.messages.last()
        val wavPath = secondCreatorMsg.localAudioPath
        assertNotNull(wavPath)
        assertTrue("Expected .wav extension, got $wavPath", wavPath!!.endsWith(".wav"))
        assertEquals(2, fakeContainer.fakeAudioCache.savedCalls.size)
        assertEquals(wavPath, fakeContainer.fakeAudio.playedFilePaths.last())

        collectJob.cancel()
    }

    @Test
    fun serviceLevelDesignedVoiceFallbackClearsStaleDesignIdAndRecordsBaseVoiceSignature() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings {
            it.copy(
                usePromptedVoiceDesign = true,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            )
        }
        // Mimic GeminiTtsServiceImpl returning Result.success with base prebuiltVoiceName after internal 404 fallback
        fakeContainer.fakeTts.simulateServiceLevelBaseVoiceFallback = true

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        viewModel.sendMessage("How should one meet adversity?")
        advanceUntilIdle()

        val conv = viewModel.uiState.value.activeConversation!!
        assertEquals(1, fakeContainer.fakeTts.designCalls)
        assertEquals(1, fakeContainer.fakeTts.synthesizeCalls.size)
        assertNull(conv.lockedVoiceProfile.designedVoiceId)
        assertNull(conv.lockedVoiceProfile.designedVoiceExpiresAtIso)
        assertEquals("Charon", conv.lockedVoiceProfile.prebuiltVoiceName)

        val creatorMsg = conv.messages.last()
        assertEquals(conv.lockedVoiceProfile.signature(), creatorMsg.voiceSignature)
        assertTrue(creatorMsg.voiceSignature!!.startsWith("voice=Charon|base=Charon|"))
        assertFalse(creatorMsg.voiceSignature!!.contains("voice_designed_123"))

        collectJob.cancel()
    }

    @Test
    fun translatedBookLocksDistinctAuthorAndTranslatorVoicesAndRoutesSideBySidePerspective() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        viewModel.startConversation(marcus, haysEdition)
        advanceUntilIdle()

        val initialConv = viewModel.uiState.value.activeConversation!!
        assertTrue(initialConv.supportsTranslatorPerspective)
        val authorVoice = initialConv.lockedVoiceProfile
        val translatorVoice = initialConv.lockedTranslatorVoiceProfile
        assertNotNull(translatorVoice)
        assertNotEquals(authorVoice.prebuiltVoiceName, translatorVoice!!.prebuiltVoiceName)
        assertNotEquals(authorVoice.voiceSeed, translatorVoice.voiceSeed)

        // Turn 1: Author perspective (original Koine Greek)
        viewModel.sendMessage("What did you mean by inner citadel?")
        advanceUntilIdle()
        assertEquals(SpeakerPerspective.CREATOR, fakeContainer.fakeChat.lastPerspective)
        assertEquals(authorVoice.prebuiltVoiceName, fakeContainer.fakeTts.synthesizeCalls.last().prebuiltVoiceName)

        // Turn 2: Quick side-by-side ask Translator (scoped strictly to Hays ISBN)
        viewModel.askPerspectiveAboutCurrentPassage(SpeakerPerspective.TRANSLATOR)
        advanceUntilIdle()

        val afterTranslatorConv = viewModel.uiState.value.activeConversation!!
        assertEquals(SpeakerPerspective.TRANSLATOR, afterTranslatorConv.activeSpeakerPerspective)
        assertEquals(SpeakerPerspective.TRANSLATOR, fakeContainer.fakeChat.lastPerspective)
        assertEquals(translatorVoice.prebuiltVoiceName, fakeContainer.fakeTts.synthesizeCalls.last().prebuiltVoiceName)

        val translatorMsg = afterTranslatorConv.messages.last()
        assertEquals(SpeakerPerspective.TRANSLATOR, translatorMsg.speakerPerspective)
        assertEquals(haysEdition.translatorName, translatorMsg.speakerDisplayName)
        assertEquals(translatorVoice.signature(), translatorMsg.voiceSignature)

        collectJob.cancel()
    }

    @Test
    fun customTranslatedBookNormalizesIsbnAndLocksDistinctTranslatorVoice() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.createCustomConversation(
            CustomWorkRequest(
                workType = WorkType.BOOK,
                workTitle = "The Odyssey",
                creatorName = "Homer",
                isbn = "978-0-393-35625-0",
                editionLabel = "W. W. Norton, 2018",
                originalLanguage = "Homeric Greek",
                translatorName = "Emily Wilson",
                voiceGender = VoiceGender.MALE,
                preferredVoiceName = "Charon",
            ),
        )
        advanceUntilIdle()

        val conv = viewModel.uiState.value.activeConversation!!
        assertEquals("9780393356250", conv.work.normalizedIsbn)
        assertTrue(conv.supportsTranslatorPerspective)
        assertNotNull(conv.lockedTranslatorVoiceProfile)
        assertNotEquals("Charon", conv.lockedTranslatorVoiceProfile!!.prebuiltVoiceName)

        collectJob.cancel()
    }

    @Test
    fun translatorPromptedVoiceDesignUsesTranslatorPersonaWithoutAuthorHintOrMutatingAuthorVoice() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings {
            it.copy(
                usePromptedVoiceDesign = true,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            )
        }
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        viewModel.startConversation(marcus, haysEdition)
        advanceUntilIdle()

        viewModel.selectSpeakerPerspective(SpeakerPerspective.TRANSLATOR)
        advanceUntilIdle()
        viewModel.sendMessage("Why did you render choridion as retreat?")
        advanceUntilIdle()

        val designedCreator = fakeContainer.fakeTts.lastDesignCreator
        assertNotNull(designedCreator)
        assertEquals("Gregory Hays", designedCreator!!.name)
        assertEquals("", designedCreator.promptVoiceDesignHint)
        assertEquals("marcus-aurelius-translator-${haysEdition.normalizedIsbn}", designedCreator.id)

        val conv = viewModel.uiState.value.activeConversation!!
        assertNull(conv.lockedVoiceProfile.designedVoiceId)
        assertEquals("voice_designed_123", conv.lockedTranslatorVoiceProfile?.designedVoiceId)

        collectJob.cancel()
    }

    @Test
    fun scannedExistingArchiveIsbnReopensConversationAndUnmatchedIsbnTriggersLookup() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.nextResult = Result.success(
            IsbnBookMetadata(
                isbn = "9780812968255",
                title = "Meditations",
                authors = listOf("Marcus Aurelius"),
                publisher = "Modern Library",
                publishedYear = "2002",
                editionLabel = "Modern Library, 2002",
                originalLanguage = "Koine Greek",
                translatorName = "Gregory Hays",
                sourceLabel = "Open Library",
            ),
        )
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        // Not yet in user's archive -> prefills + New Work and triggers online ISBN lookup (no hardcoded catalog)
        viewModel.onIsbnScannedFromLibrary("978-0-8129-6825-5")
        advanceUntilIdle()
        assertEquals(MemoriesDestination.Library, viewModel.uiState.value.destination)
        assertEquals("978-0-8129-6825-5", viewModel.uiState.value.pendingCustomWorkPrefill?.isbn)
        assertEquals(listOf("9780812968255"), fakeContainer.fakeIsbnLookup.lookupCalls)

        // Once the user adds the book to their archive, scanning its ISBN reopens it directly
        val marcus = TestFixtures.marcusAurelius
        val hays = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        viewModel.startConversation(marcus, hays)
        advanceUntilIdle()
        val createdId = viewModel.uiState.value.activeConversation!!.id
        viewModel.navigateToLibrary()
        advanceUntilIdle()

        viewModel.onIsbnScannedFromLibrary("978-0-8129-6825-5")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(MemoriesDestination.Chat(createdId), state.destination)
        assertEquals("Marcus Aurelius", state.activeConversation?.creator?.name)
        assertEquals("Gregory Hays", state.activeConversation?.work?.translatorName)
        assertEquals("9780812968255", state.activeConversation?.work?.normalizedIsbn)
        assertEquals(1, fakeContainer.fakeIsbnLookup.lookupCalls.size)

        collectJob.cancel()
    }

    @Test
    fun scannedNonCuratedIsbnPrefillsCustomWorkAndPopulatesMetadataFromLookup() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.nextResult = Result.success(
            IsbnBookMetadata(
                isbn = "9780393356250",
                title = "The Odyssey",
                authors = listOf("Homer"),
                publisher = "W. W. Norton",
                publishedYear = "2018",
                editionLabel = "W. W. Norton, 2018",
                originalLanguage = "Ancient Greek",
                translatorName = "Emily Wilson",
                sourceLabel = "Open Library",
            ),
        )
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.onIsbnScannedFromLibrary("9780393356250")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.pendingCustomWorkPrefill)
        assertEquals("978-0-3933-5625-0", state.pendingCustomWorkPrefill?.isbn)
        assertTrue(state.isbnLookupState is IsbnLookupUiState.Found)
        val found = state.isbnLookupState as IsbnLookupUiState.Found
        assertEquals("The Odyssey", found.metadata.title)
        assertEquals("Emily Wilson", found.metadata.translatorName)
        assertEquals(listOf("9780393356250"), fakeContainer.fakeIsbnLookup.lookupCalls)

        collectJob.cancel()
    }

    @Test
    fun isbnLookupOfflineOrNullFallsBackCleanlyToManualEntryHint() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.nextResult = Result.success(null)
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.lookupBookByIsbn("9780393356250")
        advanceUntilIdle()

        val state = viewModel.uiState.value.isbnLookupState
        assertTrue(state is IsbnLookupUiState.NotFound)
        assertTrue((state as IsbnLookupUiState.NotFound).message.contains("fill in book details"))

        collectJob.cancel()
    }

    @Test
    fun saveOrUpdateNotePersistsWithIsbnAndAutoSyncsWhenSignedInWithGoogle() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeCloud.setSignedIn(AuthUser(uid = "uid-google-notes"))
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.saveOrUpdateNote(
            NoteDraftRequest(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                creatorName = "Marcus Aurelius",
                isbn = "978-0-8129-6825-5",
                sectionOrScene = "Book IV, §3",
                pageOrTimestamp = "p. 37",
                excerptOrPlotline = "Retreat into your own mind.",
                personalReflection = "Compare choridion against Hard's edition.",
            ),
        )
        advanceUntilIdle()

        assertEquals(1, fakeContainer.fakeConversations.savedReferences.value.size)
        val created = fakeContainer.fakeConversations.savedReferences.value.first()
        assertEquals("9780812968255", created.isbn)
        assertEquals("Compare choridion against Hard's edition.", created.reference.readerQuestionContext)
        assertEquals(1, fakeContainer.fakeCloud.syncReferencesCalls)

        viewModel.saveOrUpdateNote(
            NoteDraftRequest(
                existingId = created.id,
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                creatorName = "Marcus Aurelius",
                isbn = "978-0-8129-6825-5",
                sectionOrScene = "Book IV, §3",
                pageOrTimestamp = "p. 37",
                excerptOrPlotline = "Retreat into your own mind.",
                personalReflection = "Updated Stoic reflection.",
            ),
        )
        advanceUntilIdle()

        assertEquals(1, fakeContainer.fakeConversations.savedReferences.value.size)
        assertEquals(
            "Updated Stoic reflection.",
            fakeContainer.fakeConversations.savedReferences.value.first().reference.readerQuestionContext,
        )
        assertEquals(2, fakeContainer.fakeCloud.syncReferencesCalls)

        collectJob.cancel()
    }

    @Test
    fun globalResponseLanguageSettingsPersistStampLwwAndResolveAcrossBooks() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeCloud.setSignedIn(AuthUser(uid = "uid-lang-global"))
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.updatePreferredExplanationLanguage("zh-CN")
        advanceUntilIdle()
        viewModel.updateDefaultResponseLanguageMode(ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
        advanceUntilIdle()

        val settings = fakeContainer.fakeSettings.settings.value
        assertEquals("zh-CN", settings.preferredExplanationLanguageCode)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, settings.defaultResponseLanguageMode)
        assertTrue(settings.settingUpdatedAt.containsKey(SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE))
        assertTrue(settings.settingUpdatedAt.containsKey(SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE))
        assertEquals(2, fakeContainer.fakeCloud.syncSettingsCalls)

        val luXun = TestFixtures.findById("lu-xun")!!
        val resolved = LanguageCatalog.resolveResponseLanguage(luXun.defaultWorks.first(), luXun, settings)
        assertEquals("zh-CN", resolved.bcp47LanguageCode)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, resolved.mode)
        assertFalse(resolved.isCrossLanguage)

        collectJob.cancel()
    }

    @Test
    fun perBookLanguageOverrideOverridesGlobalInBothDirectionsForChatTtsAndVoiceInput() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeVoice.available = true
        fakeContainer.fakeCloud.setSignedIn(AuthUser(uid = "uid-lang-book"))
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.first()
        viewModel.startConversation(luXun, ahQ)
        advanceUntilIdle()

        val conv = viewModel.uiState.value.activeConversation!!
        val lockedVoiceName = conv.lockedVoiceProfile.prebuiltVoiceName
        val lockedVoiceSeed = conv.lockedVoiceProfile.voiceSeed

        // Global = EXPLANATION_LANGUAGE (en-US) -> cross-language English explanation + en-US TTS & STT
        viewModel.sendMessage("Why does Ah-Q invent 'spiritual victory'?")
        advanceUntilIdle()
        assertEquals("en-US", fakeContainer.fakeChat.lastResolvedLanguage?.bcp47LanguageCode)
        assertTrue(fakeContainer.fakeChat.lastResolvedLanguage?.isCrossLanguage == true)
        assertFalse(fakeContainer.fakeChat.lastResolvedLanguage?.isBookOverride == true)
        assertEquals("en-US", fakeContainer.fakeTts.synthesizeLanguageCalls.last()?.bcp47LanguageCode)
        assertEquals(lockedVoiceName, fakeContainer.fakeTts.synthesizeCalls.last().prebuiltVoiceName)
        assertEquals(lockedVoiceSeed, fakeContainer.fakeTts.synthesizeCalls.last().voiceSeed)

        viewModel.toggleVoiceListening(hasRecordPermission = true)
        assertEquals("en-US", fakeContainer.fakeVoice.startedLocales.last())

        // Per-book override -> NATIVE_WORK_LANGUAGE (Mandarin Chinese zh-CN) overrides Global English
        viewModel.setBookResponseLanguageOverride(
            work = conv.work,
            conversationId = conv.id,
            mode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
        )
        advanceUntilIdle()

        assertEquals(
            ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            fakeContainer.fakeSettings.settings.value.perBookLanguageOverrides[conv.work.disambiguationKey],
        )
        assertEquals(
            ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            viewModel.uiState.value.activeConversation?.responseLanguageOverride,
        )
        assertEquals(1, fakeContainer.fakeCloud.syncSettingsCalls)

        viewModel.sendMessage("请谈谈阿Q的精神胜利法。")
        advanceUntilIdle()
        assertEquals("zh-CN", fakeContainer.fakeChat.lastResolvedLanguage?.bcp47LanguageCode)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, fakeContainer.fakeChat.lastResolvedLanguage?.mode)
        assertTrue(fakeContainer.fakeChat.lastResolvedLanguage?.isBookOverride == true)
        assertFalse(fakeContainer.fakeChat.lastResolvedLanguage?.isCrossLanguage == true)
        assertEquals("zh-CN", fakeContainer.fakeTts.synthesizeLanguageCalls.last()?.bcp47LanguageCode)
        // Locked voice identity stays identical across language switches!
        assertEquals(lockedVoiceName, fakeContainer.fakeTts.synthesizeCalls.last().prebuiltVoiceName)
        assertEquals(lockedVoiceSeed, fakeContainer.fakeTts.synthesizeCalls.last().voiceSeed)

        viewModel.toggleVoiceListening(hasRecordPermission = true)
        assertEquals("zh-CN", fakeContainer.fakeVoice.startedLocales.last())

        // Reverse direction: Global = NATIVE_WORK_LANGUAGE, per-book override = EXPLANATION_LANGUAGE (en-US)
        viewModel.updateDefaultResponseLanguageMode(ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
        advanceUntilIdle()
        viewModel.setBookResponseLanguageOverride(
            work = conv.work,
            conversationId = conv.id,
            mode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
        )
        advanceUntilIdle()

        viewModel.sendMessage("Please explain this passage in English.")
        advanceUntilIdle()
        assertEquals("en-US", fakeContainer.fakeChat.lastResolvedLanguage?.bcp47LanguageCode)
        assertEquals(ResponseLanguageMode.EXPLANATION_LANGUAGE, fakeContainer.fakeChat.lastResolvedLanguage?.mode)
        assertTrue(fakeContainer.fakeChat.lastResolvedLanguage?.isCrossLanguage == true)
        assertTrue(fakeContainer.fakeChat.lastResolvedLanguage?.isBookOverride == true)
        assertEquals("en-US", fakeContainer.fakeTts.synthesizeLanguageCalls.last()?.bcp47LanguageCode)
        assertEquals(lockedVoiceName, fakeContainer.fakeTts.synthesizeCalls.last().prebuiltVoiceName)
        assertEquals(lockedVoiceSeed, fakeContainer.fakeTts.synthesizeCalls.last().voiceSeed)

        viewModel.toggleVoiceListening(hasRecordPermission = true)
        assertEquals("en-US", fakeContainer.fakeVoice.startedLocales.last())

        // Clear per-book override -> follows Global (NATIVE_WORK_LANGUAGE -> zh-CN)
        viewModel.setBookResponseLanguageOverride(
            work = conv.work,
            conversationId = conv.id,
            mode = null,
        )
        advanceUntilIdle()
        assertNull(fakeContainer.fakeSettings.settings.value.perBookLanguageOverrides[conv.work.disambiguationKey])
        assertNull(viewModel.uiState.value.activeConversation?.responseLanguageOverride)

        viewModel.sendMessage("回到全局语言设置。")
        advanceUntilIdle()
        assertEquals("zh-CN", fakeContainer.fakeChat.lastResolvedLanguage?.bcp47LanguageCode)
        assertFalse(fakeContainer.fakeChat.lastResolvedLanguage?.isBookOverride == true)

        collectJob.cancel()
    }

    @Test
    fun clearAllBookLanguageOverridesResetsSettingsAndActiveConversations() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val luXun = TestFixtures.findById("lu-xun")!!
        viewModel.startConversation(luXun, luXun.defaultWorks.first())
        advanceUntilIdle()
        val conv = viewModel.uiState.value.activeConversation!!

        viewModel.setBookResponseLanguageOverride(conv.work, conv.id, ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
        advanceUntilIdle()
        assertEquals(1, fakeContainer.fakeSettings.settings.value.perBookLanguageOverrides.size)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, viewModel.uiState.value.activeConversation?.responseLanguageOverride)

        viewModel.clearAllBookLanguageOverrides()
        advanceUntilIdle()
        assertTrue(fakeContainer.fakeSettings.settings.value.perBookLanguageOverrides.isEmpty())
        assertNull(viewModel.uiState.value.activeConversation?.responseLanguageOverride)
        assertTrue(viewModel.uiState.value.infoMessage?.contains("Reset all per-book language overrides") == true)

        collectJob.cancel()
    }

    @Test
    fun customWorkCreationPersistsPerBookResponseLanguageOverrideImmediately() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.createCustomConversation(
            CustomWorkRequest(
                workType = WorkType.BOOK,
                workTitle = "To Live",
                creatorName = "Yu Hua",
                originalLanguage = "Mandarin Chinese",
                voiceGender = VoiceGender.MALE,
                preferredVoiceName = "Sadaltager",
                responseLanguageOverride = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            ),
        )
        advanceUntilIdle()

        val active = viewModel.uiState.value.activeConversation!!
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, active.responseLanguageOverride)
        assertEquals(
            ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            fakeContainer.fakeSettings.settings.value.perBookLanguageOverrides[active.work.disambiguationKey],
        )

        viewModel.sendMessage("福贵为什么总能活下去？")
        advanceUntilIdle()
        assertEquals("zh-CN", fakeContainer.fakeChat.lastResolvedLanguage?.bcp47LanguageCode)
        assertEquals("zh-CN", fakeContainer.fakeTts.synthesizeLanguageCalls.last()?.bcp47LanguageCode)

        collectJob.cancel()
    }

    @Test
    fun crossLanguageTurnPreservesEnglishDesignedVoiceIdWhenTtsFallsBackToLockedPrebuiltVoice() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings {
            it.copy(
                usePromptedVoiceDesign = true,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            )
        }
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val luXun = TestFixtures.findById("lu-xun")!!
        viewModel.startConversation(luXun, luXun.defaultWorks.first())
        advanceUntilIdle()

        // Turn 1 (English explanation): designs prompted voice for en-US
        viewModel.sendMessage("Explain the iron house metaphor.")
        advanceUntilIdle()
        val afterTurn1 = viewModel.uiState.value.activeConversation!!
        assertEquals("voice_designed_123", afterTurn1.lockedVoiceProfile.designedVoiceId)

        // Switch to Native Mandarin (zh-CN) & simulate service-level language-compatibility fallback to locked prebuilt voice
        fakeContainer.fakeTts.simulateServiceLevelBaseVoiceFallback = true
        viewModel.setBookResponseLanguageOverride(afterTurn1.work, afterTurn1.id, ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
        advanceUntilIdle()

        viewModel.sendMessage("请用中文解释铁屋子。")
        advanceUntilIdle()

        val afterTurn2 = viewModel.uiState.value.activeConversation!!
        // Persisted English designedVoiceId remains intact for future English turns!
        assertEquals("voice_designed_123", afterTurn2.lockedVoiceProfile.designedVoiceId)
        assertEquals("zh-CN", fakeContainer.fakeTts.synthesizeLanguageCalls.last()?.bcp47LanguageCode)
        val zhMsg = afterTurn2.messages.last()
        assertTrue(zhMsg.voiceSignature?.startsWith("voice=Sadaltager|base=Sadaltager|") == true)

        collectJob.cancel()
    }

    private fun stoicismBookClubRequest(): BookClubSetupRequest = BookClubSetupRequest(
        work = TestFixtures.findWorkById("meditations-hays")!!,
        participants = listOf(
            TestFixtures.marcusAurelius,
            TestFixtures.seneca,
            TestFixtures.dostoevsky,
        ),
        title = "Stoicism Meets St. Petersburg",
    )

    private fun creationBookClubRequest(): BookClubSetupRequest = BookClubSetupRequest(
        work = TestFixtures.findWorkById("frankenstein")!!,
        participants = listOf(
            TestFixtures.maryShelley,
            TestFixtures.janeAusten,
        ),
        title = "Creation & Irony",
    )

    @Test
    fun startBookClubCustomTablesLockDistinctVoicesEvenOnCollidingDefaults() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        // 1. Curated preset: Stoicism Meets St. Petersburg (3 distinct voices)
        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        val presetConv = viewModel.uiState.value.activeConversation
        assertNotNull(presetConv)
        assertTrue(presetConv!!.isBookClub)
        assertEquals(3, presetConv.clubParticipants.size)
        assertEquals(3, presetConv.lockedParticipantVoiceProfiles.size)
        val presetVoiceNames = presetConv.lockedParticipantVoiceProfiles.values.map { it.prebuiltVoiceName }.toSet()
        assertEquals(3, presetVoiceNames.size)
        assertNull(presetConv.activeClubSpeakerId)

        // 2. Custom table with colliding default voices: Lu Xun (Sadaltager) + Akira Kurosawa (Sadaltager)
        val luXun = TestFixtures.findById("lu-xun")!!
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        viewModel.startBookClubConversation(
            BookClubSetupRequest(
                work = kurosawa.defaultWorks.first(),
                participants = listOf(luXun, kurosawa),
                title = "Cross-Medium Salon",
            ),
        )
        advanceUntilIdle()

        val collidingConv = viewModel.uiState.value.activeConversation!!
        assertTrue(collidingConv.isBookClub)
        assertEquals(2, collidingConv.clubParticipants.size)
        val luXunVoice = collidingConv.voiceProfileForParticipant(luXun.id)
        val kurosawaVoice = collidingConv.voiceProfileForParticipant(kurosawa.id)
        assertNotEquals(luXunVoice.prebuiltVoiceName, kurosawaVoice.prebuiltVoiceName)
        assertNotEquals(luXunVoice.voiceSeed, kurosawaVoice.voiceSeed)

        collectJob.cancel()
    }

    @Test
    fun bookClubAllAtTableGeneratesThreeSpeakerRepliesAndPlaysSequentialMultiVoiceQueue() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        viewModel.sendMessage("Can inner stillness survive deep suffering?")
        advanceUntilIdle()

        val conv = viewModel.uiState.value.activeConversation!!
        // 1 user message + 3 seated speaker turns
        assertEquals(4, conv.messages.size)
        val clubReplies = conv.messages.drop(1)
        assertEquals(
            listOf("marcus-aurelius", "seneca-the-younger", "fyodor-dostoevsky"),
            clubReplies.map { it.speakerCreatorId },
        )
        assertEquals(
            listOf("marcus-aurelius", "seneca-the-younger", "fyodor-dostoevsky"),
            fakeContainer.fakeChat.lastClubTargetIds,
        )

        // Sequential queue: Speaker 1 starts first (NO overlapping playback of speakers 2 or 3)
        val marcusVoice = conv.voiceProfileForParticipant("marcus-aurelius")
        val senecaVoice = conv.voiceProfileForParticipant("seneca-the-younger")
        val dostoevskyVoice = conv.voiceProfileForParticipant("fyodor-dostoevsky")

        assertEquals(listOf(clubReplies[0].id), fakeContainer.fakeAudio.playedMessageIds)
        assertEquals(listOf(marcusVoice.prebuiltVoiceName), fakeContainer.fakeTts.synthesizeCalls.map { it.prebuiltVoiceName })
        assertTrue(viewModel.uiState.value.audioQueueState.isQueueActive)
        assertEquals(0, viewModel.uiState.value.audioQueueState.currentIndex)
        assertEquals(3, viewModel.uiState.value.audioQueueState.totalCount)

        // Speaker 1 finishes -> Speaker 2 synthesizes & plays in Seneca's distinct locked voice
        fakeContainer.fakeAudio.completeCurrentPlayback()
        advanceUntilIdle()
        assertEquals(listOf(clubReplies[0].id, clubReplies[1].id), fakeContainer.fakeAudio.playedMessageIds)
        assertEquals(
            listOf(marcusVoice.prebuiltVoiceName, senecaVoice.prebuiltVoiceName),
            fakeContainer.fakeTts.synthesizeCalls.map { it.prebuiltVoiceName },
        )
        assertEquals(1, viewModel.uiState.value.audioQueueState.currentIndex)

        // Speaker 2 finishes -> Speaker 3 synthesizes & plays in Dostoevsky's distinct locked voice
        fakeContainer.fakeAudio.completeCurrentPlayback()
        advanceUntilIdle()
        assertEquals(
            listOf(clubReplies[0].id, clubReplies[1].id, clubReplies[2].id),
            fakeContainer.fakeAudio.playedMessageIds,
        )
        assertEquals(
            listOf(marcusVoice.prebuiltVoiceName, senecaVoice.prebuiltVoiceName, dostoevskyVoice.prebuiltVoiceName),
            fakeContainer.fakeTts.synthesizeCalls.map { it.prebuiltVoiceName },
        )
        assertEquals(2, viewModel.uiState.value.audioQueueState.currentIndex)

        // Speaker 3 finishes -> queue clears cleanly
        fakeContainer.fakeAudio.completeCurrentPlayback()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.audioQueueState.isQueueActive)

        val updatedConv = viewModel.uiState.value.activeConversation!!
        val finalReplies = updatedConv.messages.drop(1)
        assertEquals(marcusVoice.signature(), finalReplies[0].voiceSignature)
        assertEquals(senecaVoice.signature(), finalReplies[1].voiceSignature)
        assertEquals(dostoevskyVoice.signature(), finalReplies[2].voiceSignature)

        collectJob.cancel()
    }

    @Test
    fun bookClubDirectedSpeakerAndInviteModerationTargetSingleFigure() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings { it.copy(autoSpeakReplies = false) }
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        // Direct next question strictly to Marcus Aurelius
        viewModel.selectActiveClubSpeaker("marcus-aurelius")
        advanceUntilIdle()
        assertEquals("marcus-aurelius", viewModel.uiState.value.activeConversation?.activeClubSpeakerId)

        viewModel.sendMessage("What did you mean by choridion?")
        advanceUntilIdle()

        assertEquals(listOf("marcus-aurelius"), fakeContainer.fakeChat.lastClubTargetIds)
        val afterDirected = viewModel.uiState.value.activeConversation!!
        assertEquals(2, afterDirected.messages.size)
        assertEquals("marcus-aurelius", afterDirected.messages.last().speakerCreatorId)

        // 1-tap Invite Seneca to weigh in
        viewModel.inviteClubParticipant("seneca-the-younger")
        advanceUntilIdle()

        assertEquals(listOf("seneca-the-younger"), fakeContainer.fakeChat.lastClubTargetIds)
        val afterInvite = viewModel.uiState.value.activeConversation!!
        assertEquals(4, afterInvite.messages.size)
        assertEquals("seneca-the-younger", afterInvite.messages.last().speakerCreatorId)
        assertEquals("Seneca the Younger", afterInvite.messages.last().speakerDisplayName)

        collectJob.cancel()
    }

    @Test
    fun bookClubAudioQueueSkipNextAdvancesAndStopClearsRemainingQueue() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings { it.copy(autoSpeakReplies = false) }
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        viewModel.sendMessage("Debate duty versus freedom.")
        advanceUntilIdle()
        assertEquals(0, fakeContainer.fakeAudio.playedMessageIds.size)

        // Tap "Play Table" -> starts Speaker 1
        viewModel.playBookClubTable()
        advanceUntilIdle()
        val clubReplies = viewModel.uiState.value.activeConversation!!.messages.drop(1)
        assertEquals(listOf(clubReplies[0].id), fakeContainer.fakeAudio.playedMessageIds)
        assertTrue(viewModel.uiState.value.audioQueueState.hasNext)

        // Tap "Next" -> advances immediately to Speaker 2
        viewModel.skipToNextQueuedAudio()
        advanceUntilIdle()
        assertEquals(listOf(clubReplies[0].id, clubReplies[1].id), fakeContainer.fakeAudio.playedMessageIds)
        assertEquals(1, viewModel.uiState.value.audioQueueState.currentIndex)

        // Tap "Stop" -> clears queue cleanly so Speaker 3 NEVER plays
        viewModel.stopAudioPlayback()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.audioQueueState.isQueueActive)
        assertEquals(SpeechAudioState.Idle, viewModel.uiState.value.audioState)
        assertEquals(listOf(clubReplies[0].id, clubReplies[1].id), fakeContainer.fakeAudio.playedMessageIds)

        collectJob.cancel()
    }

    @Test
    fun bookClubPromptedVoiceDesignUpdatesOnlyTargetParticipantProfile() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeSettings.updateSettings {
            it.copy(
                usePromptedVoiceDesign = true,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            )
        }
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.startBookClubConversation(creationBookClubRequest())
        advanceUntilIdle()

        viewModel.selectActiveClubSpeaker("jane-austen")
        advanceUntilIdle()
        viewModel.sendMessage("How do you judge Victor Frankenstein's pride?")
        advanceUntilIdle()

        val conv = viewModel.uiState.value.activeConversation!!
        assertNull(conv.voiceProfileForParticipant("mary-shelley").designedVoiceId)
        assertEquals("voice_designed_123", conv.voiceProfileForParticipant("jane-austen").designedVoiceId)
        assertEquals("Jane Austen", fakeContainer.fakeTts.lastDesignCreator?.name)

        collectJob.cancel()
    }

    @Test
    fun cancelGeneratingReplyCancelsInFlight1On1AndBookClubCallsCleanly() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val gate1On1 = CompletableDeferred<Unit>()
        fakeContainer.fakeChat.singleReplyGate = gate1On1

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        viewModel.sendMessage("Explain the citadel of the mind.")
        testScheduler.runCurrent()

        assertTrue(viewModel.uiState.value.isGeneratingReply)
        viewModel.cancelGeneratingReply()
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isGeneratingReply)
        assertNull(viewModel.uiState.value.chatError)

        // Completing the cancelled gate must never append a stale reply or auto-speak
        gate1On1.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.activeConversation!!.messages.size)
        assertTrue(fakeContainer.fakeTts.synthesizeCalls.isEmpty())

        // Verify Book Club roundtable cancellation works equally cleanly
        val gateClub = CompletableDeferred<Unit>()
        fakeContainer.fakeChat.singleReplyGate = null
        fakeContainer.fakeChat.clubReplyGate = gateClub

        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        viewModel.sendMessage("How does solitude relate to duty?")
        testScheduler.runCurrent()

        assertTrue(viewModel.uiState.value.isGeneratingReply)
        assertEquals(3, viewModel.uiState.value.pendingClubTargetIds.size)

        viewModel.cancelGeneratingReply()
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.isGeneratingReply)
        assertTrue(viewModel.uiState.value.pendingClubTargetIds.isEmpty())
        assertNull(viewModel.uiState.value.chatError)

        gateClub.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.activeConversation!!.messages.size)
        assertTrue(fakeContainer.fakeTts.synthesizeCalls.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun generatingIsScopedPerConversationAndSuppressesAutoSpeakAfterNavigatingAway() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val convAGate = CompletableDeferred<Unit>()

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()
        val convAId = viewModel.uiState.value.activeConversation!!.id

        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        viewModel.startConversation(kurosawa, kurosawa.defaultWorks.first())
        advanceUntilIdle()
        val convBId = viewModel.uiState.value.activeConversation!!.id

        // Start a slow generation in Conversation A
        viewModel.openConversation(convAId)
        advanceUntilIdle()
        fakeContainer.fakeChat.singleReplyGateByConversation[convAId] = convAGate
        viewModel.sendMessage("Question in Marcus chat")
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isGeneratingReply)

        // Navigating to Conversation B does NOT show generating or block sending in B
        viewModel.openConversation(convBId)
        testScheduler.runCurrent()
        assertFalse(viewModel.uiState.value.isGeneratingReply)

        viewModel.sendMessage("Question in Kurosawa chat")
        advanceUntilIdle()
        val convB = fakeContainer.fakeConversations.conversations.value.first { it.id == convBId }
        assertEquals(2, convB.messages.size)
        assertEquals(1, fakeContainer.fakeTts.synthesizeCalls.size)

        // Now Conversation A finishes while user is still viewing Conversation B:
        // reply is persisted to A, but auto-speak is suppressed!
        convAGate.complete(Unit)
        advanceUntilIdle()
        val convA = fakeContainer.fakeConversations.conversations.value.first { it.id == convAId }
        assertEquals(2, convA.messages.size)
        assertEquals(MessageRole.CREATOR, convA.messages.last().role)
        assertEquals(
            "Auto-speak must stay suppressed for background conversation A",
            1,
            fakeContainer.fakeTts.synthesizeCalls.size,
        )

        collectJob.cancel()
    }

    @Test
    fun retryLastFailedTurnResendsWithoutDuplicatingUserBubbleFor1On1AndBookClub() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        // 1-on-1 failed turn -> Retry
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        fakeContainer.fakeChat.nextSingleFailure = MemoriesException.NetworkError()
        viewModel.sendMessage("Why return to impermanence?")
        advanceUntilIdle()

        val failedConv = viewModel.uiState.value.activeConversation!!
        assertEquals(1, failedConv.messages.size)
        assertEquals(MessageRole.USER, failedConv.messages.single().role)
        assertNotNull(viewModel.uiState.value.chatError)
        assertFalse(viewModel.uiState.value.chatErrorRequiresSettings)

        fakeContainer.fakeChat.nextSingleFailure = null
        viewModel.retryLastFailedTurn()
        advanceUntilIdle()

        val recoveredConv = viewModel.uiState.value.activeConversation!!
        assertEquals(2, recoveredConv.messages.size)
        assertEquals(1, recoveredConv.messages.count { it.role == MessageRole.USER })
        assertEquals(MessageRole.CREATOR, recoveredConv.messages.last().role)
        assertNull(viewModel.uiState.value.chatError)

        // Book Club failed turn -> Retry preserves target participant IDs and does not duplicate USER bubble
        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        fakeContainer.fakeChat.nextClubFailure = MemoriesException.RateLimited()
        viewModel.inviteClubParticipant("seneca-the-younger")
        advanceUntilIdle()

        val failedClub = viewModel.uiState.value.activeConversation!!
        assertEquals(1, failedClub.messages.size)
        assertEquals(MessageRole.USER, failedClub.messages.single().role)
        assertNotNull(viewModel.uiState.value.chatError)

        fakeContainer.fakeChat.nextClubFailure = null
        viewModel.retryLastFailedTurn()
        advanceUntilIdle()

        val recoveredClub = viewModel.uiState.value.activeConversation!!
        assertEquals(1, recoveredClub.messages.count { it.role == MessageRole.USER })
        assertEquals(2, recoveredClub.messages.size)
        assertEquals(listOf("seneca-the-younger"), fakeContainer.fakeChat.lastClubTargetIds)
        assertEquals("seneca-the-younger", recoveredClub.messages.last().speakerCreatorId)
        assertNull(viewModel.uiState.value.chatError)

        collectJob.cancel()
    }

    @Test
    fun missingAndInvalidApiKeyFlagSettingsActionAndPreserveConversationDraftOnReturn() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer(defaultGeminiApiKey = "")
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        assertFalse(viewModel.uiState.value.hasEffectiveGeminiApiKey)

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()
        val convId = viewModel.uiState.value.activeConversation!!.id

        // Draft persists when jumping to Settings and pressing Back
        viewModel.updateComposerText("Draft about choridion")
        testScheduler.runCurrent()
        assertEquals("Draft about choridion", viewModel.uiState.value.composerText)

        viewModel.navigateToSettings()
        testScheduler.runCurrent()
        assertEquals(MemoriesDestination.Settings, viewModel.uiState.value.destination)
        assertEquals(convId, viewModel.uiState.value.returnToChatConversationId)

        assertTrue(viewModel.handleBackNavigation())
        testScheduler.runCurrent()
        assertEquals(MemoriesDestination.Chat(convId), viewModel.uiState.value.destination)
        assertEquals("Draft about choridion", viewModel.uiState.value.composerText)

        // MissingApiKey sets chatErrorRequiresSettings = true
        fakeContainer.fakeChat.nextSingleFailure = MemoriesException.MissingApiKey()
        viewModel.sendMessage()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.chatErrorRequiresSettings)
        assertNotNull(viewModel.uiState.value.chatError)

        // InvalidApiKey also sets chatErrorRequiresSettings = true
        fakeContainer.fakeChat.nextSingleFailure = MemoriesException.InvalidApiKey()
        viewModel.retryLastFailedTurn()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.chatErrorRequiresSettings)

        // Navigating to Settings, saving a key, and returning clears stale API error and enables retry
        viewModel.navigateToSettings()
        viewModel.saveGeminiApiKey("AIza-valid-user-key")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasEffectiveGeminiApiKey)

        viewModel.returnFromSettingsToChat()
        advanceUntilIdle()
        assertEquals(MemoriesDestination.Chat(convId), viewModel.uiState.value.destination)
        assertNull(viewModel.uiState.value.chatError)
        assertFalse(viewModel.uiState.value.chatErrorRequiresSettings)

        fakeContainer.fakeChat.nextSingleFailure = null
        viewModel.retryLastFailedTurn()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.activeConversation!!.messages.size)

        collectJob.cancel()
    }

    @Test
    fun micTapCancelsInFlightTtsSynthesisAndBookClubQueueBeforeListening() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeVoice.available = true
        val ttsGate = CompletableDeferred<Unit>()
        fakeContainer.fakeTts.synthesizeGate = ttsGate

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()

        viewModel.sendMessage("Speak around the table.")
        testScheduler.runCurrent()

        // First turn TTS synthesis is now in-flight inside a 3-turn Book Club audio queue
        assertTrue(viewModel.uiState.value.audioQueueState.isQueueActive)
        assertTrue(viewModel.uiState.value.audioState is SpeechAudioState.Synthesizing)

        // Tapping Mic immediately stops TTS synthesis & clears the Book Club queue
        viewModel.toggleVoiceListening(hasRecordPermission = true)
        testScheduler.runCurrent()

        assertFalse(viewModel.uiState.value.audioQueueState.isQueueActive)
        assertEquals(SpeechAudioState.Idle, viewModel.uiState.value.audioState)
        assertEquals(1, fakeContainer.fakeVoice.startedLocales.size)

        // Even if the in-flight TTS response resolves later, it must NEVER speak into the live mic
        ttsGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(fakeContainer.fakeAudio.playedMessageIds.isEmpty())
        assertFalse(viewModel.uiState.value.audioQueueState.isQueueActive)

        collectJob.cancel()
    }

    @Test
    fun deleteConversationStopsPlaybackCancelsGenerationAndPurgesAudioCache() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()
        val convId = viewModel.uiState.value.activeConversation!!.id

        // Trigger reply + playback so audio is actively playing on this conversation
        viewModel.sendMessage("First question")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.audioState is SpeechAudioState.Playing)

        // Also launch an in-flight second turn on the same conversation
        val slowGate = CompletableDeferred<Unit>()
        fakeContainer.fakeChat.singleReplyGate = slowGate
        viewModel.sendMessage("Second in-flight question")
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isGeneratingReply)

        viewModel.deleteConversation(convId)
        advanceUntilIdle()

        assertEquals(SpeechAudioState.Idle, fakeContainer.fakeAudio.state.value)
        assertEquals(MemoriesDestination.Library, viewModel.uiState.value.destination)
        assertFalse(viewModel.uiState.value.isGeneratingReply)
        assertEquals(listOf(convId), fakeContainer.fakeAudioCache.deletedConversationIds)
        assertTrue(fakeContainer.fakeConversations.conversations.value.none { it.id == convId })

        slowGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(fakeContainer.fakeConversations.conversations.value.none { it.id == convId })

        collectJob.cancel()
    }

    @Test
    fun spokenTextIsPersistedAndSentDirectlyToGeminiTtsInsteadOfRawMarkdownText() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeChat.nextSingleReplyText = "**Bold** *prose* [1] with citation markup."
        fakeContainer.fakeChat.nextSingleSpokenText = "Bold prose with natural spoken cadence."
        fakeContainer.fakeChat.nextClubSpokenTextPrefix = "Natural salon voice for"

        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        viewModel.sendMessage("Speak plainly.")
        advanceUntilIdle()

        val msg = viewModel.uiState.value.activeConversation!!.messages.last()
        assertEquals("**Bold** *prose* [1] with citation markup.", msg.text)
        assertEquals("Bold prose with natural spoken cadence.", msg.spokenText)
        assertEquals(
            "Bold prose with natural spoken cadence.",
            fakeContainer.fakeTts.synthesizeTexts.last(),
        )

        // Verify Book Club turns also save and forward spokenText cleanly
        viewModel.startBookClubConversation(creationBookClubRequest())
        advanceUntilIdle()

        viewModel.selectActiveClubSpeaker("mary-shelley")
        advanceUntilIdle()
        viewModel.sendMessage("Comment on ambition.")
        advanceUntilIdle()

        val clubMsg = viewModel.uiState.value.activeConversation!!.messages.last()
        assertEquals("Natural salon voice for Mary Shelley.", clubMsg.spokenText)
        assertEquals(
            "Natural salon voice for Mary Shelley.",
            fakeContainer.fakeTts.synthesizeTexts.last(),
        )

        collectJob.cancel()
    }

    @Test
    fun savedStateHandleRestoresDestinationComposerDraftFilterAndIsbnQueryAcrossRecreation() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val savedStateHandle = SavedStateHandle()
        val viewModel1 = MemoriesViewModel(fakeContainer, savedStateHandle)
        val collectJob1 = launch { viewModel1.uiState.collect {} }

        viewModel1.selectLibraryFilter(LibraryFilter.BOOKS)
        viewModel1.updateLibraryIsbnQuery("9780812968255")

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel1.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()
        val convId = viewModel1.uiState.value.activeConversation!!.id

        viewModel1.updateComposerText("Draft surviving process death")
        testScheduler.runCurrent()
        collectJob1.cancel()

        // Simulate process death: create a fresh ViewModel using the persisted SavedStateHandle
        val viewModel2 = MemoriesViewModel(fakeContainer, savedStateHandle)
        val collectJob2 = launch { viewModel2.uiState.collect {} }
        advanceUntilIdle()

        val restored = viewModel2.uiState.value
        assertEquals(MemoriesDestination.Chat(convId), restored.destination)
        assertEquals("Draft surviving process death", restored.composerText)
        assertEquals(LibraryFilter.BOOKS, restored.libraryFilter)
        assertEquals("9780812968255", restored.libraryIsbnQuery)
        assertEquals(convId, restored.activeConversation?.id)

        // Also verify Settings destination + returnToChatConversationId survives recreation
        viewModel2.navigateToSettings()
        testScheduler.runCurrent()
        collectJob2.cancel()

        val viewModel3 = MemoriesViewModel(fakeContainer, savedStateHandle)
        val collectJob3 = launch { viewModel3.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(MemoriesDestination.Settings, viewModel3.uiState.value.destination)
        assertEquals(convId, viewModel3.uiState.value.returnToChatConversationId)

        collectJob3.cancel()
    }

    @Test
    fun signInWithGoogleUsesCallTimeCallbackWithoutStoringActivityReference() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer(
            defaultFirebaseConfig = FirebaseConfig(
                apiKey = "fb-api-key",
                projectId = "memories-prod",
                appId = "1:123:android:abc",
                googleWebClientId = "web-client-123.apps.googleusercontent.com",
            ),
        )
        val factory = MemoriesViewModelFactory(fakeContainer)
        val viewModel = factory.create(MemoriesViewModel::class.java, CreationExtras.Empty)
        val collectJob = launch { viewModel.uiState.collect {} }

        // Passing null surfaces a graceful inline error
        viewModel.signInWithGoogle(requestGoogleIdToken = null)
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.authError?.contains("unavailable") == true)

        // First call uses pre-rotation Activity callback
        val requestedClientIds1 = mutableListOf<String>()
        viewModel.signInWithGoogle { webClientId ->
            requestedClientIds1.add(webClientId)
            Result.success("id-token-activity-1")
        }
        advanceUntilIdle()
        assertEquals(listOf("web-client-123.apps.googleusercontent.com"), requestedClientIds1)
        assertEquals(listOf("id-token-activity-1"), fakeContainer.fakeCloud.signedInTokens)
        assertEquals(1, fakeContainer.fakeCloud.syncAllCalls)

        // Subsequent call after simulated rotation uses new Activity callback (old callback is not invoked again)
        val requestedClientIds2 = mutableListOf<String>()
        viewModel.signInWithGoogle { webClientId ->
            requestedClientIds2.add(webClientId)
            Result.success("id-token-activity-2")
        }
        advanceUntilIdle()
        assertEquals(1, requestedClientIds1.size)
        assertEquals(listOf("web-client-123.apps.googleusercontent.com"), requestedClientIds2)
        assertEquals(listOf("id-token-activity-1", "id-token-activity-2"), fakeContainer.fakeCloud.signedInTokens)
        assertEquals(2, fakeContainer.fakeCloud.syncAllCalls)

        collectJob.cancel()
    }

    @Test
    fun backgroundSyncAvoidsRedundantRepositoryDoubleUpserts() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeCloud.setSignedIn(AuthUser(uid = "uid-no-double-upsert"))
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.updateAccentIntensity(AccentIntensity.EXPRESSIVE)
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        viewModel.saveOrUpdateNote(
            NoteDraftRequest(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                excerptOrPlotline = "Retreat into yourself.",
            ),
        )
        advanceUntilIdle()

        assertEquals(1, fakeContainer.fakeCloud.syncSettingsCalls)
        assertEquals(1, fakeContainer.fakeCloud.syncConversationsCalls)
        assertEquals(1, fakeContainer.fakeCloud.syncReferencesCalls)
        assertEquals(0, fakeContainer.fakeSettings.mergeCloudSettingsCalls)
        assertEquals(0, fakeContainer.fakeConversations.upsertFromCloudCalls)
        assertEquals(0, fakeContainer.fakeConversations.upsertReferencesFromCloudCalls)

        collectJob.cancel()
    }

    @Test
    fun rapidDoubleTapOnCuratedWorkOrBookClubPresetCreatesOnlyOneConversation() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val hays = marcus.defaultWorks.first()

        // Double-tap before coroutine completes + immediate follow-up while still on empty chat
        viewModel.startConversation(marcus, hays)
        viewModel.startConversation(marcus, hays)
        advanceUntilIdle()
        viewModel.startConversation(marcus, hays)
        advanceUntilIdle()

        assertEquals(1, fakeContainer.fakeConversations.conversations.value.size)

        // Same double-tap protection for Book Club launches
        val clubRequest = stoicismBookClubRequest()
        viewModel.navigateToLibrary()
        viewModel.startBookClubConversation(clubRequest)
        viewModel.startBookClubConversation(clubRequest)
        advanceUntilIdle()
        viewModel.startBookClubConversation(clubRequest)
        advanceUntilIdle()

        assertEquals(2, fakeContainer.fakeConversations.conversations.value.size)

        collectJob.cancel()
    }

    @Test
    fun bookClubTabNavigationBackFromChatAndSavedStateRestorationWorkCleanly() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val savedStateHandle = SavedStateHandle()
        val viewModel = MemoriesViewModel(fakeContainer, savedStateHandle)
        val collectJob = launch { viewModel.uiState.collect {} }

        // Switch to Book Club bottom tab and verify SavedStateHandle persists it
        viewModel.navigateToBookClub()
        testScheduler.runCurrent()
        assertEquals(MemoriesDestination.BookClub, viewModel.uiState.value.destination)

        val restored = MemoriesViewModel(fakeContainer, savedStateHandle)
        val restoredCollectJob = launch { restored.uiState.collect {} }
        testScheduler.runCurrent()
        assertEquals(MemoriesDestination.BookClub, restored.uiState.value.destination)
        restoredCollectJob.cancel()

        // Start a Book Club chat -> pressing Back returns to BookClub tab (not Library!)
        viewModel.startBookClubConversation(stoicismBookClubRequest())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.destination is MemoriesDestination.Chat)

        viewModel.navigateBackFromChat()
        testScheduler.runCurrent()
        assertEquals(MemoriesDestination.BookClub, viewModel.uiState.value.destination)

        // Start a 1-on-1 book chat -> pressing Back returns to Library tab
        val marcus = TestFixtures.marcusAurelius
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.destination is MemoriesDestination.Chat)

        viewModel.navigateBackFromChat()
        testScheduler.runCurrent()
        assertEquals(MemoriesDestination.Library, viewModel.uiState.value.destination)

        collectJob.cancel()
    }

    @Test
    fun holdToSpeakStartAndStopUseHoldModeAndReleaseFlushesRecognizer() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeVoice.available = true
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.marcusAurelius
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()

        viewModel.startVoiceListening(hasRecordPermission = true)
        testScheduler.runCurrent()
        assertEquals(listOf("en-US"), fakeContainer.fakeVoice.startedLocales)
        assertTrue(fakeContainer.fakeVoice.lastHoldToSpeak)

        fakeContainer.fakeVoice.setState(VoiceInputState.Listening)
        viewModel.stopVoiceListening()
        testScheduler.runCurrent()
        assertEquals(1, fakeContainer.fakeVoice.stopCount)

        // Granting permission does not prematurely start listening before user holds mic
        viewModel.onRecordPermissionResult(granted = true)
        testScheduler.runCurrent()
        assertEquals(1, fakeContainer.fakeVoice.startedLocales.size)
        assertTrue(viewModel.uiState.value.infoMessage?.contains("press and hold", ignoreCase = true) == true)

        collectJob.cancel()
    }

    @Test
    fun searchWorkAutocompleteDebouncesPopulatesAndClearsSuggestions() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.nextSearchResults = listOf(
            WorkAutocompleteSuggestion(
                workType = WorkType.BOOK,
                title = "Invisible Cities",
                creatorName = "Italo Calvino",
                yearOrEra = "1972",
                isbn = "9780156453806",
            ),
        )
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        // Rapid typing cancels earlier debounced queries
        viewModel.searchWorkAutocomplete("In", WorkType.BOOK)
        viewModel.searchWorkAutocomplete("Invisible", WorkType.BOOK)
        advanceUntilIdle()

        assertEquals(listOf("Invisible" to WorkType.BOOK), fakeContainer.fakeIsbnLookup.searchCalls)
        assertEquals(1, viewModel.uiState.value.workAutocompleteSuggestions.size)
        assertEquals("Invisible Cities", viewModel.uiState.value.workAutocompleteSuggestions.single().title)
        assertFalse(viewModel.uiState.value.isSearchingWorkAutocomplete)

        viewModel.clearWorkAutocomplete()
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.workAutocompleteSuggestions.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun createCustomConversationResearchesFemaleAuthorForVoiceAndCharacterWhileRespectingManualOverride() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.researchByName["jane austen"] = CreatorResearchProfile(
            name = "Jane Austen",
            voiceGender = VoiceGender.FEMALE,
            lifespan = "1775–1817",
            eraAndOrigin = "Steventon, United Kingdom (1775–1817)",
            nativeLanguage = "English",
            shortBio = "English novelist (1775–1817).",
            primarySources = listOf("Pride and Prejudice", "Persuasion"),
            accentHint = "Natural, dignified cadence suited to Steventon, United Kingdom",
            sourceLabel = "Wikidata",
        )
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        // User submits Jane Austen without manually toggling gender (dialog default was Male / Charon)
        viewModel.createCustomConversation(
            CustomWorkRequest(
                workType = WorkType.BOOK,
                workTitle = "Pride and Prejudice",
                creatorName = "Jane Austen",
                voiceGender = VoiceGender.MALE,
                preferredVoiceName = "Charon",
                userSelectedVoiceManually = false,
            ),
        )
        advanceUntilIdle()

        val autoConv = fakeContainer.fakeConversations.conversations.value.single()
        assertEquals(VoiceGender.FEMALE, autoConv.lockedVoiceProfile.voiceGender)
        assertTrue(
            "Expected female Gemini voice, got ${autoConv.lockedVoiceProfile.prebuiltVoiceName}",
            GeminiVoiceCatalog.byName(autoConv.lockedVoiceProfile.prebuiltVoiceName)?.gender == VoiceGender.FEMALE,
        )
        assertEquals("1775–1817", autoConv.creator.lifespan)
        assertEquals("Steventon, United Kingdom (1775–1817)", autoConv.creator.eraAndOrigin)
        assertTrue(autoConv.creator.primarySources.contains("Pride and Prejudice"))

        // If user explicitly chooses a voice manually, research enriches bio/sources but respects manual voice
        viewModel.createCustomConversation(
            CustomWorkRequest(
                workType = WorkType.BOOK,
                workTitle = "Emma",
                creatorName = "Jane Austen",
                voiceGender = VoiceGender.MALE,
                preferredVoiceName = "Charon",
                userSelectedVoiceManually = true,
            ),
        )
        advanceUntilIdle()

        val manualConv = fakeContainer.fakeConversations.conversations.value.first { it.work.title == "Emma" }
        assertEquals("Charon", manualConv.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(VoiceGender.MALE, manualConv.lockedVoiceProfile.voiceGender)
        assertEquals("1775–1817", manualConv.creator.lifespan)

        collectJob.cancel()
    }

    @Test
    fun startBookClubResearchesCustomFiguresSoFemaleThinkersReceiveFemaleVoices() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.researchByName["hannah arendt"] = CreatorResearchProfile(
            name = "Hannah Arendt",
            voiceGender = VoiceGender.FEMALE,
            lifespan = "1906–1975",
            eraAndOrigin = "Germany · United States (1906–1975)",
            nativeLanguage = "German",
            shortBio = "German-American political theorist (1906–1975).",
            primarySources = listOf("The Origins of Totalitarianism", "The Human Condition"),
            accentHint = "Natural, dignified cadence suited to Germany · United States",
            sourceLabel = "Wikidata",
        )
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val (_, work) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Plato",
            workTitle = "The Republic",
        )
        val aristotle = CuratedCatalog.createCustomHistoricalFigure(name = "Aristotle", voiceGender = VoiceGender.MALE)
        // Seat 2 defaulted to MALE in dialog before research ran
        val arendt = CuratedCatalog.createCustomHistoricalFigure(name = "Hannah Arendt", voiceGender = VoiceGender.MALE)

        viewModel.startBookClubConversation(
            BookClubSetupRequest(
                work = work,
                participants = listOf(aristotle, arendt),
                manuallySelectedGenderParticipantIds = emptySet(),
            ),
        )
        advanceUntilIdle()

        val club = fakeContainer.fakeConversations.conversations.value.single()
        val seatedArendt = club.clubParticipants.first { it.name == "Hannah Arendt" }
        val arendtVoice = club.voiceProfileForParticipant(seatedArendt.id)
        assertEquals(VoiceGender.FEMALE, arendtVoice.voiceGender)
        assertEquals(VoiceGender.FEMALE, GeminiVoiceCatalog.byName(arendtVoice.prebuiltVoiceName)?.gender)
        assertEquals("1906–1975", seatedArendt.lifespan)
        assertTrue(seatedArendt.primarySources.contains("The Human Condition"))

        collectJob.cancel()
    }

    @Test
    fun editionWithAuthorTranslatorAndForewordLocksDistinctResearchedVoicesAndSwitchesSpeakers() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        fakeContainer.fakeIsbnLookup.researchByName["niccolò machiavelli"] = CreatorResearchProfile(
            name = "Niccolò Machiavelli",
            voiceGender = VoiceGender.MALE,
            lifespan = "1469–1527",
            eraAndOrigin = "Florence, Italy (1469–1527)",
        )
        fakeContainer.fakeIsbnLookup.researchByName["george bull"] = CreatorResearchProfile(
            name = "George Bull",
            voiceGender = VoiceGender.MALE,
        )
        fakeContainer.fakeIsbnLookup.researchByName["mary beard"] = CreatorResearchProfile(
            name = "Mary Beard",
            voiceGender = VoiceGender.FEMALE,
            lifespan = "b. 1955",
            primarySources = listOf("SPQR: A History of Ancient Rome"),
        )
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        viewModel.createCustomConversation(
            CustomWorkRequest(
                workType = WorkType.BOOK,
                workTitle = "The Prince",
                creatorName = "Niccolò Machiavelli, George Bull, Mary Beard",
                isbn = "9780140449150",
                originalLanguage = "Italian",
                translatorName = "George Bull",
                forewordAuthorName = "Mary Beard",
                forewordRoleLabel = "Foreword",
            ),
        )
        advanceUntilIdle()

        val conv = fakeContainer.fakeConversations.conversations.value.single()
        assertEquals("The Prince", conv.title)
        assertEquals("Niccolò Machiavelli", conv.creator.name)
        assertTrue("Translator and foreworder must not duplicate as co-authors", conv.work.coAuthorNames.isEmpty())
        assertTrue(conv.supportsTranslatorPerspective)
        assertTrue(conv.supportsForewordPerspective)
        assertEquals(VoiceGender.FEMALE, conv.lockedForewordVoiceProfile?.voiceGender)

        val voices = setOf(
            conv.lockedVoiceProfile.prebuiltVoiceName,
            conv.lockedTranslatorVoiceProfile!!.prebuiltVoiceName,
            conv.lockedForewordVoiceProfile!!.prebuiltVoiceName,
        )
        assertEquals(3, voices.size)

        // Switch active speaker to Foreword author and verify persisted state
        viewModel.selectEditionSpeaker(SpeakerPerspective.FOREWORD)
        advanceUntilIdle()
        val updated = fakeContainer.fakeConversations.conversations.value.single()
        assertEquals(SpeakerPerspective.FOREWORD, updated.activeSpeakerPerspective)
        assertEquals("Mary Beard", updated.activeSpeakerDisplayName())

        collectJob.cancel()
    }

    @Test
    fun reopeningConversationDefaultsBackToAuthorWhenPreviouslyLeftOnTranslator() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = TestFixtures.findById("marcus-aurelius")!!
        viewModel.startConversation(marcus, marcus.defaultWorks.first())
        advanceUntilIdle()
        val convId = viewModel.uiState.value.activeConversation!!.id

        // Switch to Translator during a session
        viewModel.selectSpeakerPerspective(SpeakerPerspective.TRANSLATOR)
        advanceUntilIdle()
        assertEquals(
            SpeakerPerspective.TRANSLATOR,
            viewModel.uiState.value.activeConversation!!.activeSpeakerPerspective,
        )

        // Leave chat and reopen from Archive -> defaults back to original Author
        viewModel.navigateBackFromChat()
        advanceUntilIdle()
        viewModel.openConversation(convId)
        advanceUntilIdle()
        assertEquals(
            SpeakerPerspective.CREATOR,
            viewModel.uiState.value.activeConversation!!.activeSpeakerPerspective,
        )

        collectJob.cancel()
    }
}

private class FakeAppContainer(
    override val defaultGeminiApiKey: String = "test-api-key",
    override val defaultFirebaseConfig: FirebaseConfig = FirebaseConfig(),
) : AppContainer {

    val fakeSettings = FakeSettingsRepository(defaultGeminiApiKey, defaultFirebaseConfig)
    val fakeConversations = FakeConversationRepository()
    val fakeChat = FakeCreatorChatService()
    val fakeTts = FakeGeminiTtsService()
    val fakeAudio = FakeAudioPlayer()
    val fakeAudioCache = FakeAudioCache()
    val fakeVoice = FakeVoiceRecognizer()
    val fakeCloud = FakeCloudSyncService()
    val fakeIsbnLookup = FakeIsbnLookupService()

    override val settingsRepository: SettingsRepository = fakeSettings
    override val conversationRepository: ConversationRepository = fakeConversations
    override val creatorChatService: CreatorChatService = fakeChat
    override val geminiTtsService: GeminiTtsService = fakeTts
    override val audioPlayer: AudioPlayer = fakeAudio
    override val audioCache: AudioCache = fakeAudioCache
    override val voiceRecognizer: VoiceRecognizer = fakeVoice
    override val cloudSyncService: CloudSyncService = fakeCloud
    override val isbnLookupService: IsbnLookupService = fakeIsbnLookup
}

private class FakeAudioCache : AudioCache {
    val savedCalls = mutableListOf<Triple<String, String, SynthesizedAudio>>()
    val resolvedPaths = mutableListOf<String?>()
    val deletedConversationIds = mutableListOf<String>()
    private val storedPaths = mutableMapOf<String, String>()

    override suspend fun save(
        conversationId: String,
        messageId: String,
        audio: SynthesizedAudio,
    ): String? {
        savedCalls.add(Triple(conversationId, messageId, audio))
        if (audio.audioBytes.isEmpty()) return null
        val isMp3 = audio.mimeType.contains("mpeg", ignoreCase = true) ||
            audio.mimeType.contains("mp3", ignoreCase = true)
        val ext = if (isMp3) "mp3" else "wav"
        val path = "/fake-cache/$conversationId/$messageId.$ext"
        storedPaths[path] = conversationId
        return path
    }

    override suspend fun resolveExistingPath(filePath: String?): String? {
        resolvedPaths.add(filePath)
        return filePath?.takeIf { storedPaths.containsKey(it) }
    }

    override suspend fun deleteConversationAudio(conversationId: String) {
        deletedConversationIds.add(conversationId)
        storedPaths.entries.removeAll { it.value == conversationId }
    }

    override suspend fun clearAll() {
        storedPaths.clear()
    }
}

private class FakeIsbnLookupService : IsbnLookupService {
    val lookupCalls = mutableListOf<String>()
    val searchCalls = mutableListOf<Pair<String, WorkType>>()
    val researchCalls = mutableListOf<Pair<String, WorkType>>()
    var nextResult: Result<IsbnBookMetadata?> = Result.success(null)
    var nextSearchResults: List<WorkAutocompleteSuggestion> = emptyList()
    val researchByName = mutableMapOf<String, CreatorResearchProfile>()

    override suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?> {
        lookupCalls.add(isbn)
        return nextResult
    }

    override suspend fun searchWorks(
        query: String,
        workType: WorkType,
        limit: Int,
    ): Result<List<WorkAutocompleteSuggestion>> {
        searchCalls.add(query to workType)
        return Result.success(nextSearchResults.filter { it.workType == workType }.take(limit))
    }

    override suspend fun researchCreator(
        creatorName: String,
        workType: WorkType,
    ): Result<CreatorResearchProfile?> {
        researchCalls.add(creatorName to workType)
        return Result.success(researchByName[creatorName.trim().lowercase()])
    }
}

private class FakeCreatorChatService : CreatorChatService {
    var lastPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR
    var lastResolvedLanguage: ResolvedResponseLanguage? = null
    var lastClubTargetIds: List<String> = emptyList()
    var singleReplyGate: CompletableDeferred<Unit>? = null
    val singleReplyGateByConversation = mutableMapOf<String, CompletableDeferred<Unit>>()
    var clubReplyGate: CompletableDeferred<Unit>? = null
    var nextSingleFailure: Throwable? = null
    var nextClubFailure: Throwable? = null
    var nextSingleReplyText: String? = null
    var nextSingleSpokenText: String? = null
    var nextClubSpokenTextPrefix: String? = null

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
        lastPerspective = speakerPerspective
        lastResolvedLanguage = resolvedLanguage
        singleReplyGateByConversation[conversation.id]?.await()
        singleReplyGate?.await()
        nextSingleFailure?.let { return Result.failure(it) }
        val defaultReply = if (speakerPerspective == SpeakerPerspective.TRANSLATOR) {
            "In my translation, I rendered this term plainly while leaving the Greek ambiguity visible."
        } else {
            "Human vanity reshapes every recollection in the grove."
        }
        return Result.success(
            CreatorReply(
                replyText = nextSingleReplyText ?: defaultReply,
                citations = listOf(
                    SourceCitation(
                        workTitle = "Something Like an Autobiography",
                        location = "Rashomon chapter",
                        note = "Kurosawa notes human inability to be honest about oneself.",
                        sourceType = PrimarySourceType.DIRECTOR_ESSAY_OR_BOOK,
                    ),
                ),
                reasoningNote = "Grounded strictly in primary sources.",
                modelUsed = chatModel,
                spokenText = nextSingleSpokenText,
            ),
        )
    }

    override fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
    ): String = "prompt"

    override suspend fun generateBookClubReplies(
        conversation: Conversation,
        userMessage: String,
        targetParticipantIds: List<String>,
        contextReference: ContextReference?,
        apiKey: String,
        chatModel: String,
        strictPrimarySourceMode: Boolean,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): Result<List<ClubSpeakerTurn>> {
        lastClubTargetIds = targetParticipantIds
        lastResolvedLanguage = resolvedLanguage
        clubReplyGate?.await()
        nextClubFailure?.let { return Result.failure(it) }
        val targets = targetParticipantIds
            .mapNotNull { conversation.participantById(it) }
            .ifEmpty { conversation.clubParticipants }
        return Result.success(
            targets.map { participant ->
                ClubSpeakerTurn(
                    participantId = participant.id,
                    speakerName = participant.name,
                    reply = CreatorReply(
                        replyText = "${participant.name} responds strictly from primary sources regarding ${conversation.work.title}.",
                        citations = listOf(
                            SourceCitation(
                                workTitle = participant.primarySources.firstOrNull() ?: conversation.work.title,
                                location = "Primary record",
                                note = "Grounded in ${participant.name}'s surviving writings.",
                                sourceType = PrimarySourceType.BOOK_PASSAGE,
                            ),
                        ),
                        reasoningNote = "Extrapolated from ${participant.name}'s primary corpus.",
                        modelUsed = chatModel,
                        spokenText = nextClubSpokenTextPrefix?.let { "$it ${participant.name}." },
                    ),
                )
            },
        )
    }
}

private class FakeGeminiTtsService : GeminiTtsService {
    var designCalls = 0
    var lastDesignCreator: CreatorPersona? = null
    val synthesizeCalls = mutableListOf<VoiceProfile>()
    val synthesizeTexts = mutableListOf<String>()
    val synthesizeLanguageCalls = mutableListOf<ResolvedResponseLanguage?>()
    var synthesizeGate: CompletableDeferred<Unit>? = null
    var failWhenDesignedVoicePresent = false
    var simulateServiceLevelBaseVoiceFallback = false
    var nextAudioBytes: ByteArray = byteArrayOf(0, 1, 2, 3)
    var nextMimeType: String = "audio/L16;codec=pcm;rate=24000"
    var nextIsWavEncoded: Boolean = false

    override suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<SynthesizedAudio> = synthesizeSpeech(
        text = text,
        voiceProfile = voiceProfile,
        apiKey = apiKey,
        resolvedLanguage = null,
    )

    override suspend fun synthesizeSpeech(
        text: String,
        voiceProfile: VoiceProfile,
        apiKey: String,
        resolvedLanguage: ResolvedResponseLanguage?,
    ): Result<SynthesizedAudio> {
        synthesizeCalls.add(voiceProfile)
        synthesizeTexts.add(text)
        synthesizeLanguageCalls.add(resolvedLanguage)
        synthesizeGate?.await()
        if (failWhenDesignedVoicePresent && !voiceProfile.designedVoiceId.isNullOrBlank()) {
            return Result.failure(MemoriesException.ApiError(404, "Designed voice not found"))
        }
        val actualVoiceUsed = if (simulateServiceLevelBaseVoiceFallback && !voiceProfile.designedVoiceId.isNullOrBlank()) {
            voiceProfile.prebuiltVoiceName
        } else {
            voiceProfile.effectiveVoiceName()
        }
        return Result.success(
            SynthesizedAudio(
                audioBytes = nextAudioBytes,
                mimeType = nextMimeType,
                sampleRateHz = 24_000,
                voiceNameUsed = actualVoiceUsed,
                ttsModelUsed = voiceProfile.ttsModel,
                voiceSeedUsed = voiceProfile.voiceSeed,
                isWavEncoded = nextIsWavEncoded,
            ),
        )
    }

    override suspend fun designPromptedVoice(
        creator: CreatorPersona,
        voiceProfile: VoiceProfile,
        apiKey: String,
    ): Result<DesignedVoiceResult> {
        designCalls++
        lastDesignCreator = creator
        return Result.success(
            DesignedVoiceResult(
                voiceId = "voice_designed_123",
                expiresAtIso = "2099-01-01T00:00:00Z",
            ),
        )
    }

    override fun buildStyleDirective(voiceProfile: VoiceProfile): String = voiceProfile.accentDirective
}

private class FakeAudioPlayer : AudioPlayer {
    private val _state = MutableStateFlow<SpeechAudioState>(SpeechAudioState.Idle)
    override val state: StateFlow<SpeechAudioState> = _state.asStateFlow()
    val playedMessageIds = mutableListOf<String>()
    val playedBytesMessageIds = mutableListOf<String>()
    val playedFilePaths = mutableListOf<String>()

    override suspend fun play(messageId: String, audio: SynthesizedAudio): Result<Unit> {
        playedMessageIds.add(messageId)
        playedBytesMessageIds.add(messageId)
        _state.value = SpeechAudioState.Playing(messageId, audio.voiceNameUsed, 0.25f, 12_000L)
        return Result.success(Unit)
    }

    override suspend fun playFile(messageId: String, filePath: String, voiceName: String): Result<Unit> {
        playedMessageIds.add(messageId)
        playedFilePaths.add(filePath)
        _state.value = SpeechAudioState.Playing(messageId, voiceName, 0.25f, 12_000L)
        return Result.success(Unit)
    }

    fun completeCurrentPlayback() {
        _state.value = SpeechAudioState.Idle
    }

    override fun pause() = Unit
    override fun resume() = Unit
    override fun stop() {
        _state.value = SpeechAudioState.Idle
    }
    override fun release() = Unit
}

private class FakeVoiceRecognizer : VoiceRecognizer {
    private val _state = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    override val state: StateFlow<VoiceInputState> = _state.asStateFlow()
    var available: Boolean = false
    val startedLocales = mutableListOf<String>()
    var lastHoldToSpeak: Boolean = false
    var stopCount: Int = 0
    override val isAvailable: Boolean get() = available
    fun setState(next: VoiceInputState) {
        _state.value = next
    }
    override fun startListening(localeTag: String, holdToSpeak: Boolean) {
        startedLocales.add(localeTag)
        lastHoldToSpeak = holdToSpeak
    }
    override fun stopListening() {
        stopCount += 1
    }
    override fun cancel() = Unit
    override fun release() = Unit
}

private class FakeSettingsRepository(
    defaultApiKey: String,
    private val defaultFirebase: FirebaseConfig,
) : SettingsRepository {
    private val _settings = MutableStateFlow(AppSettings(geminiApiKey = defaultApiKey))
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    private val _effectiveFirebaseConfig = MutableStateFlow(defaultFirebase)
    override val effectiveFirebaseConfig: StateFlow<FirebaseConfig> = _effectiveFirebaseConfig.asStateFlow()
    var mergeCloudSettingsCalls = 0

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        var next = _settings.value
        _settings.update { cur ->
            next = transform(cur)
            next
        }
        _effectiveFirebaseConfig.value = next.firebaseConfigOverride ?: defaultFirebase
        return next
    }

    override suspend fun updateGeminiApiKey(apiKey: String) {
        updateSettings { it.copy(geminiApiKey = apiKey.trim()) }
    }

    override suspend fun updateFirebaseConfigOverride(config: FirebaseConfig?) {
        updateSettings { it.copy(firebaseConfigOverride = config) }
    }

    override suspend fun mergeCloudSettings(cloudSettings: SyncableSettings): AppSettings {
        mergeCloudSettingsCalls++
        return updateSettings { it.applySyncableSettings(cloudSettings) }
    }

    override suspend fun resetToDefaults(preserveApiKey: Boolean) {
        updateSettings { AppSettings() }
    }
}

private class FakeConversationRepository : ConversationRepository {
    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()
    private val _saved = MutableStateFlow<List<SavedReference>>(emptyList())
    override val savedReferences: StateFlow<List<SavedReference>> = _saved.asStateFlow()

    override fun observeConversation(conversationId: String): Flow<Conversation?> =
        _conversations.map { list -> list.firstOrNull { it.id == conversationId } }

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
    ): Conversation {
        val now = System.currentTimeMillis()
        val conv = Conversation(
            id = conversationId,
            title = title,
            creator = creator,
            work = work,
            lockedVoiceProfile = lockedVoiceProfile,
            lockedTranslatorVoiceProfile = lockedTranslatorVoiceProfile,
            lockedForewordVoiceProfile = lockedForewordVoiceProfile,
            lockedCoAuthorVoiceProfiles = lockedCoAuthorVoiceProfiles,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            updatedAtIso = Instant.ofEpochMilli(now).toString(),
        )
        _conversations.update { listOf(conv) + it }
        return conv
    }

    override suspend fun appendMessage(conversationId: String, message: ChatMessage): Conversation? {
        var updated: Conversation? = null
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) {
                    c.copy(messages = c.messages + message).also { updated = it }
                } else {
                    c
                }
            }
        }
        return updated
    }

    override suspend fun updateMessageAudioPath(
        conversationId: String,
        messageId: String,
        localAudioPath: String,
        voiceSignature: String?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id != conversationId) {
                    c
                } else {
                    c.copy(
                        messages = c.messages.map { m ->
                            if (m.id == messageId) {
                                m.copy(localAudioPath = localAudioPath, voiceSignature = voiceSignature ?: m.voiceSignature)
                            } else {
                                m
                            }
                        },
                    )
                }
            }
        }
    }

    override suspend fun updateActiveReference(conversationId: String, reference: ContextReference?) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) c.copy(work = c.work.copy(activeReference = reference)) else c
            }
        }
    }

    override suspend fun updateLockedVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) {
                    c.copy(
                        lockedVoiceProfile = c.lockedVoiceProfile.copy(
                            designedVoiceId = designedVoiceId,
                            designedVoiceExpiresAtIso = if (designedVoiceId == null) null else expiresAtIso,
                        ),
                    )
                } else {
                    c
                }
            }
        }
    }

    override suspend fun updateLockedTranslatorVoiceProfileDesign(
        conversationId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId && c.lockedTranslatorVoiceProfile != null) {
                    c.copy(
                        lockedTranslatorVoiceProfile = c.lockedTranslatorVoiceProfile!!.copy(
                            designedVoiceId = designedVoiceId,
                            designedVoiceExpiresAtIso = if (designedVoiceId == null) null else expiresAtIso,
                        ),
                    )
                } else {
                    c
                }
            }
        }
    }

    override suspend fun updateActiveSpeakerPerspective(
        conversationId: String,
        perspective: SpeakerPerspective,
    ) {
        updateActiveEditionSpeaker(conversationId, perspective, null)
    }

    override suspend fun updateActiveEditionSpeaker(
        conversationId: String,
        perspective: SpeakerPerspective,
        coAuthorName: String?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) {
                    c.copy(activeSpeakerPerspective = perspective, activeCoAuthorName = coAuthorName)
                } else {
                    c
                }
            }
        }
    }

    override suspend fun updateResponseLanguageOverride(
        conversationId: String,
        mode: ResponseLanguageMode?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) c.copy(responseLanguageOverride = mode) else c
            }
        }
    }

    override suspend fun createBookClubConversation(
        work: WorkContext,
        participants: List<CreatorPersona>,
        lockedParticipantVoiceProfiles: Map<String, VoiceProfile>,
        title: String,
        conversationId: String,
    ): Conversation {
        val distinct = participants.distinctBy { it.id }
        val lead = distinct.first()
        val leadVoice = lockedParticipantVoiceProfiles[lead.id] ?: lead.defaultVoiceProfile
        val now = System.currentTimeMillis()
        val conv = Conversation(
            id = conversationId,
            title = title.ifBlank { "Book Club — ${work.title}" },
            creator = lead,
            work = work,
            lockedVoiceProfile = leadVoice,
            clubParticipants = distinct,
            lockedParticipantVoiceProfiles = lockedParticipantVoiceProfiles,
            activeClubSpeakerId = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            updatedAtIso = Instant.ofEpochMilli(now).toString(),
        )
        _conversations.update { listOf(conv) + it }
        return conv
    }

    override suspend fun updateActiveClubSpeaker(
        conversationId: String,
        speakerCreatorId: String?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) c.copy(activeClubSpeakerId = speakerCreatorId) else c
            }
        }
    }

    override suspend fun updateLockedParticipantVoiceProfileDesign(
        conversationId: String,
        creatorId: String,
        designedVoiceId: String?,
        expiresAtIso: String?,
    ) {
        _conversations.update { list ->
            list.map { c ->
                if (c.id != conversationId) {
                    c
                } else {
                    val existing = c.lockedParticipantVoiceProfiles[creatorId] ?: return@map c
                    val updated = existing.copy(
                        designedVoiceId = designedVoiceId,
                        designedVoiceExpiresAtIso = if (designedVoiceId == null) null else expiresAtIso,
                    )
                    c.copy(
                        lockedVoiceProfile = if (c.creator.id == creatorId) updated else c.lockedVoiceProfile,
                        lockedParticipantVoiceProfiles = c.lockedParticipantVoiceProfiles + (creatorId to updated),
                    )
                }
            }
        }
    }

    override suspend fun deleteConversation(conversationId: String) {
        _conversations.update { list -> list.filterNot { it.id == conversationId } }
    }

    var upsertFromCloudCalls = 0
    var upsertReferencesFromCloudCalls = 0

    override suspend fun upsertFromCloud(cloudConversations: List<Conversation>) {
        upsertFromCloudCalls++
    }

    override suspend fun saveReference(reference: SavedReference) {
        _saved.update { listOf(reference) + it }
    }

    override suspend fun updateSavedReference(reference: SavedReference) {
        _saved.update { list -> list.map { if (it.id == reference.id) reference else it } }
    }

    override suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>) {
        upsertReferencesFromCloudCalls++
    }
    override suspend fun deleteSavedReference(referenceId: String) {
        _saved.update { list -> list.filterNot { it.id == referenceId } }
    }
}

private class FakeCloudSyncService : CloudSyncService {
    private val _authUser = MutableStateFlow<AuthUser?>(null)
    override val authUser: StateFlow<AuthUser?> = _authUser.asStateFlow()
    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.SignedOut)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()
    override val isConfigured: Boolean = true
    var syncSettingsCalls = 0
    var syncConversationsCalls = 0
    var syncReferencesCalls = 0
    var syncAllCalls = 0
    val signedInTokens = mutableListOf<String>()

    fun setSignedIn(user: AuthUser) {
        _authUser.value = user
        _syncStatus.value = SyncStatus.Synced(user, System.currentTimeMillis())
    }

    override fun reconfigure(config: FirebaseConfig) = Unit
    override suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUser> {
        signedInTokens.add(idToken)
        val user = AuthUser(uid = "uid-google")
        _authUser.value = user
        return Result.success(user)
    }

    override suspend fun signOut() {
        _authUser.value = null
        _syncStatus.value = SyncStatus.SignedOut
    }

    override suspend fun syncSettings(localSettings: AppSettings): Result<SyncableSettings> {
        syncSettingsCalls++
        return Result.success(localSettings.toSyncableSettings())
    }

    override suspend fun syncConversations(localConversations: List<Conversation>): Result<List<Conversation>> {
        syncConversationsCalls++
        return Result.success(localConversations)
    }

    override suspend fun syncSavedReferences(localReferences: List<SavedReference>): Result<List<SavedReference>> {
        syncReferencesCalls++
        return Result.success(localReferences)
    }

    override suspend fun syncAll(): Result<Unit> {
        syncAllCalls++
        return Result.success(Unit)
    }
}
