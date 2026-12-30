package com.frgorp.memories.ui

import com.frgorp.memories.model.WorkType

/**
 * Top-level navigation destinations for Memories.
 */
sealed interface MemoriesDestination {
    data object Library : MemoriesDestination
    data object BookClub : MemoriesDestination
    data class Chat(val conversationId: String) : MemoriesDestination
    data object Settings : MemoriesDestination
}

/**
 * Library medium filter chips.
 */
enum class LibraryFilter(val label: String) {
    ALL("All"),
    BOOKS("Books"),
    MOVIES("Movies"),
    ;

    fun matches(workType: WorkType): Boolean = when (this) {
        ALL -> true
        BOOKS -> workType == WorkType.BOOK
        MOVIES -> workType == WorkType.MOVIE
    }
}
