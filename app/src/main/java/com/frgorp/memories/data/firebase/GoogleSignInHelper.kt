package com.frgorp.memories.data.firebase

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.frgorp.memories.domain.MemoriesException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException

/**
 * Wraps Jetpack Credential Manager ([GetGoogleIdOption]) to acquire a Google ID token from an
 * Android `Activity` [Context] for Firebase Auth sign-in.
 */
class GoogleSignInHelper {

    /**
     * Launches the native Credential Manager Google Sign-In sheet and returns a verified Google
     * ID token suitable for [com.frgorp.memories.domain.CloudSyncService.signInWithGoogleIdToken].
     */
    suspend fun requestGoogleIdToken(
        activityContext: Context,
        webClientId: String,
        filterByAuthorizedAccounts: Boolean = false,
    ): Result<String> {
        val trimmedClientId = webClientId.trim()
        if (trimmedClientId.isEmpty()) {
            return Result.failure(
                MemoriesException.FirebaseNotConfigured(
                    "Set a Google Web Client ID in .env or Settings to enable Google Sign-In.",
                ),
            )
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(trimmedClientId)
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val response = credentialManager.getCredential(
                context = activityContext,
                request = request,
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleCredential.idToken.trim()
                if (idToken.isEmpty()) {
                    Result.failure(
                        MemoriesException.SyncError(
                            message = "Google Sign-In returned an empty ID token. Verify your Google Web Client ID.",
                            isRetryable = false,
                        ),
                    )
                } else {
                    Result.success(idToken)
                }
            } else {
                Result.failure(
                    MemoriesException.SyncError(
                        message = "Unexpected credential type returned by Google Sign-In.",
                        isRetryable = false,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Result.failure(
                MemoriesException.SyncError(
                    message = "Google Sign-In was cancelled.",
                    isRetryable = false,
                    cause = e,
                ),
            )
        } catch (e: NoCredentialException) {
            Result.failure(
                MemoriesException.SyncError(
                    message = "No Google account credential is available on this device. Add a Google account in Android Settings to enable cloud sync, or continue using Memories locally.",
                    isRetryable = false,
                    cause = e,
                ),
            )
        } catch (e: GoogleIdTokenParsingException) {
            Result.failure(
                MemoriesException.SyncError(
                    message = "Unable to parse the Google ID token returned by Credential Manager.",
                    isRetryable = false,
                    cause = e,
                ),
            )
        } catch (e: GetCredentialException) {
            Result.failure(
                MemoriesException.SyncError(
                    message = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                        ?: "Google Sign-In failed. Check your Firebase OAuth configuration.",
                    isRetryable = true,
                    cause = e,
                ),
            )
        } catch (e: Exception) {
            Result.failure(
                MemoriesException.SyncError(
                    message = e.message?.takeIf { it.isNotBlank() } ?: "Google Sign-In failed.",
                    isRetryable = true,
                    cause = e,
                ),
            )
        }
    }

    /**
     * Clears Credential Manager cached state after signing out of Firebase Auth.
     */
    suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Best-effort cleanup; ignore when Credential Manager is unavailable.
        }
    }
}
