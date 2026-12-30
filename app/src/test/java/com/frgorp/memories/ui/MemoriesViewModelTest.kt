package com.frgorp.memories.ui

import com.frgorp.memories.di.AppContainer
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
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.FirebaseConfig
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
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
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

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        viewModel.startCuratedConversation(marcus, marcus.defaultWorks.first())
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

        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
        viewModel.startCuratedConversation(kurosawa, kurosawa.defaultWorks.first())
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

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        viewModel.startCuratedConversation(marcus, marcus.defaultWorks.first())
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
    fun mp3AudioIsCachedDirectlyWithoutWavWrappingWhilePcmGetsWavHeader() = runTest(testDispatcher) {
        val tempDir = Files.createTempDirectory("memories_mp3_cache_test").toFile()
        try {
            val fakeContainer = FakeAppContainer()
            val mp3Payload = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x11, 0x22) // ID3 header bytes
            fakeContainer.fakeTts.nextMimeType = "audio/mpeg"
            fakeContainer.fakeTts.nextAudioBytes = mp3Payload
            fakeContainer.fakeTts.nextIsWavEncoded = false

            val viewModel = MemoriesViewModel(
                container = fakeContainer,
                audioCacheDir = tempDir,
                ioDispatcher = testDispatcher,
            )
            val collectJob = launch { viewModel.uiState.collect {} }

            val marcus = CuratedCatalog.findById("marcus-aurelius")!!
            viewModel.startCuratedConversation(marcus, marcus.defaultWorks.first())
            advanceUntilIdle()

            viewModel.sendMessage("First question (MP3 response)")
            advanceUntilIdle()

            val firstCreatorMsg = viewModel.uiState.value.activeConversation!!.messages.last()
            val mp3Path = firstCreatorMsg.localAudioPath
            assertNotNull(mp3Path)
            assertTrue("Expected .mp3 extension, got $mp3Path", mp3Path!!.endsWith(".mp3"))
            val savedMp3Bytes = File(mp3Path).readBytes()
            assertArrayEquals(mp3Payload, savedMp3Bytes)

            // Verify raw PCM turn still wraps with a 44-byte RIFF/WAVE header into .wav
            val pcmPayload = byteArrayOf(1, 2, 3, 4)
            fakeContainer.fakeTts.nextMimeType = "audio/L16;codec=pcm;rate=24000"
            fakeContainer.fakeTts.nextAudioBytes = pcmPayload
            fakeContainer.fakeTts.nextIsWavEncoded = false

            viewModel.sendMessage("Second question (raw PCM response)")
            advanceUntilIdle()

            val secondCreatorMsg = viewModel.uiState.value.activeConversation!!.messages.last()
            val wavPath = secondCreatorMsg.localAudioPath
            assertNotNull(wavPath)
            assertTrue("Expected .wav extension, got $wavPath", wavPath!!.endsWith(".wav"))
            val savedWavBytes = File(wavPath).readBytes()
            assertEquals("RIFF", String(savedWavBytes.copyOfRange(0, 4), Charsets.US_ASCII))
            assertEquals(44 + pcmPayload.size, savedWavBytes.size)

            collectJob.cancel()
        } finally {
            tempDir.deleteRecursively()
        }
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

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        viewModel.startCuratedConversation(marcus, marcus.defaultWorks.first())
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        viewModel.startCuratedConversation(marcus, haysEdition)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        viewModel.startCuratedConversation(marcus, haysEdition)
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
    fun scannedCuratedIsbnStartsMatchingCuratedEditionWithBanner() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        // Gregory Hays translation of Meditations
        viewModel.onIsbnScannedFromLibrary("978-0-8129-6825-5")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.destination is MemoriesDestination.Chat)
        assertEquals("Marcus Aurelius", state.activeConversation?.creator?.name)
        assertEquals("Gregory Hays", state.activeConversation?.work?.translatorName)
        assertEquals("9780812968255", state.activeConversation?.work?.normalizedIsbn)
        assertTrue(state.infoMessage?.contains("Matched curated edition") == true)
        assertEquals(0, fakeContainer.fakeIsbnLookup.lookupCalls.size)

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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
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

        val luXun = CuratedCatalog.findById("lu-xun")!!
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val luXun = CuratedCatalog.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.first()
        viewModel.startCuratedConversation(luXun, ahQ)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val luXun = CuratedCatalog.findById("lu-xun")!!
        viewModel.startCuratedConversation(luXun, luXun.defaultWorks.first())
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val luXun = CuratedCatalog.findById("lu-xun")!!
        viewModel.startCuratedConversation(luXun, luXun.defaultWorks.first())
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

    @Test
    fun startBookClubPresetAndCustomTableLockDistinctVoicesEvenOnCollidingDefaults() = runTest(testDispatcher) {
        val fakeContainer = FakeAppContainer()
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        // 1. Curated preset: Stoicism Meets St. Petersburg (3 distinct voices)
        val preset = CuratedCatalog.curatedBookClubPresets.first { it.id == "stoicism-meets-st-petersburg" }
        viewModel.startBookClubPreset(preset)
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
        val luXun = CuratedCatalog.findById("lu-xun")!!
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val preset = CuratedCatalog.curatedBookClubPresets.first { it.id == "stoicism-meets-st-petersburg" }
        viewModel.startBookClubPreset(preset)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val preset = CuratedCatalog.curatedBookClubPresets.first { it.id == "stoicism-meets-st-petersburg" }
        viewModel.startBookClubPreset(preset)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val preset = CuratedCatalog.curatedBookClubPresets.first { it.id == "stoicism-meets-st-petersburg" }
        viewModel.startBookClubPreset(preset)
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
        val viewModel = MemoriesViewModel(fakeContainer, ioDispatcher = testDispatcher)
        val collectJob = launch { viewModel.uiState.collect {} }

        val preset = CuratedCatalog.curatedBookClubPresets.first { it.id == "creation-and-irony" }
        viewModel.startBookClubPreset(preset)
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
}

