package com.frgorp.memories.domain

import com.frgorp.memories.model.IsbnBookMetadata

/**
 * Resolves bibliographic book metadata (title, author(s), publisher, year, edition,
 * original language, and translator when available) for a scanned or typed ISBN-10 / ISBN-13.
 *
 * Implementations operate without requiring user API keys and degrade gracefully
 * (returning `Result.success(null)`) when offline, timed out, or when no catalog record matches.
 */
interface IsbnLookupService {
    suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?>

    companion object {
        val NoOp: IsbnLookupService = object : IsbnLookupService {
            override suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?> =
                Result.success(null)
        }
    }
}
