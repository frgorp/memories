package com.frgorp.memories.domain

import com.frgorp.memories.model.CreatorResearchProfile
import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.WorkAutocompleteSuggestion
import com.frgorp.memories.model.WorkType

/**
 * Resolves bibliographic book metadata (title, author(s), publisher, year, edition,
 * original language, and translator when available) for a scanned or typed ISBN-10 / ISBN-13,
 * powers keyless title/creator autocomplete when manually entering a Book or Movie, and
 * researches an author, film director, or historical figure's documented gender, lifespan,
 * origin, native language, and notable primary works before setting up their character & voice.
 *
 * Implementations operate without requiring user API keys and degrade gracefully
 * when offline, timed out, or when no catalog record matches.
 */
interface IsbnLookupService {
    suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?>

    suspend fun searchWorks(
        query: String,
        workType: WorkType,
        limit: Int = 6,
    ): Result<List<WorkAutocompleteSuggestion>> = Result.success(emptyList())

    suspend fun researchCreator(
        creatorName: String,
        workType: WorkType = WorkType.BOOK,
    ): Result<CreatorResearchProfile?> = Result.success(null)

    suspend fun searchHistoricalFigures(
        query: String,
        limit: Int = 5,
    ): Result<List<CreatorResearchProfile>> = Result.success(emptyList())

    companion object {
        val NoOp: IsbnLookupService = object : IsbnLookupService {
            override suspend fun lookupByIsbn(isbn: String): Result<IsbnBookMetadata?> =
                Result.success(null)
        }
    }
}
