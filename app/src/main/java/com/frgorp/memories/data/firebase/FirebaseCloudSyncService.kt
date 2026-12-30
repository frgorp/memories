package com.frgorp.memories.data.firebase

import android.content.Context
import com.frgorp.memories.domain.CloudSyncService
import com.frgorp.memories.domain.ConversationRepository
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.domain.SettingsRepository
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.FirestorePaths
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.SyncableSettings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.time.Instant

/**
 * Abstraction over Firebase Auth and Cloud Firestore operations so [FirebaseCloudSyncService]
 * can execute real Android Firebase calls in production and deterministic fakes in JVM unit tests.
 */
internal interface CloudSyncBackend {
    val isConfigured: Boolean

    fun reconfigure(config: FirebaseConfig, onAuthStateChanged: (AuthUser?) -> Unit): Boolean

    fun currentUser(): AuthUser?

    suspend fun signInWithGoogleIdToken(idToken: String): AuthUser

    suspend fun signOut()

    fun close() = Unit

    suspend fun fetchPreferences(uid: String): Map<String, Any?>?

    suspend fun upsertPreferences(uid: String, data: Map<String, Any?>)

    suspend fun fetchConversations(uid: String): List<Map<String, Any?>>

    suspend fun upsertConversationsBatch(uid: String, items: List<Pair<String, Map<String, Any?>>>)

    suspend fun deleteConversation(uid: String, conversationId: String) = Unit

    suspend fun fetchReferences(uid: String): List<Map<String, Any?>>

    suspend fun upsertReferencesBatch(uid: String, items: List<Pair<String, Map<String, Any?>>>)

    suspend fun deleteReference(uid: String, referenceId: String) = Unit
}

/**
 * Production Android Firebase SDK backend powered by [FirebaseRuntimeManager].
 *
 * Firestore paths match [FirestorePaths] and `firestore.rules` 1:1:
 * - `users/{uid}/meta/preferences` (`SetOptions.mergeFields(...)`, non-secret [SyncableSettings] only,
 *   replacing top-level maps like `perBookLanguageOverrides` atomically so cleared keys never resurrect)
 * - `users/{uid}/conversations/{conversationId}` (sanitized, chunked `WriteBatch <= 450`)
 * - `users/{uid}/references/{referenceId}` (chunked `WriteBatch <= 450`)
 *
 * Zero PII is written to `users/{uid}` root documents.
 */
