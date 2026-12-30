package com.frgorp.memories.model

import kotlinx.serialization.Serializable

/**
 * Supported creative mediums for Memories conversations.
 * - [BOOK]: reader talks with the book's author about passages, chapters, or ideas.
 * - [MOVIE]: viewer talks with the film's director about scenes, timestamps, or confusing plotlines.
 */
@Serializable
enum class WorkType(
    val displayName: String,
    val creatorRoleLabel: String,
    val referenceUnitLabel: String,
    val sectionPlaceholder: String,
    val positionPlaceholder: String,
    val excerptPlaceholder: String,
) {
    BOOK(
        displayName = "Book",
        creatorRoleLabel = "Author",
        referenceUnitLabel = "Passage",
        sectionPlaceholder = "e.g. Book IV, §3 or Chapter 12",
        positionPlaceholder = "e.g. p. 42",
        excerptPlaceholder = "Quote or summarize the passage you are reading…",
    ),
    MOVIE(
        displayName = "Movie",
        creatorRoleLabel = "Director",
        referenceUnitLabel = "Scene",
        sectionPlaceholder = "e.g. Act II — Threshold of the Room",
        positionPlaceholder = "e.g. 01:34:10",
        excerptPlaceholder = "Describe the scene, visual motif, dialogue, or confusing plotline…",
    ),
}

/**
 * Active speaker perspective within a conversation:
 * - [CREATOR]: the book's author (or co-author) or film's director.
 * - [TRANSLATOR]: for translated books, the edition's translator discussing original-language nuance,
 *   lexical choices, and what primary textual evidence suggests the author was thinking.
 * - [FOREWORD]: for editions with a foreword, introduction, preface, or afterword author, speaking
 *   from that contributor's own foreword/introduction and their own documented written works.
 */
@Serializable
enum class SpeakerPerspective(val displayName: String) {
    CREATOR("Author / Director"),
    TRANSLATOR("Translator"),
    FOREWORD("Foreword / Intro"),
}

/**
 * Classification of verified primary sources that an author, director, or translator may draw from.
 * Secondary commentary, forums, fan theories, and "ending explained" summaries are strictly excluded.
 */
@Serializable
enum class PrimarySourceType(val displayLabel: String) {
    BOOK_PASSAGE("Book Passage"),
    LETTER("Correspondence / Letter"),
    JOURNAL_OR_NOTEBOOK("Journal / Notebook"),
    SPEECH_OR_TREATISE("Speech / Treatise"),
    HISTORICAL_RECORD("Historical Record"),
    FILM_SCENE("Film Scene / Visual Framing"),
    SCREENPLAY("Screenplay / Shooting Script"),
    DIRECTOR_INTERVIEW("Director Interview / Commentary"),
    DIRECTOR_ESSAY_OR_BOOK("Director Essay / Book"),
    PRODUCTION_NOTE("Production Note / Storyboard"),
    TRANSLATOR_NOTES("Translator Introduction / Notes"),
    FOREWORD_OR_INTRODUCTION("Foreword / Introduction"),
    ORIGINAL_LANGUAGE_TEXT("Original-Language Text / Lexicon"),
    SECONDARY_SCHOLARLY("Secondary Historical / Scholarly Source (Lower Weight)"),
    EXTRAPOLATION_FROM_CORPUS("Extrapolation from Primary Corpus"),
}

/**
 * A specific book passage or movie scene/plotline pinned by the user for discussion.
 */
