package com.frgorp.memories.data.firebase

import com.frgorp.memories.TestFixtures
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.WorkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreCodecTest {

    @Test
    fun syncableSettingsRoundTripExcludesSecretsAndPii() {
        val localSettings = AppSettings(
            geminiApiKey = "AIza-TOP-SECRET-KEY",
            chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
            ttsModel = GeminiModels.STUDIO_TTS_MODEL,
            autoSpeakReplies = false,
            accentPolicy = AccentPolicy.SUBTLE_HINT,
            accentIntensity = AccentIntensity.EXPRESSIVE,
            usePromptedVoiceDesign = true,
            showPrimarySourceCitations = false,
            strictPrimarySourceMode = true,
            speechLocale = "en-GB",
            firebaseSyncEnabled = true,
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T10:00:00Z",
                SyncableSettings.Keys.ACCENT_POLICY to "2026-12-29T10:05:00Z",
            ),
            settingsUpdatedAt = "2026-12-29T10:05:00Z",
            firebaseConfigOverride = FirebaseConfig(
                apiKey = "fb-secret",
                projectId = "memories-dev",
                appId = "1:2:android:3",
            ),
        )

        val syncable = localSettings.toSyncableSettings()
        val encoded = FirestoreCodec.toFirestoreMap(syncable)

        assertFalse("Forbidden secret keys must never appear in settings cloud map", FirestoreCodec.containsForbiddenCloudKey(encoded))
        assertFalse(encoded.containsKey("geminiApiKey"))
        assertFalse(encoded.containsKey("firebaseConfigOverride"))
        assertFalse(encoded.containsKey("email"))
        assertFalse(encoded.containsKey("displayName"))
        assertFalse(encoded.containsKey("photoUrl"))
        assertFalse(encoded.toString().contains("AIza-TOP-SECRET-KEY"))
        assertFalse(encoded.toString().contains("fb-secret"))

        val decoded = FirestoreCodec.fromFirestoreSettingsMap(encoded)
        assertEquals(syncable, decoded)
    }

    @Test
    fun bookConversationRoundTripPreservesLockedVoiceAndStripsLocalAudioPath() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = marcus,
            conversationId = "conv-book-1",
            settings = AppSettings(accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC),
        ).copy(
            designedVoiceId = "voice_marcus_01",
            designedVoiceExpiresAtIso = "2027-02-01T00:00:00Z",
        )

        val conversation = Conversation(
            id = "conv-book-1",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = meditations.copy(
                activeReference = ContextReference(
                    workType = WorkType.BOOK,
                    workTitle = "Meditations",
                    sectionOrScene = "Book IV, §3",
                    pageOrTimestamp = "p. 34",
                    excerptOrPlotline = "Men seek retreats for themselves...",
                    readerQuestionContext = "How does this reconcile with public duty?",
                ),
            ),
            lockedVoiceProfile = lockedVoice,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.USER,
                    text = "How do you balance duty with inward stillness?",
                    createdAtEpochMs = 1_700_000_000_000L,
                    contextReference = ContextReference(
                        workType = WorkType.BOOK,
                        workTitle = "Meditations",
                        sectionOrScene = "Book IV, §3",
                    ),
                ),
                ChatMessage(
                    id = "m2",
                    role = MessageRole.CREATOR,
                    text = "Retreat is not an escape from Rome; it is a renewal of judgment.",
                    createdAtEpochMs = 1_700_000_005_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Meditations",
                            location = "Book IV, §3",
                            note = "The inner citadel metaphor",
                            sourceType = PrimarySourceType.JOURNAL_OR_NOTEBOOK,
                        ),
                    ),
                    reasoningNote = "Grounded directly in Book IV notebook entries.",
                    localAudioPath = "/data/user/0/com.frgorp.memories/files/audio_cache/conv-book-1/m2.wav",
                    voiceSignature = lockedVoice.signature(),
                ),
            ),
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_005_000L,
            updatedAtIso = "2026-12-29T12:00:00Z",
            isArchived = false,
        )

        val encoded = FirestoreCodec.toFirestoreMap(conversation)

        assertFalse(
            "localAudioPath and secrets must never appear in serialized conversation map",
            FirestoreCodec.containsForbiddenCloudKey(encoded),
        )
        assertFalse(encoded.toString().contains("localAudioPath"))
        assertFalse(encoded.toString().contains("/audio_cache/"))

        val decoded = FirestoreCodec.fromFirestoreConversationMap(encoded)
        assertNotNull(decoded)
        assertEquals(conversation.sanitizedForCloud(), decoded)
        assertNull(decoded!!.messages[1].localAudioPath)
        assertEquals(lockedVoice, decoded.lockedVoiceProfile)
        assertEquals(WorkType.BOOK, decoded.work.workType)
    }

    @Test
    fun movieConversationRoundTripPreservesDirectorMetadataAndFilmCitations() {
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = kurosawa,
            conversationId = "conv-movie-1",
            settings = AppSettings(
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            ),
        )

        val conversation = Conversation(
            id = "conv-movie-1",
            title = "Akira Kurosawa — Rashomon",
            creator = kurosawa,
            work = rashomon.copy(
                activeReference = ContextReference(
                    workType = WorkType.MOVIE,
                    workTitle = "Rashomon",
                    sectionOrScene = "Woodcutter's walk into the grove",
                    pageOrTimestamp = "00:11:40",
                    excerptOrPlotline = "Camera tilts straight into the sun through the leaves.",
                ),
            ),
            lockedVoiceProfile = lockedVoice,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.CREATOR,
                    text = "We pointed the lens into the sun because human ego distorts even clear light.",
                    createdAtEpochMs = 1_700_000_100_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Something Like an Autobiography",
                            location = "Rashomon chapter",
                            note = "Shooting directly into sunlight in Nara forest",
                            sourceType = PrimarySourceType.DIRECTOR_ESSAY_OR_BOOK,
                        ),
                    ),
                    localAudioPath = "/tmp/local-clip.wav",
                    voiceSignature = lockedVoice.signature(),
                ),
            ),
            createdAtEpochMs = 1_700_000_100_000L,
            updatedAtEpochMs = 1_700_000_100_000L,
            updatedAtIso = "2026-12-29T13:00:00Z",
        )

        val encoded = FirestoreCodec.toFirestoreMap(conversation)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encoded))

        val decoded = FirestoreCodec.fromFirestoreConversationMap(encoded)
        assertNotNull(decoded)
        assertEquals(conversation.sanitizedForCloud(), decoded)
        assertEquals(WorkType.MOVIE, decoded!!.creator.workType)
        assertEquals(WorkType.MOVIE, decoded.work.workType)
        assertEquals(PrimarySourceType.DIRECTOR_ESSAY_OR_BOOK, decoded.messages.single().citations.single().sourceType)
        assertNull(decoded.messages.single().localAudioPath)
    }

    @Test
    fun savedReferenceRoundTripWorksForBothBooksWithIsbnAndMovies() {
        val bookNote = SavedReference(
            id = "ref-meditations-1",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book IV, §3",
                pageOrTimestamp = "p. 34",
                excerptOrPlotline = "Retreat into your own mind.",
                readerQuestionContext = "Contrast Hays vs. Hard translation here.",
            ),
            savedAtEpochMs = 1_700_000_400_000L,
            updatedAtIso = "2026-12-30T00:10:00Z",
            isbn = "9780812968255",
        )
        val encodedBook = FirestoreCodec.toFirestoreMap(bookNote)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encodedBook))
        assertEquals("9780812968255", encodedBook["isbn"])
        assertEquals("2026-12-30T00:10:00Z", encodedBook["updatedAtIso"])
        assertEquals(bookNote, FirestoreCodec.fromFirestoreReferenceMap(encodedBook))

        val movieRef = SavedReference(
            id = "ref-stalker-1",
            creatorId = "andrei-tarkovsky",
            creatorName = "Andrei Tarkovsky",
            workType = WorkType.MOVIE,
            reference = ContextReference(
                workType = WorkType.MOVIE,
                workTitle = "Stalker",
                sectionOrScene = "Rain inside the Zone",
                pageOrTimestamp = "01:48:00",
                excerptOrPlotline = "Long take over submerged relics under shallow water.",
                readerQuestionContext = "Why linger so long on objects beneath water?",
            ),
            savedAtEpochMs = 1_700_000_500_000L,
            updatedAtIso = "2026-12-29T14:00:00Z",
        )

        val encoded = FirestoreCodec.toFirestoreMap(movieRef)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encoded))
        val decoded = FirestoreCodec.fromFirestoreReferenceMap(encoded)
        assertEquals(movieRef, decoded)
    }

    @Test
    fun containsForbiddenCloudKeyDetectsNestedSecretsAndPiiKeys() {
        val nested = mapOf(
            "id" to "c1",
            "messages" to listOf(
                mapOf("id" to "m1", "localAudioPath" to "/cache/m1.wav"),
            ),
        )
        assertTrue(FirestoreCodec.containsForbiddenCloudKey(nested))
        assertTrue(FirestoreCodec.containsForbiddenCloudKey(mapOf("geminiApiKey" to "secret")))
        assertTrue(FirestoreCodec.containsForbiddenCloudKey(mapOf("firebaseConfigOverride" to emptyMap<String, Any>())))
        for (piiKey in listOf("email", "displayName", "photoUrl", "phoneNumber", "userName", "userEmail", "fullName")) {
            assertTrue(
                "Expected forbidden PII key '$piiKey' to be detected",
                FirestoreCodec.containsForbiddenCloudKey(mapOf("nested" to mapOf(piiKey to "redacted"))),
            )
        }
    }

    @Test
    fun translatedBookConversationRoundTripsIsbnTranslatorVoiceAndPerspective() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysEdition = TestFixtures.findBookByIsbn("9780812968255")!!.work
        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-isbn-1", settings)
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = haysEdition,
            authorVoice = authorVoice,
            settings = settings,
            conversationId = "conv-isbn-1",
        )!!

        val conversation = Conversation(
            id = "conv-isbn-1",
            title = "Marcus Aurelius — Meditations (Gregory Hays)",
            creator = marcus,
            work = haysEdition,
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = translatorVoice,
            activeSpeakerPerspective = SpeakerPerspective.TRANSLATOR,
            messages = listOf(
                ChatMessage(
                    id = "m-trans-1",
                    role = MessageRole.CREATOR,
                    text = "In Greek, Marcus writes tersely without rhetorical polish; I kept the English equally spare.",
                    createdAtEpochMs = 1_700_000_200_000L,
                    citations = listOf(
                        SourceCitation(
                            workTitle = "Meditations (Modern Library, 2002)",
                            location = "Introduction",
                            note = "Hays on rendering Koine Greek notebook syntax",
                            sourceType = PrimarySourceType.TRANSLATOR_NOTES,
                        ),
                    ),
                    localAudioPath = "/cache/m-trans-1.wav",
                    voiceSignature = translatorVoice.signature(),
                    speakerPerspective = SpeakerPerspective.TRANSLATOR,
                    speakerDisplayName = "Gregory Hays",
                ),
            ),
            createdAtEpochMs = 1_700_000_200_000L,
            updatedAtEpochMs = 1_700_000_200_000L,
            updatedAtIso = "2026-12-29T23:40:00Z",
        )

        val encoded = FirestoreCodec.toFirestoreMap(conversation)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encoded))

        val decoded = FirestoreCodec.fromFirestoreConversationMap(encoded)
        assertNotNull(decoded)
        assertEquals(conversation.sanitizedForCloud(), decoded)
        assertEquals("9780812968255", decoded!!.work.normalizedIsbn)
        assertEquals("Gregory Hays", decoded.work.translatorName)
        assertEquals("Koine Greek", decoded.work.originalLanguage)
        assertEquals(translatorVoice, decoded.lockedTranslatorVoiceProfile)
        assertEquals(SpeakerPerspective.TRANSLATOR, decoded.activeSpeakerPerspective)
        assertEquals(SpeakerPerspective.TRANSLATOR, decoded.messages.single().speakerPerspective)
        assertEquals("Gregory Hays", decoded.messages.single().speakerDisplayName)
        assertNull(decoded.messages.single().localAudioPath)
    }

    @Test
    fun languageSettingsAndConversationOverrideRoundTripWithZeroPiiAndBackwardsCompatDefaults() {
        val syncable = SyncableSettings(
            defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            preferredExplanationLanguageCode = "zh-CN",
            perBookLanguageOverrides = mapOf(
                "isbn:9780140455489" to ResponseLanguageMode.EXPLANATION_LANGUAGE,
                "work:rashomon::akira-kurosawa" to ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            ),
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE to "2026-12-30T01:00:00Z",
                SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE to "2026-12-30T01:01:00Z",
                SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES to "2026-12-30T01:02:00Z",
            ),
            settingsUpdatedAt = "2026-12-30T01:02:00Z",
        )

        val encodedSettings = FirestoreCodec.toFirestoreMap(syncable)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encodedSettings))
        val decodedSettings = FirestoreCodec.fromFirestoreSettingsMap(encodedSettings)
        assertEquals(syncable, decodedSettings)

        // Legacy Firestore settings doc omitting language fields decodes with clean defaults
        val legacyDecoded = FirestoreCodec.fromFirestoreSettingsMap(
            mapOf("chatModel" to GeminiModels.DEFAULT_CHAT_MODEL),
        )
        assertEquals(ResponseLanguageMode.EXPLANATION_LANGUAGE, legacyDecoded.defaultResponseLanguageMode)
        assertEquals("en-US", legacyDecoded.preferredExplanationLanguageCode)
        assertTrue(legacyDecoded.perBookLanguageOverrides.isEmpty())

        // Conversation responseLanguageOverride round-trips cleanly
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "conv-luxun-cloud", AppSettings())
        val conv = Conversation(
            id = "conv-luxun-cloud",
            title = "Lu Xun — The Real Story of Ah-Q",
            creator = luXun,
            work = ahQ,
            lockedVoiceProfile = voice,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L,
            updatedAtIso = "2026-12-30T01:05:00Z",
            responseLanguageOverride = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
        )

        val encodedConv = FirestoreCodec.toFirestoreMap(conv)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encodedConv))
        assertEquals("NATIVE_WORK_LANGUAGE", encodedConv["responseLanguageOverride"])
        val decodedConv = FirestoreCodec.fromFirestoreConversationMap(encodedConv)
        assertNotNull(decodedConv)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, decodedConv!!.responseLanguageOverride)
    }

    @Test
    fun bookClubConversationRoundTripsParticipantsLockedVoicesSpeakerAttributionAndZeroPii() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val seneca = TestFixtures.findById("seneca-the-younger")!!
        val dostoevsky = TestFixtures.findById("fyodor-dostoevsky")!!
        val meditations = TestFixtures.findWorkById("meditations-hays")!!
        val participants = listOf(marcus, seneca, dostoevsky)
        val voices = CuratedCatalog.resolveClubVoiceProfiles(
            participants = participants,
            settings = AppSettings(),
            conversationId = "conv-club-cloud-1",
        ).toMutableMap().apply {
            put(
                seneca.id,
                get(seneca.id)!!.copy(
                    designedVoiceId = "voice_seneca_cloud",
                    designedVoiceExpiresAtIso = "2027-06-01T00:00:00Z",
                ),
            )
        }

        val clubConversation = Conversation(
            id = "conv-club-cloud-1",
            title = "Stoicism Meets St. Petersburg",
            creator = marcus,
            work = meditations,
            lockedVoiceProfile = voices[marcus.id]!!,
            messages = listOf(
                ChatMessage(
                    id = "u1",
                    role = MessageRole.USER,
                    text = "Is inward detachment freedom or evasion?",
                    createdAtEpochMs = 1_700_000_000_000L,
                ),
                ChatMessage(
                    id = "c1",
                    role = MessageRole.CREATOR,
                    text = "Retreating inward steadies judgment so you return to public duty.",
                    createdAtEpochMs = 1_700_000_001_000L,
                    localAudioPath = "/data/user/0/com.frgorp.memories/files/audio_cache/conv-club-cloud-1/c1.wav",
                    voiceSignature = voices[marcus.id]!!.signature(),
                    speakerDisplayName = marcus.name,
                    speakerCreatorId = marcus.id,
                ),
                ChatMessage(
                    id = "c2",
                    role = MessageRole.CREATOR,
                    text = "Suffering cannot be dismissed as a mere external impression without testing conscience.",
                    createdAtEpochMs = 1_700_000_002_000L,
                    localAudioPath = "/data/user/0/com.frgorp.memories/files/audio_cache/conv-club-cloud-1/c2.wav",
                    voiceSignature = voices[dostoevsky.id]!!.signature(),
                    speakerDisplayName = dostoevsky.name,
                    speakerCreatorId = dostoevsky.id,
                ),
            ),
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_002_000L,
            updatedAtIso = "2026-12-30T02:10:00Z",
            clubParticipants = participants,
            lockedParticipantVoiceProfiles = voices,
            activeClubSpeakerId = dostoevsky.id,
        )

        val encoded = FirestoreCodec.toFirestoreMap(clubConversation)
        assertFalse(
            "Book Club Firestore payload must contain zero forbidden secret/local/PII keys",
            FirestoreCodec.containsForbiddenCloudKey(encoded),
        )
        assertFalse(encoded.toString().contains("localAudioPath"))
        assertFalse(encoded.toString().contains("/audio_cache/"))

        val decoded = FirestoreCodec.fromFirestoreConversationMap(encoded)
        assertNotNull(decoded)
        assertEquals(clubConversation.sanitizedForCloud(), decoded)
        assertTrue(decoded!!.isBookClub)
        assertEquals(listOf(marcus.id, seneca.id, dostoevsky.id), decoded.clubParticipants.map { it.id })
        assertEquals(voices, decoded.lockedParticipantVoiceProfiles)
        assertEquals(dostoevsky.id, decoded.activeClubSpeakerId)
        assertEquals(marcus.id, decoded.messages[1].speakerCreatorId)
        assertEquals(dostoevsky.id, decoded.messages[2].speakerCreatorId)
        assertTrue(decoded.messages.all { it.localAudioPath == null })

        // Backwards compatibility: legacy Firestore doc without Book Club keys decodes cleanly
        val legacyMap = LinkedHashMap(encoded).apply {
            remove("clubParticipants")
            remove("lockedParticipantVoiceProfiles")
            remove("activeClubSpeakerId")
        }
        val decodedLegacy = FirestoreCodec.fromFirestoreConversationMap(legacyMap)!!
        assertFalse(decodedLegacy.isBookClub)
        assertTrue(decodedLegacy.clubParticipants.isEmpty())
        assertTrue(decodedLegacy.lockedParticipantVoiceProfiles.isEmpty())
        assertNull(decodedLegacy.activeClubSpeakerId)
    }

    @Test
    fun chatMessageSpokenTextRoundTripsCleanlyWithZeroPiiAndLegacyCompat() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-spoken-1", AppSettings())

        val conversation = Conversation(
            id = "conv-spoken-1",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = meditations,
            lockedVoiceProfile = lockedVoice,
            messages = listOf(
                ChatMessage(
                    id = "m-user",
                    role = MessageRole.USER,
                    text = "What is the inner citadel?",
                    createdAtEpochMs = 1_700_000_000_000L,
                ),
                ChatMessage(
                    id = "m-creator",
                    role = MessageRole.CREATOR,
                    text = "**Book IV, §3**: Retreat into the mind [Meditations IV.3].",
                    createdAtEpochMs = 1_700_000_001_000L,
                    localAudioPath = "/data/user/0/com.frgorp.memories/files/audio_cache/conv-spoken-1/m-creator.wav",
                    voiceSignature = lockedVoice.signature(),
                    speakerDisplayName = marcus.name,
                    speakerCreatorId = marcus.id,
                    spokenText = "Retreat into the mind. <short pause> Renew your judgment.",
                ),
            ),
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_001_000L,
            updatedAtIso = "2026-12-30T03:00:00Z",
        )

        val encoded = FirestoreCodec.toFirestoreMap(conversation)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(encoded))
        assertFalse(encoded.toString().contains("localAudioPath"))

        val decoded = FirestoreCodec.fromFirestoreConversationMap(encoded)
        assertNotNull(decoded)
        assertEquals(conversation.sanitizedForCloud(), decoded)
        assertNull(decoded!!.messages[0].spokenText)
        assertEquals(
            "Retreat into the mind. <short pause> Renew your judgment.",
            decoded.messages[1].spokenText,
        )
        assertNull(decoded.messages[1].localAudioPath)

        // Legacy message map without spokenText decodes cleanly to null.
        val rawMessages = (encoded["messages"] as List<*>).map { item ->
            LinkedHashMap(item as Map<*, *>).apply { remove("spokenText") }
        }
        val legacyEncoded = LinkedHashMap(encoded).apply { put("messages", rawMessages) }
        val legacyDecoded = FirestoreCodec.fromFirestoreConversationMap(legacyEncoded)!!
        assertNull(legacyDecoded.messages[1].spokenText)
    }
}
