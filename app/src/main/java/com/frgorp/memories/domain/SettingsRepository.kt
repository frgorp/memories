package com.frgorp.memories.domain

import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SyncableSettings
import kotlinx.coroutines.flow.StateFlow

/**
 * Local-first persistence contract for [AppSettings] (DataStore) with per-field UTC ISO-8601
 * timestamp tracking for LWW cloud merging and strict isolation of BYOK secrets.
 */
interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    /**
     * Effective Firebase configuration resolving local settings override over BuildConfig defaults.
     */
    val effectiveFirebaseConfig: StateFlow<FirebaseConfig>

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings

    suspend fun updateGeminiApiKey(apiKey: String)

    suspend fun updateFirebaseConfigOverride(config: FirebaseConfig?)

    /**
     * Sets or clears (when [mode] is `null`) a per-book/work response language override
     * keyed by [com.frgorp.memories.model.WorkContext.disambiguationKey], automatically stamping
     * [SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES] for LWW cloud sync.
     */
    suspend fun setBookLanguageOverride(
        workKey: String,
        mode: ResponseLanguageMode?,
    ): AppSettings = updateSettings { current ->
        val normalizedKey = workKey.trim()
        if (normalizedKey.isEmpty()) {
            current
        } else {
            val nextOverrides = LinkedHashMap(current.perBookLanguageOverrides)
            if (mode == null) {
                nextOverrides.remove(normalizedKey)
            } else {
                nextOverrides[normalizedKey] = mode
            }
            current.copy(perBookLanguageOverrides = nextOverrides)
        }
    }

    /**
     * Merges non-secret cloud settings into local preferences while strictly preserving
     * local-only secrets ([AppSettings.geminiApiKey] and [AppSettings.firebaseConfigOverride]).
     */
    suspend fun mergeCloudSettings(cloudSettings: SyncableSettings): AppSettings

    suspend fun resetToDefaults(preserveApiKey: Boolean = true)
}
