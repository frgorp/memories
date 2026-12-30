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
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.WorkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeEngineTest {

    private val nowIso = "2026-12-29T12:00:00Z"

    @Test
    fun mergeSettingsResolvesPerFieldLastWriteWinsAcrossDevices() {
        val local = AppSettings(
            geminiApiKey = "AIza-LOCAL-KEY-SECRET",
            chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
            ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
            accentPolicy = AccentPolicy.SUBTLE_HINT,
            autoSpeakReplies = true,
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T11:55:00Z", // newer than remote
                SyncableSettings.Keys.TTS_MODEL to "2026-12-29T11:30:00Z", // older than remote
                SyncableSettings.Keys.ACCENT_POLICY to "2026-12-29T11:50:00Z", // local only
            ),
            settingsUpdatedAt = "2026-12-29T11:55:00Z",
            firebaseConfigOverride = FirebaseConfig(
                apiKey = "local-fb-key",
                projectId = "local-project",
                appId = "1:1:android:local",
            ),
        )
        val remote = SyncableSettings(
            chatModel = GeminiModels.DEFAULT_CHAT_MODEL,
            ttsModel = GeminiModels.STUDIO_TTS_MODEL,
            accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
            autoSpeakReplies = false,
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T11:40:00Z", // older than local
                SyncableSettings.Keys.TTS_MODEL to "2026-12-29T11:58:00Z", // newer than local
                SyncableSettings.Keys.AUTO_SPEAK_REPLIES to "2026-12-29T11:45:00Z", // remote only
            ),
            settingsUpdatedAt = "2026-12-29T11:58:00Z",
        )

        val result = SyncMergeEngine.mergeSettings(local, remote, nowIso)

        // Per-field LWW winners
        assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, result.mergedLocal.chatModel)
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, result.mergedLocal.ttsModel)
        assertEquals(AccentPolicy.SUBTLE_HINT, result.mergedLocal.accentPolicy)
        assertFalse(result.mergedLocal.autoSpeakReplies)

        // Sync flags & winning keys
        assertTrue(result.localChanged)
        assertTrue(result.shouldPushToRemote)
        assertTrue(SyncableSettings.Keys.CHAT_MODEL in result.localWinningKeys)
        assertTrue(SyncableSettings.Keys.ACCENT_POLICY in result.localWinningKeys)
        assertTrue(SyncableSettings.Keys.TTS_MODEL in result.remoteWinningKeys)
        assertTrue(SyncableSettings.Keys.AUTO_SPEAK_REPLIES in result.remoteWinningKeys)

        // Secrets & local overrides strictly preserved
        assertEquals("AIza-LOCAL-KEY-SECRET", result.mergedLocal.geminiApiKey)
        assertEquals("local-project", result.mergedLocal.firebaseConfigOverride?.projectId)
        assertEquals("local-fb-key", result.mergedLocal.firebaseConfigOverride?.apiKey)
        assertEquals("2026-12-29T11:58:00Z", result.mergedSyncable.settingsUpdatedAt)
    }

    @Test
    fun mergeSettingsEnforcesFiveMinuteFutureClockDriftGuard() {
        val local = AppSettings(
            geminiApiKey = "local-secret",
            chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
            ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
            accentIntensity = AccentIntensity.MODERATE,
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T11:50:00Z",
                SyncableSettings.Keys.TTS_MODEL to "2026-12-29T11:50:00Z",
            ),
            settingsUpdatedAt = "2026-12-29T11:50:00Z",
        )
        val remote = SyncableSettings(
            // +5m01s in the future -> MUST be rejected!
            chatModel = GeminiModels.ADVANCED_CHAT_MODEL,
            // +4m59s in the future -> within 5-minute tolerance -> allowed!
            ttsModel = GeminiModels.STUDIO_TTS_MODEL,
            // +10m in the future even with no local timestamp -> MUST be rejected!
            accentIntensity = AccentIntensity.EXPRESSIVE,
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T12:05:01Z",
                SyncableSettings.Keys.TTS_MODEL to "2026-12-29T12:04:59Z",
                SyncableSettings.Keys.ACCENT_INTENSITY to "2026-12-29T12:10:00Z",
            ),
            settingsUpdatedAt = "2026-12-29T12:10:00Z",
        )

        val result = SyncMergeEngine.mergeSettings(local, remote, nowIso)

        assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, result.mergedLocal.chatModel)
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, result.mergedLocal.ttsModel)
        assertEquals(AccentIntensity.MODERATE, result.mergedLocal.accentIntensity)

        assertEquals("2026-12-29T11:50:00Z", result.mergedSyncable.settingUpdatedAt[SyncableSettings.Keys.CHAT_MODEL])
        assertEquals("2026-12-29T12:04:59Z", result.mergedSyncable.settingUpdatedAt[SyncableSettings.Keys.TTS_MODEL])
        assertNull(result.mergedSyncable.settingUpdatedAt[SyncableSettings.Keys.ACCENT_INTENSITY])
        assertEquals("2026-12-29T12:04:59Z", result.mergedSyncable.settingsUpdatedAt)
        assertTrue(result.shouldPushToRemote)
    }

    @Test
    fun mergeSettingsFallsBackToOverallSettingsUpdatedAtWhenFieldMapAbsent() {
        val local = AppSettings(
            chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
            settingsUpdatedAt = "2026-12-29T11:55:00Z",
        )
        val olderRemote = SyncableSettings(
            chatModel = GeminiModels.DEFAULT_CHAT_MODEL,
            settingsUpdatedAt = "2026-12-29T11:40:00Z",
        )

        val localWins = SyncMergeEngine.mergeSettings(local, olderRemote, nowIso)
        assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, localWins.mergedLocal.chatModel)
        assertFalse(localWins.localChanged)
        assertTrue(localWins.shouldPushToRemote)

        val newerRemote = SyncableSettings(
            chatModel = GeminiModels.ADVANCED_CHAT_MODEL,
            settingsUpdatedAt = "2026-12-29T11:59:00Z",
        )
        val remoteWins = SyncMergeEngine.mergeSettings(local, newerRemote, nowIso)
        assertEquals(GeminiModels.ADVANCED_CHAT_MODEL, remoteWins.mergedLocal.chatModel)
        assertTrue(remoteWins.localChanged)
        assertFalse(remoteWins.shouldPushToRemote)
    }

    @Test
    fun mergeSettingsWithNullRemoteSchedulesPushAndNeverMutatesLocalSecrets() {
        val local = AppSettings(
            geminiApiKey = "AIza-KEEP-LOCAL",
            firebaseConfigOverride = FirebaseConfig(apiKey = "fb-key", projectId = "proj", appId = "app"),
            chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
        )

        val result = SyncMergeEngine.mergeSettings(local, remote = null, nowIso = nowIso)

        assertFalse(result.localChanged)
        assertTrue(result.shouldPushToRemote)
        assertEquals("AIza-KEEP-LOCAL", result.mergedLocal.geminiApiKey)
        assertEquals("proj", result.mergedLocal.firebaseConfigOverride?.projectId)
        assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, result.mergedSyncable.chatModel)
    }

    @Test
    fun mergeConversationsDeduplicatesChronologicallyRestoresLocalAudioAndPreservesVoiceLock() {
        val tarkovsky = TestFixtures.findById("andrei-tarkovsky")!!
        val stalker = tarkovsky.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = tarkovsky,
            conversationId = "conv-stalker",
            settings = AppSettings(accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC),
        )

        val localConv = Conversation(
            id = "conv-stalker",
            title = "Andrei Tarkovsky — Stalker",
            creator = tarkovsky,
            work = stalker,
            lockedVoiceProfile = lockedVoice,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.USER,
                    text = "Why does the Writer stop before the Room?",
                    createdAtEpochMs = 1_000L,
                ),
                ChatMessage(
                    id = "m2",
                    role = MessageRole.CREATOR,
                    text = "Because the Room answers what lies beneath our self-deception.",
                    createdAtEpochMs = 2_000L,
                    localAudioPath = "/data/user/0/com.frgorp.memories/files/audio_cache/conv-stalker/m2.wav",
                    voiceSignature = lockedVoice.signature(),
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-29T11:00:00Z",
        )

        // Remote has an additional message m3, attempted voice tamper (must NOT override locked base!),
        // and no localAudioPath on m2 (plus an extraneous remote localAudioPath on m3 that must be stripped).
        val remoteConv = localConv.copy(
            lockedVoiceProfile = lockedVoice.copy(
                prebuiltVoiceName = "Puck", // Attempted drift — must stay locked to local base!
                voiceSeed = 99999,
                designedVoiceId = "voice_remote_designed",
                designedVoiceExpiresAtIso = "2027-01-01T00:00:00Z",
            ),
            messages = listOf(
                localConv.messages[0],
                localConv.messages[1].copy(localAudioPath = null),
                ChatMessage(
                    id = "m3",
                    role = MessageRole.USER,
                    text = "What about the dog following them?",
                    createdAtEpochMs = 3_000L,
                    localAudioPath = "/other-device/should-not-leak.wav",
                ),
            ),
            updatedAtEpochMs = 3_000L,
            updatedAtIso = "2026-12-29T11:05:00Z",
        )

        val result = SyncMergeEngine.mergeConversations(
            local = listOf(localConv),
            remote = listOf(remoteConv),
        )

        assertTrue(result.localChanged)
        assertEquals(1, result.mergedLocal.size)
        val merged = result.mergedLocal.single()

        // Messages deduplicated & ordered chronologically
        assertEquals(listOf("m1", "m2", "m3"), merged.messages.map { it.id })
        // Local device audio path restored on m2; remote device path stripped on m3
        assertEquals(
            "/data/user/0/com.frgorp.memories/files/audio_cache/conv-stalker/m2.wav",
            merged.messages[1].localAudioPath,
        )
        assertNull(merged.messages[2].localAudioPath)

        // Locked voice profile invariants preserved, while mutable designedVoiceId synced from newer copy
        assertEquals(lockedVoice.prebuiltVoiceName, merged.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(lockedVoice.voiceSeed, merged.lockedVoiceProfile.voiceSeed)
        assertEquals(lockedVoice.accentDirective, merged.lockedVoiceProfile.accentDirective)
        assertEquals("voice_remote_designed", merged.lockedVoiceProfile.designedVoiceId)

        // Cloud payload strictly strips all localAudioPath entries
        val cloudCopy = result.sanitizedForCloud.single()
        assertTrue(cloudCopy.messages.all { it.localAudioPath == null })
    }

    @Test
    fun mergeSavedReferencesDeduplicatesByIdAndKeepsNewerTimestamp() {
        val localOlder = SavedReference(
            id = "ref-1",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book IV, §3",
                excerptOrPlotline = "Old note",
            ),
            savedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-29T10:00:00Z",
        )
        val remoteNewer = localOlder.copy(
            reference = localOlder.reference.copy(excerptOrPlotline = "Updated retreat within note"),
            savedAtEpochMs = 1_500L,
            updatedAtIso = "2026-12-29T10:30:00Z",
        )
        val localOnlyMovie = SavedReference(
            id = "ref-2",
            creatorId = "akira-kurosawa",
            creatorName = "Akira Kurosawa",
            workType = WorkType.MOVIE,
            reference = ContextReference(
                workType = WorkType.MOVIE,
                workTitle = "Rashomon",
                sectionOrScene = "Forest clearing testimony",
                pageOrTimestamp = "00:24:10",
            ),
            savedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-29T11:00:00Z",
        )

        val merged = SyncMergeEngine.mergeSavedReferences(
            local = listOf(localOlder, localOnlyMovie),
            remote = listOf(remoteNewer),
        )

        assertEquals(2, merged.size)
        assertEquals("ref-2", merged[0].id)
        assertEquals("ref-1", merged[1].id)
        assertEquals("Updated retreat within note", merged[1].reference.excerptOrPlotline)
    }

    @Test
    fun mergeSavedReferencesUsesUpdatedAtIsoWithCreatedFallbackAndPreservesIsbn() {
        // Local note has blank updatedAtIso (falls back to savedAtEpochMs = 2026-12-29T10:00:00Z)
        val createdMs = java.time.Instant.parse("2026-12-29T10:00:00Z").toEpochMilli()
        val localUnedited = SavedReference(
            id = "note-isbn-1",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book II, §1",
                readerQuestionContext = "Initial reflection",
            ),
            savedAtEpochMs = createdMs,
            updatedAtIso = "",
            isbn = "9780812968255",
        )
        // Remote edited the note later while keeping the original savedAtEpochMs
        val remoteEdited = localUnedited.copy(
            reference = localUnedited.reference.copy(readerQuestionContext = "Updated reflection after reread"),
            updatedAtIso = "2026-12-29T11:15:00Z",
        )

        val result = SyncMergeEngine.mergeSavedReferencesDetailed(
            local = listOf(localUnedited),
            remote = listOf(remoteEdited),
        )

        assertTrue(result.localChanged)
        assertTrue(result.referencesToPush.isEmpty())
        val winner = result.merged.single()
        assertEquals("Updated reflection after reread", winner.reference.readerQuestionContext)
        assertEquals("2026-12-29T11:15:00Z", winner.updatedAtIso)
        assertEquals("9780812968255", winner.isbn)
    }

    @Test
    fun chunkForWriteBatchSplitsLargeBatchesAt450OpsLimit() {
        assertTrue(SyncMergeEngine.chunkForWriteBatch(emptyList<Int>()).isEmpty())

        val items = (1..1_000).toList()
        val chunks = SyncMergeEngine.chunkForWriteBatch(items)

        assertEquals(3, chunks.size)
        assertEquals(450, chunks[0].size)
        assertEquals(450, chunks[1].size)
        assertEquals(100, chunks[2].size)
        assertEquals(items, chunks.flatten())
    }

    @Test
    fun stampUpdatedSettingsOnlyStampsModifiedSyncableKeys() {
        val initial = AppSettings(geminiApiKey = "old-key")

        // Modifying local-only secret must NOT create sync timestamps
        val keyOnly = SyncMergeEngine.stampUpdatedSettings(
            prev = initial,
            next = initial.copy(geminiApiKey = "new-key"),
            nowIso = nowIso,
        )
        assertTrue(keyOnly.settingUpdatedAt.isEmpty())
        assertNull(keyOnly.settingsUpdatedAt)

        // Modifying chatModel stamps ONLY chatModel + settingsUpdatedAt
        val modelChanged = SyncMergeEngine.stampUpdatedSettings(
            prev = keyOnly,
            next = keyOnly.copy(chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL),
            nowIso = nowIso,
        )
        assertEquals(setOf(SyncableSettings.Keys.CHAT_MODEL), modelChanged.settingUpdatedAt.keys)
        assertEquals(nowIso, modelChanged.settingUpdatedAt[SyncableSettings.Keys.CHAT_MODEL])
        assertEquals(nowIso, modelChanged.settingsUpdatedAt)
        assertNotNull(modelChanged.settingsUpdatedAt)
    }

    @Test
    fun mergeConversationsPreservesLockedTranslatorVoiceBaseFieldsWhileSyncingDesignId() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysWork = TestFixtures.findBookByIsbn("9780812968255")!!.work
        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-merge-trans", settings)
        val localTranslatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = haysWork,
            authorVoice = authorVoice,
            settings = settings,
            conversationId = "conv-merge-trans",
        )!!

        val localConv = Conversation(
            id = "conv-merge-trans",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = haysWork,
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = localTranslatorVoice,
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.CREATOR,
                    text = "Original Greek uses hegemonikon.",
                    createdAtEpochMs = 1_000L,
                    localAudioPath = "/cache/m1.wav",
                    speakerPerspective = SpeakerPerspective.TRANSLATOR,
                    speakerDisplayName = "Gregory Hays",
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-29T10:00:00Z",
        )

        val remoteConv = localConv.sanitizedForCloud().copy(
            lockedTranslatorVoiceProfile = localTranslatorVoice.copy(
                prebuiltVoiceName = "Fenrir", // Attempted drift must NOT overwrite locked base voice
                voiceSeed = 999_999,
                designedVoiceId = "voice_trans_remote_1",
                designedVoiceExpiresAtIso = "2027-04-01T00:00:00Z",
            ),
            activeSpeakerPerspective = SpeakerPerspective.TRANSLATOR,
            updatedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-29T11:00:00Z",
        )

        val result = SyncMergeEngine.mergeConversations(
            local = listOf(localConv),
            remote = listOf(remoteConv),
        )

        val merged = result.mergedLocal.single()
        val mergedTranslator = merged.lockedTranslatorVoiceProfile!!
        assertEquals(localTranslatorVoice.prebuiltVoiceName, mergedTranslator.prebuiltVoiceName)
        assertEquals(localTranslatorVoice.voiceSeed, mergedTranslator.voiceSeed)
        assertEquals(localTranslatorVoice.accentDirective, mergedTranslator.accentDirective)
        assertEquals("voice_trans_remote_1", mergedTranslator.designedVoiceId)
        assertEquals(SpeakerPerspective.TRANSLATOR, merged.activeSpeakerPerspective)
        assertEquals("/cache/m1.wav", merged.messages.single().localAudioPath)
        assertEquals("Gregory Hays", merged.messages.single().speakerDisplayName)
    }

    @Test
    fun mergeSettingsResolvesLanguageModesAndPerBookOverridesWithClockDriftGuard() {
        val local = AppSettings(
            geminiApiKey = "AIza-SECRET-LOCAL",
            defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
            preferredExplanationLanguageCode = "en-US",
            perBookLanguageOverrides = mapOf(
                "isbn:9780140455489" to ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            ),
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE to "2026-12-29T11:50:00Z", // older than remote
                SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE to "2026-12-29T11:58:00Z", // newer than remote
                SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES to "2026-12-29T11:55:00Z", // remote is future-drifted -> local wins
            ),
            settingsUpdatedAt = "2026-12-29T11:58:00Z",
        )
        val remote = SyncableSettings(
            defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            preferredExplanationLanguageCode = "fr-FR",
            perBookLanguageOverrides = mapOf(
                "isbn:9780140455489" to ResponseLanguageMode.EXPLANATION_LANGUAGE,
            ),
            settingUpdatedAt = mapOf(
                SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE to "2026-12-29T11:59:00Z", // valid newer -> remote wins
                SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE to "2026-12-29T11:40:00Z", // older -> local wins
                SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES to "2026-12-29T12:15:00Z", // +15m drift -> rejected!
            ),
            settingsUpdatedAt = "2026-12-29T12:15:00Z",
        )

        val result = SyncMergeEngine.mergeSettings(local, remote, nowIso)

        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, result.mergedLocal.defaultResponseLanguageMode)
        assertEquals("en-US", result.mergedLocal.preferredExplanationLanguageCode)
        assertEquals(
            mapOf("isbn:9780140455489" to ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
            result.mergedLocal.perBookLanguageOverrides,
        )
        assertEquals("AIza-SECRET-LOCAL", result.mergedLocal.geminiApiKey)
        assertTrue(SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE in result.remoteWinningKeys)
        assertTrue(SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE in result.localWinningKeys)
        assertTrue(SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES in result.localWinningKeys)
        assertTrue(result.shouldPushToRemote)
    }

    @Test
    fun mergeConversationsMergesResponseLanguageOverrideByRecencyWhileLockingVoice() {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "conv-luxun-merge", AppSettings())

        val localConv = Conversation(
            id = "conv-luxun-merge",
            title = "Lu Xun — Ah-Q",
            creator = luXun,
            work = ahQ,
            lockedVoiceProfile = lockedVoice,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-29T11:00:00Z",
            responseLanguageOverride = ResponseLanguageMode.EXPLANATION_LANGUAGE,
        )
        val remoteNewer = localConv.copy(
            lockedVoiceProfile = lockedVoice.copy(prebuiltVoiceName = "Fenrir", voiceSeed = 12345),
            updatedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-29T11:10:00Z",
            responseLanguageOverride = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
        )

        val merged = SyncMergeEngine.mergeConversations(listOf(localConv), listOf(remoteNewer)).mergedLocal.single()
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, merged.responseLanguageOverride)
        assertEquals(lockedVoice.prebuiltVoiceName, merged.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(lockedVoice.voiceSeed, merged.lockedVoiceProfile.voiceSeed)
    }

    @Test
    fun mergeConversationsPreservesBookClubImmutableParticipantVoicesAndMergesSpeakerTurns() {
        val luXun = TestFixtures.findById("lu-xun")!!
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val bergman = TestFixtures.findById("ingmar-bergman")!!
        val rashomon = TestFixtures.findWorkById("rashomon")!!
        val participants = listOf(luXun, kurosawa, bergman)
        val localVoices = CuratedCatalog.resolveClubVoiceProfiles(
            participants = participants,
            settings = AppSettings(),
            conversationId = "club-merge-1",
        )

        val localClub = Conversation(
            id = "club-merge-1",
            title = "East Meets North on Rashomon",
            creator = luXun,
            work = rashomon,
            lockedVoiceProfile = localVoices[luXun.id]!!,
            messages = listOf(
                ChatMessage(
                    id = "m1",
                    role = MessageRole.USER,
                    text = "Why do witnesses lie about themselves?",
                    createdAtEpochMs = 1_000L,
                ),
                ChatMessage(
                    id = "m2",
                    role = MessageRole.CREATOR,
                    text = "Self-deception turns defeat into spiritual victory.",
                    createdAtEpochMs = 2_000L,
                    localAudioPath = "/cache/club-merge-1/m2.wav",
                    voiceSignature = localVoices[luXun.id]!!.signature(),
                    speakerDisplayName = luXun.name,
                    speakerCreatorId = luXun.id,
                ),
            ),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-30T02:00:00Z",
            clubParticipants = participants,
            lockedParticipantVoiceProfiles = localVoices,
            activeClubSpeakerId = null,
        )

        // Remote is newer, attempts to mutate locked base voice fields (MUST be ignored!),
        // updates Kurosawa's mutable designedVoiceId, switches activeClubSpeakerId to Bergman,
        // and adds Kurosawa's reply m3.
        val tamperedVoices = localVoices.mapValues { (id, profile) ->
            if (id == kurosawa.id) {
                profile.copy(
                    prebuiltVoiceName = "Fenrir", // Attempted base voice tamper!
                    voiceSeed = 888_888, // Attempted seed tamper!
                    designedVoiceId = "voice_kurosawa_remote_38",
                    designedVoiceExpiresAtIso = "2027-07-01T00:00:00Z",
                )
            } else {
                profile.copy(prebuiltVoiceName = "Zephyr", voiceSeed = 777_777)
            }
        }
        val remoteClub = localClub.sanitizedForCloud().copy(
            lockedVoiceProfile = tamperedVoices[luXun.id]!!,
            lockedParticipantVoiceProfiles = tamperedVoices,
            activeClubSpeakerId = bergman.id,
            messages = listOf(
                localClub.messages[0],
                localClub.messages[1].copy(localAudioPath = null, speakerCreatorId = null),
                ChatMessage(
                    id = "m3",
                    role = MessageRole.CREATOR,
                    text = "Human beings cannot look directly at their own vanity.",
                    createdAtEpochMs = 3_000L,
                    localAudioPath = "/other-device/m3.wav",
                    speakerDisplayName = kurosawa.name,
                    speakerCreatorId = kurosawa.id,
                ),
            ),
            updatedAtEpochMs = 3_000L,
            updatedAtIso = "2026-12-30T02:05:00Z",
        )

        val result = SyncMergeEngine.mergeConversations(
            local = listOf(localClub),
            remote = listOf(remoteClub),
        )

        assertTrue(result.localChanged)
        val merged = result.mergedLocal.single()
        assertTrue(merged.isBookClub)
        assertEquals(listOf(luXun.id, kurosawa.id, bergman.id), merged.clubParticipants.map { it.id })
        assertEquals(bergman.id, merged.activeClubSpeakerId)

        // Every participant's immutable base voice fields stayed strictly locked to local!
        for (participant in participants) {
            val expectedBase = localVoices[participant.id]!!
            val actual = merged.voiceProfileForParticipant(participant.id)
            assertEquals(expectedBase.prebuiltVoiceName, actual.prebuiltVoiceName)
            assertEquals(expectedBase.voiceSeed, actual.voiceSeed)
            assertEquals(expectedBase.accentDirective, actual.accentDirective)
            assertEquals(expectedBase.ttsModel, actual.ttsModel)
        }
        // Mutable designedVoiceId synced cleanly from newer remote copy
        assertEquals("voice_kurosawa_remote_38", merged.voiceProfileForParticipant(kurosawa.id).designedVoiceId)

        // Multi-speaker messages merged chronologically with speakerCreatorId & local audio restored
        assertEquals(listOf("m1", "m2", "m3"), merged.messages.map { it.id })
        assertEquals(luXun.id, merged.messages[1].speakerCreatorId)
        assertEquals("/cache/club-merge-1/m2.wav", merged.messages[1].localAudioPath)
        assertEquals(kurosawa.id, merged.messages[2].speakerCreatorId)
        assertNull(merged.messages[2].localAudioPath)

        // Cloud payload strictly strips all localAudioPath entries and passes zero-PII codec check
        val cloudCopy = result.sanitizedForCloud.single()
        assertTrue(cloudCopy.messages.all { it.localAudioPath == null })
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(FirestoreCodec.toFirestoreMap(cloudCopy)))
    }

    @Test
    fun mergeConversationsRespectsDeletionTombstonesAndAllowsNewerRecreationToWin() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-stale", AppSettings())
        val deleteMs = java.time.Instant.parse("2026-12-30T10:00:00Z").toEpochMilli()

        val staleRemote = Conversation(
            id = "conv-stale",
            title = "Deleted locally",
            creator = marcus,
            work = meditations,
            lockedVoiceProfile = voice,
            createdAtEpochMs = deleteMs - 60_000L,
            updatedAtEpochMs = deleteMs - 10_000L,
            updatedAtIso = "2026-12-30T09:59:50Z",
        )
        val equalTimestampRemote = staleRemote.copy(
            id = "conv-equal",
            updatedAtEpochMs = deleteMs,
            updatedAtIso = "2026-12-30T10:00:00Z",
        )
        val recreatedRemote = staleRemote.copy(
            id = "conv-recreated",
            title = "Re-created after delete",
            createdAtEpochMs = deleteMs + 5_000L,
            updatedAtEpochMs = deleteMs + 5_000L,
            updatedAtIso = "2026-12-30T10:00:05Z",
        )

        val result = SyncMergeEngine.mergeConversations(
            local = emptyList(),
            remote = listOf(staleRemote, equalTimestampRemote, recreatedRemote),
            deletedTombstones = mapOf(
                "conv-stale" to deleteMs,
                "conv-equal" to deleteMs,
                "conv-recreated" to deleteMs,
            ),
        )

        assertEquals(listOf("conv-recreated"), result.mergedLocal.map { it.id })
        assertEquals(setOf("conv-stale", "conv-equal"), result.conversationIdsToDeleteRemotely.toSet())
        assertEquals(setOf("conv-recreated"), result.tombstonesToClear)
        assertTrue(result.conversationsToPush.isEmpty())
        assertTrue(result.localChanged)
    }

    @Test
    fun mergeSavedReferencesRespectsDeletionTombstonesAndAllowsNewerRecreationToWin() {
        val deleteMs = java.time.Instant.parse("2026-12-30T10:00:00Z").toEpochMilli()
        val staleRef = SavedReference(
            id = "ref-stale",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(workType = WorkType.BOOK, workTitle = "Meditations"),
            savedAtEpochMs = deleteMs - 30_000L,
            updatedAtIso = "2026-12-30T09:59:30Z",
        )
        val recreatedRef = staleRef.copy(
            id = "ref-recreated",
            savedAtEpochMs = deleteMs + 10_000L,
            updatedAtIso = "2026-12-30T10:00:10Z",
        )

        val result = SyncMergeEngine.mergeSavedReferencesDetailed(
            local = emptyList(),
            remote = listOf(staleRef, recreatedRef),
            deletedTombstones = mapOf(
                "ref-stale" to deleteMs,
                "ref-recreated" to deleteMs,
            ),
        )

        assertEquals(listOf("ref-recreated"), result.merged.map { it.id })
        assertEquals(listOf("ref-stale"), result.referenceIdsToDeleteRemotely)
        assertEquals(setOf("ref-recreated"), result.tombstonesToClear)
        assertTrue(result.referencesToPush.isEmpty())
        assertTrue(result.localChanged)
    }
}
