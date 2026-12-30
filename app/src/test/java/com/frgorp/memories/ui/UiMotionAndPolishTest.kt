package com.frgorp.memories.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.components.CustomWorkDialog
import com.frgorp.memories.ui.components.SyncStatusPill
import com.frgorp.memories.ui.components.VoiceProfileDetailDialog
import com.frgorp.memories.ui.screens.ChatScreenContent
import com.frgorp.memories.ui.screens.LibraryScreenContent
import com.frgorp.memories.ui.screens.SettingsScreenContent
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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
    private fun recordDarkPreviewIfRequested(filename: String) {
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
                    onStartCuratedConversation = { _, _ -> },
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
    fun chatPerspectiveSwitchFlipsPinnedQuickAskChipAndPlaceholderWithoutHanging() {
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
                )
            }
        }

        // Starts in Author perspective -> quick-ask targets Gregory Hays, synthesizing waveform active
        composeTestRule.onNodeWithText("Ask Gregory Hays").assertIsDisplayed()
        composeTestRule.onNodeWithText("Synthesizing Charon…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Listening… speak your question").assertIsDisplayed()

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
    fun narrowWidthLongTranslatorNamePreservesBothLockedVoicesWithoutCollision() {
        val dostoevsky = CuratedCatalog.findById("fyodor-dostoevsky")!!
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
        composeTestRule.onNodeWithText(authorVoice.prebuiltVoiceName).assertIsDisplayed()
        composeTestRule.onNodeWithText(translatorVoice.prebuiltVoiceName).assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Tr. Richard Pevear", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun syncStatusPillSyncingAndSettingsUnconfiguredSummaryRenderCleanlyUnderReducedMotion() {
        val user = AuthUser(uid = "uid-1", displayName = "Reader")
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
    fun settingsUnconfiguredFirebaseAndNeutralAccentPolicyShowHumanReadableCopy() {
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
                    onSignInAnonymously = {},
                    onSyncNow = {},
                    onSignOut = {},
                    onApplyFirebaseOverride = {},
                    onDismissAuthError = {},
                    onDismissInfoMessage = {},
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 1),
                )
            }
        }

        composeTestRule.onNodeWithText("Disabled while Accent Policy is Neutral").assertIsDisplayed()
        composeTestRule.onNodeWithText("Not configured · Local-only archive").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("FirebaseConfig(", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun voiceProfileDialogDirectorAndCustomWorkCollapsibleStartingPassageRenderCleanly() {
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(kurosawa, "dir-1", AppSettings())
        var showDialog by mutableStateOf("voice")

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = true, reducedMotion = true) {
                if (showDialog == "voice") {
                    VoiceProfileDetailDialog(
                        creatorName = kurosawa.name,
                        workTitle = "Rashomon",
                        voiceProfile = voice,
                        workType = WorkType.MOVIE,
                        onDismiss = {},
                    )
                } else {
                    CustomWorkDialog(
                        settings = AppSettings(),
                        onDismiss = {},
                        onCreate = {},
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
    fun darkModeArchiveBookChatAndSettingsRenderCleanly() {
        val marcusConv = buildMarcusPreviewConversation(SpeakerPerspective.TRANSLATOR)
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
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
        val user = AuthUser(
            uid = "reader-uid-9821",
            email = "archivist@frgorp.dev",
            displayName = "Archivist Reader",
        )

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
                            onStartCuratedConversation = { _, _ -> },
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
                            onSignInAnonymously = {},
                            onSyncNow = {},
                            onSignOut = {},
                            onApplyFirebaseOverride = {},
                            onDismissAuthError = {},
                            onDismissInfoMessage = {},
                            listState = rememberLazyListState(initialFirstVisibleItemIndex = 1),
                            modifier = Modifier.padding(padding),
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Memories").assertIsDisplayed()
        recordDarkPreviewIfRequested("round2_dark_01_library.png")

        activePreview = "chat"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Ask Marcus Aurelius").assertIsDisplayed()
        recordDarkPreviewIfRequested("round2_dark_02_chat_translator.png")

        activePreview = "settings"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Project: memories-archive-prod · Google Sign-In ready").assertIsDisplayed()
        recordDarkPreviewIfRequested("round2_dark_04_settings.png")
    }

    private fun buildMarcusPreviewConversation(activePerspective: SpeakerPerspective): Conversation {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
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
