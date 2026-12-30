package com.frgorp.memories.ui

import android.app.Application
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.screens.ChatScreenContent
import com.frgorp.memories.ui.screens.LibraryScreenContent
import com.frgorp.memories.ui.screens.SettingsScreenContent
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Headless Compose UI verification & README screenshot generator using Robolectric 4.14.1
 * native Skia rendering and Roborazzi 1.50.0.
 *
 * Always validates screen composition and key UI elements in standard `:app:testDebugUnitTest`
 * runs; writes PNG screenshots into `../docs/screenshots/` when `-Dmemories.recordScreenshots=true`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [34],
    qualifiers = "w411dp-h891dp-xhdpi",
    application = Application::class,
)
class ReadmeScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val shouldRecordScreenshots: Boolean
        get() = System.getProperty("memories.recordScreenshots") == "true"

    @Test
    fun capture01LibraryBooksAndMovies() {
        val marcusConv = buildMarcusAureliusConversation()
        val clubConv = buildStoicismBookClubConversation()
        val kurosawaConv = buildAkiraKurosawaConversation()
        val uiState = MemoriesUiState(
            destination = MemoriesDestination.Library,
            libraryFilter = LibraryFilter.ALL,
            conversations = listOf(clubConv, marcusConv, kurosawaConv),
            settings = defaultPreviewSettings(),
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                Scaffold(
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
                        state = uiState,
                        onSelectFilter = {},
                        onOpenConversation = {},
                        onDeleteConversation = {},
                        onCreateCustomConversation = {},
                        onDeleteSavedReference = {},
                        onOpenAiDisclosure = {},
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Memories").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Scan book ISBN").assertIsDisplayed()
        composeTestRule.onNodeWithText("Search by author or title…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Book Club").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("AI Primary-Source Extrapolation")
                .fetchSemanticsNodes().isEmpty(),
        )
        composeTestRule.onNodeWithText("Your Books & Movies").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Marcus Aurelius", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Akira Kurosawa", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText(IsbnUtils.formatIsbnDisplay("9780812968255"), substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Curated Books & Movies")
                .fetchSemanticsNodes().isEmpty(),
        )

        recordIfRequested("../docs/screenshots/01_library_books_movies.png")
    }

    @Test
    fun capture02ChatBookAuthor() {
        val conversation = buildMarcusAureliusConversation()
        val speakingState = SpeechAudioState.Playing(
            messageId = "marcus-m2",
            voiceName = conversation.lockedVoiceProfile.prebuiltVoiceName,
            progressFraction = 0.42f,
            durationMs = 28_000L,
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = conversation,
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = speakingState,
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
                    settings = defaultPreviewSettings(),
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 0),
                )
            }
        }

        composeTestRule.onNodeWithText("Marcus Aurelius").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Meditations")
                .fetchSemanticsNodes().isNotEmpty(),
        )
        composeTestRule.onNodeWithText("Author").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tr. Gregory Hays", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("EN · Global").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText(IsbnUtils.formatIsbnDisplay("9780812968255"), substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        composeTestRule.onNodeWithText("PINNED PASSAGE", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Note").assertIsDisplayed()
        composeTestRule.onNodeWithText("Speaking · Charon (locked)", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Gregory Hays · Translator", substring = true).assertIsDisplayed()

        recordIfRequested("../docs/screenshots/02_chat_book_author.png")
    }

    @Test
    fun capture03ChatMovieDirector() {
        val conversation = buildAkiraKurosawaConversation()
        val pausedState = SpeechAudioState.Paused(
            messageId = "kurosawa-m2",
            voiceName = conversation.lockedVoiceProfile.prebuiltVoiceName,
            progressFraction = 0.65f,
            durationMs = 34_000L,
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = conversation,
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = pausedState,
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
                    settings = defaultPreviewSettings(),
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 0),
                )
            }
        }

        composeTestRule.onNodeWithText("Akira Kurosawa").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Rashomon")
                .fetchSemanticsNodes().isNotEmpty(),
        )
        composeTestRule.onNodeWithText("Locked Voice · Sadaltager", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("EN · Global").assertIsDisplayed()
        composeTestRule.onNodeWithText("PINNED SCENE", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Note").assertIsDisplayed()
        composeTestRule.onNodeWithText("Something Like an Autobiography", substring = true).assertIsDisplayed()

        recordIfRequested("../docs/screenshots/03_chat_movie_director.png")
    }

    @Test
    fun capture04SettingsVoiceFirebaseAndAiDisclosure() {
        val user = AuthUser(uid = "reader-uid-9821")
        val uiState = MemoriesUiState(
            destination = MemoriesDestination.Settings,
            settings = defaultPreviewSettings(),
            effectiveFirebaseConfig = FirebaseConfig(
                apiKey = "configured-key",
                projectId = "memories-archive-prod",
                appId = "1:000000:android:demo",
                googleWebClientId = "demo-web-client.apps.googleusercontent.com",
            ),
            isFirebaseConfigured = true,
            authUser = user,
            syncStatus = SyncStatus.Synced(user, 1_767_048_000_000L),
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                // Start cleanly at the Voice & Accent Defaults card (index 2 under pinned Settings header,
                // right below Response Language) so Voice/Accent, Firebase Cloud Sync, and About Memories · AI Disclosure all fit cleanly.
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = 2)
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
                        state = uiState,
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
                        listState = listState,
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Voice & Accent Defaults").assertIsDisplayed()
        composeTestRule.onNodeWithText("Firebase Cloud Sync").assertIsDisplayed()
        composeTestRule.onNodeWithText("Signed in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Zero PII · UID namespace only").assertIsDisplayed()
        composeTestRule.onNodeWithText("Project: memories-archive-prod · Google Sign-In ready").assertIsDisplayed()
        composeTestRule.onNodeWithText("About Memories · AI Disclosure").assertIsDisplayed()

        recordIfRequested("../docs/screenshots/04_settings_voice_firebase.png")
    }

    @Test
    fun capture05BookClubRoundtable() {
        val conversation = buildStoicismBookClubConversation()
        val speakingState = SpeechAudioState.Playing(
            messageId = "club-m1",
            voiceName = conversation.voiceProfileForParticipant("marcus-aurelius").prebuiltVoiceName,
            progressFraction = 0.44f,
            durationMs = 24_000L,
        )
        val queueState = AudioQueueUiState(
            activeConversationId = conversation.id,
            totalCount = 3,
            currentIndex = 0,
            currentMessageId = "club-m1",
            currentSpeakerName = "Marcus Aurelius",
            nextSpeakerName = "Seneca the Younger",
            isQueueActive = true,
        )

        composeTestRule.setContent {
            MemoriesTheme(darkTheme = false, reducedMotion = true) {
                ChatScreenContent(
                    conversation = conversation,
                    composerText = "",
                    isGeneratingReply = false,
                    autoSpeakReplies = true,
                    showPrimarySourceCitations = true,
                    audioState = speakingState,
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
                    settings = defaultPreviewSettings(),
                    audioQueueState = queueState,
                    listState = rememberLazyListState(initialFirstVisibleItemIndex = 0),
                )
            }
        }

        composeTestRule.onNodeWithText("Stoicism Meets St. Petersburg").assertIsDisplayed()
        composeTestRule.onNodeWithText("All at Table").assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcus").assertIsDisplayed()
        composeTestRule.onNodeWithText("Charon").assertIsDisplayed()
        composeTestRule.onNodeWithText("Seneca").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rasalgethi").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dostoevsky").assertIsDisplayed()
        composeTestRule.onNodeWithText("Algenib").assertIsDisplayed()
        composeTestRule.onNodeWithText("Marcus Aurelius · Author").assertIsDisplayed()
        composeTestRule.onNodeWithText("Seneca the Younger · Author").assertIsDisplayed()
        composeTestRule.onNodeWithText("Table Audio 1/3 · Marcus Aurelius").assertIsDisplayed()

        recordIfRequested("../docs/screenshots/05_book_club_roundtable.png")
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun recordIfRequested(filePath: String) {
        if (!shouldRecordScreenshots) return
        composeTestRule.onRoot().captureRoboImage(
            filePath = filePath,
            roborazziOptions = RoborazziOptions(
                taskType = RoborazziTaskType.Record,
            ),
        )
    }

    private fun defaultPreviewSettings(): AppSettings = AppSettings(
        geminiApiKey = "AIza-local-preview-only",
        chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
        ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
        autoSpeakReplies = true,
        accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
        accentIntensity = AccentIntensity.MODERATE,
        usePromptedVoiceDesign = false,
        showPrimarySourceCitations = true,
        strictPrimarySourceMode = true,
    )

    private fun buildMarcusAureliusConversation(): Conversation {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val work = marcus.defaultWorks.first { it.translatorName.contains("Hays") }
        val pinnedPassage = ContextReference(
            workType = WorkType.BOOK,
            workTitle = "Meditations",
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 37",
            excerptOrPlotline = "Nowhere can a person find a quieter or more untroubled retreat than in his own mind.",
        )
        val previewSettings = defaultPreviewSettings()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = marcus,
            conversationId = "preview-marcus",
            settings = previewSettings,
        )
        val lockedTranslatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = work,
            authorVoice = lockedVoice,
            settings = previewSettings,
            conversationId = "preview-marcus",
        )!!
        return Conversation(
            id = "preview-marcus",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = work.copy(activeReference = pinnedPassage),
            lockedVoiceProfile = lockedVoice,
            lockedTranslatorVoiceProfile = lockedTranslatorVoice,
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
            messages = listOf(
                ChatMessage(
                    id = "marcus-m2",
                    role = MessageRole.CREATOR,
                    text = "In Greek I wrote of retreating into 'one's own little territory' (choridion)—brief renewal of the ruling center (hegemonikon), not flight from duty. Where I leave the metaphor brief, it remains yours to apply.",
                    createdAtEpochMs = 1_767_040_010_000L,
                    contextReference = pinnedPassage,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Meditations",
                            location = "Book IV, §3 · Koine Greek",
                            note = "Inner retreat as renewal of the ruling center rather than physical escape.",
                            sourceType = PrimarySourceType.ORIGINAL_LANGUAGE_TEXT,
                        ),
                    ),
                    reasoningNote = "Extrapolated from original Koine Greek; leaves open what Marcus left open.",
                    voiceSignature = lockedVoice.signature(),
                    speakerPerspective = SpeakerPerspective.CREATOR,
                    speakerDisplayName = "Marcus Aurelius",
                ),
                ChatMessage(
                    id = "marcus-m3-translator",
                    role = MessageRole.CREATOR,
                    text = "In my 2002 edition I rendered it simply as 'retreat' and 'mind' to keep Marcus's terse notebook immediacy, while literal editions keep the Greek estate nuance of choridion—leaving the image open to you.",
                    createdAtEpochMs = 1_767_040_025_000L,
                    contextReference = pinnedPassage,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Hays Introduction & Notes",
                            location = "ISBN 978-0-8129-6825-5",
                            note = "Scoped strictly to Hays's 2002 Modern Library translation choices.",
                            sourceType = PrimarySourceType.TRANSLATOR_NOTES,
                        ),
                    ),
                    voiceSignature = lockedTranslatorVoice.signature(),
                    speakerPerspective = SpeakerPerspective.TRANSLATOR,
                    speakerDisplayName = work.translatorName,
                ),
            ),
            createdAtEpochMs = 1_767_040_000_000L,
            updatedAtEpochMs = 1_767_040_025_000L,
            updatedAtIso = "2026-12-29T22:00:25Z",
        )
    }

    private fun buildAkiraKurosawaConversation(): Conversation {
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val work = kurosawa.defaultWorks.first()
        val pinnedScene = ContextReference(
            workType = WorkType.MOVIE,
            workTitle = "Rashomon",
            sectionOrScene = "Grove Testimony",
            pageOrTimestamp = "01:12:40",
            excerptOrPlotline = "Why do the bandit, wife, medium, and even the woodcutter all contradict each other—who actually tells the truth?",
        )
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = kurosawa,
            conversationId = "preview-kurosawa",
            settings = defaultPreviewSettings(),
        )
        return Conversation(
            id = "preview-kurosawa",
            title = "Akira Kurosawa — Rashomon",
            creator = kurosawa,
            work = work.copy(activeReference = pinnedScene),
            lockedVoiceProfile = lockedVoice,
            messages = listOf(
                ChatMessage(
                    id = "kurosawa-m1",
                    role = MessageRole.USER,
                    text = "I was trying to piece together which witness was telling the factual truth in the grove. Did you hide a single solution in the edits?",
                    createdAtEpochMs = 1_767_041_000_000L,
                    contextReference = pinnedScene,
                ),
                ChatMessage(
                    id = "kurosawa-m2",
                    role = MessageRole.CREATOR,
                    text = "When my own assistant directors asked me that very question during filming, I told them Rashomon is not a detective puzzle with one clean answer tucked behind the trees. Each person—even the dead man through the medium, and the woodcutter who hid the stolen dagger—reshapes the event to protect their ego. That is why we aimed the camera directly into the dappled sunlight of the cedar grove: light and shadow constantly shift, just like human self-deception.",
                    createdAtEpochMs = 1_767_041_015_000L,
                    contextReference = pinnedScene,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Something Like an Autobiography",
                            location = "Rashomon (1950)",
                            note = "Kurosawa recounts explaining to his assistants that human beings cannot be honest with themselves about themselves.",
                            sourceType = PrimarySourceType.DIRECTOR_ESSAY_OR_BOOK,
                        ),
                        SourceCitation(
                            workTitle = "Rashomon",
                            location = "Grove sequence · Miyagawa cinematography",
                            note = "Direct sunlight through leaves and shifting tracking shots mirror unstable perspective.",
                            sourceType = PrimarySourceType.FILM_SCENE,
                        ),
                    ),
                    reasoningNote = "Honors Kurosawa's documented intention of irreducible human ambiguity from his autobiography and film—no forum theories.",
                    voiceSignature = lockedVoice.signature(),
                ),
            ),
            createdAtEpochMs = 1_767_041_000_000L,
            updatedAtEpochMs = 1_767_041_015_000L,
            updatedAtIso = "2026-12-29T22:16:55Z",
        )
    }

    private fun buildStoicismBookClubConversation(): Conversation {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val seneca = TestFixtures.findById("seneca-the-younger")!!
        val dostoevsky = TestFixtures.findById("fyodor-dostoevsky")!!
        val work = TestFixtures.findWorkById("meditations-hays")!!
        val participants = listOf(marcus, seneca, dostoevsky)
        val previewSettings = defaultPreviewSettings()
        val lockedVoices = CuratedCatalog.resolveClubVoiceProfiles(
            participants = participants,
            settings = previewSettings,
            conversationId = "preview-club-stoicism",
        )
        val pinnedPassage = ContextReference(
            workType = WorkType.BOOK,
            workTitle = "Meditations",
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 37",
            excerptOrPlotline = "Nowhere can a person find a quieter or more untroubled retreat than in his own mind.",
        )
        return Conversation(
            id = "preview-club-stoicism",
            title = "Stoicism Meets St. Petersburg",
            creator = marcus,
            work = work.copy(activeReference = pinnedPassage),
            lockedVoiceProfile = lockedVoices.getValue(marcus.id),
            clubParticipants = participants,
            lockedParticipantVoiceProfiles = lockedVoices,
            activeClubSpeakerId = null,
            messages = listOf(
                ChatMessage(
                    id = "club-m1",
                    role = MessageRole.CREATOR,
                    text = "I meant brief renewal of the ruling center (hegemonikon), not flight from duty—you return to civic care steadier than before.",
                    createdAtEpochMs = 1_767_042_010_000L,
                    contextReference = pinnedPassage,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Meditations",
                            location = "Book IV, §3 · Koine Greek",
                            note = "Inner retreat as civic renewal rather than withdrawal.",
                            sourceType = PrimarySourceType.ORIGINAL_LANGUAGE_TEXT,
                        ),
                    ),
                    reasoningNote = "Extrapolated from Marcus's notebooks; leaves open how each reader balances solitude and duty.",
                    voiceSignature = lockedVoices.getValue(marcus.id).signature(),
                    speakerDisplayName = marcus.name,
                    speakerCreatorId = marcus.id,
                ),
                ChatMessage(
                    id = "club-m2",
                    role = MessageRole.CREATOR,
                    text = "Marcus speaks truly, yet in my letters to Lucilius I warned that solitude only heals when we bring a calmer, kinder spirit back to others.",
                    createdAtEpochMs = 1_767_042_020_000L,
                    contextReference = pinnedPassage,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Letters from a Stoic",
                            location = "Letter VII & Letter IX",
                            note = "Seneca balances inward retreat with fellowship.",
                            sourceType = PrimarySourceType.LETTER,
                        ),
                    ),
                    voiceSignature = lockedVoices.getValue(seneca.id).signature(),
                    speakerDisplayName = seneca.name,
                    speakerCreatorId = seneca.id,
                ),
                ChatMessage(
                    id = "club-m3",
                    role = MessageRole.CREATOR,
                    text = "Reading both Romans from my own St. Petersburg notebooks, I wonder whether pure self-command can ever warm a wounded soul without active compassion.",
                    createdAtEpochMs = 1_767_042_030_000L,
                    contextReference = pinnedPassage,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "The Brothers Karamazov",
                            location = "Book VI · Elder Zosima",
                            note = "Active compassion contrasted with stoic detachment.",
                            sourceType = PrimarySourceType.BOOK_PASSAGE,
                        ),
                    ),
                    voiceSignature = lockedVoices.getValue(dostoevsky.id).signature(),
                    speakerDisplayName = dostoevsky.name,
                    speakerCreatorId = dostoevsky.id,
                ),
            ),
            createdAtEpochMs = 1_767_042_000_000L,
            updatedAtEpochMs = 1_767_042_030_000L,
            updatedAtIso = "2026-12-30T01:05:30Z",
        )
    }
}
