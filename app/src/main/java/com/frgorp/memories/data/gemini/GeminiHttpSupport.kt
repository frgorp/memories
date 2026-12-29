package com.frgorp.memories.data.gemini

import android.util.Log
import com.frgorp.memories.domain.MemoriesException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lightweight logger abstraction so Gemini REST clients can emit sanitized diagnostics
 * while unit tests can assert that raw API keys are never logged.
 */
fun interface GeminiLogger {
    fun log(level: Level, tag: String, message: String)

    enum class Level {
        DEBUG,
        WARN,
        ERROR,
    }

    companion object {
        val Default: GeminiLogger = GeminiLogger { level, tag, message ->
            runCatching {
                when (level) {
                    Level.DEBUG -> Log.d(tag, message)
                    Level.WARN -> Log.w(tag, message)
                    Level.ERROR -> Log.e(tag, message)
                }
            }
        }
    }
}

/**
 * Shared OkHttp execution, retry, error-mapping, and secret-redaction helpers for Gemini REST APIs.
 */
object GeminiHttpSupport {
    const val DEFAULT_MAX_RETRIES: Int = 2
    const val DEFAULT_INITIAL_RETRY_DELAY_MS: Long = 600L

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val KEY_QUERY_REGEX = Regex("([?&]key=)[^&\\s\"']+", RegexOption.IGNORE_CASE)
    private val API_KEY_TOKEN_REGEX = Regex("\\bAIza[0-9A-Za-z_\\-]{8,}\\b")
    private val BEARER_TOKEN_REGEX = Regex("(?i)(bearer\\s+)[A-Za-z0-9._\\-]+")

