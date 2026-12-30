package com.frgorp.memories.model

import kotlinx.serialization.Serializable

/**
 * Canonical Cloud Firestore paths matching `firestore.rules` and Penpal's per-UID isolation model.
 */
object FirestorePaths {
    const val USERS_COLLECTION: String = "users"
    const val META_SUBCOLLECTION: String = "meta"
    const val PREFERENCES_DOC: String = "preferences"
    const val CONVERSATIONS_SUBCOLLECTION: String = "conversations"
    const val REFERENCES_SUBCOLLECTION: String = "references"
    const val PASSAGES_SUBCOLLECTION: String = "passages"

    fun preferencesPath(uid: String): String =
        "$USERS_COLLECTION/$uid/$META_SUBCOLLECTION/$PREFERENCES_DOC"

    fun conversationsCollectionPath(uid: String): String =
        "$USERS_COLLECTION/$uid/$CONVERSATIONS_SUBCOLLECTION"

    fun referencesCollectionPath(uid: String): String =
        "$USERS_COLLECTION/$uid/$REFERENCES_SUBCOLLECTION"
}

/**
 * Programmatic Firebase configuration hydrated from `BuildConfig` or optional local settings override.
 * Never logs raw [apiKey].
 */
@Serializable
data class FirebaseConfig(
    val apiKey: String = "",
    val projectId: String = "",
    val appId: String = "",
    val storageBucket: String = "",
    val messagingSenderId: String = "",
    val googleWebClientId: String = "",
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && projectId.isNotBlank() && appId.isNotBlank()

    val hasGoogleSignInConfigured: Boolean
        get() = isConfigured && googleWebClientId.isNotBlank()

    fun redactedSummary(): String =
        "FirebaseConfig(projectId=${projectId.ifBlank { "<unset>" }}, configured=$isConfigured, googleSignIn=$hasGoogleSignInConfigured)"
}

/**
 * Non-secret settings document persisted in Firestore at `users/{uid}/meta/preferences`.
 *
 * Zero-Secret-Sync Invariant:
 * BYOK [AppSettings.geminiApiKey] and [AppSettings.firebaseConfigOverride] are intentionally
 * omitted from this type so they can never be uploaded to Firestore.
 */
@Serializable
data class SyncableSettings(
    val chatModel: String = GeminiModels.DEFAULT_CHAT_MODEL,
    val ttsModel: String = GeminiModels.DEFAULT_TTS_MODEL,
    val autoSpeakReplies: Boolean = true,
    val accentPolicy: AccentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
    val accentIntensity: AccentIntensity = AccentIntensity.MODERATE,
    val usePromptedVoiceDesign: Boolean = false,
    val showPrimarySourceCitations: Boolean = true,
    val strictPrimarySourceMode: Boolean = true,
    val speechLocale: String = "en-US",
    val defaultResponseLanguageMode: ResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
    val preferredExplanationLanguageCode: String = LanguageCatalog.DEFAULT_EXPLANATION_LANGUAGE_CODE,
    val perBookLanguageOverrides: Map<String, ResponseLanguageMode> = emptyMap(),
    val firebaseSyncEnabled: Boolean = true,
    val settingUpdatedAt: Map<String, String> = emptyMap(),
    val settingsUpdatedAt: String? = null,
) {
    /**
     * Canonical keys for per-setting UTC ISO-8601 LWW timestamps in [settingUpdatedAt].
     */
    object Keys {
        const val CHAT_MODEL = "chatModel"
        const val TTS_MODEL = "ttsModel"
        const val AUTO_SPEAK_REPLIES = "autoSpeakReplies"
        const val ACCENT_POLICY = "accentPolicy"
        const val ACCENT_INTENSITY = "accentIntensity"
        const val USE_PROMPTED_VOICE_DESIGN = "usePromptedVoiceDesign"
        const val SHOW_PRIMARY_SOURCE_CITATIONS = "showPrimarySourceCitations"
        const val STRICT_PRIMARY_SOURCE_MODE = "strictPrimarySourceMode"
        const val SPEECH_LOCALE = "speechLocale"
        const val DEFAULT_RESPONSE_LANGUAGE_MODE = "defaultResponseLanguageMode"
        const val PREFERRED_EXPLANATION_LANGUAGE_CODE = "preferredExplanationLanguageCode"
        const val PER_BOOK_LANGUAGE_OVERRIDES = "perBookLanguageOverrides"
        const val FIREBASE_SYNC_ENABLED = "firebaseSyncEnabled"

        val ALL: Set<String> = setOf(
            CHAT_MODEL,
            TTS_MODEL,
            AUTO_SPEAK_REPLIES,
            ACCENT_POLICY,
            ACCENT_INTENSITY,
            USE_PROMPTED_VOICE_DESIGN,
            SHOW_PRIMARY_SOURCE_CITATIONS,
            STRICT_PRIMARY_SOURCE_MODE,
            SPEECH_LOCALE,
            DEFAULT_RESPONSE_LANGUAGE_MODE,
            PREFERRED_EXPLANATION_LANGUAGE_CODE,
            PER_BOOK_LANGUAGE_OVERRIDES,
            FIREBASE_SYNC_ENABLED,
        )
    }
}

