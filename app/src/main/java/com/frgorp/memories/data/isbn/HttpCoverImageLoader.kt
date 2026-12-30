package com.frgorp.memories.data.isbn

import android.content.Context
import com.frgorp.memories.domain.CoverImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * OkHttp + bounded memory/disk LRU implementation of [CoverImageLoader].
 *
 * Fetches real book covers and film posters from reliable public HTTPS URLs only, caching
 * successful responses on disk (up to [maxDiskBytes], default 15 MB) and in memory (up to
 * [maxMemoryEntries], default 40 entries), while recording failed URLs in-memory for the session
 * so unavailable covers degrade instantly to a deterministic card color without repeated retries.
 */
class HttpCoverImageLoader(
    private val cacheDir: File,
    private val httpClient: OkHttpClient = createDefaultClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxMemoryEntries: Int = DEFAULT_MAX_MEMORY_ENTRIES,
    private val maxDiskBytes: Long = DEFAULT_MAX_DISK_BYTES,
) : CoverImageLoader {

    constructor(
        context: Context,
        httpClient: OkHttpClient,
    ) : this(
        cacheDir = File(context.applicationContext.filesDir, DEFAULT_CACHE_DIR_NAME),
        httpClient = httpClient,
    )

    private val memoryCache: MutableMap<String, ByteArray> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ByteArray>(maxMemoryEntries, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean =
                size > maxMemoryEntries
        },
    )

    private val failedUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun loadCoverBytes(url: String): ByteArray? {
        val cleanUrl = url.trim()
        if (!isAllowedImageUrl(cleanUrl)) return null
        if (cleanUrl in failedUrls) return null

        memoryCache[cleanUrl]?.let { return it }

        return withContext(ioDispatcher) {
            val diskFile = fileForUrl(cleanUrl)
            if (diskFile.isFile && diskFile.length() in 1L..MAX_IMAGE_BYTES) {
                val diskBytes = runCatching { diskFile.readBytes() }.getOrNull()
                if (diskBytes != null && diskBytes.isNotEmpty()) {
                    runCatching { diskFile.setLastModified(System.currentTimeMillis()) }
                    memoryCache[cleanUrl] = diskBytes
                    return@withContext diskBytes
                }
            }

            val fetched = fetchImageBytes(cleanUrl)
            if (fetched == null || fetched.isEmpty()) {
                failedUrls += cleanUrl
                return@withContext null
            }

            memoryCache[cleanUrl] = fetched
            writeDiskCache(diskFile, fetched)
            fetched
        }
    }

    private suspend fun fetchImageBytes(url: String): ByteArray? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "image/*")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        return try {
            httpClient.newCall(request).awaitResponse().use { response ->
                if (!response.isSuccessful) return null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() && !contentType.startsWith("image/")) {
                    return null
                }
                val body = response.body ?: return null
                val contentLength = body.contentLength()
                if (contentLength > MAX_IMAGE_BYTES) return null
                val bytes = body.bytes()
                if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) null else bytes
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun writeDiskCache(target: File, bytes: ByteArray) {
        runCatching {
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            val tmp = File(cacheDir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            pruneDiskCacheIfNeeded()
        }
    }

    private fun pruneDiskCacheIfNeeded() {
        val files = cacheDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxDiskBytes) return
        val oldestFirst = files.sortedBy { it.lastModified() }
        for (file in oldestFirst) {
            if (total <= maxDiskBytes) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    private fun fileForUrl(url: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(cacheDir, "$hex.img")
    }

    private fun isAllowedImageUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://127.0.0.1:", ignoreCase = true) ||
            url.startsWith("http://localhost:", ignoreCase = true)

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response) { _, value, _ -> runCatching { value.close() } }
                } else {
                    response.close()
                }
            }
        })
    }

    companion object {
        private const val DEFAULT_CACHE_DIR_NAME = "cover_cache"
        private const val DEFAULT_MAX_MEMORY_ENTRIES = 40
        private const val DEFAULT_MAX_DISK_BYTES = 15L * 1024L * 1024L
        private const val MAX_IMAGE_BYTES = 2L * 1024L * 1024L
        private const val USER_AGENT = "Memories-Android/1.0 (https://github.com/frgorp/memories)"

        fun createDefaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5_000L, TimeUnit.MILLISECONDS)
            .readTimeout(8_000L, TimeUnit.MILLISECONDS)
            .callTimeout(10_000L, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }
}