private class FakeAppContainer : AppContainer {
    override val defaultGeminiApiKey: String = "test-api-key"
    override val defaultFirebaseConfig: FirebaseConfig = FirebaseConfig()

    val fakeSettings = FakeSettingsRepository(defaultGeminiApiKey, defaultFirebaseConfig)
    val fakeConversations = FakeConversationRepository()
    val fakeChat = FakeCreatorChatService()
    val fakeTts = FakeGeminiTtsService()
    val fakeAudio = FakeAudioPlayer()
    val fakeVoice = FakeVoiceRecognizer()
    val fakeCloud = FakeCloudSyncService()
    val fakeIsbnLookup = FakeIsbnLookupService()

    override val settingsRepository: SettingsRepository = fakeSettings
    override val conversationRepository: ConversationRepository = fakeConversations
    override val creatorChatService: CreatorChatService = fakeChat
    override val geminiTtsService: GeminiTtsService = fakeTts
    override val audioPlayer: AudioPlayer = fakeAudio
    override val voiceRecognizer: VoiceRecognizer = fakeVoice
    override val cloudSyncService: CloudSyncService = fakeCloud
    override val isbnLookupService: IsbnLookupService = fakeIsbnLookup
}

private class FakeIsbnLookupService : IsbnLookupService {
    val lookupCalls = mutableListOf<String>()
    var nextResult: Result<IsbnBookMetadata?> = Result.success(null)

    override suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?> {
        lookupCalls.add(isbn)
        return nextResult
    }
}

private class FakeCreatorChatService : CreatorChatService {
    var lastPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR
    var lastResolvedLanguage: ResolvedResponseLanguage? = null
    var lastClubTargetIds: List<String> = emptyList()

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
        return Result.success(
            CreatorReply(
                replyText = if (speakerPerspective == SpeakerPerspective.TRANSLATOR) {
                    "In my translation, I rendered this term plainly while leaving the Greek ambiguity visible."
                } else {
                    "Human vanity reshapes every recollection in the grove."
                },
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
    val synthesizeLanguageCalls = mutableListOf<ResolvedResponseLanguage?>()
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
        synthesizeLanguageCalls.add(resolvedLanguage)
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

    override suspend fun play(messageId: String, audio: SynthesizedAudio): Result<Unit> {
        playedMessageIds.add(messageId)
        _state.value = SpeechAudioState.Playing(messageId, audio.voiceNameUsed, 0.25f, 12_000L)
        return Result.success(Unit)
    }

    override suspend fun playFile(messageId: String, filePath: String, voiceName: String): Result<Unit> {
        playedMessageIds.add(messageId)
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
    override val isAvailable: Boolean get() = available
    override fun startListening(localeTag: String) {
        startedLocales.add(localeTag)
    }
    override fun stopListening() = Unit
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

    override suspend fun mergeCloudSettings(cloudSettings: SyncableSettings): AppSettings =
        updateSettings { it.applySyncableSettings(cloudSettings) }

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
    ): Conversation {
        val now = System.currentTimeMillis()
        val conv = Conversation(
            id = conversationId,
            title = title,
            creator = creator,
            work = work,
            lockedVoiceProfile = lockedVoiceProfile,
            lockedTranslatorVoiceProfile = lockedTranslatorVoiceProfile,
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
        _conversations.update { list ->
            list.map { c ->
                if (c.id == conversationId) c.copy(activeSpeakerPerspective = perspective) else c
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

    override suspend fun upsertFromCloud(cloudConversations: List<Conversation>) = Unit
    override suspend fun saveReference(reference: SavedReference) {
        _saved.update { listOf(reference) + it }
    }

    override suspend fun updateSavedReference(reference: SavedReference) {
        _saved.update { list -> list.map { if (it.id == reference.id) reference else it } }
    }

    override suspend fun upsertReferencesFromCloud(cloudReferences: List<SavedReference>) = Unit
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
    var syncReferencesCalls = 0

    fun setSignedIn(user: AuthUser) {
        _authUser.value = user
        _syncStatus.value = SyncStatus.Synced(user, System.currentTimeMillis())
    }

    override fun reconfigure(config: FirebaseConfig) = Unit
    override suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUser> =
        Result.success(AuthUser(uid = "uid-google"))

    override suspend fun signOut() {
        _authUser.value = null
        _syncStatus.value = SyncStatus.SignedOut
    }

    override suspend fun syncSettings(localSettings: AppSettings): Result<SyncableSettings> {
        syncSettingsCalls++
        return Result.success(localSettings.toSyncableSettings())
    }

    override suspend fun syncConversations(localConversations: List<Conversation>): Result<List<Conversation>> =
        Result.success(localConversations)

    override suspend fun syncSavedReferences(localReferences: List<SavedReference>): Result<List<SavedReference>> {
        syncReferencesCalls++
        return Result.success(localReferences)
    }

    override suspend fun syncAll(): Result<Unit> = Result.success(Unit)
}
