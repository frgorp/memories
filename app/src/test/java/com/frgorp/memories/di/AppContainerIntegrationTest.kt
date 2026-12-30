package com.frgorp.memories.di

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frgorp.memories.data.audio.AndroidAudioPlayer
import com.frgorp.memories.data.audio.AndroidVoiceRecognizer
import com.frgorp.memories.data.audio.AudioCacheStore
import com.frgorp.memories.data.firebase.FirebaseCloudSyncService
import com.frgorp.memories.data.gemini.GeminiCreatorChatService
import com.frgorp.memories.data.gemini.GeminiTtsServiceImpl
import com.frgorp.memories.data.isbn.HttpIsbnLookupService
import com.frgorp.memories.data.local.DataStoreSettingsRepository
import com.frgorp.memories.data.local.LocalConversationRepository
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.SyncStatus
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AppContainerIntegrationTest {

    private var activeContainer: DefaultAppContainer? = null

    @After
    fun tearDown() {
        activeContainer?.close()
        activeContainer = null
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(context).forEach { app ->
            runCatching { app.delete() }
        }
    }

    @Test
    fun defaultAppContainerWiresAllProductionImplementationsWithOfflineFirebaseGracefulFallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = DefaultAppContainer(
            context = context,
            defaultGeminiApiKey = "",
            defaultFirebaseConfig = FirebaseConfig(),
            containerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        activeContainer = container

        assertTrue(container.settingsRepository is DataStoreSettingsRepository)
        assertTrue(container.conversationRepository is LocalConversationRepository)
        assertTrue(container.creatorChatService is GeminiCreatorChatService)
        assertTrue(container.geminiTtsService is GeminiTtsServiceImpl)
        assertTrue(container.audioPlayer is AndroidAudioPlayer)
        assertTrue(container.audioCache is AudioCacheStore)
        assertSame(container.audioCacheStore, container.audioCache)
        assertTrue(container.voiceRecognizer is AndroidVoiceRecognizer)
        assertTrue(container.cloudSyncService is FirebaseCloudSyncService)
        assertNotNull(container.audioCacheStore)

        // Offline/local-first invariant: blank FirebaseConfig disables cloud sync without crashing
        assertFalse(container.cloudSyncService.isConfigured)
        assertEquals(SyncStatus.Disabled, container.cloudSyncService.syncStatus.value)
    }

    @Test
    fun defaultAppContainerReactivelyReconfiguresFirebaseWhenSettingsOverrideChanges() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = DefaultAppContainer(
            context = context,
            defaultGeminiApiKey = "",
            defaultFirebaseConfig = FirebaseConfig(),
            containerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        activeContainer = container

        // Touch cloudSyncService so its reactive collector starts listening
        val syncService = container.cloudSyncService
        assertFalse(syncService.isConfigured)
        assertEquals(SyncStatus.Disabled, syncService.syncStatus.value)

        val runtimeOverride = FirebaseConfig(
            apiKey = "test-runtime-firebase-api-key",
            projectId = "memories-runtime-test",
            appId = "1:123456789012:android:abcdef1234567890",
            storageBucket = "memories-runtime-test.appspot.com",
            messagingSenderId = "123456789012",
            googleWebClientId = "123456789012-test.apps.googleusercontent.com",
        )

        container.settingsRepository.updateFirebaseConfigOverride(runtimeOverride)

        withTimeout(5_000L) {
            while (!syncService.isConfigured) {
                kotlinx.coroutines.delay(25L)
            }
        }
        assertTrue(syncService.isConfigured)

        // Clearing runtime override disables Firebase sync again cleanly
        container.settingsRepository.updateFirebaseConfigOverride(null)

        withTimeout(5_000L) {
            while (syncService.isConfigured) {
                kotlinx.coroutines.delay(25L)
            }
        }
        assertFalse(syncService.isConfigured)
        assertEquals(SyncStatus.Disabled, syncService.syncStatus.value)
    }

    @Test
    fun defaultAppContainerSharesSingleBaseOkHttpClientPoolAndDispatcherAcrossServices() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = DefaultAppContainer(
            context = context,
            defaultGeminiApiKey = "",
            defaultFirebaseConfig = FirebaseConfig(),
            containerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        activeContainer = container

        val chatService = container.creatorChatService as GeminiCreatorChatService
        val ttsService = container.geminiTtsService as GeminiTtsServiceImpl
        val isbnService = container.isbnLookupService as HttpIsbnLookupService

        // All three network services share one underlying connection pool and dispatcher via .newBuilder()
        assertSame(container.baseHttpClient.connectionPool, chatService.httpClient.connectionPool)
        assertSame(container.baseHttpClient.connectionPool, ttsService.httpClient.connectionPool)
        assertSame(container.baseHttpClient.connectionPool, isbnService.httpClient.connectionPool)
        assertSame(container.baseHttpClient.dispatcher, chatService.httpClient.dispatcher)
        assertSame(container.baseHttpClient.dispatcher, ttsService.httpClient.dispatcher)
        assertSame(container.baseHttpClient.dispatcher, isbnService.httpClient.dispatcher)

        // Each derived client preserves its service-specific tuned timeouts
        assertEquals(30_000, chatService.httpClient.callTimeoutMillis)
        assertEquals(35_000, ttsService.httpClient.callTimeoutMillis)
        assertEquals(10_000, isbnService.httpClient.callTimeoutMillis)
    }

    @Test
    fun defaultAppContainerCloseUnregistersFirebaseAuthStateListenerCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuredFirebase = FirebaseConfig(
            apiKey = "test-close-firebase-api-key",
            projectId = "memories-close-test",
            appId = "1:123456789012:android:abcdef1234567890",
            storageBucket = "memories-close-test.appspot.com",
            messagingSenderId = "123456789012",
            googleWebClientId = "123456789012-test.apps.googleusercontent.com",
        )
        val container = DefaultAppContainer(
            context = context,
            defaultGeminiApiKey = "",
            defaultFirebaseConfig = configuredFirebase,
            containerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        activeContainer = container

        val syncService = container.cloudSyncService as FirebaseCloudSyncService
        assertTrue(syncService.isConfigured)
        assertTrue(syncService.hasAttachedAuthListener)

        container.close()
        assertFalse(syncService.hasAttachedAuthListener)
    }
}
