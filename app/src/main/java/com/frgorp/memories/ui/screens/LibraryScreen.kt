package com.frgorp.memories.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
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
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.CustomWorkRequest
import com.frgorp.memories.ui.LibraryFilter
import com.frgorp.memories.ui.MemoriesUiState
import com.frgorp.memories.ui.NoteDraftRequest
import com.frgorp.memories.ui.components.CompactTouchTarget
import com.frgorp.memories.ui.components.CustomWorkDialog
import com.frgorp.memories.ui.components.IsbnBadge
import com.frgorp.memories.ui.components.IsbnScannerSheet
import com.frgorp.memories.ui.components.LockedVoiceChip
import com.frgorp.memories.ui.components.NoteEditorDialog
import com.frgorp.memories.ui.components.PerBookLanguageBadge
import com.frgorp.memories.ui.components.TranslatorBadge
import com.frgorp.memories.ui.components.WorkCardTitlePreview
import com.frgorp.memories.ui.components.WorkTypeBadge
import com.frgorp.memories.ui.components.archivalMarginRule
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.frgorp.memories.ui.theme.archivalPressScale

/**
 * Stateless Archive screen composable displaying a single clean vertical list of the user's
 * Books and Movies with an always-visible top search bar (strictly matching author and title,
 * never conversational content), medium filter chips, ISBN scanner, Reading & Viewing Notes,
 * and "+ New Work".
 */