    internal val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }

    fun createDefaultClient(
        connectTimeoutMs: Long = 10_000L,
        readTimeoutMs: Long = 25_000L,
        writeTimeoutMs: Long = 15_000L,
        callTimeoutMs: Long = 30_000L,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
        .writeTimeout(writeTimeoutMs, TimeUnit.MILLISECONDS)
        .callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS)
        .build()

    fun encodeUrlComponent(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun buildGenerateContentUrl(baseUrl: String, model: String, apiKey: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanModel = model.trim().removePrefix("models/")
        return "$cleanBase/models/${encodeUrlComponent(cleanModel)}:generateContent?key=${encodeUrlComponent(apiKey.trim())}"
    }

    fun buildVoicesUrl(baseUrl: String, apiKey: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        return "$cleanBase/voices?key=${encodeUrlComponent(apiKey.trim())}"
    }

    /**
     * Strips any raw API key, `?key=...` query parameter, or `AIza...` token from logs and errors.
     */
    fun sanitizeSecrets(text: String, apiKey: String = ""): String {
        var sanitized = text
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isNotEmpty()) {
            sanitized = sanitized.replace(trimmedKey, "[REDACTED]")
            val encodedKey = encodeUrlComponent(trimmedKey)
            if (encodedKey != trimmedKey) {
                sanitized = sanitized.replace(encodedKey, "[REDACTED]")
            }
        }
        sanitized = KEY_QUERY_REGEX.replace(sanitized, "$1[REDACTED]")
        sanitized = API_KEY_TOKEN_REGEX.replace(sanitized, "[REDACTED]")
        sanitized = BEARER_TOKEN_REGEX.replace(sanitized, "$1[REDACTED]")
        return sanitized
    }

    fun isRetryableStatusCode(statusCode: Int): Boolean =
        statusCode == 408 || statusCode == 429 || statusCode in 500..599

    internal data class HttpTextResponse(
        val statusCode: Int,
        val body: String,
    )

    internal suspend fun executePostJsonWithRetry(
        httpClient: OkHttpClient,
        url: String,
        requestJson: String,
        apiKey: String,
        operationName: String,
        tag: String,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        maxRetries: Int = DEFAULT_MAX_RETRIES,
        initialRetryDelayMs: Long = DEFAULT_INITIAL_RETRY_DELAY_MS,
        delayFn: suspend (Long) -> Unit,
        logger: GeminiLogger = GeminiLogger.Default,
    ): HttpTextResponse {
        val totalAttempts = (maxRetries.coerceAtLeast(0)) + 1
        var lastException: MemoriesException? = null

        for (attempt in 0 until totalAttempts) {
            if (attempt > 0) {
                val backoffMs = initialRetryDelayMs * (1L shl (attempt - 1).coerceAtMost(4))
                logger.log(
                    GeminiLogger.Level.WARN,
                    tag,
                    "Retrying $operationName (attempt ${attempt + 1}/$totalAttempts) after ${backoffMs}ms",
                )
                delayFn(backoffMs)
            }

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            try {
                val (statusCode, body) = withContext(ioDispatcher) {
                    httpClient.newCall(request).awaitResponse().use { response ->
                        response.code to (response.body?.string().orEmpty())
                    }
                }

                if (statusCode in 200..299) {
                    return HttpTextResponse(statusCode = statusCode, body = body)
                }

                val mapped = mapHttpError(
                    statusCode = statusCode,
                    responseBody = body,
                    apiKey = apiKey,
                    operationName = operationName,
                )
                logger.log(
                    GeminiLogger.Level.WARN,
                    tag,
                    sanitizeSecrets(
                        "$operationName failed with HTTP $statusCode: ${mapped.message}",
                        apiKey,
                    ),
                )

                lastException = mapped
                if (isRetryableStatusCode(statusCode) && attempt < totalAttempts - 1) {
                    continue
                }
                throw mapped
            } catch (e: MemoriesException) {
                throw e
            } catch (e: IOException) {
                val safeDetail = sanitizeSecrets(e.message ?: "Connection failed", apiKey)
                val networkError = MemoriesException.NetworkError(
                    message = "Network error during $operationName: $safeDetail",
                    cause = e,
                )
                logger.log(
                    GeminiLogger.Level.WARN,
                    tag,
                    sanitizeSecrets("$operationName I/O failure: $safeDetail", apiKey),
                )
                lastException = networkError
                if (attempt < totalAttempts - 1) {
                    continue
                }
                throw networkError
            }
        }

        throw lastException ?: MemoriesException.NetworkError(
            message = "Request failed during $operationName.",
        )
    }

    internal fun mapHttpError(
        statusCode: Int,
        responseBody: String,
        apiKey: String,
        operationName: String,
    ): MemoriesException {
        val parsed = parseGeminiErrorDetails(responseBody)
        val rawDetail = parsed.message.ifBlank { "HTTP $statusCode during $operationName" }
        val safeDetail = sanitizeSecrets(rawDetail, apiKey)
        val lowerDetail = safeDetail.lowercase()
        val lowerStatus = parsed.status.lowercase()

        val looksLikeInvalidKey = statusCode == 401 ||
            statusCode == 403 ||
            (statusCode == 400 && (
                lowerDetail.contains("api key not valid") ||
                    lowerDetail.contains("api_key_invalid") ||
                    lowerDetail.contains("invalid api key") ||
                    lowerStatus == "unauthenticated" ||
                    lowerStatus == "permission_denied"
                ))

        return when {
            looksLikeInvalidKey -> MemoriesException.InvalidApiKey(
                message = "Gemini rejected the API key ($statusCode): $safeDetail",
            )
            statusCode == 429 -> MemoriesException.RateLimited(
                message = "Gemini rate limit reached (429): $safeDetail",
            )
            else -> MemoriesException.ApiError(
                statusCode = statusCode,
                message = "Gemini $operationName error ($statusCode): $safeDetail",
                isRetryable = isRetryableStatusCode(statusCode),
            )
        }
    }

    internal data class GeminiErrorDetails(
        val message: String,
        val status: String,
    )

    internal fun parseGeminiErrorDetails(responseBody: String): GeminiErrorDetails {
        val trimmed = responseBody.trim()
        if (trimmed.isEmpty()) return GeminiErrorDetails("", "")
        return runCatching {
            val root = json.parseToJsonElement(trimmed).jsonObject
            val errObj: JsonObject? = root["error"]?.jsonObject
            val message = errObj?.get("message")?.jsonPrimitive?.content.orEmpty()
            val status = errObj?.get("status")?.jsonPrimitive?.content.orEmpty()
            GeminiErrorDetails(
                message = message.ifBlank { trimmed.take(240) },
                status = status,
            )
        }.getOrElse {
            GeminiErrorDetails(message = trimmed.take(240), status = "")
        }
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            runCatching { cancel() }
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response) { _, value, _ ->
                        runCatching { value.close() }
                    }
                } else {
                    response.close()
                }
            }
        })
    }
}

