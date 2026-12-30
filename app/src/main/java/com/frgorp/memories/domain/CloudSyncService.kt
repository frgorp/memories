package com.frgorp.memories.domain

import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.SyncableSettings
import kotlinx.coroutines.flow.StateFlow

/**
 * Optional Google-Sign-In-only Firebase Auth + Cloud Firestore synchronization service mirroring
 * Penpal's local-first, strict zero-PII, zero-secret-sync, per-setting LWW architecture.
 *
 * When [isConfigured] is false, all operations degrade cleanly to offline/local mode
 * without crashing or requiring a `google-services.json` file.
 */
interface CloudSyncService {
    val authUser: StateFlow<AuthUser?>

    val syncStatus: StateFlow<SyncStatus>

    val isConfigured: Boolean

    fun reconfigure(config: FirebaseConfig)

    suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUser>

    suspend fun signOut()

    suspend fun syncSettings(localSettings: AppSettings): Result<SyncableSettings>

    suspend fun syncConversations(localConversations: List<Conversation>): Result<List<Conversation>>

    suspend fun syncSavedReferences(localReferences: List<SavedReference>): Result<List<SavedReference>>

    suspend fun syncAll(): Result<Unit>

    /**
     * Releases runtime sync resources such as Firebase Auth state listeners.
     */
    fun close() {}
}
