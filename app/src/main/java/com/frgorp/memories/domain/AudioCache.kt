package com.frgorp.memories.domain

import com.frgorp.memories.model.SynthesizedAudio

/**
 * Device-local bounded audio cache for synthesized Gemini TTS clips (`.wav` and `.mp3`).
 *
 * Defined in `domain` so `ui` never imports `data` packages while sharing a single
 * unified cache and LRU eviction policy across conversations.
 */
interface AudioCache {

    /**
     * Persists [audio] under [conversationId]/[messageId] (preserving `.mp3` raw or writing
     * valid `.wav` with RIFF/WAVE framing for raw PCM) and returns the cached absolute file path,
     * or `null` if the payload could not be cached.
     */
    suspend fun save(
        conversationId: String,
        messageId: String,
        audio: SynthesizedAudio,
    ): String?

    /**
     * Returns [filePath] if it points to an existing non-empty file, updating its `lastModified`
     * timestamp to record an LRU read hit; returns `null` otherwise.
     */
    suspend fun resolveExistingPath(filePath: String?): String?

    /** Deletes all cached audio files belonging to [conversationId]. */
    suspend fun deleteConversationAudio(conversationId: String)

    /** Deletes all cached audio files across all conversations. */
    suspend fun clearAll()

    companion object {
        val NoOp: AudioCache = object : AudioCache {
            override suspend fun save(
                conversationId: String,
                messageId: String,
                audio: SynthesizedAudio,
            ): String? = null

            override suspend fun resolveExistingPath(filePath: String?): String? = null

            override suspend fun deleteConversationAudio(conversationId: String) = Unit

            override suspend fun clearAll() = Unit
        }
    }
}
