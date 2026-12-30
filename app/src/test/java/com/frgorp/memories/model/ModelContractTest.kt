package com.frgorp.memories.model

import com.frgorp.memories.data.local.LocalConversationRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import java.nio.file.Files
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
            geminiApiKey = "test-local-gemini-secret-never-sync",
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

        assertFalse("Gemini API key must never appear in syncable JSON", encoded.contains("test-local-gemini-secret"))
        assertFalse("Firebase override must never appear in syncable JSON", encoded.contains("firebase-key"))

        val mergedBack = local.applySyncableSettings(
            syncable.copy(accentPolicy = AccentPolicy.NEUTRAL),
        )
        assertEquals("test-local-gemini-secret-never-sync", mergedBack.geminiApiKey)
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
        val tempDir = Files.createTempDirectory("memories-contract-test").toFile()
        try {
            val repo = LocalConversationRepository(storageDir = tempDir)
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
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun isbnUtilsNormalizesValidatesFormatsAndDisambiguates() {
        assertEquals("9780812968255", IsbnUtils.normalizeIsbn("ISBN-13: 978-0-8129-6825-5"))
        assertEquals("080442957X", IsbnUtils.normalizeIsbn("0-8044-2957-x"))

        assertTrue(IsbnUtils.isValidIsbn("978-0-8129-6825-5"))
        assertTrue(IsbnUtils.isValidIsbn("9780199573202"))
        assertTrue(IsbnUtils.isValidIsbn("0-8044-2957-X"))
        assertFalse(IsbnUtils.isValidIsbn("9780812968254")) // wrong check digit
        assertFalse(IsbnUtils.isValidIsbn("0-8044-2957-9")) // wrong check digit
        assertFalse(IsbnUtils.isValidIsbn("12345"))

        assertEquals("978-0-8129-6825-5", IsbnUtils.formatIsbnDisplay("9780812968255"))
        assertEquals("0-8044-2957-X", IsbnUtils.formatIsbnDisplay("080442957x"))
        assertEquals("not-an-isbn", IsbnUtils.formatIsbnDisplay("  not-an-isbn  "))

        assertEquals(
            "isbn:9780812968255",
            IsbnUtils.disambiguationKey("Meditations", "Marcus Aurelius", "978-0-8129-6825-5"),
        )
        assertEquals(
            "work:meditations::marcus-aurelius",
            IsbnUtils.disambiguationKey("Meditations", "Marcus Aurelius", ""),
        )
    }

    @Test
    fun curatedBooksHaveValidIsbnsAndDisambiguateMeditationsEditions() {
        val allBookEditions = CuratedCatalog.curatedBookEditions()
        assertTrue(allBookEditions.isNotEmpty())

        for (entry in allBookEditions) {
            assertTrue(
                "Expected valid ISBN for ${entry.work.title} (${entry.work.editionLabel}): ${entry.work.isbn}",
                IsbnUtils.isValidIsbn(entry.work.isbn),
            )
            assertTrue(entry.work.originalLanguage.isNotBlank())
        }

        val hays = CuratedCatalog.findBookByIsbn("978-0-8129-6825-5")
        val hard = CuratedCatalog.findBookByIsbn("9780199573202")
        assertNotNull(hays)
        assertNotNull(hard)
        assertEquals("Gregory Hays", hays!!.work.translatorName)
        assertEquals("Robin Hard", hard!!.work.translatorName)
        assertNotEquals(hays.disambiguationKey, hard.disambiguationKey)

        val grouped = CuratedCatalog.booksOrganizedByIsbn()
        assertTrue(grouped.any { it.normalizedIsbn == "9780812968255" })
        assertTrue(grouped.any { it.normalizedIsbn == "9780199573202" })
        assertTrue(grouped.any { it.normalizedIsbn == "9780374528379" })

        val austen = CuratedCatalog.findBookByIsbn("9780141439518")!!
        assertFalse(austen.work.isTranslation)
        assertEquals("English", austen.work.originalLanguage)
    }

    @Test
    fun resolveTranslatorVoiceProfileIsNullForNonTranslationsAndDistinctForTranslations() {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val haysEdition = CuratedCatalog.findBookByIsbn("9780812968255")!!.work
        val austen = CuratedCatalog.findById("jane-austen")!!
        val pride = austen.defaultWorks.first()

        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-hays", settings)
        val translatorVoice1 = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = haysEdition,
            authorVoice = authorVoice,
            settings = settings,
            conversationId = "conv-hays",
        )
        val translatorVoice2 = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = haysEdition,
            authorVoice = authorVoice,
            settings = settings,
            conversationId = "conv-hays",
        )

        assertNotNull(translatorVoice1)
        assertEquals(translatorVoice1, translatorVoice2)
        assertTrue(GeminiVoiceCatalog.isValidPrebuiltVoice(translatorVoice1!!.prebuiltVoiceName))
        assertNotEquals(authorVoice.prebuiltVoiceName, translatorVoice1.prebuiltVoiceName)
        assertNotEquals(authorVoice.voiceSeed, translatorVoice1.voiceSeed)
        assertTrue(translatorVoice1.voiceSeed > 0)

        val austenVoice = CuratedCatalog.resolveVoiceProfileForConversation(austen, "conv-austen", settings)
        assertNull(CuratedCatalog.resolveTranslatorVoiceProfileForConversation(pride, austenVoice, settings))
    }

    @Test
    fun localRepositoryPersistsLockedTranslatorVoiceAndActiveSpeakerPerspective() = runTest {
        val tempDir = Files.createTempDirectory("memories-translator-repo").toFile()
        try {
            val repo = LocalConversationRepository(storageDir = tempDir)
            val marcus = CuratedCatalog.findById("marcus-aurelius")!!
            val haysWork = CuratedCatalog.findBookByIsbn("9780812968255")!!.work
            val settings = AppSettings()
            val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-trans-1", settings)
            val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
                work = haysWork,
                authorVoice = authorVoice,
                settings = settings,
                conversationId = "conv-trans-1",
            )!!

            val created = repo.createConversation(
                creator = marcus,
                work = haysWork,
                lockedVoiceProfile = authorVoice,
                lockedTranslatorVoiceProfile = translatorVoice,
                conversationId = "conv-trans-1",
            )
            assertTrue(created.supportsTranslatorPerspective)
            assertEquals(SpeakerPerspective.CREATOR, created.activeSpeakerPerspective)
            assertEquals(translatorVoice, created.voiceProfileFor(SpeakerPerspective.TRANSLATOR))

            repo.updateActiveSpeakerPerspective("conv-trans-1", SpeakerPerspective.TRANSLATOR)
            assertEquals(SpeakerPerspective.TRANSLATOR, repo.conversations.value.single().activeSpeakerPerspective)

            repo.updateLockedTranslatorVoiceProfileDesign("conv-trans-1", "voice_trans_99", "2027-03-01T00:00:00Z")
            assertEquals("voice_trans_99", repo.conversations.value.single().lockedTranslatorVoiceProfile?.designedVoiceId)

            repo.updateLockedTranslatorVoiceProfileDesign("conv-trans-1", null, null)
            val cleared = repo.conversations.value.single().lockedTranslatorVoiceProfile!!
            assertNull(cleared.designedVoiceId)
            assertNull(cleared.designedVoiceExpiresAtIso)
            assertEquals(translatorVoice.prebuiltVoiceName, cleared.prebuiltVoiceName)
            assertEquals(translatorVoice.voiceSeed, cleared.voiceSeed)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun authUserRetainsZeroPiiAndSavedReferenceSupportsOptionalIsbn() {
        val googleUser = AuthUser(uid = "uid-google-zero-pii")
        assertEquals(AuthUser.GOOGLE_PROVIDER_ID, googleUser.providerId)
        assertTrue(googleUser.isGoogleProvider)
        assertFalse(AuthUser(uid = "uid-other", providerId = "anonymous").isGoogleProvider)

        val encodedUser = json.encodeToString(googleUser)
        assertTrue(encodedUser.contains("uid-google-zero-pii"))
        assertTrue(encodedUser.contains("google.com"))
        for (piiField in listOf("email", "displayName", "photoUrl", "phoneNumber", "isAnonymous")) {
            assertFalse("AuthUser JSON must not contain '$piiField': $encodedUser", encodedUser.contains(piiField))
        }

        val note = SavedReference(
            id = "note-meditations",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book IV, §3",
            ),
            savedAtEpochMs = 1_000L,
            isbn = "978-0-8129-6825-5",
        )
        assertEquals("", note.updatedAtIso)
        assertEquals("9780812968255", note.normalizedIsbn)
        assertEquals("978-0-8129-6825-5", note.formattedIsbn)
    }

    @Test
    fun resolveClubVoiceProfilesGuaranteesZeroDuplicateVoicesEvenOnCuratedCollisions() {
        val luXun = CuratedCatalog.findById("lu-xun")!!
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        // Both Lu Xun and Akira Kurosawa default to Sadaltager!
        assertEquals("Sadaltager", luXun.defaultVoiceProfile.prebuiltVoiceName)
        assertEquals("Sadaltager", kurosawa.defaultVoiceProfile.prebuiltVoiceName)

        val settings = AppSettings(
            accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
            accentIntensity = AccentIntensity.MODERATE,
            ttsModel = GeminiModels.STUDIO_TTS_MODEL,
        )
        val profiles1 = CuratedCatalog.resolveClubVoiceProfiles(
            participants = listOf(luXun, kurosawa, marcus),
            settings = settings,
            conversationId = "club-collision-1",
        )
        val profiles2 = CuratedCatalog.resolveClubVoiceProfiles(
            participants = listOf(luXun, kurosawa, marcus),
            settings = settings,
            conversationId = "club-collision-1",
        )

        // Deterministic & complete
        assertEquals(profiles1, profiles2)
        assertEquals(listOf("lu-xun", "akira-kurosawa", "marcus-aurelius"), profiles1.keys.toList())

        // Zero duplicate prebuiltVoiceName & zero duplicate voiceSeed
        val voiceNames = profiles1.values.map { it.prebuiltVoiceName.lowercase() }
        assertEquals(3, voiceNames.toSet().size)
        val seeds = profiles1.values.map { it.voiceSeed }
        assertEquals(3, seeds.toSet().size)
        assertTrue(seeds.all { it > 0 })

        // First colliding figure keeps Sadaltager, Marcus keeps Charon (not stolen!),
        // and Kurosawa deterministically gets a distinct verified male voice!
        assertEquals("Sadaltager", profiles1["lu-xun"]!!.prebuiltVoiceName)
        assertEquals("Charon", profiles1["marcus-aurelius"]!!.prebuiltVoiceName)
        val kurosawaVoice = profiles1["akira-kurosawa"]!!
        assertNotEquals("Sadaltager", kurosawaVoice.prebuiltVoiceName)
        assertNotEquals("Charon", kurosawaVoice.prebuiltVoiceName)
        assertEquals(VoiceGender.MALE, kurosawaVoice.voiceGender)
        assertTrue(GeminiVoiceCatalog.isValidPrebuiltVoice(kurosawaVoice.prebuiltVoiceName))
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, kurosawaVoice.ttsModel)
        assertTrue(kurosawaVoice.accentDirective.contains("Japanese", ignoreCase = true))

        // Colliding custom female authors also get distinct female voices & honor NEUTRAL policy
        val (f1, _) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Author One",
            workTitle = "Book One",
            voiceGender = VoiceGender.FEMALE,
            preferredVoiceName = "Gacrux",
        )
        val (f2, _) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Author Two",
            workTitle = "Book Two",
            voiceGender = VoiceGender.FEMALE,
            preferredVoiceName = "Gacrux",
        )
        val (f3, _) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Author Three",
            workTitle = "Book Three",
            voiceGender = VoiceGender.FEMALE,
            preferredVoiceName = "Gacrux",
        )
        val femaleProfiles = CuratedCatalog.resolveClubVoiceProfiles(
            participants = listOf(f1, f2, f3),
            settings = AppSettings(accentPolicy = AccentPolicy.NEUTRAL),
            conversationId = "club-female-neutral",
        )
        assertEquals(3, femaleProfiles.values.map { it.prebuiltVoiceName }.toSet().size)
        assertTrue(femaleProfiles.values.all { it.voiceGender == VoiceGender.FEMALE })
        assertTrue(femaleProfiles.values.all { it.accentPolicy == AccentPolicy.NEUTRAL })
        assertTrue(femaleProfiles.values.all { it.accentDirective.contains("neutral", ignoreCase = true) })
    }

    @Test
    fun curatedBookClubPresetsResolveValidWorksParticipantsAndUniqueVoices() {
        assertEquals(3, CuratedCatalog.curatedBookClubPresets.size)
        val settings = AppSettings()

        for (preset in CuratedCatalog.curatedBookClubPresets) {
            val work = CuratedCatalog.findWorkById(preset.workId)
            assertNotNull("Preset ${preset.id} workId '${preset.workId}' must resolve", work)
            assertTrue("Preset ${preset.id} must seat 2..3 figures", preset.participantIds.size in 2..3)
            val participants = preset.participantIds.map { id ->
                CuratedCatalog.findById(id)
                    ?: error("Preset ${preset.id} references unknown participant '$id'")
            }
            val voices = CuratedCatalog.resolveClubVoiceProfiles(participants, settings, preset.id)
            assertEquals(participants.size, voices.size)
            assertEquals(participants.size, voices.values.map { it.prebuiltVoiceName }.toSet().size)
            assertEquals(participants.size, voices.values.map { it.voiceSeed }.toSet().size)
        }
    }

    @Test
    fun conversationBookClubHelpersAndDefaultsWorkCleanly() {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val seneca = CuratedCatalog.findById("seneca-the-younger")!!
        val dostoevsky = CuratedCatalog.findById("fyodor-dostoevsky")!!
        val meditations = CuratedCatalog.findWorkById("meditations-hays")!!
        val voices = CuratedCatalog.resolveClubVoiceProfiles(
            participants = listOf(marcus, seneca, dostoevsky),
            settings = AppSettings(),
            conversationId = "club-helpers-1",
        )

        val clubConv = Conversation(
            id = "club-helpers-1",
            title = "Stoicism Meets St. Petersburg",
            creator = marcus,
            work = meditations,
            lockedVoiceProfile = voices[marcus.id]!!,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-30T01:00:00Z",
            clubParticipants = listOf(marcus, seneca, dostoevsky),
            lockedParticipantVoiceProfiles = voices,
            activeClubSpeakerId = null,
        )

        assertTrue(clubConv.isBookClub)
        assertFalse(clubConv.supportsTranslatorPerspective)
        assertEquals(seneca, clubConv.participantById("seneca-the-younger"))
        assertNull(clubConv.participantById("jane-austen"))
        assertEquals(voices[seneca.id], clubConv.voiceProfileForParticipant("seneca-the-younger"))
        assertEquals(voices[dostoevsky.id], clubConv.voiceProfileForParticipant("fyodor-dostoevsky"))
        assertEquals(voices[marcus.id], clubConv.voiceProfileForParticipant(null))
        assertEquals(voices[marcus.id], clubConv.voiceProfileForParticipant("unknown-id"))

        // Backwards-compatible 1-on-1 conversation defaults
        val soloConv = Conversation(
            id = "solo-1",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = meditations,
            lockedVoiceProfile = voices[marcus.id]!!,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-30T01:00:00Z",
        )
        assertFalse(soloConv.isBookClub)
        assertNull(soloConv.participantById("marcus-aurelius"))
        assertEquals(voices[marcus.id], soloConv.voiceProfileForParticipant(null))
    }
}
