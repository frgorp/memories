package com.frgorp.memories.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SyncableSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class DataStoreSettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsSettingsAcrossRepositoryReInstantiationAndStampsPerFieldUtcTimestamps() = runTest {
        val storeFile = File(tempFolder.newFolder("ds-persist"), "memories_settings.preferences_pb")
        var currentTime = Instant.parse("2026-12-29T10:00:00Z")

        val buildDefaultFirebase = FirebaseConfig(
            apiKey = "build-fb-key",
            projectId = "build-project",
            appId = "1:100:android:build",
            storageBucket = "build-project.appspot.com",
            messagingSenderId = "100",
            googleWebClientId = "build-web-client.apps.googleusercontent.com",
        )

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore1 = PreferenceDataStoreFactory.create(scope = scope1) { storeFile }
        val repo1 = DataStoreSettingsRepository(
            dataStore = dataStore1,
            defaultApiKey = "build-default-gemini-key",
            defaultFirebaseConfig = buildDefaultFirebase,
            scope = scope1,
            clock = { currentTime },
        )
        repo1.awaitLoaded()

        // Local secret update does NOT stamp syncable timestamps
        repo1.updateGeminiApiKey("AIza-USER-CUSTOM-KEY")
        assertEquals("AIza-USER-CUSTOM-KEY", repo1.settings.value.geminiApiKey)
        assertTrue(repo1.settings.value.settingUpdatedAt.isEmpty())

        // Update chatModel & accentPolicy at T1
        repo1.updateSettings {
            it.copy(
                chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
                accentPolicy = AccentPolicy.SUBTLE_HINT,
            )
        }
        assertEquals("2026-12-29T10:00:00Z", repo1.settings.value.settingUpdatedAt[SyncableSettings.Keys.CHAT_MODEL])
        assertEquals("2026-12-29T10:00:00Z", repo1.settings.value.settingUpdatedAt[SyncableSettings.Keys.ACCENT_POLICY])
        assertNull(repo1.settings.value.settingUpdatedAt[SyncableSettings.Keys.TTS_MODEL])
        assertEquals("2026-12-29T10:00:00Z", repo1.settings.value.settingsUpdatedAt)

        // Advance clock to T2 and update ttsModel + partial Firebase override
        currentTime = Instant.parse("2026-12-29T10:15:00Z")
        repo1.updateSettings { it.copy(ttsModel = GeminiModels.STUDIO_TTS_MODEL) }
        repo1.updateFirebaseConfigOverride(
            FirebaseConfig(
                projectId = "override-project",
                googleWebClientId = "override-web-client.apps.googleusercontent.com",
            ),
        )

        // Verify field-by-field fallback on effectiveFirebaseConfig
        val effective1 = repo1.effectiveFirebaseConfig.value
        assertEquals("build-fb-key", effective1.apiKey)
        assertEquals("override-project", effective1.projectId)
        assertEquals("1:100:android:build", effective1.appId)
        assertEquals("build-project.appspot.com", effective1.storageBucket)
        assertEquals("override-web-client.apps.googleusercontent.com", effective1.googleWebClientId)

        // Shut down scope1 cleanly so DataStore releases the file lock
        scope1.cancel()
        scope1.coroutineContext.job.join()

        // Re-instantiate against the same file on disk
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(scope = scope2) { storeFile }
            val repo2 = DataStoreSettingsRepository(
                dataStore = dataStore2,
                defaultApiKey = "build-default-gemini-key",
                defaultFirebaseConfig = buildDefaultFirebase,
                scope = scope2,
                clock = { currentTime },
            )
            val reloaded = repo2.awaitLoaded()

            assertEquals("AIza-USER-CUSTOM-KEY", reloaded.geminiApiKey)
            assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, reloaded.chatModel)
            assertEquals(GeminiModels.STUDIO_TTS_MODEL, reloaded.ttsModel)
            assertEquals(AccentPolicy.SUBTLE_HINT, reloaded.accentPolicy)
            assertEquals("2026-12-29T10:00:00Z", reloaded.settingUpdatedAt[SyncableSettings.Keys.CHAT_MODEL])
            assertEquals("2026-12-29T10:15:00Z", reloaded.settingUpdatedAt[SyncableSettings.Keys.TTS_MODEL])
            assertEquals("2026-12-29T10:15:00Z", reloaded.settingsUpdatedAt)
            assertEquals("override-project", repo2.effectiveFirebaseConfig.value.projectId)
            assertEquals("build-fb-key", repo2.effectiveFirebaseConfig.value.apiKey)
        } finally {
            scope2.cancel()
            scope2.coroutineContext.job.join()
        }
    }

    @Test
    fun mergeCloudSettingsAndResetToDefaultsRespectSecretsAndTimestamps() = runTest {
        val storeFile = File(tempFolder.newFolder("ds-reset"), "memories_settings.preferences_pb")
        var currentTime = Instant.parse("2026-12-29T11:00:00Z")

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) { storeFile }
            val repo = DataStoreSettingsRepository(
                dataStore = dataStore,
                defaultApiKey = "build-fallback-key",
                defaultFirebaseConfig = FirebaseConfig(),
                scope = scope,
                clock = { currentTime },
            )
            repo.awaitLoaded()

            repo.updateGeminiApiKey("AIza-PRIVATE-USER-KEY")
            repo.updateFirebaseConfigOverride(
                FirebaseConfig(apiKey = "fb-key", projectId = "proj-1", appId = "1:1:android:1"),
            )
            repo.updateSettings {
                it.copy(
                    chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL,
                    autoSpeakReplies = false,
                )
            }

            // Merge newer remote cloud settings: must NOT touch geminiApiKey or firebaseConfigOverride
            currentTime = Instant.parse("2026-12-29T11:10:00Z")
            val merged = repo.mergeCloudSettings(
                SyncableSettings(
                    chatModel = GeminiModels.DEFAULT_CHAT_MODEL,
                    ttsModel = GeminiModels.STUDIO_TTS_MODEL,
                    accentIntensity = AccentIntensity.EXPRESSIVE,
                    settingUpdatedAt = mapOf(
                        SyncableSettings.Keys.CHAT_MODEL to "2026-12-29T10:30:00Z", // older -> local wins
                        SyncableSettings.Keys.TTS_MODEL to "2026-12-29T11:05:00Z", // newer -> remote wins
                        SyncableSettings.Keys.ACCENT_INTENSITY to "2026-12-29T11:05:00Z",
                    ),
                    settingsUpdatedAt = "2026-12-29T11:05:00Z",
                ),
            )

            assertEquals("AIza-PRIVATE-USER-KEY", merged.geminiApiKey)
            assertEquals("proj-1", merged.firebaseConfigOverride?.projectId)
            assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, merged.chatModel)
            assertEquals(GeminiModels.STUDIO_TTS_MODEL, merged.ttsModel)
            assertEquals(AccentIntensity.EXPRESSIVE, merged.accentIntensity)

            // Reset to defaults preserving API key & Firebase override
            currentTime = Instant.parse("2026-12-29T11:20:00Z")
            repo.resetToDefaults(preserveApiKey = true)
            val afterPreserveReset = repo.settings.value
            assertEquals("AIza-PRIVATE-USER-KEY", afterPreserveReset.geminiApiKey)
            assertEquals("proj-1", afterPreserveReset.firebaseConfigOverride?.projectId)
            assertEquals(GeminiModels.DEFAULT_CHAT_MODEL, afterPreserveReset.chatModel)
            assertEquals(GeminiModels.DEFAULT_TTS_MODEL, afterPreserveReset.ttsModel)
            assertTrue(afterPreserveReset.autoSpeakReplies)
            assertEquals(SyncableSettings.Keys.ALL, afterPreserveReset.settingUpdatedAt.keys)
            assertEquals("2026-12-29T11:20:00Z", afterPreserveReset.settingsUpdatedAt)

            // Reset to defaults clearing user API key & Firebase override
            currentTime = Instant.parse("2026-12-29T11:25:00Z")
            repo.resetToDefaults(preserveApiKey = false)
            val afterFullReset = repo.settings.value
            assertEquals("build-fallback-key", afterFullReset.geminiApiKey)
            assertNull(afterFullReset.firebaseConfigOverride)
            assertFalse(repo.effectiveFirebaseConfig.value.isConfigured)
            assertNotNull(afterFullReset.settingsUpdatedAt)
        } finally {
            scope.cancel()
            scope.coroutineContext.job.join()
        }
    }

    @Test
    fun persistsGlobalAndPerBookResponseLanguageOverridesAndStampsUtcTimestamps() = runTest {
        val storeFile = File(tempFolder.newFolder("ds-language"), "memories_settings.preferences_pb")
        var currentTime = Instant.parse("2026-12-30T01:00:00Z")

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore1 = PreferenceDataStoreFactory.create(scope = scope1) { storeFile }
        val repo1 = DataStoreSettingsRepository(
            dataStore = dataStore1,
            scope = scope1,
            clock = { currentTime },
        )
        repo1.awaitLoaded()

        repo1.updateSettings {
            it.copy(
                defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
                preferredExplanationLanguageCode = "es-ES",
            )
        }
        assertEquals(
            "2026-12-30T01:00:00Z",
            repo1.settings.value.settingUpdatedAt[SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE],
        )
        assertEquals(
            "2026-12-30T01:00:00Z",
            repo1.settings.value.settingUpdatedAt[SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE],
        )

        currentTime = Instant.parse("2026-12-30T01:05:00Z")
        repo1.setBookLanguageOverride("isbn:9780140455489", ResponseLanguageMode.EXPLANATION_LANGUAGE)
        assertEquals(
            ResponseLanguageMode.EXPLANATION_LANGUAGE,
            repo1.settings.value.perBookLanguageOverrides["isbn:9780140455489"],
        )
        assertEquals(
            "2026-12-30T01:05:00Z",
            repo1.settings.value.settingUpdatedAt[SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES],
        )

        scope1.cancel()
        scope1.coroutineContext.job.join()

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(scope = scope2) { storeFile }
            val repo2 = DataStoreSettingsRepository(
                dataStore = dataStore2,
                scope = scope2,
                clock = { currentTime },
            )
            val reloaded = repo2.awaitLoaded()
            assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, reloaded.defaultResponseLanguageMode)
            assertEquals("es-ES", reloaded.preferredExplanationLanguageCode)
            assertEquals(
                mapOf("isbn:9780140455489" to ResponseLanguageMode.EXPLANATION_LANGUAGE),
                reloaded.perBookLanguageOverrides,
            )

            // Passing null clears the per-book override back to Global and stamps the updated timestamp
            currentTime = Instant.parse("2026-12-30T01:10:00Z")
            val cleared = repo2.setBookLanguageOverride("isbn:9780140455489", null)
            assertTrue(cleared.perBookLanguageOverrides.isEmpty())
            assertEquals(
                "2026-12-30T01:10:00Z",
                cleared.settingUpdatedAt[SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES],
            )
        } finally {
            scope2.cancel()
            scope2.coroutineContext.job.join()
        }
    }

    @Test
    fun corruptDataStoreFileRecoversCleanlyToDefaultsAndSupportsSubsequentWrites() = runTest {
        val storeFile = File(tempFolder.newFolder("ds-corrupt"), "memories_settings.preferences_pb")
        // Write invalid protobuf garbage to simulate on-disk DataStore corruption
        storeFile.writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0xFE.toByte(), 0x7F, 0x01, 0x02, 0x03))
        val now = Instant.parse("2026-12-30T06:00:00Z")

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                corruptionHandler = DataStoreSettingsRepository.corruptionHandler(),
                scope = scope1,
            ) { storeFile }
            val repo = DataStoreSettingsRepository(
                dataStore = dataStore,
                defaultApiKey = "default-recovered-key",
                scope = scope1,
                clock = { now },
            )

            // Recovers cleanly to defaults without throwing CorruptionException
            val recovered = repo.awaitLoaded()
            assertEquals("default-recovered-key", recovered.geminiApiKey)
            assertEquals(GeminiModels.DEFAULT_CHAT_MODEL, recovered.chatModel)

            // Subsequent edits succeed and persist cleanly
            val edited = repo.updateSettings {
                it.copy(chatModel = GeminiModels.HIGH_REASONING_CHAT_MODEL)
            }
            assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, edited.chatModel)
        } finally {
            scope1.cancel()
            scope1.coroutineContext.job.join()
        }

        // Re-open the recovered file to verify persistence after corruption recovery
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(
                corruptionHandler = DataStoreSettingsRepository.corruptionHandler(),
                scope = scope2,
            ) { storeFile }
            val repo2 = DataStoreSettingsRepository(
                dataStore = dataStore2,
                defaultApiKey = "default-recovered-key",
                scope = scope2,
                clock = { now },
            )
            assertEquals(GeminiModels.HIGH_REASONING_CHAT_MODEL, repo2.awaitLoaded().chatModel)
        } finally {
            scope2.cancel()
            scope2.coroutineContext.job.join()
        }
    }
}
