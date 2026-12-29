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
 * Classification of verified primary sources that an author or director may draw from.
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
 * Metadata describing the specific book or film the user is reading or watching.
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
)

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
