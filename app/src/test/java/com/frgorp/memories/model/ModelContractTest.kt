package com.frgorp.memories.model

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
}
