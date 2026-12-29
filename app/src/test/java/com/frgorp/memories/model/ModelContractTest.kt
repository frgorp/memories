package com.frgorp.memories.model

import com.frgorp.memories.di.InMemoryConversationRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelContractTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun voiceCatalogContainsAllThirtyVerifiedVoices() {
        assertEquals(16, GeminiVoiceCatalog.maleVoices.size)
        assertEquals(14, GeminiVoiceCatalog.femaleVoices.size)
        assertEquals(30, GeminiVoiceCatalog.allVoices.size)
        assertEquals(30, GeminiVoiceCatalog.allVoices.map { it.name }.toSet().size)
    }

    @Test
    fun curatedCatalogCoversBooksAndMoviesWithValidVerifiedVoices() {
        assertTrue(CuratedCatalog.authors.any { it.id == "marcus-aurelius" })
        assertTrue(CuratedCatalog.directors.any { it.id == "akira-kurosawa" })
        assertTrue(CuratedCatalog.directors.any { it.id == "andrei-tarkovsky" })
        assertTrue(CuratedCatalog.directors.any { it.id == "alfred-hitchcock" })
        assertTrue(CuratedCatalog.directors.any { it.id == "christopher-nolan" })
        assertTrue(CuratedCatalog.directors.any { it.id == "ingmar-bergman" })

        for (creator in CuratedCatalog.allCreators) {
            assertTrue(
                "Voice ${creator.defaultVoiceProfile.prebuiltVoiceName} for ${creator.name} must be in GeminiVoiceCatalog",
                GeminiVoiceCatalog.isValidPrebuiltVoice(creator.defaultVoiceProfile.prebuiltVoiceName),
            )
            assertTrue(
                "Primary sources must be non-empty for ${creator.name}",
                creator.primarySources.isNotEmpty(),
            )
            assertTrue(
                "Default works must be non-empty for ${creator.name}",
                creator.defaultWorks.isNotEmpty(),
            )
            assertTrue(
                "Default works must match creator workType for ${creator.name}",
                creator.defaultWorks.all { it.workType == creator.workType },
            )
            assertTrue(
                "Seed must be positive 31-bit integer for ${creator.name}",
                creator.defaultVoiceProfile.voiceSeed > 0,
            )
        }
    }

    @Test
    fun deterministicSeedIsStableAndPositive() {
        val seedA1 = VoiceProfile.deterministicSeedFrom("marcus-aurelius:conv-1")
        val seedA2 = VoiceProfile.deterministicSeedFrom("marcus-aurelius:conv-1")
        val seedB = VoiceProfile.deterministicSeedFrom("marcus-aurelius:conv-2")

        assertEquals(seedA1, seedA2)
        assertTrue(seedA1 > 0)
        assertTrue(seedB > 0)
        assertNotEquals(seedA1, seedB)
    }

    @Test
    fun syncableSettingsNeverContainGeminiApiKeyOrFirebaseOverride() {
        val local = AppSettings(
            geminiApiKey = "AIza-LOCAL-SECRET-NEVER-SYNC",
            chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
            ttsModel = GeminiModels.STUDIO_TTS_MODEL,
            accentPolicy = AccentPolicy.SUBTLE_HINT,
            accentIntensity = AccentIntensity.SUBTLE,
            firebaseConfigOverride = FirebaseConfig(
                apiKey = "firebase-key",
                projectId = "memories-test",
                appId = "1:123:android:abc",
            ),
        )

        val syncable = local.toSyncableSettings()
        val encoded = json.encodeToString(syncable)

        assertFalse("Gemini API key must never appear in syncable JSON", encoded.contains("AIza-LOCAL-SECRET"))
        assertFalse("Firebase override must never appear in syncable JSON", encoded.contains("firebase-key"))

        val mergedBack = local.applySyncableSettings(
            syncable.copy(accentPolicy = AccentPolicy.NEUTRAL),
        )
        assertEquals("AIza-LOCAL-SECRET-NEVER-SYNC", mergedBack.geminiApiKey)
        assertEquals("memories-test", mergedBack.firebaseConfigOverride?.projectId)
        assertEquals(AccentPolicy.NEUTRAL, mergedBack.accentPolicy)
    }

    @Test
    fun conversationCloudSanitizationStripsAndRestoresLocalAudioPaths() {
        val director = CuratedCatalog.findById("andrei-tarkovsky")!!
        val film = director.defaultWorks.first()
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = director,
            conversationId = "conv-stalker-1",
            settings = AppSettings(),
        )
        val localConv = Conversation(
            id = "conv-stalker-1",
            title = "Andrei Tarkovsky — Stalker",
            creator = director,
            work = film.copy(
                activeReference = ContextReference(
                    workType = WorkType.MOVIE,
                    workTitle = "Stalker",
                    sectionOrScene = "Threshold of the Room",
                    pageOrTimestamp = "02:01:15",
                    excerptOrPlotline = "Why does the Writer refuse to enter after coming all this way?",
                ),
            ),
            lockedVoiceProfile = voice,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.CREATOR,
                    text = "To cross that threshold is to face what you truly want, not what you pretend to seek.",
                    createdAtEpochMs = 1_700_000_000_000L,
                    localAudioPath = "/data/user/0/com.frgorp.memories/cache/m1.wav",
                    voiceSignature = voice.signature(),
                ),
            ),
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L,
            updatedAtIso = "2026-12-29T23:00:00Z",
        )

        val sanitized = localConv.sanitizedForCloud()
        assertNull(sanitized.messages.single().localAudioPath)

        val encoded = json.encodeToString(sanitized)
        val decoded = json.decodeFromString<Conversation>(encoded)
        assertEquals(WorkType.MOVIE, decoded.work.workType)
        assertEquals(voice.prebuiltVoiceName, decoded.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(voice.voiceSeed, decoded.lockedVoiceProfile.voiceSeed)

        val restored = decoded.restoreLocalAudioPathsFrom(localConv)
        assertEquals("/data/user/0/com.frgorp.memories/cache/m1.wav", restored.messages.single().localAudioPath)
    }

    @Test
    fun resolveVoiceProfileRespectsNeutralAccentPolicy() {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val neutralProfile = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = marcus,
            conversationId = "conv-neutral",
            settings = AppSettings(accentPolicy = AccentPolicy.NEUTRAL),
        )
        assertEquals("Charon", neutralProfile.prebuiltVoiceName)
        assertEquals(AccentPolicy.NEUTRAL, neutralProfile.accentPolicy)
        assertTrue(neutralProfile.accentDirective.contains("neutral", ignoreCase = true))
    }

    @Test
    fun customMovieDirectorCreationWorksCleanly() {
        val (director, film) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.MOVIE,
            creatorName = "David Lynch",
            workTitle = "Mulholland Drive",
            eraAndOrigin = "United States (Montana / Los Angeles)",
            yearOrEra = "2001",
            mediumSpecificNotes = "147 min · 35mm",
        )
        assertEquals(WorkType.MOVIE, director.workType)
        assertEquals(WorkType.MOVIE, film.workType)
        assertEquals("Director", director.roleLabel)
        assertTrue(GeminiVoiceCatalog.isValidPrebuiltVoice(director.defaultVoiceProfile.prebuiltVoiceName))
        assertTrue(director.primarySources.isNotEmpty())
    }

    @Test
    fun customCreatorPreferredVoiceAlignsGender() {
        val (creator, _) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Virginia Woolf",
            workTitle = "Mrs Dalloway",
            voiceGender = VoiceGender.MALE, // Intentionally mismatched with preferred female voice
            preferredVoiceName = "Gacrux",
        )
        assertEquals("Gacrux", creator.defaultVoiceProfile.prebuiltVoiceName)
        assertEquals(VoiceGender.FEMALE, creator.defaultVoiceProfile.voiceGender)
    }

    @Test
    fun voiceSignatureCapturesFullLockedVoiceAndAccentDirective() {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val authentic = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = marcus,
            conversationId = "conv-sig",
            settings = AppSettings(
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            ),
        )
        val neutral = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = marcus,
            conversationId = "conv-sig",
            settings = AppSettings(accentPolicy = AccentPolicy.NEUTRAL),
        )

        val sigAuthentic = authentic.signature()
        assertTrue(sigAuthentic.contains("accent=HISTORICAL_AUTHENTIC:MODERATE"))
        assertTrue(sigAuthentic.contains("dir=${VoiceProfile.deterministicSeedFrom(authentic.accentDirective)}"))
        assertNotEquals(sigAuthentic, neutral.signature())
    }

    @Test
    fun conversationRepositorySupportsVoiceSignatureClearableDesignAndReferenceCloudUpsert() = runTest {
        val repo = InMemoryConversationRepository()
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()
        val locked = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = kurosawa,
            conversationId = "conv-kurosawa",
            settings = AppSettings(),
        )

        repo.createConversation(
            creator = kurosawa,
            work = rashomon,
            lockedVoiceProfile = locked,
            conversationId = "conv-kurosawa",
        )
        repo.appendMessage(
            conversationId = "conv-kurosawa",
            message = ChatMessage(
                id = "msg-1",
                role = MessageRole.CREATOR,
                text = "Notice how the sunlight breaks through the trees.",
                createdAtEpochMs = 1000L,
            ),
        )

        val sig = locked.signature()
        repo.updateMessageAudioPath(
            conversationId = "conv-kurosawa",
            messageId = "msg-1",
            localAudioPath = "/tmp/msg-1.wav",
            voiceSignature = sig,
        )
        val msgAfterAudio = repo.conversations.value.single().messages.single()
        assertEquals("/tmp/msg-1.wav", msgAfterAudio.localAudioPath)
        assertEquals(sig, msgAfterAudio.voiceSignature)

        // Set and then clear optional Gemini 3.8 prompted voice design without altering locked base fields
        repo.updateLockedVoiceProfileDesign("conv-kurosawa", "voice_custom_123", "2027-01-01T00:00:00Z")
        assertEquals("voice_custom_123", repo.conversations.value.single().lockedVoiceProfile.designedVoiceId)

        repo.updateLockedVoiceProfileDesign("conv-kurosawa", null, null)
        val afterClear = repo.conversations.value.single().lockedVoiceProfile
        assertNull(afterClear.designedVoiceId)
        assertNull(afterClear.designedVoiceExpiresAtIso)
        assertEquals(locked.prebuiltVoiceName, afterClear.prebuiltVoiceName)
        assertEquals(locked.voiceSeed, afterClear.voiceSeed)
        assertEquals(locked.accentDirective, afterClear.accentDirective)
        assertEquals(locked.ttsModel, afterClear.ttsModel)

        // Upsert saved references from cloud
        val ref = SavedReference(
            id = "ref-1",
            creatorId = kurosawa.id,
            creatorName = kurosawa.name,
            workType = WorkType.MOVIE,
            reference = ContextReference(
                workType = WorkType.MOVIE,
                workTitle = "Rashomon",
                sectionOrScene = "Rain gate opening",
                pageOrTimestamp = "00:03:20",
            ),
            savedAtEpochMs = 2000L,
            updatedAtIso = "2026-12-29T23:00:00Z",
        )
        repo.upsertReferencesFromCloud(listOf(ref))
        assertEquals(1, repo.savedReferences.value.size)
        assertEquals("ref-1", repo.savedReferences.value.single().id)
    }
}