internal class AndroidFirebaseBackend(
    private val runtimeManager: FirebaseRuntimeManager,
) : CloudSyncBackend {

    private val listenerLock = Any()
    private var attachedAuth: FirebaseAuth? = null
    private var authStateListener: FirebaseAuth.AuthStateListener? = null

    internal val hasAttachedAuthListener: Boolean
        get() = synchronized(listenerLock) { attachedAuth != null && authStateListener != null }

    override val isConfigured: Boolean
        get() = runtimeManager.isConfigured

    override fun reconfigure(
        config: FirebaseConfig,
        onAuthStateChanged: (AuthUser?) -> Unit,
    ): Boolean {
        synchronized(listenerLock) {
            detachAuthListenerLocked()
            val active = runtimeManager.reconfigure(config)
            if (!active) {
                return false
            }
            val auth = runtimeManager.getAuth() ?: return false
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val rawUser = firebaseAuth.currentUser
                if (rawUser != null && !rawUser.isGoogleSignedIn()) {
                    runCatching { firebaseAuth.signOut() }
                    onAuthStateChanged(null)
                } else {
                    onAuthStateChanged(rawUser?.toGoogleAuthUserOrNull())
                }
            }
            auth.addAuthStateListener(listener)
            attachedAuth = auth
            authStateListener = listener
            return true
        }
    }

    override fun currentUser(): AuthUser? {
        val auth = runtimeManager.getAuth() ?: return null
        val rawUser = auth.currentUser ?: return null
        if (!rawUser.isGoogleSignedIn()) {
            runCatching { auth.signOut() }
            return null
        }
        return rawUser.toGoogleAuthUserOrNull()
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): AuthUser {
        val auth = requireAuth()
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = auth.signInWithCredential(credential).await()
        val rawUser = result.user ?: auth.currentUser
            ?: throw MemoriesException.SyncError("Firebase Google Sign-In completed without a user.")
        val googleUser = rawUser.toGoogleAuthUserOrNull()
        if (googleUser == null) {
            runCatching { auth.signOut() }
            throw MemoriesException.SyncError(
                message = "Only Google Sign-In is supported for Memories cloud sync.",
                isRetryable = false,
            )
        }
        return googleUser
    }

    override suspend fun signOut() {
        runtimeManager.getAuth()?.signOut()
    }

    override fun close() {
        synchronized(listenerLock) {
            detachAuthListenerLocked()
        }
    }

    override suspend fun fetchPreferences(uid: String): Map<String, Any?>? {
        val db = requireFirestore()
        val snapshot = db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.META_SUBCOLLECTION)
            .document(FirestorePaths.PREFERENCES_DOC)
            .get()
            .await()
        return if (snapshot.exists()) snapshot.data else null
    }

    override suspend fun upsertPreferences(uid: String, data: Map<String, Any?>) {
        require(!FirestoreCodec.containsForbiddenCloudKey(data)) {
            "Refusing to write forbidden secret or local-only keys to Firestore preferences."
        }
        val db = requireFirestore()
        db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.META_SUBCOLLECTION)
            .document(FirestorePaths.PREFERENCES_DOC)
            .set(data, preferencesWriteOptions(data))
            .await()
    }

    override suspend fun fetchConversations(uid: String): List<Map<String, Any?>> {
        val db = requireFirestore()
        val snapshot = db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.CONVERSATIONS_SUBCOLLECTION)
            .get()
            .await()
        return snapshot.documents.mapNotNull { it.data }
    }

    override suspend fun upsertConversationsBatch(
        uid: String,
        items: List<Pair<String, Map<String, Any?>>>,
    ) {
        if (items.isEmpty()) return
        val db = requireFirestore()
        val collectionRef = db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.CONVERSATIONS_SUBCOLLECTION)

        for (chunk in SyncMergeEngine.chunkForWriteBatch(items)) {
            val batch = db.batch()
            for ((docId, data) in chunk) {
                require(!FirestoreCodec.containsForbiddenCloudKey(data)) {
                    "Refusing to write forbidden secret or local-only keys to Firestore conversation $docId."
                }
                batch.set(collectionRef.document(docId), data, SetOptions.merge())
            }
            batch.commit().await()
        }
    }

    override suspend fun deleteConversation(uid: String, conversationId: String) {
        val cleanId = conversationId.trim()
        if (cleanId.isEmpty()) return
        val db = requireFirestore()
        db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.CONVERSATIONS_SUBCOLLECTION)
            .document(cleanId)
            .delete()
            .await()
    }

    override suspend fun fetchReferences(uid: String): List<Map<String, Any?>> {
        val db = requireFirestore()
        val snapshot = db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.REFERENCES_SUBCOLLECTION)
            .get()
            .await()
        return snapshot.documents.mapNotNull { it.data }
    }

    override suspend fun upsertReferencesBatch(
        uid: String,
        items: List<Pair<String, Map<String, Any?>>>,
    ) {
        if (items.isEmpty()) return
        val db = requireFirestore()
        val collectionRef = db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.REFERENCES_SUBCOLLECTION)

        for (chunk in SyncMergeEngine.chunkForWriteBatch(items)) {
            val batch = db.batch()
            for ((docId, data) in chunk) {
                require(!FirestoreCodec.containsForbiddenCloudKey(data)) {
                    "Refusing to write forbidden secret or local-only keys to Firestore reference $docId."
                }
                batch.set(collectionRef.document(docId), data, SetOptions.merge())
            }
            batch.commit().await()
        }
    }

    override suspend fun deleteReference(uid: String, referenceId: String) {
        val cleanId = referenceId.trim()
        if (cleanId.isEmpty()) return
        val db = requireFirestore()
        db.collection(FirestorePaths.USERS_COLLECTION)
            .document(uid)
            .collection(FirestorePaths.REFERENCES_SUBCOLLECTION)
            .document(cleanId)
            .delete()
            .await()
    }

    private fun requireAuth(): FirebaseAuth =
        runtimeManager.getAuth() ?: throw MemoriesException.FirebaseNotConfigured()

    private fun requireFirestore(): FirebaseFirestore =
        runtimeManager.getFirestore() ?: throw MemoriesException.FirebaseNotConfigured()

    private fun detachAuthListenerLocked() {
        val auth = attachedAuth
        val listener = authStateListener
        if (auth != null && listener != null) {
            runCatching { auth.removeAuthStateListener(listener) }
        }
        attachedAuth = null
        authStateListener = null
    }

    private fun FirebaseUser.isGoogleSignedIn(): Boolean =
        !isAnonymous && providerData.any { info ->
            info.providerId == GoogleAuthProvider.PROVIDER_ID
        }

    /**
     * Projects [FirebaseUser] down to a zero-PII [AuthUser] carrying only UID + Google provider ID.
     * Email, display name, phone number, and photo URL are intentionally never accessed or stored.
     */
    private fun FirebaseUser.toGoogleAuthUserOrNull(): AuthUser? {
        if (!isGoogleSignedIn()) return null
        return AuthUser(
            uid = uid,
            providerId = AuthUser.GOOGLE_PROVIDER_ID,
        )
    }

    companion object {
        /**
         * Uses top-level [SetOptions.mergeFields] rather than recursive [SetOptions.merge] so
         * nested maps (`perBookLanguageOverrides`, `settingUpdatedAt`) are replaced atomically
         * when keys are removed while still preserving unknown sibling fields.
         */
        internal fun preferencesWriteOptions(data: Map<String, Any?>): SetOptions =
            SetOptions.mergeFields(data.keys.toList())
    }
}

