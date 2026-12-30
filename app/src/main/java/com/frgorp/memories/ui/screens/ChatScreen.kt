package com.frgorp.memories.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.VoiceInputState
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.AudioQueueUiState
import com.frgorp.memories.ui.components.AiExtrapolationBanner
import com.frgorp.memories.ui.components.AnimatedVoiceWaveform
import com.frgorp.memories.ui.components.BookClubBadge
import com.frgorp.memories.ui.components.BookLanguageDialog
import com.frgorp.memories.ui.components.CompactTouchTarget
import com.frgorp.memories.ui.components.IsbnBadge
import com.frgorp.memories.ui.components.ResponseLanguagePill
import com.frgorp.memories.ui.components.VoiceProfileDetailDialog
import com.frgorp.memories.ui.components.WorkTypeBadge
import com.frgorp.memories.ui.components.archivalMarginRule
import com.frgorp.memories.ui.components.bookClubSeatColors
import com.frgorp.memories.ui.components.shortHistoricalFigureName
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.frgorp.memories.ui.theme.archivalPressScale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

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
    onMicClick: () -> Unit = {},
    onMicPressStart: () -> Unit = onMicClick,
    onMicPressEnd: () -> Unit = onMicClick,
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
    isDesigningVoice: Boolean = false,
    settings: AppSettings = AppSettings(),
    onSelectSpeakerPerspective: (SpeakerPerspective) -> Unit = {},
    onSelectEditionSpeaker: (SpeakerPerspective, String?) -> Unit = { p, _ -> onSelectSpeakerPerspective(p) },
    onAskPerspectiveAboutPassage: (SpeakerPerspective) -> Unit = {},
    onSelectBookLanguageOverride: (ResponseLanguageMode?) -> Unit = {},
    audioQueueState: AudioQueueUiState = AudioQueueUiState(),
    pendingClubTargetIds: List<String> = emptyList(),
    onSelectClubSpeaker: (String?) -> Unit = {},
    onInviteClubParticipant: (String) -> Unit = {},
    onPlayBookClubTable: () -> Unit = {},
    onSkipNextQueuedAudio: () -> Unit = {},
    chatErrorRequiresSettings: Boolean = false,
    hasEffectiveGeminiApiKey: Boolean = true,
    onCancelGeneratingReply: () -> Unit = {},
    onRetryLastTurn: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (conversation.messages.size - 1).coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = 0,
    ),
) {
    var showVoiceDialog by rememberSaveable { mutableStateOf(false) }
    var showReferenceDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    val isVoiceListeningNow = voiceInputState is VoiceInputState.Listening ||
        voiceInputState is VoiceInputState.PartialResult
    var isTextInputMode by rememberSaveable(conversation.id) {
        mutableStateOf(composerText.isNotBlank() && !isVoiceListeningNow)
    }
    var shouldRequestTextFocus by remember { mutableStateOf(false) }
    val textInputFocusRequester = remember { FocusRequester() }

    LaunchedEffect(composerText, isVoiceListeningNow) {
        if (isVoiceListeningNow) {
            isTextInputMode = false
        } else if (composerText.isNotBlank() && !isTextInputMode) {
            isTextInputMode = true
        }
    }
    LaunchedEffect(isTextInputMode, shouldRequestTextFocus) {
        if (isTextInputMode && shouldRequestTextFocus) {
            shouldRequestTextFocus = false
            runCatching { textInputFocusRequester.requestFocus() }
        }
    }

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
    val effectiveLanguageOverride = conversation.responseLanguageOverride
        ?: settings.perBookLanguageOverrides[conversation.work.disambiguationKey]

    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val isBook = conversation.work.workType == WorkType.BOOK
    val isBookClub = conversation.isBookClub
    val isTranslatorActive = conversation.supportsTranslatorPerspective &&
        conversation.activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR
    val isForewordActive = conversation.supportsForewordPerspective &&
        conversation.activeSpeakerPerspective == SpeakerPerspective.FOREWORD
    val activeCoAuthorName = conversation.effectiveActiveCoAuthorName
    val activeClubSpeakerIndex = if (isBookClub && conversation.activeClubSpeakerId != null) {
        conversation.clubParticipants.indexOfFirst { it.id == conversation.activeClubSpeakerId }
    } else {
        -1
    }
    val activeClubSpeaker = if (activeClubSpeakerIndex >= 0) {
        conversation.clubParticipants[activeClubSpeakerIndex]
    } else {
        null
    }
    val targetAccentColor = when {
        isBookClub && activeClubSpeakerIndex >= 0 -> bookClubSeatColors(activeClubSpeakerIndex).accent
        isBookClub -> extended.voiceBrass
        isTranslatorActive -> extended.translatorAccent
        isForewordActive -> extended.movieAccent
        isBook -> extended.bookAccent
        else -> extended.movieAccent
    }
    val isQueueActiveForThisChat = audioQueueState.isQueueActive &&
        audioQueueState.activeConversationId == conversation.id
    val hasClubReplies = isBookClub && conversation.messages.any { it.role == MessageRole.CREATOR }
    val clubWaitingSummary = remember(
        conversation.clubParticipants,
        conversation.activeClubSpeakerId,
        pendingClubTargetIds,
    ) {
        formatClubWaitingSpeakers(conversation, pendingClubTargetIds)
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "ChatActiveAccent",
    )
    val activeReference = conversation.work.activeReference?.takeUnless { it.isEmpty }
    var lastPinnedReference by remember(conversation.id) { mutableStateOf(activeReference) }
    if (activeReference != null) {
        lastPinnedReference = activeReference
    }

    var lastInfoMessage by remember(conversation.id) { mutableStateOf(infoMessage) }
    if (!infoMessage.isNullOrBlank()) {
        lastInfoMessage = infoMessage
    }

    var lastChatError by remember(conversation.id) { mutableStateOf(chatError) }
    var lastChatErrorRequiresSettings by remember(conversation.id) { mutableStateOf(chatErrorRequiresSettings) }
    if (!chatError.isNullOrBlank()) {
        lastChatError = chatError
        lastChatErrorRequiresSettings = chatErrorRequiresSettings
    }
    val canRetryFailedTurn = !isGeneratingReply &&
        conversation.messages.lastOrNull()?.role == MessageRole.USER

    // Top-align to the last message card when switching conversations or receiving new turns
    var previousConversationId by remember { mutableStateOf(conversation.id) }
    var previousMessageCount by remember(conversation.id) { mutableIntStateOf(conversation.messages.size) }
    var previousGenerating by remember(conversation.id) { mutableStateOf(isGeneratingReply) }
    LaunchedEffect(conversation.id, conversation.messages.size, isGeneratingReply) {
        val switchedConversation = conversation.id != previousConversationId
        val addedMessage = conversation.messages.size > previousMessageCount
        val startedGenerating = isGeneratingReply && !previousGenerating
        previousConversationId = conversation.id
        previousMessageCount = conversation.messages.size
        previousGenerating = isGeneratingReply
        when {
            switchedConversation && conversation.messages.isNotEmpty() -> {
                listState.scrollToItem(conversation.messages.lastIndex, scrollOffset = 0)
            }
            startedGenerating -> {
                val targetIndex = conversation.messages.size.coerceAtLeast(0)
                if (reducedMotion) {
                    listState.scrollToItem(targetIndex, scrollOffset = 0)
                } else {
                    listState.animateScrollToItem(targetIndex, scrollOffset = 0)
                }
            }
            addedMessage -> {
                val targetIndex = conversation.messages.lastIndex.coerceAtLeast(0)
                if (reducedMotion) {
                    listState.scrollToItem(targetIndex, scrollOffset = 0)
                } else {
                    listState.animateScrollToItem(targetIndex, scrollOffset = 0)
                }
            }
        }
    }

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
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = if (isBookClub) "Back to Book Club" else "Back to Archive",
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val topTitleText = if (isBookClub) {
                            conversation.title.ifBlank { conversation.work.title.ifBlank { "Book Club" } }
                        } else {
                            conversation.work.title.ifBlank { conversation.title }
                        }
                        Text(
                            text = topTitleText,
                            style = when {
                                topTitleText.length > 24 ->
                                    MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp, lineHeight = 19.sp)
                                topTitleText.length > 18 ->
                                    MaterialTheme.typography.titleMedium
                                else -> MaterialTheme.typography.titleLarge
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isBookClub) {
                                BookClubBadge(
                                    participantCount = conversation.clubParticipants.size,
                                    compact = true,
                                )
                            } else {
                                WorkTypeBadge(workType = conversation.work.workType)
                            }
                            val subtitleText = if (isBookClub) {
                                if (!topTitleText.equals(conversation.work.title, ignoreCase = true) && conversation.work.title.isNotBlank()) {
                                    conversation.work.title
                                } else {
                                    conversation.work.creatorName.ifBlank { "${conversation.work.workType.displayName} Roundtable" }
                                }
                            } else {
                                conversation.creator.name
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = if (isBookClub && subtitleText == conversation.work.title) FontStyle.Italic else FontStyle.Normal,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (isBook) extended.bookAccent else extended.movieAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    CompactTouchTarget(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showReferenceDialog = true
                        },
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Surface(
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
                }

                // Tier 2: Book Club Table Roster Strip OR single Locked Voice & Language Strip
                // (Book edition contributor/co-author/translator/foreword selection sits at the bottom
                // right above the composer so users can target a different speaker on every turn.)
                if (isBookClub) {
                    BookClubTableRosterStrip(
                        conversation = conversation,
                        resolvedLanguage = resolvedLanguage,
                        hasClubReplies = hasClubReplies,
                        isQueueActive = isQueueActiveForThisChat,
                        onSelectClubSpeaker = { speakerId ->
                            if (speakerId != conversation.activeClubSpeakerId) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectClubSpeaker(speakerId)
                        },
                        onPlayTable = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isQueueActiveForThisChat) {
                                onStopAudio()
                            } else {
                                onPlayBookClubTable()
                            }
                        },
                        onInspectVoices = { showVoiceDialog = true },
                        onOpenLanguageDialog = { showLanguageDialog = true },
                    )
                } else {
                    val activeLockedVoice = conversation.voiceProfileFor(
                        perspective = conversation.activeSpeakerPerspective,
                        coAuthorName = conversation.effectiveActiveCoAuthorName,
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showVoiceDialog = true },
                        color = extended.voiceBrassContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 2.dp, top = 0.dp, bottom = 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Locked voice",
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = formatLockedVoicePrimary(activeLockedVoice),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = extended.onVoiceBrassContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (activeLockedVoice.accentLabel.isNotBlank()) {
                                Text(
                                    text = "· ${activeLockedVoice.accentLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                                    color = extended.onVoiceBrassContainer.copy(alpha = 0.76f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            if (conversation.work.formattedIsbn.isNotBlank() && !conversation.supportsEditionSpeakerSelector) {
                                IsbnBadge(isbn = conversation.work.isbn)
                            }
                            ResponseLanguagePill(
                                resolvedLanguage = resolvedLanguage,
                                workType = conversation.work.workType,
                                onClick = { showLanguageDialog = true },
                            )
                            IconButton(
                                onClick = { showVoiceDialog = true },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = when {
                                        conversation.supportsForewordPerspective || conversation.supportsCoAuthorSelector ->
                                            "Inspect all locked voices"
                                        conversation.supportsTranslatorPerspective ->
                                            "Inspect both locked voices"
                                        else ->
                                            "Inspect locked voice profile"
                                    },
                                    tint = extended.voiceBrass,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Info Toast Banner (e.g., Bookmark confirmation)
        AnimatedVisibility(
            visible = !infoMessage.isNullOrBlank(),
            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
        ) {
            Surface(
                color = extended.statusSuccessContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 0.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = lastInfoMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onStatusSuccessContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismissInfoMessage,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss",
                            tint = extended.onStatusSuccessContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Pinned Passage (Book) or Pinned Scene / Plotline (Movie) Card
        AnimatedVisibility(
            visible = activeReference != null,
            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
        ) {
            lastPinnedReference?.let { pinned ->
                PinnedContextCard(
                    reference = pinned,
                    onEdit = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showReferenceDialog = true
                    },
                    onBookmark = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBookmarkReference()
                    },
                    onClear = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdatePinnedReference(null)
                    },
                    creatorName = conversation.creator.name,
                    translatorName = if (conversation.supportsTranslatorPerspective) {
                        conversation.work.translatorName
                    } else {
                        ""
                    },
                    activePerspective = conversation.activeSpeakerPerspective,
                    formattedIsbn = conversation.work.formattedIsbn,
                    onAskPerspective = if (conversation.supportsTranslatorPerspective) {
                        { target ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAskPerspectiveAboutPassage(target)
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // Message Feed or Empty Primary-Source Welcome State
        val lastMessageId = conversation.messages.lastOrNull()?.id
        var lastMessageHeightPx by remember(conversation.id, lastMessageId) { mutableIntStateOf(0) }
        val density = LocalDensity.current
        val inviteCandidates = remember(conversation, isBookClub, hasClubReplies, isGeneratingReply) {
            if (isBookClub && hasClubReplies && !isGeneratingReply) {
                computeClubInviteCandidates(conversation)
            } else {
                emptyList()
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val feedViewportHeight = maxHeight
            val lastMessageHeightDp = with(density) { lastMessageHeightPx.toDp() }
            val extraBelowLastMessage = if (inviteCandidates.isNotEmpty()) 68.dp else 0.dp
            val trailingTopAlignSpacerHeight = if (conversation.messages.size > 1 && !isGeneratingReply) {
                (feedViewportHeight - lastMessageHeightDp - extraBelowLastMessage - 22.dp).coerceAtLeast(0.dp)
            } else {
                0.dp
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (conversation.messages.isEmpty()) {
                    item(key = "empty_state") {
                        ChatEmptyState(
                            conversation = conversation,
                            hasEffectiveGeminiApiKey = hasEffectiveGeminiApiKey,
                            onOpenSettings = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSettings()
                            },
                            onSelectStarter = { prompt ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSendMessage(prompt)
                            },
                            onPinReference = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showReferenceDialog = true
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                } else {
                    val lastMessageIndex = conversation.messages.lastIndex
                    itemsIndexed(
                        items = conversation.messages,
                        key = { _, message -> message.id },
                    ) { index, message ->
                        val itemModifier = if (index == lastMessageIndex) {
                            Modifier
                                .animateItem()
                                .onSizeChanged { size ->
                                    if (lastMessageHeightPx != size.height) {
                                        lastMessageHeightPx = size.height
                                    }
                                }
                        } else {
                            Modifier.animateItem()
                        }
                        when (message.role) {
                            MessageRole.USER -> UserMessageBubble(
                                message = message,
                                modifier = itemModifier,
                            )
                            MessageRole.CREATOR -> CreatorMessageCard(
                                conversation = conversation,
                                message = message,
                                showCitations = showPrimarySourceCitations,
                                audioState = audioState,
                                isDesigningVoice = isDesigningVoice,
                                onTogglePlayback = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePlayback(message)
                                },
                                onReplay = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onReplayMessage(message)
                                },
                                onRetryAudio = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRetryAudio(message)
                                },
                                onStopAudio = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onStopAudio()
                                },
                                modifier = itemModifier,
                                onAskOtherPerspective = if (conversation.supportsTranslatorPerspective) {
                                    { target ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onAskPerspectiveAboutPassage(target)
                                    }
                                } else {
                                    null
                                },
                            )
                            MessageRole.SYSTEM -> SystemNoteCard(
                                message = message,
                                modifier = itemModifier,
                            )
                        }
                    }
                }

                if (inviteCandidates.isNotEmpty()) {
                    item(key = "club_invite_bar") {
                        ClubInviteModerationBar(
                            conversation = conversation,
                            candidates = inviteCandidates,
                            onInvite = { participantId ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onInviteClubParticipant(participantId)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                if (isGeneratingReply) {
                    item(key = "generating") {
                        WaitingOnGeminiCard(
                            speakerLabel = when {
                                isBookClub ->
                                    "Waiting on Gemini · Book Club ($clubWaitingSummary)"
                                isTranslatorActive ->
                                    "${conversation.work.translatorName.ifBlank { "Translator" }} is examining the translation…"
                                isForewordActive ->
                                    "${conversation.work.forewordAuthorName.ifBlank { conversation.work.normalizedForewordRoleLabel }} is consulting the ${conversation.work.normalizedForewordRoleLabel.lowercase()}…"
                                activeCoAuthorName != null ->
                                    "$activeCoAuthorName is consulting primary sources…"
                                isBook ->
                                    "${conversation.creator.name} is consulting primary sources…"
                                else ->
                                    "${conversation.creator.name} is revisiting the film…"
                            },
                            accentColor = accentColor,
                            onCancel = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCancelGeneratingReply()
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                } else if (trailingTopAlignSpacerHeight > 0.dp) {
                    item(key = "last_message_top_alignment_spacer") {
                        Spacer(modifier = Modifier.height(trailingTopAlignSpacerHeight))
                    }
                }
            }
        }

        // Inline Chat Error Banner (with 1-tap Open Settings / Retry actions)
        AnimatedVisibility(
            visible = !chatError.isNullOrBlank(),
            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            text = lastChatError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismissChatError,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    val showOpenSettings = lastChatErrorRequiresSettings
                    val showRetry = canRetryFailedTurn
                    if (showOpenSettings || showRetry) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (showOpenSettings) {
                                CompactTouchTarget(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenSettings()
                                    },
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.error,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Key,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onError,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = "Open Settings",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = MaterialTheme.colorScheme.onError,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                            if (showRetry) {
                                CompactTouchTarget(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRetryLastTurn()
                                    },
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (showOpenSettings) {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        border = if (showOpenSettings) {
                                            BorderStroke(
                                                0.75.dp,
                                                MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.35f),
                                            )
                                        } else {
                                            null
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = null,
                                                tint = if (showOpenSettings) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onError
                                                },
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = "Retry",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = if (showOpenSettings) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onError
                                                },
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Voice Listening / Partial Transcript / Error Strip
        VoiceInputStatusStrip(
            voiceInputState = voiceInputState,
            onDismissError = onDismissVoiceError,
            onStopListening = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onMicPressEnd()
            },
        )

        // Sequential Multi-Voice Audio Queue Strip (when playing a Book Club roundtable sequence)
        ComposerAudioQueueStrip(
            queueState = audioQueueState,
            visible = isQueueActiveForThisChat,
            audioState = audioState,
            onSkipNext = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSkipNextQueuedAudio()
            },
            onStop = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onStopAudio()
            },
        )

        // Always-visible "Waiting on Gemini" latency hint strip above composer (visible even when scrolled up)
        val isAnyTtsSynthesizing = audioState is SpeechAudioState.Synthesizing || isDesigningVoice
        ComposerGeminiWaitingStrip(
            isGeneratingReply = isGeneratingReply,
            isDesigningVoice = isDesigningVoice,
            isTtsSynthesizing = isAnyTtsSynthesizing && !isQueueActiveForThisChat,
            speakerShortHint = when {
                isBookClub -> "Book Club ($clubWaitingSummary)"
                isTranslatorActive -> "Examining edition notes"
                isForewordActive -> "Consulting ${conversation.work.normalizedForewordRoleLabel.lowercase()}"
                isBook -> "Consulting primary sources"
                else -> "Revisiting the film"
            },
            isBookClub = isBookClub,
            accentColor = accentColor,
            onCancelReply = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCancelGeneratingReply()
            },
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
                // Docked bottom contributor selector (Author, Co-Authors, Translator, Foreword)
                // right above the input row so users can target a different speaker on every question.
                if (!isBookClub && (conversation.supportsForewordPerspective || conversation.supportsCoAuthorSelector)) {
                    EditionSpeakerSelectorStrip(
                        conversation = conversation,
                        onSelectSpeaker = { perspective, coAuthor ->
                            if (
                                perspective != conversation.activeSpeakerPerspective ||
                                coAuthor != conversation.effectiveActiveCoAuthorName
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectEditionSpeaker(perspective, coAuthor)
                        },
                    )
                } else if (!isBookClub && conversation.supportsTranslatorPerspective) {
                    SideBySideSpeakerSwitcher(
                        conversation = conversation,
                        onSelectPerspective = { perspective ->
                            if (perspective != conversation.activeSpeakerPerspective) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectSpeakerPerspective(perspective)
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val autoSpeakBg by animateColorAsState(
                        targetValue = if (autoSpeakReplies) {
                            extended.voiceBrassContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "AutoSpeakBg",
                    )
                    val autoSpeakBorder by animateColorAsState(
                        targetValue = if (autoSpeakReplies) {
                            extended.voiceBrassBorder
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "AutoSpeakBorder",
                    )
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = autoSpeakReplies,
                                role = Role.Switch,
                                onValueChange = { next ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleAutoSpeak(next)
                                },
                            ),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = autoSpeakBg,
                            border = BorderStroke(0.75.dp, autoSpeakBorder),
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
                    }
                    Text(
                        text = "AI primary-source extrapolation",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val isListening = voiceInputState is VoiceInputState.Listening ||
                    voiceInputState is VoiceInputState.PartialResult
                val placeholderText = when {
                    isBookClub && activeClubSpeaker != null ->
                        "Ask ${shortHistoricalFigureName(activeClubSpeaker.name)} at the table…"
                    isBookClub ->
                        "Ask all ${conversation.clubParticipants.size} figures at the table…"
                    isTranslatorActive ->
                        "Ask ${conversation.work.translatorName} (this ISBN)…"
                    isForewordActive ->
                        "Ask ${conversation.work.forewordAuthorName} (${conversation.work.normalizedForewordRoleLabel.lowercase()})…"
                    activeCoAuthorName != null ->
                        "Ask $activeCoAuthorName…"
                    isBook && conversation.supportsTranslatorPerspective ->
                        "Ask ${conversation.creator.name} (original)…"
                    isBook ->
                        "Ask ${conversation.creator.name} about a passage…"
                    else ->
                        "Ask ${conversation.creator.name} about a scene…"
                }
                val sendContentColor = when {
                    isBookClub && activeClubSpeakerIndex < 0 -> MaterialTheme.colorScheme.onTertiary
                    isBookClub && activeClubSpeakerIndex % 3 == 0 -> MaterialTheme.colorScheme.onPrimary
                    isBookClub -> MaterialTheme.colorScheme.onSecondary
                    isTranslatorActive -> MaterialTheme.colorScheme.onSecondary
                    isBook -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSecondary
                }

                AnimatedContent(
                    targetState = isTextInputMode,
                    transitionSpec = {
                        fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                            fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                    },
                    label = "VoiceTextComposerModeSwap",
                ) { textMode ->
                    if (!textMode) {
                        // Voice-first primary dock: centered Hold-to-Speak mic + side button to switch to text input
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                MicActionButton(
                                    isListening = isListening,
                                    onPressStart = onMicPressStart,
                                    onPressEnd = onMicPressEnd,
                                    idleContainerColor = accentColor,
                                    idleContentColor = sendContentColor,
                                    isGeneratingReply = isGeneratingReply,
                                    buttonSize = 64.dp,
                                    iconSize = 28.dp,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            shouldRequestTextFocus = true
                                            isTextInputMode = true
                                        }
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Switch to text input"
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Keyboard,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = if (isListening) "Listening… release to send" else placeholderText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isListening) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        // Text input dock with one-tap return to voice input
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isTextInputMode = false
                                    }
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Switch to voice input"
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = composerText,
                                onValueChange = onComposerTextChanged,
                                placeholder = {
                                    AnimatedContent(
                                        targetState = placeholderText,
                                        transitionSpec = {
                                            fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                                                fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                                        },
                                        label = "ComposerPlaceholderSwap",
                                    ) { targetPlaceholder ->
                                        Text(
                                            text = targetPlaceholder,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accentColor,
                                    cursorColor = accentColor,
                                ),
                                maxLines = 4,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(textInputFocusRequester),
                            )

                            val sendEnabled = composerText.isNotBlank() && !isGeneratingReply
                            FilledIconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSendMessage(null)
                                },
                                enabled = sendEnabled,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = accentColor,
                                    contentColor = sendContentColor,
                                ),
                                modifier = Modifier.size(48.dp),
                            ) {
                                AnimatedContent(
                                    targetState = isGeneratingReply,
                                    transitionSpec = {
                                        if (reducedMotion) {
                                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                        } else {
                                            (scaleIn(initialScale = 0.8f, animationSpec = tween(MemoriesMotion.DurationQuick)) +
                                                fadeIn(tween(MemoriesMotion.DurationQuick))) togetherWith
                                                (scaleOut(targetScale = 0.8f, animationSpec = tween(MemoriesMotion.DurationQuick)) +
                                                    fadeOut(tween(MemoriesMotion.DurationQuick)))
                                        }
                                    },
                                    label = "SendButtonWaitingSwap",
                                ) { generating ->
                                    if (generating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = accentColor,
                                        )
                                    } else {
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
                }
            }
        }
    }

    if (showVoiceDialog) {
        VoiceProfileDetailDialog(
            creatorName = conversation.creator.name,
            workTitle = conversation.work.title,
            voiceProfile = conversation.lockedVoiceProfile,
            workType = conversation.work.workType,
            lockedTranslatorVoiceProfile = conversation.lockedTranslatorVoiceProfile,
            translatorName = conversation.work.translatorName,
            lockedForewordVoiceProfile = conversation.lockedForewordVoiceProfile,
            forewordAuthorName = conversation.work.forewordAuthorName,
            forewordRoleLabel = conversation.work.normalizedForewordRoleLabel,
            lockedCoAuthorVoiceProfiles = conversation.lockedCoAuthorVoiceProfiles,
            formattedIsbn = conversation.work.formattedIsbn,
            clubParticipants = conversation.clubParticipants,
            lockedParticipantVoiceProfiles = conversation.lockedParticipantVoiceProfiles,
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

    if (showLanguageDialog) {
        BookLanguageDialog(
            work = conversation.work,
            creator = conversation.creator,
            settings = settings,
            currentOverride = effectiveLanguageOverride,
            onSelectOverride = onSelectBookLanguageOverride,
            onDismiss = { showLanguageDialog = false },
        )
    }
}

@Composable
private fun MicActionButton(
    isListening: Boolean,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    idleContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    idleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    isGeneratingReply: Boolean = false,
    buttonSize: androidx.compose.ui.unit.Dp = 64.dp,
    iconSize: androidx.compose.ui.unit.Dp = 28.dp,
) {
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val currentOnPressStart by rememberUpdatedState(onPressStart)
    val currentOnPressEnd by rememberUpdatedState(onPressEnd)

    val buttonContainer by animateColorAsState(
        targetValue = if (isListening) {
            MaterialTheme.colorScheme.error
        } else {
            idleContainerColor
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "MicButtonContainer",
    )
    val buttonContent by animateColorAsState(
        targetValue = if (isListening) {
            MaterialTheme.colorScheme.onError
        } else {
            idleContentColor
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "MicButtonContent",
    )

    val pulseProgress = if (isListening && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "MicPulseTransition")
        val progress by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = MemoriesMotion.DurationPulse, easing = MemoriesMotion.ArchivalEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "MicPulseProgress",
        )
        progress
    } else {
        0f
    }

    val haloColor = MaterialTheme.colorScheme.error

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(buttonSize),
    ) {
        if (isListening) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseRadius = size.minDimension / 2f
                if (reducedMotion) {
                    drawCircle(
                        color = haloColor.copy(alpha = 0.28f),
                        radius = baseRadius * 1.16f,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                } else {
                    val expandingRadius = baseRadius * (1.0f + 0.32f * pulseProgress)
                    val expandingAlpha = (1f - pulseProgress) * 0.38f
                    drawCircle(
                        color = haloColor.copy(alpha = expandingAlpha),
                        radius = expandingRadius,
                        style = Stroke(width = 2.2.dp.toPx()),
                    )
                    drawCircle(
                        color = haloColor.copy(alpha = 0.14f * (1f - pulseProgress * 0.5f)),
                        radius = baseRadius * (1.04f + 0.14f * pulseProgress),
                    )
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = buttonContainer,
            contentColor = buttonContent,
            shadowElevation = if (isListening) 6.dp else 3.dp,
            modifier = Modifier
                .size(buttonSize)
                .clip(CircleShape)
                .semantics {
                    role = Role.Button
                    contentDescription = if (isListening) {
                        "Listening — release to finish"
                    } else {
                        "Hold to speak"
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnPressStart()
                            try {
                                tryAwaitRelease()
                            } finally {
                                currentOnPressEnd()
                            }
                        },
                    )
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isGeneratingReply && !isListening) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(iconSize - 4.dp),
                        strokeWidth = 2.5.dp,
                        color = buttonContent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun SideBySideSpeakerSwitcher(
    conversation: Conversation,
    onSelectPerspective: (SpeakerPerspective) -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val active = conversation.activeSpeakerPerspective
    val authorSelected = active == SpeakerPerspective.CREATOR
    val translatorSelected = active == SpeakerPerspective.TRANSLATOR
    val authorVoice = conversation.lockedVoiceProfile
    val translatorVoice = conversation.lockedTranslatorVoiceProfile ?: return
    val origLang = conversation.work.originalLanguage.ifBlank { "original" }
    val isbnShort = conversation.work.formattedIsbn.ifBlank { conversation.work.editionLabel }

    val authorBg by animateColorAsState(
        targetValue = if (authorSelected) extended.bookContainer else MaterialTheme.colorScheme.surface,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "AuthorPaneBg",
    )
    val authorBorderColor by animateColorAsState(
        targetValue = if (authorSelected) extended.bookAccent else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "AuthorPaneBorder",
    )
    val authorBorderWidth by animateDpAsState(
        targetValue = if (authorSelected) 1.25.dp else 0.75.dp,
        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
        label = "AuthorPaneStroke",
    )
    val authorLabelColor by animateColorAsState(
        targetValue = if (authorSelected) extended.onBookContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "AuthorPaneLabel",
    )

    val translatorBg by animateColorAsState(
        targetValue = if (translatorSelected) extended.translatorContainer else MaterialTheme.colorScheme.surface,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "TranslatorPaneBg",
    )
    val translatorBorderColor by animateColorAsState(
        targetValue = if (translatorSelected) extended.translatorAccent else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "TranslatorPaneBorder",
    )
    val translatorBorderWidth by animateDpAsState(
        targetValue = if (translatorSelected) 1.25.dp else 0.75.dp,
        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
        label = "TranslatorPaneStroke",
    )
    val translatorLabelColor by animateColorAsState(
        targetValue = if (translatorSelected) extended.onTranslatorContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "TranslatorPaneLabel",
    )

    val indicatorFraction by animateFloatAsState(
        targetValue = if (translatorSelected) 1f else 0f,
        animationSpec = if (reducedMotion) {
            MemoriesMotion.floatSpec(true)
        } else {
            MemoriesMotion.calmSpring()
        },
        label = "SpeakerIndicatorOffset",
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (translatorSelected) extended.translatorAccent else extended.bookAccent,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "SpeakerIndicatorColor",
    )
    val railTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val relationshipBanner = if (translatorSelected) {
                "Sending to ${conversation.work.translatorName} (Translator) · Translated this edition, not the author"
            } else {
                "Sending to ${conversation.creator.name} (Author) · Original creator of the work"
            }
            Text(
                text = relationshipBanner,
                style = MaterialTheme.typography.labelSmall,
                color = if (translatorSelected) extended.translatorAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Left: Author (Original text & multi-translation triangulation)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .selectable(
                            selected = authorSelected,
                            role = Role.Tab,
                            onClick = { onSelectPerspective(SpeakerPerspective.CREATOR) },
                        ),
                    shape = RoundedCornerShape(10.dp),
                    color = authorBg,
                    border = BorderStroke(authorBorderWidth, authorBorderColor),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Author",
                                style = MaterialTheme.typography.labelSmall,
                                color = authorLabelColor,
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
                                    softWrap = false,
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
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .selectable(
                            selected = translatorSelected,
                            role = Role.Tab,
                            onClick = { onSelectPerspective(SpeakerPerspective.TRANSLATOR) },
                        ),
                    shape = RoundedCornerShape(10.dp),
                    color = translatorBg,
                    border = BorderStroke(translatorBorderWidth, translatorBorderColor),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Tr. ${conversation.work.translatorName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = translatorLabelColor,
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
                                    softWrap = false,
                                )
                            }
                        }
                        Text(
                            text = if (isbnShort.isNotBlank()) "Translator · ISBN $isbnShort" else "Translator · This edition",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Sliding archival accent rail aligned with the two speaker panes
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
            ) {
                val corner = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(
                    color = railTrackColor,
                    cornerRadius = corner,
                )
                val gapPx = 6.dp.toPx()
                val segmentWidth = ((size.width - gapPx) / 2f).coerceAtLeast(0f)
                val startX = (segmentWidth + gapPx) * indicatorFraction
                drawRoundRect(
                    color = indicatorColor,
                    topLeft = Offset(startX, 0f),
                    size = Size(segmentWidth, size.height),
                    cornerRadius = corner,
                )
            }
        }
    }
}

/**
 * Horizontally scrollable contributor selector docked above the bottom composer for editions
 * with 2–4+ distinct speakers (Author, split Co-Author(s), Edition Translator, and Foreword /
 * Introduction Author), letting users target a different speaker before each question.
 */
@Composable
private fun EditionSpeakerSelectorStrip(
    conversation: Conversation,
    onSelectSpeaker: (SpeakerPerspective, String?) -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val origLang = conversation.work.originalLanguage.ifBlank { "source text" }
    val isbnShort = conversation.work.formattedIsbn

    data class EditionSpeakerTab(
        val id: String,
        val perspective: SpeakerPerspective,
        val coAuthorName: String?,
        val title: String,
        val subtitle: String,
        val voiceName: String,
        val accent: Color,
        val container: Color,
        val onContainer: Color,
        val border: Color,
    )

    val tabs = remember(conversation) {
        buildList {
            add(
                EditionSpeakerTab(
                    id = "author",
                    perspective = SpeakerPerspective.CREATOR,
                    coAuthorName = null,
                    title = "Author · ${shortHistoricalFigureName(conversation.creator.name)}",
                    subtitle = if (conversation.supportsTranslatorPerspective) "Original Author · $origLang" else "Original Author",
                    voiceName = conversation.lockedVoiceProfile.prebuiltVoiceName,
                    accent = extended.bookAccent,
                    container = extended.bookContainer,
                    onContainer = extended.onBookContainer,
                    border = extended.bookBorder,
                ),
            )
            conversation.work.coAuthorNames.forEach { coAuthor ->
                val coVoice = conversation.voiceProfileForCoAuthor(coAuthor)
                add(
                    EditionSpeakerTab(
                        id = "coauthor_$coAuthor",
                        perspective = SpeakerPerspective.CREATOR,
                        coAuthorName = coAuthor,
                        title = "Co-Author · ${shortHistoricalFigureName(coAuthor)}",
                        subtitle = "Co-Author · Shared creator",
                        voiceName = coVoice.prebuiltVoiceName,
                        accent = extended.bookAccent,
                        container = extended.bookContainer,
                        onContainer = extended.onBookContainer,
                        border = extended.bookBorder,
                    ),
                )
            }
            if (conversation.supportsTranslatorPerspective) {
                val trVoice = conversation.lockedTranslatorVoiceProfile!!
                add(
                    EditionSpeakerTab(
                        id = "translator",
                        perspective = SpeakerPerspective.TRANSLATOR,
                        coAuthorName = null,
                        title = "Tr. ${shortHistoricalFigureName(conversation.work.translatorName)}",
                        subtitle = if (isbnShort.isNotBlank()) "Translator · ISBN $isbnShort" else "Translator · This edition",
                        voiceName = trVoice.prebuiltVoiceName,
                        accent = extended.translatorAccent,
                        container = extended.translatorContainer,
                        onContainer = extended.onTranslatorContainer,
                        border = extended.translatorBorder,
                    ),
                )
            }
            if (conversation.supportsForewordPerspective) {
                val fwVoice = conversation.lockedForewordVoiceProfile!!
                val roleLabel = conversation.work.normalizedForewordRoleLabel
                add(
                    EditionSpeakerTab(
                        id = "foreword",
                        perspective = SpeakerPerspective.FOREWORD,
                        coAuthorName = null,
                        title = "$roleLabel · ${shortHistoricalFigureName(conversation.work.forewordAuthorName)}",
                        subtitle = "$roleLabel Author · Framing essay",
                        voiceName = fwVoice.prebuiltVoiceName,
                        accent = extended.movieAccent,
                        container = extended.movieContainer,
                        onContainer = extended.onMovieContainer,
                        border = extended.movieBorder,
                    ),
                )
            }
        }
    }

    val activeRelationshipBanner = when {
        conversation.activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR && conversation.supportsTranslatorPerspective ->
            "Sending to ${conversation.work.translatorName} (Translator) · Translated this edition, not the author"
        conversation.activeSpeakerPerspective == SpeakerPerspective.FOREWORD && conversation.supportsForewordPerspective -> {
            val fwRole = conversation.work.normalizedForewordRoleLabel
            "Sending to ${conversation.work.forewordAuthorName} ($fwRole Author) · Wrote the ${fwRole.lowercase()}, not the main book"
        }
        conversation.effectiveActiveCoAuthorName != null ->
            "Sending to ${conversation.effectiveActiveCoAuthorName} (Co-Author) · Shared creator of the work"
        else ->
            "Sending to ${conversation.creator.name} (Author) · Original creator of the work"
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = activeRelationshipBanner,
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    conversation.activeSpeakerPerspective == SpeakerPerspective.TRANSLATOR -> extended.translatorAccent
                    conversation.activeSpeakerPerspective == SpeakerPerspective.FOREWORD -> extended.movieAccent
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tabs.forEach { tab ->
                    val isSelected = conversation.activeSpeakerPerspective == tab.perspective &&
                        (
                            tab.perspective != SpeakerPerspective.CREATOR ||
                                conversation.effectiveActiveCoAuthorName.equals(tab.coAuthorName, ignoreCase = true)
                            )
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) tab.container else MaterialTheme.colorScheme.surface,
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "EditionTabBg_${tab.id}",
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) tab.accent else MaterialTheme.colorScheme.outlineVariant,
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "EditionTabBorder_${tab.id}",
                    )
                    val borderWidth by animateDpAsState(
                        targetValue = if (isSelected) 1.35.dp else 0.75.dp,
                        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
                        label = "EditionTabStroke_${tab.id}",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) tab.onContainer else MaterialTheme.colorScheme.onSurface,
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "EditionTabLabel_${tab.id}",
                    )
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                onClick = { onSelectSpeaker(tab.perspective, tab.coAuthorName) },
                            ),
                        shape = RoundedCornerShape(10.dp),
                        color = bg,
                        border = BorderStroke(borderWidth, borderColor),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = labelColor,
                                    maxLines = 1,
                                    softWrap = false,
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
                                        text = tab.voiceName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extended.voiceBrass,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Text(
                                text = tab.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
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
    creatorName: String = "",
    translatorName: String = "",
    activePerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
    formattedIsbn: String = "",
    onAskPerspective: ((SpeakerPerspective) -> Unit)? = null,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val isBook = reference.workType == WorkType.BOOK
    val accent = if (isBook) extended.bookAccent else extended.movieAccent
    val container = if (isBook) extended.bookContainer.copy(alpha = 0.55f) else extended.movieContainer.copy(alpha = 0.6f)
    val border = if (isBook) extended.bookBorder else extended.movieBorder
    val location = reference.formattedLocation()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .animateContentSize(
                animationSpec = if (reducedMotion) {
                    MemoriesMotion.dpSpec(true)
                } else {
                    MemoriesMotion.calmSpring()
                },
            ),
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(0.85.dp, border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accent, insetVertical = 8.dp)
                .padding(start = 14.dp, end = 4.dp, top = 0.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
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
                if (onAskPerspective != null && translatorName.isNotBlank()) {
                    SaveNotePill(
                        accent = accent,
                        border = border,
                        onClick = onBookmark,
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit pinned context",
                        tint = accent,
                        modifier = Modifier.size(17.dp),
                    )
                }
                IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear pinned context",
                        tint = accent,
                        modifier = Modifier.size(17.dp),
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
            if (onAskPerspective != null && translatorName.isNotBlank()) {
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
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    val targetPerspective = if (activePerspective == SpeakerPerspective.TRANSLATOR) {
                        SpeakerPerspective.CREATOR
                    } else {
                        SpeakerPerspective.TRANSLATOR
                    }
                    AnimatedContent(
                        targetState = targetPerspective,
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                            } else {
                                (fadeIn(tween(MemoriesMotion.DurationQuick)) +
                                    scaleIn(initialScale = 0.94f, animationSpec = tween(MemoriesMotion.DurationQuick))) togetherWith
                                    (fadeOut(tween(MemoriesMotion.DurationInstant)) +
                                        scaleOut(targetScale = 0.94f, animationSpec = tween(MemoriesMotion.DurationInstant)))
                            }
                        },
                        label = "PinnedQuickAskSwap",
                    ) { askTarget ->
                        val askingTranslator = askTarget == SpeakerPerspective.TRANSLATOR
                        val pillContainer = if (askingTranslator) extended.translatorContainer else extended.bookContainer
                        val pillBorder = if (askingTranslator) extended.translatorBorder else extended.bookBorder
                        val pillIconTint = if (askingTranslator) extended.translatorAccent else extended.bookAccent
                        val pillTextColor = if (askingTranslator) extended.onTranslatorContainer else extended.onBookContainer
                        val pillLabel = if (askingTranslator) {
                            "Ask $translatorName"
                        } else {
                            "Ask ${creatorName.ifBlank { "Author" }}"
                        }
                        CompactTouchTarget(
                            onClick = { onAskPerspective(askTarget) },
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pillContainer,
                                border = BorderStroke(0.75.dp, pillBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (askingTranslator) Icons.Outlined.Translate else Icons.AutoMirrored.Outlined.MenuBook,
                                        contentDescription = null,
                                        tint = pillIconTint,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = pillLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pillTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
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
                    } else {
                        Text(
                            text = if (isBook) "Anchored passage" else "Anchored scene",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    SaveNotePill(
                        accent = accent,
                        border = border,
                        onClick = onBookmark,
                    )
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
private fun SaveNotePill(
    accent: Color,
    border: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactTouchTarget(
        onClick = onClick,
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
            border = BorderStroke(0.75.dp, border),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Save Note",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    Box(
        modifier = modifier.fillMaxWidth(),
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
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extended.onUserBubbleContainer,
                    )
                }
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
    isDesigningVoice: Boolean,
    onTogglePlayback: () -> Unit,
    onReplay: () -> Unit,
    onRetryAudio: () -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier,
    onAskOtherPerspective: ((SpeakerPerspective) -> Unit)? = null,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val isBook = conversation.work.workType == WorkType.BOOK
    val isBookClub = conversation.isBookClub
    val isTranslatorTurn = !isBookClub &&
        message.speakerPerspective == SpeakerPerspective.TRANSLATOR &&
        conversation.supportsTranslatorPerspective
    val clubParticipant = if (isBookClub) {
        message.speakerCreatorId?.let { conversation.participantById(it) }
            ?: conversation.clubParticipants.firstOrNull {
                it.name.equals(message.speakerDisplayName, ignoreCase = true)
            }
            ?: conversation.creator
    } else {
        null
    }
    val clubSeatIndex = if (isBookClub && clubParticipant != null) {
        conversation.clubParticipants.indexOfFirst { it.id == clubParticipant.id }.coerceAtLeast(0)
    } else {
        0
    }
    val clubSeatColors = if (isBookClub) bookClubSeatColors(clubSeatIndex) else null
    val isForewordTurn = !isBookClub && message.speakerPerspective == SpeakerPerspective.FOREWORD
    val isCoAuthorTurn = !isBookClub &&
        message.speakerPerspective == SpeakerPerspective.CREATOR &&
        message.speakerDisplayName.isNotBlank() &&
        !message.speakerDisplayName.equals(conversation.creator.name, ignoreCase = true)
    val accent = when {
        clubSeatColors != null -> clubSeatColors.accent
        isTranslatorTurn -> extended.translatorAccent
        isForewordTurn -> extended.movieAccent
        isBook -> extended.bookAccent
        else -> extended.movieAccent
    }
    val cardBorderColor = when {
        clubSeatColors != null -> clubSeatColors.border
        isTranslatorTurn -> extended.translatorBorder
        isForewordTurn -> extended.movieBorder
        else -> extended.creatorBubbleBorder
    }
    val speakerVoiceProfile = when {
        isBookClub -> conversation.voiceProfileForParticipant(
            message.speakerCreatorId ?: clubParticipant?.id,
        )
        isCoAuthorTurn -> conversation.voiceProfileFor(
            perspective = SpeakerPerspective.CREATOR,
            coAuthorName = message.speakerDisplayName,
        )
        else -> conversation.voiceProfileFor(message.speakerPerspective)
    }
    val speakerHeader = when {
        isBookClub && clubParticipant != null -> {
            val displayName = message.speakerDisplayName.ifBlank { clubParticipant.name }
            "$displayName · ${clubParticipant.roleLabel}"
        }
        isTranslatorTurn -> {
            val name = message.speakerDisplayName.ifBlank { conversation.work.translatorName.ifBlank { "Translator" } }
            "$name · Translator"
        }
        isForewordTurn -> {
            val name = message.speakerDisplayName.ifBlank {
                conversation.work.forewordAuthorName.ifBlank { conversation.work.normalizedForewordRoleLabel }
            }
            "$name · ${conversation.work.normalizedForewordRoleLabel} Author"
        }
        isCoAuthorTurn -> {
            val role = if (isBook) "Co-Author" else "Co-Director"
            "${message.speakerDisplayName} · $role"
        }
        else -> "${conversation.creator.name} · ${conversation.creator.roleLabel}"
    }
    val scopeBadge = when {
        isBookClub && clubParticipant != null -> clubParticipant.lifespan.ifBlank { conversation.work.title }
        isTranslatorTurn -> conversation.work.formattedIsbn
            .takeIf { it.isNotBlank() }
            ?.let { "Translator · ISBN $it" }
            ?: "Translated edition"
        isForewordTurn -> "${conversation.work.normalizedForewordRoleLabel} Author · ${conversation.work.title}"
        isCoAuthorTurn -> "Co-Author · ${conversation.work.title}"
        isBook && conversation.supportsTranslatorPerspective && conversation.work.originalLanguage.isNotBlank() ->
            "Original ${conversation.work.originalLanguage}"
        else -> conversation.work.title
    }
    var expandedCitationIndex by rememberSaveable(message.id) { mutableStateOf<Int?>(null) }
    val selectedCitation = expandedCitationIndex?.let { message.citations.getOrNull(it) }
    var lastSelectedCitation by remember(message.id) { mutableStateOf<SourceCitation?>(null) }
    if (selectedCitation != null) {
        lastSelectedCitation = selectedCitation
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp,
        ),
        color = extended.creatorBubbleContainer,
        border = BorderStroke(0.75.dp, cardBorderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accent, insetVertical = 11.dp)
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
            SelectionContainer {
                Text(
                    text = message.text,
                    style = MemoriesTextStyles.creatorDialogue,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Inline Gemini TTS Audio Player Bar (bound strictly to this speaker's locked VoiceProfile)
            InlineTtsAudioBar(
                message = message,
                voiceProfile = speakerVoiceProfile,
                audioState = audioState,
                isDesigningVoice = isDesigningVoice,
                onTogglePlayback = onTogglePlayback,
                onReplay = onReplay,
                onRetry = onRetryAudio,
                onStop = onStopAudio,
            )

            // Expandable Primary Sources Citations
            if (showCitations && message.citations.isNotEmpty()) {
                Column(
                    modifier = Modifier.animateContentSize(
                        animationSpec = if (reducedMotion) {
                            MemoriesMotion.dpSpec(true)
                        } else {
                            MemoriesMotion.calmSpring()
                        },
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "PRIMARY SOURCES",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        message.citations.forEachIndexed { idx, citation ->
                            val isExpanded = expandedCitationIndex == idx
                            CitationPill(
                                citation = citation,
                                expanded = isExpanded,
                                accent = accent,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    expandedCitationIndex = if (isExpanded) null else idx
                                },
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = selectedCitation != null,
                        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                    ) {
                        lastSelectedCitation?.let { detail ->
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
                                        text = "${detail.sourceType.displayLabel} · ${detail.workTitle}${if (detail.location.isNotBlank()) " (${detail.location})" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                    )
                                    if (detail.note.isNotBlank()) {
                                        Text(
                                            text = detail.note,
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
                CompactTouchTarget(
                    onClick = { onAskOtherPerspective(otherPerspective) },
                ) {
                    Surface(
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
}

@Composable
private fun CitationPill(
    citation: SourceCitation,
    expanded: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val pillBg by animateColorAsState(
        targetValue = if (expanded) {
            accent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "CitationPillBg",
    )
    val pillBorder by animateColorAsState(
        targetValue = if (expanded) accent else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "CitationPillBorder",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MemoriesMotion.floatSpec(reducedMotion),
        label = "CitationChevronRotation",
    )

    val label = buildString {
        append(citation.workTitle)
        if (citation.location.isNotBlank()) {
            append(" · ")
            append(citation.location)
        }
    }
    CompactTouchTarget(
        onClick = onClick,
        modifier = Modifier.semantics {
            stateDescription = if (expanded) "Expanded" else "Collapsed"
        },
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = pillBg,
            border = BorderStroke(0.75.dp, pillBorder),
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
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(13.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            }
        }
    }
}

private enum class AudioActionMode {
    SYNTHESIZING,
    PLAYING,
    ERROR,
    IDLE,
}

@Composable
private fun InlineTtsAudioBar(
    message: ChatMessage,
    voiceProfile: VoiceProfile,
    audioState: SpeechAudioState,
    isDesigningVoice: Boolean,
    onTogglePlayback: () -> Unit,
    onReplay: () -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val isThisSynthesizing = audioState is SpeechAudioState.Synthesizing && audioState.messageId == message.id
    val isThisPlaying = audioState is SpeechAudioState.Playing && audioState.messageId == message.id
    val isThisPaused = audioState is SpeechAudioState.Paused && audioState.messageId == message.id
    val thisError = (audioState as? SpeechAudioState.Error)?.takeIf { it.messageId == message.id }
    val isActive = isThisSynthesizing || isThisPlaying || isThisPaused

    val actionMode = when {
        isThisSynthesizing -> AudioActionMode.SYNTHESIZING
        isThisPlaying -> AudioActionMode.PLAYING
        thisError != null -> AudioActionMode.ERROR
        else -> AudioActionMode.IDLE
    }

    val rawProgress = when {
        isThisPlaying -> (audioState as SpeechAudioState.Playing).progressFraction.coerceIn(0f, 1f)
        isThisPaused -> (audioState as SpeechAudioState.Paused).progressFraction.coerceIn(0f, 1f)
        else -> 0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = MemoriesMotion.progressSpec(reducedMotion),
        label = "TtsProgress",
    )

    val durationLabel = when {
        isThisPlaying -> formatDuration((audioState as SpeechAudioState.Playing).durationMs, rawProgress)
        isThisPaused -> formatDuration((audioState as SpeechAudioState.Paused).durationMs, rawProgress)
        else -> null
    }

    val barContainerColor by animateColorAsState(
        targetValue = when {
            thisError != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
            isActive -> extended.voiceBrassContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "AudioBarContainer",
    )
    val barBorderColor by animateColorAsState(
        targetValue = when {
            thisError != null -> MaterialTheme.colorScheme.error
            isActive -> extended.voiceBrassBorder
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "AudioBarBorder",
    )
    val actionButtonColor by animateColorAsState(
        targetValue = if (thisError != null) MaterialTheme.colorScheme.error else extended.voiceBrass,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "AudioActionBg",
    )

    val showStopButton = isThisPlaying || isThisPaused
    val showReplayButton = !showStopButton &&
        !message.localAudioPath.isNullOrBlank() &&
        thisError == null &&
        !isThisSynthesizing
    val hasTrailingAction = showStopButton || showReplayButton

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (reducedMotion) {
                    MemoriesMotion.dpSpec(true)
                } else {
                    MemoriesMotion.calmSpring()
                },
            ),
        shape = RoundedCornerShape(11.dp),
        color = barContainerColor,
        border = BorderStroke(0.75.dp, barBorderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = if (hasTrailingAction) 0.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            CompactTouchTarget(
                onClick = if (thisError != null) onRetry else onTogglePlayback,
                modifier = Modifier.size(48.dp),
            ) {
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = actionButtonColor,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = actionMode,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                } else {
                                    (scaleIn(initialScale = 0.8f, animationSpec = tween(MemoriesMotion.DurationQuick)) +
                                        fadeIn(tween(MemoriesMotion.DurationQuick))) togetherWith
                                        (scaleOut(targetScale = 0.8f, animationSpec = tween(MemoriesMotion.DurationQuick)) +
                                            fadeOut(tween(MemoriesMotion.DurationQuick)))
                                }
                            },
                            label = "AudioActionIconSwap",
                        ) { mode ->
                            when (mode) {
                                AudioActionMode.SYNTHESIZING -> CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                )
                                AudioActionMode.PLAYING -> Icon(
                                    imageVector = Icons.Outlined.Pause,
                                    contentDescription = "Pause audio",
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                                AudioActionMode.ERROR -> Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Retry audio synthesis",
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(17.dp),
                                )
                                AudioActionMode.IDLE -> Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = "Listen",
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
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
                        AnimatedVoiceWaveform(
                            isPlaying = isThisPlaying,
                            isPaused = isThisPaused,
                            isSynthesizing = isThisSynthesizing,
                            color = if (thisError != null) MaterialTheme.colorScheme.error else extended.voiceBrass,
                        )
                        Text(
                            text = when {
                                thisError != null -> thisError.message
                                isThisSynthesizing && isDesigningVoice -> "Designing locked voice via Gemini…"
                                isThisSynthesizing -> "Waiting on Gemini TTS · ${voiceProfile.prebuiltVoiceName}…"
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
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = durationLabel,
                            style = MemoriesTextStyles.monoMetadata,
                            color = extended.onVoiceBrassContainer,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showStopButton,
                    enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                    exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                ) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = extended.voiceBrass,
                        trackColor = extended.voiceBrass.copy(alpha = 0.22f),
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }

            AnimatedVisibility(
                visible = showStopButton,
                enter = fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)),
                exit = fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)),
            ) {
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "Stop playback",
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = showReplayButton,
                enter = fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)),
                exit = fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)),
            ) {
                IconButton(
                    onClick = onReplay,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = "Replay audio",
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(18.dp),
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
    val reducedMotion = LocalReducedMotion.current
    val isActive = voiceInputState is VoiceInputState.Listening ||
        voiceInputState is VoiceInputState.PartialResult ||
        voiceInputState is VoiceInputState.Error
    var lastRenderedState by remember { mutableStateOf<VoiceInputState?>(null) }
    if (isActive) {
        lastRenderedState = voiceInputState
    }

    AnimatedVisibility(
        visible = isActive,
        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
    ) {
        when (val state = lastRenderedState) {
            is VoiceInputState.Listening,
            is VoiceInputState.PartialResult,
            -> {
                val partial = (state as? VoiceInputState.PartialResult)?.text.orEmpty()
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .animateContentSize(
                            animationSpec = if (reducedMotion) {
                                MemoriesMotion.dpSpec(true)
                            } else {
                                MemoriesMotion.calmSpring()
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimatedVoiceWaveform(
                            isPlaying = true,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = partial.ifBlank { "Listening… hold to keep speaking, release when done" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onStopListening,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 0.dp, bottom = 0.dp),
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
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismissError,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun ChatEmptyState(
    conversation: Conversation,
    hasEffectiveGeminiApiKey: Boolean,
    onOpenSettings: () -> Unit,
    onSelectStarter: (String) -> Unit,
    onPinReference: () -> Unit,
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
    val starters = remember(conversation.creator.id, conversation.work.id, isBook, isBookClub) {
        buildStarterPrompts(conversation)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!hasEffectiveGeminiApiKey) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extended.voiceBrassContainer,
                border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Gemini API key required",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = extended.onVoiceBrassContainer,
                        )
                        Text(
                            text = "Add your key in Settings to start conversing—your chat stays ready here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.onVoiceBrassContainer.copy(alpha = 0.84f),
                        )
                    }
                    CompactTouchTarget(onClick = onOpenSettings) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extended.voiceBrass,
                        ) {
                            Text(
                                text = "Open Settings",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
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
                    if (isBookClub) {
                        BookClubBadge(participantCount = conversation.clubParticipants.size)
                        WorkTypeBadge(workType = conversation.work.workType)
                    } else {
                        WorkTypeBadge(workType = conversation.work.workType, showCreatorRole = true)
                        Text(
                            text = conversation.creator.lifespan,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = if (isBookClub) {
                        conversation.title.ifBlank { "Book Club on ${conversation.work.title}" }
                    } else {
                        "${conversation.creator.name} on ${conversation.work.title}"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                if (isBookClub) {
                    Text(
                        text = "Seated around ${conversation.work.title}—each thinker responds strictly from their own primary works and era in a distinct locked Gemini voice.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        conversation.clubParticipants.forEachIndexed { seatIdx, participant ->
                            val seatColors = bookClubSeatColors(seatIdx)
                            val voice = conversation.voiceProfileForParticipant(participant.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${participant.name} (${participant.lifespan})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = seatColors.accent,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = voice.prebuiltVoiceName,
                                    style = MemoriesTextStyles.monoMetadata,
                                    color = extended.voiceBrass,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = conversation.creator.shortBio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
            text = when {
                isBookClub -> "SUGGESTED SALON QUESTIONS"
                isBook -> "SUGGESTED PASSAGE QUESTIONS"
                else -> "SUGGESTED SCENE & CRAFT QUESTIONS"
            },
            style = MemoriesTextStyles.archivalOverline,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .semantics { heading() },
        )

        starters.forEach { prompt ->
            val starterInteraction = remember(prompt) { MutableInteractionSource() }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .archivalPressScale(starterInteraction)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = starterInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = { onSelectStarter(prompt) },
                    ),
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
private fun WaitingOnGeminiCard(
    speakerLabel: String,
    accentColor: Color,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    var elapsedSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        while (true) {
            delay(1_000L)
            elapsedSeconds += 1
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .animateContentSize(
                animationSpec = if (reducedMotion) {
                    MemoriesMotion.dpSpec(true)
                } else {
                    MemoriesMotion.calmSpring()
                },
            ),
        shape = RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp,
        ),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accentColor, insetVertical = 10.dp)
                .padding(start = 15.dp, end = 13.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    GeminiThinkingDots(color = accentColor)
                    Text(
                        text = "WAITING ON GEMINI…",
                        style = MemoriesTextStyles.archivalOverline,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (elapsedSeconds > 0) {
                        Text(
                            text = "${elapsedSeconds}s",
                            style = MemoriesTextStyles.monoMetadata,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CompactTouchTarget(onClick = onCancel) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = speakerLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            AnimatedVisibility(
                visible = elapsedSeconds >= 4,
                enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                exit = MemoriesMotion.exitFadeShrink(reducedMotion),
            ) {
                Text(
                    text = "Gemini can take a few seconds to ground replies in primary sources.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BookClubTableRosterStrip(
    conversation: Conversation,
    resolvedLanguage: ResolvedResponseLanguage,
    hasClubReplies: Boolean,
    isQueueActive: Boolean,
    onSelectClubSpeaker: (String?) -> Unit,
    onPlayTable: () -> Unit,
    onInspectVoices: () -> Unit,
    onOpenLanguageDialog: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val activeId = conversation.activeClubSpeakerId
    val allSelected = activeId == null
    val activeParticipant = activeId?.let { conversation.participantById(it) }
    val activeVoice = activeParticipant?.let { conversation.voiceProfileForParticipant(it.id) }

    val allBg by animateColorAsState(
        targetValue = if (allSelected) extended.voiceBrassContainer else MaterialTheme.colorScheme.surface,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "ClubAllBg",
    )
    val allBorder by animateColorAsState(
        targetValue = if (allSelected) extended.voiceBrass else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "ClubAllBorder",
    )
    val allStroke by animateDpAsState(
        targetValue = if (allSelected) 1.25.dp else 0.75.dp,
        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
        label = "ClubAllStroke",
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 0.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Row 1: Compact 2-line Table Roster chips so All at Table + all 3 seated figures & locked voices fit cleanly at 411dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .selectable(
                            selected = allSelected,
                            role = Role.Tab,
                            onClick = { onSelectClubSpeaker(null) },
                        ),
                    shape = RoundedCornerShape(10.dp),
                    color = allBg,
                    border = BorderStroke(allStroke, allBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = if (allSelected) extended.voiceBrass else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "All at Table",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (allSelected) extended.onVoiceBrassContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Text(
                            text = "${conversation.clubParticipants.size} seated",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                conversation.clubParticipants.forEachIndexed { seatIndex, participant ->
                    val seatColors = bookClubSeatColors(seatIndex)
                    val voice = conversation.voiceProfileForParticipant(participant.id)
                    val isSelected = activeId == participant.id
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) seatColors.container else MaterialTheme.colorScheme.surface,
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "SeatChipBg_${participant.id}",
                    )
                    val chipBorder by animateColorAsState(
                        targetValue = if (isSelected) seatColors.accent else seatColors.border.copy(alpha = 0.78f),
                        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                        label = "SeatChipBorder_${participant.id}",
                    )
                    val chipStroke by animateDpAsState(
                        targetValue = if (isSelected) 1.25.dp else 0.75.dp,
                        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
                        label = "SeatChipStroke_${participant.id}",
                    )
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                onClick = { onSelectClubSpeaker(participant.id) },
                            ),
                        shape = RoundedCornerShape(10.dp),
                        color = chipBg,
                        border = BorderStroke(chipStroke, chipBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = compactRosterFigureName(participant.name),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (isSelected) seatColors.onContainer else seatColors.accent,
                                maxLines = 1,
                                softWrap = false,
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
                                    text = voice.prebuiltVoiceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.voiceBrass,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // Row 2: Active routing summary + Play Table + Language Pill + Inspect Voices
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val routingSummary = if (activeParticipant != null && activeVoice != null) {
                    "Directed to ${shortHistoricalFigureName(activeParticipant.name)} · ${activeVoice.prebuiltVoiceName}"
                } else {
                    "All ${conversation.clubParticipants.size} seated figures reply"
                }
                AnimatedContent(
                    targetState = routingSummary,
                    transitionSpec = {
                        fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                            fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                    },
                    label = "ClubRoutingSummary",
                    modifier = Modifier.weight(1f),
                ) { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (hasClubReplies) {
                    CompactTouchTarget(onClick = onPlayTable) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isQueueActive) extended.voiceBrass else extended.voiceBrassContainer,
                            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = if (isQueueActive) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isQueueActive) MaterialTheme.colorScheme.onTertiary else extended.voiceBrass,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (isQueueActive) "Stop Table" else "Play Table",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isQueueActive) MaterialTheme.colorScheme.onTertiary else extended.onVoiceBrassContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                ResponseLanguagePill(
                    resolvedLanguage = resolvedLanguage,
                    workType = conversation.work.workType,
                    onClick = onOpenLanguageDialog,
                )

                IconButton(
                    onClick = onInspectVoices,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Inspect all locked voices",
                        tint = extended.voiceBrass,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClubInviteModerationBar(
    conversation: Conversation,
    candidates: List<CreatorPersona>,
    onInvite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = "MODERATE TABLE",
            style = MemoriesTextStyles.archivalOverline,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            candidates.forEach { participant ->
                val seatIndex = conversation.clubParticipants
                    .indexOfFirst { it.id == participant.id }
                    .coerceAtLeast(0)
                val seatColors = bookClubSeatColors(seatIndex)
                val shortName = shortHistoricalFigureName(participant.name)
                val interactionSource = remember(participant.id) { MutableInteractionSource() }
                CompactTouchTarget(
                    onClick = { onInvite(participant.id) },
                    interactionSource = interactionSource,
                    modifier = Modifier.archivalPressScale(interactionSource),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = seatColors.container.copy(alpha = 0.72f),
                        border = BorderStroke(0.75.dp, seatColors.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = seatColors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Invite $shortName to weigh in",
                                style = MaterialTheme.typography.labelSmall,
                                color = seatColors.onContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerAudioQueueStrip(
    queueState: AudioQueueUiState,
    visible: Boolean,
    audioState: SpeechAudioState,
    onSkipNext: () -> Unit,
    onStop: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    var lastQueue by remember { mutableStateOf(queueState) }
    if (visible) {
        lastQueue = queueState
    }

    AnimatedVisibility(
        visible = visible,
        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
    ) {
        val isSynthesizing = audioState is SpeechAudioState.Synthesizing
        val isPlaying = audioState is SpeechAudioState.Playing
        val isPaused = audioState is SpeechAudioState.Paused
        Surface(
            color = extended.voiceBrassContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedVoiceWaveform(
                    isPlaying = isPlaying,
                    isPaused = isPaused,
                    isSynthesizing = isSynthesizing,
                    color = extended.voiceBrass,
                )
                Column(modifier = Modifier.weight(1f)) {
                    val phasePrefix = if (isSynthesizing) "Preparing" else "Table Audio"
                    Text(
                        text = "$phasePrefix ${lastQueue.currentIndex + 1}/${lastQueue.totalCount} · ${shortHistoricalFigureName(lastQueue.currentSpeakerName)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extended.onVoiceBrassContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (lastQueue.nextSpeakerName != null) {
                        Text(
                            text = "Up next: ${shortHistoricalFigureName(lastQueue.nextSpeakerName!!)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onVoiceBrassContainer.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (lastQueue.hasNext) {
                    CompactTouchTarget(onClick = onSkipNext) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Next",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.onVoiceBrassContainer,
                                )
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = null,
                                    tint = extended.voiceBrass,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
                CompactTouchTarget(onClick = onStop) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = null,
                                tint = extended.voiceBrass,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Stop",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.onVoiceBrassContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun compactRosterFigureName(fullName: String): String = when (fullName.trim()) {
    "Marcus Aurelius" -> "Marcus"
    "Jane Austen" -> "Austen"
    "Mary Shelley" -> "Shelley"
    else -> shortHistoricalFigureName(fullName)
}

private fun computeClubInviteCandidates(conversation: Conversation): List<CreatorPersona> {
    if (!conversation.isBookClub) return emptyList()
    val messages = conversation.messages
    val lastUserIndex = messages.indexOfLast { it.role == MessageRole.USER }
    val latestRound = if (lastUserIndex >= 0) {
        messages.drop(lastUserIndex + 1).filter { it.role == MessageRole.CREATOR }
    } else {
        messages.filter { it.role == MessageRole.CREATOR }
    }
    if (latestRound.isEmpty()) return emptyList()
    val spokenIds = latestRound.mapNotNull { it.speakerCreatorId }.toSet()
    val unspoken = conversation.clubParticipants.filter { it.id !in spokenIds }
    if (unspoken.isNotEmpty()) return unspoken
    val lastSpeakerId = latestRound.lastOrNull()?.speakerCreatorId
    return conversation.clubParticipants.filter { it.id != lastSpeakerId }
}

private fun formatClubWaitingSpeakers(
    conversation: Conversation,
    pendingTargetIds: List<String>,
): String {
    if (!conversation.isBookClub) return conversation.creator.name
    val targets = when {
        pendingTargetIds.isNotEmpty() -> pendingTargetIds.mapNotNull { conversation.participantById(it) }
        conversation.activeClubSpeakerId != null -> listOfNotNull(
            conversation.participantById(conversation.activeClubSpeakerId),
        )
        else -> conversation.clubParticipants
    }.ifEmpty { conversation.clubParticipants }

    return when (targets.size) {
        0 -> conversation.creator.name
        1 -> targets.first().name
        2 -> "${targets[0].name}, ${shortHistoricalFigureName(targets[1].name)}"
        else -> "${targets[0].name}, ${shortHistoricalFigureName(targets[1].name)}…"
    }
}

@Composable
private fun ComposerGeminiWaitingStrip(
    isGeneratingReply: Boolean,
    isDesigningVoice: Boolean,
    isTtsSynthesizing: Boolean,
    speakerShortHint: String,
    accentColor: Color,
    isBookClub: Boolean = false,
    onCancelReply: () -> Unit = {},
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val visible = isGeneratingReply || isTtsSynthesizing
    val label = when {
        isGeneratingReply && isBookClub -> "Waiting on Gemini · $speakerShortHint"
        isGeneratingReply -> "Waiting on Gemini… · $speakerShortHint"
        isDesigningVoice -> "Designing locked voice via Gemini…"
        else -> "Waiting on Gemini TTS…"
    }
    var lastLabel by remember { mutableStateOf(label) }
    var lastWasChat by remember { mutableStateOf(isGeneratingReply) }
    if (visible) {
        lastLabel = label
        lastWasChat = isGeneratingReply
    }

    AnimatedVisibility(
        visible = visible,
        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
    ) {
        Surface(
            color = if (lastWasChat) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                extended.voiceBrassContainer
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (lastWasChat) 0.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (lastWasChat) {
                    GeminiThinkingDots(color = accentColor)
                } else {
                    AnimatedVoiceWaveform(
                        isPlaying = false,
                        isSynthesizing = true,
                        color = extended.voiceBrass,
                    )
                }
                Text(
                    text = lastLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lastWasChat) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        extended.onVoiceBrassContainer
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (lastWasChat) {
                    CompactTouchTarget(onClick = onCancelReply) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeminiThinkingDots(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val phase = if (!reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "GeminiDotsTransition")
        val value by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = MemoriesMotion.DurationPulse, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "GeminiDotsPhase",
        )
        value
    } else {
        0f
    }

    Canvas(modifier = modifier.size(width = 24.dp, height = 8.dp)) {
        val radius = 2.6.dp.toPx()
        val spacing = (size.width - radius * 2f) / 2f
        val staticAlphas = floatArrayOf(0.95f, 0.62f, 0.34f)
        for (idx in 0 until 3) {
            val alpha = if (reducedMotion) {
                staticAlphas[idx]
            } else {
                val wave = (sin((phase - idx * 1.15f).toDouble()) * 0.5 + 0.5).toFloat()
                0.28f + wave * 0.72f
            }
            val cx = radius + idx * spacing
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = radius,
                center = Offset(cx, size.height / 2f),
            )
        }
    }
}

@Composable
private fun SystemNoteCard(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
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
    var sectionOrScene by rememberSaveable(initial?.sectionOrScene) { mutableStateOf(initial?.sectionOrScene.orEmpty()) }
    var pageOrTimestamp by rememberSaveable(initial?.pageOrTimestamp) { mutableStateOf(initial?.pageOrTimestamp.orEmpty()) }
    var excerptOrPlotline by rememberSaveable(initial?.excerptOrPlotline) { mutableStateOf(initial?.excerptOrPlotline.orEmpty()) }
    var readerFocus by rememberSaveable(initial?.readerQuestionContext) { mutableStateOf(initial?.readerQuestionContext.orEmpty()) }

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

private fun formatLockedVoicePrimary(profile: VoiceProfile): String {
    val activeVoice = if (profile.designedVoiceId != null && !profile.isDesignedVoiceExpired()) {
        "${profile.prebuiltVoiceName} (3.8 Design)"
    } else {
        profile.prebuiltVoiceName
    }
    return "Locked Voice · $activeVoice"
}

private fun formatDuration(durationMs: Long, progressFraction: Float): String {
    if (durationMs <= 0L) return ""
    val elapsedSec = ((durationMs * progressFraction) / 1000f).toInt().coerceAtLeast(0)
    val totalSec = (durationMs / 1000L).toInt().coerceAtLeast(1)
    return "%d:%02d / %d:%02d".format(elapsedSec / 60, elapsedSec % 60, totalSec / 60, totalSec % 60)
}

private fun buildStarterPrompts(conversation: Conversation): List<String> {
    if (conversation.isBookClub) {
        val names = conversation.clubParticipants.joinToString(" and ") { shortHistoricalFigureName(it.name) }
        return if (conversation.work.workType == WorkType.BOOK) {
            listOf(
                "How do each of you read the central tension of ${conversation.work.title} through your own writings?",
                "Where would you agree—and sharply disagree—on the passage I am reading right now?",
                "$names: which moment in ${conversation.work.title} stays deliberately unresolved for the reader?",
            )
        } else {
            listOf(
                "How do each of you read the framing, silence, and human testimony in ${conversation.work.title}?",
                "Where do your artistic philosophies converge or diverge on the key scene of ${conversation.work.title}?",
                "What does ${conversation.work.title} leave deliberately open for the viewer rather than explaining?",
            )
        }
    }
    return if (conversation.work.workType == WorkType.BOOK) {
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
