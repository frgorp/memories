package com.frgorp.memories.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.frgorp.memories.data.firebase.SyncMergeEngine
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SyncableSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Instant

private val Context.memoriesSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "memories_settings",
    corruptionHandler = DataStoreSettingsRepository.corruptionHandler(),
)

/**
 * Jetpack [DataStore]-backed implementation of [SettingsRepository].
 *
 * Responsibilities:
 * - Persists all [AppSettings] fields locally across restarts.
 * - Automatically stamps UTC ISO-8601 timestamps into [AppSettings.settingUpdatedAt] for every
 *   modified syncable key and advances [AppSettings.settingsUpdatedAt].
 * - Computes [effectiveFirebaseConfig] via field-by-field fallback from local
 *   [AppSettings.firebaseConfigOverride] onto build-time [defaultFirebaseConfig].
 * - Strictly isolates local-only [AppSettings.geminiApiKey] and [AppSettings.firebaseConfigOverride]
 *   during cloud setting merges.
 */
class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
    private val defaultApiKey: String = "",
    private val defaultFirebaseConfig: FirebaseConfig = FirebaseConfig(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val clock: () -> Instant = { Instant.now() },
) : SettingsRepository {

    constructor(
        context: Context,
        defaultApiKey: String = "",
        defaultFirebaseConfig: FirebaseConfig = FirebaseConfig(),
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        clock: () -> Instant = { Instant.now() },
    ) : this(
        dataStore = context.applicationContext.memoriesSettingsDataStore,
        defaultApiKey = defaultApiKey,
        defaultFirebaseConfig = defaultFirebaseConfig,
        scope = scope,
        clock = clock,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val initialSettings = AppSettings(geminiApiKey = defaultApiKey)

    private val _settings = MutableStateFlow(initialSettings)
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _effectiveFirebaseConfig = MutableStateFlow(
        resolveEffectiveFirebaseConfig(defaultFirebaseConfig, initialSettings.firebaseConfigOverride),
    )
    override val effectiveFirebaseConfig: StateFlow<FirebaseConfig> =
        _effectiveFirebaseConfig.asStateFlow()

    init {
        scope.launch {
            dataStore.data
                .catch { error ->
                    if (error is IOException) {
                        emit(emptyPreferences())
                    } else {
                        throw error
                    }
                }
                .map(::decodePreferences)
                .collect(::publishState)
        }
    }

    /**
     * Suspends until the latest persisted preferences are read from [DataStore] and published to
     * [settings] and [effectiveFirebaseConfig]. Useful for deterministic startup or unit tests.
     */
    suspend fun awaitLoaded(): AppSettings {
        val loaded = dataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .map(::decodePreferences)
            .first()
        publishState(loaded)
        return loaded
    }

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        var result = _settings.value
        dataStore.edit { prefs ->
            val current = decodePreferences(prefs)
            val transformed = transform(current)
            val stamped = SyncMergeEngine.stampUpdatedSettings(
                prev = current,
                next = transformed,
                nowIso = clock().toString(),
            )
            encodePreferences(prefs, stamped)
            result = stamped
        }
        publishState(result)
        return result
    }

    override suspend fun updateGeminiApiKey(apiKey: String) {
        updateSettings { current ->
            current.copy(geminiApiKey = apiKey.trim())
        }
    }

    override suspend fun updateFirebaseConfigOverride(config: FirebaseConfig?) {
        val normalized = config?.let(::normalizeFirebaseOverride)
        updateSettings { current ->
            current.copy(firebaseConfigOverride = normalized)
        }
    }

    override suspend fun setBookLanguageOverride(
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

    override suspend fun mergeCloudSettings(cloudSettings: SyncableSettings): AppSettings {
        var merged = _settings.value
        dataStore.edit { prefs ->
            val current = decodePreferences(prefs)
            val mergeResult = SyncMergeEngine.mergeSettings(
                local = current,
                remote = cloudSettings,
                nowIso = clock().toString(),
            )
            encodePreferences(prefs, mergeResult.mergedLocal)
            merged = mergeResult.mergedLocal
        }
        publishState(merged)
        return merged
    }

    override suspend fun resetToDefaults(preserveApiKey: Boolean) {
        var reset = _settings.value
        dataStore.edit { prefs ->
            val current = decodePreferences(prefs)
            val baseDefaults = AppSettings(
                geminiApiKey = if (preserveApiKey) current.geminiApiKey else defaultApiKey,
                firebaseConfigOverride = if (preserveApiKey) current.firebaseConfigOverride else null,
            )
            val stamped = SyncMergeEngine.stampUpdatedSettings(
                prev = current,
                next = baseDefaults,
                nowIso = clock().toString(),
                explicitKeys = SyncableSettings.Keys.ALL,
            )
            encodePreferences(prefs, stamped)
            if (!preserveApiKey) {
                prefs.remove(Keys.GEMINI_API_KEY)
            }
            reset = stamped
        }
        publishState(reset)
    }

    private fun publishState(updated: AppSettings) {
        _settings.value = updated
        _effectiveFirebaseConfig.value = resolveEffectiveFirebaseConfig(
            defaultConfig = defaultFirebaseConfig,
            overrideConfig = updated.firebaseConfigOverride,
        )
    }

    private fun decodePreferences(prefs: Preferences): AppSettings {
        val defaults = AppSettings(geminiApiKey = defaultApiKey)
        val storedApiKey = if (prefs.contains(Keys.GEMINI_API_KEY)) {
            prefs[Keys.GEMINI_API_KEY].orEmpty()
        } else {
            defaultApiKey
        }
        val timestamps = prefs[Keys.SETTING_UPDATED_AT_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
            .orEmpty()
        val bookLanguageOverrides = prefs[Keys.PER_BOOK_LANGUAGE_OVERRIDES_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
            ?.entries
            ?.mapNotNull { (k, v) ->
                val cleanKey = k.trim()
                val parsedMode = enumValues<ResponseLanguageMode>()
                    .firstOrNull { it.name.equals(v.trim(), ignoreCase = true) }
                if (cleanKey.isNotEmpty() && parsedMode != null) cleanKey to parsedMode else null
            }
            ?.toMap(LinkedHashMap())
            .orEmpty()
        val firebaseOverride = prefs[Keys.FIREBASE_CONFIG_OVERRIDE_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<FirebaseConfig>(raw) }.getOrNull() }
            ?.let(::normalizeFirebaseOverride)

        return AppSettings(
            geminiApiKey = storedApiKey,
            chatModel = prefs[Keys.CHAT_MODEL] ?: defaults.chatModel,
            ttsModel = prefs[Keys.TTS_MODEL] ?: defaults.ttsModel,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: defaults.autoSpeakReplies,
            accentPolicy = parseEnum(prefs[Keys.ACCENT_POLICY], defaults.accentPolicy),
            accentIntensity = parseEnum(prefs[Keys.ACCENT_INTENSITY], defaults.accentIntensity),
            usePromptedVoiceDesign = prefs[Keys.USE_PROMPTED_VOICE_DESIGN]
                ?: defaults.usePromptedVoiceDesign,
            showPrimarySourceCitations = prefs[Keys.SHOW_PRIMARY_SOURCE_CITATIONS]
                ?: defaults.showPrimarySourceCitations,
            strictPrimarySourceMode = prefs[Keys.STRICT_PRIMARY_SOURCE_MODE]
                ?: defaults.strictPrimarySourceMode,
            speechLocale = prefs[Keys.SPEECH_LOCALE] ?: defaults.speechLocale,
            defaultResponseLanguageMode = parseEnum(
                prefs[Keys.DEFAULT_RESPONSE_LANGUAGE_MODE],
                defaults.defaultResponseLanguageMode,
            ),
            preferredExplanationLanguageCode = prefs[Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE]
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: LanguageCatalog.DEFAULT_EXPLANATION_LANGUAGE_CODE,
            perBookLanguageOverrides = bookLanguageOverrides,
            firebaseSyncEnabled = prefs[Keys.FIREBASE_SYNC_ENABLED]
                ?: defaults.firebaseSyncEnabled,
            settingUpdatedAt = timestamps,
            settingsUpdatedAt = prefs[Keys.SETTINGS_UPDATED_AT],
            firebaseConfigOverride = firebaseOverride,
        )
    }

    private fun encodePreferences(prefs: MutablePreferences, settings: AppSettings) {
        prefs[Keys.GEMINI_API_KEY] = settings.geminiApiKey
        prefs[Keys.CHAT_MODEL] = settings.chatModel
        prefs[Keys.TTS_MODEL] = settings.ttsModel
        prefs[Keys.AUTO_SPEAK_REPLIES] = settings.autoSpeakReplies
        prefs[Keys.ACCENT_POLICY] = settings.accentPolicy.name
        prefs[Keys.ACCENT_INTENSITY] = settings.accentIntensity.name
        prefs[Keys.USE_PROMPTED_VOICE_DESIGN] = settings.usePromptedVoiceDesign
        prefs[Keys.SHOW_PRIMARY_SOURCE_CITATIONS] = settings.showPrimarySourceCitations
        prefs[Keys.STRICT_PRIMARY_SOURCE_MODE] = settings.strictPrimarySourceMode
        prefs[Keys.SPEECH_LOCALE] = settings.speechLocale
        prefs[Keys.DEFAULT_RESPONSE_LANGUAGE_MODE] = settings.defaultResponseLanguageMode.name
        prefs[Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE] = settings.preferredExplanationLanguageCode
            .trim()
            .ifEmpty { LanguageCatalog.DEFAULT_EXPLANATION_LANGUAGE_CODE }

        if (settings.perBookLanguageOverrides.isEmpty()) {
            prefs.remove(Keys.PER_BOOK_LANGUAGE_OVERRIDES_JSON)
        } else {
            val serializedOverrides = LinkedHashMap<String, String>(settings.perBookLanguageOverrides.size)
            for ((k, v) in settings.perBookLanguageOverrides) {
                val cleanKey = k.trim()
                if (cleanKey.isNotEmpty()) {
                    serializedOverrides[cleanKey] = v.name
                }
            }
            if (serializedOverrides.isEmpty()) {
                prefs.remove(Keys.PER_BOOK_LANGUAGE_OVERRIDES_JSON)
            } else {
                prefs[Keys.PER_BOOK_LANGUAGE_OVERRIDES_JSON] = json.encodeToString(serializedOverrides)
            }
        }

        prefs[Keys.FIREBASE_SYNC_ENABLED] = settings.firebaseSyncEnabled

        if (settings.settingUpdatedAt.isEmpty()) {
            prefs.remove(Keys.SETTING_UPDATED_AT_JSON)
        } else {
            prefs[Keys.SETTING_UPDATED_AT_JSON] = json.encodeToString(settings.settingUpdatedAt)
        }

        val overall = settings.settingsUpdatedAt
        if (overall.isNullOrBlank()) {
            prefs.remove(Keys.SETTINGS_UPDATED_AT)
        } else {
            prefs[Keys.SETTINGS_UPDATED_AT] = overall
        }

        val normalizedOverride = settings.firebaseConfigOverride?.let(::normalizeFirebaseOverride)
        if (normalizedOverride == null) {
            prefs.remove(Keys.FIREBASE_CONFIG_OVERRIDE_JSON)
        } else {
            prefs[Keys.FIREBASE_CONFIG_OVERRIDE_JSON] = json.encodeToString(normalizedOverride)
        }
    }

    private fun normalizeFirebaseOverride(config: FirebaseConfig): FirebaseConfig? {
        val trimmed = FirebaseConfig(
            apiKey = config.apiKey.trim(),
            projectId = config.projectId.trim(),
            appId = config.appId.trim(),
            storageBucket = config.storageBucket.trim(),
            messagingSenderId = config.messagingSenderId.trim(),
            googleWebClientId = config.googleWebClientId.trim(),
        )
        val hasAnyValue = trimmed.apiKey.isNotEmpty() ||
            trimmed.projectId.isNotEmpty() ||
            trimmed.appId.isNotEmpty() ||
            trimmed.storageBucket.isNotEmpty() ||
            trimmed.messagingSenderId.isNotEmpty() ||
            trimmed.googleWebClientId.isNotEmpty()
        return if (hasAnyValue) trimmed else null
    }

    private inline fun <reified E : Enum<E>> parseEnum(raw: String?, default: E): E {
        val trimmed = raw?.trim() ?: return default
        return enumValues<E>().firstOrNull { it.name.equals(trimmed, ignoreCase = true) } ?: default
    }

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val CHAT_MODEL = stringPreferencesKey("chat_model")
        val TTS_MODEL = stringPreferencesKey("tts_model")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val ACCENT_POLICY = stringPreferencesKey("accent_policy")
        val ACCENT_INTENSITY = stringPreferencesKey("accent_intensity")
        val USE_PROMPTED_VOICE_DESIGN = booleanPreferencesKey("use_prompted_voice_design")
        val SHOW_PRIMARY_SOURCE_CITATIONS = booleanPreferencesKey("show_primary_source_citations")
        val STRICT_PRIMARY_SOURCE_MODE = booleanPreferencesKey("strict_primary_source_mode")
        val SPEECH_LOCALE = stringPreferencesKey("speech_locale")
        val DEFAULT_RESPONSE_LANGUAGE_MODE = stringPreferencesKey("default_response_language_mode")
        val PREFERRED_EXPLANATION_LANGUAGE_CODE = stringPreferencesKey("preferred_explanation_language_code")
        val PER_BOOK_LANGUAGE_OVERRIDES_JSON = stringPreferencesKey("per_book_language_overrides_json")
        val FIREBASE_SYNC_ENABLED = booleanPreferencesKey("firebase_sync_enabled")
        val SETTING_UPDATED_AT_JSON = stringPreferencesKey("setting_updated_at_json")
        val SETTINGS_UPDATED_AT = stringPreferencesKey("settings_updated_at")
        val FIREBASE_CONFIG_OVERRIDE_JSON = stringPreferencesKey("firebase_config_override_json")
    }

    companion object {
        /**
         * Corruption handler replacing unreadable DataStore files with [emptyPreferences]
         * so startup and `dataStore.edit { ... }` recover cleanly without crashing.
         */
        fun corruptionHandler(): ReplaceFileCorruptionHandler<Preferences> =
            ReplaceFileCorruptionHandler { emptyPreferences() }

        /**
         * Merges an optional local [overrideConfig] onto build-time [defaultConfig] field by field
         * so overriding a subset of Firebase fields preserves the remaining build defaults.
         */
        fun resolveEffectiveFirebaseConfig(
            defaultConfig: FirebaseConfig,
            overrideConfig: FirebaseConfig?,
        ): FirebaseConfig {
            if (overrideConfig == null) return defaultConfig
            return FirebaseConfig(
                apiKey = overrideConfig.apiKey.trim().ifBlank { defaultConfig.apiKey.trim() },
                projectId = overrideConfig.projectId.trim().ifBlank { defaultConfig.projectId.trim() },
                appId = overrideConfig.appId.trim().ifBlank { defaultConfig.appId.trim() },
                storageBucket = overrideConfig.storageBucket.trim()
                    .ifBlank { defaultConfig.storageBucket.trim() },
                messagingSenderId = overrideConfig.messagingSenderId.trim()
                    .ifBlank { defaultConfig.messagingSenderId.trim() },
                googleWebClientId = overrideConfig.googleWebClientId.trim()
                    .ifBlank { defaultConfig.googleWebClientId.trim() },
            )
        }
    }
}
