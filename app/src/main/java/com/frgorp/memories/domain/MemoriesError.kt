package com.frgorp.memories.domain

/**
 * Structured domain error hierarchy so Gemini REST, audio, and Firebase sync layers
 * surface actionable, user-friendly diagnostics without leaking raw secrets.
 */
sealed class MemoriesException(
    override val message: String,
    val isRetryable: Boolean = false,
    cause: Throwable? = null,
) : Exception(message, cause) {

    class MissingApiKey(
        message: String = "Add your Gemini API key in Settings to begin a conversation.",
    ) : MemoriesException(message, isRetryable = false)

    class InvalidApiKey(
        message: String = "Gemini rejected the API key. Check your key in Settings.",
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = false, cause = cause)

    class RateLimited(
        message: String = "Gemini API rate limit reached. Please wait a moment and try again.",
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = true, cause = cause)

    class NetworkError(
        message: String = "Network error communicating with Gemini. Check your connection.",
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = true, cause = cause)

    class ApiError(
        val statusCode: Int,
        message: String,
        isRetryable: Boolean = statusCode in 500..599 || statusCode == 408 || statusCode == 429,
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = isRetryable, cause = cause)

    class AudioSynthesisError(
        message: String,
        isRetryable: Boolean = true,
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = isRetryable, cause = cause)

    class AudioPlaybackError(
        message: String,
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = false, cause = cause)

    class FirebaseNotConfigured(
        message: String = "Firebase sync is not configured. Changes remain saved locally on this device.",
    ) : MemoriesException(message, isRetryable = false)

    class SyncError(
        message: String,
        isRetryable: Boolean = true,
        cause: Throwable? = null,
    ) : MemoriesException(message, isRetryable = isRetryable, cause = cause)
}