@Composable
fun LibraryScreenContent(
    state: MemoriesUiState,
    onSelectFilter: (LibraryFilter) -> Unit,
    onOpenConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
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
    onSearchWorkAutocomplete: (String, WorkType) -> Unit = { _, _ -> },
    onClearWorkAutocomplete: () -> Unit = {},
    onResearchCreator: (String, WorkType) -> Unit = { _, _ -> },
    onClearCreatorResearch: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var showNewWorkDialog by rememberSaveable { mutableStateOf(false) }
    var newWorkInitialType by rememberSaveable { mutableStateOf(WorkType.BOOK) }
    var prefilledDialogIsbn by rememberSaveable { mutableStateOf("") }
    var showScannerSheet by rememberSaveable { mutableStateOf(false) }
    var showNoteEditorDialog by rememberSaveable { mutableStateOf(false) }
    var editingNoteId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteNoteId by rememberSaveable { mutableStateOf<String?>(null) }

    val soloConversations = remember(state.conversations) {
        state.conversations.filterNot { it.isBookClub }
    }
    val editingNote = editingNoteId?.let { id ->
        state.savedReferences.firstOrNull { it.id == id }
    }
    val pendingDeleteConversation = pendingDeleteConversationId?.let { id ->
        soloConversations.firstOrNull { it.id == id }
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
        newWorkInitialType = WorkType.BOOK
        showNewWorkDialog = true
        onConsumeCustomWorkPrefill()
    }

    var lastInfoMessage by remember { mutableStateOf(state.infoMessage) }
    if (!state.infoMessage.isNullOrBlank()) {
        lastInfoMessage = state.infoMessage
    }

    val rawQueryLower = remember(state.libraryIsbnQuery) {
        state.libraryIsbnQuery.trim().lowercase()
    }

    val allDialogueCount = soloConversations.size
    val bookDialogueCount = remember(soloConversations) {
        soloConversations.count { it.work.workType == WorkType.BOOK }
    }
    val movieDialogueCount = remember(soloConversations) {
        soloConversations.count { it.work.workType == WorkType.MOVIE }
    }

    val filteredConversations = remember(soloConversations, state.libraryFilter, rawQueryLower) {
        soloConversations.filter { conv ->
            state.libraryFilter.matches(conv.work.workType) &&
                matchesAuthorOrTitle(conv, rawQueryLower)
        }
    }

    val filteredSaved = remember(state.savedReferences, state.libraryFilter) {
        state.savedReferences.filter { state.libraryFilter.matches(it.workType) }
    }

    val isEmptySearchResult = rawQueryLower.isNotEmpty() && filteredConversations.isEmpty()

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
        // Editorial Masthead + Always-Visible Top Author/Title Search Bar
        item(key = "header") {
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                prefilledDialogIsbn = ""
                                newWorkInitialType = if (state.libraryFilter == LibraryFilter.MOVIES) {
                                    WorkType.MOVIE
                                } else {
                                    WorkType.BOOK
                                }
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

                // Always-visible search bar at the top (matches author & title ONLY)
                OutlinedTextField(
                    value = state.libraryIsbnQuery,
                    onValueChange = onUpdateIsbnQuery,
                    placeholder = {
                        Text(
                            text = "Search by author or title…",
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
                    trailingIcon = if (state.libraryIsbnQuery.isNotBlank()) {
                        {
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
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
        }

        // Filter Chips: All / Books / Movies (reflecting the user's own archive)
        item(key = "filters") {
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
                    label = { Text(if (allDialogueCount > 0) "All ($allDialogueCount)" else "All") },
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
                    label = { Text(if (bookDialogueCount > 0) "Books ($bookDialogueCount)" else "Books") },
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
                    label = { Text(if (movieDialogueCount > 0) "Movies ($movieDialogueCount)" else "Movies") },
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

        // Single Vertical List of Books & Movies (no horizontal recents strip, no bulky disclaimer)
        if (filteredConversations.isNotEmpty()) {
            item(key = "dialogues_header") {
                val overline = when (state.libraryFilter) {
                    LibraryFilter.BOOKS -> "ORGANIZED BY ISBN"
                    LibraryFilter.MOVIES -> "SCREENING ROOM"
                    LibraryFilter.ALL -> "YOUR ARCHIVE"
                }
                val title = when (state.libraryFilter) {
                    LibraryFilter.BOOKS -> "Your Books"
                    LibraryFilter.MOVIES -> "Your Films"
                    LibraryFilter.ALL -> "Your Books & Movies"
                }
                SectionHeading(
                    overline = overline,
                    title = title,
                    trailingText = "${filteredConversations.size} active",
                    modifier = Modifier.animateItem(),
                )
            }
            items(
                items = filteredConversations,
                key = { "conv_${it.id}" },
            ) { conversation ->
                ArchiveWorkCard(
                    conversation = conversation,
                    settings = state.settings,
                    onClick = { onOpenConversation(conversation.id) },
                    onDelete = { pendingDeleteConversationId = conversation.id },
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                )
            }
        } else if (isEmptySearchResult) {
            item(key = "empty_search") {
                EmptyArchiveSearchCard(
                    query = state.libraryIsbnQuery.trim(),
                    onClearSearch = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdateIsbnQuery("")
                    },
                    onCreateNewWork = {
                        prefilledDialogIsbn = ""
                        newWorkInitialType = if (state.libraryFilter == LibraryFilter.MOVIES) {
                            WorkType.MOVIE
                        } else {
                            WorkType.BOOK
                        }
                        onClearIsbnLookupState()
                        showNewWorkDialog = true
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        } else {
            item(key = "empty_archive") {
                EmptyArchiveCard(
                    filter = state.libraryFilter,
                    onAddNewWork = { workType ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        prefilledDialogIsbn = ""
                        newWorkInitialType = workType
                        onClearIsbnLookupState()
                        showNewWorkDialog = true
                    },
                    onScanIsbn = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showScannerSheet = true
                    },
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
                onClearWorkAutocomplete()
                onClearCreatorResearch()
            },
            onCreate = { request ->
                showNewWorkDialog = false
                prefilledDialogIsbn = ""
                onClearIsbnLookupState()
                onClearWorkAutocomplete()
                onClearCreatorResearch()
                onCreateCustomConversation(request)
            },
            initialWorkType = newWorkInitialType,
            initialIsbn = prefilledDialogIsbn,
            isbnLookupState = state.isbnLookupState,
            onLookupIsbn = onLookupIsbn,
            onClearLookup = onClearIsbnLookupState,
            autocompleteSuggestions = state.workAutocompleteSuggestions,
            isSearchingAutocomplete = state.isSearchingWorkAutocomplete,
            onSearchAutocomplete = onSearchWorkAutocomplete,
            onClearAutocomplete = onClearWorkAutocomplete,
            creatorResearchState = state.creatorResearchState,
            onResearchCreator = onResearchCreator,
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
                    text = "Remove “${convToDelete.work.title.ifBlank { convToDelete.title }}” and its cached audio from your archive? This action cannot be undone.",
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
                prefilledDialogIsbn = ""
                newWorkInitialType = WorkType.BOOK
                showNewWorkDialog = true
            },
            onDismiss = { showScannerSheet = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyArchiveCard(
    filter: LibraryFilter,
    onAddNewWork: (WorkType) -> Unit,
    onScanIsbn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val icon = when (filter) {
        LibraryFilter.MOVIES -> Icons.Outlined.Movie
        LibraryFilter.BOOKS, LibraryFilter.ALL -> Icons.Outlined.AutoStories
    }
    val accent = when (filter) {
        LibraryFilter.MOVIES -> extended.movieAccent
        LibraryFilter.BOOKS -> extended.bookAccent
        LibraryFilter.ALL -> extended.voiceBrass
    }
    val title = when (filter) {
        LibraryFilter.BOOKS -> "No books in your archive yet"
        LibraryFilter.MOVIES -> "No films in your archive yet"
        LibraryFilter.ALL -> "Your archive is empty"
    }
    val body = when (filter) {
        LibraryFilter.BOOKS ->
            "Scan a book's ISBN barcode or add any edition to converse with its author and translator."
        LibraryFilter.MOVIES ->
            "Add any film to discuss scenes, framing, editing, and director's primary-source remarks."
        LibraryFilter.ALL ->
            "Scan a book's ISBN barcode or add any book or film to start a primary-source conversation with its creator."
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accent, insetVertical = 12.dp)
                .padding(start = 18.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = extended.disclaimerContainer,
                border = BorderStroke(0.75.dp, extended.disclaimerBorder),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filter == LibraryFilter.MOVIES) {
                    FilledTonalButton(
                        onClick = { onAddNewWork(WorkType.MOVIE) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = extended.movieContainer,
                            contentColor = extended.onMovieContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Film")
                    }
                } else {
                    FilledTonalButton(
                        onClick = { onAddNewWork(WorkType.BOOK) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (filter == LibraryFilter.BOOKS) "Add Book" else "New Work")
                    }
                    OutlinedButton(onClick = onScanIsbn) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scan ISBN")
                    }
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
                text = "No book or film in your archive matched author or title “$query”. Clear the search or add a new work.",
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
private fun ArchiveWorkCard(
    conversation: Conversation,
    settings: AppSettings,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = conversation.work.workType == WorkType.BOOK
    val accent = if (isBook) extended.bookAccent else extended.movieAccent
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
        lastMessage != null -> lastMessage.text
        conversation.work.activeReference?.isEmpty == false ->
            "Pinned: ${conversation.work.activeReference.excerptOrPlotline}"
        else -> "Grounded in ${conversation.creator.primarySources.firstOrNull() ?: conversation.work.title}"
    }
    val pinnedLocation = conversation.work.activeReference
        ?.takeUnless { it.isEmpty }
        ?.formattedLocation()
        .orEmpty()

    val cardSurfaceColor = MaterialTheme.colorScheme.surface
    Surface(
        modifier = modifier
            .archivalPressScale(interactionSource)
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = cardSurfaceColor,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            WorkCardTitlePreview(
                work = conversation.work,
                surfaceColor = cardSurfaceColor,
                modifier = Modifier
                    .matchParentSize()
                    .align(Alignment.CenterEnd),
            )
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
                    WorkTypeBadge(workType = conversation.work.workType)
                    LockedVoiceChip(voiceProfile = conversation.lockedVoiceProfile)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = conversation.work.title.ifBlank { conversation.title },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = conversation.creator.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (conversation.work.isTranslation || conversation.work.formattedIsbn.isNotBlank() || resolvedLanguage.isBookOverride) {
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
                Surface(
                    shape = CircleShape,
                    color = cardSurfaceColor.copy(alpha = 0.80f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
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

/**
 * Matches Archive items strictly by author/director name and work title (never conversational content).
 */
private fun matchesAuthorOrTitle(
    conversation: Conversation,
    rawQueryLower: String,
): Boolean {
    if (rawQueryLower.isEmpty()) return true
    return conversation.creator.name.lowercase().contains(rawQueryLower) ||
        conversation.work.creatorName.lowercase().contains(rawQueryLower) ||
        conversation.work.title.lowercase().contains(rawQueryLower) ||
        conversation.work.originalTitle.lowercase().contains(rawQueryLower)
}
