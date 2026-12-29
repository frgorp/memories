package com.frgorp.memories.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.CustomWorkRequest
import com.frgorp.memories.ui.LibraryFilter
import com.frgorp.memories.ui.MemoriesUiState
import com.frgorp.memories.ui.components.AiExtrapolationBanner
import com.frgorp.memories.ui.components.CustomWorkDialog
import com.frgorp.memories.ui.components.IsbnBadge
import com.frgorp.memories.ui.components.LockedVoiceChip
import com.frgorp.memories.ui.components.PrimarySourceTagRow
import com.frgorp.memories.ui.components.TranslatorBadge
import com.frgorp.memories.ui.components.WorkTypeBadge
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme

/**
 * Stateless Library screen composable displaying recent Book & Movie conversations,
 * medium filter chips, curated authors & directors, saved references, and "+ New Book or Movie".
 */
@Composable
fun LibraryScreenContent(
    state: MemoriesUiState,
    onSelectFilter: (LibraryFilter) -> Unit,
    onOpenConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onStartCuratedConversation: (CreatorPersona, WorkContext) -> Unit,
    onCreateCustomConversation: (CustomWorkRequest) -> Unit,
    onDeleteSavedReference: (String) -> Unit,
    onOpenAiDisclosure: () -> Unit,
    modifier: Modifier = Modifier,
    onUpdateIsbnQuery: (String) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var showNewWorkDialog by remember { mutableStateOf(false) }
    var showIsbnSearchBar by remember { mutableStateOf(false) }

    val normalizedIsbnQuery = remember(state.libraryIsbnQuery) {
        IsbnUtils.normalizeIsbn(state.libraryIsbnQuery)
    }
    val rawQueryLower = remember(state.libraryIsbnQuery) {
        state.libraryIsbnQuery.trim().lowercase()
    }

    val filteredConversations = remember(state.conversations, state.libraryFilter, rawQueryLower, normalizedIsbnQuery) {
        state.conversations.filter { conv ->
            state.libraryFilter.matches(conv.work.workType) &&
                matchesSearch(conv.creator, conv.work, rawQueryLower, normalizedIsbnQuery)
        }
    }

    val curatedList = remember(state.libraryFilter, rawQueryLower, normalizedIsbnQuery) {
        val base = when (state.libraryFilter) {
            LibraryFilter.ALL -> buildInterleavedCuratedCatalog()
            LibraryFilter.BOOKS -> CuratedCatalog.authors
            LibraryFilter.MOVIES -> CuratedCatalog.directors
        }
        if (rawQueryLower.isEmpty()) {
            base
        } else {
            base.filter { creator ->
                creator.defaultWorks.any { work ->
                    matchesSearch(creator, work, rawQueryLower, normalizedIsbnQuery)
                }
            }
        }
    }

    val isbnBookGroups = remember(state.libraryFilter, rawQueryLower, normalizedIsbnQuery) {
        if (state.libraryFilter == LibraryFilter.BOOKS || normalizedIsbnQuery.length >= 4) {
            CuratedCatalog.booksOrganizedByIsbn().filter { group ->
                rawQueryLower.isEmpty() || group.editions.any { entry ->
                    matchesSearch(entry.creator, entry.work, rawQueryLower, normalizedIsbnQuery)
                }
            }
        } else {
            emptyList()
        }
    }

    val filteredSaved = remember(state.savedReferences, state.libraryFilter) {
        state.savedReferences.filter { state.libraryFilter.matches(it.workType) }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Editorial Masthead
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ARCHIVAL STUDY · SCREENING ROOM",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = "Memories",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { showIsbnSearchBar = !showIsbnSearchBar },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search by ISBN, title, or translator",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    FilledTonalButton(
                        onClick = { showNewWorkDialog = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "New Work",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        // Optional ISBN / Edition Search Bar (always visible in Books filter or when toggled)
        if (showIsbnSearchBar || state.libraryFilter == LibraryFilter.BOOKS || state.libraryIsbnQuery.isNotBlank()) {
            item(key = "isbn_search") {
                OutlinedTextField(
                    value = state.libraryIsbnQuery,
                    onValueChange = onUpdateIsbnQuery,
                    placeholder = { Text("Search by ISBN, book, translator, or director…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = if (state.libraryIsbnQuery.isNotBlank()) {
                        {
                            IconButton(onClick = { onUpdateIsbnQuery("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Filter Chips: All / Books / Movies
        item(key = "filters") {
            val extended = MemoriesTheme.extendedColors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.libraryFilter == LibraryFilter.ALL,
                    onClick = { onSelectFilter(LibraryFilter.ALL) },
                    label = { Text("All (${CuratedCatalog.allCreators.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                FilterChip(
                    selected = state.libraryFilter == LibraryFilter.BOOKS,
                    onClick = { onSelectFilter(LibraryFilter.BOOKS) },
                    label = { Text("Books (${CuratedCatalog.authors.size})") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AutoStories,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extended.bookContainer,
                        selectedLabelColor = extended.onBookContainer,
                        selectedLeadingIconColor = extended.onBookContainer,
                    ),
                )
                FilterChip(
                    selected = state.libraryFilter == LibraryFilter.MOVIES,
                    onClick = { onSelectFilter(LibraryFilter.MOVIES) },
                    label = { Text("Movies (${CuratedCatalog.directors.size})") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extended.movieContainer,
                        selectedLabelColor = extended.onMovieContainer,
                        selectedLeadingIconColor = extended.onMovieContainer,
                    ),
                )
            }
        }

        // Subtle AI Primary-Source Extrapolation Banner
        item(key = "disclaimer") {
            AiExtrapolationBanner(
                compact = false,
                onOpenDisclosure = onOpenAiDisclosure,
            )
        }

        // Recent Conversations Section (horizontal archival desk strip)
        if (filteredConversations.isNotEmpty()) {
            item(key = "recent_header") {
                SectionHeading(
                    overline = "CONTINUE",
                    title = "Recent Dialogues",
                    trailingText = "${filteredConversations.size} active",
                )
            }
            item(key = "recent_strip") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(
                        items = filteredConversations,
                        key = { "conv_${it.id}" },
                    ) { conversation ->
                        RecentConversationCard(
                            conversation = conversation,
                            onClick = { onOpenConversation(conversation.id) },
                            onDelete = { onDeleteConversation(conversation.id) },
                            modifier = Modifier.width(268.dp),
                        )
                    }
                }
            }
        }

        // Curated Authors & Directors Showcase (or ISBN-Organized Book Editions in Books filter)
        if (state.libraryFilter == LibraryFilter.BOOKS) {
            item(key = "isbn_books_header") {
                SectionHeading(
                    overline = "ORGANIZED BY ISBN",
                    title = "Book Editions by ISBN",
                    trailingText = "${isbnBookGroups.size} editions",
                )
            }
            items(
                items = isbnBookGroups,
                key = { "isbn_${it.disambiguationKey}" },
            ) { group ->
                val entry = group.editions.first()
                IsbnEditionCard(
                    creator = entry.creator,
                    work = entry.work,
                    onClick = { onStartCuratedConversation(entry.creator, entry.work) },
                )
            }
        } else {
            item(key = "curated_header") {
                val sectionTitle = when (state.libraryFilter) {
                    LibraryFilter.ALL -> "Curated Books & Movies"
                    LibraryFilter.BOOKS -> "Book Editions by ISBN"
                    LibraryFilter.MOVIES -> "Curated Film Directors"
                }
                SectionHeading(
                    overline = "PRIMARY-SOURCE ARCHIVE · ISBN EDITIONS",
                    title = sectionTitle,
                    trailingText = "${curatedList.size} creators",
                )
            }

            items(
                items = curatedList,
                key = { "curated_${it.id}" },
            ) { creator ->
                CuratedCreatorCard(
                    creator = creator,
                    onStartWork = { work -> onStartCuratedConversation(creator, work) },
                )
            }
        }

        // Saved Passages & Scenes (if bookmarked)
        if (filteredSaved.isNotEmpty()) {
            item(key = "saved_header") {
                SectionHeading(
                    overline = "BOOKMARKS",
                    title = "Saved Passages & Scenes",
                    trailingText = "${filteredSaved.size} saved",
                )
            }
            items(
                items = filteredSaved,
                key = { "saved_${it.id}" },
            ) { saved ->
                SavedReferenceCard(
                    saved = saved,
                    onDelete = { onDeleteSavedReference(saved.id) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showNewWorkDialog) {
        CustomWorkDialog(
            settings = state.settings,
            onDismiss = { showNewWorkDialog = false },
            onCreate = { request ->
                showNewWorkDialog = false
                onCreateCustomConversation(request)
            },
        )
    }
}

@Composable
private fun SectionHeading(
    overline: String,
    title: String,
    trailingText: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column {
            Text(
                text = overline,
                style = MemoriesTextStyles.archivalOverline,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = trailingText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecentConversationCard(
    conversation: Conversation,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val accent = if (conversation.work.workType == WorkType.BOOK) {
        extended.bookAccent
    } else {
        extended.movieAccent
    }
    val lastMessage = conversation.messages.lastOrNull()
    val preview = when {
        lastMessage != null -> lastMessage.text
        conversation.work.activeReference?.isEmpty == false ->
            "Pinned: ${conversation.work.activeReference.excerptOrPlotline}"
        else -> "Grounded in ${conversation.creator.primarySources.firstOrNull() ?: conversation.work.title}"
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = accent,
                        size = Size(4.dp.toPx(), size.height),
                    )
                }
                .padding(start = 13.dp, end = 8.dp, top = 9.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WorkTypeBadge(workType = conversation.work.workType)
                LockedVoiceChip(voiceProfile = conversation.lockedVoiceProfile)
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete conversation",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = conversation.creator.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = conversation.work.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (conversation.work.isTranslation || conversation.work.formattedIsbn.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (conversation.work.isTranslation) {
                        TranslatorBadge(translatorName = conversation.work.translatorName)
                    }
                    if (conversation.work.formattedIsbn.isNotBlank()) {
                        IsbnBadge(isbn = conversation.work.isbn)
                    }
                }
            }
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CuratedCreatorCard(
    creator: CreatorPersona,
    onStartWork: (WorkContext) -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = creator.workType == WorkType.BOOK
    val accent = if (isBook) extended.bookAccent else extended.movieAccent
    val primaryWork = creator.defaultWorks.firstOrNull() ?: return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onStartWork(primaryWork) },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = accent,
                        size = Size(4.dp.toPx(), size.height),
                    )
                }
                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Top metadata bar: Medium Badge + Lifespan + Default Voice Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WorkTypeBadge(
                    workType = creator.workType,
                    showCreatorRole = true,
                )
                Text(
                    text = creator.lifespan,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                LockedVoiceChip(voiceProfile = creator.defaultVoiceProfile)
            }

            // Creator & Featured Work Title on one crisp editorial line
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = creator.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = buildString {
                        append(primaryWork.title)
                        if (primaryWork.yearOrEra.isNotBlank()) {
                            append(" (${primaryWork.yearOrEra})")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // Book ISBN Editions selector (disambiguates translations like Hays vs. Hard by ISBN)
            if (isBook && creator.defaultWorks.any { it.formattedIsbn.isNotBlank() }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    creator.defaultWorks.forEach { edition ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onStartWork(edition) },
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (edition.isTranslation) {
                                    Icon(
                                        imageVector = Icons.Outlined.Translate,
                                        contentDescription = null,
                                        tint = extended.translatorAccent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                                Text(
                                    text = buildString {
                                        if (edition.title != primaryWork.title) {
                                            append("${edition.title} · ")
                                        }
                                        if (edition.isTranslation) {
                                            append("Tr. ${edition.translatorName}")
                                        } else if (edition.editionLabel.isNotBlank()) {
                                            append(edition.editionLabel)
                                        } else {
                                            append("Original English")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (edition.isTranslation) {
                                        extended.onTranslatorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (edition.formattedIsbn.isNotBlank()) {
                                    Text(
                                        text = "ISBN ${edition.formattedIsbn}",
                                        style = MemoriesTextStyles.monoMetadata,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Primary-source tags for Movies (and books without ISBN metadata)
                PrimarySourceTagRow(
                    sources = creator.primarySources,
                    maxItems = 2,
                )
            }

            // Voice cadence footer + secondary works/enter arrow
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = creator.defaultVoiceProfile.accentLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!isBook && creator.defaultWorks.size > 1) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val secondWork = creator.defaultWorks[1]
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onStartWork(secondWork) },
                        shape = RoundedCornerShape(999.dp),
                        color = extended.movieContainer,
                    ) {
                        Text(
                            text = "+ ${secondWork.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onMovieContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "Start dialogue",
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SavedReferenceCard(
    saved: SavedReference,
    onDelete: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bookmark,
                    contentDescription = null,
                    tint = extended.voiceBrass,
                    modifier = Modifier.size(15.dp),
                )
                WorkTypeBadge(workType = saved.workType)
                Text(
                    text = "${saved.creatorName} · ${saved.reference.workTitle}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove bookmark",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            val location = saved.reference.formattedLocation()
            if (location.isNotEmpty()) {
                Text(
                    text = location,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (saved.reference.excerptOrPlotline.isNotBlank()) {
                Text(
                    text = saved.reference.excerptOrPlotline,
                    style = if (saved.workType == WorkType.BOOK) {
                        MemoriesTextStyles.passageQuote
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun IsbnEditionCard(
    creator: CreatorPersona,
    work: WorkContext,
    onClick: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = extended.bookAccent,
                        size = Size(4.dp.toPx(), size.height),
                    )
                }
                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (work.formattedIsbn.isNotBlank()) {
                    IsbnBadge(isbn = work.isbn)
                }
                if (work.isTranslation) {
                    TranslatorBadge(translatorName = work.translatorName)
                }
                Spacer(modifier = Modifier.weight(1f))
                LockedVoiceChip(voiceProfile = creator.defaultVoiceProfile)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = work.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = creator.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.bookAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            val metaLine = listOf(
                work.editionLabel,
                work.originalLanguage.takeIf { it.isNotBlank() }?.let { "Original: $it" }.orEmpty(),
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (metaLine.isNotEmpty()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (work.translatorNotes.isNotBlank()) {
                Text(
                    text = work.translatorNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun matchesSearch(
    creator: CreatorPersona,
    work: WorkContext,
    rawQueryLower: String,
    normalizedIsbnQuery: String,
): Boolean {
    if (rawQueryLower.isEmpty()) return true
    if (normalizedIsbnQuery.isNotEmpty() && work.normalizedIsbn.contains(normalizedIsbnQuery)) {
        return true
    }
    return creator.name.lowercase().contains(rawQueryLower) ||
        work.title.lowercase().contains(rawQueryLower) ||
        work.translatorName.lowercase().contains(rawQueryLower) ||
        work.editionLabel.lowercase().contains(rawQueryLower) ||
        work.originalLanguage.lowercase().contains(rawQueryLower)
}

/**
 * Interleaves flagship curated Book authors and Movie directors in the `All` view so both
 * mediums are showcased side-by-side right above the fold (Marcus Aurelius, Kurosawa, Tarkovsky…).
 */
private fun buildInterleavedCuratedCatalog(): List<CreatorPersona> {
    val result = mutableListOf<CreatorPersona>()
    val preferredFirstIds = listOf(
        "marcus-aurelius",
        "akira-kurosawa",
        "andrei-tarkovsky",
        "jane-austen",
        "alfred-hitchcock",
        "mary-shelley",
        "christopher-nolan",
        "seneca-the-younger",
        "ingmar-bergman",
        "murasaki-shikibu",
        "fyodor-dostoevsky",
    )
    val byId = CuratedCatalog.allCreators.associateBy { it.id }
    for (id in preferredFirstIds) {
        byId[id]?.let { result.add(it) }
    }
    for (creator in CuratedCatalog.allCreators) {
        if (result.none { it.id == creator.id }) {
            result.add(creator)
        }
    }
    return result
}
