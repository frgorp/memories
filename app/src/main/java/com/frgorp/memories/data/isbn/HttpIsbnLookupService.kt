package com.frgorp.memories.data.isbn

import com.frgorp.memories.domain.IsbnLookupService
import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.IsbnUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Zero-API-key OkHttp implementation of [IsbnLookupService].
 *
 * Lookup order:
 * 1. Open Library ISBN API (`{openLibraryBaseUrl}/isbn/{isbn}.json`) plus `/authors/{id}.json`
 *    (with `/works/{id}.json` fallback when an edition omits top-level author keys).
 * 2. Fallback to Google Books public Volumes API (`{googleBooksBaseUrl}/books/v1/volumes?q=isbn:{isbn}`).
 *
 * All network/HTTP/JSON failures degrade gracefully to `Result.success(null)` so offline or
 * rate-limited devices still keep the scanned ISBN ready for manual entry.
 */
class HttpIsbnLookupService(
    internal val httpClient: OkHttpClient = createDefaultClient(),
    private val openLibraryBaseUrl: String = DEFAULT_OPEN_LIBRARY_BASE_URL,
    private val googleBooksBaseUrl: String = DEFAULT_GOOGLE_BOOKS_BASE_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : IsbnLookupService {

    override suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?> {
        val normalizedIsbn = IsbnUtils.extractIsbnFromBarcode(isbn)
            ?: IsbnUtils.normalizeIsbn(isbn).takeIf { IsbnUtils.isValidIsbn(it) }
            ?: return Result.success(null)

        return withContext(ioDispatcher) {
            val openLibraryResult = queryOpenLibrary(normalizedIsbn)
            if (openLibraryResult != null) {
                return@withContext Result.success(openLibraryResult)
            }

            val googleBooksResult = queryGoogleBooks(normalizedIsbn)
            Result.success(googleBooksResult)
        }
    }

    private suspend fun queryOpenLibrary(normalizedIsbn: String): IsbnBookMetadata? {
        val base = openLibraryBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return null

        val editionBody = fetchJsonBody("$base/isbn/$normalizedIsbn.json") ?: return null
        val editionObj = parseJsonObject(editionBody) ?: return null

        val title = editionObj.stringField("title")
        if (title.isEmpty()) return null

        val subtitle = editionObj.stringField("subtitle")
        val byStatement = editionObj.stringField("by_statement")
        val publisher = editionObj.firstStringInArray("publishers")
        val publishedYear = extractYear(editionObj.stringField("publish_date"))
        val editionName = editionObj.stringField("edition_name")
        val physicalFormat = editionObj.stringField("physical_format")
        val editionLabel = buildEditionLabel(
            explicitEditionName = editionName,
            publisher = publisher,
            publishedYear = publishedYear,
            physicalFormat = physicalFormat,
        )

        val translatorName = extractOpenLibraryTranslator(
            editionObj = editionObj,
            byStatement = byStatement,
            subtitle = subtitle,
        )

        val authors = resolveOpenLibraryAuthors(
            base = base,
            editionObj = editionObj,
            byStatement = byStatement,
        )

        val originalLanguage = extractOpenLibraryOriginalLanguage(
            editionObj = editionObj,
            hasTranslator = translatorName.isNotEmpty(),
        )

        return IsbnBookMetadata(
            isbn = normalizedIsbn,
            title = title,
            authors = authors,
            publisher = publisher,
            publishedYear = publishedYear,
            editionLabel = editionLabel,
            originalLanguage = originalLanguage,
            translatorName = translatorName,
            sourceLabel = SOURCE_OPEN_LIBRARY,
        )
    }

    private suspend fun resolveOpenLibraryAuthors(
        base: String,
        editionObj: JsonObject,
        byStatement: String,
    ): List<String> {
        val authorKeys = linkedSetOf<String>()

        editionObj.arrayField("authors").forEach { element ->
            val key = (element as? JsonObject)?.stringField("key").orEmpty()
            if (isSafeRelativePath(key)) {
                authorKeys += key
            }
        }

        if (authorKeys.isEmpty()) {
            val workKey = editionObj.arrayField("works")
                .asSequence()
                .mapNotNull { (it as? JsonObject)?.stringField("key") }
                .firstOrNull { isSafeRelativePath(it) }

            if (workKey != null) {
                val workBody = fetchJsonBody("$base$workKey.json")
                val workObj = workBody?.let(::parseJsonObject)
                workObj?.arrayField("authors")?.forEach { element ->
                    val entryObj = element as? JsonObject ?: return@forEach
                    val nestedKey = (entryObj["author"] as? JsonObject)?.stringField("key").orEmpty()
                    val directKey = entryObj.stringField("key")
                    val resolvedKey = nestedKey.ifEmpty { directKey }
                    if (isSafeRelativePath(resolvedKey)) {
                        authorKeys += resolvedKey
                    }
                }
            }
        }

        val resolvedNames = linkedSetOf<String>()
        for (authorKey in authorKeys.take(MAX_AUTHOR_LOOKUPS)) {
            val authorBody = fetchJsonBody("$base$authorKey.json") ?: continue
            val authorObj = parseJsonObject(authorBody) ?: continue
            val name = authorObj.stringField("name").ifEmpty {
                authorObj.stringField("personal_name")
            }
            if (name.isNotEmpty()) {
                resolvedNames += name
            }
        }

        if (resolvedNames.isEmpty() && byStatement.isNotEmpty()) {
            extractAuthorFallbackFromByStatement(byStatement)?.let { resolvedNames += it }
        }

        return resolvedNames.toList()
    }

    private suspend fun queryGoogleBooks(normalizedIsbn: String): IsbnBookMetadata? {
        val base = googleBooksBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return null

        val body = fetchJsonBody("$base/books/v1/volumes?q=isbn:$normalizedIsbn") ?: return null
        val root = parseJsonObject(body) ?: return null
        val items = root.arrayField("items")
        if (items.isEmpty()) return null

        val volumeInfos = items.mapNotNull { element ->
            (element as? JsonObject)?.get("volumeInfo") as? JsonObject
        }
        if (volumeInfos.isEmpty()) return null

        val matchedVolume = volumeInfos.firstOrNull { info ->
            info.arrayField("industryIdentifiers").any { idEl ->
                val identifier = (idEl as? JsonObject)?.stringField("identifier").orEmpty()
                IsbnUtils.normalizeIsbn(identifier) == normalizedIsbn
            }
        } ?: volumeInfos.first()

        val title = matchedVolume.stringField("title")
        if (title.isEmpty()) return null

        val subtitle = matchedVolume.stringField("subtitle")
        val authors = matchedVolume.arrayField("authors")
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val publisher = matchedVolume.stringField("publisher")
        val publishedYear = extractYear(matchedVolume.stringField("publishedDate"))
        val editionLabel = buildEditionLabel(
            explicitEditionName = "",
            publisher = publisher,
            publishedYear = publishedYear,
            physicalFormat = "",
        )
        val translatorName = extractTranslatorFromText(subtitle)
        val languageCode = matchedVolume.stringField("language")
        val originalLanguage = if (translatorName.isEmpty()) {
            mapLanguageCodeToDisplayName(languageCode)
        } else {
            ""
        }

        return IsbnBookMetadata(
            isbn = normalizedIsbn,
            title = title,
            authors = authors,
            publisher = publisher,
            publishedYear = publishedYear,
            editionLabel = editionLabel,
            originalLanguage = originalLanguage,
            translatorName = translatorName,
            sourceLabel = SOURCE_GOOGLE_BOOKS,
        )
    }

    private suspend fun fetchJsonBody(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        return try {
            httpClient.newCall(request).awaitResponse().use { response ->
                if (!response.isSuccessful) {
                    return null
                }
                response.body?.string()?.trim()?.takeIf { it.isNotEmpty() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun extractOpenLibraryTranslator(
        editionObj: JsonObject,
        byStatement: String,
        subtitle: String,
    ): String {
        val names = linkedSetOf<String>()

        // 1. Structured `contributors: [{ "name": "...", "role": "Translator" }]`
        editionObj.arrayField("contributors").forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val role = obj.stringField("role")
            val name = obj.stringField("name")
            if (name.isNotEmpty() && role.contains("translat", ignoreCase = true)) {
                names += name
            }
        }

        // 2. String `contributions: ["Gregory Hays (Introduction, Translator)"]`
        if (names.isEmpty()) {
            editionObj.arrayField("contributions").forEach { element ->
                val entry = (element as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (entry.isNotEmpty() && entry.contains("translat", ignoreCase = true)) {
                    val cleaned = entry
                        .replace(PARENTHETICAL_ROLE_REGEX, "")
                        .replace(TRAILING_TRANSLATOR_SUFFIX_REGEX, "")
                        .trim()
                        .trimEnd(',', ';', '-')
                        .trim()
                    if (cleaned.isNotEmpty()) {
                        names += cleaned
                    }
                }
            }
        }

        if (names.isNotEmpty()) {
            return names.joinToString(" & ")
        }

        // 3. Free-text `by_statement` or `subtitle` ("translated ... by <Name>")
        return extractTranslatorFromText(byStatement)
            .ifEmpty { extractTranslatorFromText(subtitle) }
    }

    private fun extractOpenLibraryOriginalLanguage(
        editionObj: JsonObject,
        hasTranslator: Boolean,
    ): String {
        val translatedFromCode = editionObj.arrayField("translated_from")
            .asSequence()
            .mapNotNull { (it as? JsonObject)?.stringField("key") }
            .map { it.substringAfterLast('/').trim() }
            .firstOrNull { it.isNotEmpty() }

        if (!translatedFromCode.isNullOrEmpty()) {
            return mapLanguageCodeToDisplayName(translatedFromCode)
        }

        // When an edition is clearly a translation without `translated_from`, do not falsely report
        // the edition's target language (e.g. English) as the work's original language.
        if (hasTranslator) {
            return ""
        }

        val editionLangCode = editionObj.arrayField("languages")
            .asSequence()
            .mapNotNull { (it as? JsonObject)?.stringField("key") }
            .map { it.substringAfterLast('/').trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        return mapLanguageCodeToDisplayName(editionLangCode)
    }

    private fun buildEditionLabel(
        explicitEditionName: String,
        publisher: String,
        publishedYear: String,
        physicalFormat: String,
    ): String {
        if (explicitEditionName.isNotEmpty()) return explicitEditionName
        val publisherAndYear = listOf(publisher, publishedYear)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        if (publisherAndYear.isNotEmpty()) return publisherAndYear
        return physicalFormat
    }

    private fun extractTranslatorFromText(text: String): String {
        if (text.isBlank()) return ""
        val match = TRANSLATED_BY_REGEX.find(text) ?: return ""
        return match.groupValues[1]
            .trim()
            .trimEnd('.', ',', ';', ':', ')', ']')
            .trim()
    }

    private fun extractAuthorFallbackFromByStatement(byStatement: String): String? {
        val beforeSemicolon = byStatement.substringBefore(';').trim()
        val beforeTranslated = beforeSemicolon
            .replace(TRANSLATION_CLAUSE_TAIL_REGEX, "")
            .replace(LEADING_BY_REGEX, "")
            .trim()
            .trimEnd('.', ',', ';')
            .trim()
        return beforeTranslated.takeIf { it.isNotEmpty() }
    }

    private fun extractYear(rawDate: String): String {
        if (rawDate.isBlank()) return ""
        return YEAR_REGEX.find(rawDate)?.groupValues?.get(1).orEmpty()
    }

    private fun isSafeRelativePath(path: String): Boolean =
        path.startsWith("/") &&
            !path.startsWith("//") &&
            !path.contains("..") &&
            !path.contains("://") &&
            !path.contains('?') &&
            !path.contains('#')

    private fun parseJsonObject(raw: String): JsonObject? = runCatching {
        json.parseToJsonElement(raw).jsonObject
    }.getOrNull()

    private fun JsonObject.stringField(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.arrayField(key: String): JsonArray =
        (this[key] as? JsonArray) ?: EMPTY_JSON_ARRAY

    private fun JsonObject.firstStringInArray(key: String): String =
        arrayField(key)
            .asSequence()
            .mapNotNull { element: JsonElement -> (element as? JsonPrimitive)?.contentOrNull?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

    private fun mapLanguageCodeToDisplayName(rawCode: String): String {
        val normalized = rawCode.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) return ""
        CANONICAL_LANGUAGE_NAMES[normalized]?.let { return it }
        val localeName = Locale.forLanguageTag(normalized)
            .getDisplayLanguage(Locale.ENGLISH)
            .trim()
        return if (localeName.isNotEmpty() && !localeName.equals(normalized, ignoreCase = true)) {
            localeName
        } else {
            ""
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

    companion object {
        const val DEFAULT_OPEN_LIBRARY_BASE_URL: String = "https://openlibrary.org"
        const val DEFAULT_GOOGLE_BOOKS_BASE_URL: String = "https://www.googleapis.com"
        const val SOURCE_OPEN_LIBRARY: String = "Open Library"
        const val SOURCE_GOOGLE_BOOKS: String = "Google Books"

        private const val USER_AGENT = "Memories-Android/1.0 (ISBN Lookup)"
        private const val MAX_AUTHOR_LOOKUPS = 5

        private val EMPTY_JSON_ARRAY = JsonArray(emptyList())
        private val YEAR_REGEX = Regex("\\b(1[4-9]\\d{2}|20\\d{2})\\b")
        private val PARENTHETICAL_ROLE_REGEX = Regex("\\s*\\([^)]*\\)\\s*")
        private val TRAILING_TRANSLATOR_SUFFIX_REGEX = Regex("(?i)\\s*,?\\s*translator\\s*$")
        private val TRANSLATED_BY_REGEX = Regex(
            "(?i)(?:translated|translation)[^.;()\\[\\]]{0,60}?\\bby\\s+([^.;/()\\[\\]]{2,80})",
        )
        private val TRANSLATION_CLAUSE_TAIL_REGEX = Regex("(?i)[,\\s]+(?:translated|translation).*$")
        private val LEADING_BY_REGEX = Regex("(?i)^by\\s+")

        private val json: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private val CANONICAL_LANGUAGE_NAMES: Map<String, String> = mapOf(
            "en" to "English",
            "eng" to "English",
            "grc" to "Ancient Greek",
            "el" to "Greek",
            "ell" to "Greek",
            "gre" to "Greek",
            "la" to "Latin",
            "lat" to "Latin",
            "ru" to "Russian",
            "rus" to "Russian",
            "ja" to "Japanese",
            "jpn" to "Japanese",
            "fr" to "French",
            "fre" to "French",
            "fra" to "French",
            "de" to "German",
            "ger" to "German",
            "deu" to "German",
            "es" to "Spanish",
            "spa" to "Spanish",
            "it" to "Italian",
            "ita" to "Italian",
            "zh" to "Chinese",
            "chi" to "Chinese",
            "zho" to "Chinese",
            "sv" to "Swedish",
            "swe" to "Swedish",
            "pt" to "Portuguese",
            "por" to "Portuguese",
            "ar" to "Arabic",
            "ara" to "Arabic",
            "ko" to "Korean",
            "kor" to "Korean",
            "nl" to "Dutch",
            "dut" to "Dutch",
            "nld" to "Dutch",
            "pl" to "Polish",
            "pol" to "Polish",
            "he" to "Hebrew",
            "heb" to "Hebrew",
            "sa" to "Sanskrit",
            "san" to "Sanskrit",
            "fa" to "Persian",
            "per" to "Persian",
            "fas" to "Persian",
            "tr" to "Turkish",
            "tur" to "Turkish",
            "no" to "Norwegian",
            "nor" to "Norwegian",
            "da" to "Danish",
            "dan" to "Danish",
            "fi" to "Finnish",
            "fin" to "Finnish",
            "cs" to "Czech",
            "cze" to "Czech",
            "ces" to "Czech",
        )

        fun createDefaultClient(
            connectTimeoutMs: Long = 5_000L,
            readTimeoutMs: Long = 8_000L,
            writeTimeoutMs: Long = 5_000L,
            callTimeoutMs: Long = 10_000L,
        ): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(writeTimeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS)
            .build()
    }
}
