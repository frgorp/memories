package com.frgorp.memories.data.firebase

import android.content.Context
import com.frgorp.memories.model.FirebaseConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Manages programmatic initialization and runtime reconfiguration of a named [FirebaseApp]
 * instance (`"memories-sync"`) via [FirebaseOptions.Builder] — requiring NO `google-services.json`
 * and functioning safely with `FirebaseInitProvider` removed from the manifest.
 *
 * When [FirebaseConfig.isConfigured] is `false`, all getters return `null` cleanly without crashing.
 */
class FirebaseRuntimeManager(
    context: Context,
    private val appName: String = FIREBASE_APP_NAME,
) {
    private val appContext: Context = context.applicationContext

    internal val applicationContext: Context
        get() = appContext

    private val lock = Any()
    private var currentConfig: FirebaseConfig = FirebaseConfig()
    private var activeApp: FirebaseApp? = null

    val isConfigured: Boolean
        get() = synchronized(lock) { currentConfig.isConfigured && activeApp != null }

    val activeConfig: FirebaseConfig
        get() = synchronized(lock) { currentConfig }

    /**
     * Configures or tears down the named [FirebaseApp] instance for [config].
     *
     * @return `true` if Firebase is initialized and active after this call; `false` if disabled or
     * initialization could not complete.
     */
    fun reconfigure(config: FirebaseConfig): Boolean = synchronized(lock) {
        val normalized = normalizeConfig(config)
        if (!normalized.isConfigured) {
            deleteExistingAppLocked()
            currentConfig = normalized
            activeApp = null
            return false
        }

        if (normalized == currentConfig && activeApp != null) {
            return true
        }

        deleteExistingAppLocked()

        val options = buildFirebaseOptions(normalized)
        val initialized = runCatching {
            FirebaseApp.initializeApp(appContext, options, appName)
        }.getOrNull()

        currentConfig = normalized
        activeApp = initialized
        return initialized != null
    }

    fun getApp(): FirebaseApp? = synchronized(lock) { activeApp }

    fun getAuth(): FirebaseAuth? = synchronized(lock) {
        activeApp?.let { app -> runCatching { FirebaseAuth.getInstance(app) }.getOrNull() }
    }

    fun getFirestore(): FirebaseFirestore? = synchronized(lock) {
        activeApp?.let { app -> runCatching { FirebaseFirestore.getInstance(app) }.getOrNull() }
    }

    fun shutdown() = synchronized(lock) {
        deleteExistingAppLocked()
        currentConfig = FirebaseConfig()
        activeApp = null
    }

    private fun deleteExistingAppLocked() {
        val existing = activeApp ?: runCatching {
            FirebaseApp.getApps(appContext).firstOrNull { it.name == appName }
        }.getOrNull()
        activeApp = null
        if (existing != null) {
            runCatching { existing.delete() }
        }
    }

    companion object {
        const val FIREBASE_APP_NAME: String = "memories-sync"

        internal fun normalizeConfig(config: FirebaseConfig): FirebaseConfig = FirebaseConfig(
            apiKey = config.apiKey.trim(),
            projectId = config.projectId.trim(),
            appId = config.appId.trim(),
            storageBucket = config.storageBucket.trim(),
            messagingSenderId = config.messagingSenderId.trim(),
            googleWebClientId = config.googleWebClientId.trim(),
        )

        internal fun buildFirebaseOptions(config: FirebaseConfig): FirebaseOptions {
            val builder = FirebaseOptions.Builder()
                .setApiKey(config.apiKey)
                .setProjectId(config.projectId)
                .setApplicationId(config.appId)

            if (config.storageBucket.isNotBlank()) {
                builder.setStorageBucket(config.storageBucket)
            }
            if (config.messagingSenderId.isNotBlank()) {
                builder.setGcmSenderId(config.messagingSenderId)
            }
            return builder.build()
        }
    }
}
