package com.frgorp.memories.di

import android.content.Context
import com.frgorp.memories.BuildConfig
import com.frgorp.memories.domain.AudioPlayer
import com.frgorp.memories.domain.CloudSyncService
import com.frgorp.memories.domain.ConversationRepository
import com.frgorp.memories.domain.CreatorChatService
import com.frgorp.memories.domain.GeminiTtsService
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.domain.VoiceRecognizer
import com.frgorp.memories.model.FirebaseConfig

/**
 * Manual dependency injection contract for Memories.
 * Wave 2 layers (`data/gemini`, `data/audio`, `data/firebase`, `data/local`, `ui/`)
 * implement these domain interfaces independently and are wired here during integration.
 */
interface AppContainer {
    val defaultGeminiApiKey: String
    val defaultFirebaseConfig: FirebaseConfig
    val settingsRepository: SettingsRepository
    val conversationRepository: ConversationRepository
    val creatorChatService: CreatorChatService
    val geminiTtsService: GeminiTtsService
    val audioPlayer: AudioPlayer
    val voiceRecognizer: VoiceRecognizer
    val cloudSyncService: CloudSyncService
}

/**
 * Default container populated with BuildConfig defaults and Phase 1 stubs.
 */
class DefaultAppContainer(
    @Suppress("UNUSED_PARAMETER") private val appContext: Context,
) : AppContainer {

    override val defaultGeminiApiKey: String = BuildConfig.GEMINI_API_KEY

    override val defaultFirebaseConfig: FirebaseConfig = FirebaseConfig(
        apiKey = BuildConfig.FIREBASE_API_KEY,
        projectId = BuildConfig.FIREBASE_PROJECT_ID,
        appId = BuildConfig.FIREBASE_APP_ID,
        storageBucket = BuildConfig.FIREBASE_STORAGE_BUCKET,
        messagingSenderId = BuildConfig.FIREBASE_MESSAGING_SENDER_ID,
        googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
    )

    override val settingsRepository: SettingsRepository by lazy {
        InMemorySettingsRepository(
            defaultApiKey = defaultGeminiApiKey,
            defaultFirebaseConfig = defaultFirebaseConfig,
        )
    }

    override val conversationRepository: ConversationRepository by lazy {
        InMemoryConversationRepository()
    }

    override val creatorChatService: CreatorChatService by lazy {
        StubCreatorChatService()
    }

    override val geminiTtsService: GeminiTtsService by lazy {
        StubGeminiTtsService()
    }

    override val audioPlayer: AudioPlayer by lazy {
        StubAudioPlayer()
    }

    override val voiceRecognizer: VoiceRecognizer by lazy {
        StubVoiceRecognizer()
    }

    override val cloudSyncService: CloudSyncService by lazy {
        NoOpCloudSyncService(defaultFirebaseConfig)
    }
}
