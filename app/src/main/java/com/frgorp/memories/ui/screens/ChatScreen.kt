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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.components.AiExtrapolationBanner
import com.frgorp.memories.ui.components.IsbnBadge
import com.frgorp.memories.ui.components.VoiceProfileDetailDialog
import com.frgorp.memories.ui.components.WorkTypeBadge
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme

/**
 * Stateless Chat screen for conversing with a book's Author or a movie's Director.
 */
@Composable
fun ChatScreenContent(
    conversation: Conversation,
    composerText: String,
    isGeneratingReply: Boolean,
    autoSpeakReplies: Boolean,
    showPrimarySourceCitations: Boolean,
    audioState: SpeechAudioState,
    voiceInputState: VoiceInputState,
    chatError: String?,
    infoMessage: String?,
    onBack: () -> Unit,
    onComposerTextChanged: (String) -> Unit,
    onSendMessage: (String?) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onMicClick: () -> Unit,
    onDismissVoiceError: () -> Unit,
    onUpdatePinnedReference: (ContextReference?) -> Unit,
    onBookmarkReference: () -> Unit,
    onTogglePlayback: (ChatMessage) -> Unit,
    onReplayMessage: (ChatMessage) -> Unit,
    onRetryAudio: (ChatMessage) -> Unit,
    onStopAudio: () -> Unit,
    onDismissChatError: () -> Unit,
    onDismissInfoMessage: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectSpeakerPerspective: (SpeakerPerspective) -> Unit = {},
    onAskPerspectiveAboutPassage: (SpeakerPerspective) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    var showVoiceDialog by remember { mutableStateOf(false) }
    var showReferenceDialog by remember { mutableStateOf(false) }

    val extended = MemoriesTheme.extendedColors
    val isBook = conversation.work.workType == WorkType.BOOK
    val isTranslatorActive = conversation.supportsTranslatorPerspective &&
        conversation.activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR
    val accentColor = when {
        isTranslatorActive -> extended.translatorAccent
        isBook -> extended.bookAccent
        else -> extended.movieAccent
    }
    val activeReference = conversation.work.activeReference?.takeUnless { it.isEmpty }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        // Tier 1: Archival Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Library",
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = conversation.creator.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WorkTypeBadge(workType = conversation.work.workType)
                            Text(
                                text = conversation.work.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (isBook) extended.bookAccent else extended.movieAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showReferenceDialog = true },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isBook) extended.bookContainer else extended.movieContainer,
                        border = BorderStroke(
                            0.75.dp,
                            if (isBook) extended.bookBorder else extended.movieBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PushPin,
                                contentDescription = null,
                                tint = if (isBook) extended.onBookContainer else extended.onMovieContainer,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isBook) "Pin Passage" else "Pin Scene",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBook) extended.onBookContainer else extended.onMovieContainer,
                            )
                        }
                    }
                }

                // Tier 2: Side-by-Side Author / Translator Perspective Switcher (for translated books)
                // OR single Locked Voice Identity Strip (for Movies & original-language Books)
                if (conversation.supportsTranslatorPerspective) {
                    SideBySideSpeakerSwitcher(
                        conversation = conversation,
                        onSelectPerspective = onSelectSpeakerPerspective,
                        onInspectVoices = { showVoiceDialog = true },
                    )
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showVoiceDialog = true },
                        color = extended.voiceBrassContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Locked voice",
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = formatLockedVoiceStrip(conversation.lockedVoiceProfile),
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onVoiceBrassContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (conversation.work.formattedIsbn.isNotBlank()) {
                                IsbnBadge(isbn = conversation.work.isbn)
                            }
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Inspect locked voice profile",
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Info Toast Banner (e.g., Bookmark confirmation)
        if (!infoMessage.isNullOrBlank()) {
            Surface(
                color = extended.statusSuccessContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = infoMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onStatusSuccessContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismissInfoMessage,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss",
                            tint = extended.onStatusSuccessContainer,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        // Pinned Passage (Book) or Pinned Scene / Plotline (Movie) Card
        if (activeReference != null) {
            PinnedContextCard(
                reference = activeReference,
                onEdit = { showReferenceDialog = true },
                onBookmark = onBookmarkReference,
                onClear = { onUpdatePinnedReference(null) },
                translatorName = if (conversation.supportsTranslatorPerspective) {
                    conversation.work.translatorName
                } else {
                    ""
                },
                formattedIsbn = conversation.work.formattedIsbn,
                onAskTranslator = if (conversation.supportsTranslatorPerspective) {
                    { onAskPerspectiveAboutPassage(SpeakerPerspective.TRANSLATOR) }
                } else {
                    null
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        // Message Feed or Empty Primary-Source Welcome State
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (conversation.messages.isEmpty()) {
                item(key = "empty_state") {
                    ChatEmptyState(
                        conversation = conversation,
                        onSelectStarter = { prompt -> onSendMessage(prompt) },
                        onPinReference = { showReferenceDialog = true },
                    )
                }
            } else {
                items(
                    items = conversation.messages,
                    key = { it.id },
                ) { message ->
                    when (message.role) {
                        MessageRole.USER -> UserMessageBubble(message = message)
                        MessageRole.CREATOR -> CreatorMessageCard(
                            conversation = conversation,
                            message = message,
                            showCitations = showPrimarySourceCitations,
                            audioState = audioState,
                            onTogglePlayback = { onTogglePlayback(message) },
                            onReplay = { onReplayMessage(message) },
                            onRetryAudio = { onRetryAudio(message) },
                            onStopAudio = onStopAudio,
                            onAskOtherPerspective = if (conversation.supportsTranslatorPerspective) {
                                { target -> onAskPerspectiveAboutPassage(target) }
                            } else {
                                null
                            },
                        )
                        MessageRole.SYSTEM -> SystemNoteCard(message = message)
                    }
                }
            }

            if (isGeneratingReply) {
                item(key = "generating") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentColor,
                            )
                            Text(
                                text = if (isTranslatorActive) {
                                    "${conversation.work.translatorName.ifBlank { "Translator" }} is examining the translation…"
                                } else {
                                    "${conversation.creator.name} is reflecting on the primary text…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Inline Chat Error Banner
        if (!chatError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = chatError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismissChatError,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        // Voice Listening / Partial Transcript / Error Strip
        VoiceInputStatusStrip(
            voiceInputState = voiceInputState,
            onDismissError = onDismissVoiceError,
            onStopListening = onMicClick,
        )

        // Bottom Voice & Text Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onToggleAutoSpeak(!autoSpeakReplies) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (autoSpeakReplies) {
                            extended.voiceBrassContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            0.75.dp,
                            if (autoSpeakReplies) extended.voiceBrassBorder else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (autoSpeakReplies) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                                contentDescription = null,
                                tint = if (autoSpeakReplies) extended.voiceBrass else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (autoSpeakReplies) "Auto-Speak On" else "Auto-Speak Off",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (autoSpeakReplies) extended.onVoiceBrassContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "AI primary-source extrapolation",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isListening = voiceInputState is VoiceInputState.Listening ||
                        voiceInputState is VoiceInputState.PartialResult
                    FilledIconButton(
                        onClick = onMicClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isListening) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (isListening) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        ),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            contentDescription = if (isListening) "Stop voice input" else "Speak question",
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    OutlinedTextField(
                        value = composerText,
                        onValueChange = onComposerTextChanged,
                        placeholder = {
                            Text(
                                text = when {
                                    isTranslatorActive ->
                                        "Ask ${conversation.work.translatorName} about this ISBN edition…"
                                    isBook && conversation.work.originalLanguage.isNotBlank() && conversation.supportsTranslatorPerspective ->
                                        "Ask ${conversation.creator.name} (original ${conversation.work.originalLanguage})…"
                                    isBook ->
                                        "Ask ${conversation.creator.name} about a passage…"
                                    else ->
                                        "Ask ${conversation.creator.name} about a scene or plotline…"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    )

                    FilledIconButton(
                        onClick = { onSendMessage(null) },
                        enabled = composerText.isNotBlank() && !isGeneratingReply,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = accentColor,
                            contentColor = if (isBook) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondary
                            },
                        ),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "Send message",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }

    if (showVoiceDialog) {
        VoiceProfileDetailDialog(
            creatorName = conversation.creator.name,
            workTitle = conversation.work.title,
            voiceProfile = conversation.lockedVoiceProfile,
            lockedTranslatorVoiceProfile = conversation.lockedTranslatorVoiceProfile,
            translatorName = conversation.work.translatorName,
            formattedIsbn = conversation.work.formattedIsbn,
            onDismiss = { showVoiceDialog = false },
        )
    }

    if (showReferenceDialog) {
        ContextReferenceEditorDialog(
            workType = conversation.work.workType,
            workTitle = conversation.work.title,
            initial = activeReference,
            onDismiss = { showReferenceDialog = false },
            onSave = { updated ->
                showReferenceDialog = false
                onUpdatePinnedReference(updated)
            },
        )
    }
}

@Composable
private fun SideBySideSpeakerSwitcher(
    conversation: Conversation,
    onSelectPerspective: (SpeakerPerspective) -> Unit,
    onInspectVoices: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val active = conversation.activeSpeakerPerspective
    val authorVoice = conversation.lockedVoiceProfile
    val translatorVoice = conversation.lockedTranslatorVoiceProfile ?: return
    val origLang = conversation.work.originalLanguage.ifBlank { "original" }
    val isbnShort = conversation.work.formattedIsbn.ifBlank { conversation.work.editionLabel }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Left: Author (Original text & multi-translation triangulation)
            val authorSelected = active == SpeakerPerspective.CREATOR
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectPerspective(SpeakerPerspective.CREATOR) },
                shape = RoundedCornerShape(10.dp),
                color = if (authorSelected) extended.bookContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    if (authorSelected) 1.25.dp else 0.75.dp,
                    if (authorSelected) extended.bookAccent else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Author",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (authorSelected) extended.onBookContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = authorVoice.prebuiltVoiceName,
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.voiceBrass,
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = "Original $origLang",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right: Translator (Scoped strictly to this ISBN edition)
            val translatorSelected = active == SpeakerPerspective.TRANSLATOR
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectPerspective(SpeakerPerspective.TRANSLATOR) },
                shape = RoundedCornerShape(10.dp),
                color = if (translatorSelected) extended.translatorContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    if (translatorSelected) 1.25.dp else 0.75.dp,
                    if (translatorSelected) extended.translatorAccent else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Tr. ${conversation.work.translatorName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (translatorSelected) extended.onTranslatorContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = translatorVoice.prebuiltVoiceName,
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.voiceBrass,
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = if (isbnShort.isNotBlank()) "ISBN $isbnShort" else "This edition only",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onInspectVoices,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Inspect both locked voices",
                    tint = extended.voiceBrass,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun PinnedContextCard(
    reference: ContextReference,
    onEdit: () -> Unit,
    onBookmark: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    translatorName: String = "",
    formattedIsbn: String = "",
    onAskTranslator: (() -> Unit)? = null,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = reference.workType == WorkType.BOOK
    val accent = if (isBook) extended.bookAccent else extended.movieAccent
    val container = if (isBook) extended.bookContainer.copy(alpha = 0.55f) else extended.movieContainer.copy(alpha = 0.6f)
    val border = if (isBook) extended.bookBorder else extended.movieBorder
    val location = reference.formattedLocation()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(0.85.dp, border),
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
                .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = buildString {
                        append(if (isBook) "PINNED PASSAGE" else "PINNED SCENE")
                        if (location.isNotEmpty()) {
                            append(" · ")
                            append(location.uppercase())
                        }
                    },
                    style = MemoriesTextStyles.archivalOverline,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onBookmark, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkBorder,
                        contentDescription = "Bookmark",
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit pinned context",
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
                IconButton(onClick = onClear, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear pinned context",
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            if (reference.excerptOrPlotline.isNotBlank()) {
                Text(
                    text = if (isBook) {
                        "“${reference.excerptOrPlotline.trim().trim('"', '“', '”')}”"
                    } else {
                        reference.excerptOrPlotline.trim()
                    },
                    style = if (isBook) MemoriesTextStyles.passageQuote else MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onAskTranslator != null && translatorName.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (formattedIsbn.isNotBlank()) {
                        Text(
                            text = "ISBN $formattedIsbn",
                            style = MemoriesTextStyles.monoMetadata,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onAskTranslator),
                        shape = RoundedCornerShape(999.dp),
                        color = extended.translatorContainer,
                        border = BorderStroke(0.75.dp, extended.translatorBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Translate,
                                contentDescription = null,
                                tint = extended.translatorAccent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Ask $translatorName",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onTranslatorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (reference.readerQuestionContext.isNotBlank()) {
                Text(
                    text = "Focus: ${reference.readerQuestionContext}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun UserMessageBubble(message: ChatMessage) {
    val extended = MemoriesTheme.extendedColors
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 316.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = 16.dp,
                bottomEnd = 4.dp,
            ),
            color = extended.userBubbleContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val refLocation = message.contextReference?.formattedLocation().orEmpty()
                if (refLocation.isNotEmpty()) {
                    Text(
                        text = "Re: $refLocation",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.onUserBubbleContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatorMessageCard(
    conversation: Conversation,
    message: ChatMessage,
    showCitations: Boolean,
    audioState: SpeechAudioState,
    onTogglePlayback: () -> Unit,
    onReplay: () -> Unit,
    onRetryAudio: () -> Unit,
    onStopAudio: () -> Unit,
    onAskOtherPerspective: ((SpeakerPerspective) -> Unit)? = null,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = conversation.work.workType == WorkType.BOOK
    val isTranslatorTurn = message.speakerPerspective == SpeakerPerspective.TRANSLATOR &&
        conversation.supportsTranslatorPerspective
    val accent = when {
        isTranslatorTurn -> extended.translatorAccent
        isBook -> extended.bookAccent
        else -> extended.movieAccent
    }
    val speakerVoiceProfile = conversation.voiceProfileFor(message.speakerPerspective)
    val speakerHeader = if (isTranslatorTurn) {
        val name = message.speakerDisplayName.ifBlank { conversation.work.translatorName.ifBlank { "Translator" } }
        "$name · Translator"
    } else {
        "${conversation.creator.name} · ${conversation.creator.roleLabel}"
    }
    val scopeBadge = when {
        isTranslatorTurn -> conversation.work.formattedIsbn
            .takeIf { it.isNotBlank() }
            ?.let { "ISBN $it" }
            ?: "This translation"
        isBook && conversation.supportsTranslatorPerspective && conversation.work.originalLanguage.isNotBlank() ->
            "Original ${conversation.work.originalLanguage}"
        else -> conversation.work.title
    }
    var expandedCitationIndex by remember(message.id) { mutableStateOf<Int?>(null) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp,
        ),
        color = extended.creatorBubbleContainer,
        border = BorderStroke(0.75.dp, if (isTranslatorTurn) extended.translatorBorder else extended.creatorBubbleBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = accent,
                        size = Size(3.5.dp.toPx(), size.height),
                    )
                }
                .padding(start = 15.dp, end = 13.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Creator or Translator attribution header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (isTranslatorTurn) {
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = speakerHeader,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = scopeBadge,
                    style = if (isTranslatorTurn) {
                        MemoriesTextStyles.monoMetadata
                    } else {
                        MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic)
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Editorial Serif speaker response prose
            Text(
                text = message.text,
                style = MemoriesTextStyles.creatorDialogue,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Inline Gemini TTS Audio Player Bar (bound strictly to this speaker's locked VoiceProfile)
            InlineTtsAudioBar(
                message = message,
                voiceProfile = speakerVoiceProfile,
                audioState = audioState,
                onTogglePlayback = onTogglePlayback,
                onReplay = onReplay,
                onRetry = onRetryAudio,
                onStop = onStopAudio,
            )

            // Expandable Primary Sources Citations
            if (showCitations && message.citations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "PRIMARY SOURCES",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        message.citations.forEachIndexed { idx, citation ->
                            val isExpanded = expandedCitationIndex == idx
                            CitationPill(
                                citation = citation,
                                expanded = isExpanded,
                                accent = accent,
                                onClick = {
                                    expandedCitationIndex = if (isExpanded) null else idx
                                },
                            )
                        }
                    }
                    expandedCitationIndex?.let { index ->
                        val selected = message.citations.getOrNull(index)
                        if (selected != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = "${selected.sourceType.displayLabel} · ${selected.workTitle}${if (selected.location.isNotBlank()) " (${selected.location})" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                    )
                                    if (selected.note.isNotBlank()) {
                                        Text(
                                            text = selected.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Extrapolation Note Callout
            if (!message.reasoningNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extended.disclaimerContainer,
                    border = BorderStroke(0.75.dp, extended.disclaimerBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = extended.voiceBrass,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(14.dp),
                        )
                        Text(
                            text = "Extrapolation note: ${message.reasoningNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.onDisclaimerContainer,
                        )
                    }
                }
            }

            // Quick side-by-side comparison affordance when no pinned passage card is showing it
            if (onAskOtherPerspective != null && conversation.work.activeReference?.isEmpty != false) {
                val otherPerspective = if (isTranslatorTurn) {
                    SpeakerPerspective.CREATOR
                } else {
                    SpeakerPerspective.TRANSLATOR
                }
                val otherLabel = if (otherPerspective == SpeakerPerspective.TRANSLATOR) {
                    "Ask ${conversation.work.translatorName} (this ISBN)"
                } else {
                    "Ask ${conversation.creator.name} (original ${conversation.work.originalLanguage.ifBlank { "text" }})"
                }
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onAskOtherPerspective(otherPerspective) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (otherPerspective == SpeakerPerspective.TRANSLATOR) {
                        extended.translatorContainer
                    } else {
                        extended.bookContainer
                    },
                    border = BorderStroke(
                        0.75.dp,
                        if (otherPerspective == SpeakerPerspective.TRANSLATOR) {
                            extended.translatorBorder
                        } else {
                            extended.bookBorder
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = null,
                            tint = if (otherPerspective == SpeakerPerspective.TRANSLATOR) {
                                extended.translatorAccent
                            } else {
                                extended.bookAccent
                            },
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = otherLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (otherPerspective == SpeakerPerspective.TRANSLATOR) {
                                extended.onTranslatorContainer
                            } else {
                                extended.onBookContainer
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CitationPill(
    citation: SourceCitation,
    expanded: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val label = buildString {
        append(citation.workTitle)
        if (citation.location.isNotBlank()) {
            append(" · ")
            append(citation.location)
        }
    }
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (expanded) {
            accent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            0.75.dp,
            if (expanded) accent else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (citation.note.isNotBlank()) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun InlineTtsAudioBar(
    message: ChatMessage,
    voiceProfile: VoiceProfile,
    audioState: SpeechAudioState,
    onTogglePlayback: () -> Unit,
    onReplay: () -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val isThisSynthesizing = audioState is SpeechAudioState.Synthesizing && audioState.messageId == message.id
    val isThisPlaying = audioState is SpeechAudioState.Playing && audioState.messageId == message.id
    val isThisPaused = audioState is SpeechAudioState.Paused && audioState.messageId == message.id
    val thisError = (audioState as? SpeechAudioState.Error)?.takeIf { it.messageId == message.id }
    val isActive = isThisSynthesizing || isThisPlaying || isThisPaused

    val progressFraction = when {
        isThisPlaying -> (audioState as SpeechAudioState.Playing).progressFraction.coerceIn(0f, 1f)
        isThisPaused -> (audioState as SpeechAudioState.Paused).progressFraction.coerceIn(0f, 1f)
        else -> 0f
    }

    val durationLabel = when {
        isThisPlaying -> formatDuration((audioState as SpeechAudioState.Playing).durationMs, progressFraction)
        isThisPaused -> formatDuration((audioState as SpeechAudioState.Paused).durationMs, progressFraction)
        else -> null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(11.dp),
        color = when {
            thisError != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
            isActive -> extended.voiceBrassContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            0.75.dp,
            when {
                thisError != null -> MaterialTheme.colorScheme.error
                isActive -> extended.voiceBrassBorder
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Surface(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = if (thisError != null) onRetry else onTogglePlayback),
                shape = CircleShape,
                color = if (thisError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    extended.voiceBrass
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when {
                        isThisSynthesizing -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onTertiary,
                        )
                        isThisPlaying -> Icon(
                            imageVector = Icons.Outlined.Pause,
                            contentDescription = "Pause audio",
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        thisError != null -> Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Retry audio synthesis",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(17.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Listen",
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = if (thisError != null) MaterialTheme.colorScheme.error else extended.voiceBrass,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = when {
                                thisError != null -> thisError.message
                                isThisSynthesizing -> "Synthesizing ${voiceProfile.prebuiltVoiceName}…"
                                isThisPlaying -> "Speaking · ${voiceProfile.prebuiltVoiceName} (locked)"
                                isThisPaused -> "Paused · ${voiceProfile.prebuiltVoiceName} (locked)"
                                else -> "Listen · ${voiceProfile.prebuiltVoiceName} · Gemini TTS"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (thisError != null) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                extended.onVoiceBrassContainer
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (durationLabel != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = durationLabel,
                            style = MemoriesTextStyles.monoMetadata,
                            color = extended.onVoiceBrassContainer,
                        )
                    }
                }

                if (isThisPlaying || isThisPaused) {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = extended.voiceBrass,
                        trackColor = extended.voiceBrass.copy(alpha = 0.22f),
                        strokeCap = StrokeCap.Round,
                    )
                }
            }

            if (isThisPlaying || isThisPaused) {
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "Stop playback",
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(17.dp),
                    )
                }
            } else if (!message.localAudioPath.isNullOrBlank() && thisError == null && !isThisSynthesizing) {
                IconButton(
                    onClick = onReplay,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = "Replay audio",
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceInputStatusStrip(
    voiceInputState: VoiceInputState,
    onDismissError: () -> Unit,
    onStopListening: () -> Unit,
) {
    when (voiceInputState) {
        is VoiceInputState.Listening,
        is VoiceInputState.PartialResult,
        -> {
            val partial = (voiceInputState as? VoiceInputState.PartialResult)?.text.orEmpty()
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = partial.ifBlank { "Listening… speak your question" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onStopListening,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("Done")
                    }
                }
            }
        }
        is VoiceInputState.Error -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MicOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = voiceInputState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss",
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        VoiceInputState.Idle,
        is VoiceInputState.FinalResult,
        -> Unit
    }
}

@Composable
private fun ChatEmptyState(
    conversation: Conversation,
    onSelectStarter: (String) -> Unit,
    onPinReference: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val isBook = conversation.work.workType == WorkType.BOOK
    val accent = if (isBook) extended.bookAccent else extended.movieAccent
    val starters = remember(conversation.creator.id, conversation.work.id, isBook) {
        buildStarterPrompts(conversation)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WorkTypeBadge(workType = conversation.work.workType, showCreatorRole = true)
                    Text(
                        text = conversation.creator.lifespan,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${conversation.creator.name} on ${conversation.work.title}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = conversation.creator.shortBio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (conversation.work.mediumSpecificNotes.isNotBlank()) {
                    Text(
                        text = conversation.work.mediumSpecificNotes,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
                TextButton(
                    onClick = onPinReference,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isBook) {
                            "Pin a chapter, page, or quote before asking"
                        } else {
                            "Pin a scene, timestamp, or confusing plotline"
                        },
                    )
                }
            }
        }

        AiExtrapolationBanner(compact = true)

        Text(
            text = if (isBook) "SUGGESTED PASSAGE QUESTIONS" else "SUGGESTED SCENE & CRAFT QUESTIONS",
            style = MemoriesTextStyles.archivalOverline,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )

        starters.forEach { prompt ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectStarter(prompt) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                )
            }
        }
    }
}

@Composable
private fun SystemNoteCard(message: ChatMessage) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            text = message.text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ContextReferenceEditorDialog(
    workType: WorkType,
    workTitle: String,
    initial: ContextReference?,
    onDismiss: () -> Unit,
    onSave: (ContextReference?) -> Unit,
) {
    var sectionOrScene by remember(initial) { mutableStateOf(initial?.sectionOrScene.orEmpty()) }
    var pageOrTimestamp by remember(initial) { mutableStateOf(initial?.pageOrTimestamp.orEmpty()) }
    var excerptOrPlotline by remember(initial) { mutableStateOf(initial?.excerptOrPlotline.orEmpty()) }
    var readerFocus by remember(initial) { mutableStateOf(initial?.readerQuestionContext.orEmpty()) }

    val isBook = workType == WorkType.BOOK
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBook) "Pin Book Passage" else "Pin Film Scene or Plotline",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Pin the exact ${workType.referenceUnitLabel.lowercase()} from $workTitle so each reply stays anchored to it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = sectionOrScene,
                    onValueChange = { sectionOrScene = it },
                    label = { Text(if (isBook) "Book / Chapter / Section" else "Scene / Act") },
                    placeholder = { Text(workType.sectionPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pageOrTimestamp,
                    onValueChange = { pageOrTimestamp = it },
                    label = { Text(if (isBook) "Page / Line" else "Timestamp") },
                    placeholder = { Text(workType.positionPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = excerptOrPlotline,
                    onValueChange = { excerptOrPlotline = it },
                    label = { Text(if (isBook) "Passage Quote" else "Scene / Plotline Description") },
                    placeholder = { Text(workType.excerptPlaceholder) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = readerFocus,
                    onValueChange = { readerFocus = it },
                    label = { Text("What puzzles or intrigues you? (optional)") },
                    placeholder = {
                        Text(
                            if (isBook) {
                                "e.g. Why use this metaphor here?"
                            } else {
                                "e.g. Why do the two accounts contradict each other?"
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = ContextReference(
                        workType = workType,
                        workTitle = workTitle,
                        sectionOrScene = sectionOrScene.trim(),
                        pageOrTimestamp = pageOrTimestamp.trim(),
                        excerptOrPlotline = excerptOrPlotline.trim(),
                        readerQuestionContext = readerFocus.trim(),
                    ).takeUnless { it.isEmpty }
                    onSave(updated)
                },
            ) {
                Text("Pin ${workType.referenceUnitLabel}")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initial != null) {
                    TextButton(onClick = { onSave(null) }) {
                        Text("Clear")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
    )
}

private fun formatLockedVoiceStrip(profile: VoiceProfile): String {
    val activeVoice = if (profile.designedVoiceId != null && !profile.isDesignedVoiceExpired()) {
        "${profile.prebuiltVoiceName} (3.8 Design)"
    } else {
        profile.prebuiltVoiceName
    }
    return "Locked Voice · $activeVoice · ${profile.accentLabel}"
}

private fun formatDuration(durationMs: Long, progressFraction: Float): String {
    if (durationMs <= 0L) return ""
    val elapsedSec = ((durationMs * progressFraction) / 1000f).toInt().coerceAtLeast(0)
    val totalSec = (durationMs / 1000L).toInt().coerceAtLeast(1)
    return "%d:%02d / %d:%02d".format(elapsedSec / 60, elapsedSec % 60, totalSec / 60, totalSec % 60)
}

private fun buildStarterPrompts(conversation: Conversation): List<String> = when (conversation.creator.id) {
    "marcus-aurelius" -> listOf(
        "In Book IV, what do you mean when you advise retreating into the 'little territory of oneself'?",
        "Why do you return so often to impermanence while writing on the Danubian frontier?",
        "How does duty to the human cosmopolis fit with detachment from others' praise?",
    )
    "akira-kurosawa" -> listOf(
        "In Rashomon, why do none of the four witnesses' accounts line up cleanly—is there a hidden true version?",
        "How did you use sunlight through the cedar grove and torrential rain at the gate to shape the mood?",
        "Why does the woodcutter's confession near the end matter more than solving the crime?",
    )
    "andrei-tarkovsky" -> listOf(
        "In Stalker, why do the Writer and Professor hesitate at the threshold of the Room?",
        "How does the shift from sepia to color shape time and perception in the Zone?",
        "Why do you warn viewers against decoding the Zone like a symbolic puzzle?",
    )
    else -> if (conversation.work.workType == WorkType.BOOK) {
        listOf(
            "What tension sits at the heart of ${conversation.work.title}?",
            "Could you walk me through the phrasing and intention of the passage I am reading?",
            "How do your letters or notebooks shed light on this chapter?",
        )
    } else {
        listOf(
            "Can you clarify the editing and perspective in the scene that puzzled me in ${conversation.work.title}?",
            "How did camera framing and pacing shape the emotional meaning of this sequence?",
            "Where did you intentionally leave ambiguity for the viewer rather than a literal explanation?",
        )
    }
}
