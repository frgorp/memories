package com.frgorp.memories.data.isbn

import com.frgorp.memories.domain.IsbnLookupService
import com.frgorp.memories.model.CreatorResearchProfile
import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.WorkAutocompleteSuggestion
import com.frgorp.memories.model.WorkType
import java.util.concurrent.ConcurrentHashMap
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
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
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
    private val wikidataBaseUrl: String = DEFAULT_WIKIDATA_BASE_URL,
    private val wikipediaBaseUrl: String = DEFAULT_WIKIPEDIA_BASE_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : IsbnLookupService {

    private data class CachedCreatorResearch(val profile: CreatorResearchProfile?)

    private val creatorResearchCache = ConcurrentHashMap<String, CachedCreatorResearch>()

    override suspend fun researchCreator(
        creatorName: String,
        workType: WorkType,
    ): Result<CreatorResearchProfile?> {
        val primaryName = creatorName
            .substringBefore(',')
            .substringBefore(" & ")
            .substringBefore(" and ")
            .trim()
        if (primaryName.length < 2) {
            return Result.success(null)
        }
        val cacheKey = "${workType.name}:${primaryName.lowercase(Locale.US)}"
        creatorResearchCache[cacheKey]?.let { cached ->
            return Result.success(cached.profile)
        }

        return withContext(ioDispatcher) {
            val profile = queryWikidataPeople(primaryName, workType, limit = 1).firstOrNull()
            creatorResearchCache[cacheKey] = CachedCreatorResearch(profile)
            Result.success(profile)
        }
    }

    override suspend fun searchHistoricalFigures(
        query: String,
        limit: Int,
    ): Result<List<CreatorResearchProfile>> {
        val trimmed = query.trim()
        val effectiveLimit = limit.coerceIn(1, 8)
        if (trimmed.length < 2) {
            return Result.success(emptyList())
        }
        return withContext(ioDispatcher) {
            val profiles = queryWikidataPeople(trimmed, WorkType.BOOK, limit = effectiveLimit)
            profiles.forEach { profile ->
                val key = "${WorkType.BOOK.name}:${profile.name.lowercase(Locale.US)}"
                creatorResearchCache.putIfAbsent(key, CachedCreatorResearch(profile))
            }
            Result.success(profiles)
        }
    }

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

    override suspend fun searchWorks(
        query: String,
        workType: WorkType,
        limit: Int,
    ): Result<List<WorkAutocompleteSuggestion>> {
        val trimmed = query.trim()
        val effectiveLimit = limit.coerceIn(1, 10)
        if (trimmed.length < 2) {
            return Result.success(emptyList())
        }

        return withContext(ioDispatcher) {
            val rawResults = when (workType) {
                WorkType.BOOK -> {
                    searchOpenLibraryBooks(trimmed, effectiveLimit)
                        .ifEmpty { searchGoogleBooks(trimmed, effectiveLimit) }
                }
                WorkType.MOVIE -> searchWikidataMovies(trimmed, effectiveLimit)
            }
            val deduped = rawResults
                .filter { it.title.isNotBlank() }
                .distinctBy { "${it.title.trim().lowercase(Locale.US)}::${it.creatorName.trim().lowercase(Locale.US)}" }
                .take(effectiveLimit)
            Result.success(deduped)
        }
    }

    private suspend fun searchOpenLibraryBooks(
        query: String,
        limit: Int,
    ): List<WorkAutocompleteSuggestion> {
        val base = openLibraryBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val url = "$base/search.json?q=$encoded&limit=$limit&fields=title,author_name,first_publish_year,isbn,language,publisher,publish_place,cover_i"
        val body = fetchJsonBody(url) ?: return emptyList()
        val root = parseJsonObject(body) ?: return emptyList()
        val docs = root.arrayField("docs")
        if (docs.isEmpty()) return emptyList()

        return docs.mapNotNull { element ->
            val doc = element as? JsonObject ?: return@mapNotNull null
            val title = doc.stringField("title")
            if (title.isEmpty()) return@mapNotNull null
            val rawAuthors = doc.arrayField("author_name")
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                .filter { it.isNotEmpty() }
            val splitAuthors = IsbnUtils.splitAuthorList(rawAuthors)
            val creatorName = splitAuthors.firstOrNull().orEmpty()
            val coAuthorNames = splitAuthors.drop(1).take(3)
            val year = doc.stringField("first_publish_year")
                .ifEmpty { extractYear(doc.firstStringInArray("publish_year")) }
            val publisher = doc.firstStringInArray("publisher")
            val publishPlace = doc.firstStringInArray("publish_place")
            val editionLabel = buildEditionLabel(
                explicitEditionName = "",
                publisher = publisher,
                publishedYear = year,
                physicalFormat = "",
            )
            val isbns = doc.arrayField("isbn")
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.let(IsbnUtils::normalizeIsbn) }
                .filter { IsbnUtils.isValidIsbn(it) }
            val bestIsbn = isbns.firstOrNull { it.length == 13 } ?: isbns.firstOrNull().orEmpty()
            val langCode = doc.firstStringInArray("language")
            val originalLanguage = mapLanguageCodeToDisplayName(langCode)
            val eraAndOrigin = buildOriginLabel(
                placeOrCountry = publishPlace,
                language = originalLanguage,
                year = year,
            )
            val coverId = doc.stringField("cover_i")
            val coverUrl = when {
                coverId.isNotEmpty() -> "https://covers.openlibrary.org/b/id/$coverId-M.jpg"
                bestIsbn.isNotEmpty() -> "https://covers.openlibrary.org/b/isbn/$bestIsbn-M.jpg?default=false"
                else -> ""
            }
            WorkAutocompleteSuggestion(
                workType = WorkType.BOOK,
                title = title,
                creatorName = creatorName,
                coAuthorNames = coAuthorNames,
                yearOrEra = year,
                eraAndOrigin = eraAndOrigin,
                isbn = bestIsbn,
                editionLabel = editionLabel,
                originalLanguage = originalLanguage,
                primarySources = buildSuggestedPrimarySources(
                    workType = WorkType.BOOK,
                    title = title,
                    creatorName = creatorName,
                    year = year,
                    translatorName = "",
                ),
                coverImageUrl = coverUrl,
                sourceLabel = SOURCE_OPEN_LIBRARY,
            )
        }
    }

    private suspend fun searchGoogleBooks(
        query: String,
        limit: Int,
    ): List<WorkAutocompleteSuggestion> {
        val base = googleBooksBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val body = fetchJsonBody("$base/books/v1/volumes?q=$encoded&maxResults=$limit") ?: return emptyList()
        val root = parseJsonObject(body) ?: return emptyList()
        val items = root.arrayField("items")
        if (items.isEmpty()) return emptyList()

        return items.mapNotNull { element ->
            val info = (element as? JsonObject)?.get("volumeInfo") as? JsonObject ?: return@mapNotNull null
            val title = info.stringField("title")
            if (title.isEmpty()) return@mapNotNull null
            val subtitle = info.stringField("subtitle")
            val description = info.stringField("description")
            val rawAuthors = info.arrayField("authors")
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                .filter { it.isNotEmpty() }
            val publisher = info.stringField("publisher")
            val year = extractYear(info.stringField("publishedDate"))
            val identifiers = info.arrayField("industryIdentifiers")
                .mapNotNull { (it as? JsonObject)?.stringField("identifier")?.let(IsbnUtils::normalizeIsbn) }
                .filter { IsbnUtils.isValidIsbn(it) }
            val bestIsbn = identifiers.firstOrNull { it.length == 13 } ?: identifiers.firstOrNull().orEmpty()
            val translatorName = extractTranslatorFromText(subtitle)
                .ifEmpty { extractTranslatorFromText(description) }
            val (forewordAuthorName, forewordRoleLabel) = extractForewordFromText(subtitle)
                .takeIf { it.first.isNotEmpty() }
                ?: extractForewordFromText(description)
            val splitAuthors = IsbnUtils.splitAuthorList(
                rawAuthors = rawAuthors,
                excludeNames = listOf(translatorName, forewordAuthorName),
            ).ifEmpty { IsbnUtils.splitAuthorList(rawAuthors) }
            val creatorName = splitAuthors.firstOrNull().orEmpty()
            val coAuthorNames = splitAuthors.drop(1).take(3)
            val originalLanguage = if (translatorName.isEmpty()) {
                mapLanguageCodeToDisplayName(info.stringField("language"))
            } else {
                ""
            }
            val googleThumb = extractGoogleBooksThumbnail(info)
            val coverUrl = googleThumb.ifEmpty {
                if (bestIsbn.isNotEmpty()) "https://covers.openlibrary.org/b/isbn/$bestIsbn-M.jpg?default=false" else ""
            }
            WorkAutocompleteSuggestion(
                workType = WorkType.BOOK,
                title = title,
                creatorName = creatorName,
                coAuthorNames = coAuthorNames,
                yearOrEra = year,
                eraAndOrigin = buildOriginLabel(placeOrCountry = "", language = originalLanguage, year = year),
                isbn = bestIsbn,
                editionLabel = buildEditionLabel("", publisher, year, ""),
                originalLanguage = originalLanguage,
                translatorName = translatorName,
                forewordAuthorName = forewordAuthorName,
                forewordRoleLabel = forewordRoleLabel,
                primarySources = buildSuggestedPrimarySources(
                    workType = WorkType.BOOK,
                    title = title,
                    creatorName = creatorName,
                    year = year,
                    translatorName = translatorName,
                ),
                coverImageUrl = coverUrl,
                sourceLabel = SOURCE_GOOGLE_BOOKS,
            )
        }
    }

    private data class WikidataFilmCandidate(
        val id: String,
        val label: String,
        val description: String,
    )

    private suspend fun searchWikidataMovies(
        query: String,
        limit: Int,
    ): List<WorkAutocompleteSuggestion> {
        val base = wikidataBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())

        // 1. Fast prefix/entity search on Wikidata
        val candidates = LinkedHashMap<String, WikidataFilmCandidate>()
        val entitySearchUrl = "$base/w/api.php?action=wbsearchentities&search=$encoded&language=en&format=json&limit=15"
        fetchJsonBody(entitySearchUrl)
            ?.let(::parseJsonObject)
            ?.arrayField("search")
            ?.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                val id = obj.stringField("id")
                val label = obj.stringField("label")
                val desc = obj.stringField("description")
                if (id.startsWith("Q") && label.isNotEmpty() && isLikelyFilmDescription(desc)) {
                    candidates.putIfAbsent(id, WikidataFilmCandidate(id, label, desc))
                }
            }

        // 2. Fallback film-scoped CirrusSearch (`haswbstatement:P31=Q11424`) for partial/ambiguous titles
        if (candidates.size < limit) {
            val srSearch = URLEncoder.encode("$query haswbstatement:P31=Q11424", StandardCharsets.UTF_8.name())
            val cirrusUrl = "$base/w/api.php?action=query&list=search&srsearch=$srSearch&srlimit=$limit&format=json"
            fetchJsonBody(cirrusUrl)
                ?.let(::parseJsonObject)
                ?.let { it["query"] as? JsonObject }
                ?.arrayField("search")
                ?.forEach { element ->
                    val obj = element as? JsonObject ?: return@forEach
                    val qid = obj.stringField("title")
                    val snippet = obj.stringField("snippet")
                        .replace(HTML_TAG_REGEX, "")
                        .replace("&amp;", "&")
                        .trim()
                    if (qid.startsWith("Q")) {
                        candidates.putIfAbsent(qid, WikidataFilmCandidate(qid, "", snippet))
                    }
                }
        }

        val topCandidates = candidates.values.take(limit)
        if (topCandidates.isEmpty()) return emptyList()

        // 3. Batch-enrich candidates via `wbgetentities` to resolve Director (P57), Country (P495),
        //    Original Language (P364), and Release Year (P577) accurately.
        val entityIdsParam = topCandidates.joinToString("|") { it.id }
        val entitiesObj = fetchJsonBody(
            "$base/w/api.php?action=wbgetentities&ids=$entityIdsParam&props=labels|descriptions|claims|sitelinks&languages=en&format=json",
        )?.let(::parseJsonObject)?.get("entities") as? JsonObject

        val refIdsToResolve = linkedSetOf<String>()
        if (entitiesObj != null) {
            for (cand in topCandidates) {
                val entity = entitiesObj[cand.id] as? JsonObject ?: continue
                val claims = entity["claims"] as? JsonObject ?: continue
                extractClaimEntityIds(claims, "P57", max = 2).forEach { refIdsToResolve += it }
                extractClaimEntityIds(claims, "P495", max = 2).forEach { refIdsToResolve += it }
                extractClaimEntityIds(claims, "P364", max = 1).forEach { refIdsToResolve += it }
            }
        }

        val resolvedLabels = mutableMapOf<String, String>()
        val resolvedGenders = mutableMapOf<String, VoiceGender>()
        if (refIdsToResolve.isNotEmpty()) {
            val refIdsParam = refIdsToResolve.take(30).joinToString("|")
            val refEntities = fetchJsonBody(
                "$base/w/api.php?action=wbgetentities&ids=$refIdsParam&props=labels|claims&languages=en&format=json",
            )?.let(::parseJsonObject)?.get("entities") as? JsonObject
            refEntities?.forEach { (qid, el) ->
                val obj = el as? JsonObject ?: return@forEach
                val label = (obj["labels"] as? JsonObject)
                    ?.let { it["en"] as? JsonObject }
                    ?.stringField("value")
                    .orEmpty()
                if (label.isNotEmpty()) resolvedLabels[qid] = label
                (obj["claims"] as? JsonObject)?.let(::extractVoiceGenderFromClaims)?.let { gender ->
                    resolvedGenders[qid] = gender
                }
            }
        }

        return topCandidates.mapNotNull { cand ->
            val entity = entitiesObj?.get(cand.id) as? JsonObject
            val entityLabel = ((entity?.get("labels") as? JsonObject)?.get("en") as? JsonObject)
                ?.stringField("value")
                .orEmpty()
            val entityDesc = ((entity?.get("descriptions") as? JsonObject)?.get("en") as? JsonObject)
                ?.stringField("value")
                .orEmpty()
            val claims = entity?.get("claims") as? JsonObject

            val title = entityLabel.ifEmpty { cand.label }
            if (title.isEmpty()) return@mapNotNull null
            val desc = entityDesc.ifEmpty { cand.description }

            val claimDirectorIds = claims?.let { extractClaimEntityIds(it, "P57", max = 2) }.orEmpty()
            val claimDirectors = claimDirectorIds
                .mapNotNull { resolvedLabels[it] }
                .distinct()
            val director = claimDirectors.joinToString(", ")
                .ifEmpty { extractDirectorFromFilmDescription(desc) }
            val directorGender = claimDirectorIds.firstNotNullOfOrNull { resolvedGenders[it] }

            val year = claims?.let { extractClaimYear(it, "P577") }
                ?.takeIf { it.isNotEmpty() }
                ?: extractYear(desc)

            val countries = claims?.let { extractClaimEntityIds(it, "P495", max = 2) }
                ?.mapNotNull { resolvedLabels[it] }
                ?.distinct()
                .orEmpty()
            val claimLanguage = claims?.let { extractClaimEntityIds(it, "P364", max = 1) }
                ?.firstNotNullOfOrNull { resolvedLabels[it] }
                .orEmpty()
            val originFromDesc = extractOriginFromFilmDescription(desc)
            val eraAndOrigin = countries.joinToString(" · ")
                .ifEmpty { originFromDesc }
                .ifEmpty { claimLanguage }

            val enwikiTitle = ((entity?.get("sitelinks") as? JsonObject)?.get("enwiki") as? JsonObject)
                ?.stringField("title")
                .orEmpty()
            val posterUrl = resolveReliableFilmPosterUrl(
                enwikiTitle = enwikiTitle,
                claims = claims,
            )

            WorkAutocompleteSuggestion(
                workType = WorkType.MOVIE,
                title = title,
                creatorName = director,
                creatorVoiceGender = directorGender,
                yearOrEra = year,
                eraAndOrigin = eraAndOrigin,
                originalLanguage = claimLanguage,
                primarySources = buildSuggestedPrimarySources(
                    workType = WorkType.MOVIE,
                    title = title,
                    creatorName = director,
                    year = year,
                    translatorName = "",
                ),
                coverImageUrl = posterUrl,
                sourceLabel = SOURCE_WIKIDATA,
            )
        }
    }

    private fun isLikelyFilmDescription(description: String): Boolean {
        if (description.isBlank()) return false
        val lower = description.lowercase(Locale.US)
        if (!FILM_WORD_REGEX.containsMatchIn(lower)) return false
        return NON_FILM_DESCRIPTION_MARKERS.none { marker -> lower.contains(marker) }
    }

    private fun extractDirectorFromFilmDescription(description: String): String {
        if (description.isBlank()) return ""
        val match = FILM_DIRECTOR_REGEX.find(description) ?: return ""
        return match.groupValues[1]
            .trim()
            .trimEnd('.', ',', ';', ')')
            .trim()
    }

    private fun extractOriginFromFilmDescription(description: String): String {
        if (description.isBlank()) return ""
        val match = FILM_ORIGIN_PREFIX_REGEX.find(description) ?: return ""
        return match.groupValues[1].trim()
    }

    private fun extractClaimEntityIds(claims: JsonObject, prop: String, max: Int): List<String> {
        val list = claims.arrayField(prop)
        if (list.isEmpty()) return emptyList()
        val ids = mutableListOf<String>()
        for (el in list) {
            val id = ((el as? JsonObject)?.get("mainsnak") as? JsonObject)
                ?.let { it["datavalue"] as? JsonObject }
                ?.let { it["value"] as? JsonObject }
                ?.stringField("id")
                .orEmpty()
            if (id.startsWith("Q") && id !in ids) {
                ids += id
                if (ids.size >= max) break
            }
        }
        return ids
    }

    private suspend fun queryWikidataPeople(
        query: String,
        workType: WorkType,
        limit: Int,
    ): List<CreatorResearchProfile> {
        val base = wikidataBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return emptyList()

        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val searchLimit = (limit * 2 + 4).coerceIn(8, 15)
        val searchUrl = "$base/w/api.php?action=wbsearchentities&search=$encoded&language=en&format=json&limit=$searchLimit"
        val searchResults = fetchJsonBody(searchUrl)
            ?.let(::parseJsonObject)
            ?.arrayField("search")
            ?: return emptyList()
        if (searchResults.isEmpty()) return emptyList()

        val rankedIds = searchResults.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.stringField("id")
            if (!id.startsWith("Q")) return@mapNotNull null
            val label = obj.stringField("label")
            val desc = obj.stringField("description")
            val descLower = desc.lowercase(Locale.US)
            if (NON_HUMAN_CREATOR_MARKERS.any { marker -> descLower.contains(marker) }) {
                return@mapNotNull null
            }
            var score = 0
            if (label.equals(query, ignoreCase = true)) score += 10
            if (label.startsWith(query, ignoreCase = true)) score += 4
            if (workType == WorkType.MOVIE && (descLower.contains("director") || descLower.contains("filmmaker"))) {
                score += 6
            }
            if (workType == WorkType.BOOK && (descLower.contains("author") || descLower.contains("writer") || descLower.contains("novelist") || descLower.contains("poet") || descLower.contains("philosopher"))) {
                score += 6
            }
            if (HUMAN_CREATOR_ROLE_MARKERS.any { marker -> descLower.contains(marker) }) {
                score += 4
            }
            id to score
        }.sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take((limit + 3).coerceAtMost(8))

        if (rankedIds.isEmpty()) return emptyList()

        val idsParam = rankedIds.joinToString("|")
        val entitiesObj = fetchJsonBody(
            "$base/w/api.php?action=wbgetentities&ids=$idsParam&props=labels|descriptions|claims&languages=en&format=json",
        )?.let(::parseJsonObject)?.get("entities") as? JsonObject ?: return emptyList()

        // Keep only entities confirmed as human (`P31 = Q5`)
        val humanEntities = rankedIds.mapNotNull { qid ->
            val entity = entitiesObj[qid] as? JsonObject ?: return@mapNotNull null
            val claims = entity["claims"] as? JsonObject ?: return@mapNotNull null
            val instances = extractClaimEntityIds(claims, "P31", max = 6)
            if ("Q5" in instances) entity else null
        }.take(limit)

        if (humanEntities.isEmpty()) return emptyList()

        // Batch-resolve all referenced citizenship, birthplace, language, notable works,
        // occupation (P106), and intellectual movement (P135) labels in ONE request.
        val allRefIds = linkedSetOf<String>()
        for (entity in humanEntities) {
            val claims = entity["claims"] as? JsonObject ?: continue
            allRefIds += extractClaimEntityIds(claims, "P27", max = 2)
            allRefIds += extractClaimEntityIds(claims, "P19", max = 1)
            allRefIds += extractClaimEntityIds(claims, "P103", max = 1)
            allRefIds += extractClaimEntityIds(claims, "P1412", max = 1)
            allRefIds += extractClaimEntityIds(claims, "P800", max = 4)
            allRefIds += extractClaimEntityIds(claims, "P106", max = 3)
            allRefIds += extractClaimEntityIds(claims, "P135", max = 2)
        }

        val refLabels = if (allRefIds.isNotEmpty()) {
            val refParam = allRefIds.take(45).joinToString("|")
            val refEntities = fetchJsonBody(
                "$base/w/api.php?action=wbgetentities&ids=$refParam&props=labels&languages=en&format=json",
            )?.let(::parseJsonObject)?.get("entities") as? JsonObject
            buildMap {
                refEntities?.forEach { (qid, el) ->
                    val label = ((el as? JsonObject)?.get("labels") as? JsonObject)
                        ?.let { it["en"] as? JsonObject }
                        ?.stringField("value")
                        .orEmpty()
                    if (label.isNotEmpty()) put(qid, label)
                }
            }
        } else {
            emptyMap()
        }

        return humanEntities.mapNotNull { entity ->
            val claims = entity["claims"] as? JsonObject ?: return@mapNotNull null
            val resolvedName = ((entity["labels"] as? JsonObject)?.get("en") as? JsonObject)
                ?.stringField("value")
                .orEmpty()
                .ifEmpty { query }
            val rawDescription = ((entity["descriptions"] as? JsonObject)?.get("en") as? JsonObject)
                ?.stringField("value")
                .orEmpty()

            val voiceGender = extractVoiceGenderFromClaims(claims)
            val birthYear = extractClaimHistoricalYear(claims, "P569")
            val deathYear = extractClaimHistoricalYear(claims, "P570")
            val lifespan = when {
                birthYear.isNotEmpty() && deathYear.isNotEmpty() -> "$birthYear–$deathYear"
                birthYear.isNotEmpty() -> "b. $birthYear"
                deathYear.isNotEmpty() -> "d. $deathYear"
                else -> ""
            }

            val countries = extractClaimEntityIds(claims, "P27", max = 2).mapNotNull { refLabels[it] }.distinct()
            val birthplace = extractClaimEntityIds(claims, "P19", max = 1).firstNotNullOfOrNull { refLabels[it] }.orEmpty()
            val nativeLanguage = (extractClaimEntityIds(claims, "P103", max = 1) + extractClaimEntityIds(claims, "P1412", max = 1))
                .firstNotNullOfOrNull { refLabels[it] }
                .orEmpty()
            val notableWorks = extractClaimEntityIds(claims, "P800", max = 4).mapNotNull { refLabels[it] }.distinct()
            val occupations = extractClaimEntityIds(claims, "P106", max = 3).mapNotNull { refLabels[it] }.distinct()
            val movements = extractClaimEntityIds(claims, "P135", max = 2).mapNotNull { refLabels[it] }.distinct()

            val geoOrigin = when {
                birthplace.isNotEmpty() && countries.isNotEmpty() &&
                    !countries.first().equals(birthplace, ignoreCase = true) ->
                    "$birthplace, ${countries.first()}"
                countries.isNotEmpty() -> countries.joinToString(" · ")
                birthplace.isNotEmpty() -> birthplace
                else -> ""
            }
            val eraAndOrigin = when {
                geoOrigin.isNotEmpty() && lifespan.isNotEmpty() -> "$geoOrigin ($lifespan)"
                geoOrigin.isNotEmpty() -> geoOrigin
                lifespan.isNotEmpty() -> lifespan
                else -> ""
            }
            val shortBio = if (rawDescription.isNotEmpty()) {
                val capitalized = rawDescription.replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                }
                if (lifespan.isNotEmpty() && !capitalized.contains(birthYear.ifEmpty { lifespan })) {
                    "$capitalized ($lifespan)."
                } else {
                    "$capitalized."
                }
            } else {
                ""
            }
            val eraDescriptor = describeHistoricalPeriod(birthYear, deathYear)
            val backgroundPlaceAndEra = buildList {
                if (eraDescriptor.isNotEmpty()) add(eraDescriptor)
                if (geoOrigin.isNotEmpty()) add(geoOrigin)
            }.joinToString(" ").trim()
            val intellectualStyle = buildString {
                val roleLead = when {
                    occupations.isNotEmpty() && movements.isNotEmpty() ->
                        "${occupations.joinToString(", ")} associated with ${movements.joinToString(", ")}"
                    occupations.isNotEmpty() -> occupations.joinToString(", ")
                    rawDescription.isNotEmpty() -> rawDescription
                    else -> "historical figure"
                }
                append("Speak as if you were $resolvedName ($roleLead)")
                if (backgroundPlaceAndEra.isNotEmpty()) {
                    val lifespanSuffix = lifespan.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                    append(" — embodying the lived worldview, temperament, cultural assumptions, and historical background of someone from $backgroundPlaceAndEra$lifespanSuffix")
                } else if (lifespan.isNotEmpty()) {
                    append(" — embodying the lived worldview, temperament, and historical background of $lifespan")
                }
                if (notableWorks.isNotEmpty()) {
                    append(", reasoning directly from ${notableWorks.take(3).joinToString(", ")} and surviving writings")
                } else {
                    append(", reasoning strictly from surviving primary writings, letters, and documented statements")
                }
                append(".")
            }
            val primarySources = buildList {
                notableWorks.forEach { add(it) }
                when (workType) {
                    WorkType.BOOK -> add("Published writings, letters, journals, and essays by $resolvedName")
                    WorkType.MOVIE -> add("Films, screenplays, recorded interviews, commentaries, and essays by $resolvedName")
                }
            }.distinct()
            val accentHint = when {
                geoOrigin.isNotEmpty() -> "Natural, dignified cadence suited to $geoOrigin"
                nativeLanguage.isNotEmpty() -> "Natural, dignified $nativeLanguage-inflected cadence"
                else -> ""
            }

            CreatorResearchProfile(
                name = resolvedName,
                voiceGender = voiceGender,
                lifespan = lifespan,
                eraAndOrigin = eraAndOrigin,
                nativeLanguage = nativeLanguage,
                shortBio = shortBio,
                intellectualStyle = intellectualStyle,
                primarySources = primarySources,
                accentHint = accentHint,
                sourceLabel = SOURCE_WIKIDATA,
            )
        }.distinctBy { it.name.lowercase(Locale.US) }
    }

    private fun extractVoiceGenderFromClaims(claims: JsonObject): VoiceGender? {
        val genderIds = extractClaimEntityIds(claims, "P21", max = 3)
        for (qid in genderIds) {
            when (qid) {
                in WIKIDATA_FEMALE_QIDS -> return VoiceGender.FEMALE
                in WIKIDATA_MALE_QIDS -> return VoiceGender.MALE
            }
        }
        return null
    }

    private fun extractClaimHistoricalYear(claims: JsonObject, prop: String): String {
        val list = claims.arrayField(prop)
        for (el in list) {
            val timeStr = ((el as? JsonObject)?.get("mainsnak") as? JsonObject)
                ?.let { it["datavalue"] as? JsonObject }
                ?.let { it["value"] as? JsonObject }
                ?.stringField("time")
                .orEmpty()
            val match = WIKIDATA_TIME_YEAR_REGEX.find(timeStr) ?: continue
            val sign = match.groupValues[1]
            val rawYear = match.groupValues[2].toIntOrNull() ?: continue
            if (rawYear == 0) continue
            return if (sign == "-") "$rawYear BCE" else rawYear.toString()
        }
        return ""
    }

    private fun describeHistoricalPeriod(birthYear: String, deathYear: String): String {
        fun parseYearNumber(raw: String): Pair<Int, Boolean>? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val isBce = trimmed.endsWith("BCE", ignoreCase = true)
            val num = trimmed.removeSuffix("BCE").removeSuffix("bce").trim().toIntOrNull() ?: return null
            return num to isBce
        }

        fun centuryBand(year: Int, isBce: Boolean): String {
            if (isBce || year < 1000) {
                val century = ((year - 1) / 100) + 1
                val suffix = when {
                    century % 100 in 11..13 -> "th"
                    century % 10 == 1 -> "st"
                    century % 10 == 2 -> "nd"
                    century % 10 == 3 -> "rd"
                    else -> "th"
                }
                return if (isBce) "$century$suffix-century BCE" else "$century$suffix-century"
            }
            val hundred = (year / 100) * 100
            return "${hundred}s"
        }

        val start = parseYearNumber(birthYear)
        val end = parseYearNumber(deathYear)
        return when {
            start != null && end != null -> {
                val startBand = centuryBand(start.first, start.second)
                val endBand = centuryBand(end.first, end.second)
                if (startBand == endBand) startBand else "$startBand–$endBand"
            }
            start != null -> centuryBand(start.first, start.second)
            end != null -> centuryBand(end.first, end.second)
            else -> ""
        }
    }

    private fun extractClaimYear(claims: JsonObject, prop: String): String {
        val list = claims.arrayField(prop)
        for (el in list) {
            val timeStr = ((el as? JsonObject)?.get("mainsnak") as? JsonObject)
                ?.let { it["datavalue"] as? JsonObject }
                ?.let { it["value"] as? JsonObject }
                ?.stringField("time")
                .orEmpty()
            val year = extractYear(timeStr)
            if (year.isNotEmpty()) return year
        }
        return ""
    }

    private fun buildOriginLabel(
        placeOrCountry: String,
        language: String,
        year: String,
    ): String {
        val cleanPlace = placeOrCountry.trim()
        val cleanLang = language.trim()
        return when {
            cleanPlace.isNotEmpty() -> cleanPlace
            cleanLang.isNotEmpty() && year.isNotEmpty() -> "$cleanLang ($year)"
            cleanLang.isNotEmpty() -> cleanLang
            else -> ""
        }
    }

    private fun buildSuggestedPrimarySources(
        workType: WorkType,
        title: String,
        creatorName: String,
        year: String,
        translatorName: String,
    ): List<String> {
        val yearSuffix = if (year.isNotBlank()) " ($year)" else ""
        val cleanCreator = creatorName.trim()
        // Never add the translator's notes into the Author's primary sources;
        // translator sources are scoped strictly to WorkContext.translatorPrimarySources.
        @Suppress("UNUSED_VARIABLE")
        val ignoredTranslator = translatorName
        return when (workType) {
            WorkType.BOOK -> buildList {
                add("$title$yearSuffix")
                if (cleanCreator.isNotEmpty()) {
                    add("Published writings, letters, journals, and notebooks by $cleanCreator")
                }
            }
            WorkType.MOVIE -> buildList {
                add("$title$yearSuffix (film, visual framing, editing, and screenplay)")
                if (cleanCreator.isNotEmpty()) {
                    add("Recorded interviews, commentaries, essays, and production notes by $cleanCreator")
                }
            }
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
        val (forewordAuthorName, forewordRoleLabel) = extractOpenLibraryForeword(
            editionObj = editionObj,
            byStatement = byStatement,
            subtitle = subtitle,
        )

        val rawAuthors = resolveOpenLibraryAuthors(
            base = base,
            editionObj = editionObj,
            byStatement = byStatement,
        )
        val authors = IsbnUtils.splitAuthorList(
            rawAuthors = rawAuthors,
            excludeNames = listOf(translatorName, forewordAuthorName),
        ).ifEmpty {
            extractAuthorFallbackFromByStatement(byStatement)
                ?.let { IsbnUtils.splitAuthorList(listOf(it), excludeNames = listOf(translatorName, forewordAuthorName)) }
                .orEmpty()
        }.ifEmpty { IsbnUtils.splitAuthorList(rawAuthors) }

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
            forewordAuthorName = forewordAuthorName,
            forewordRoleLabel = forewordRoleLabel,
            coverImageUrl = "https://covers.openlibrary.org/b/isbn/$normalizedIsbn-M.jpg?default=false",
            sourceLabel = SOURCE_OPEN_LIBRARY,
        )
    }

    private suspend fun resolveOpenLibraryAuthors(
        base: String,
        editionObj: JsonObject,
        byStatement: String,
    ): List<String> {
        // Prefer canonical Open Library Work authors first (they record the true original author,
        // whereas edition-level `authors` arrays often put translators or editors first).
        val authorKeys = linkedSetOf<String>()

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

        editionObj.arrayField("authors").forEach { element ->
            val key = (element as? JsonObject)?.stringField("key").orEmpty()
            if (isSafeRelativePath(key)) {
                authorKeys += key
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
        val description = matchedVolume.stringField("description")
        val rawAuthors = matchedVolume.arrayField("authors")
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .filter { it.isNotEmpty() }
        val publisher = matchedVolume.stringField("publisher")
        val publishedYear = extractYear(matchedVolume.stringField("publishedDate"))
        val editionLabel = buildEditionLabel(
            explicitEditionName = "",
            publisher = publisher,
            publishedYear = publishedYear,
            physicalFormat = "",
        )
        val translatorName = extractTranslatorFromText(subtitle)
            .ifEmpty { extractTranslatorFromText(description) }
        val (forewordAuthorName, forewordRoleLabel) = extractForewordFromText(subtitle)
            .takeIf { it.first.isNotEmpty() }
            ?: extractForewordFromText(description)
        val authors = IsbnUtils.splitAuthorList(
            rawAuthors = rawAuthors,
            excludeNames = listOf(translatorName, forewordAuthorName),
        ).ifEmpty { IsbnUtils.splitAuthorList(rawAuthors) }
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
            forewordAuthorName = forewordAuthorName,
            forewordRoleLabel = forewordRoleLabel,
            coverImageUrl = extractGoogleBooksThumbnail(matchedVolume).ifEmpty {
                "https://covers.openlibrary.org/b/isbn/$normalizedIsbn-M.jpg?default=false"
            },
            sourceLabel = SOURCE_GOOGLE_BOOKS,
        )
    }

    private suspend fun resolveReliableFilmPosterUrl(
        enwikiTitle: String,
        claims: JsonObject?,
    ): String {
        val wikiBase = wikipediaBaseUrl.trim().trimEnd('/')
        if (wikiBase.isNotEmpty() && enwikiTitle.isNotEmpty()) {
            val encodedTitle = URLEncoder.encode(enwikiTitle.replace(' ', '_'), StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            val summary = fetchJsonBody("$wikiBase/api/rest_v1/page/summary/$encodedTitle")
                ?.let(::parseJsonObject)
            val thumb = (summary?.get("thumbnail") as? JsonObject)?.stringField("source").orEmpty()
            if (thumb.startsWith("https://", ignoreCase = true)) {
                return thumb
            }
        }
        val commonsFile = claims?.let {
            extractClaimStringValue(it, "P3383").ifEmpty { extractClaimStringValue(it, "P18") }
        }.orEmpty()
        if (commonsFile.isNotEmpty()) {
            val encodedFile = URLEncoder.encode(commonsFile.replace(' ', '_'), StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            return "https://commons.wikimedia.org/wiki/Special:FilePath/$encodedFile?width=360"
        }
        return ""
    }

    private fun extractClaimStringValue(claims: JsonObject, prop: String): String {
        val list = claims.arrayField(prop)
        for (el in list) {
            val value = ((el as? JsonObject)?.get("mainsnak") as? JsonObject)
                ?.let { it["datavalue"] as? JsonObject }
                ?.stringField("value")
                .orEmpty()
            if (value.isNotEmpty()) return value
        }
        return ""
    }

    private fun extractGoogleBooksThumbnail(volumeInfo: JsonObject): String {
        val imageLinks = volumeInfo["imageLinks"] as? JsonObject ?: return ""
        val raw = imageLinks.stringField("thumbnail")
            .ifEmpty { imageLinks.stringField("smallThumbnail") }
        if (raw.isEmpty()) return ""
        return if (raw.startsWith("http://", ignoreCase = true)) {
            "https://${raw.removePrefix("http://").removePrefix("HTTP://")}"
        } else {
            raw
        }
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

    private fun extractOpenLibraryForeword(
        editionObj: JsonObject,
        byStatement: String,
        subtitle: String,
    ): Pair<String, String> {
        // 1. Structured `contributors: [{ "name": "...", "role": "Foreword" | "Introduction" | "Preface" | "Afterword" }]`
        editionObj.arrayField("contributors").forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val role = obj.stringField("role")
            val name = obj.stringField("name")
            val matchedLabel = mapForewordRoleLabel(role)
            if (name.isNotEmpty() && matchedLabel != null) {
                return name to matchedLabel
            }
        }

        // 2. String `contributions: ["Tim Parks (Introduction)", "Christian Gauss (Foreword)"]`
        editionObj.arrayField("contributions").forEach { element ->
            val entry = (element as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val matchedLabel = mapForewordRoleLabel(entry)
            if (entry.isNotEmpty() && matchedLabel != null) {
                val cleaned = entry
                    .replace(PARENTHETICAL_ROLE_REGEX, "")
                    .replace(TRAILING_FOREWORD_SUFFIX_REGEX, "")
                    .trim()
                    .trimEnd(',', ';', '-')
                    .trim()
                if (cleaned.isNotEmpty()) {
                    return cleaned to matchedLabel
                }
            }
        }

        // 3. Free-text `by_statement` or `subtitle` ("with an introduction by <Name>", "foreword by <Name>")
        return extractForewordFromText(byStatement)
            .takeIf { it.first.isNotEmpty() }
            ?: extractForewordFromText(subtitle)
    }

    private fun mapForewordRoleLabel(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("prologue") -> "Prologue"
            lower.contains("epilogue") -> "Epilogue"
            lower.contains("foreword") -> "Foreword"
            lower.contains("introduc") -> "Introduction"
            lower.contains("preface") -> "Preface"
            lower.contains("afterword") -> "Afterword"
            else -> null
        }
    }

    private fun extractForewordFromText(text: String): Pair<String, String> {
        if (text.isBlank()) return "" to "Foreword"
        val match = FOREWORD_BY_REGEX.find(text) ?: return "" to "Foreword"
        val role = mapForewordRoleLabel(match.groupValues[1]) ?: "Foreword"
        val name = match.groupValues[2]
            .trim()
            .trimEnd('.', ',', ';', ':', ')', ']')
            .trim()
        return name to role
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
        const val DEFAULT_WIKIDATA_BASE_URL: String = "https://www.wikidata.org"
        const val DEFAULT_WIKIPEDIA_BASE_URL: String = "https://en.wikipedia.org"
        const val SOURCE_OPEN_LIBRARY: String = "Open Library"
        const val SOURCE_GOOGLE_BOOKS: String = "Google Books"
        const val SOURCE_WIKIDATA: String = "Wikidata"

        private const val USER_AGENT = "Memories-Android/1.0 (https://github.com/frgorp/memories)"
        private const val MAX_AUTHOR_LOOKUPS = 5

        private val EMPTY_JSON_ARRAY = JsonArray(emptyList())
        private val YEAR_REGEX = Regex("\\b(1[4-9]\\d{2}|20\\d{2})\\b")
        private val WIKIDATA_TIME_YEAR_REGEX = Regex("^([+-])(\\d{1,4})-")
        private val WIKIDATA_FEMALE_QIDS = setOf("Q6581072", "Q1052281")
        private val WIKIDATA_MALE_QIDS = setOf("Q6581097", "Q2449503")
        private val HUMAN_CREATOR_ROLE_MARKERS = listOf(
            "author",
            "writer",
            "novelist",
            "poet",
            "philosopher",
            "director",
            "filmmaker",
            "screenwriter",
            "playwright",
            "dramatist",
            "essayist",
            "historian",
            "scholar",
            "journalist",
            "theorist",
            "critic",
            "emperor",
            "statesman",
            "scientist",
            "physicist",
            "mathematician",
            "artist",
            "composer",
            "intellectual",
            "thinker",
        )
        private val NON_HUMAN_CREATOR_MARKERS = listOf(
            "disambiguation",
            "television",
            "tv series",
            "video game",
            "soundtrack",
            "album",
            "song by",
            "novel by",
            "book by",
            "film by",
            "movie by",
            "play by",
            "poem by",
            "municipality",
            "unincorporated",
            "asteroid",
            "crater",
            "fictional",
            "character",
            "wikimedia",
            "category",
        )
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val FILM_WORD_REGEX = Regex("\\b(?:film|movie)\\b")
        private val FILM_DIRECTOR_REGEX = Regex(
            "(?i)(?:directed by|film by|movie by)\\s+([^.;,()]{2,80})",
        )
        private val FILM_ORIGIN_PREFIX_REGEX = Regex(
            "(?i)\\b(?:1[89]\\d{2}|20\\d{2})\\s+([A-Z][a-zA-Z\\- ]{2,30})\\s+(?:film|movie)\\b",
        )
        private val NON_FILM_DESCRIPTION_MARKERS = listOf(
            "soundtrack",
            "album",
            "video game",
            "research article",
            "scholarly article",
            "festival",
            "award",
            "film series",
            "television",
            "tv series",
            "episode",
            "character",
            "studio",
            "company",
            "screenplay",
            "book",
            "novel",
            "genre",
        )
        private val PARENTHETICAL_ROLE_REGEX = Regex("\\s*\\([^)]*\\)\\s*")
        private val TRAILING_TRANSLATOR_SUFFIX_REGEX = Regex("(?i)\\s*,?\\s*translator\\s*$")
        private val TRAILING_FOREWORD_SUFFIX_REGEX = Regex("(?i)\\s*,?\\s*(?:foreword|prologue|introduction|preface|afterword|epilogue)\\s*$")
        private val TRANSLATED_BY_REGEX = Regex(
            "(?i)(?:translated|translation)[^.;()\\[\\]]{0,60}?\\bby\\s+([^.;/()\\[\\]]{2,80})",
        )
        private val FOREWORD_BY_REGEX = Regex(
            "(?i)\\b(foreword|prologue|introduction|preface|afterword|epilogue)[^.;()\\[\\]]{0,40}?\\bby\\s+([^.;/()\\[\\]]{2,80})",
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
