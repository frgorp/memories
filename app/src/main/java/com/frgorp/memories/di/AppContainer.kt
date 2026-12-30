package com.frgorp.memories.di

import android.content.Context
import com.frgorp.memories.BuildConfig
import com.frgorp.memories.data.audio.AndroidAudioPlayer
import com.frgorp.memories.data.audio.AndroidVoiceRecognizer
import com.frgorp.memories.data.audio.AudioCacheStore
import com.frgorp.memories.data.firebase.FirebaseCloudSyncService
import com.frgorp.memories.data.gemini.GeminiCreatorChatService
import com.frgorp.memories.data.gemini.GeminiTtsServiceImpl
import com.frgorp.memories.data.isbn.HttpCoverImageLoader
import com.frgorp.memories.data.isbn.HttpIsbnLookupService
import com.frgorp.memories.data.local.DataStoreSettingsRepository
import com.frgorp.memories.data.local.LocalConversationRepository
import com.frgorp.memories.domain.AudioCache
import com.frgorp.memories.domain.AudioPlayer
import com.frgorp.memories.domain.CloudSyncService
import com.frgorp.memories.domain.ConversationRepository
import com.frgorp.memories.domain.CoverImageLoader
import com.frgorp.memories.domain.CreatorChatService
import com.frgorp.memories.domain.GeminiTtsService
import com.frgorp.memories.domain.IsbnLookupService
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.domain.VoiceRecognizer
import com.frgorp.memories.model.FirebaseConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Manual dependency injection contract for **Memories**.
 */
interface AppContainer {
    val defaultGeminiApiKey: String
    val defaultFirebaseConfig: FirebaseConfig
    val settingsRepository: SettingsRepository
    val conversationRepository: ConversationRepository
    val creatorChatService: CreatorChatService
    val geminiTtsService: GeminiTtsService
    val audioPlayer: AudioPlayer
    val audioCache: AudioCache
        get() = AudioCache.NoOp
    val voiceRecognizer: VoiceRecognizer
    val cloudSyncService: CloudSyncService
    val isbnLookupService: IsbnLookupService
        get() = IsbnLookupService.NoOp
    val coverImageLoader: CoverImageLoader
        get() = CoverImageLoader.NoOp
}

/**
 * Production DI container wiring all Wave 2 implementations with BuildConfig defaults
 * and reactive Firebase reconfiguration whenever [SettingsRepository.effectiveFirebaseConfig] changes.
 */
class DefaultAppContainer(
    context: Context,
    override val defaultGeminiApiKey: String = BuildConfig.GEMINI_API_KEY,
    override val defaultFirebaseConfig: FirebaseConfig = buildDefaultFirebaseConfig(),
    private val containerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AppContainer {

    private val appContext: Context = context.applicationContext

    val audioCacheStore: AudioCacheStore by lazy {
        AudioCacheStore(appContext)
    }

    override val audioCache: AudioCache
        get() = audioCacheStore

    override val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(
            context = appContext,
            defaultApiKey = defaultGeminiApiKey,
            defaultFirebaseConfig = defaultFirebaseConfig,
            scope = containerScope,
        )
    }

    private val baseHttpClientLazy: Lazy<OkHttpClient> = lazy {
        OkHttpClient.Builder().build()
    }
    internal val baseHttpClient: OkHttpClient
        get() = baseHttpClientLazy.value

    override val conversationRepository: ConversationRepository by lazy {
        LocalConversationRepository(
            context = appContext,
            scope = containerScope,
        )
    }

    override val creatorChatService: CreatorChatService by lazy {
        GeminiCreatorChatService(
            httpClient = baseHttpClient.newBuilder()
                .connectTimeout(10_000L, TimeUnit.MILLISECONDS)
                .readTimeout(25_000L, TimeUnit.MILLISECONDS)
                .writeTimeout(15_000L, TimeUnit.MILLISECONDS)
                .callTimeout(30_000L, TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    override val geminiTtsService: GeminiTtsService by lazy {
        GeminiTtsServiceImpl(
            httpClient = baseHttpClient.newBuilder()
                .connectTimeout(10_000L, TimeUnit.MILLISECONDS)
                .readTimeout(30_000L, TimeUnit.MILLISECONDS)
                .writeTimeout(15_000L, TimeUnit.MILLISECONDS)
                .callTimeout(35_000L, TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    override val isbnLookupService: IsbnLookupService by lazy {
        HttpIsbnLookupService(
            httpClient = baseHttpClient.newBuilder()
                .connectTimeout(5_000L, TimeUnit.MILLISECONDS)
                .readTimeout(8_000L, TimeUnit.MILLISECONDS)
                .writeTimeout(5_000L, TimeUnit.MILLISECONDS)
                .callTimeout(10_000L, TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    override val coverImageLoader: CoverImageLoader by lazy {
        HttpCoverImageLoader(
            context = appContext,
            httpClient = baseHttpClient.newBuilder()
                .connectTimeout(5_000L, TimeUnit.MILLISECONDS)
                .readTimeout(8_000L, TimeUnit.MILLISECONDS)
                .callTimeout(10_000L, TimeUnit.MILLISECONDS)
                .followRedirects(true)
                .build(),
        )
    }

    private val audioPlayerLazy: Lazy<AndroidAudioPlayer> = lazy {
        AndroidAudioPlayer(context = appContext)
    }
    override val audioPlayer: AudioPlayer
        get() = audioPlayerLazy.value

    private val voiceRecognizerLazy: Lazy<AndroidVoiceRecognizer> = lazy {
        AndroidVoiceRecognizer(context = appContext)
    }
    override val voiceRecognizer: VoiceRecognizer
        get() = voiceRecognizerLazy.value

    private val cloudSyncServiceLazy: Lazy<FirebaseCloudSyncService> = lazy {
        val initialConfig = settingsRepository.effectiveFirebaseConfig.value
        val service = FirebaseCloudSyncService(
            context = appContext,
            settingsRepository = settingsRepository,
            conversationRepository = conversationRepository,
            initialConfig = initialConfig,
        )
        var lastAppliedConfig = initialConfig
        containerScope.launch {
            settingsRepository.effectiveFirebaseConfig.collect { updatedConfig ->
                if (updatedConfig != lastAppliedConfig) {
                    lastAppliedConfig = updatedConfig
                    service.reconfigure(updatedConfig)
                }
            }
        }
        service
    }
    override val cloudSyncService: CloudSyncService
        get() = cloudSyncServiceLazy.value

    /**
     * Releases initialized runtime resources and cancels the container scope.
     * Intended for process teardown or test cleanup (not Activity recreation).
     */
    fun close() {
        containerScope.cancel()
        if (cloudSyncServiceLazy.isInitialized()) {
            cloudSyncServiceLazy.value.close()
        }
        if (audioPlayerLazy.isInitialized()) {
            audioPlayerLazy.value.release()
        }
        if (voiceRecognizerLazy.isInitialized()) {
            voiceRecognizerLazy.value.release()
        }
        if (baseHttpClientLazy.isInitialized()) {
            baseHttpClientLazy.value.connectionPool.evictAll()
        }
    }

    companion object {
        fun buildDefaultFirebaseConfig(): FirebaseConfig = FirebaseConfig(
            apiKey = BuildConfig.FIREBASE_API_KEY,
            projectId = BuildConfig.FIREBASE_PROJECT_ID,
            appId = BuildConfig.FIREBASE_APP_ID,
            storageBucket = BuildConfig.FIREBASE_STORAGE_BUCKET,
            messagingSenderId = BuildConfig.FIREBASE_MESSAGING_SENDER_ID,
            googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
        )
    }
}