@Serializable
data class ContextReference(
    val workType: WorkType = WorkType.BOOK,
    val workTitle: String,
    val sectionOrScene: String = "",
    val pageOrTimestamp: String = "",
    val excerptOrPlotline: String = "",
    val readerQuestionContext: String = "",
) {
    val isEmpty: Boolean
        get() = sectionOrScene.isBlank() &&
            pageOrTimestamp.isBlank() &&
            excerptOrPlotline.isBlank() &&
            readerQuestionContext.isBlank()

    fun formattedLocation(): String = listOf(sectionOrScene.trim(), pageOrTimestamp.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
}

/** Compatibility alias for book-oriented references. */
typealias PassageReference = ContextReference

/**
 * Metadata describing the specific book (including optional ISBN and translation edition)
 * or film the user is reading or watching.
 */
@Serializable
data class WorkContext(
    val id: String,
    val workType: WorkType = WorkType.BOOK,
    val title: String,
    val creatorName: String = "",
    val originalTitle: String = "",
    val yearOrEra: String = "",
    val mediumSpecificNotes: String = "",
    val summary: String = "",
    val activeReference: ContextReference? = null,
    val isbn: String = "",
    val editionLabel: String = "",
    val originalLanguage: String = "",
    val translatorName: String = "",
    val translatorPrimarySources: List<String> = emptyList(),
    val translatorNotes: String = "",
    val coAuthorNames: List<String> = emptyList(),
    val forewordAuthorName: String = "",
    val forewordRoleLabel: String = "Foreword",
    val forewordPrimarySources: List<String> = emptyList(),
    val forewordNotes: String = "",
    val coverImageUrl: String = "",
) {
    val isTranslation: Boolean
        get() = workType == WorkType.BOOK && translatorName.isNotBlank()

    val hasForewordAuthor: Boolean
        get() = workType == WorkType.BOOK && forewordAuthorName.isNotBlank()

    val normalizedForewordRoleLabel: String
        get() = forewordRoleLabel.trim().ifEmpty { "Foreword" }

    val allAuthorNames: List<String>
        get() = buildList {
            if (creatorName.isNotBlank()) add(creatorName.trim())
            coAuthorNames.map { it.trim() }.filter { it.isNotEmpty() }.forEach { co ->
                if (none { it.equals(co, ignoreCase = true) }) add(co)
            }
        }

    val normalizedIsbn: String
        get() = IsbnUtils.normalizeIsbn(isbn)

    val formattedIsbn: String
        get() = IsbnUtils.formatIsbnDisplay(isbn)

    val disambiguationKey: String
        get() = IsbnUtils.disambiguationKey(title = title, creatorName = creatorName, isbn = isbn)

    /**
     * Reliable remote cover/poster URL when available (explicit catalog URL or Open Library ISBN
     * cover for books with a valid ISBN), or empty string when no reliable source URL is known.
     */
    fun effectiveCoverImageUrl(): String {
        val explicit = coverImageUrl.trim()
        if (explicit.isNotEmpty()) return explicit
        if (workType == WorkType.BOOK && normalizedIsbn.isNotEmpty() && IsbnUtils.isValidIsbn(normalizedIsbn)) {
            return "https://covers.openlibrary.org/b/isbn/$normalizedIsbn-M.jpg?default=false"
        }
        return ""
    }
}

/** Compatibility alias for book-oriented contexts. */
typealias BookContext = WorkContext

/**
 * Grounded persona for either a book's author ([WorkType.BOOK]) or a film's director ([WorkType.MOVIE]).
 * All extrapolation must remain strictly within [primarySources] and [historicalConstraints].
 */
@Serializable
data class CreatorPersona(
    val id: String,
    val workType: WorkType = WorkType.BOOK,
    val name: String,
    val lifespan: String,
    val eraAndOrigin: String,
    val nativeLanguages: List<String> = emptyList(),
    val shortBio: String,
    val primarySources: List<String>,
    val intellectualStyle: String,
    val ambiguityPhilosophy: String = "",
    val historicalConstraints: String,
    val defaultWorks: List<WorkContext> = emptyList(),
    val defaultVoiceProfile: VoiceProfile,
    val promptVoiceDesignHint: String = "",
    val isCustom: Boolean = false,
) {
    val roleLabel: String get() = workType.creatorRoleLabel
}

/** Compatibility alias for author-oriented personas. */
typealias AuthorPersona = CreatorPersona

/**
 * Structured primary-source citation emitted alongside a creator's reply so the user can inspect
 * which primary text, letter, film scene, screenplay, or recorded interview informed the answer.
 */
@Serializable
data class SourceCitation(
    val workTitle: String,
    val location: String = "",
    val note: String = "",
    val sourceType: PrimarySourceType = PrimarySourceType.BOOK_PASSAGE,
)
