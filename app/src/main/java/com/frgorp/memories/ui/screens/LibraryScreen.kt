package com.frgorp.memories.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.BookClubPreset
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.BookClubSetupRequest
import com.frgorp.memories.ui.CustomWorkRequest
import com.frgorp.memories.ui.LibraryFilter
import com.frgorp.memories.ui.MemoriesUiState
import com.frgorp.memories.ui.NoteDraftRequest
import com.frgorp.memories.ui.components.AiExtrapolationBanner
import com.frgorp.memories.ui.components.BookClubBadge
import com.frgorp.memories.ui.components.BookClubSetupDialog
import com.frgorp.memories.ui.components.CompactTouchTarget
import com.frgorp.memories.ui.components.CustomWorkDialog
import com.frgorp.memories.ui.components.IsbnBadge
import com.frgorp.memories.ui.components.IsbnScannerSheet
import com.frgorp.memories.ui.components.LockedVoiceChip
import com.frgorp.memories.ui.components.NoteEditorDialog
import com.frgorp.memories.ui.components.PerBookLanguageBadge
import com.frgorp.memories.ui.components.PrimarySourceTagRow
import com.frgorp.memories.ui.components.TranslatorBadge
import com.frgorp.memories.ui.components.WorkTypeBadge
import com.frgorp.memories.ui.components.archivalMarginRule
import com.frgorp.memories.ui.components.shortHistoricalFigureName
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.frgorp.memories.ui.theme.archivalPressScale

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
    onIsbnScanned: (String) -> Unit = {},
    onLookupIsbn: (String) -> Unit = {},
    onConsumeCustomWorkPrefill: () -> Unit = {},
    onClearIsbnLookupState: () -> Unit = {},
    onSaveOrUpdateNote: (NoteDraftRequest) -> Unit = {},
    onDismissInfoMessage: () -> Unit = {},
    onStartBookClubPreset: (BookClubPreset) -> Unit = {},
    onStartBookClub: (BookClubSetupRequest) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var showNewWorkDialog by rememberSaveable { mutableStateOf(false) }
    var showBookClubDialog by rememberSaveable { mutableStateOf(false) }
    var prefilledDialogIsbn by rememberSaveable { mutableStateOf("") }
    var showIsbnSearchBar by rememberSaveable { mutableStateOf(false) }
    var showScannerSheet by rememberSaveable { mutableStateOf(false) }
    var showNoteEditorDialog by rememberSaveable { mutableStateOf(false) }
    var editingNoteId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteNoteId by rememberSaveable { mutableStateOf<String?>(null) }

    var lastCuratedTapKey by remember { mutableStateOf<String?>(null) }
    var lastCuratedTapUptimeMs by remember { mutableLongStateOf(0L) }
    val guardedStartCuratedConversation: (CreatorPersona, WorkContext) -> Unit = { creator, work ->
        val key = "${creator.id}:${work.disambiguationKey}"
        val now = SystemClock.uptimeMillis()
        if (key != lastCuratedTapKey || now - lastCuratedTapUptimeMs >= 600L) {
            lastCuratedTapKey = key
            lastCuratedTapUptimeMs = now
            onStartCuratedConversation(creator, work)
        }
    }

    val editingNote = editingNoteId?.let { id ->
        state.savedReferences.firstOrNull { it.id == id }
    }
    val pendingDeleteConversation = pendingDeleteConversationId?.let { id ->
        state.conversations.firstOrNull { it.id == id }
    }
    val pendingDeleteNote = pendingDeleteNoteId?.let { id ->
        state.savedReferences.firstOrNull { it.id == id }
    }

    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LaunchedEffect(state.pendingCustomWorkPrefill?.requestToken) {
        val prefill = state.pendingCustomWorkPrefill ?: return@LaunchedEffect
        prefilledDialogIsbn = prefill.isbn
        showNewWorkDialog = true
        onConsumeCustomWorkPrefill()
    }

    var lastInfoMessage by remember { mutableStateOf(state.infoMessage) }
    if (!state.infoMessage.isNullOrBlank()) {
        lastInfoMessage = state.infoMessage
    }

    val normalizedIsbnQuery = remember(state.libraryIsbnQuery) {
        IsbnUtils.normalizeIsbn(state.libraryIsbnQuery)
    }
    val rawQueryLower = remember(state.libraryIsbnQuery) {
        state.libraryIsbnQuery.trim().lowercase()
    }
    val isSearchVisible = showIsbnSearchBar ||
        state.libraryFilter == LibraryFilter.BOOKS ||
        state.libraryIsbnQuery.isNotBlank()

    val filteredConversations = remember(state.conversations, state.libraryFilter, rawQueryLower, normalizedIsbnQuery) {
        state.conversations.filter { conv ->
            state.libraryFilter.matches(conv.work.workType) &&
                matchesConversationSearch(conv, rawQueryLower, normalizedIsbnQuery)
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

    val isEmptySearchResult = rawQueryLower.isNotEmpty() &&
        filteredConversations.isEmpty() &&
        if (state.libraryFilter == LibraryFilter.BOOKS) {
            isbnBookGroups.isEmpty()
        } else {
            curatedList.isEmpty()
        }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp + statusBarTop,
            bottom = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Editorial Masthead + Collapsible ISBN / Edition Search Bar (avoids extra spacing when collapsed)
        item(key = "header") {
            val searchButtonBg by animateColorAsState(
                targetValue = if (isSearchVisible) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.background
                },
                animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                label = "SearchToggleBg",
            )
            val searchButtonTint by animateColorAsState(
                targetValue = if (isSearchVisible) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                label = "SearchToggleTint",
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "ARCHIVAL STUDY · SCREENING ROOM",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Memories",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showScannerSheet = true
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = extended.voiceBrassContainer.copy(alpha = 0.72f),
                                border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.QrCodeScanner,
                                        contentDescription = "Scan book ISBN",
                                        tint = extended.onVoiceBrassContainer,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showIsbnSearchBar = !showIsbnSearchBar
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = searchButtonBg,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = "Search by ISBN, title, or translator",
                                        tint = searchButtonTint,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                prefilledDialogIsbn = ""
                                onClearIsbnLookupState()
                                showNewWorkDialog = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "New Work",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !state.infoMessage.isNullOrBlank(),
                    enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                    exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extended.statusSuccessContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = lastInfoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.onStatusSuccessContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onDismissInfoMessage,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = extended.onStatusSuccessContainer,
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("OK", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isSearchVisible,
                    enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                    exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                ) {
                    OutlinedTextField(
                        value = state.libraryIsbnQuery,
                        onValueChange = onUpdateIsbnQuery,
                        placeholder = {
                            Text(
                                text = "Search ISBN, book, translator, or director…",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (state.libraryIsbnQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onUpdateIsbnQuery("")
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showScannerSheet = true
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.QrCodeScanner,
                                        contentDescription = "Scan book ISBN",
                                        tint = extended.voiceBrass,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                }
            }
        }

        // Filter Chips: All / Books / Movies
        item(key = "filters") {
            val extended = MemoriesTheme.extendedColors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val allSelected = state.libraryFilter == LibraryFilter.ALL
                FilterChip(
                    selected = allSelected,
                    onClick = {
                        if (!allSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFilter(LibraryFilter.ALL)
                    },
                    label = { Text("All (${CuratedCatalog.allCreators.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = allSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.outline,
                        selectedBorderWidth = 0.85.dp,
                    ),
                )
                val booksSelected = state.libraryFilter == LibraryFilter.BOOKS
                FilterChip(
                    selected = booksSelected,
                    onClick = {
                        if (!booksSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFilter(LibraryFilter.BOOKS)
                    },
                    label = { Text("Books (${CuratedCatalog.authors.size})") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AutoStories,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        iconColor = extended.bookAccent,
                        selectedContainerColor = extended.bookContainer,
                        selectedLabelColor = extended.onBookContainer,
                        selectedLeadingIconColor = extended.onBookContainer,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = booksSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = extended.bookBorder,
                        selectedBorderWidth = 0.85.dp,
                    ),
                )
                val moviesSelected = state.libraryFilter == LibraryFilter.MOVIES
                FilterChip(
                    selected = moviesSelected,
                    onClick = {
                        if (!moviesSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFilter(LibraryFilter.MOVIES)
                    },
                    label = { Text("Movies (${CuratedCatalog.directors.size})") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        iconColor = extended.movieAccent,
                        selectedContainerColor = extended.movieContainer,
                        selectedLabelColor = extended.onMovieContainer,
                        selectedLeadingIconColor = extended.onMovieContainer,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = moviesSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = extended.movieBorder,
                        selectedBorderWidth = 0.85.dp,
                    ),
                )
            }
        }

        // Editorial Book Club Salon Entry Banner (zero new tabs, uncrowded at 411dp & 360dp)
        item(key = "book_club_entry") {
            BookClubSalonEntryCard(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showBookClubDialog = true
                },
            )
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
                    modifier = Modifier.animateItem(),
                )
            }
            item(key = "recent_strip") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                ) {
                    items(
                        items = filteredConversations,
                        key = { "conv_${it.id}" },
                    ) { conversation ->
                        RecentConversationCard(
                            conversation = conversation,
                            settings = state.settings,
                            onClick = { onOpenConversation(conversation.id) },
                            onDelete = { pendingDeleteConversationId = conversation.id },
                            modifier = Modifier
                                .width(296.dp)
                                .animateItem(),
                        )
                    }
                }
            }
        }

        // Empty search state when an ISBN / title / translator query matches 0 works
        if (isEmptySearchResult) {
            item(key = "empty_search") {
                EmptyArchiveSearchCard(
                    query = state.libraryIsbnQuery.trim(),
                    onClearSearch = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdateIsbnQuery("")
                    },
                    onCreateNewWork = { showNewWorkDialog = true },
                    modifier = Modifier.animateItem(),
                )
            }
        } else if (state.libraryFilter == LibraryFilter.BOOKS) {
            item(key = "isbn_books_header") {
                SectionHeading(
                    overline = "ORGANIZED BY ISBN",
                    title = "Book Editions by ISBN",
                    trailingText = "${isbnBookGroups.size} editions",
                    modifier = Modifier.animateItem(),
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
                    settings = state.settings,
                    onClick = { guardedStartCuratedConversation(entry.creator, entry.work) },
                    modifier = Modifier.animateItem(),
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
                    modifier = Modifier.animateItem(),
                )
            }

            items(
                items = curatedList,
                key = { "curated_${it.id}" },
            ) { creator ->
                CuratedCreatorCard(
                    creator = creator,
                    settings = state.settings,
                    onStartWork = { work -> guardedStartCuratedConversation(creator, work) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        // First-Class Reading & Viewing Notes section
        if (!isEmptySearchResult) {
            item(key = "saved_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .animateItem(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        Text(
                            text = "NOTES & BOOKMARKS",
                            style = MemoriesTextStyles.archivalOverline,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Reading & Viewing Notes",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    CompactTouchTarget(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            editingNoteId = null
                            showNoteEditorDialog = true
                        },
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extended.voiceBrassContainer,
                            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = extended.voiceBrass,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Add Note",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.onVoiceBrassContainer,
                                )
                            }
                        }
                    }
                }
            }

            if (filteredSaved.isEmpty()) {
                item(key = "notes_empty") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 13.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bookmark,
                                contentDescription = null,
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Save passages, film scenes, or reflections here—stored locally and optionally synced with Google Sign-In.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredSaved,
                    key = { "saved_${it.id}" },
                ) { saved ->
                    SavedReferenceCard(
                        saved = saved,
                        onEdit = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            editingNoteId = saved.id
                            showNoteEditorDialog = true
                        },
                        onDelete = { pendingDeleteNoteId = saved.id },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showNewWorkDialog) {
        CustomWorkDialog(
            settings = state.settings,
            onDismiss = {
                showNewWorkDialog = false
                prefilledDialogIsbn = ""
                onClearIsbnLookupState()
            },
            onCreate = { request ->
                showNewWorkDialog = false
                prefilledDialogIsbn = ""
                onClearIsbnLookupState()
                onCreateCustomConversation(request)
            },
            initialIsbn = prefilledDialogIsbn,
            isbnLookupState = state.isbnLookupState,
            onLookupIsbn = onLookupIsbn,
            onClearLookup = onClearIsbnLookupState,
        )
    }

    if (showNoteEditorDialog) {
        NoteEditorDialog(
            initial = editingNote,
            onDismiss = {
                showNoteEditorDialog = false
                editingNoteId = null
            },
            onSave = { draft ->
                showNoteEditorDialog = false
                editingNoteId = null
                onSaveOrUpdateNote(draft)
            },
        )
    }

    if (pendingDeleteConversation != null) {
        val convToDelete = pendingDeleteConversation
        AlertDialog(
            onDismissRequest = { pendingDeleteConversationId = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = {
                Text(
                    text = "Delete Dialogue?",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "Remove “${convToDelete.title.ifBlank { convToDelete.work.title }}” and its cached audio from your archive? This action cannot be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteConversationId = null
                        onDeleteConversation(convToDelete.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConversationId = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (pendingDeleteNote != null) {
        val noteToDelete = pendingDeleteNote
        AlertDialog(
            onDismissRequest = { pendingDeleteNoteId = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = {
                Text(
                    text = "Delete Note?",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "Remove your saved note for “${noteToDelete.reference.workTitle}”? This action cannot be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteNoteId = null
                        onDeleteSavedReference(noteToDelete.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNoteId = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showScannerSheet) {
        IsbnScannerSheet(
            onIsbnScanned = { scannedIsbn ->
                showScannerSheet = false
                onIsbnScanned(scannedIsbn)
            },
            onEnterManually = {
                showScannerSheet = false
                showIsbnSearchBar = true
            },
            onDismiss = { showScannerSheet = false },
        )
    }

    if (showBookClubDialog) {
        BookClubSetupDialog(
            onDismiss = { showBookClubDialog = false },
            onStartPreset = { preset ->
                showBookClubDialog = false
                onStartBookClubPreset(preset)
            },
            onStartCustomClub = { request ->
                showBookClubDialog = false
                onStartBookClub(request)
            },
        )
    }
}

@Composable
private fun BookClubSalonEntryCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .archivalPressScale(interactionSource)
            .clip(RoundedCornerShape(13.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(13.dp),
        color = extended.voiceBrassContainer.copy(alpha = 0.52f),
        border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = extended.voiceBrass, insetVertical = 8.dp)
                .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Groups,
                contentDescription = null,
                tint = extended.voiceBrass,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "Historical Figures Book Club",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = extended.onVoiceBrassContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Seat 2–3 thinkers · distinct locked voices",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "Book Club",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.onVoiceBrassContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyArchiveSearchCard(
    query: String,
    onClearSearch: () -> Unit,
    onCreateNewWork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = extended.disclaimerContainer,
                border = BorderStroke(0.75.dp, extended.disclaimerBorder),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SearchOff,
                    contentDescription = null,
                    tint = extended.voiceBrass,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
            Text(
                text = "No matching works in archive",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "No curated or recent book, ISBN, translator, or film matched “$query”. Clear the filter or add any custom work.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onClearSearch,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Text("Clear search")
                }
                OutlinedButton(onClick = onCreateNewWork) {
                    Text("New Work")
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(
    overline: String,
    title: String,
    trailingText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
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
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = trailingText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentConversationCard(
    conversation: Conversation,
    settings: AppSettings,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = conversation.work.workType == WorkType.BOOK
    val isBookClub = conversation.isBookClub
    val accent = when {
        isBookClub -> extended.voiceBrass
        isBook -> extended.bookAccent
        else -> extended.movieAccent
    }
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedLanguage = remember(
        conversation.work,
        conversation.creator,
        settings,
        conversation.responseLanguageOverride,
    ) {
        LanguageCatalog.resolveResponseLanguage(
            work = conversation.work,
            creator = conversation.creator,
            settings = settings,
            conversationOverride = conversation.responseLanguageOverride,
        )
    }
    val lastMessage = conversation.messages.lastOrNull()
    val preview = when {
        lastMessage != null -> {
            if (isBookClub && lastMessage.speakerDisplayName.isNotBlank()) {
                "${shortHistoricalFigureName(lastMessage.speakerDisplayName)}: ${lastMessage.text}"
            } else {
                lastMessage.text
            }
        }
        conversation.work.activeReference?.isEmpty == false ->
            "Pinned: ${conversation.work.activeReference.excerptOrPlotline}"
        isBookClub ->
            "Seated: ${conversation.clubParticipants.joinToString(", ") { it.name }}"
        else -> "Grounded in ${conversation.creator.primarySources.firstOrNull() ?: conversation.work.title}"
    }
    val pinnedLocation = conversation.work.activeReference
        ?.takeUnless { it.isEmpty }
        ?.formattedLocation()
        .orEmpty()

    Surface(
        modifier = modifier
            .archivalPressScale(interactionSource)
            .heightIn(min = 126.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, if (isBookClub) extended.voiceBrassBorder else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .archivalMarginRule(color = accent, insetVertical = 9.dp)
                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isBookClub) {
                        BookClubBadge(participantCount = conversation.clubParticipants.size)
                        WorkTypeBadge(workType = conversation.work.workType)
                    } else {
                        WorkTypeBadge(workType = conversation.work.workType)
                        LockedVoiceChip(voiceProfile = conversation.lockedVoiceProfile)
                    }
                }
                if (isBookClub) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = conversation.title.ifBlank { "Book Club" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = conversation.clubParticipants.joinToString(" · ") { shortHistoricalFigureName(it.name) },
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.voiceBrass,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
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
                }
                if (!isBookClub && (conversation.work.isTranslation || conversation.work.formattedIsbn.isNotBlank() || resolvedLanguage.isBookOverride)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (conversation.work.isTranslation) {
                            TranslatorBadge(translatorName = conversation.work.translatorName)
                        }
                        if (conversation.work.formattedIsbn.isNotBlank()) {
                            IsbnBadge(isbn = conversation.work.isbn)
                        }
                        if (resolvedLanguage.isBookOverride) {
                            PerBookLanguageBadge(resolvedLanguage = resolvedLanguage)
                        }
                    }
                } else if (isBookClub && (conversation.work.title.isNotBlank() || conversation.work.formattedIsbn.isNotBlank() || resolvedLanguage.isBookOverride)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!conversation.title.contains(conversation.work.title, ignoreCase = true)) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (isBook) extended.bookContainer.copy(alpha = 0.65f) else extended.movieContainer.copy(alpha = 0.65f),
                                border = BorderStroke(0.75.dp, if (isBook) extended.bookBorder else extended.movieBorder),
                            ) {
                                Text(
                                    text = conversation.work.title,
                                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                    color = if (isBook) extended.onBookContainer else extended.onMovieContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (conversation.work.formattedIsbn.isNotBlank()) {
                            IsbnBadge(isbn = conversation.work.isbn)
                        }
                        if (resolvedLanguage.isBookOverride) {
                            PerBookLanguageBadge(resolvedLanguage = resolvedLanguage)
                        }
                    }
                } else if (pinnedLocation.isNotEmpty() || conversation.work.yearOrEra.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (isBook) extended.bookContainer.copy(alpha = 0.55f) else extended.movieContainer.copy(alpha = 0.6f),
                        border = BorderStroke(0.75.dp, if (isBook) extended.bookBorder else extended.movieBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (pinnedLocation.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Outlined.PushPin,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                            Text(
                                text = pinnedLocation.ifEmpty { conversation.work.yearOrEra },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBook) extended.onBookContainer else extended.onMovieContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete conversation",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CuratedCreatorCard(
    creator: CreatorPersona,
    settings: AppSettings,
    onStartWork: (WorkContext) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = creator.workType == WorkType.BOOK
    val accent = if (isBook) extended.bookAccent else extended.movieAccent
    val primaryWork = creator.defaultWorks.firstOrNull() ?: return
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .archivalPressScale(interactionSource)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = { onStartWork(primaryWork) },
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accent, insetVertical = 10.dp)
                .padding(start = 15.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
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
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onStartWork(edition) },
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 9.dp, vertical = 10.dp),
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
                                        extended.translatorAccent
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
                                if (settings.perBookLanguageOverrides.containsKey(edition.disambiguationKey)) {
                                    val editionLang = remember(edition, creator, settings) {
                                        LanguageCatalog.resolveResponseLanguage(
                                            work = edition,
                                            creator = creator,
                                            settings = settings,
                                        )
                                    }
                                    PerBookLanguageBadge(resolvedLanguage = editionLang)
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(14.dp),
                                )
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
                    Spacer(modifier = Modifier.width(4.dp))
                    val secondWork = creator.defaultWorks[1]
                    CompactTouchTarget(onClick = { onStartWork(secondWork) }) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extended.movieContainer,
                        ) {
                            Text(
                                text = "+ ${secondWork.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onMovieContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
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
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val accent = if (saved.workType == WorkType.BOOK) extended.bookAccent else extended.movieAccent
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accent, insetVertical = 9.dp)
                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                    onClick = onEdit,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit note",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove note",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            val location = saved.reference.formattedLocation()
            if (location.isNotEmpty() || saved.isbn.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (location.isNotEmpty()) {
                        Text(
                            text = location,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (saved.isbn.isNotBlank()) {
                        IsbnBadge(isbn = saved.isbn)
                    }
                }
            }
            if (saved.reference.excerptOrPlotline.isNotBlank()) {
                Text(
                    text = if (saved.workType == WorkType.BOOK) {
                        "“${saved.reference.excerptOrPlotline.trim().trim('"', '“', '”')}”"
                    } else {
                        saved.reference.excerptOrPlotline.trim()
                    },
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
            if (saved.reference.readerQuestionContext.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = saved.reference.readerQuestionContext,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IsbnEditionCard(
    creator: CreatorPersona,
    work: WorkContext,
    settings: AppSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    val workResolvedLang = remember(work, creator, settings) {
        LanguageCatalog.resolveResponseLanguage(
            work = work,
            creator = creator,
            settings = settings,
        )
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .archivalPressScale(interactionSource)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = extended.bookAccent, insetVertical = 10.dp)
                .padding(start = 15.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (work.formattedIsbn.isNotBlank()) {
                        IsbnBadge(isbn = work.isbn)
                    }
                    if (work.isTranslation) {
                        TranslatorBadge(translatorName = work.translatorName)
                    }
                    if (workResolvedLang.isBookOverride) {
                        PerBookLanguageBadge(resolvedLanguage = workResolvedLang)
                    }
                }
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

private fun matchesConversationSearch(
    conversation: Conversation,
    rawQueryLower: String,
    normalizedIsbnQuery: String,
): Boolean {
    if (matchesSearch(conversation.creator, conversation.work, rawQueryLower, normalizedIsbnQuery)) {
        return true
    }
    if (conversation.title.lowercase().contains(rawQueryLower)) return true
    if (conversation.isBookClub) {
        if ("book club".contains(rawQueryLower) || "salon".contains(rawQueryLower)) return true
        if (conversation.clubParticipants.any { it.name.lowercase().contains(rawQueryLower) }) return true
    }
    return false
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
        "lu-xun",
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