/**
 * Strips markdown syntax, URLs, and citation brackets so text passed to Gemini TTS
 * reads aloud as natural spoken prose while preserving optional Gemini 3.8 pause tags.
 */
object SpeechTextSanitizer {
    private val PAUSE_TAG_REGEX = Regex("(?i)<\\s*(short|medium|long)\\s+pause\\s*>")
    private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)")
    private val URL_REGEX = Regex("(?i)\\b(?:https?://|www\\.)\\S+")
    private val CODE_FENCE_REGEX = Regex("```[\\s\\S]*?```")
    private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
    private val CITATION_BRACKET_REGEX = Regex("\\[[^\\]]{1,80}]")
    private val HEADING_PREFIX_REGEX = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
    private val BULLET_PREFIX_REGEX = Regex("(?m)^\\s*[-*•]\\s+")
    private val BLOCKQUOTE_PREFIX_REGEX = Regex("(?m)^\\s*>\\s?")
    private val BOLD_ITALIC_REGEX = Regex("(\\*\\*\\*|___)(.+?)\\1")
    private val BOLD_REGEX = Regex("(\\*\\*|__)(.+?)\\1")
    private val ITALIC_ASTERISK_REGEX = Regex("\\*([^\\s*][^*]*?[^\\s*]|[^\\s*])\\*")
    private val ITALIC_UNDERSCORE_REGEX = Regex("(?<!\\w)_([^\\s_][^_]*?[^\\s_]|[^\\s_])_(?!\\w)")
    private val STRIKETHROUGH_REGEX = Regex("~~(.+?)~~")
    private val REMAINING_HTML_TAG_REGEX = Regex("<[^>]+>")
    private val MULTI_SPACE_REGEX = Regex("[ \\t\\x0B\\f]+")
    private val MULTI_NEWLINE_REGEX = Regex("\\n{2,}")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("\\s+([,.;:!?])")

    fun sanitizeForSpeech(text: String): String {
        if (text.isBlank()) return ""

        val preservedPauseTags = mutableListOf<String>()
        var cleaned = PAUSE_TAG_REGEX.replace(text) { match ->
            val normalizedTag = "<${match.groupValues[1].lowercase()} pause>"
            val placeholder = "MEMORIESPAUSETAG${preservedPauseTags.size}END"
            preservedPauseTags += normalizedTag
            " $placeholder "
        }

        cleaned = CODE_FENCE_REGEX.replace(cleaned, " ")
        cleaned = MARKDOWN_LINK_REGEX.replace(cleaned, "$1")
        cleaned = URL_REGEX.replace(cleaned, "")
        cleaned = INLINE_CODE_REGEX.replace(cleaned, "$1")
        cleaned = CITATION_BRACKET_REGEX.replace(cleaned, "")
        cleaned = HEADING_PREFIX_REGEX.replace(cleaned, "")
        cleaned = BULLET_PREFIX_REGEX.replace(cleaned, "")
        cleaned = BLOCKQUOTE_PREFIX_REGEX.replace(cleaned, "")
        cleaned = BOLD_ITALIC_REGEX.replace(cleaned, "$2")
        cleaned = BOLD_REGEX.replace(cleaned, "$2")
        cleaned = ITALIC_ASTERISK_REGEX.replace(cleaned, "$1")
        cleaned = ITALIC_UNDERSCORE_REGEX.replace(cleaned, "$1")
        cleaned = STRIKETHROUGH_REGEX.replace(cleaned, "$1")
        cleaned = REMAINING_HTML_TAG_REGEX.replace(cleaned, "")
        cleaned = cleaned.replace("\r\n", "\n").replace("\r", "\n")
        cleaned = MULTI_NEWLINE_REGEX.replace(cleaned, "\n")
        cleaned = cleaned.replace("\n", " ")
        cleaned = MULTI_SPACE_REGEX.replace(cleaned, " ")
        cleaned = SPACE_BEFORE_PUNCT_REGEX.replace(cleaned, "$1")

        preservedPauseTags.forEachIndexed { index, tag ->
            cleaned = cleaned.replace("MEMORIESPAUSETAG${index}END", tag)
        }

        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }
}
