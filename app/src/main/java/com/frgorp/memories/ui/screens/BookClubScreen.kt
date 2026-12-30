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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.BookClubSetupRequest
import com.frgorp.memories.ui.MemoriesUiState
import com.frgorp.memories.ui.components.BookClubBadge
import com.frgorp.memories.ui.components.BookClubSetupDialog
import com.frgorp.memories.ui.components.IsbnBadge
import com.frgorp.memories.ui.components.PerBookLanguageBadge
import com.frgorp.memories.ui.components.WorkCardTitlePreview
import com.frgorp.memories.ui.components.WorkTypeBadge
import com.frgorp.memories.ui.components.archivalMarginRule
import com.frgorp.memories.ui.components.shortHistoricalFigureName
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.frgorp.memories.ui.theme.archivalPressScale

/**
 * Dedicated Historical Figures Book Club page accessible from the bottom navigation bar.
 * Lists the user's Book Club roundtables in a single vertical scrollview with author/title search
 * and a "+ New Club" builder that seats 2–3 thinkers around any book or film.
 */
@Composable
fun BookClubScreenContent(
    state: MemoriesUiState,
    onOpenConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onStartBookClub: (BookClubSetupRequest) -> Unit,
    onOpenAiDisclosure: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissInfoMessage: () -> Unit = {},
    onSearchWorkAutocomplete: (String, WorkType) -> Unit = { _, _ -> },
    onClearWorkAutocomplete: () -> Unit = {},
    onSearchFigureAutocomplete: (Int, String) -> Unit = { _, _ -> },
    onClearFigureAutocomplete: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var showBookClubDialog by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pendingDeleteClubId by rememberSaveable { mutableStateOf<String?>(null) }

    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val allClubs = remember(state.conversations) {
        state.conversations.filter { it.isBookClub }
    }
    val rawQueryLower = remember(searchQuery) { searchQuery.trim().lowercase() }
    val filteredClubs = remember(allClubs, rawQueryLower) {
        if (rawQueryLower.isEmpty()) {
            allClubs
        } else {
            allClubs.filter { club -> matchesClubAuthorTitleOrParticipant(club, rawQueryLower) }
        }
    }
    val pendingDeleteClub = pendingDeleteClubId?.let { id ->
        allClubs.firstOrNull { it.id == id }
    }

    var lastInfoMessage by remember { mutableStateOf(state.infoMessage) }
    if (!state.infoMessage.isNullOrBlank()) {
        lastInfoMessage = state.infoMessage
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
        item(key = "club_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "HISTORICAL SALON · ROUNDTABLE",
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
                        text = "Book Club",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showBookClubDialog = true
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = extended.voiceBrassContainer,
                            contentColor = extended.onVoiceBrassContainer,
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
                            text = "New Club",
                            style = MaterialTheme.typography.labelLarge,
                        )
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

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search by title, author, or figure…",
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
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    searchQuery = ""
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

        if (filteredClubs.isNotEmpty()) {
            item(key = "clubs_heading") {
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
                            text = "SEATED TABLES",
                            style = MemoriesTextStyles.archivalOverline,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Your Book Clubs",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    Text(
                        text = "${filteredClubs.size} active",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(
                items = filteredClubs,
                key = { "club_${it.id}" },
            ) { club ->
                BookClubCard(
                    conversation = club,
                    settings = state.settings,
                    onClick = { onOpenConversation(club.id) },
                    onDelete = { pendingDeleteClubId = club.id },
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                )
            }
        } else if (rawQueryLower.isNotEmpty()) {
            item(key = "club_empty_search") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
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
                            text = "No matching Book Clubs",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "No Book Club matched “${searchQuery.trim()}”. Clear the search or convene a new table.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(onClick = { searchQuery = "" }) {
                                Text("Clear search")
                            }
                            OutlinedButton(onClick = { showBookClubDialog = true }) {
                                Text("New Club")
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "club_empty") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .archivalMarginRule(color = extended.voiceBrass, insetVertical = 12.dp)
                            .padding(start = 18.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = extended.voiceBrassContainer,
                            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = extended.voiceBrass,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(22.dp),
                            )
                        }
                        Text(
                            text = "No Book Clubs yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Seat 2–3 historical figures around any book or film. Each speaks strictly from their own primary sources in a distinct locked voice.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showBookClubDialog = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = extended.voiceBrassContainer,
                                contentColor = extended.onVoiceBrassContainer,
                            ),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Convene a Book Club")
                        }
                    }
                }
            }
        }

        item(key = "club_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showBookClubDialog) {
        BookClubSetupDialog(
            existingConversations = state.conversations,
            onDismiss = {
                showBookClubDialog = false
                onClearWorkAutocomplete()
                onClearFigureAutocomplete()
            },
            onStartCustomClub = { request ->
                showBookClubDialog = false
                onClearWorkAutocomplete()
                onClearFigureAutocomplete()
                onStartBookClub(request)
            },
            autocompleteSuggestions = state.workAutocompleteSuggestions,
            isSearchingAutocomplete = state.isSearchingWorkAutocomplete,
            onSearchAutocomplete = onSearchWorkAutocomplete,
            onClearAutocomplete = onClearWorkAutocomplete,
            activeFigureSeatSearchIndex = state.activeBookClubSeatSearchIndex,
            figureAutocompleteSuggestions = state.figureAutocompleteSuggestions,
            isSearchingFigureAutocomplete = state.isSearchingFigureAutocomplete,
            onSearchFigureAutocomplete = onSearchFigureAutocomplete,
            onClearFigureAutocomplete = onClearFigureAutocomplete,
        )
    }

    if (pendingDeleteClub != null) {
        val clubToDelete = pendingDeleteClub
        AlertDialog(
            onDismissRequest = { pendingDeleteClubId = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = {
                Text(
                    text = "Delete Book Club?",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "Remove “${clubToDelete.title.ifBlank { clubToDelete.work.title }}” and its cached audio? This action cannot be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteClubId = null
                        onDeleteConversation(clubToDelete.id)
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
                TextButton(onClick = { pendingDeleteClubId = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookClubCard(
    conversation: Conversation,
    settings: AppSettings,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = conversation.work.workType == WorkType.BOOK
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
            if (lastMessage.speakerDisplayName.isNotBlank()) {
                "${shortHistoricalFigureName(lastMessage.speakerDisplayName)}: ${lastMessage.text}"
            } else {
                lastMessage.text
            }
        }
        conversation.work.activeReference?.isEmpty == false ->
            "Pinned: ${conversation.work.activeReference.excerptOrPlotline}"
        else ->
            "Seated: ${conversation.clubParticipants.joinToString(", ") { it.name }}"
    }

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
        border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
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
                    .archivalMarginRule(color = extended.voiceBrass, insetVertical = 9.dp)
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
                    BookClubBadge(participantCount = conversation.clubParticipants.size)
                    WorkTypeBadge(workType = conversation.work.workType)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = conversation.title.ifBlank { conversation.work.title },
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
                if (conversation.work.title.isNotBlank() || conversation.work.formattedIsbn.isNotBlank() || resolvedLanguage.isBookOverride) {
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
                            contentDescription = "Delete Book Club",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Matches Book Club tables strictly by work title, work author/director, or seated figure names
 * (never conversational message content).
 */
private fun matchesClubAuthorTitleOrParticipant(
    conversation: Conversation,
    rawQueryLower: String,
): Boolean {
    if (rawQueryLower.isEmpty()) return true
    return conversation.work.title.lowercase().contains(rawQueryLower) ||
        conversation.work.originalTitle.lowercase().contains(rawQueryLower) ||
        conversation.work.creatorName.lowercase().contains(rawQueryLower) ||
        conversation.title.lowercase().contains(rawQueryLower) ||
        conversation.clubParticipants.any { it.name.lowercase().contains(rawQueryLower) }
}
