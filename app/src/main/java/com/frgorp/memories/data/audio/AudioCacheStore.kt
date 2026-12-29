package com.frgorp.memories.data.audio

import android.content.Context
import com.frgorp.memories.model.SynthesizedAudio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Device-local cache for synthesized Gemini TTS `.wav` audio files under
 * `context.filesDir/audio_cache/{conversationId}/{messageId}.wav`.
 *
 * Cached paths are strictly device-local and stripped before Firestore sync.
 */
class AudioCacheStore(
    private val cacheRootDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(context: Context) : this(
        cacheRootDir = File(context.applicationContext.filesDir, AUDIO_CACHE_DIR_NAME),
    )

    fun audioFile(conversationId: String, messageId: String): File {
        val convDir = File(cacheRootDir, sanitizeSegment(conversationId))
        return File(convDir, "${sanitizeSegment(messageId)}.wav")
    }

    suspend fun saveWav(
        conversationId: String,
        messageId: String,
        audioBytes: ByteArray,
    ): File = withContext(ioDispatcher) {
        require(audioBytes.isNotEmpty()) { "Cannot cache empty audio payload." }
        val target = audioFile(conversationId, messageId)
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }

        val tmpFile = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        try {
            tmpFile.writeBytes(audioBytes)
            if (target.exists()) {
                target.delete()
            }
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
        target
    }

    /**
     * Persists a [SynthesizedAudio] payload to the conversation's local `.wav` cache,
     * wrapping raw PCM bytes in a 44-byte RIFF/WAVE header if not yet WAV-framed.
     */
    suspend fun saveSynthesizedAudio(
        conversationId: String,
        messageId: String,
        audio: SynthesizedAudio,
    ): File {
        val bytesToWrite = if (
            !audio.isWavEncoded &&
            PcmWavCodec.isRawPcmMimeType(audio.mimeType) &&
            !PcmWavCodec.isWavHeader(audio.audioBytes)
        ) {
            PcmWavCodec.wrapPcm16MonoAsWav(audio.audioBytes, audio.sampleRateHz)
        } else {
            audio.audioBytes
        }
        return saveWav(
            conversationId = conversationId,
            messageId = messageId,
            audioBytes = bytesToWrite,
        )
    }

    suspend fun read(conversationId: String, messageId: String): ByteArray? = withContext(ioDispatcher) {
        val file = audioFile(conversationId, messageId)
        if (file.isFile && file.length() > 0L) file.readBytes() else null
    }

    suspend fun findExistingPath(conversationId: String, messageId: String): String? = withContext(ioDispatcher) {
        val file = audioFile(conversationId, messageId)
        if (file.isFile && file.length() > 0L) file.absolutePath else null
    }

    suspend fun deleteMessageAudio(conversationId: String, messageId: String): Boolean = withContext(ioDispatcher) {
        val file = audioFile(conversationId, messageId)
        if (!file.exists()) return@withContext false
        val deleted = file.delete()
        val parent = file.parentFile
        if (parent != null && parent.isDirectory && parent.listFiles().isNullOrEmpty()) {
            parent.delete()
        }
        deleted
    }

    suspend fun deleteConversationAudio(conversationId: String): Boolean = withContext(ioDispatcher) {
        val convDir = File(cacheRootDir, sanitizeSegment(conversationId))
        if (!convDir.exists()) return@withContext false
        convDir.deleteRecursively()
    }

    suspend fun clearAll(): Boolean = withContext(ioDispatcher) {
        if (!cacheRootDir.exists()) return@withContext false
        cacheRootDir.deleteRecursively()
    }

    private fun sanitizeSegment(raw: String): String {
        val cleaned = raw.trim()
            .replace(SAFE_SEGMENT_REGEX, "_")
            .trim('.', '_')
        return cleaned.ifEmpty { "item_${raw.hashCode().toUInt().toString(16).lowercase(Locale.US)}" }
    }

    companion object {
        const val AUDIO_CACHE_DIR_NAME: String = "audio_cache"
        private val SAFE_SEGMENT_REGEX = Regex("[^A-Za-z0-9._-]+")
    }
}
