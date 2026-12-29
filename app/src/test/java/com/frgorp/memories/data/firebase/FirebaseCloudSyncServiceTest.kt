package com.frgorp.memories.data.firebase

import com.frgorp.memories.data.local.LocalConversationRepository
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class FirebaseCloudSyncServiceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validConfig = FirebaseConfig(
        apiKey = "fake-firebase-api-key",
        projectId = "memories-test-proj",
        appId = "1:123456:android:abcdef",
        googleWebClientId = "123456-web.apps.googleusercontent.com",
    )

    @Test
    fun unconfiguredFirebaseDegradesGracefullyWithoutCrashing() = runTest {
        val backend = FakeCloudSyncBackend()
        val settingsRepo = FakeSettingsRepository(
            initial = AppSettings(geminiApiKey = "AIza-LOCAL-ONLY"),
            defaultFirebaseConfig = FirebaseConfig(),
        )
        val convRepo = LocalConversationRepository(tempFolder.newFolder("store-disabled"))
        val service = FirebaseCloudSyncService(
            backend = backend,
            settingsRepository = settingsRepo,
            conversationRepository = convRepo,
            initialConfig = FirebaseConfig(),
            clock = { Instant.parse("2026-12-29T12:00:00Z") },
        )

        assertFalse(service.isConfigured)
        assertEquals(SyncStatus.Disabled, service.syncStatus.value)
        assertNull(service.authUser.value)

        val googleResult = service.signInWithGoogleIdToken("token-123")
        assertTrue(googleResult.isFailure)
        assertTrue(googleResult.exceptionOrNull() is MemoriesException.FirebaseNotConfigured)

        val anonResult = service.signInAnonymously()
        assertTrue(anonResult.isFailure)
        assertTrue(anonResult.exceptionOrNull() is MemoriesException.FirebaseNotConfigured)

        // Sync calls degrade cleanly to local-only success without writing to cloud
        assertTrue(service.syncAll().isSuccess)
        assertEquals(SyncStatus.Disabled, service.syncStatus.value)
    }

    @Test
    fun syncAllMergesSettingsConversationsAndReferencesWhileProtectingSecretsAndLocalAudio() = runTest {
        val now = Instant.parse("2026-12-29T12:00:00Z")
        val backend = FakeCloudSyncBackend()

        // Seed remote Firestore with a newer TTS model, a remote conversation message, and a remote reference
        backend.remotePreferences["uid-google-1"] = FirestoreCodec.toFirestoreMap(
            SyncableSettings(
                chatModel = GeminiModels.DEFAULT_CHAT_MODEL,
                ttsModel = GeminiModels.STUDIO_TTS_MODEL,
                settingUpdatedAt = mapOf(
                    SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T11:00:00Z",
                    SyncableSettings.Keys.TTS_MODEL to "2026-12-29T11:55:00Z",
                ),
                settingsUpdatedAt = "2026-12-29T11:55:00Z",
            ),
        )

        val settingsRepo = FakeSettingsRepository(
            initial = AppSettings(
                geminiApiKey = "AIza-SECRET-NEVER-UPLOAD",
                chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
                ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
                accentPolicy = AccentPolicy.SUBTLE_HINT,
                settingUpdatedAt = mapOf(
                    SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T11:58:00Z", // newer than remote
                    SyncableSettings.Keys.TTS_MODEL to "2026-12-29T11:10:00Z", // older than remote
                    SyncableSettings.Keys.ACCENT_POLICY to "2026-12-29T11:50:00Z",
                ),
                settingsUpdatedAt = "2026-12-29T11:58:00Z",
                firebaseConfigOverride = validConfig,
            ),
            defaultFirebaseConfig = validConfig,
        )

        val convRepo = LocalConversationRepository(
            storageDir = tempFolder.newFolder("store-sync"),
            clock = { now },
        )
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-1", AppSettings())
        convRepo.createConversation(marcus, meditations, lockedVoice, conversationId = "conv-1")
        convRepo.appendMessage(
            conversationId = "conv-1",
            message = ChatMessage(
                id = "m1",
                role = MessageRole.CREATOR,
                text = "Look within.",
                createdAtEpochMs = 1_000L,
                localAudioPath = "/cache/conv-1/m1.wav",
                voiceSignature = lockedVoice.signature(),
            ),
        )

        val localRef = SavedReference(
            id = "ref-local",
            creatorId = marcus.id,
            creatorName = marcus.name,
            workType = WorkType.BOOK,
            reference = ContextReference(
                workType = WorkType.BOOK,
                workTitle = "Meditations",
                sectionOrScene = "Book II, §1",
            ),
            savedAtEpochMs = 2_000L,
            updatedAtIso = "2026-12-29T11:40:00Z",
        )
        convRepo.saveReference(localRef)

        val remoteRef = SavedReference(
            id = "ref-remote",
            creatorId = "christopher-nolan",
            creatorName = "Christopher Nolan",
            workType = WorkType.MOVIE,
            reference = ContextReference(
                workType = WorkType.MOVIE,
                workTitle = "Memento",
                sectionOrScene = "Opening backwards Polaroid",
                pageOrTimestamp = "00:01:15",
            ),
            savedAtEpochMs = 3_000L,
            updatedAtIso = "2026-12-29T11:45:00Z",
        )
        backend.remoteReferences["uid-google-1"] = mutableMapOf(
            remoteRef.id to FirestoreCodec.toFirestoreMap(remoteRef),
        )

        val service = FirebaseCloudSyncService(
            backend = backend,
            settingsRepository = settingsRepo,
            conversationRepository = convRepo,
            initialConfig = validConfig,
            clock = { now },
        )

        assertTrue(service.isConfigured)
        assertEquals(SyncStatus.SignedOut, service.syncStatus.value)

        val signIn = service.signInWithGoogleIdToken("valid-google-id-token")
        assertTrue(signIn.isSuccess)
        assertEquals("uid-google-1", service.authUser.value?.uid)

        val syncResult = service.syncAll()
        assertTrue(syncResult.isSuccess)

        val status = service.syncStatus.value
        assertTrue(status is SyncStatus.Synced)
        assertEquals(now.toEpochMilli(), (status as SyncStatus.Synced).lastSyncedAtEpochMs)

        // Verify local settings merged remote TTS model while keeping local chatModel & secrets
        val mergedSettings = settingsRepo.settings.value
        assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, mergedSettings.chatModel)
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, mergedSettings.ttsModel)
        assertEquals(AccentPolicy.SUBTLE_HINT, mergedSettings.accentPolicy)
        assertEquals("AIza-SECRET-NEVER-UPLOAD", mergedSettings.geminiApiKey)
        assertEquals(validConfig, mergedSettings.firebaseConfigOverride)

        // Verify cloud preferences payload contains zero secrets and zero PII
        val uploadedPrefs = backend.remotePreferences["uid-google-1"]
        assertNotNull(uploadedPrefs)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(uploadedPrefs))
        assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, uploadedPrefs!!["chatModel"])
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, uploadedPrefs["ttsModel"])

        // Verify cloud conversation stripped localAudioPath while local retained it
        val uploadedConv = backend.remoteConversations["uid-google-1"]?.get("conv-1")
        assertNotNull(uploadedConv)
        assertFalse(FirestoreCodec.containsForbiddenCloudKey(uploadedConv))
        assertEquals(
            "/cache/conv-1/m1.wav",
            convRepo.conversations.value.single().messages.single().localAudioPath,
        )

        // Verify saved references merged bidirectionally
        assertEquals(setOf("ref-local", "ref-remote"), convRepo.savedReferences.value.map { it.id }.toSet())
        assertEquals(
            setOf("ref-local", "ref-remote"),
            backend.remoteReferences["uid-google-1"]?.keys,
        )

        // Sign out resets user & status
        service.signOut()
        assertNull(service.authUser.value)
        assertEquals(SyncStatus.SignedOut, service.syncStatus.value)
    }

    @Test
    fun reconfigureToBlankConfigDisablesSyncCleanly() = runTest {
        val backend = FakeCloudSyncBackend()
        val settingsRepo = FakeSettingsRepository(AppSettings(), validConfig)
        val convRepo = LocalConversationRepository(tempFolder.newFolder("store-reconfig"))
        val service = FirebaseCloudSyncService(
            backend = backend,
            settingsRepository = settingsRepo,
            conversationRepository = convRepo,
            initialConfig = validConfig,
        )

        assertTrue(service.isConfigured)
        assertTrue(service.signInAnonymously().isSuccess)
        assertNotNull(service.authUser.value)

        service.reconfigure(FirebaseConfig())
        assertFalse(service.isConfigured)
        assertNull(service.authUser.value)
        assertEquals(SyncStatus.Disabled, service.syncStatus.value)
    }

    @Test
    fun firebaseSyncPausedAndNetworkErrorsMapToExpectedSyncStatuses() = runTest {
        val backend = FakeCloudSyncBackend()
        val settingsRepo = FakeSettingsRepository(
            initial = AppSettings(firebaseSyncEnabled = false),
            defaultFirebaseConfig = validConfig,
        )
        val convRepo = LocalConversationRepository(tempFolder.newFolder("store-paused"))
        val service = FirebaseCloudSyncService(
            backend = backend,
            settingsRepository = settingsRepo,
            conversationRepository = convRepo,
            initialConfig = validConfig,
        )

        assertTrue(service.signInAnonymously().isSuccess)
        assertTrue(service.syncAll().isSuccess)
        assertTrue(service.syncStatus.value is SyncStatus.OfflineLocal)

        // Re-enable sync and simulate offline I/O failure
        settingsRepo.updateSettings { it.copy(firebaseSyncEnabled = true) }
        backend.failNextFetchWith = java.io.IOException("Unable to resolve host")
        val offlineRes = service.syncAll()
        assertTrue(offlineRes.isFailure)
        assertTrue(service.syncStatus.value is SyncStatus.OfflineLocal)

        // Simulate non-offline error
        backend.failNextFetchWith = IllegalStateException("Permission denied")
        val errRes = service.syncAll()
        assertTrue(errRes.isFailure)
        assertTrue(service.syncStatus.value is SyncStatus.Error)
    }

    @Test
    fun firebaseOptionsBuilderSetsExpectedFieldsWithoutSecretsInSummary() {
        val normalized = FirebaseRuntimeManager.normalizeConfig(
            FirebaseConfig(
                apiKey = "  fake-api-key  ",
                projectId = "  memories-proj  ",
                appId = "  1:123:android:xyz  ",
                storageBucket = "  memories-proj.appspot.com  ",
                messagingSenderId = "  123456789  ",
                googleWebClientId = "  web-client-id  ",
            ),
        )
        val options = FirebaseRuntimeManager.buildFirebaseOptions(normalized)
        assertEquals("fake-api-key", options.apiKey)
        assertEquals("memories-proj", options.projectId)
        assertEquals("1:123:android:xyz", options.applicationId)
        assertEquals("memories-proj.appspot.com", options.storageBucket)
        assertEquals("123456789", options.gcmSenderId)
        assertFalse(normalized.redactedSummary().contains("fake-api-key"))
    }

    private class FakeCloudSyncBackend : CloudSyncBackend {
        private var activeConfig: FirebaseConfig = FirebaseConfig()
        private var authListener: ((AuthUser?) -> Unit)? = null
        private var signedInUser: AuthUser? = null

        var failNextFetchWith: Exception? = null
        val remotePreferences = mutableMapOf<String, Map<String, Any?>>()
        val remoteConversations = mutableMapOf<String, MutableMap<String, Map<String, Any?>>>()
        val remoteReferences = mutableMapOf<String, MutableMap<String, Map<String, Any?>>>()

        override val isConfigured: Boolean
            get() = activeConfig.isConfigured

        override fun reconfigure(
            config: FirebaseConfig,
            onAuthStateChanged: (AuthUser?) -> Unit,
        ): Boolean {
            activeConfig = config
            authListener = onAuthStateChanged
            if (!config.isConfigured) {
                signedInUser = null
                return false
            }
            return true
        }

        override fun currentUser(): AuthUser? = signedInUser

        override suspend fun signInWithGoogleIdToken(idToken: String): AuthUser {
            val user = AuthUser(
                uid = "uid-google-1",
                email = "reader@example.com",
                displayName = "Reader",
                isAnonymous = false,
            )
            signedInUser = user
            authListener?.invoke(user)
            return user
        }

        override suspend fun signInAnonymously(): AuthUser {
            val user = AuthUser(uid = "uid-anon-1", isAnonymous = true)
            signedInUser = user
            authListener?.invoke(user)
            return user
        }

        override suspend fun signOut() {
            signedInUser = null
            authListener?.invoke(null)
        }

        override suspend fun fetchPreferences(uid: String): Map<String, Any?>? {
            failNextFetchWith?.let { err ->
                failNextFetchWith = null
                throw err
            }
            return remotePreferences[uid]
        }

        override suspend fun upsertPreferences(uid: String, data: Map<String, Any?>) {
            require(!FirestoreCodec.containsForbiddenCloudKey(data))
            remotePreferences[uid] = data
        }

        override suspend fun fetchConversations(uid: String): List<Map<String, Any?>> =
            remoteConversations[uid]?.values?.toList().orEmpty()

        override suspend fun upsertConversationsBatch(
            uid: String,
            items: List<Pair<String, Map<String, Any?>>>,
        ) {
            val bucket = remoteConversations.getOrPut(uid) { LinkedHashMap() }
            for ((id, data) in items) {
                require(!FirestoreCodec.containsForbiddenCloudKey(data))
                bucket[id] = data
            }
        }

        override suspend fun fetchReferences(uid: String): List<Map<String, Any?>> =
            remoteReferences[uid]?.values?.toList().orEmpty()

        override suspend fun upsertReferencesBatch(
            uid: String,
            items: List<Pair<String, Map<String, Any?>>>,
        ) {
            val bucket = remoteReferences.getOrPut(uid) { LinkedHashMap() }
            for ((id, data) in items) {
                require(!FirestoreCodec.containsForbiddenCloudKey(data))
                bucket[id] = data
            }
        }
    }

    private class FakeSettingsRepository(
        initial: AppSettings,
        private val defaultFirebaseConfig: FirebaseConfig,
    ) : SettingsRepository {
        private val _settings = MutableStateFlow(initial)
        override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

        private val _effectiveConfig = MutableStateFlow(defaultFirebaseConfig)
        override val effectiveFirebaseConfig: StateFlow<FirebaseConfig> = _effectiveConfig.asStateFlow()

        override suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
            val next = transform(_settings.value)
            _settings.value = next
            return next
        }

        override suspend fun updateGeminiApiKey(apiKey: String) {
            updateSettings { it.copy(geminiApiKey = apiKey) }
        }

        override suspend fun updateFirebaseConfigOverride(config: FirebaseConfig?) {
            updateSettings { it.copy(firebaseConfigOverride = config) }
            _effectiveConfig.value = config ?: defaultFirebaseConfig
        }

        override suspend fun mergeCloudSettings(cloudSettings: SyncableSettings): AppSettings =
            updateSettings { it.applySyncableSettings(cloudSettings) }

        override suspend fun resetToDefaults(preserveApiKey: Boolean) {
            updateSettings { AppSettings(geminiApiKey = if (preserveApiKey) it.geminiApiKey else "") }
        }
    }
}
