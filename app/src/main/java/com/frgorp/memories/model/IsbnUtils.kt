package com.frgorp.memories.model

import kotlinx.serialization.Serializable
import java.util.Locale

/**
 * Bibliographic book metadata resolved from an external ISBN catalog (e.g., Open Library or
 * Google Books) after scanning or entering a book's ISBN-10 / ISBN-13.
 */
@Serializable
data class IsbnBookMetadata(
    val isbn: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val publisher: String = "",
    val publishedYear: String = "",
    val editionLabel: String = "",
    val originalLanguage: String = "",
    val translatorName: String = "",
    val coverImageUrl: String = "",
    val sourceLabel: String = "",
) {
    val primaryAuthor: String
        get() = authors.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    val formattedAuthors: String
        get() = authors.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")

    val formattedIsbn: String
        get() = IsbnUtils.formatIsbnDisplay(isbn)
}

/**
 * Autocomplete suggestion for manually entering a Book or Movie (resolved from Open Library /
 * Google Books for books, or Wikidata for films — zero user API keys required).
 */
@Serializable
data class WorkAutocompleteSuggestion(
    val workType: WorkType,
    val title: String,
    val creatorName: String = "",
    val creatorVoiceGender: VoiceGender? = null,
    val yearOrEra: String = "",
    val eraAndOrigin: String = "",
    val isbn: String = "",
    val editionLabel: String = "",
    val originalLanguage: String = "",
    val translatorName: String = "",
    val primarySources: List<String> = emptyList(),
    val coverImageUrl: String = "",
    val sourceLabel: String = "",
) {
    val formattedIsbn: String
        get() = if (isbn.isBlank()) "" else IsbnUtils.formatIsbnDisplay(isbn)
}

/**
 * Keyless biographical & voice-casting profile researched for an author, film director, or
 * historical figure (via Wikidata structured human facts: gender P21, lifespan P569/P570,
 * nationality/birthplace P27/P19, native language P103/P1412, and notable works P800).
 *
 * Used to set accurate voice gender, lifespan/historical horizon, primary sources, and
 * dignified accent hints before locking a conversation's voice profile.
 */
@Serializable
data class CreatorResearchProfile(
    val name: String,
    val voiceGender: VoiceGender? = null,
    val lifespan: String = "",
    val eraAndOrigin: String = "",
    val nativeLanguage: String = "",
    val shortBio: String = "",
    val primarySources: List<String> = emptyList(),
    val accentHint: String = "",
    val sourceLabel: String = "",
)

/**
 * Utilities for normalizing, validating, extracting from camera barcodes, formatting, and
 * disambiguating book editions by ISBN (supporting both ISBN-10 and ISBN-13 check digits).
 */
object IsbnUtils {

