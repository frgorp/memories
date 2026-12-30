package com.frgorp.memories.data.audio

import android.content.Context
import com.frgorp.memories.domain.AudioCache
import com.frgorp.memories.model.SynthesizedAudio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Device-local bounded LRU cache for synthesized Gemini TTS audio files (`.wav` and `.mp3`)
 * under `context.filesDir/audio_cache/{conversationId}/{messageId}.{wav|mp3}`.
 *
 * - Writes `audio/mpeg` / `audio/mp3` raw as `.mp3` without WAV wrapping.
 * - Passes through WAV bytes as `.wav` and wraps raw PCM via [PcmWavCodec.wrapPcmAsWav].
 * - Enforces a deterministic LRU cap ([maxBytes], default 50 MB) across conversations,
 *   updating `lastModified` on reads and pruning empty conversation directories on eviction.
 * - Cached paths are strictly device-local and stripped before Firestore sync.
 */
class AudioCacheStore(
    private val cacheRootDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : AudioCache {

    constructor(
        context: Context,
        maxBytes: Long = DEFAULT_MAX_BYTES,
    ) : this(
        cacheRootDir = File(context.applicationContext.filesDir, AUDIO_CACHE_DIR_NAME),
        maxBytes = maxBytes,
    )

    private val cacheMutex = Mutex()

    fun audioFile(
        conversationId: String,
        messageId: String,
        extension: String = EXT_WAV,
    ): File {
        val convDir = File(cacheRootDir, sanitizeSegment(conversationId))
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US).ifEmpty { EXT_WAV }
        return File(convDir, "${sanitizeSegment(messageId)}.$cleanExt")
    }

    override suspend fun save(
        conversationId: String,
        messageId: String,
        audio: SynthesizedAudio,
    ): String? {
        if (audio.audioBytes.isEmpty()) return null
        return runCatching {
            saveSynthesizedAudio(conversationId, messageId, audio).absolutePath
        }.getOrNull()
    }

    override suspend fun resolveExistingPath(filePath: String?): String? = withContext(ioDispatcher) {
        val trimmed = filePath?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
        cacheMutex.withLock {
            val file = File(trimmed)
            if (!file.isFile || file.length() <= 0L) return@withLock null
            touchForLru(file)
            file.absolutePath
        }
    }

    suspend fun saveWav(
        conversationId: String,
        messageId: String,
        audioBytes: ByteArray,
    ): File = saveBytesInternal(
        conversationId = conversationId,
        messageId = messageId,
        extension = EXT_WAV,
        audioBytes = audioBytes,
    )

    /**
     * Persists a [SynthesizedAudio] payload to the conversation's local audio cache:
     * - `.mp3` (`audio/mpeg` / `audio/mp3`) is written raw without WAV framing.
     * - `.wav` passes through WAV bytes untouched and wraps raw PCM via [PcmWavCodec.wrapPcmAsWav].
     */
    suspend fun saveSynthesizedAudio(
        conversationId: String,
        messageId: String,
        audio: SynthesizedAudio,
    ): File {
        val isMp3 = isMp3MimeType(audio.mimeType)
        val extension = if (isMp3) EXT_MP3 else EXT_WAV
        val bytesToWrite = when {
            isMp3 -> audio.audioBytes
            audio.isWavEncoded ||
                audio.mimeType.contains("wav", ignoreCase = true) ||
                PcmWavCodec.isWavHeader(audio.audioBytes) -> audio.audioBytes
            else -> PcmWavCodec.wrapPcmAsWav(audio.audioBytes, audio.sampleRateHz)
        }
        return saveBytesInternal(
            conversationId = conversationId,
            messageId = messageId,
            extension = extension,
            audioBytes = bytesToWrite,
        )
    }

    suspend fun read(conversationId: String, messageId: String): ByteArray? = withContext(ioDispatcher) {
        cacheMutex.withLock {
            val file = findExistingFileLocked(conversationId, messageId) ?: return@withLock null
            touchForLru(file)
            file.readBytes()
        }
    }

    suspend fun findExistingPath(conversationId: String, messageId: String): String? = withContext(ioDispatcher) {
        cacheMutex.withLock {
            val file = findExistingFileLocked(conversationId, messageId) ?: return@withLock null
            touchForLru(file)
            file.absolutePath
        }
    }

    suspend fun deleteMessageAudio(conversationId: String, messageId: String): Boolean = withContext(ioDispatcher) {
        cacheMutex.withLock {
            var deletedAny = false
            var parentDir: File? = null
            for (ext in SUPPORTED_EXTENSIONS) {
                val file = audioFile(conversationId, messageId, ext)
                if (file.exists()) {
                    parentDir = file.parentFile
                    if (file.delete()) {
                        deletedAny = true
                    }
                }
            }
            cleanupEmptyDir(parentDir)
            deletedAny
        }
    }

    override suspend fun deleteConversationAudio(conversationId: String) {
        withContext(ioDispatcher) {
            cacheMutex.withLock {
                val convDir = File(cacheRootDir, sanitizeSegment(conversationId))
                if (convDir.exists()) {
                    convDir.deleteRecursively()
                }
            }
        }
    }

    override suspend fun clearAll() {
        withContext(ioDispatcher) {
            cacheMutex.withLock {
                if (cacheRootDir.exists()) {
                    cacheRootDir.deleteRecursively()
                }
            }
        }
    }

    private suspend fun saveBytesInternal(
        conversationId: String,
        messageId: String,
        extension: String,
        audioBytes: ByteArray,
    ): File = withContext(ioDispatcher) {
        require(audioBytes.isNotEmpty()) { "Cannot cache empty audio payload." }
        cacheMutex.withLock {
            val target = audioFile(conversationId, messageId, extension)
            val parent = target.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }

            // Remove any stale alternate-extension clip for the same messageId (e.g. .wav <-> .mp3).
            for (otherExt in SUPPORTED_EXTENSIONS) {
                if (otherExt != extension) {
                    val alt = audioFile(conversationId, messageId, otherExt)
                    if (alt.exists()) {
                        runCatching { alt.delete() }
                    }
                }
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

            touchForLru(target)
            evictToMaxBytesLocked(protectedFile = target)
            target
        }
    }

    private fun findExistingFileLocked(conversationId: String, messageId: String): File? {
        for (ext in SUPPORTED_EXTENSIONS) {
            val candidate = audioFile(conversationId, messageId, ext)
            if (candidate.isFile && candidate.length() > 0L) {
                return candidate
            }
        }
        return null
    }

    private fun touchForLru(file: File) {
        val now = clockMs()
        runCatching { file.setLastModified(now) }
    }

    private fun evictToMaxBytesLocked(protectedFile: File? = null) {
        if (maxBytes <= 0L || !cacheRootDir.isDirectory) return

        val allFiles = mutableListOf<File>()
        cacheRootDir.listFiles()?.forEach { entry ->
            if (entry.isDirectory) {
                entry.listFiles()?.forEach { child ->
                    if (child.isFile && !child.name.endsWith(".tmp")) {
                        allFiles += child
                    }
                }
            } else if (entry.isFile && !entry.name.endsWith(".tmp")) {
                allFiles += entry
            }
        }

        var totalBytes = allFiles.sumOf { it.length() }
        if (totalBytes <= maxBytes) return

        val protectedCanonical = protectedFile?.let {
            runCatching { it.canonicalPath }.getOrNull() ?: it.absolutePath
        }
        val evictCandidates = allFiles
            .filter { file ->
                val canonical = runCatching { file.canonicalPath }.getOrNull() ?: file.absolutePath
                canonical != protectedCanonical
            }
            .sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.absolutePath })

        val touchedDirs = LinkedHashSet<File>()
        for (file in evictCandidates) {
            if (totalBytes <= maxBytes) break
            val fileSize = file.length()
            val parent = file.parentFile
            if (file.delete()) {
                totalBytes -= fileSize
                if (parent != null && parent != cacheRootDir) {
                    touchedDirs += parent
                }
            }
        }

        for (dir in touchedDirs) {
            cleanupEmptyDir(dir)
        }
    }

    private fun cleanupEmptyDir(dir: File?) {
        if (dir != null && dir != cacheRootDir && dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
            runCatching { dir.delete() }
        }
    }

    private fun isMp3MimeType(mimeType: String): Boolean =
        mimeType.contains("mpeg", ignoreCase = true) ||
            mimeType.contains("mp3", ignoreCase = true)

    private fun sanitizeSegment(raw: String): String {
        val cleaned = raw.trim()
            .replace(SAFE_SEGMENT_REGEX, "_")
            .trim('.', '_')
        return cleaned.ifEmpty { "item_${raw.hashCode().toUInt().toString(16).lowercase(Locale.US)}" }
    }

    companion object {
        const val AUDIO_CACHE_DIR_NAME: String = "audio_cache"
        const val DEFAULT_MAX_BYTES: Long = 50L * 1024L * 1024L
        private const val EXT_WAV = "wav"
        private const val EXT_MP3 = "mp3"
        private val SUPPORTED_EXTENSIONS = listOf(EXT_WAV, EXT_MP3)
        private val SAFE_SEGMENT_REGEX = Regex("[^A-Za-z0-9._-]+")
    }
}
