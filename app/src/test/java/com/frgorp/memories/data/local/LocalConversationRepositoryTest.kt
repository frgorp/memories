package com.frgorp.memories.data.local

import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class LocalConversationRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsConversationsMessagesVoiceDesignAndReferencesAcrossReInstantiation() = runTest {
        val dir = tempFolder.newFolder("memories_store")
        var now = Instant.parse("2026-12-29T10:00:00Z")

        val repo1 = LocalConversationRepository(storageDir = dir, clock = { now })
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = kurosawa,
            conversationId = "conv-kurosawa-1",
            settings = AppSettings(),
        )

        val created = repo1.createConversation(
            creator = kurosawa,
            work = rashomon,
            lockedVoiceProfile = lockedVoice,
            conversationId = "conv-kurosawa-1",
        )
        assertEquals("conv-kurosawa-1", created.id)
        assertEquals("conv-kurosawa-1", repo1.observeConversation("conv-kurosawa-1").first()?.id)

        // Append user + creator messages
        now = Instant.parse("2026-12-29T10:01:00Z")
        repo1.appendMessage(
            conversationId = "conv-kurosawa-1",
            message = ChatMessage(
                id = "m1",
                role = MessageRole.USER,
                text = "Why do the testimonies contradict one another?",
                createdAtEpochMs = now.toEpochMilli(),
            ),
        )

        now = Instant.parse("2026-12-29T10:02:00Z")
        repo1.appendMessage(
            conversationId = "conv-kurosawa-1",
            message = ChatMessage(
                id = "m2",
                role = MessageRole.CREATOR,
                text = "Human beings cannot be honest with themselves about themselves.",
                createdAtEpochMs = now.toEpochMilli(),
            ),
        )

        // Update local audio path & voice signature
        val signature = lockedVoice.signature()
        repo1.updateMessageAudioPath(
            conversationId = "conv-kurosawa-1",
            messageId = "m2",
            localAudioPath = "/cache/conv-kurosawa-1/m2.wav",
            voiceSignature = signature,
        )

        // Pin active movie scene reference
        val sceneRef = ContextReference(
            workType = WorkType.MOVIE,
            workTitle = "Rashomon",
            sectionOrScene = "Rain gate shelter",
            pageOrTimestamp = "00:05:12",
            excerptOrPlotline = "Woodcutter and priest debate human truth.",
        )
        now = Instant.parse("2026-12-29T10:03:00Z")
        repo1.updateActiveReference("conv-kurosawa-1", sceneRef)

        // Set and then clear optional Gemini 3.8 prompted voice design without mutating base lock
        now = Instant.parse("2026-12-29T10:04:00Z")
        repo1.updateLockedVoiceProfileDesign(
            conversationId = "conv-kurosawa-1",
            designedVoiceId = "voice_kurosawa_custom",
            expiresAtIso = "2027-01-15T00:00:00Z",
        )
        assertEquals(
            "voice_kurosawa_custom",
            repo1.conversations.value.single().lockedVoiceProfile.designedVoiceId,
        )

        now = Instant.parse("2026-12-29T10:05:00Z")
        repo1.updateLockedVoiceProfileDesign(
            conversationId = "conv-kurosawa-1",
            designedVoiceId = null,
            expiresAtIso = null,
        )

        // Save a reference
        val savedRef = SavedReference(
            id = "ref-rashomon-1",
            creatorId = kurosawa.id,
            creatorName = kurosawa.name,
            workType = WorkType.MOVIE,
            reference = sceneRef,
            savedAtEpochMs = now.toEpochMilli(),
            updatedAtIso = now.toString(),
        )
        repo1.saveReference(savedRef)

        // Re-instantiate repository from the same directory to verify atomic disk persistence
        val repo2 = LocalConversationRepository(storageDir = dir, clock = { now })
        assertEquals(1, repo2.conversations.value.size)
        val reloaded = repo2.conversations.value.single()
        assertEquals(2, reloaded.messages.size)
        assertEquals("/cache/conv-kurosawa-1/m2.wav", reloaded.messages[1].localAudioPath)
        assertEquals(signature, reloaded.messages[1].voiceSignature)
        assertEquals(sceneRef, reloaded.work.activeReference)

        // Locked voice design was cleared while base immutable voice fields stayed intact
        assertNull(reloaded.lockedVoiceProfile.designedVoiceId)
        assertNull(reloaded.lockedVoiceProfile.designedVoiceExpiresAtIso)
        assertEquals(lockedVoice.prebuiltVoiceName, reloaded.lockedVoiceProfile.prebuiltVoiceName)
        assertEquals(lockedVoice.voiceSeed, reloaded.lockedVoiceProfile.voiceSeed)
        assertEquals(lockedVoice.accentDirective, reloaded.lockedVoiceProfile.accentDirective)
        assertEquals(lockedVoice.ttsModel, reloaded.lockedVoiceProfile.ttsModel)

        assertEquals(1, repo2.savedReferences.value.size)
        assertEquals("ref-rashomon-1", repo2.savedReferences.value.single().id)

        // Verify delete operations persist across restart
        repo2.deleteSavedReference("ref-rashomon-1")
        repo2.deleteConversation("conv-kurosawa-1")
        val repo3 = LocalConversationRepository(storageDir = dir, clock = { now })
        assertTrue(repo3.conversations.value.isEmpty())
        assertTrue(repo3.savedReferences.value.isEmpty())
    }

    @Test
    fun upsertFromCloudPreservesLocalAudioPathsAndMergesRemoteMessages() = runTest {
        val dir = tempFolder.newFolder("memories_cloud_upsert")
        val now = Instant.parse("2026-12-29T12:00:00Z")
        val repo = LocalConversationRepository(storageDir = dir, clock = { now })

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-marcus", AppSettings())

        val created = repo.createConversation(marcus, meditations, lockedVoice, conversationId = "conv-marcus")
        val m1 = ChatMessage(
            id = "m1",
            role = MessageRole.CREATOR,
            text = "You have power over your mind—not outside events.",
            createdAtEpochMs = 10_000L,
        )
        repo.appendMessage("conv-marcus", m1)
        repo.updateMessageAudioPath(
            conversationId = "conv-marcus",
            messageId = "m1",
            localAudioPath = "/data/user/0/com.frgorp.memories/files/audio_cache/conv-marcus/m1.wav",
            voiceSignature = lockedVoice.signature(),
        )

        // Cloud copy arrives with localAudioPath stripped and a new message m2 from another device
        val remoteConversation = created.copy(
            messages = listOf(
                m1.copy(localAudioPath = null),
                ChatMessage(
                    id = "m2",
                    role = MessageRole.USER,
                    text = "How do you practice this under stress?",
                    createdAtEpochMs = 20_000L,
                ),
            ),
            updatedAtEpochMs = 20_000L,
            updatedAtIso = "2026-12-29T12:05:00Z",
        )

        repo.upsertFromCloud(listOf(remoteConversation))

        val merged = repo.observeConversation("conv-marcus").first()
        assertNotNull(merged)
        assertEquals(listOf("m1", "m2"), merged!!.messages.map { it.id })
        assertEquals(
            "/data/user/0/com.frgorp.memories/files/audio_cache/conv-marcus/m1.wav",
            merged.messages[0].localAudioPath,
        )
        assertEquals(lockedVoice.signature(), merged.messages[0].voiceSignature)
        assertNull(merged.messages[1].localAudioPath)

        // Also verify upsertReferencesFromCloud persists
        val remoteRef = SavedReference(
            id = "ref-cloud-1",
            creatorId = marcus.id,
            creatorName = marcus.name,
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book VI, §50",
            ),
            savedAtEpochMs = 25_000L,
            updatedAtIso = "2026-12-29T12:06:00Z",
        )
        repo.upsertReferencesFromCloud(listOf(remoteRef))

        val reloaded = LocalConversationRepository(storageDir = dir, clock = { now })
        assertEquals(2, reloaded.conversations.value.single().messages.size)
        assertEquals(
            "/data/user/0/com.frgorp.memories/files/audio_cache/conv-marcus/m1.wav",
            reloaded.conversations.value.single().messages[0].localAudioPath,
        )
        assertEquals("ref-cloud-1", reloaded.savedReferences.value.single().id)
    }

    @Test
    fun updateSavedReferenceStampsUpdatedAtIsoPreservesIsbnAndPersistsAcrossRestart() = runTest {
        val dir = tempFolder.newFolder("memories_notes_crud")
        var now = Instant.parse("2026-12-30T00:00:00Z")
        val repo = LocalConversationRepository(storageDir = dir, clock = { now })

        val original = SavedReference(
            id = "note-1",
            creatorId = "marcus-aurelius",
            creatorName = "Marcus Aurelius",
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book IV, §3",
                readerQuestionContext = "First draft note",
            ),
            savedAtEpochMs = now.toEpochMilli(),
            isbn = "9780812968255",
        )
        repo.saveReference(original)
        assertEquals("2026-12-30T00:00:00Z", repo.savedReferences.value.single().updatedAtIso)

        now = Instant.parse("2026-12-30T00:15:00Z")
        repo.updateSavedReference(
            original.copy(
                reference = original.reference.copy(readerQuestionContext = "Revised reflection on inward retreat"),
            ),
        )

        val updated = repo.savedReferences.value.single()
        assertEquals(Instant.parse("2026-12-30T00:00:00Z").toEpochMilli(), updated.savedAtEpochMs)
        assertEquals("2026-12-30T00:15:00Z", updated.updatedAtIso)
        assertEquals("9780812968255", updated.isbn)
        assertEquals("Revised reflection on inward retreat", updated.reference.readerQuestionContext)

        val reloaded = LocalConversationRepository(storageDir = dir, clock = { now })
        assertEquals(updated, reloaded.savedReferences.value.single())
    }

    @Test
    fun updateResponseLanguageOverridePersistsAndClearsAcrossRestart() = runTest {
        val dir = tempFolder.newFolder("memories_conv_lang_override")
        var now = Instant.parse("2026-12-30T01:00:00Z")
        val repo = LocalConversationRepository(storageDir = dir, clock = { now })

        val luXun = CuratedCatalog.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "conv-luxun-lang", AppSettings())

        repo.createConversation(
            creator = luXun,
            work = ahQ,
            lockedVoiceProfile = lockedVoice,
            conversationId = "conv-luxun-lang",
        )
        assertNull(repo.conversations.value.single().responseLanguageOverride)

        now = Instant.parse("2026-12-30T01:05:00Z")
        repo.updateResponseLanguageOverride("conv-luxun-lang", ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
        assertEquals(
            ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            repo.conversations.value.single().responseLanguageOverride,
        )

        val reloaded1 = LocalConversationRepository(storageDir = dir, clock = { now })
        assertEquals(
            ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            reloaded1.conversations.value.single().responseLanguageOverride,
        )

        now = Instant.parse("2026-12-30T01:10:00Z")
        reloaded1.updateResponseLanguageOverride("conv-luxun-lang", null)
        assertNull(reloaded1.conversations.value.single().responseLanguageOverride)

        val reloaded2 = LocalConversationRepository(storageDir = dir, clock = { now })
        assertNull(reloaded2.conversations.value.single().responseLanguageOverride)
    }

    @Test
    fun bookClubCrudPersistsParticipantsLockedVoicesActiveSpeakerAndDesignsAcrossRestart() = runTest {
        val dir = tempFolder.newFolder("memories_book_club_crud")
        var now = Instant.parse("2026-12-30T02:00:00Z")
        val repo1 = LocalConversationRepository(storageDir = dir, clock = { now })

        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val seneca = CuratedCatalog.findById("seneca-the-younger")!!
        val dostoevsky = CuratedCatalog.findById("fyodor-dostoevsky")!!
        val meditations = CuratedCatalog.findWorkById("meditations-hays")!!
        val participants = listOf(marcus, seneca, dostoevsky)
        val voices = CuratedCatalog.resolveClubVoiceProfiles(
            participants = participants,
            settings = AppSettings(),
            conversationId = "club-stoic-1",
        )

        val created = repo1.createBookClubConversation(
            work = meditations,
            participants = participants,
            lockedParticipantVoiceProfiles = voices,
            title = "Stoicism Meets St. Petersburg",
            conversationId = "club-stoic-1",
        )
        assertTrue(created.isBookClub)
        assertEquals(marcus.id, created.creator.id)
        assertEquals(voices[marcus.id], created.lockedVoiceProfile)
        assertEquals(3, created.clubParticipants.size)
        assertEquals(3, created.lockedParticipantVoiceProfiles.size)
        assertNull(created.activeClubSpeakerId)

        // Direct next turn to Seneca; unknown ID should be safely ignored
        now = Instant.parse("2026-12-30T02:01:00Z")
        repo1.updateActiveClubSpeaker("club-stoic-1", "seneca-the-younger")
        assertEquals("seneca-the-younger", repo1.conversations.value.single().activeClubSpeakerId)

        repo1.updateActiveClubSpeaker("club-stoic-1", "not-at-this-table")
        assertEquals("seneca-the-younger", repo1.conversations.value.single().activeClubSpeakerId)

        // Append attributed club messages
        now = Instant.parse("2026-12-30T02:02:00Z")
        repo1.appendMessage(
            conversationId = "club-stoic-1",
            message = ChatMessage(
                id = "club-m1",
                role = MessageRole.CREATOR,
                text = "Time is the one possession we squander most lightly.",
                createdAtEpochMs = now.toEpochMilli(),
                speakerDisplayName = seneca.name,
                speakerCreatorId = seneca.id,
            ),
        )

        // Set and clear Gemini 3.8 prompted design ID on both non-lead (Seneca) and lead (Marcus)
        now = Instant.parse("2026-12-30T02:03:00Z")
        repo1.updateLockedParticipantVoiceProfileDesign(
            conversationId = "club-stoic-1",
            creatorId = seneca.id,
            designedVoiceId = "voice_seneca_38",
            expiresAtIso = "2027-05-01T00:00:00Z",
        )
        repo1.updateLockedParticipantVoiceProfileDesign(
            conversationId = "club-stoic-1",
            creatorId = marcus.id,
            designedVoiceId = "voice_marcus_38",
            expiresAtIso = "2027-05-01T00:00:00Z",
        )
        val afterSet = repo1.conversations.value.single()
        assertEquals("voice_seneca_38", afterSet.voiceProfileForParticipant(seneca.id).designedVoiceId)
        assertEquals("voice_marcus_38", afterSet.voiceProfileForParticipant(marcus.id).designedVoiceId)
        assertEquals("voice_marcus_38", afterSet.lockedVoiceProfile.designedVoiceId)

        // Clear Seneca's designedVoiceId while keeping base immutable fields untouched
        now = Instant.parse("2026-12-30T02:04:00Z")
        repo1.updateLockedParticipantVoiceProfileDesign(
            conversationId = "club-stoic-1",
            creatorId = seneca.id,
            designedVoiceId = null,
            expiresAtIso = null,
        )

        // Re-instantiate repository from disk to verify full atomic persistence
        val repo2 = LocalConversationRepository(storageDir = dir, clock = { now })
        val reloaded = repo2.conversations.value.single()
        assertTrue(reloaded.isBookClub)
        assertEquals(listOf(marcus.id, seneca.id, dostoevsky.id), reloaded.clubParticipants.map { it.id })
        assertEquals("seneca-the-younger", reloaded.activeClubSpeakerId)
        assertEquals("seneca-the-younger", reloaded.messages.single().speakerCreatorId)

        val reloadedSenecaVoice = reloaded.voiceProfileForParticipant(seneca.id)
        assertNull(reloadedSenecaVoice.designedVoiceId)
        assertNull(reloadedSenecaVoice.designedVoiceExpiresAtIso)
        assertEquals(voices[seneca.id]!!.prebuiltVoiceName, reloadedSenecaVoice.prebuiltVoiceName)
        assertEquals(voices[seneca.id]!!.voiceSeed, reloadedSenecaVoice.voiceSeed)
        assertEquals(voices[seneca.id]!!.accentDirective, reloadedSenecaVoice.accentDirective)
        assertEquals("voice_marcus_38", reloaded.voiceProfileForParticipant(marcus.id).designedVoiceId)

        // Reset back to All at Table (null)
        now = Instant.parse("2026-12-30T02:05:00Z")
        repo2.updateActiveClubSpeaker("club-stoic-1", null)
        val repo3 = LocalConversationRepository(storageDir = dir, clock = { now })
        assertNull(repo3.conversations.value.single().activeClubSpeakerId)
    }
}
