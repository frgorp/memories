package com.frgorp.memories.model

import java.util.Locale

/**
 * Utilities for normalizing, validating, formatting, and disambiguating book editions by ISBN
 * (supporting both ISBN-10 and ISBN-13 check digits).
 */
object IsbnUtils {

    private val PREFIX_REGEX = Regex("(?i)^isbn(?:-?(?:10|13))?[:\\s]*")
    private val SEPARATOR_REGEX = Regex("[\\s-]+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    /**
     * Strips optional `ISBN` prefixes, hyphens, and whitespace, and uppercases trailing `X`.
     */
    fun normalizeIsbn(raw: String): String = raw
        .trim()
        .replace(PREFIX_REGEX, "")
        .replace(SEPARATOR_REGEX, "")
        .uppercase(Locale.US)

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
        .lowercase(Locale.US)
        .replace(NON_ALNUM_REGEX, "-")
        .trim('-')
}