    private val PREFIX_REGEX = Regex("(?i)^isbn(?:-?(?:10|13))?[:\\s]*")
    private val SEPARATOR_REGEX = Regex("[\\s-]+")
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{Nd}]+")
    private val PURE_BARCODE_CHARS_REGEX = Regex("^[0-9Xx\\s-]+$")
    private val EXPLICIT_ISBN_LABEL_REGEX = Regex(
        "(?i)(?:urn:isbn:|\\bisbn(?:[- ]?(?:10|13))?\\s*[:=/]\\s*)([0-9][0-9\\s-]{8,16}[0-9Xx])(?![0-9A-Za-z])",
    )

    /**
     * Strips optional `ISBN` prefixes, hyphens, and whitespace, and uppercases trailing `X`.
     */
    fun normalizeIsbn(raw: String): String = raw
        .trim()
        .replace(PREFIX_REGEX, "")
        .replace(SEPARATOR_REGEX, "")
        .uppercase(Locale.US)

    /**
     * Extracts a canonical normalized ISBN-13 (`978`/`979` Bookland prefix) or ISBN-10 from a raw
     * barcode or QR payload, returning `null` for non-book retail barcodes (e.g. EAN-13 codes
     * starting with `012...` / `400...`, UPC-A, EAN-8, GTIN-14) or invalid check digits.
     *
     * Supported inputs:
     * - Raw or hyphenated/spaced ISBN-13 (`978...` / `979...`) and ISBN-10 (`...0-9` or `...X`)
     * - Bookland EAN-13 with 2-digit or 5-digit price/currency add-on (15 or 18 digits total)
     * - Labeled payloads (`ISBN-13: 978-...`, `urn:isbn:978...`, or URLs with `isbn=...` / `isbn/...`)
     */
    fun extractIsbnFromBarcode(rawValue: String): String? {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return null

        val withoutPrefix = trimmed.replace(PREFIX_REGEX, "").trim()
        if (withoutPrefix.isNotEmpty() && PURE_BARCODE_CHARS_REGEX.matches(withoutPrefix)) {
            val normalized = withoutPrefix.replace(SEPARATOR_REGEX, "").uppercase(Locale.US)
            return when (normalized.length) {
                13 -> normalized.takeIf { isValidIsbn13(it) }
                10 -> normalized.takeIf { isValidIsbn10(it) }
                15, 18 -> {
                    // Bookland EAN-13 + 2-digit or 5-digit supplemental price/currency add-on.
                    if (normalized.all { it in '0'..'9' }) {
                        normalized.substring(0, 13).takeIf { isValidIsbn13(it) }
                    } else {
                        null
                    }
                }
                else -> null
            }
        }

        // Structured QR / URI payloads carrying an explicit ISBN tag (e.g. urn:isbn:... or /isbn/...).
        for (match in EXPLICIT_ISBN_LABEL_REGEX.findAll(trimmed)) {
            val candidate = match.groupValues[1]
                .replace(SEPARATOR_REGEX, "")
                .uppercase(Locale.US)
            if (candidate.length == 13 && isValidIsbn13(candidate)) return candidate
            if (candidate.length == 10 && isValidIsbn10(candidate)) return candidate
        }

        return null
    }

    /**
     * Validates an ISBN-10 or ISBN-13 string (with or without hyphens/spaces) including its check digit.
     */
    fun isValidIsbn(raw: String): Boolean {
        val normalized = normalizeIsbn(raw)
        return when (normalized.length) {
            10 -> isValidIsbn10(normalized)
            13 -> isValidIsbn13(normalized)
            else -> false
        }
    }

    /**
     * Formats a valid ISBN-13 or ISBN-10 into a readable hyphenated display form, or returns
     * the trimmed input as a fallback when non-standard/incomplete.
     */
    fun formatIsbnDisplay(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val normalized = normalizeIsbn(trimmed)
        return when {
            normalized.length == 13 && isValidIsbn13(normalized) ->
                "${normalized.substring(0, 3)}-${normalized.substring(3, 4)}-${normalized.substring(4, 8)}-${normalized.substring(8, 12)}-${normalized.substring(12, 13)}"
            normalized.length == 10 && isValidIsbn10(normalized) ->
                "${normalized.substring(0, 1)}-${normalized.substring(1, 5)}-${normalized.substring(5, 9)}-${normalized.substring(9, 10)}"
            else -> trimmed
        }
    }

    /**
     * Produces a stable disambiguation key for a work:
     * - `"isbn:<normalizedIsbn>"` when an ISBN is provided
     * - `"work:<normalizedTitle>::<normalizedCreator>"` otherwise
     */
    fun disambiguationKey(
        title: String,
        creatorName: String,
        isbn: String = "",
    ): String {
        val normalizedIsbn = normalizeIsbn(isbn)
        if (normalizedIsbn.isNotEmpty()) {
            return "isbn:$normalizedIsbn"
        }
        val normTitle = normalizeKeySegment(title).ifEmpty { "untitled" }
        val normCreator = normalizeKeySegment(creatorName).ifEmpty { "unknown" }
        return "work:$normTitle::$normCreator"
    }

    private fun isValidIsbn10(isbn: String): Boolean {
        if (isbn.length != 10) return false
        var weightedSum = 0
        for (i in 0 until 10) {
            val ch = isbn[i]
            val digit = when {
                ch in '0'..'9' -> ch - '0'
                i == 9 && ch == 'X' -> 10
                else -> return false
            }
            weightedSum += (10 - i) * digit
        }
        return weightedSum % 11 == 0
    }

    private fun isValidIsbn13(isbn: String): Boolean {
        if (isbn.length != 13) return false
        if (!isbn.startsWith("978") && !isbn.startsWith("979")) return false
        var weightedSum = 0
        for (i in 0 until 13) {
            val ch = isbn[i]
            if (ch !in '0'..'9') return false
            val digit = ch - '0'
            val weight = if (i % 2 == 0) 1 else 3
            weightedSum += weight * digit
        }
        return weightedSum % 10 == 0
    }

    private fun normalizeKeySegment(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(NON_ALNUM_REGEX, "-")
        .trim('-')
}
