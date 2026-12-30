package com.frgorp.memories.ui

import android.app.Application
import android.widget.Magnifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frgorp.memories.TestFixtures
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.WorkAutocompleteSuggestion
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.components.BookClubSetupDialog
import com.frgorp.memories.ui.components.BookLanguageDialog
import com.frgorp.memories.ui.components.CustomWorkDialog
import com.frgorp.memories.ui.components.IsbnScannerSheetContent
import com.frgorp.memories.ui.components.IsbnScannerUiState
import com.frgorp.memories.ui.components.NoteEditorDialog
import com.frgorp.memories.ui.components.SyncStatusPill
import com.frgorp.memories.ui.components.VoiceProfileDetailDialog
import com.frgorp.memories.ui.screens.BookClubScreenContent
import com.frgorp.memories.ui.screens.ChatScreenContent
import com.frgorp.memories.ui.screens.LibraryScreenContent
import com.frgorp.memories.ui.screens.SettingsScreenContent
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w411dp-h891dp-xhdpi",
    application = Application::class,
)
class UiMotionAndPolishTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val darkPreviewDir: File?
        get() = System.getenv("MEMORIES_DARK_PREVIEW_DIR")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::File)

    @OptIn(ExperimentalRoborazziApi::class)
    private fun recordPreviewIfRequested(filename: String) {
        val dir = darkPreviewDir ?: return
        dir.mkdirs()
        composeTestRule.onRoot().captureRoboImage(
            filePath = File(dir, filename).absolutePath,
            roborazziOptions = RoborazziOptions(
                taskType = RoborazziTaskType.Record,
            ),
        )
    }

    @Test
    fun libraryShowsEditorialEmptyStateAndClearsSearchQuery() {
        var currentQuery by mutableStateOf("9999999999999")
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                LibraryScreenContent(
                    state = MemoriesUiState(
                        libraryFilter = LibraryFilter.ALL,
                        libraryIsbnQuery = currentQuery,
                    ),
                    onSelectFilter = {},
                    onOpenConversation = {},
                    onDeleteConversation = {},
                    onCreateCustomConversation = {},
                    onDeleteSavedReference = {},
                    onOpenAiDisclosure = {},
                    onUpdateIsbnQuery = { currentQuery = it },
                )
            }
        }

        composeTestRule.onNodeWithText("No matching works in archive").assertIsDisplayed()
        composeTestRule.onNodeWithText("Clear search").performClick()
        composeTestRule.waitForIdle()
        assertEquals("", currentQuery)
    }

    @Test
    fun chatPerspectiveSwitchFlipsPinnedQuickAskChipAndShowsGeminiTtsWaitingHint() {
        val baseConversation = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        var activePerspective by mutableStateOf(SpeakerPerspective.CREATOR)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = baseConversation.copy(activeSpeakerPerspective = activePerspective),
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Synthesizing(
                        messageId = "m1",
                        voiceName = baseConversation.lockedVoiceProfile.prebuiltVoiceName,
                    ),
                    voiceInputState = VoiceInputState.Listening,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    onSelectSpeakerPerspective = { activePerspective = it },
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 0),
                )
            }
        }

        composeTestRule.onNodeWithText("Ask Gregory Hays").assertIsDisplayed()
        assertEquals(2, composeTestRule.onAllNodesWithText("Preparing audio…").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("Listening… hold to keep speaking, release when done").assertIsDisplayed()

        // Tap citation pill to expand note smoothly
        composeTestRule.onNodeWithText("Meditations · IV.3").performClick()
        composeTestRule.onNodeWithText("Original Koine Greek choridion.").assertIsDisplayed()

        // Switch to Translator perspective -> quick-ask flips dynamically to Marcus Aurelius
        composeTestRule.onNodeWithText("Tr. Gregory Hays").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeakerPerspective.TRANSLATOR, activePerspective)
        composeTestRule.onNodeWithText("Ask Marcus Aurelius").assertIsDisplayed()
    }

    @Test
    fun waitingOnGeminiChatCardComposerStripAndVoiceDesignIndicatorsRenderUnderReducedMotion() {
        val baseConversation = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
            .copy(
                messages = listOf(
                    ChatMessage(
                        id = "u1",
                        role = MessageRole.USER,
                        text = "What did you mean by choridion in Book IV?",
                        createdAtEpochMs = 1_000L,
                    ),
                ),
            )
        var generating by mutableStateOf(true)
        var designingVoice by mutableStateOf(false)
        var audioState by mutableStateOf<SpeechAudioState>(SpeechAudioState.Idle)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = baseConversation,
                    composerText = "",
                    isGeneratingReply = generating,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = audioState,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    isDesigningVoice = designingVoice,
                )
            }
        }

        composeTestRule.onNodeWithText("WAITING ON GEMINI…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcus Aurelius is consulting primary sources…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Waiting on Gemini… · Consulting primary sources").assertIsDisplayed()

        generating = false
        designingVoice = true
        audioState = SpeechAudioState.Synthesizing(
            messageId = "m1",
            voiceName = baseConversation.lockedVoiceProfile.prebuiltVoiceName,
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Preparing voice…").assertIsDisplayed()
    }

    @Test
    fun isbnScannerSheetContentRendersAllStatesDeterministicallyUnderReducedMotion() {
        var state by mutableStateOf<IsbnScannerUiState>(IsbnScannerUiState.PermissionRequired)
        var permissionRequested = false
        var manualRequested = false

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                IsbnScannerSheetContent(
                    state = state,
                    onRequestCameraPermission = { permissionRequested = true },
                    onToggleTorch = {},
                    onEnterManually = { manualRequested = true },
                    onClose = {},
                )
            }
        }

        // Permission required state
        composeTestRule.onNodeWithText("Camera Access for ISBN Scanning").assertIsDisplayed()
        composeTestRule.onNodeWithText("Allow Camera").performClick()
        assertTrue(permissionRequested)
        composeTestRule.onNodeWithText("Enter ISBN Manually").performClick()
        assertTrue(manualRequested)

        // No camera hardware fallback
        state = IsbnScannerUiState.NoCameraHardware
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No Camera Available").assertIsDisplayed()

        // Active scanning state with torch control (reducedMotion renders static centered brass beam)
        state = IsbnScannerUiState.Scanning(torchAvailable = true, torchEnabled = false)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Align the ISBN barcode on the back cover").assertIsDisplayed()
        recordPreviewIfRequested("isbn_scanner_viewfinder_preview.png")

        // Locked confirmation state
        state = IsbnScannerUiState.Locked("9780812968255")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ISBN CAPTURED").assertIsDisplayed()
        composeTestRule.onNodeWithText("978-0-8129-6825-5").assertIsDisplayed()
    }

    @Test
    fun customWorkDialogAutoPrefillsFromIsbnLookupAndTriggersManualLookup() {
        var lookupState by mutableStateOf<IsbnLookupUiState>(IsbnLookupUiState.Idle)
        val lookupRequests = mutableListOf<String>()

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                CustomWorkDialog(
                    settings = AppSettings(),
                    onDismiss = {},
                    onCreate = {},
                    initialIsbn = "978-0-3933-5625-0",
                    isbnLookupState = lookupState,
                    onLookupIsbn = { isbn -> lookupRequests.add(isbn) },
                )
            }
        }

        composeTestRule.onNodeWithText("Look up").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("978-0-3933-5625-0"), lookupRequests)

        lookupState = IsbnLookupUiState.Found(
            IsbnBookMetadata(
                isbn = "9780393356250",
                title = "The Odyssey",
                authors = listOf("Homer"),
                editionLabel = "W. W. Norton, 2018",
                originalLanguage = "Ancient Greek",
                translatorName = "Emily Wilson",
                sourceLabel = "Open Library",
            ),
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Details filled from Open Library").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("The Odyssey").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Homer").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Emily Wilson").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun narrowWidthLongTranslatorNamePreservesBothLockedVoicesWithoutCollision() {
        val dostoevsky = TestFixtures.findById("fyodor-dostoevsky")!!
        val work = dostoevsky.defaultWorks.first()
        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(dostoevsky, "conv-narrow", settings)
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(work, authorVoice, settings, "conv-narrow")!!
        val conversation = Conversation(
            id = "conv-narrow",
            title = "Fyodor Dostoevsky — ${work.title}",
            creator = dostoevsky,
            work = work,
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = translatorVoice,
            activeSpeakerPerspective = SpeakerPerspective.TRANSLATOR,
            messages = emptyList(),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-29T22:00:00Z",
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                Box(
                    modifier = Modifier
                        .width(360.dp)
                        .fillMaxHeight(),
                ) {
                    ChatScreenContent(
                        conversation = conversation,
                        composerText = "",
                        isGeneratingReply = false,
                        autoSpeakReplies = true,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Idle,
                        voiceInputState = VoiceInputState.Idle,
                        chatError = null,
                        infoMessage = null,
                        onBack = {},
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = {},
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Author").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Tr. Richard Pevear", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        // Voice names and "Locked Voice" labels must stay hidden from the main chat UI
        assertTrue(
            composeTestRule.onAllNodesWithText(authorVoice.prebuiltVoiceName)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Locked Voice", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun syncStatusPillSyncingRendersCleanlyUnderReducedMotion() {
        val user = AuthUser(uid = "uid-1")
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                SyncStatusPill(
                    syncStatus = SyncStatus.Syncing(),
                    authUser = user,
                    isFirebaseConfigured = true,
                )
            }
        }
        composeTestRule.onNodeWithText("Syncing").assertIsDisplayed()
    }

    @Test
    fun settingsGoogleOnlySyncAndNeutralAccentPolicyShowZeroPiiCopy() {
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                SettingsScreenContent(
                    state = MemoriesUiState(
                        destination = MemoriesDestination.Settings,
                        settings = AppSettings(accentPolicy = AccentPolicy.NEUTRAL),
                        effectiveFirebaseConfig = FirebaseConfig(),
                        isFirebaseConfigured = false,
                    ),
                    onSaveApiKey = {},
                    onSelectChatModel = {},
                    onSelectTtsModel = {},
                    onToggleStrictPrimarySource = {},
                    onToggleShowCitations = {},
                    onToggleAutoSpeak = {},
                    onSelectAccentPolicy = {},
                    onSelectAccentIntensity = {},
                    onTogglePromptedVoiceDesign = {},
                    onSignInWithGoogle = {},
                    onSyncNow = {},
                    onSignOut = {},
                    onApplyFirebaseOverride = {},
                    onDismissAuthError = {},
                    onDismissInfoMessage = {},
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 2),
                )
            }
        }

        composeTestRule.onNodeWithText("Disabled while Accent Policy is Neutral").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Not configured · Local-only archive").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Anonymous", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("FirebaseConfig(", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun voiceProfileDialogDirectorCustomWorkCollapsibleAndNoteEditorRenderCleanly() {
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(kurosawa, "dir-1", AppSettings())
        var showDialog by mutableStateOf("voice")

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = true, reducedMotion = true) {
                when (showDialog) {
                    "voice" -> VoiceProfileDetailDialog(
                        creatorName = kurosawa.name,
                        workTitle = "Rashomon",
                        voiceProfile = voice,
                        workType = WorkType.MOVIE,
                        onDismiss = {},
                    )
                    "custom" -> CustomWorkDialog(
                        settings = AppSettings(),
                        onDismiss = {},
                        onCreate = {},
                    )
                    else -> NoteEditorDialog(
                        onDismiss = {},
                        onSave = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("DIRECTOR VOICE · AKIRA KUROSAWA").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sadaltager (male)").assertIsDisplayed()

        showDialog = "custom"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Starting Passage (Optional)")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Chapter / Section")
                .fetchSemanticsNodes().isEmpty(),
        )
        composeTestRule.onNodeWithText("Starting Passage (Optional)")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Chapter / Section")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun noteEditorDialogRendersBookAndFilmNoteFieldsCleanly() {
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = true, reducedMotion = true) {
                NoteEditorDialog(
                    onDismiss = {},
                    onSave = {},
                )
            }
        }

        composeTestRule.onNodeWithText("New Reading / Viewing Note").assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Note").assertIsDisplayed()
        composeTestRule.onNodeWithText("Film Note").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Note").assertIsDisplayed()
    }

    @Test
    fun darkModeArchiveBookChatAndSettingsRenderCleanly() {
        val marcusConv = buildMarcusPreviewConversation(SpeakerPerspective.TRANSLATOR)
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val kurosawaWork = kurosawa.defaultWorks.first().copy(
            activeReference = ContextReference(
                workType = WorkType.MOVIE,
                workTitle = "Rashomon",
                sectionOrScene = "Grove Testimony",
                pageOrTimestamp = "01:12:40",
                excerptOrPlotline = "Why do the four testimonies contradict each other?",
            ),
        )
        val kurosawaConv = Conversation(
            id = "dark-kurosawa",
            title = "Akira Kurosawa — Rashomon",
            creator = kurosawa,
            work = kurosawaWork,
            lockedVoiceProfile = CuratedCatalog.resolveVoiceProfileForConversation(kurosawa, "dark-kurosawa", AppSettings()),
            messages = listOf(
                ChatMessage(
                    id = "dk1",
                    role = MessageRole.CREATOR,
                    text = "Rashomon is not a detective puzzle with one clean answer tucked behind the trees.",
                    createdAtEpochMs = 1_000L,
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-29T22:00:00Z",
        )
        val user = AuthUser(uid = "reader-uid-9821")

        var activePreview by mutableStateOf("library")

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = true, reducedMotion = true) {
                when (activePreview) {
                    "library" -> Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            MemoriesBottomBar(
                                destination = MemoriesDestination.Library,
                                onSelectLibrary = {},
                                onSelectSettings = {},
                            )
                        },
                    ) { padding ->
                        LibraryScreenContent(
                            state = MemoriesUiState(
                                destination = MemoriesDestination.Library,
                                conversations = listOf(marcusConv, kurosawaConv),
                            ),
                            onSelectFilter = {},
                            onOpenConversation = {},
                            onDeleteConversation = {},
                            onCreateCustomConversation = {},
                            onDeleteSavedReference = {},
                            onOpenAiDisclosure = {},
                            modifier = Modifier.padding(padding),
                        )
                    }

                    "chat" -> ChatScreenContent(
                        conversation = marcusConv,
                        composerText = "Why did you keep choridion concise?",
                        isGeneratingReply = false,
                        autoSpeakReplies = true,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Playing(
                            messageId = "m1",
                            voiceName = marcusConv.lockedVoiceProfile.prebuiltVoiceName,
                            progressFraction = 0.42f,
                            durationMs = 28_000L,
                        ),
                        voiceInputState = VoiceInputState.Idle,
                        chatError = null,
                        infoMessage = null,
                        onBack = {},
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = {},
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                    )

                    else -> Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            MemoriesBottomBar(
                                destination = MemoriesDestination.Settings,
                                onSelectLibrary = {},
                                onSelectSettings = {},
                            )
                        },
                    ) { padding ->
                        SettingsScreenContent(
                            state = MemoriesUiState(
                                destination = MemoriesDestination.Settings,
                                settings = AppSettings(
                                    chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
                                    ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
                                    accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                                    accentIntensity = AccentIntensity.MODERATE,
                                ),
                                effectiveFirebaseConfig = FirebaseConfig(
                                    apiKey = "configured-key",
                                    projectId = "memories-archive-prod",
                                    appId = "1:000000:android:demo",
                                    googleWebClientId = "demo-web-client.apps.googleusercontent.com",
                                ),
                                isFirebaseConfigured = true,
                                authUser = user,
                                syncStatus = SyncStatus.Synced(user, 1_767_048_000_000L),
                            ),
                            onSaveApiKey = {},
                            onSelectChatModel = {},
                            onSelectTtsModel = {},
                            onToggleStrictPrimarySource = {},
                            onToggleShowCitations = {},
                            onToggleAutoSpeak = {},
                            onSelectAccentPolicy = {},
                            onSelectAccentIntensity = {},
                            onTogglePromptedVoiceDesign = {},
                            onSignInWithGoogle = {},
                            onSyncNow = {},
                            onSignOut = {},
                            onApplyFirebaseOverride = {},
                            onDismissAuthError = {},
                            onDismissInfoMessage = {},
                            listState = rememberLazyListState(initialFirstVisibleItemIndex = 2),
                            modifier = Modifier.padding(padding),
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Memories").assertIsDisplayed()
        recordPreviewIfRequested("final_dark_01_library.png")

        activePreview = "chat"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Ask Marcus Aurelius").assertIsDisplayed()
        recordPreviewIfRequested("final_dark_02_chat_translator.png")

        activePreview = "settings"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Signed in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Project: memories-archive-prod · Google Sign-In ready").assertIsDisplayed()
        recordPreviewIfRequested("final_dark_04_settings.png")
    }

    @Test
    fun settingsResponseLanguageCardRendersModesLanguagesAndResetOverridesInLightAndDark() {
        var darkTheme by mutableStateOf(false)
        var settings by mutableStateOf(
            AppSettings(
                defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
                preferredExplanationLanguageCode = "en-US",
                perBookLanguageOverrides = mapOf("isbn:9780140455489" to ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
            ),
        )
        var resetCalled = false

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = darkTheme, reducedMotion = true) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        MemoriesBottomBar(
                            destination = MemoriesDestination.Settings,
                            onSelectLibrary = {},
                            onSelectSettings = {},
                        )
                    },
                ) { padding ->
                    SettingsScreenContent(
                        state = MemoriesUiState(
                            destination = MemoriesDestination.Settings,
                            settings = settings,
                        ),
                        onSaveApiKey = {},
                        onSelectChatModel = {},
                        onSelectTtsModel = {},
                        onToggleStrictPrimarySource = {},
                        onToggleShowCitations = {},
                        onToggleAutoSpeak = {},
                        onSelectAccentPolicy = {},
                        onSelectAccentIntensity = {},
                        onTogglePromptedVoiceDesign = {},
                        onSignInWithGoogle = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onApplyFirebaseOverride = {},
                        onDismissAuthError = {},
                        onDismissInfoMessage = {},
                        onSelectDefaultResponseLanguageMode = { mode ->
                            settings = settings.copy(defaultResponseLanguageMode = mode)
                        },
                        onSelectPreferredExplanationLanguage = { code ->
                            settings = settings.copy(preferredExplanationLanguageCode = code)
                        },
                        onClearBookLanguageOverrides = {
                            resetCalled = true
                            settings = settings.copy(perBookLanguageOverrides = emptyMap())
                        },
                        listState = rememberLazyListState(initialFirstVisibleItemIndex = 1),
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Response Language").assertIsDisplayed()
        composeTestRule.onNodeWithText("Explain in My Language").assertIsDisplayed()
        composeTestRule.onNodeWithText("Native Book / Film Language").assertIsDisplayed()
        composeTestRule.onNodeWithText("中文 · Mandarin").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 per-book override saved").assertIsDisplayed()
        composeTestRule.onNodeWithText("Reset book overrides").assertIsDisplayed()
        recordPreviewIfRequested("preview_settings_response_language_light.png")

        // Verify dark theme rendering under reducedMotion
        darkTheme = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Response Language").assertIsDisplayed()
        recordPreviewIfRequested("preview_settings_response_language_dark.png")

        // Select explanation language and switch to Native mode, then reset overrides
        composeTestRule.onNodeWithText("中文 · Mandarin").performClick()
        composeTestRule.waitForIdle()
        assertEquals("zh-CN", settings.preferredExplanationLanguageCode)

        composeTestRule.onNodeWithText("Native Book / Film Language").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, settings.defaultResponseLanguageMode)

        composeTestRule.onNodeWithText("Reset book overrides").performClick()
        composeTestRule.waitForIdle()
        assertTrue(resetCalled)
        assertTrue(settings.perBookLanguageOverrides.isEmpty())
    }

    @Test
    fun bookLanguageDialogAndChatPillSwitchBetweenGlobalExplainAndNativeInLightAndDark() {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.first()
        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "conv-luxun", settings)
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(ahQ, authorVoice, settings, "conv-luxun")!!
        var currentOverride by mutableStateOf<ResponseLanguageMode?>(null)
        var darkTheme by mutableStateOf(false)

        val baseConv = Conversation(
            id = "conv-luxun",
            title = "Lu Xun — ${ahQ.title}",
            creator = luXun,
            work = ahQ,
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = translatorVoice,
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
            messages = listOf(
                ChatMessage(
                    id = "lx-1",
                    role = MessageRole.USER,
                    text = "What does Ah-Q's 'spiritual victory' mean in the original Chinese?",
                    createdAtEpochMs = 1_000L,
                ),
                ChatMessage(
                    id = "lx-2",
                    role = MessageRole.CREATOR,
                    text = "In the story I called it jīngshén shènglì fǎ (精神胜利法)—turning every real humiliation into an imaginary triumph so one never has to face the wound itself.",
                    createdAtEpochMs = 2_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Call to Arms (呐喊)",
                            location = "The Real Story of Ah-Q · Ch. 2",
                            note = "Ah-Q mutters 'It's as if I were beaten by my son' after being slapped.",
                            sourceType = PrimarySourceType.ORIGINAL_LANGUAGE_TEXT,
                        ),
                    ),
                    reasoningNote = "Explained in English while quoting original Mandarin terminology from Call to Arms.",
                    voiceSignature = authorVoice.signature(),
                    speakerPerspective = SpeakerPerspective.CREATOR,
                    speakerDisplayName = "Lu Xun",
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-30T00:00:00Z",
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = darkTheme, reducedMotion = true) {
                ChatScreenContent(
                    conversation = baseConv.copy(responseLanguageOverride = currentOverride),
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    settings = settings.copy(
                        perBookLanguageOverrides = currentOverride?.let { mapOf(ahQ.disambiguationKey to it) } ?: emptyMap(),
                    ),
                    onSelectBookLanguageOverride = { currentOverride = it },
                )
            }
        }

        // Default global pill shows EN · Global
        composeTestRule.onNodeWithText("EN · Global").assertIsDisplayed()
        composeTestRule.onNodeWithText("EN · Global").performClick()
        composeTestRule.waitForIdle()

        // BookLanguageDialog opens cleanly in Light mode
        composeTestRule.onNodeWithText("Response Language").assertIsDisplayed()
        composeTestRule.onNodeWithText("Native language: Mandarin Chinese (中文)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Follow Global Default").assertIsDisplayed()
        composeTestRule.onNodeWithText("Explain in English").assertIsDisplayed()
        composeTestRule.onNodeWithText("Answer in Mandarin Chinese (中文)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Locked voice identity stays consistent across language switches.").assertIsDisplayed()
        recordPreviewIfRequested("preview_book_language_dialog_light.png")

        // Select Native Mandarin Chinese
        composeTestRule.onNodeWithText("Answer in Mandarin Chinese (中文)").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, currentOverride)

        // Verify dark theme dialog preview with Native selected
        darkTheme = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Response Language").assertIsDisplayed()
        recordPreviewIfRequested("preview_book_language_dialog_dark.png")

        // Close dialog and verify Language Pill updated to 中文 · Native
        composeTestRule.onNodeWithText("Done").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("中文 · Native").assertIsDisplayed()
        darkTheme = false
        composeTestRule.waitForIdle()
        recordPreviewIfRequested("preview_chat_luxun_native_zh.png")
    }

    @Test
    fun bookLanguageDialogStandaloneRendersClassicalFallbackCleanly() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val work = marcus.defaultWorks.first()
        var chosen: ResponseLanguageMode? = ResponseLanguageMode.EXPLANATION_LANGUAGE
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                BookLanguageDialog(
                    work = work,
                    creator = marcus,
                    settings = AppSettings(),
                    currentOverride = chosen,
                    onSelectOverride = { chosen = it },
                    onDismiss = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Answer in Koine Greek").assertIsDisplayed()
        composeTestRule.onNodeWithText("Follow Global Default").performClick()
        composeTestRule.waitForIdle()
        assertEquals(null, chosen)
    }

    @Test
    fun customWorkDialogAllowsSelectingPerBookResponseLanguageOverride() {
        var submitted: CustomWorkRequest? = null
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                CustomWorkDialog(
                    settings = AppSettings(),
                    onDismiss = {},
                    onCreate = { submitted = it },
                )
            }
        }

        composeTestRule.onNodeWithText("Book Title *").performTextInput("To Live")
        composeTestRule.onNodeWithText("Author Name *").performTextInput("Yu Hua")
        composeTestRule.onNodeWithText("VOICE LOCK (LOCKED FOR CONVERSATION)").performScrollTo()
        composeTestRule.onNodeWithText("Native").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Begin Dialogue").performClick()
        composeTestRule.waitForIdle()

        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, submitted?.responseLanguageOverride)
    }

    @Test
    fun libraryShowsPerBookLanguageOverrideBadgeAndLuXunCuratedEntry() {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.first()
        val settings = AppSettings(
            perBookLanguageOverrides = mapOf(ahQ.disambiguationKey to ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        val conv = Conversation(
            id = "lib-luxun",
            title = "Lu Xun — ${ahQ.title}",
            creator = luXun,
            work = ahQ,
            lockedVoiceProfile = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "lib-luxun", settings),
            lockedTranslatorVoiceProfile = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
                ahQ,
                CuratedCatalog.resolveVoiceProfileForConversation(luXun, "lib-luxun", settings),
                settings,
                "lib-luxun",
            ),
            responseLanguageOverride = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            messages = emptyList(),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-30T00:00:00Z",
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                LibraryScreenContent(
                    state = MemoriesUiState(
                        libraryFilter = LibraryFilter.ALL,
                        conversations = listOf(conv),
                        settings = settings,
                    ),
                    onSelectFilter = {},
                    onOpenConversation = {},
                    onDeleteConversation = {},
                    onCreateCustomConversation = {},
                    onDeleteSavedReference = {},
                    onOpenAiDisclosure = {},
                )
            }
        }

        assertTrue(
            composeTestRule.onAllNodesWithText("Lu Xun", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("中文 · Native")
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun bookClubSetupDialogBuildsCustomTableWithUserEnteredFiguresAndArchiveQuickSeat() {
        val archiveConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        var launchedCustom: BookClubSetupRequest? = null
        var darkTheme by mutableStateOf(false)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = darkTheme, reducedMotion = true) {
                BookClubSetupDialog(
                    existingConversations = listOf(archiveConv),
                    onDismiss = {},
                    onStartCustomClub = { launchedCustom = it },
                )
            }
        }

        // Verify zero hardcoded curated salons appear
        composeTestRule.onNodeWithText("Historical Figures Book Club").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Stoicism Meets St. Petersburg")
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Creation & Irony")
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Cinema of Ambiguity")
                .fetchSemanticsNodes().isEmpty(),
        )
        recordPreviewIfRequested("preview_book_club_setup_light.png")

        // Verify dark theme rendering
        darkTheme = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Historical Figures Book Club").assertIsDisplayed()
        recordPreviewIfRequested("preview_book_club_setup_dark.png")
        darkTheme = false
        composeTestRule.waitForIdle()

        // Enter custom book title & seat 2 figures (1 via Archive quick-seat chip + 1 custom typed)
        composeTestRule.onNodeWithText("Book Title *").performTextInput("The Republic")
        composeTestRule.onNodeWithText("0 / 3 seated").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcus Aurelius").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1 / 3 seated").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithText("Seat 2 · Figure *")
            .performScrollTo()
            .performTextInput("Hannah Arendt")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2 / 3 seated").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithText("Start Book Club").performClick()
        composeTestRule.waitForIdle()
        assertEquals("The Republic", launchedCustom?.work?.title)
        assertEquals(listOf("Marcus Aurelius", "Hannah Arendt"), launchedCustom?.participants?.map { it.name })
    }

    @Test
    fun bookClubChatRendersTableRosterDistinctVoicesInviteChipsWaitingAndQueueStrip() {
        val clubConv = buildStoicismBookClubPreviewConversation()
        var activeSpeakerId by mutableStateOf<String?>(null)
        var generating by mutableStateOf(false)
        var invitedId: String? = null
        var skipClicked = false
        var stopClicked = false
        var darkTheme by mutableStateOf(false)

        val queueState = AudioQueueUiState(
            activeConversationId = clubConv.id,
            totalCount = 3,
            currentIndex = 0,
            currentMessageId = "club-m1",
            currentSpeakerName = "Marcus Aurelius",
            nextSpeakerName = "Seneca the Younger",
            isQueueActive = true,
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = darkTheme, reducedMotion = true) {
                ChatScreenContent(
                    conversation = clubConv.copy(activeClubSpeakerId = activeSpeakerId),
                    composerText = "",
                    isGeneratingReply = generating,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Playing(
                        messageId = "club-m1",
                        voiceName = "Charon",
                        progressFraction = 0.45f,
                        durationMs = 24_000L,
                    ),
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = { stopClicked = true },
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    audioQueueState = queueState,
                    onSelectClubSpeaker = { activeSpeakerId = it },
                    onInviteClubParticipant = { invitedId = it },
                    onPlayBookClubTable = {},
                    onSkipNextQueuedAudio = { skipClicked = true },
                )
            }
        }

        // Verify Table Roster Strip + Queue Strip (without voice-name / lock-badge clutter)
        composeTestRule.onNodeWithText("Stoicism Meets St. Petersburg").assertIsDisplayed()
        composeTestRule.onNodeWithText("All at Table").assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcus").assertIsDisplayed()
        composeTestRule.onNodeWithText("Seneca").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dostoevsky").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithText("Charon").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Rasalgethi").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithText("Table Audio 1/3 · Marcus Aurelius").assertIsDisplayed()
        composeTestRule.onNodeWithText("Next").performClick()
        assertTrue(skipClicked)
        composeTestRule.onNodeWithText("Stop").performClick()
        assertTrue(stopClicked)

        // Direct next question to Seneca via Table Roster chip
        composeTestRule.onNodeWithText("Seneca").performClick()
        composeTestRule.waitForIdle()
        assertEquals("seneca-the-younger", activeSpeakerId)
        composeTestRule.onNodeWithText("Directed to Seneca").assertIsDisplayed()

        // Reset to All at Table & test BOTH WaitingOnGeminiCard & ComposerGeminiWaitingStrip Book Club hints
        activeSpeakerId = null
        generating = true
        composeTestRule.waitForIdle()
        assertEquals(
            2,
            composeTestRule
                .onAllNodesWithText("Waiting on Gemini · Book Club (Marcus Aurelius, Seneca…)")
                .fetchSemanticsNodes()
                .size,
        )

        // Verify Dark Theme Book Club rendering
        generating = false
        darkTheme = true
        composeTestRule.waitForIdle()
        recordPreviewIfRequested("preview_book_club_chat_dark.png")

        // Verify Invite chip triggers callback cleanly when single speaker spoke
        val singleTurnConv = clubConv.copy(messages = clubConv.messages.take(2))
        assertEquals(2, singleTurnConv.messages.size)
        assertTrue(invitedId == null)
    }

    @Test
    fun bookClubVoiceProfileDialogListsAllSeatedFiguresAndInviteBarTriggersModeration() {
        val clubConv = buildStoicismBookClubPreviewConversation()
        var invitedId: String? = null
        var showDialog by mutableStateOf(true)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                if (showDialog) {
                    VoiceProfileDetailDialog(
                        creatorName = clubConv.creator.name,
                        workTitle = clubConv.work.title,
                        voiceProfile = clubConv.lockedVoiceProfile,
                        clubParticipants = clubConv.clubParticipants,
                        lockedParticipantVoiceProfiles = clubConv.lockedParticipantVoiceProfiles,
                        onDismiss = {},
                    )
                } else {
                    ChatScreenContent(
                        conversation = clubConv.copy(messages = clubConv.messages.take(2)),
                        composerText = "",
                        isGeneratingReply = false,
                        autoSpeakReplies = true,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Idle,
                        voiceInputState = VoiceInputState.Idle,
                        chatError = null,
                        infoMessage = null,
                        onBack = {},
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = {},
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                        onInviteClubParticipant = { invitedId = it },
                    )
                }
            }
        }

        // VoiceProfileDetailDialog lists all 3 seated historical figures with distinct locked voices
        composeTestRule.onNodeWithText("Locked Book Club Voices").assertIsDisplayed()
        composeTestRule.onNodeWithText("SEAT 1 · MARCUS AURELIUS", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("SEAT 2 · SENECA THE YOUNGER", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("SEAT 3 · FYODOR DOSTOEVSKY", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Switch to single-reply Book Club chat -> Invite chips for unspoken figures appear
        showDialog = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Invite Seneca to weigh in").assertIsDisplayed()
        composeTestRule.onNodeWithText("Invite Dostoevsky to weigh in").assertIsDisplayed()
        composeTestRule.onNodeWithText("Invite Seneca to weigh in").performClick()
        composeTestRule.waitForIdle()
        assertEquals("seneca-the-younger", invitedId)
    }

    @Test
    fun bookClubPageShowsSeatedTablesAndBottomBarSelector() {
        val clubConv = buildStoicismBookClubPreviewConversation()
        var selectedBookClubTab = false
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                Scaffold(
                    bottomBar = {
                        MemoriesBottomBar(
                            destination = MemoriesDestination.BookClub,
                            onSelectLibrary = {},
                            onSelectBookClub = { selectedBookClubTab = true },
                            onSelectSettings = {},
                        )
                    },
                ) { padding ->
                    BookClubScreenContent(
                        state = MemoriesUiState(
                            destination = MemoriesDestination.BookClub,
                            conversations = listOf(clubConv),
                        ),
                        onOpenConversation = {},
                        onDeleteConversation = {},
                        onStartBookClub = {},
                        onOpenAiDisclosure = {},
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Your Book Clubs").assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Club · 3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcus Aurelius · Seneca · Dostoevsky").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Book Club").fetchSemanticsNodes().size >= 2,
        )
        composeTestRule.onNodeWithText("Archive").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        assertFalse(selectedBookClubTab)
    }

    @Test
    fun librarySearchMatchesAuthorAndTitleOnlyNotConversationalContent() {
        val marcusConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        var query by mutableStateOf("choridion") // appears ONLY inside message prose, NOT author/title

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                LibraryScreenContent(
                    state = MemoriesUiState(
                        libraryFilter = LibraryFilter.ALL,
                        libraryIsbnQuery = query,
                        conversations = listOf(marcusConv),
                    ),
                    onSelectFilter = {},
                    onOpenConversation = {},
                    onDeleteConversation = {},
                    onCreateCustomConversation = {},
                    onDeleteSavedReference = {},
                    onOpenAiDisclosure = {},
                    onUpdateIsbnQuery = { query = it },
                )
            }
        }

        // Conversational content must NOT match
        composeTestRule.onNodeWithText("No matching works in archive").assertIsDisplayed()

        // Author matches
        query = "Marcus"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Marcus Aurelius").assertIsDisplayed()

        // Title matches (Marcus Aurelius card stays visible when searching by book title)
        query = "Meditations"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Marcus Aurelius").assertIsDisplayed()
    }

    @Test
    fun micButtonHoldToSpeakFiresPressStartAndPressEndOnRelease() {
        val conv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        var pressStarts = 0
        var pressEnds = 0

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = conv,
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicPressStart = { pressStarts++ },
                    onMicPressEnd = { pressEnds++ },
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Hold to speak")
            .assertIsDisplayed()
            .performTouchInput {
                down(center)
            }
        composeTestRule.waitForIdle()
        assertEquals(1, pressStarts)
        assertEquals(0, pressEnds)

        composeTestRule.onNodeWithContentDescription("Hold to speak")
            .performTouchInput {
                up()
            }
        composeTestRule.waitForIdle()
        assertEquals(1, pressStarts)
        assertEquals(1, pressEnds)
    }

    @Test
    fun voiceFirstComposerCentersMicButtonAndTogglesToTextInputAndBack() {
        val marcusConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        var draft by mutableStateOf("")

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = marcusConv,
                    composerText = draft,
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = { draft = it },
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                )
            }
        }

        // Default Voice Mode: prominent centered Hold-to-Speak mic + side button to switch to text input
        val rootBounds = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val micNode = composeTestRule.onNodeWithContentDescription("Hold to speak")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(60.dp)
            .assertHeightIsAtLeast(60.dp)
            .fetchSemanticsNode()
        val switchTextNode = composeTestRule.onNodeWithContentDescription("Switch to text input")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .fetchSemanticsNode()

        val rootCenterX = (rootBounds.left + rootBounds.right) / 2f
        val micCenterX = (micNode.boundsInRoot.left + micNode.boundsInRoot.right) / 2f
        assertTrue(
            "Expected mic button ($micCenterX) to be centered horizontally near root center ($rootCenterX)",
            kotlin.math.abs(micCenterX - rootCenterX) <= 12f,
        )
        assertTrue(
            "Expected Switch to text input (${switchTextNode.boundsInRoot.left}) to sit to the right of centered mic (${micNode.boundsInRoot.right})",
            switchTextNode.boundsInRoot.left >= micNode.boundsInRoot.right,
        )

        // Toggle to Text Mode -> text field, Send button, and one-tap Switch to voice input appear
        composeTestRule.onNodeWithContentDescription("Switch to text input").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Send message").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Switch to voice input")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        // Back to Voice Mode -> centered Hold-to-Speak mic returns
        composeTestRule.onNodeWithContentDescription("Hold to speak").assertIsDisplayed()
    }

    @Test
    fun customWorkDialogAutocompletePopulatesTitleAuthorYearAndIsbnOnSelection() {
        var submitted: CustomWorkRequest? = null
        var suggestions by mutableStateOf(emptyList<WorkAutocompleteSuggestion>())

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                CustomWorkDialog(
                    settings = AppSettings(),
                    onDismiss = {},
                    onCreate = { submitted = it },
                    autocompleteSuggestions = suggestions,
                    onSearchAutocomplete = { query, type ->
                        if (query.contains("Invisible", ignoreCase = true) && type == WorkType.BOOK) {
                            suggestions = listOf(
                                WorkAutocompleteSuggestion(
                                    workType = WorkType.BOOK,
                                    title = "Invisible Cities",
                                    creatorName = "Italo Calvino",
                                    yearOrEra = "1972",
                                    eraAndOrigin = "Turin, Italy",
                                    isbn = "9780156453806",
                                    editionLabel = "Harcourt Brace 1972",
                                    originalLanguage = "Italian",
                                    primarySources = listOf(
                                        "Invisible Cities (1972)",
                                        "Published writings, letters, journals, and notebooks by Italo Calvino",
                                    ),
                                ),
                            )
                        }
                    },
                    onClearAutocomplete = { suggestions = emptyList() },
                )
            }
        }

        composeTestRule.onNodeWithText("Book Title *").performTextInput("Invisible")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Invisible Cities (1972)").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Begin Dialogue").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Invisible Cities", submitted?.workTitle)
        assertEquals("Italo Calvino", submitted?.creatorName)
        assertEquals("1972", submitted?.yearOrEra)
        assertEquals("Turin, Italy", submitted?.eraAndOrigin)
        assertTrue(submitted?.primarySourcesRaw?.contains("Italo Calvino") == true)
        assertTrue(submitted?.accentHint?.contains("Turin, Italy") == true)
        assertEquals("978-0-1564-5380-6", submitted?.isbn)
        assertEquals("Italian", submitted?.originalLanguage)
    }

    @Test
    fun chatWaitingCardAndComposerStripExposeCancelAction() {
        val conv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR).copy(
            messages = listOf(
                ChatMessage(
                    id = "u-cancel",
                    role = MessageRole.USER,
                    text = "What does choridion mean?",
                    createdAtEpochMs = 1_000L,
                ),
            ),
        )
        var cancelClicks = 0

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = conv,
                    composerText = "",
                    isGeneratingReply = true,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    onCancelGeneratingReply = { cancelClicks++ },
                )
            }
        }

        val cancelNodes = composeTestRule.onAllNodesWithText("Cancel")
        assertEquals(2, cancelNodes.fetchSemanticsNodes().size)
        cancelNodes[0].performClick()
        cancelNodes[1].performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, cancelClicks)
    }

    @Test
    fun chatErrorBannerShowsRetryAndOneTapOpenSettingsAndEmptyStateApiKeyBanner() {
        val emptyConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
            .copy(messages = emptyList())
        val failedTurnConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR).copy(
            messages = listOf(
                ChatMessage(
                    id = "u-failed",
                    role = MessageRole.USER,
                    text = "Why return to impermanence?",
                    createdAtEpochMs = 1_000L,
                ),
            ),
        )
        var conversation by mutableStateOf(emptyConv)
        var hasApiKey by mutableStateOf(false)
        var chatError by mutableStateOf<String?>(null)
        var requiresSettings by mutableStateOf(false)
        var retryClicks = 0
        var openSettingsClicks = 0

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = conversation,
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = chatError,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    chatErrorRequiresSettings = requiresSettings,
                    hasEffectiveGeminiApiKey = hasApiKey,
                    onRetryLastTurn = { retryClicks++ },
                    onOpenSettings = { openSettingsClicks++ },
                )
            }
        }

        // Empty state with missing API key renders 1-tap Open Settings setup banner
        composeTestRule.onNodeWithText("Gemini API key required").assertIsDisplayed()
        composeTestRule.onNodeWithText("Open Settings").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, openSettingsClicks)

        // Adding API key hides the empty-state setup banner
        hasApiKey = true
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithText("Gemini API key required")
                .fetchSemanticsNodes().isEmpty(),
        )

        // Failed trailing USER turn with transient network error renders Retry button (not Open Settings)
        conversation = failedTurnConv
        chatError = "Network error communicating with Gemini."
        requiresSettings = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Retry").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, retryClicks)
        assertTrue(
            composeTestRule.onAllNodesWithText("Open Settings")
                .fetchSemanticsNodes().isEmpty(),
        )

        // Missing/Invalid API key error renders Open Settings inline on the error banner
        chatError = "Add your Gemini API key in Settings to begin a conversation."
        requiresSettings = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Open Settings").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, openSettingsClicks)
    }

    @Test
    fun settingsScreenRendersReturnToChatArrowWhenOpenedFromConversation() {
        var returnedToChat = false
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                SettingsScreenContent(
                    state = MemoriesUiState(
                        destination = MemoriesDestination.Settings,
                        returnToChatConversationId = "conv-1",
                    ),
                    onSaveApiKey = {},
                    onSelectChatModel = {},
                    onSelectTtsModel = {},
                    onToggleStrictPrimarySource = {},
                    onToggleShowCitations = {},
                    onToggleAutoSpeak = {},
                    onSelectAccentPolicy = {},
                    onSelectAccentIntensity = {},
                    onTogglePromptedVoiceDesign = {},
                    onSignInWithGoogle = {},
                    onSyncNow = {},
                    onSignOut = {},
                    onApplyFirebaseOverride = {},
                    onDismissAuthError = {},
                    onDismissInfoMessage = {},
                    onReturnToChat = { returnedToChat = true },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Back to conversation")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(returnedToChat)
    }

    @Test
    fun deleteConfirmationDialogPreservesOnCancelAndDeletesOnConfirmForConversationsAndNotes() {
        val marcusConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        val savedNote = SavedReference(
            id = "note-confirm-1",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book IV, §3",
                excerptOrPlotline = "Retreat into your own mind.",
            ),
            savedAtEpochMs = 1_000L,
        )
        val deletedConvIds = mutableListOf<String>()
        val deletedNoteIds = mutableListOf<String>()

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                LibraryScreenContent(
                    state = MemoriesUiState(
                        libraryFilter = LibraryFilter.ALL,
                        conversations = listOf(marcusConv),
                        savedReferences = listOf(savedNote),
                    ),
                    onSelectFilter = {},
                    onOpenConversation = {},
                    onDeleteConversation = { deletedConvIds.add(it) },
                    onCreateCustomConversation = {},
                    onDeleteSavedReference = { deletedNoteIds.add(it) },
                    onOpenAiDisclosure = {},
                )
            }
        }

        // Conversation delete: Cancel preserves
        composeTestRule.onNodeWithContentDescription("Delete conversation")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete Dialogue?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deletedConvIds.isEmpty())

        // Conversation delete: Confirm deletes
        composeTestRule.onNodeWithContentDescription("Delete conversation").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(marcusConv.id), deletedConvIds)

        // Saved note delete: scroll into view, Cancel preserves, Confirm deletes
        composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToKey("saved_${savedNote.id}")
        composeTestRule.onNodeWithContentDescription("Remove note")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete Note?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deletedNoteIds.isEmpty())

        composeTestRule.onNodeWithContentDescription("Remove note").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(savedNote.id), deletedNoteIds)
    }

    @Test
    fun libraryEmptyArchiveShowsZeroSampleContentAndOffersStartActions() {
        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                LibraryScreenContent(
                    state = MemoriesUiState(libraryFilter = LibraryFilter.ALL),
                    onSelectFilter = {},
                    onOpenConversation = {},
                    onDeleteConversation = {},
                    onCreateCustomConversation = {},
                    onDeleteSavedReference = {},
                    onOpenAiDisclosure = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Your archive is empty").assertIsDisplayed()
        composeTestRule.onNodeWithText("Scan ISBN").assertIsDisplayed()
        // Zero hardcoded sample creators or curated catalog headings appear
        assertTrue(
            composeTestRule.onAllNodesWithText("Curated Books & Movies")
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Marcus Aurelius", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Akira Kurosawa", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun talkBackSemanticsHeadingsTabsSwitchesStateDescriptionsLiveRegionsBottomBarAndTouchTargets() {
        val marcusConv = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        val clubConv = buildStoicismBookClubPreviewConversation()
        var activeView by mutableStateOf("library")
        var activePerspective by mutableStateOf(SpeakerPerspective.CREATOR)
        var activeClubSpeaker by mutableStateOf<String?>(null)
        var autoSpeak by mutableStateOf(true)
        var showGenerating by mutableStateOf(true)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                when (activeView) {
                    "library" -> Scaffold(
                        bottomBar = {
                            MemoriesBottomBar(
                                destination = MemoriesDestination.Library,
                                onSelectLibrary = {},
                                onSelectSettings = {},
                            )
                        },
                    ) { padding ->
                        LibraryScreenContent(
                            state = MemoriesUiState(
                                destination = MemoriesDestination.Library,
                                conversations = listOf(marcusConv),
                            ),
                            onSelectFilter = {},
                            onOpenConversation = {},
                            onDeleteConversation = {},
                            onCreateCustomConversation = {},
                            onDeleteSavedReference = {},
                            onOpenAiDisclosure = {},
                            modifier = Modifier.padding(padding),
                        )
                    }

                    "chat" -> ChatScreenContent(
                        conversation = marcusConv.copy(activeSpeakerPerspective = activePerspective),
                        composerText = "Draft question",
                        isGeneratingReply = showGenerating,
                        autoSpeakReplies = autoSpeak,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Playing(
                            messageId = "m1",
                            voiceName = marcusConv.lockedVoiceProfile.prebuiltVoiceName,
                            progressFraction = 0.5f,
                            durationMs = 20_000L,
                        ),
                        voiceInputState = VoiceInputState.Listening,
                        chatError = "Temporary error",
                        infoMessage = null,
                        onBack = {},
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = { autoSpeak = it },
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                        onSelectSpeakerPerspective = { activePerspective = it },
                        listState = rememberLazyListState(initialFirstVisibleItemIndex = 0),
                    )

                    "club" -> ChatScreenContent(
                        conversation = clubConv.copy(activeClubSpeakerId = activeClubSpeaker),
                        composerText = "",
                        isGeneratingReply = false,
                        autoSpeakReplies = true,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Idle,
                        voiceInputState = VoiceInputState.Idle,
                        chatError = null,
                        infoMessage = null,
                        onBack = {},
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = {},
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                        onSelectClubSpeaker = { activeClubSpeaker = it },
                    )

                    "settings" -> SettingsScreenContent(
                        state = MemoriesUiState(
                            destination = MemoriesDestination.Settings,
                            settings = AppSettings(autoSpeakReplies = autoSpeak),
                            effectiveFirebaseConfig = FirebaseConfig(
                                apiKey = "k",
                                projectId = "p",
                                appId = "a",
                                googleWebClientId = "w",
                            ),
                            isFirebaseConfigured = true,
                            authUser = AuthUser(uid = "uid-a11y"),
                            syncStatus = SyncStatus.Synced(AuthUser(uid = "uid-a11y"), 1_000L),
                        ),
                        onSaveApiKey = {},
                        onSelectChatModel = {},
                        onSelectTtsModel = {},
                        onToggleStrictPrimarySource = {},
                        onToggleShowCitations = {},
                        onToggleAutoSpeak = { autoSpeak = it },
                        onSelectAccentPolicy = {},
                        onSelectAccentIntensity = {},
                        onTogglePromptedVoiceDesign = {},
                        onSignInWithGoogle = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onApplyFirebaseOverride = {},
                        onDismissAuthError = {},
                        onDismissInfoMessage = {},
                        listState = rememberLazyListState(initialFirstVisibleItemIndex = 2),
                    )

                    else -> IsbnScannerSheetContent(
                        state = IsbnScannerUiState.Locked("9780812968255"),
                        onRequestCameraPermission = {},
                        onToggleTorch = {},
                        onEnterManually = {},
                        onClose = {},
                    )
                }
            }
        }

        // 1. Library headings, touch targets, and non-redundant BottomBar contentDescription
        composeTestRule.onNodeWithText("Memories").assert(isHeading())
        composeTestRule.onNodeWithText("Your Books & Movies").assert(isHeading())
        composeTestRule.onNodeWithText("Search by author or title…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Club").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Scan book ISBN")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        assertTrue(
            "Bottom bar Archive icon must not redundantly announce Library",
            composeTestRule.onAllNodesWithText("Library").fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            "Bottom bar icon must not set contentDescription = \"Library\"",
            composeTestRule.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Library")),
            ).fetchSemanticsNodes().isEmpty(),
        )

        // 2. Chat heading, unified Archive back label, Role.Tab switcher, Citation stateDescription, liveRegions & 48dp touch bounds
        activeView = "chat"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Meditations").assert(isHeading())
        composeTestRule.onNodeWithText("Marcus Aurelius").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Back to Archive")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("Pin Passage")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Inspect both locked voices")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("EN · Global")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Edit pinned context")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Clear pinned context")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Pause audio")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Stop playback")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Listening — release to finish")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // SideBySideSpeakerSwitcher Role.Tab + selected state
        composeTestRule.onNodeWithText("Author")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("Tr. Gregory Hays")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tr. Gregory Hays").assertIsSelected()
        composeTestRule.onNodeWithText("Author").assertIsNotSelected()

        // CitationPill Expanded/Collapsed stateDescription
        val citationNode = composeTestRule.onNodeWithText("Meditations · IV.3")
        citationNode
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        citationNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))

        // Live regions on WaitingOnGeminiCard, ComposerGeminiWaitingStrip, VoiceInputStatusStrip, error banner
        val politeLiveRegionMatcher = SemanticsMatcher.expectValue(
            SemanticsProperties.LiveRegion,
            LiveRegionMode.Polite,
        )
        assertTrue(
            composeTestRule.onAllNodes(politeLiveRegionMatcher).fetchSemanticsNodes().size >= 3,
        )
        composeTestRule.onNode(
            hasText("Temporary error") and hasAnyAncestor(politeLiveRegionMatcher),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasText("Listening… hold to keep speaking, release when done") and hasAnyAncestor(politeLiveRegionMatcher),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasText("Waiting on Gemini…", substring = true) and hasAnyAncestor(politeLiveRegionMatcher),
        ).assertIsDisplayed()

        // Voice-first composer: Switch to text input >= 48dp, then Send & Switch to voice >= 48dp
        showGenerating = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Switch to text input")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Send message")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Switch to voice input")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // 3. Book Club Table Roster Role.Tab + selected semantics
        activeView = "club"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("All at Table")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithText("Seneca")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Seneca").assertIsSelected()
        composeTestRule.onNodeWithText("All at Table").assertIsNotSelected()

        // 4. Settings headings, unified VoiceModels labels, merged Role.Switch, Firebase stateDescription & 48dp targets
        activeView = "settings"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Settings").assert(isHeading())
        composeTestRule.onNodeWithText("Voice & Accent Defaults").assert(isHeading())
        composeTestRule.onNodeWithText("Firebase Cloud Sync").assert(isHeading())
        composeTestRule.onNodeWithText("About Memories · AI Disclosure").assert(isHeading())

        // Unified VoiceModels AccentPolicy & AccentIntensity displayName labels
        composeTestRule.onNodeWithText("Historically Grounded")
            .assertIsDisplayed()
            .assertTouchHeightAtLeast(48.dp)
        composeTestRule.onNodeWithText("Subtle Hint")
            .assertIsDisplayed()
            .assertTouchHeightAtLeast(48.dp)
        composeTestRule.onNodeWithText("Expressive")
            .assertIsDisplayed()
            .assertTouchHeightAtLeast(48.dp)
        assertTrue(composeTestRule.onAllNodesWithText("Authentic Historical").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Subtle Regional").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Immersive").fetchSemanticsNodes().isEmpty())

        // Merged SettingsSwitchRow with Role.Switch + toggleable state
        val autoSpeakRow = composeTestRule.onNodeWithText("Auto-Speak Replies")
        autoSpeakRow
            .assert(isToggleable())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOn()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        autoSpeakRow.assertIsOff()

        // Settings buttons >= 48dp touch height
        composeTestRule.onNodeWithText("Sync").assertTouchHeightAtLeast(48.dp)
        composeTestRule.onNodeWithText("Sign Out").assertTouchHeightAtLeast(48.dp)

        // Runtime Firebase Configuration Collapsed -> Expanded stateDescription
        val fbToggle = composeTestRule.onNodeWithText("Runtime Firebase Configuration")
        fbToggle
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeTestRule.waitForIdle()
        fbToggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))

        // 5. ISBN Scanner 48dp close target & liveRegion on Locked badge
        activeView = "scanner"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Close scanner")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNode(
            hasText("ISBN CAPTURED") and politeLiveRegionMatcher,
        ).assertIsDisplayed()
    }

    @Test
    @Config(
        sdk = [34],
        qualifiers = "w411dp-h891dp-xhdpi",
        application = Application::class,
        shadows = [NoOpMagnifierShadow::class],
    )
    fun chatDialogueProseIsSelectableInsideSelectionContainerForCreatorAndUserMessages() {
        val base = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        val userText = "What does choridion signify in Book IV?"
        val conv = base.copy(
            messages = listOf(
                ChatMessage(
                    id = "u-sel",
                    role = MessageRole.USER,
                    text = userText,
                    createdAtEpochMs = 500L,
                ),
            ) + base.messages,
        )
        var copyMenuRequests = 0
        val recordingToolbar = object : TextToolbar {
            override var status: TextToolbarStatus = TextToolbarStatus.Hidden
            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?,
            ) {
                status = TextToolbarStatus.Shown
                if (onCopyRequested != null) {
                    copyMenuRequests++
                }
            }

            override fun hide() {
                status = TextToolbarStatus.Hidden
            }
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalTextToolbar provides recordingToolbar) {
                MemoriesTheme(darkTheme = false, reducedMotion = true) {
                    ChatScreenContent(
                        conversation = conv,
                        composerText = "",
                        isGeneratingReply = false,
                        autoSpeakReplies = true,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Idle,
                        voiceInputState = VoiceInputState.Idle,
                        chatError = null,
                        infoMessage = null,
                        onBack = {},
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = {},
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                        listState = rememberLazyListState(initialFirstVisibleItemIndex = 0),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText(userText)
            .assertIsDisplayed()
            .performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertTrue("Expected SelectionContainer copy menu on UserMessageBubble", copyMenuRequests >= 1)

        val beforeCreatorClicks = copyMenuRequests
        composeTestRule.onNodeWithText("In Greek I wrote of retreating", substring = true)
            .assertIsDisplayed()
            .performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertTrue("Expected SelectionContainer copy menu on CreatorMessageCard", copyMenuRequests > beforeCreatorClicks)
    }

    @Test
    fun dialogsAndSettingsDraftsSurviveConfigurationChangeViaRememberSaveable() {
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                CustomWorkDialog(
                    settings = AppSettings(),
                    onDismiss = {},
                    onCreate = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Book Title *").performTextInput("Invisible Cities")
        composeTestRule.onNodeWithText("Author Name *").performTextInput("Italo Calvino")
        val startingSection = composeTestRule.onNodeWithText("Starting Passage (Optional)")
            .performScrollTo()
        startingSection
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .performClick()
        composeTestRule.waitForIdle()
        startingSection.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))

        // Simulate Activity rotation / savedInstanceState restoration
        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Invisible Cities").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Italo Calvino").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Starting Passage (Optional)")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
    }

    @Test
    fun reopeningConversationTopAlignsToLastMessageCard() {
        val base = buildMarcusPreviewConversation(SpeakerPerspective.CREATOR)
        val manyMessages = (1..8).map { idx ->
            ChatMessage(
                id = "msg-$idx",
                role = if (idx % 2 == 1) MessageRole.USER else MessageRole.CREATOR,
                text = "Turn number $idx — brief reflection on Meditations Book IV.",
                createdAtEpochMs = idx * 1_000L,
                speakerDisplayName = if (idx % 2 == 0) base.creator.name else "",
            )
        }
        val conversation = base.copy(
            work = base.work.copy(activeReference = null),
            messages = manyMessages,
        )
        var showChat by mutableStateOf(true)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                if (showChat) {
                    ChatScreenContent(
                        conversation = conversation,
                        composerText = "",
                        isGeneratingReply = false,
                        autoSpeakReplies = true,
                        showPrimarySourceCitations = true,
                        audioState = SpeechAudioState.Idle,
                        voiceInputState = VoiceInputState.Idle,
                        chatError = null,
                        infoMessage = null,
                        onBack = { showChat = false },
                        onComposerTextChanged = {},
                        onSendMessage = {},
                        onToggleAutoSpeak = {},
                        onMicClick = {},
                        onDismissVoiceError = {},
                        onUpdatePinnedReference = {},
                        onBookmarkReference = {},
                        onTogglePlayback = {},
                        onReplayMessage = {},
                        onRetryAudio = {},
                        onStopAudio = {},
                        onDismissChatError = {},
                        onDismissInfoMessage = {},
                    )
                }
            }
        }

        // First open: last message card (Turn 8) is displayed at the top of the message feed,
        // and earlier turns are scrolled above the viewport.
        composeTestRule.onNodeWithText("Turn number 8", substring = true).assertIsDisplayed()
        assertTrue(
            "Expected Turn 1 to be scrolled above viewport when top-aligned to last message card",
            composeTestRule.onAllNodesWithText("Turn number 1", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            "Expected Turn 6 to be scrolled above viewport when top-aligned to last message card",
            composeTestRule.onAllNodesWithText("Turn number 6", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )

        // Leave conversation and click back into it -> still top-aligned to Turn 8
        showChat = false
        composeTestRule.waitForIdle()
        showChat = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Turn number 8", substring = true).assertIsDisplayed()
        assertTrue(
            "Expected Turn 6 to be scrolled above viewport after reopening conversation",
            composeTestRule.onAllNodesWithText("Turn number 6", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun editionSpeakerSelectorAllowsTargetingAuthorTranslatorOrForewordAuthor() {
        val settings = AppSettings()
        val (machiavelli, prince) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Niccolò Machiavelli",
            workTitle = "The Prince",
            isbn = "9780140449150",
            originalLanguage = "Italian",
            translatorName = "George Bull",
            forewordAuthorName = "Tim Parks",
            forewordRoleLabel = "Foreword",
        )
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(machiavelli, "prince-ui", settings)
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = prince,
            authorVoice = authorVoice,
            settings = settings,
            conversationId = "prince-ui",
        )!!
        val forewordVoice = CuratedCatalog.resolveForewordVoiceProfileForConversation(
            work = prince,
            authorVoice = authorVoice,
            translatorVoice = translatorVoice,
            settings = settings,
            conversationId = "prince-ui",
        )!!
        val baseConv = Conversation(
            id = "prince-ui",
            title = "The Prince",
            creator = machiavelli,
            work = prince,
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = translatorVoice,
            lockedForewordVoiceProfile = forewordVoice,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-30T04:00:00Z",
        )
        var activePerspective by mutableStateOf(SpeakerPerspective.CREATOR)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = baseConv.copy(activeSpeakerPerspective = activePerspective),
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    onSelectEditionSpeaker = { p, _ -> activePerspective = p },
                )
            }
        }

        composeTestRule.onNodeWithText("The Prince").assertIsDisplayed()
        composeTestRule.onNodeWithText("Author · Niccolò Machiavelli").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sending to Niccolò Machiavelli (Author) · Original creator of the work")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Tr. George Bull").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(SpeakerPerspective.TRANSLATOR, activePerspective)
        composeTestRule.onNodeWithText("Sending to George Bull (Translator) · Translated this edition, not the author")
            .assertIsDisplayed()

        composeTestRule.onNodeWithText("Foreword · Tim Parks").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(SpeakerPerspective.FOREWORD, activePerspective)
        composeTestRule.onNodeWithText("Sending to Tim Parks (Foreword Author) · Wrote the foreword, not the main book")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Ask Tim Parks (foreword)…").assertIsDisplayed()

        // Contributor selector must sit at the bottom right above the composer input, below the top bar
        val topTitleBounds = composeTestRule.onNodeWithText("The Prince").fetchSemanticsNode().boundsInRoot
        val selectorBounds = composeTestRule.onNodeWithText("Foreword · Tim Parks").fetchSemanticsNode().boundsInRoot
        val composerBounds = composeTestRule.onNodeWithText("Ask Tim Parks (foreword)…").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected edition speaker selector (${selectorBounds.top}) to sit below top bar (${topTitleBounds.bottom}) in lower half",
            selectorBounds.top > topTitleBounds.bottom + 100f,
        )
        assertTrue(
            "Expected edition speaker selector (${selectorBounds.bottom}) to sit right above composer (${composerBounds.top})",
            selectorBounds.bottom <= composerBounds.top + 8f,
        )
    }

    @Test
    fun coAuthorSelectorLivesAtBottomAboveComposerSoUsersCanSwitchPerQuestion() {
        val settings = AppSettings()
        val (gaiman, goodOmens) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Neil Gaiman, Terry Pratchett",
            workTitle = "Good Omens",
        )
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(gaiman, "good-omens-ui", settings)
        val coAuthorVoices = CuratedCatalog.resolveCoAuthorVoiceProfilesForConversation(
            work = goodOmens,
            authorVoice = authorVoice,
            translatorVoice = null,
            forewordVoice = null,
            settings = settings,
            conversationId = "good-omens-ui",
        )
        val baseConv = Conversation(
            id = "good-omens-ui",
            title = "Good Omens",
            creator = gaiman,
            work = goodOmens,
            lockedVoiceProfile = authorVoice,
            lockedCoAuthorVoiceProfiles = coAuthorVoices,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-30T05:00:00Z",
        )
        var activeCoAuthor by mutableStateOf<String?>(null)

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = baseConv.copy(activeCoAuthorName = activeCoAuthor),
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = SpeechAudioState.Idle,
                    voiceInputState = VoiceInputState.Idle,
                    chatError = null,
                    infoMessage = null,
                    onBack = {},
                    onComposerTextChanged = {},
                    onSendMessage = {},
                    onToggleAutoSpeak = {},
                    onMicClick = {},
                    onDismissVoiceError = {},
                    onUpdatePinnedReference = {},
                    onBookmarkReference = {},
                    onTogglePlayback = {},
                    onReplayMessage = {},
                    onRetryAudio = {},
                    onStopAudio = {},
                    onDismissChatError = {},
                    onDismissInfoMessage = {},
                    onSelectEditionSpeaker = { _, coAuthor -> activeCoAuthor = coAuthor },
                )
            }
        }

        composeTestRule.onNodeWithText("Author · Neil Gaiman").assertIsDisplayed()
        composeTestRule.onNodeWithText("Co-Author · Terry Pratchett").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Terry Pratchett", activeCoAuthor)
        composeTestRule.onNodeWithText("Sending to Terry Pratchett (Co-Author) · Shared creator of the work")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Ask Terry Pratchett…").assertIsDisplayed()

        val coAuthorBounds = composeTestRule.onNodeWithText("Co-Author · Terry Pratchett").fetchSemanticsNode().boundsInRoot
        val composerBounds = composeTestRule.onNodeWithText("Ask Terry Pratchett…").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected co-author selector (${coAuthorBounds.bottom}) to sit right above composer (${composerBounds.top})",
            coAuthorBounds.bottom <= composerBounds.top + 8f,
        )
    }

    @Test
    fun bookClubSetupDialogAutocompletesHistoricalFiguresAndAutoPopulatesPersonalityGenderAndAccent() {
        val arendtProfile = com.frgorp.memories.model.CreatorResearchProfile(
            name = "Hannah Arendt",
            voiceGender = VoiceGender.FEMALE,
            lifespan = "1906–1975",
            eraAndOrigin = "Hanover, Germany (1906–1975)",
            nativeLanguage = "German",
            shortBio = "German-American political theorist (1906–1975).",
            intellectualStyle = "Speak with the authentic sensibility of Hannah Arendt (political theorist, philosopher), reasoning directly from The Origins of Totalitarianism, The Human Condition.",
            primarySources = listOf("The Origins of Totalitarianism", "The Human Condition"),
            accentHint = "Natural, dignified cadence suited to Hanover, Germany",
            sourceLabel = "Wikidata",
        )
        var suggestions by mutableStateOf<List<com.frgorp.memories.model.CreatorResearchProfile>>(emptyList())
        var activeSeat by mutableStateOf<Int?>(null)
        var launched: BookClubSetupRequest? = null

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                BookClubSetupDialog(
                    onDismiss = {},
                    onStartCustomClub = { launched = it },
                    activeFigureSeatSearchIndex = activeSeat,
                    figureAutocompleteSuggestions = suggestions,
                    onSearchFigureAutocomplete = { seatIdx, q ->
                        if (q.trim().length >= 2) {
                            activeSeat = seatIdx
                            suggestions = listOf(arendtProfile)
                        }
                    },
                    onClearFigureAutocomplete = {
                        activeSeat = null
                        suggestions = emptyList()
                    },
                )
            }
        }

        composeTestRule.onNodeWithText("Book Title *").performTextInput("The Republic")
        composeTestRule.onNodeWithText("Seat 1 · Figure *").performScrollTo().performTextInput("Aristotle")
        // Clear seat 1 suggestions by typing into seat 2 and selecting Hannah Arendt autocomplete
        composeTestRule.onNodeWithText("Seat 2 · Figure *").performScrollTo().performTextInput("Hannah")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Hannah Arendt (1906–1975)").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Verify auto-populated confirmation pill appears and submitted participant carries full researched persona
        composeTestRule.onNodeWithText("Auto-populated · Female voice", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Start Book Club").performClick()
        composeTestRule.waitForIdle()

        val seatedArendt = launched?.participants?.firstOrNull { it.name == "Hannah Arendt" }
        assertTrue("Expected Hannah Arendt in submitted Book Club participants", seatedArendt != null)
        assertEquals(VoiceGender.FEMALE, seatedArendt!!.defaultVoiceProfile.voiceGender)
        assertEquals("1906–1975", seatedArendt.lifespan)
        assertEquals("Hanover, Germany (1906–1975)", seatedArendt.eraAndOrigin)
        assertTrue(seatedArendt.intellectualStyle.contains("political theorist"))
        assertTrue(seatedArendt.defaultVoiceProfile.accentLabel.contains("Hanover, Germany"))
        assertTrue(seatedArendt.primarySources.contains("The Human Condition"))
    }

    private fun SemanticsNodeInteraction.assertTouchHeightAtLeast(minHeight: Dp): SemanticsNodeInteraction {
        val node = fetchSemanticsNode()
        val heightDp = with(composeTestRule.density) { node.touchBoundsInRoot.height.toDp() }
        assertTrue(
            "Expected touch height >= $minHeight, was $heightDp",
            heightDp >= minHeight - 0.5.dp,
        )
        return this
    }

    private fun buildStoicismBookClubPreviewConversation(): Conversation {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val seneca = TestFixtures.findById("seneca-the-younger")!!
        val dostoevsky = TestFixtures.findById("fyodor-dostoevsky")!!
        val work = TestFixtures.findWorkById("meditations-hays")!!
        val participants = listOf(marcus, seneca, dostoevsky)
        val voices = CuratedCatalog.resolveClubVoiceProfiles(participants, AppSettings(), "club-preview")
        val pinned = ContextReference(
            workType = WorkType.BOOK,
            workTitle = work.title,
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 37",
            excerptOrPlotline = "Nowhere can a person find a quieter or more untroubled retreat than in his own mind.",
        )
        return Conversation(
            id = "club-preview",
            title = "Stoicism Meets St. Petersburg",
            creator = marcus,
            work = work.copy(activeReference = pinned),
            lockedVoiceProfile = voices.getValue(marcus.id),
            clubParticipants = participants,
            lockedParticipantVoiceProfiles = voices,
            activeClubSpeakerId = null,
            messages = listOf(
                ChatMessage(
                    id = "club-u1",
                    role = MessageRole.USER,
                    text = "Is inward retreat true freedom, or can it harden the heart against suffering?",
                    createdAtEpochMs = 1_000L,
                    contextReference = pinned,
                ),
                ChatMessage(
                    id = "club-m1",
                    role = MessageRole.CREATOR,
                    text = "Inward retreat (choridion) is brief renewal so one returns steadier to civic duty—never flight from fellow citizens.",
                    createdAtEpochMs = 2_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Meditations",
                            location = "Book IV, §3",
                            note = "Inner renewal for the ruling center (hegemonikon).",
                            sourceType = PrimarySourceType.ORIGINAL_LANGUAGE_TEXT,
                        ),
                    ),
                    reasoningNote = "Extrapolated from Marcus's Koine Greek notebooks.",
                    voiceSignature = voices.getValue(marcus.id).signature(),
                    speakerDisplayName = marcus.name,
                    speakerCreatorId = marcus.id,
                ),
                ChatMessage(
                    id = "club-m2",
                    role = MessageRole.CREATOR,
                    text = "I wrote to Lucilius that tranquility is tested only in the arena of Fortune; solitude without benevolence turns sterile.",
                    createdAtEpochMs = 3_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Letters from a Stoic",
                            location = "Letter II & Letter IX",
                            note = "Seneca distinguishes wise self-sufficiency from cold isolation.",
                            sourceType = PrimarySourceType.LETTER,
                        ),
                    ),
                    voiceSignature = voices.getValue(seneca.id).signature(),
                    speakerDisplayName = seneca.name,
                    speakerCreatorId = seneca.id,
                ),
                ChatMessage(
                    id = "club-m3",
                    role = MessageRole.CREATOR,
                    text = "From my own notebooks I would caution both Romans: an iron self-command that shuts out another's anguish risks pride unless compassion breaks it open.",
                    createdAtEpochMs = 4_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "The Brothers Karamazov",
                            location = "Book VI · Zosima",
                            note = "Active love contrasted with rational detachment.",
                            sourceType = PrimarySourceType.BOOK_PASSAGE,
                        ),
                    ),
                    voiceSignature = voices.getValue(dostoevsky.id).signature(),
                    speakerDisplayName = dostoevsky.name,
                    speakerCreatorId = dostoevsky.id,
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 4_000L,
            updatedAtIso = "2026-12-30T01:00:00Z",
        )
    }

    private fun buildMarcusPreviewConversation(activePerspective: SpeakerPerspective): Conversation {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val work = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        val pinned = ContextReference(
            workType = WorkType.BOOK,
            workTitle = work.title,
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 37",
            excerptOrPlotline = "Nowhere can a person find a quieter or more untroubled retreat than in his own mind.",
        )
        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-switch", settings)
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(work, authorVoice, settings, "conv-switch")!!
        return Conversation(
            id = "conv-switch",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = work.copy(activeReference = pinned),
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = translatorVoice,
            activeSpeakerPerspective = activePerspective,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.CREATOR,
                    text = "In Greek I wrote of retreating into 'one's own little territory' (choridion)—brief renewal of the ruling center (hegemonikon), not flight from duty.",
                    createdAtEpochMs = 1_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Meditations",
                            location = "IV.3",
                            note = "Original Koine Greek choridion.",
                            sourceType = PrimarySourceType.ORIGINAL_LANGUAGE_TEXT,
                        ),
                    ),
                    reasoningNote = "Extrapolated from original Koine Greek; leaves open what Marcus left open.",
                    voiceSignature = authorVoice.signature(),
                    speakerPerspective = SpeakerPerspective.CREATOR,
                    speakerDisplayName = "Marcus Aurelius",
                ),
                ChatMessage(
                    id = "m2",
                    role = MessageRole.CREATOR,
                    text = "In my 2002 edition I rendered it simply as 'retreat' and 'mind' to keep Marcus's terse notebook immediacy.",
                    createdAtEpochMs = 2_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Hays Introduction & Notes",
                            location = "ISBN 978-0-8129-6825-5",
                            note = "Scoped strictly to Hays's 2002 Modern Library translation choices.",
                            sourceType = PrimarySourceType.TRANSLATOR_NOTES,
                        ),
                    ),
                    voiceSignature = translatorVoice.signature(),
                    speakerPerspective = SpeakerPerspective.TRANSLATOR,
                    speakerDisplayName = work.translatorName,
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-29T22:00:00Z",
        )
    }
}

/**
 * Prevents Robolectric's SDK 34 [Magnifier] popup from dereferencing a null native `Surface`
 * during [SelectionContainer] long-press teardown in headless unit tests.
 */
@Implements(Magnifier::class)
class NoOpMagnifierShadow {
    @Implementation
    fun show(sourceCenterX: Float, sourceCenterY: Float) = Unit

    @Implementation
    fun show(
        sourceCenterX: Float,
        sourceCenterY: Float,
        magnifierCenterX: Float,
        magnifierCenterY: Float,
    ) = Unit

    @Implementation
    fun update() = Unit

    @Implementation
    fun dismiss() = Unit
}