/**
 * Production implementation of [CloudSyncService] mirroring Penpal's local-first, zero-PII,
 * zero-secret-sync, per-setting LWW Firebase architecture.
 */
class FirebaseCloudSyncService internal constructor(
    private val backend: CloudSyncBackend,
    private val settingsRepository: SettingsRepository,
    private val conversationRepository: ConversationRepository,
    initialConfig: FirebaseConfig = settingsRepository.effectiveFirebaseConfig.value,
    private val clock: () -> Instant = { Instant.now() },
    private val clearCredentialStateAction: suspend () -> Unit = {},
) : CloudSyncService {

    constructor(
        context: Context,
        settingsRepository: SettingsRepository,
        conversationRepository: ConversationRepository,
        initialConfig: FirebaseConfig = settingsRepository.effectiveFirebaseConfig.value,
        clock: () -> Instant = { Instant.now() },
    ) : this(
        backend = AndroidFirebaseBackend(FirebaseRuntimeManager(context.applicationContext)),
        settingsRepository = settingsRepository,
        conversationRepository = conversationRepository,
        initialConfig = initialConfig,
        clock = clock,
        clearCredentialStateAction = {
            GoogleSignInHelper().clearCredentialState(context.applicationContext)
        },
    )

    constructor(
        runtimeManager: FirebaseRuntimeManager,
        settingsRepository: SettingsRepository,
        conversationRepository: ConversationRepository,
        initialConfig: FirebaseConfig = settingsRepository.effectiveFirebaseConfig.value,
        clock: () -> Instant = { Instant.now() },
    ) : this(
        backend = AndroidFirebaseBackend(runtimeManager),
        settingsRepository = settingsRepository,
        conversationRepository = conversationRepository,
        initialConfig = initialConfig,
        clock = clock,
        clearCredentialStateAction = {
            GoogleSignInHelper().clearCredentialState(runtimeManager.applicationContext)
        },
    )

    private val syncMutex = Mutex()

    private val _authUser = MutableStateFlow<AuthUser?>(null)
    override val authUser: StateFlow<AuthUser?> = _authUser.asStateFlow()

    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.Disabled)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    override val isConfigured: Boolean
        get() = backend.isConfigured

    init {
        reconfigure(initialConfig)
    }

    override fun reconfigure(config: FirebaseConfig) {
        val active = backend.reconfigure(config) { updatedUser ->
            handleAuthStateChanged(updatedUser)
        }
        if (!active) {
            _authUser.value = null
            _syncStatus.value = SyncStatus.Disabled
            return
        }
        val current = backend.currentUser()?.takeIf { it.isGoogleProvider }
        _authUser.value = current
        _syncStatus.value = if (current == null) {
            SyncStatus.SignedOut
        } else {
            SyncStatus.OfflineLocal("Signed in with Google — ready to sync")
        }
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUser> {
        if (!isConfigured) {
            _syncStatus.value = SyncStatus.Disabled
            return Result.failure(MemoriesException.FirebaseNotConfigured())
        }
        val trimmed = idToken.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(
                MemoriesException.SyncError(
                    message = "Google Sign-In ID token was empty.",
                    isRetryable = false,
                ),
            )
        }
        return try {
            val user = backend.signInWithGoogleIdToken(trimmed)
            if (!user.isGoogleProvider) {
                runCatching { backend.signOut() }
                _authUser.value = null
                val error = MemoriesException.SyncError(
                    message = "Only Google Sign-In is supported for Memories cloud sync.",
                    isRetryable = false,
                )
                _syncStatus.value = SyncStatus.Error(error.message, isRetryable = false)
                return Result.failure(error)
            }
            _authUser.value = user
            _syncStatus.value = SyncStatus.OfflineLocal("Signed in with Google — ready to sync")
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = mapSyncFailure("Google Sign-In failed", e)
            _syncStatus.value = SyncStatus.Error(mapped.message, mapped.isRetryable)
            Result.failure(mapped)
        }
    }

    override suspend fun signOut() {
        if (isConfigured) {
            runCatching { backend.signOut() }
        }
        try {
            clearCredentialStateAction()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Best-effort non-fatal cleanup when Credential Manager is unavailable (e.g. unit tests).
        }
        _authUser.value = null
        _syncStatus.value = if (isConfigured) SyncStatus.SignedOut else SyncStatus.Disabled
    }

    override fun close() {
        backend.close()
    }

    internal val hasAttachedAuthListener: Boolean
        get() = (backend as? AndroidFirebaseBackend)?.hasAttachedAuthListener == true

    override suspend fun syncSettings(localSettings: AppSettings): Result<SyncableSettings> =
        syncMutex.withLock {
            if (!isConfigured) {
                _syncStatus.value = SyncStatus.Disabled
                return@withLock Result.success(localSettings.toSyncableSettings())
            }
            if (!localSettings.firebaseSyncEnabled) {
                _syncStatus.value = SyncStatus.OfflineLocal("Cloud sync is paused in Settings")
                return@withLock Result.success(localSettings.toSyncableSettings())
            }
            val user = resolveSignedInUser() ?: run {
                _syncStatus.value = SyncStatus.SignedOut
                return@withLock Result.success(localSettings.toSyncableSettings())
            }

            _syncStatus.value = SyncStatus.Syncing("Syncing settings…")
            try {
                val merged = syncSettingsInternal(user.uid, localSettings)
                _syncStatus.value = SyncStatus.Synced(user, clock().toEpochMilli())
                Result.success(merged)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleSyncException("Failed to sync settings", e)
            }
        }

    override suspend fun syncConversations(
        localConversations: List<Conversation>,
    ): Result<List<Conversation>> = syncMutex.withLock {
        if (!isConfigured) {
            _syncStatus.value = SyncStatus.Disabled
            return@withLock Result.success(localConversations)
        }
        if (!settingsRepository.settings.value.firebaseSyncEnabled) {
            _syncStatus.value = SyncStatus.OfflineLocal("Cloud sync is paused in Settings")
            return@withLock Result.success(localConversations)
        }
        val user = resolveSignedInUser() ?: run {
            _syncStatus.value = SyncStatus.SignedOut
            return@withLock Result.success(localConversations)
        }

        _syncStatus.value = SyncStatus.Syncing("Syncing conversations…")
        try {
            val merged = syncConversationsInternal(user.uid, localConversations)
            _syncStatus.value = SyncStatus.Synced(user, clock().toEpochMilli())
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleSyncException("Failed to sync conversations", e)
        }
    }

    override suspend fun syncSavedReferences(
        localReferences: List<SavedReference>,
    ): Result<List<SavedReference>> = syncMutex.withLock {
        if (!isConfigured) {
            _syncStatus.value = SyncStatus.Disabled
            return@withLock Result.success(localReferences)
        }
        if (!settingsRepository.settings.value.firebaseSyncEnabled) {
            _syncStatus.value = SyncStatus.OfflineLocal("Cloud sync is paused in Settings")
            return@withLock Result.success(localReferences)
        }
        val user = resolveSignedInUser() ?: run {
            _syncStatus.value = SyncStatus.SignedOut
            return@withLock Result.success(localReferences)
        }

        _syncStatus.value = SyncStatus.Syncing("Syncing saved references…")
        try {
            val merged = syncSavedReferencesInternal(user.uid, localReferences)
            _syncStatus.value = SyncStatus.Synced(user, clock().toEpochMilli())
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleSyncException("Failed to sync saved references", e)
        }
    }

    override suspend fun syncAll(): Result<Unit> = syncMutex.withLock {
        if (!isConfigured) {
            _syncStatus.value = SyncStatus.Disabled
            return@withLock Result.success(Unit)
        }
        val localSettings = settingsRepository.settings.value
        if (!localSettings.firebaseSyncEnabled) {
            _syncStatus.value = SyncStatus.OfflineLocal("Cloud sync is paused in Settings")
            return@withLock Result.success(Unit)
        }
        val user = resolveSignedInUser() ?: run {
            _syncStatus.value = SyncStatus.SignedOut
            return@withLock Result.success(Unit)
        }

        _syncStatus.value = SyncStatus.Syncing("Syncing Memories with Firebase…")
        try {
            conversationRepository.awaitLoaded()
            syncSettingsInternal(user.uid, localSettings)
            syncConversationsInternal(user.uid, conversationRepository.conversations.value)
            syncSavedReferencesInternal(user.uid, conversationRepository.savedReferences.value)
            _syncStatus.value = SyncStatus.Synced(user, clock().toEpochMilli())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleSyncException("Firebase sync failed", e)
        }
    }

    private suspend fun syncSettingsInternal(
        uid: String,
        localSettings: AppSettings,
    ): SyncableSettings {
        val remoteRaw = backend.fetchPreferences(uid)
        val remoteSyncable = remoteRaw?.let(FirestoreCodec::fromFirestoreSettingsMap)
        val mergeResult = SyncMergeEngine.mergeSettings(
            local = localSettings,
            remote = remoteSyncable,
            nowIso = clock().toString(),
        )
        if (mergeResult.localChanged) {
            settingsRepository.mergeCloudSettings(mergeResult.mergedSyncable)
        }
        if (mergeResult.shouldPushToRemote) {
            val payload = FirestoreCodec.toFirestoreMap(mergeResult.mergedSyncable)
            backend.upsertPreferences(uid, payload)
        }
        return mergeResult.mergedSyncable
    }

    private suspend fun syncConversationsInternal(
        uid: String,
        localConversations: List<Conversation>,
    ): List<Conversation> {
        conversationRepository.awaitLoaded()
        val remoteDocs = backend.fetchConversations(uid)
        val remoteConversations = remoteDocs.mapNotNull(FirestoreCodec::fromFirestoreConversationMap)
        val tombstones = conversationRepository.deletedConversationTombstones()
        val mergeResult = SyncMergeEngine.mergeConversations(
            local = localConversations,
            remote = remoteConversations,
            deletedTombstones = tombstones,
        )
        for (id in mergeResult.tombstonesToClear) {
            conversationRepository.clearConversationTombstone(id)
        }
        if (mergeResult.localChanged) {
            conversationRepository.upsertFromCloud(mergeResult.mergedLocal)
        }
        for (id in mergeResult.conversationIdsToDeleteRemotely) {
            backend.deleteConversation(uid, id)
        }
        if (mergeResult.conversationsToPush.isNotEmpty()) {
            val batchItems = mergeResult.conversationsToPush.map { conv ->
                conv.id to FirestoreCodec.toFirestoreMap(conv)
            }
            backend.upsertConversationsBatch(uid, batchItems)
        }
        return mergeResult.mergedLocal
    }

    private suspend fun syncSavedReferencesInternal(
        uid: String,
        localReferences: List<SavedReference>,
    ): List<SavedReference> {
        conversationRepository.awaitLoaded()
        val remoteDocs = backend.fetchReferences(uid)
        val remoteReferences = remoteDocs.mapNotNull(FirestoreCodec::fromFirestoreReferenceMap)
        val tombstones = conversationRepository.deletedReferenceTombstones()
        val mergeResult = SyncMergeEngine.mergeSavedReferencesDetailed(
            local = localReferences,
            remote = remoteReferences,
            deletedTombstones = tombstones,
        )
        for (id in mergeResult.tombstonesToClear) {
            conversationRepository.clearReferenceTombstone(id)
        }
        if (mergeResult.localChanged) {
            conversationRepository.upsertReferencesFromCloud(mergeResult.merged)
        }
        for (id in mergeResult.referenceIdsToDeleteRemotely) {
            backend.deleteReference(uid, id)
        }
        if (mergeResult.referencesToPush.isNotEmpty()) {
            val batchItems = mergeResult.referencesToPush.map { ref ->
                ref.id to FirestoreCodec.toFirestoreMap(ref)
            }
            backend.upsertReferencesBatch(uid, batchItems)
        }
        return mergeResult.merged
    }

    private suspend fun resolveSignedInUser(): AuthUser? {
        val current = _authUser.value ?: backend.currentUser()
        if (current != null && !current.isGoogleProvider) {
            runCatching { backend.signOut() }
            _authUser.value = null
            return null
        }
        if (current != null && _authUser.value != current) {
            _authUser.value = current
        }
        return current
    }

    private fun handleAuthStateChanged(user: AuthUser?) {
        val validGoogleUser = user?.takeIf { it.isGoogleProvider }
        _authUser.value = validGoogleUser
        if (!isConfigured) {
            _syncStatus.value = SyncStatus.Disabled
        } else if (validGoogleUser == null) {
            _syncStatus.value = SyncStatus.SignedOut
        } else if (_syncStatus.value is SyncStatus.SignedOut || _syncStatus.value is SyncStatus.Disabled) {
            _syncStatus.value = SyncStatus.OfflineLocal("Signed in with Google — ready to sync")
        }
    }

    private fun <T> handleSyncException(prefix: String, error: Exception): Result<T> {
        val mapped = mapSyncFailure(prefix, error)
        if (isOfflineError(error)) {
            _syncStatus.value = SyncStatus.OfflineLocal("Offline — changes saved locally")
        } else {
            _syncStatus.value = SyncStatus.Error(mapped.message, mapped.isRetryable)
        }
        return Result.failure(mapped)
    }

    private fun isOfflineError(error: Throwable): Boolean {
        if (error is IOException) return true
        if (error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.UNAVAILABLE
        ) {
            return true
        }
        val msg = error.message.orEmpty().lowercase()
        return msg.contains("offline") ||
            msg.contains("unavailable") ||
            msg.contains("unable to resolve host") ||
            msg.contains("network")
    }

    private fun mapSyncFailure(prefix: String, error: Exception): MemoriesException {
        if (error is MemoriesException) return error
        val detail = error.message?.trim()?.takeIf { it.isNotEmpty() }
        val message = if (detail != null) "$prefix: $detail" else prefix
        return MemoriesException.SyncError(
            message = message,
            isRetryable = isOfflineError(error) || error !is SecurityException,
            cause = error,
        )
    }
}
