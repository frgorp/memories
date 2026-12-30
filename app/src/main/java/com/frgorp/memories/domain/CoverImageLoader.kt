package com.frgorp.memories.domain

/**
 * Fetches verified remote cover / poster image bytes from reliable public bibliographic catalogs
 * (Open Library Covers, Google Books, Wikipedia / Wikimedia Commons) with in-memory and disk
 * caching. Never generates synthetic images; returns `null` when unavailable so UI falls back
 * cleanly to a deterministic signature color.
 */
interface CoverImageLoader {
    suspend fun loadCoverBytes(url: String): ByteArray?

    companion object {
        val NoOp: CoverImageLoader = object : CoverImageLoader {
            override suspend fun loadCoverBytes(url: String): ByteArray? = null
        }
    }
}