/**
 * Full on-device application settings persisted in local DataStore.
 *
 * Security Invariant:
 * [geminiApiKey] is BYOK and local-only; it is NEVER uploaded to Firestore.
 */
@Serializable
data class AppSettings(
    val geminiApiKey: String = "",
    val chatModel: String = GeminiModels.DEFAULT_CHAT_MODEL,
    val ttsModel: String = GeminiModels.DEFAULT_TTS_MODEL,
    val autoSpeakReplies: Boolean = true,
    val accentPolicy: AccentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
    val accentIntensity: AccentIntensity = AccentIntensity.MODERATE,
    val usePromptedVoiceDesign: Boolean = false,
    val showPrimarySourceCitations: Boolean = true,
    val strictPrimarySourceMode: Boolean = true,
    val speechLocale: String = "en-US",
    val defaultResponseLanguageMode: ResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
    val preferredExplanationLanguageCode: String = LanguageCatalog.DEFAULT_EXPLANATION_LANGUAGE_CODE,
    val perBookLanguageOverrides: Map<String, ResponseLanguageMode> = emptyMap(),
    val firebaseSyncEnabled: Boolean = true,
    val settingUpdatedAt: Map<String, String> = emptyMap(),
    val settingsUpdatedAt: String? = null,
    val firebaseConfigOverride: FirebaseConfig? = null,
) {
    /**
     * Projects local settings down to the non-secret cloud payload (matching Penpal's `pickSyncableSettings`).
     */
    fun toSyncableSettings(): SyncableSettings = SyncableSettings(
        chatModel = chatModel,
        ttsModel = ttsModel,
        autoSpeakReplies = autoSpeakReplies,
        accentPolicy = accentPolicy,
        accentIntensity = accentIntensity,
        usePromptedVoiceDesign = usePromptedVoiceDesign,
        showPrimarySourceCitations = showPrimarySourceCitations,
        strictPrimarySourceMode = strictPrimarySourceMode,
        speechLocale = speechLocale,
        defaultResponseLanguageMode = defaultResponseLanguageMode,
        preferredExplanationLanguageCode = preferredExplanationLanguageCode,
        perBookLanguageOverrides = perBookLanguageOverrides,
        firebaseSyncEnabled = firebaseSyncEnabled,
        settingUpdatedAt = settingUpdatedAt,
        settingsUpdatedAt = settingsUpdatedAt,
    )

    /**
     * Applies merged cloud preferences while strictly preserving local-only secrets and overrides.
     */
    fun applySyncableSettings(syncable: SyncableSettings): AppSettings = copy(
        chatModel = syncable.chatModel,
        ttsModel = syncable.ttsModel,
        autoSpeakReplies = syncable.autoSpeakReplies,
        accentPolicy = syncable.accentPolicy,
        accentIntensity = syncable.accentIntensity,
        usePromptedVoiceDesign = syncable.usePromptedVoiceDesign,
        showPrimarySourceCitations = syncable.showPrimarySourceCitations,
        strictPrimarySourceMode = syncable.strictPrimarySourceMode,
        speechLocale = syncable.speechLocale,
        defaultResponseLanguageMode = syncable.defaultResponseLanguageMode,
        preferredExplanationLanguageCode = syncable.preferredExplanationLanguageCode,
        perBookLanguageOverrides = syncable.perBookLanguageOverrides,
        firebaseSyncEnabled = syncable.firebaseSyncEnabled,
        settingUpdatedAt = syncable.settingUpdatedAt,
        settingsUpdatedAt = syncable.settingsUpdatedAt,
    )
}

/**
 * Minimal Google Sign-In session identifier.
 *
 * Strict Zero-PII Invariant:
 * User email, display name, photo URL, and phone number are intentionally never retained in
 * memory, local storage, or Cloud Firestore — only the opaque Firebase UID and Google provider ID.
 */
@Serializable
data class AuthUser(
    val uid: String,
    val providerId: String = GOOGLE_PROVIDER_ID,
) {
    val isGoogleProvider: Boolean
        get() = providerId == GOOGLE_PROVIDER_ID

    companion object {
        const val GOOGLE_PROVIDER_ID: String = "google.com"
    }
}

/**
 * Observable cloud sync lifecycle state.
 */
sealed interface SyncStatus {
    data object Disabled : SyncStatus
    data object SignedOut : SyncStatus
    data class Syncing(val message: String = "Syncing with Firebase…") : SyncStatus
    data class Synced(val user: AuthUser, val lastSyncedAtEpochMs: Long) : SyncStatus
    data class OfflineLocal(val reason: String = "Offline — changes saved locally") : SyncStatus
    data class Error(val message: String, val isRetryable: Boolean = true) : SyncStatus
}
