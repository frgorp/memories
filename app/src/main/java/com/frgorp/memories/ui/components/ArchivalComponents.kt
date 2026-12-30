package com.frgorp.memories.ui.components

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
import androidx.compose.animation.togetherWith
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frgorp.memories.domain.CoverImageLoader
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.CreatorResearchProfile
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.GeminiVoiceCatalog
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkAutocompleteSuggestion
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.BookClubSetupRequest
import com.frgorp.memories.ui.CreatorResearchUiState
import com.frgorp.memories.ui.CustomWorkRequest
import com.frgorp.memories.ui.IsbnLookupUiState
import com.frgorp.memories.ui.NoteDraftRequest
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.frgorp.memories.ui.theme.archivalPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * CompositionLocal supplying the reliable remote cover/poster image loader (no-op in JVM tests).
 */
val LocalCoverImageLoader = compositionLocalOf<CoverImageLoader> { CoverImageLoader.NoOp }

/**
 * Preserves a crisp, compact archival visual element while guaranteeing Android's 48dp
 * minimum touch target bounds for accessibility and comfortable thumb taps.
 */
@Composable
internal fun CompactTouchTarget(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role? = Role.Button,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = resolvedInteractionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = role,
                onClick = onClick,
            ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Editorial pill identifying whether a work is a Book (Author) or a Movie (Director).
 */
@Composable
fun WorkTypeBadge(
    workType: WorkType,
    modifier: Modifier = Modifier,
    showCreatorRole: Boolean = false,
) {
    val extended = MemoriesTheme.extendedColors
    val containerColor = if (workType == WorkType.BOOK) extended.bookContainer else extended.movieContainer
    val contentColor = if (workType == WorkType.BOOK) extended.onBookContainer else extended.onMovieContainer
    val borderColor = if (workType == WorkType.BOOK) extended.bookBorder else extended.movieBorder
    val icon = if (workType == WorkType.BOOK) Icons.Outlined.AutoStories else Icons.Outlined.Movie
    val label = if (showCreatorRole) {
        "${workType.displayName} · ${workType.creatorRoleLabel}"
    } else {
        workType.displayName
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Burnished-brass chip showing the conversation's locked Gemini TTS voice identity.
 */
@Composable
fun LockedVoiceChip(
    voiceProfile: VoiceProfile,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showAccentDetail: Boolean = false,
) {
    val extended = MemoriesTheme.extendedColors
    val voiceLabel = if (voiceProfile.designedVoiceId != null && !voiceProfile.isDesignedVoiceExpired()) {
        "${voiceProfile.prebuiltVoiceName} · Custom 3.8"
    } else {
        voiceProfile.prebuiltVoiceName
    }

    val summaryText = if (showAccentDetail) {
        "Locked: $voiceLabel · ${voiceProfile.accentLabel}"
    } else {
        voiceLabel
    }

    val chipContent: @Composable () -> Unit = {
        Surface(
            modifier = if (onClick == null) modifier else Modifier,
            shape = RoundedCornerShape(999.dp),
            color = extended.voiceBrassContainer,
            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Locked voice",
                    tint = extended.voiceBrass,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.onVoiceBrassContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (onClick != null) {
        CompactTouchTarget(
            onClick = onClick,
            modifier = modifier,
        ) {
            chipContent()
        }
    } else {
        chipContent()
    }
}

/**
 * Compact archival badge showing a formatted ISBN for book edition disambiguation.
 */
@Composable
fun IsbnBadge(
    isbn: String,
    modifier: Modifier = Modifier,
) {
    val formatted = remember(isbn) { IsbnUtils.formatIsbnDisplay(isbn) }
    if (formatted.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = "ISBN $formatted",
            style = MemoriesTextStyles.monoMetadata.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/**
 * Draws a subtly inset, pill-capped bookplate spine rule along the leading edge of archival cards
 * so it never collides with rounded corners.
 */
fun Modifier.archivalMarginRule(
    color: Color,
    ruleWidth: Dp = 3.dp,
    insetStart: Dp = 4.dp,
    insetVertical: Dp = 10.dp,
): Modifier = drawBehind {
    val widthPx = ruleWidth.toPx()
    val startPx = insetStart.toPx()
    val verticalPx = insetVertical.toPx()
    val ruleHeight = (size.height - verticalPx * 2f).coerceAtLeast(widthPx * 2f)
    val topPx = ((size.height - ruleHeight) / 2f).coerceAtLeast(0f)
    val radius = CornerRadius(widthPx / 2f, widthPx / 2f)
    drawRoundRect(
        color = color,
        topLeft = Offset(startPx, topPx),
        size = Size(widthPx, ruleHeight),
        cornerRadius = radius,
    )
}

/**
 * 5-bar acoustic waveform equalizer for Gemini TTS playback, synthesis, and voice listening states.
 *
 * When [LocalReducedMotion] is active, renders expressive frozen mid-wave bar heights while
 * [isPlaying] or gentle ascending bars while [isSynthesizing] so screenshots and reduced-motion
 * accessibility modes stay vivid and deterministic.
 */
@Composable
fun AnimatedVoiceWaveform(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    isPaused: Boolean = false,
    isSynthesizing: Boolean = false,
) {
    val reducedMotion = LocalReducedMotion.current
    val animates = (isPlaying || isSynthesizing) && !reducedMotion
    val phase = if (animates) {
        val infiniteTransition = rememberInfiniteTransition(label = "VoiceWaveformTransition")
        val duration = if (isSynthesizing && !isPlaying) MemoriesMotion.DurationPulse else 1250
        val animatedPhase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "VoiceWaveformPhase",
        )
        animatedPhase
    } else {
        0f
    }

    val barHeights = remember(isPlaying, isPaused, isSynthesizing, reducedMotion, phase) {
        when {
            isPlaying && !reducedMotion -> {
                val offsets = floatArrayOf(0.0f, 1.15f, 2.35f, 3.6f, 4.75f)
                val harmonics = floatArrayOf(1.0f, 1.45f, 1.15f, 1.6f, 1.25f)
                val bases = floatArrayOf(0.32f, 0.44f, 0.38f, 0.46f, 0.30f)
                List(5) { idx ->
                    val wave = (sin((phase * harmonics[idx] + offsets[idx]).toDouble()) * 0.5 + 0.5).toFloat()
                    (bases[idx] + wave * (1f - bases[idx])).coerceIn(0.24f, 1f)
                }
            }
            isPlaying -> listOf(0.46f, 0.92f, 0.64f, 1.0f, 0.52f)
            isSynthesizing && !reducedMotion -> {
                List(5) { idx ->
                    val wave = (sin((phase - idx * 0.65f).toDouble()) * 0.5 + 0.5).toFloat()
                    (0.28f + wave * 0.48f).coerceIn(0.24f, 0.80f)
                }
            }
            isSynthesizing -> listOf(0.34f, 0.50f, 0.68f, 0.52f, 0.36f)
            isPaused -> listOf(0.34f, 0.56f, 0.42f, 0.60f, 0.36f)
            else -> listOf(0.28f, 0.48f, 0.36f, 0.44f, 0.28f)
        }
    }

    val barAlpha = when {
        isPlaying -> 1f
        isSynthesizing -> 0.86f
        isPaused -> 0.80f
        else -> 0.68f
    }

    Canvas(modifier = modifier.size(width = 20.dp, height = 14.dp)) {
        val count = barHeights.size
        val barWidth = 2.4.dp.toPx()
        val totalBarsWidth = barWidth * count
        val gap = if (count > 1) (size.width - totalBarsWidth) / (count - 1) else 0f
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        barHeights.forEachIndexed { index, fraction ->
            val barHeight = (size.height * fraction).coerceAtLeast(barWidth)
            val left = index * (barWidth + gap)
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = color.copy(alpha = barAlpha),
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = corner,
            )
        }
    }
}

/**
 * Scholarly sage badge highlighting a book edition's translator perspective.
 */
@Composable
fun TranslatorBadge(
    translatorName: String,
    modifier: Modifier = Modifier,
) {
    if (translatorName.isBlank()) return
    val extended = MemoriesTheme.extendedColors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = extended.translatorContainer,
        border = BorderStroke(0.75.dp, extended.translatorBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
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
                text = "Tr. $translatorName",
                style = MaterialTheme.typography.labelSmall,
                color = extended.onTranslatorContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Semantic seat palette for Historical Figures Book Club participants (Terracotta / Scholarly Sage / Cinema Slate).
 */
data class BookClubSeatColors(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
    val border: Color,
)

@Composable
fun bookClubSeatColors(seatIndex: Int): BookClubSeatColors {
    val extended = MemoriesTheme.extendedColors
    return when (seatIndex.coerceAtLeast(0) % 3) {
        0 -> BookClubSeatColors(
            accent = extended.bookAccent,
            container = extended.bookContainer,
            onContainer = extended.onBookContainer,
            border = extended.bookBorder,
        )
        1 -> BookClubSeatColors(
            accent = extended.translatorAccent,
            container = extended.translatorContainer,
            onContainer = extended.onTranslatorContainer,
            border = extended.translatorBorder,
        )
        else -> BookClubSeatColors(
            accent = extended.movieAccent,
            container = extended.movieContainer,
            onContainer = extended.onMovieContainer,
            border = extended.movieBorder,
        )
    }
}

/**
 * Concise, dignified salon display name for compact Book Club roster chips and invite pills.
 */
internal fun shortHistoricalFigureName(fullName: String): String = when (fullName.trim()) {
    "Seneca the Younger" -> "Seneca"
    "Fyodor Dostoevsky" -> "Dostoevsky"
    "Murasaki Shikibu" -> "Murasaki"
    "Akira Kurosawa" -> "Kurosawa"
    "Andrei Tarkovsky" -> "Tarkovsky"
    "Alfred Hitchcock" -> "Hitchcock"
    "Christopher Nolan" -> "Nolan"
    "Ingmar Bergman" -> "Bergman"
    else -> fullName.trim()
}

/**
 * Burnished-brass archival badge identifying a Historical Figures Book Club roundtable.
 */
@Composable
fun BookClubBadge(
    participantCount: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val extended = MemoriesTheme.extendedColors
    val label = if (compact) {
        "Book Club"
    } else {
        "Book Club · $participantCount"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = extended.voiceBrassContainer,
        border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Groups,
                contentDescription = null,
                tint = extended.voiceBrass,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extended.onVoiceBrassContainer,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Modal dialog inspecting the immutable per-conversation [VoiceProfile] lock
 * (for single creators, translated Author+Translator books, or all seated Book Club figures).
 */
@Composable
fun VoiceProfileDetailDialog(
    creatorName: String,
    workTitle: String,
    voiceProfile: VoiceProfile,
    onDismiss: () -> Unit,
    workType: WorkType = WorkType.BOOK,
    lockedTranslatorVoiceProfile: VoiceProfile? = null,
    translatorName: String = "",
    lockedForewordVoiceProfile: VoiceProfile? = null,
    forewordAuthorName: String = "",
    forewordRoleLabel: String = "Foreword",
    lockedCoAuthorVoiceProfiles: Map<String, VoiceProfile> = emptyMap(),
    formattedIsbn: String = "",
    clubParticipants: List<CreatorPersona> = emptyList(),
    lockedParticipantVoiceProfiles: Map<String, VoiceProfile> = emptyMap(),
) {
    val extended = MemoriesTheme.extendedColors
    val creatorAccent = if (workType == WorkType.BOOK) extended.bookAccent else extended.movieAccent
    val isBookClub = clubParticipants.size >= 2
    val hasMultipleEditionVoices = lockedTranslatorVoiceProfile != null ||
        lockedForewordVoiceProfile != null ||
        lockedCoAuthorVoiceProfiles.isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isBookClub) Icons.Outlined.Groups else Icons.Outlined.RecordVoiceOver,
                contentDescription = null,
                tint = extended.voiceBrass,
            )
        },
        title = {
            Text(
                text = when {
                    isBookClub -> "Locked Book Club Voices"
                    hasMultipleEditionVoices -> "Locked Conversation Voices"
                    else -> "Locked Conversation Voice"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = when {
                        isBookClub ->
                            "All ${clubParticipants.size} seated historical figures have distinct, non-overlapping Gemini voices locked for $workTitle so each speaker remains acoustically recognizable on every turn."
                        hasMultipleEditionVoices ->
                            "Every contributor on $workTitle has a distinct, immutable voice locked so each speaker remains acoustically consistent on every turn."
                        else ->
                            "To preserve acoustic and accent consistency for $creatorName ($workTitle), this voice profile was locked when the conversation began and is sent identically on every spoken turn."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isBookClub) {
                    clubParticipants.forEachIndexed { index, participant ->
                        val seatColors = bookClubSeatColors(index)
                        val participantVoice = lockedParticipantVoiceProfiles[participant.id]
                            ?: participant.defaultVoiceProfile
                        val lifespanPart = participant.lifespan.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                        VoiceLockSection(
                            heading = "SEAT ${index + 1} · ${participant.name}$lifespanPart",
                            accentColor = seatColors.accent,
                            voiceProfile = participantVoice,
                        )
                    }
                } else {
                    VoiceLockSection(
                        heading = if (lockedTranslatorVoiceProfile != null) {
                            "AUTHOR VOICE · $creatorName (ORIGINAL TEXT)"
                        } else {
                            "${workType.creatorRoleLabel.uppercase()} VOICE · $creatorName"
                        },
                        accentColor = creatorAccent,
                        voiceProfile = voiceProfile,
                    )
                    lockedCoAuthorVoiceProfiles.forEach { (coName, coVoice) ->
                        VoiceLockSection(
                            heading = "CO-${workType.creatorRoleLabel.uppercase()} VOICE · $coName",
                            accentColor = creatorAccent,
                            voiceProfile = coVoice,
                        )
                    }
                    if (lockedTranslatorVoiceProfile != null) {
                        val isbnLabel = formattedIsbn.takeIf { it.isNotBlank() }?.let { " · ISBN $it" }.orEmpty()
                        VoiceLockSection(
                            heading = "TRANSLATOR VOICE · ${translatorName.ifBlank { "Edition Translator" }}$isbnLabel",
                            accentColor = extended.translatorAccent,
                            voiceProfile = lockedTranslatorVoiceProfile,
                        )
                    }
                    if (lockedForewordVoiceProfile != null) {
                        val roleUpper = forewordRoleLabel.trim().ifEmpty { "Foreword" }.uppercase()
                        VoiceLockSection(
                            heading = "$roleUpper VOICE · ${forewordAuthorName.ifBlank { forewordRoleLabel }}",
                            accentColor = extended.movieAccent,
                            voiceProfile = lockedForewordVoiceProfile,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun VoiceLockSection(
    heading: String,
    accentColor: Color,
    voiceProfile: VoiceProfile,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .archivalMarginRule(color = accentColor, insetVertical = 10.dp)
                .padding(start = 14.dp, end = 11.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = heading.uppercase(),
                style = MemoriesTextStyles.archivalOverline,
                color = accentColor,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VoiceMetadataCell(
                    label = "Base Voice",
                    value = "${voiceProfile.prebuiltVoiceName} (${voiceProfile.voiceGender.apiValue})",
                    modifier = Modifier.weight(1f),
                )
                VoiceMetadataCell(
                    label = "Accent Style",
                    value = "${voiceProfile.accentPolicy.displayName} · ${voiceProfile.accentIntensity.displayName}",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VoiceMetadataCell(
                    label = "Sticky Model",
                    value = voiceProfile.ttsModel,
                    modifier = Modifier.weight(1f),
                )
                VoiceMetadataCell(
                    label = "Language / Seed",
                    value = "${voiceProfile.languageCode} · #${voiceProfile.voiceSeed}",
                    modifier = Modifier.weight(1f),
                )
            }
            if (!voiceProfile.designedVoiceId.isNullOrBlank()) {
                val status = if (voiceProfile.isDesignedVoiceExpired()) "Expired (falls back to base)" else "Active"
                VoiceMetadataCell(
                    label = "Prompted 3.8 Voice ID",
                    value = "${voiceProfile.designedVoiceId} · $status",
                )
            }
            VoiceMetadataCell(
                label = "Cadence Label",
                value = voiceProfile.accentLabel,
            )
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(9.dp)) {
                    Text(
                        text = "LOCKED ACCENT DIRECTIVE",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = voiceProfile.accentDirective,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceMetadataCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = MemoriesTextStyles.archivalOverline,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Subtle, non-intrusive AI Primary-Source Extrapolation disclaimer banner for Library and Chat.
 */
@Composable
fun AiExtrapolationBanner(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onOpenDisclosure: (() -> Unit)? = null,
) {
    val extended = MemoriesTheme.extendedColors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onOpenDisclosure != null) {
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onOpenDisclosure)
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(12.dp),
        color = extended.disclaimerContainer,
        border = BorderStroke(0.75.dp, extended.disclaimerBorder),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 11.dp else 13.dp,
                vertical = if (compact) 8.dp else 10.dp,
            ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = extended.voiceBrass,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (compact) {
                        "AI primary-source extrapolation · Not a real message from this creator."
                    } else {
                        "AI Primary-Source Extrapolation"
                    },
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelLarge,
                    color = extended.onDisclaimerContainer,
                )
                if (!compact) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Responses and spoken voices are generated by Gemini strictly from primary works, letters, scripts, and interviews—never real communications from historical or living figures.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onOpenDisclosure != null && !compact) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "AI Disclosure",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Status pill for Firebase Cloud Sync lifecycle states.
 */
@Composable
fun SyncStatusPill(
    syncStatus: SyncStatus,
    authUser: AuthUser?,
    isFirebaseConfigured: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val isSyncing = syncStatus is SyncStatus.Syncing
    val visual = when {
        !isFirebaseConfigured || syncStatus is SyncStatus.Disabled -> StatusVisual(
            label = "Not Configured",
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Outlined.CloudOff,
        )
        isSyncing -> StatusVisual(
            label = "Syncing",
            container = extended.voiceBrassContainer,
            content = extended.onVoiceBrassContainer,
            icon = Icons.Outlined.CloudSync,
        )
        syncStatus is SyncStatus.Synced -> StatusVisual(
            label = "Synced",
            container = extended.statusSuccessContainer,
            content = extended.onStatusSuccessContainer,
            icon = Icons.Outlined.CloudDone,
        )
        syncStatus is SyncStatus.Error -> StatusVisual(
            label = "Error",
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
            icon = Icons.Outlined.ErrorOutline,
        )
        syncStatus is SyncStatus.OfflineLocal -> StatusVisual(
            label = "Local Only",
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Outlined.CloudOff,
        )
        authUser != null -> StatusVisual(
            label = "Signed In",
            container = extended.movieContainer,
            content = extended.onMovieContainer,
            icon = Icons.Outlined.PersonOutline,
        )
        else -> StatusVisual(
            label = "Local Only",
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Outlined.CloudOff,
        )
    }

    val animatedContainer by animateColorAsState(
        targetValue = visual.container,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "SyncPillContainer",
    )
    val animatedContent by animateColorAsState(
        targetValue = visual.content,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "SyncPillContent",
    )
    val spinDegrees = if (isSyncing && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "SyncSpinTransition")
        val angle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = -360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = MemoriesMotion.DurationSyncSpin, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "SyncSpinAngle",
        )
        angle
    } else {
        0f
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = animatedContainer,
    ) {
        AnimatedContent(
            targetState = visual,
            contentKey = { it.label },
            transitionSpec = {
                fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                    fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
            },
            label = "SyncPillContentSwap",
        ) { target ->
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = target.icon,
                    contentDescription = null,
                    tint = animatedContent,
                    modifier = Modifier
                        .size(14.dp)
                        .graphicsLayer {
                            if (target.label == "Syncing") {
                                rotationZ = spinDegrees
                            }
                        },
                )
                Text(
                    text = target.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = animatedContent,
                    maxLines = 1,
                )
            }
        }
    }
}

private data class StatusVisual(
    val label: String,
    val container: Color,
    val content: Color,
    val icon: ImageVector,
)

/**
 * Modal dialog for creating any custom Book+Author or Movie+Director conversation,
 * with integrated Camera ISBN scanning and automatic Open Library / Google Books lookup.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomWorkDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onCreate: (CustomWorkRequest) -> Unit,
    initialWorkType: WorkType = WorkType.BOOK,
    initialIsbn: String = "",
    isbnLookupState: IsbnLookupUiState = IsbnLookupUiState.Idle,
    onLookupIsbn: (String) -> Unit = {},
    onClearLookup: () -> Unit = {},
    autocompleteSuggestions: List<WorkAutocompleteSuggestion> = emptyList(),
    isSearchingAutocomplete: Boolean = false,
    onSearchAutocomplete: (String, WorkType) -> Unit = { _, _ -> },
    onClearAutocomplete: () -> Unit = {},
    creatorResearchState: CreatorResearchUiState = CreatorResearchUiState.Idle,
    onResearchCreator: (String, WorkType) -> Unit = { _, _ -> },
) {
    var workType by rememberSaveable(initialWorkType, initialIsbn) {
        mutableStateOf(if (initialIsbn.isNotBlank()) WorkType.BOOK else initialWorkType)
    }
    var workTitle by rememberSaveable { mutableStateOf("") }
    var creatorName by rememberSaveable { mutableStateOf("") }
    var eraAndOrigin by rememberSaveable { mutableStateOf("") }
    var yearOrEra by rememberSaveable { mutableStateOf("") }
    var primarySourcesRaw by rememberSaveable { mutableStateOf("") }
    var isbn by rememberSaveable(initialIsbn) { mutableStateOf(initialIsbn) }
    var editionLabel by rememberSaveable { mutableStateOf("") }
    var originalLanguage by rememberSaveable { mutableStateOf("") }
    var translatorName by rememberSaveable { mutableStateOf("") }
    var translatorNotes by rememberSaveable { mutableStateOf("") }
    var coAuthorsRaw by rememberSaveable { mutableStateOf("") }
    var forewordAuthorName by rememberSaveable { mutableStateOf("") }
    var forewordRoleLabel by rememberSaveable { mutableStateOf("Foreword") }
    var forewordNotes by rememberSaveable { mutableStateOf("") }
    var coverImageUrl by rememberSaveable { mutableStateOf("") }
    var voiceGender by rememberSaveable { mutableStateOf(VoiceGender.MALE) }
    var selectedVoiceName by rememberSaveable { mutableStateOf(GeminiVoiceCatalog.defaultForGender(VoiceGender.MALE).name) }
    var userSelectedVoiceManually by rememberSaveable { mutableStateOf(false) }
    var accentHint by rememberSaveable { mutableStateOf("") }
    var initialSection by rememberSaveable { mutableStateOf("") }
    var initialPosition by rememberSaveable { mutableStateOf("") }
    var initialExcerpt by rememberSaveable { mutableStateOf("") }
    var responseLanguageOverride by rememberSaveable { mutableStateOf<ResponseLanguageMode?>(null) }
    var showStartingReference by rememberSaveable { mutableStateOf(false) }
    var showIsbnScanner by rememberSaveable { mutableStateOf(false) }
    var lastAppliedLookupKey by rememberSaveable { mutableStateOf<String?>(null) }
    var lastAppliedResearchKey by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(isbnLookupState) {
        val found = isbnLookupState as? IsbnLookupUiState.Found ?: return@LaunchedEffect
        val meta = found.metadata
        val key = "${meta.isbn}:${meta.title}:${meta.formattedAuthors}"
        if (lastAppliedLookupKey == key) return@LaunchedEffect
        lastAppliedLookupKey = key
        workType = WorkType.BOOK
        if (meta.formattedIsbn.isNotBlank()) {
            isbn = meta.formattedIsbn
        }
        if (meta.title.isNotBlank()) {
            workTitle = meta.title
        }
        if (meta.splitAuthors.isNotEmpty()) {
            creatorName = meta.primaryAuthor
            coAuthorsRaw = meta.coAuthors.joinToString(", ")
            onResearchCreator(meta.primaryAuthor, WorkType.BOOK)
        } else if (meta.translatorName.isNotBlank() || meta.forewordAuthorName.isNotBlank()) {
            // Strip any translator/foreword contributor that was previously listed as a co-author
            val cleanedCoAuthors = IsbnUtils.splitAuthorList(
                rawAuthors = listOf(coAuthorsRaw),
                excludeNames = listOf(creatorName, meta.translatorName, meta.forewordAuthorName),
            )
            coAuthorsRaw = cleanedCoAuthors.joinToString(", ")
        }
        if (meta.publishedYear.isNotBlank()) {
            yearOrEra = meta.publishedYear
        }
        val resolvedEdition = meta.editionLabel.ifBlank { meta.publisher }
        if (resolvedEdition.isNotBlank()) {
            editionLabel = resolvedEdition
        }
        if (meta.originalLanguage.isNotBlank()) {
            originalLanguage = meta.originalLanguage
        }
        if (meta.translatorName.isNotBlank()) {
            translatorName = meta.translatorName
        }
        if (meta.forewordAuthorName.isNotBlank()) {
            forewordAuthorName = meta.forewordAuthorName
            forewordRoleLabel = meta.forewordRoleLabel.ifBlank { "Foreword" }
        }
        if (meta.coverImageUrl.isNotBlank()) {
            coverImageUrl = meta.coverImageUrl
        }
    }

    LaunchedEffect(creatorResearchState) {
        val found = creatorResearchState as? CreatorResearchUiState.Found ?: return@LaunchedEffect
        val profile = found.profile
        val key = "${found.queryName}:${profile.name}:${profile.voiceGender}:${profile.eraAndOrigin}"
        if (lastAppliedResearchKey == key) return@LaunchedEffect
        lastAppliedResearchKey = key

        if (!userSelectedVoiceManually && profile.voiceGender != null) {
            voiceGender = profile.voiceGender
            if (GeminiVoiceCatalog.byName(selectedVoiceName)?.gender != profile.voiceGender) {
                selectedVoiceName = GeminiVoiceCatalog.defaultForGender(profile.voiceGender).name
            }
        }
        if (eraAndOrigin.isBlank() && profile.eraAndOrigin.isNotBlank()) {
            eraAndOrigin = profile.eraAndOrigin
        }
        if (accentHint.isBlank() && profile.accentHint.isNotBlank()) {
            accentHint = profile.accentHint
        }
        if (primarySourcesRaw.isBlank() && profile.primarySources.isNotEmpty()) {
            primarySourcesRaw = profile.primarySources.joinToString("\n")
        }
        if (workType == WorkType.BOOK && originalLanguage.isBlank() && profile.nativeLanguage.isNotBlank()) {
            originalLanguage = profile.nativeLanguage
        }
    }

    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val startingChevronRotation by animateFloatAsState(
        targetValue = if (showStartingReference) 180f else 0f,
        animationSpec = MemoriesMotion.floatSpec(reducedMotion),
        label = "StartingReferenceChevron",
    )

    val availableVoices = remember(voiceGender) {
        if (voiceGender == VoiceGender.MALE) GeminiVoiceCatalog.maleVoices else GeminiVoiceCatalog.femaleVoices
    }

    val canSubmit = workTitle.isNotBlank() && creatorName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "New Book or Movie",
                style = MaterialTheme.typography.headlineSmall,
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
                    text = "Converse with any author or film director grounded strictly in their primary works.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val bookSelected = workType == WorkType.BOOK
                    FilterChip(
                        selected = bookSelected,
                        onClick = {
                            if (!bookSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                workType = WorkType.BOOK
                                onClearAutocomplete()
                                if (workTitle.trim().length >= 2) {
                                    onSearchAutocomplete(workTitle, WorkType.BOOK)
                                }
                            }
                        },
                        label = { Text("Book · Author") },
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
                            selected = bookSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = extended.bookBorder,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                    val movieSelected = workType == WorkType.MOVIE
                    FilterChip(
                        selected = movieSelected,
                        onClick = {
                            if (!movieSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                workType = WorkType.MOVIE
                                onClearAutocomplete()
                                if (workTitle.trim().length >= 2) {
                                    onSearchAutocomplete(workTitle, WorkType.MOVIE)
                                }
                            }
                        },
                        label = { Text("Movie · Director") },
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
                            selected = movieSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = extended.movieBorder,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                }

                OutlinedTextField(
                    value = workTitle,
                    onValueChange = { nextTitle ->
                        workTitle = nextTitle
                        onSearchAutocomplete(nextTitle, workType)
                    },
                    label = { Text(if (workType == WorkType.BOOK) "Book Title *" else "Movie Title *") },
                    placeholder = {
                        Text(if (workType == WorkType.BOOK) "e.g. Invisible Cities" else "e.g. Mulholland Drive")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                WorkAutocompleteSuggestionsPanel(
                    suggestions = autocompleteSuggestions,
                    isSearching = isSearchingAutocomplete,
                    workType = workType,
                    onSelect = { suggestion ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        workTitle = suggestion.title
                        if (suggestion.creatorName.isNotBlank()) {
                            creatorName = suggestion.creatorName
                            onResearchCreator(suggestion.creatorName, workType)
                        }
                        if (suggestion.coAuthorNames.isNotEmpty()) {
                            coAuthorsRaw = suggestion.coAuthorNames.joinToString(", ")
                        }
                        if (!userSelectedVoiceManually && suggestion.creatorVoiceGender != null) {
                            voiceGender = suggestion.creatorVoiceGender
                            if (GeminiVoiceCatalog.byName(selectedVoiceName)?.gender != suggestion.creatorVoiceGender) {
                                selectedVoiceName = GeminiVoiceCatalog.defaultForGender(suggestion.creatorVoiceGender).name
                            }
                        }
                        if (suggestion.yearOrEra.isNotBlank()) {
                            yearOrEra = suggestion.yearOrEra
                        }
                        val resolvedOrigin = suggestion.eraAndOrigin.ifBlank {
                            suggestion.originalLanguage
                        }
                        if (resolvedOrigin.isNotBlank()) {
                            eraAndOrigin = resolvedOrigin
                            if (accentHint.isBlank()) {
                                accentHint = "Natural, dignified cadence suited to $resolvedOrigin"
                            }
                        }
                        if (suggestion.primarySources.isNotEmpty()) {
                            primarySourcesRaw = suggestion.primarySources.joinToString("\n")
                        }
                        if (suggestion.coverImageUrl.isNotBlank()) {
                            coverImageUrl = suggestion.coverImageUrl
                        }
                        if (workType == WorkType.BOOK) {
                            if (suggestion.formattedIsbn.isNotBlank()) {
                                isbn = suggestion.formattedIsbn
                            }
                            if (suggestion.editionLabel.isNotBlank()) {
                                editionLabel = suggestion.editionLabel
                            }
                            if (suggestion.originalLanguage.isNotBlank()) {
                                originalLanguage = suggestion.originalLanguage
                            }
                            if (suggestion.translatorName.isNotBlank()) {
                                translatorName = suggestion.translatorName
                            }
                            if (suggestion.forewordAuthorName.isNotBlank()) {
                                forewordAuthorName = suggestion.forewordAuthorName
                                forewordRoleLabel = suggestion.forewordRoleLabel.ifBlank { "Foreword" }
                            }
                            if (
                                suggestion.isbn.isNotBlank() &&
                                IsbnUtils.isValidIsbn(suggestion.isbn) &&
                                (suggestion.translatorName.isBlank() || suggestion.editionLabel.isBlank())
                            ) {
                                onLookupIsbn(suggestion.isbn)
                            }
                        }
                        onClearAutocomplete()
                    },
                )

                OutlinedTextField(
                    value = creatorName,
                    onValueChange = { nextCreator ->
                        creatorName = nextCreator
                        onResearchCreator(nextCreator, workType)
                    },
                    label = { Text("${workType.creatorRoleLabel} Name *") },
                    placeholder = {
                        Text(if (workType == WorkType.BOOK) "e.g. Italo Calvino" else "e.g. David Lynch")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = yearOrEra,
                        onValueChange = { yearOrEra = it },
                        label = { Text("Year / Era") },
                        placeholder = { Text("e.g. 1972") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f),
                    )
                    OutlinedTextField(
                        value = eraAndOrigin,
                        onValueChange = { eraAndOrigin = it },
                        label = { Text("Origin / Tradition") },
                        placeholder = { Text("e.g. Turin, Italy") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                    )
                }

                OutlinedTextField(
                    value = primarySourcesRaw,
                    onValueChange = { primarySourcesRaw = it },
                    label = { Text("Primary Sources / Notes (optional)") },
                    placeholder = {
                        Text(
                            if (workType == WorkType.BOOK) {
                                "Letters, essays, or editions (one per line)"
                            } else {
                                "Screenplay, interviews, or film notes (one per line)"
                            },
                        )
                    },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                AnimatedVisibility(
                    visible = workType == WorkType.BOOK,
                    enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                    exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "ISBN & TRANSLATION EDITION (OPTIONAL)",
                            style = MemoriesTextStyles.archivalOverline,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val trimmedIsbn = isbn.trim()
                        val isbnValid = trimmedIsbn.isNotEmpty() && IsbnUtils.isValidIsbn(trimmedIsbn)
                        val isLookingUp = isbnLookupState is IsbnLookupUiState.Loading
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = isbn,
                                onValueChange = {
                                    isbn = it
                                    if (isbnLookupState !is IsbnLookupUiState.Idle) {
                                        onClearLookup()
                                    }
                                },
                                label = { Text("ISBN-10 or ISBN-13") },
                                placeholder = { Text("e.g. 978-0-8129-6825-5") },
                                supportingText = if (trimmedIsbn.isNotEmpty()) {
                                    {
                                        Text(
                                            text = if (isbnValid) {
                                                "Valid ISBN · ${IsbnUtils.formatIsbnDisplay(trimmedIsbn)}"
                                            } else {
                                                "Check ISBN-10 / ISBN-13 digits (optional)"
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showIsbnScanner = true
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = extended.voiceBrassContainer,
                                    contentColor = extended.onVoiceBrassContainer,
                                ),
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCodeScanner,
                                    contentDescription = "Scan book ISBN",
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isbnValid || isbnLookupState !is IsbnLookupUiState.Idle,
                            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isbnValid) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onLookupIsbn(trimmedIsbn)
                                            },
                                            enabled = !isLookingUp,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = extended.bookContainer,
                                                contentColor = extended.onBookContainer,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            if (isLookingUp) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(13.dp),
                                                    strokeWidth = 2.dp,
                                                    color = extended.onBookContainer,
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.Search,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (isLookingUp) "Looking up…" else "Look up",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                }

                                when (isbnLookupState) {
                                    is IsbnLookupUiState.Loading -> {
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = extended.voiceBrassContainer,
                                            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(13.dp),
                                                    strokeWidth = 2.dp,
                                                    color = extended.voiceBrass,
                                                )
                                                Text(
                                                    text = "Looking up ISBN ${isbnLookupState.isbn}…",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = extended.onVoiceBrassContainer,
                                                )
                                            }
                                        }
                                    }

                                    is IsbnLookupUiState.Found -> {
                                        val source = isbnLookupState.metadata.sourceLabel.ifBlank { "book catalog" }
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = extended.statusSuccessContainer,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = "Details filled from $source",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = extended.onStatusSuccessContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                    }

                                    is IsbnLookupUiState.NotFound -> {
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = extended.disclaimerContainer,
                                            border = BorderStroke(0.75.dp, extended.disclaimerBorder),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = isbnLookupState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = extended.onDisclaimerContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                    }

                                    IsbnLookupUiState.Idle -> Unit
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = editionLabel,
                                onValueChange = { editionLabel = it },
                                label = { Text("Edition / Publisher") },
                                placeholder = { Text("e.g. Modern Library, 2002") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                            )
                            OutlinedTextField(
                                value = originalLanguage,
                                onValueChange = { originalLanguage = it },
                                label = { Text("Original Lang.") },
                                placeholder = { Text("e.g. Koine Greek") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                            )
                        }
                        OutlinedTextField(
                            value = translatorName,
                            onValueChange = { translatorName = it },
                            label = { Text("Translator Name (adds Translator speaker)") },
                            placeholder = { Text("e.g. George Bull") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AnimatedVisibility(
                            visible = translatorName.isNotBlank(),
                            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                        ) {
                            OutlinedTextField(
                                value = translatorNotes,
                                onValueChange = { translatorNotes = it },
                                label = { Text("Translator Approach / Notes (optional)") },
                                placeholder = { Text("Key lexical choices or preface focus…") },
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        OutlinedTextField(
                            value = forewordAuthorName,
                            onValueChange = { forewordAuthorName = it },
                            label = { Text("Foreword / Prologue / Intro Author (adds speaker)") },
                            placeholder = { Text("e.g. Tim Parks or Christian Gauss") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AnimatedVisibility(
                            visible = forewordAuthorName.isNotBlank(),
                            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf("Foreword", "Prologue", "Introduction", "Preface", "Afterword", "Epilogue").forEach { roleOption ->
                                        val selected = forewordRoleLabel.equals(roleOption, ignoreCase = true)
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                forewordRoleLabel = roleOption
                                            },
                                            label = { Text(roleOption, style = MaterialTheme.typography.labelSmall) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = forewordNotes,
                                    onValueChange = { forewordNotes = it },
                                    label = { Text("$forewordRoleLabel Focus / Notes (optional)") },
                                    placeholder = { Text("Key themes or framing from their ${forewordRoleLabel.lowercase()}…") },
                                    minLines = 2,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val preferredExplanationOption = remember(settings.preferredExplanationLanguageCode) {
                    LanguageCatalog.byCode(settings.preferredExplanationLanguageCode)
                }
                Text(
                    text = "RESPONSE LANGUAGE (THIS ${workType.displayName.uppercase()})",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val globalSelected = responseLanguageOverride == null
                    FilterChip(
                        selected = globalSelected,
                        onClick = {
                            if (!globalSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            responseLanguageOverride = null
                        },
                        label = { Text("Global", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = globalSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.outline,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                    val explainSelected = responseLanguageOverride == ResponseLanguageMode.EXPLANATION_LANGUAGE
                    FilterChip(
                        selected = explainSelected,
                        onClick = {
                            if (!explainSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            responseLanguageOverride = ResponseLanguageMode.EXPLANATION_LANGUAGE
                        },
                        label = {
                            Text(
                                text = "Explain (${preferredExplanationOption.compactBadge})",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extended.translatorContainer,
                            selectedLabelColor = extended.onTranslatorContainer,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = explainSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = extended.translatorBorder,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                    val nativeSelected = responseLanguageOverride == ResponseLanguageMode.NATIVE_WORK_LANGUAGE
                    FilterChip(
                        selected = nativeSelected,
                        onClick = {
                            if (!nativeSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            responseLanguageOverride = ResponseLanguageMode.NATIVE_WORK_LANGUAGE
                        },
                        label = { Text("Native", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extended.translatorContainer,
                            selectedLabelColor = extended.onTranslatorContainer,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = nativeSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = extended.translatorBorder,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "VOICE LOCK (LOCKED FOR CONVERSATION)",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                when (creatorResearchState) {
                    is CreatorResearchUiState.Loading -> {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = extended.voiceBrassContainer,
                            border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = extended.voiceBrass,
                                )
                                Text(
                                    text = "Researching ${creatorResearchState.creatorName} for voice & sources…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.onVoiceBrassContainer,
                                )
                            }
                        }
                    }

                    is CreatorResearchUiState.Found -> {
                        val profile = creatorResearchState.profile
                        val summaryParts = listOfNotNull(
                            profile.voiceGender?.let { g ->
                                if (g == VoiceGender.FEMALE) "Female voice" else "Male voice"
                            },
                            profile.shortBio.trimEnd('.').takeIf { it.isNotBlank() }
                                ?: profile.eraAndOrigin.takeIf { it.isNotBlank() },
                        )
                        if (summaryParts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = extended.statusSuccessContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Researched · ${summaryParts.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.onStatusSuccessContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    CreatorResearchUiState.Idle -> Unit
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = voiceGender == VoiceGender.MALE,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            userSelectedVoiceManually = true
                            voiceGender = VoiceGender.MALE
                            if (GeminiVoiceCatalog.byName(selectedVoiceName)?.gender != VoiceGender.MALE) {
                                selectedVoiceName = GeminiVoiceCatalog.defaultForGender(VoiceGender.MALE).name
                            }
                        },
                        label = { Text("Male (16)") },
                    )
                    FilterChip(
                        selected = voiceGender == VoiceGender.FEMALE,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            userSelectedVoiceManually = true
                            voiceGender = VoiceGender.FEMALE
                            if (GeminiVoiceCatalog.byName(selectedVoiceName)?.gender != VoiceGender.FEMALE) {
                                selectedVoiceName = GeminiVoiceCatalog.defaultForGender(VoiceGender.FEMALE).name
                            }
                        },
                        label = { Text("Female (14)") },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    availableVoices.forEach { voice ->
                        FilterChip(
                            selected = selectedVoiceName == voice.name,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                userSelectedVoiceManually = true
                                selectedVoiceName = voice.name
                            },
                            label = { Text("${voice.name} · ${voice.timbre}") },
                        )
                    }
                }

                OutlinedTextField(
                    value = accentHint,
                    onValueChange = { accentHint = it },
                    label = { Text("Accent / Cadence Hint (optional)") },
                    placeholder = { Text("e.g. Thoughtful northern Italian cadence") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Uses current voice defaults: ${settings.accentPolicy.displayName} · ${settings.ttsModel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Collapsible optional Starting Passage / Scene section
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .animateContentSize(
                            animationSpec = if (reducedMotion) {
                                MemoriesMotion.dpSpec(true)
                            } else {
                                MemoriesMotion.calmSpring()
                            },
                        ),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics {
                                    stateDescription = if (showStartingReference) "Expanded" else "Collapsed"
                                }
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showStartingReference = !showStartingReference
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Starting ${workType.referenceUnitLabel} (Optional)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (workType == WorkType.BOOK) {
                                        "Pin an opening chapter, page, or quote"
                                    } else {
                                        "Pin an opening scene, timestamp, or plotline"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.graphicsLayer {
                                    rotationZ = startingChevronRotation
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = showStartingReference,
                            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = initialSection,
                                        onValueChange = { initialSection = it },
                                        label = { Text(if (workType == WorkType.BOOK) "Chapter / Section" else "Scene") },
                                        placeholder = { Text(workType.sectionPlaceholder) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f),
                                    )
                                    OutlinedTextField(
                                        value = initialPosition,
                                        onValueChange = { initialPosition = it },
                                        label = { Text(if (workType == WorkType.BOOK) "Page" else "Timestamp") },
                                        placeholder = { Text(workType.positionPlaceholder) },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f),
                                    )
                                }

                                OutlinedTextField(
                                    value = initialExcerpt,
                                    onValueChange = { initialExcerpt = it },
                                    label = { Text(if (workType == WorkType.BOOK) "Passage Quote" else "Scene / Plotline Note") },
                                    placeholder = { Text(workType.excerptPlaceholder) },
                                    minLines = 2,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        CustomWorkRequest(
                            workType = workType,
                            workTitle = workTitle,
                            creatorName = creatorName,
                            eraAndOrigin = eraAndOrigin,
                            yearOrEra = yearOrEra,
                            primarySourcesRaw = primarySourcesRaw,
                            isbn = isbn,
                            editionLabel = editionLabel,
                            originalLanguage = originalLanguage,
                            translatorName = translatorName,
                            translatorNotes = translatorNotes,
                            coAuthorNames = IsbnUtils.splitAuthorNames(coAuthorsRaw),
                            forewordAuthorName = forewordAuthorName,
                            forewordRoleLabel = forewordRoleLabel,
                            forewordNotes = forewordNotes,
                            voiceGender = voiceGender,
                            preferredVoiceName = selectedVoiceName,
                            userSelectedVoiceManually = userSelectedVoiceManually,
                            accentHint = accentHint,
                            initialSectionOrScene = initialSection,
                            initialPageOrTimestamp = initialPosition,
                            initialExcerptOrPlotline = initialExcerpt,
                            responseLanguageOverride = responseLanguageOverride,
                            coverImageUrl = coverImageUrl,
                        ),
                    )
                },
                enabled = canSubmit,
            ) {
                Text("Begin Dialogue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (showIsbnScanner) {
        IsbnScannerSheet(
            onIsbnScanned = { scannedIsbn ->
                showIsbnScanner = false
                workType = WorkType.BOOK
                isbn = IsbnUtils.formatIsbnDisplay(scannedIsbn)
                onLookupIsbn(scannedIsbn)
            },
            onEnterManually = { showIsbnScanner = false },
            onDismiss = { showIsbnScanner = false },
        )
    }
}

/**
 * Modal dialog for creating or editing a first-class Reading or Viewing Note ([SavedReference]),
 * stored locally first and automatically synced to Cloud Firestore when signed in with Google.
 */
@Composable
fun NoteEditorDialog(
    initial: SavedReference? = null,
    onDismiss: () -> Unit,
    onSave: (NoteDraftRequest) -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current

    val initialKey = initial?.id
    var workType by rememberSaveable(initialKey) { mutableStateOf(initial?.workType ?: WorkType.BOOK) }
    var workTitle by rememberSaveable(initialKey) { mutableStateOf(initial?.reference?.workTitle.orEmpty()) }
    var creatorName by rememberSaveable(initialKey) { mutableStateOf(initial?.creatorName.orEmpty()) }
    var isbn by rememberSaveable(initialKey) { mutableStateOf(initial?.isbn?.let(IsbnUtils::formatIsbnDisplay).orEmpty()) }
    var sectionOrScene by rememberSaveable(initialKey) { mutableStateOf(initial?.reference?.sectionOrScene.orEmpty()) }
    var pageOrTimestamp by rememberSaveable(initialKey) { mutableStateOf(initial?.reference?.pageOrTimestamp.orEmpty()) }
    var excerptOrPlotline by rememberSaveable(initialKey) { mutableStateOf(initial?.reference?.excerptOrPlotline.orEmpty()) }
    var personalReflection by rememberSaveable(initialKey) { mutableStateOf(initial?.reference?.readerQuestionContext.orEmpty()) }
    var showScanner by rememberSaveable { mutableStateOf(false) }

    val canSave = workTitle.isNotBlank() &&
        (excerptOrPlotline.isNotBlank() || personalReflection.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial != null) "Edit Reading / Viewing Note" else "New Reading / Viewing Note",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(
                        animationSpec = if (reducedMotion) {
                            MemoriesMotion.dpSpec(true)
                        } else {
                            MemoriesMotion.calmSpring()
                        },
                    ),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text(
                    text = "Saved locally on device and synced to your private Firebase archive when signed in with Google.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isBook = workType == WorkType.BOOK
                    FilterChip(
                        selected = isBook,
                        onClick = {
                            if (!isBook) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            workType = WorkType.BOOK
                        },
                        label = { Text("Book Note") },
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
                            selected = isBook,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = extended.bookBorder,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                    val isMovie = workType == WorkType.MOVIE
                    FilterChip(
                        selected = isMovie,
                        onClick = {
                            if (!isMovie) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            workType = WorkType.MOVIE
                        },
                        label = { Text("Film Note") },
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
                            selected = isMovie,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = extended.movieBorder,
                            selectedBorderWidth = 0.85.dp,
                        ),
                    )
                }

                OutlinedTextField(
                    value = workTitle,
                    onValueChange = { workTitle = it },
                    label = { Text(if (workType == WorkType.BOOK) "Book Title *" else "Movie Title *") },
                    placeholder = {
                        Text(if (workType == WorkType.BOOK) "e.g. Meditations" else "e.g. Rashomon")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = creatorName,
                    onValueChange = { creatorName = it },
                    label = { Text(if (workType == WorkType.BOOK) "Author" else "Director") },
                    placeholder = {
                        Text(if (workType == WorkType.BOOK) "e.g. Marcus Aurelius" else "e.g. Akira Kurosawa")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (workType == WorkType.BOOK) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = isbn,
                            onValueChange = { isbn = it },
                            label = { Text("ISBN (optional)") },
                            placeholder = { Text("978-0-8129-6825-5") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showScanner = true
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = extended.voiceBrassContainer,
                                contentColor = extended.onVoiceBrassContainer,
                            ),
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QrCodeScanner,
                                contentDescription = "Scan book ISBN",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = sectionOrScene,
                    onValueChange = { sectionOrScene = it },
                    label = { Text(if (workType == WorkType.BOOK) "Chapter / Section" else "Scene") },
                    placeholder = { Text(workType.sectionPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = pageOrTimestamp,
                    onValueChange = { pageOrTimestamp = it },
                    label = { Text(if (workType == WorkType.BOOK) "Page" else "Timestamp") },
                    placeholder = { Text(workType.positionPlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = excerptOrPlotline,
                    onValueChange = { excerptOrPlotline = it },
                    label = { Text(if (workType == WorkType.BOOK) "Passage Quote (optional)" else "Scene Excerpt (optional)") },
                    placeholder = { Text(workType.excerptPlaceholder) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = personalReflection,
                    onValueChange = { personalReflection = it },
                    label = { Text("Personal Note / Reflection") },
                    placeholder = { Text("Capture a thought, question, or motif to revisit…") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        NoteDraftRequest(
                            existingId = initial?.id,
                            workType = workType,
                            workTitle = workTitle,
                            creatorName = creatorName,
                            isbn = isbn,
                            sectionOrScene = sectionOrScene,
                            pageOrTimestamp = pageOrTimestamp,
                            excerptOrPlotline = excerptOrPlotline,
                            personalReflection = personalReflection,
                        ),
                    )
                },
                enabled = canSave,
            ) {
                Text(if (initial != null) "Update Note" else "Save Note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (showScanner) {
        IsbnScannerSheet(
            onIsbnScanned = { scanned ->
                showScanner = false
                isbn = IsbnUtils.formatIsbnDisplay(scanned)
            },
            onEnterManually = { showScanner = false },
            onDismiss = { showScanner = false },
        )
    }
}

/**
 * Compact wrap-row of archival primary-source tags for curated cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrimarySourceTagRow(
    sources: List<String>,
    modifier: Modifier = Modifier,
    maxItems: Int = 2,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        sources.take(maxItems).forEach { source ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = source,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Compact, crisp, tappable response-language pill for ChatScreen top bar / locked-voice strip
 * (e.g., `EN · Global`, `中文 · Native`, or `EN · Book`).
 */
@Composable
fun ResponseLanguagePill(
    resolvedLanguage: ResolvedResponseLanguage,
    workType: WorkType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val pillLabel = formatResponseLanguagePillLabel(resolvedLanguage, workType)
    val isOverride = resolvedLanguage.isBookOverride
    val isNative = resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE
    val highlighted = isOverride || isNative

    val containerColor by animateColorAsState(
        targetValue = if (highlighted) {
            extended.translatorContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguagePillContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) {
            extended.translatorBorder
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguagePillBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (highlighted) {
            extended.onTranslatorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguagePillContent",
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) {
            extended.translatorAccent
        } else {
            extended.voiceBrass
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguagePillIcon",
    )

    CompactTouchTarget(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = containerColor,
            border = BorderStroke(0.75.dp, borderColor),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = "Response language",
                    tint = iconTint,
                    modifier = Modifier.size(12.dp),
                )
                AnimatedContent(
                    targetState = pillLabel,
                    transitionSpec = {
                        fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                            fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                    },
                    label = "ResponseLanguagePillSwap",
                ) { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Subtle per-book override badge shown on Library cards when a book or conversation has a custom
 * per-book response language override (e.g., `中文 · Native` or `EN · Explain`).
 */
@Composable
fun PerBookLanguageBadge(
    resolvedLanguage: ResolvedResponseLanguage,
    modifier: Modifier = Modifier,
) {
    val extended = MemoriesTheme.extendedColors
    val label = if (resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE) {
        "${resolvedLanguage.compactBadge} · Native"
    } else {
        "${resolvedLanguage.compactBadge} · Explain"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = extended.translatorContainer,
        border = BorderStroke(0.75.dp, extended.translatorBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Translate,
                contentDescription = null,
                tint = extended.translatorAccent,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extended.onTranslatorContainer,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Refined archival dialog for choosing a per-book / per-film response language override
 * (Follow Global Default, Explain in [Language], or Answer in Native Language) without disturbing
 * the conversation's locked voice identity.
 */
@Composable
fun BookLanguageDialog(
    work: WorkContext,
    creator: CreatorPersona,
    settings: AppSettings,
    currentOverride: ResponseLanguageMode?,
    onSelectOverride: (ResponseLanguageMode?) -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val haptic = LocalHapticFeedback.current

    val nativeOption = remember(work, creator) {
        LanguageCatalog.resolveWorkNativeLanguage(work, creator)
    }
    val explanationOption = remember(settings.preferredExplanationLanguageCode) {
        LanguageCatalog.byCode(settings.preferredExplanationLanguageCode)
    }
    val globalResolved = remember(work, creator, settings) {
        LanguageCatalog.resolveResponseLanguage(
            work = work,
            creator = creator,
            settings = settings.copy(perBookLanguageOverrides = emptyMap()),
            conversationOverride = null,
        )
    }
    val nativeResolved = remember(work, creator, settings) {
        LanguageCatalog.resolveResponseLanguage(
            work = work,
            creator = creator,
            settings = settings,
            conversationOverride = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
        )
    }
    val explainResolved = remember(work, creator, settings) {
        LanguageCatalog.resolveResponseLanguage(
            work = work,
            creator = creator,
            settings = settings,
            conversationOverride = ResponseLanguageMode.EXPLANATION_LANGUAGE,
        )
    }

    val nativeHeaderLabel = if (nativeResolved.isClassicalFallback) {
        "${nativeResolved.workNativeLanguageName} (${nativeOption.displayWithNative} TTS)"
    } else {
        nativeOption.displayWithNative
    }

    val globalResolutionSummary = if (globalResolved.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE) {
        "Global resolves to ${globalResolved.targetLanguageName} (${globalResolved.compactBadge})"
    } else {
        "Global explains in ${explanationOption.displayName} (${explanationOption.compactBadge})"
    }

    val explainSubtitle = if (explainResolved.isCrossLanguage) {
        "Cross-language explanation · quotes key original terms"
    } else {
        "Clear ${explanationOption.displayName} explanation & spoken audio"
    }

    val nativeTitle = if (nativeResolved.isClassicalFallback) {
        "Answer in ${nativeResolved.workNativeLanguageName}"
    } else {
        "Answer in ${nativeOption.displayWithNative}"
    }
    val nativeSubtitle = if (nativeResolved.isClassicalFallback) {
        "Native work language · speaks via Gemini TTS (${nativeOption.displayWithNative})"
    } else {
        "Native work language · speaks natively via Gemini TTS"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Translate,
                contentDescription = null,
                tint = extended.translatorAccent,
            )
        },
        title = {
            Text(
                text = "Response Language",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = work.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Native language: $nativeHeaderLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Global setting: ${settings.defaultResponseLanguageMode.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.translatorAccent,
                        )
                    }
                }

                LanguageChoiceOptionCard(
                    title = "Follow Global Default",
                    subtitle = globalResolutionSummary,
                    badge = "${globalResolved.compactBadge} · Global",
                    selected = currentOverride == null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectOverride(null)
                    },
                )

                LanguageChoiceOptionCard(
                    title = "Explain in ${explanationOption.displayName}",
                    subtitle = explainSubtitle,
                    badge = "${explanationOption.compactBadge} · Explain",
                    selected = currentOverride == ResponseLanguageMode.EXPLANATION_LANGUAGE,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectOverride(ResponseLanguageMode.EXPLANATION_LANGUAGE)
                    },
                )

                LanguageChoiceOptionCard(
                    title = nativeTitle,
                    subtitle = nativeSubtitle,
                    badge = "${nativeOption.compactBadge} · Native",
                    selected = currentOverride == ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectOverride(ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
                    },
                )

                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = extended.voiceBrassContainer,
                    border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = extended.voiceBrass,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Locked voice identity stays consistent across language switches.",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onVoiceBrassContainer,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun LanguageChoiceOptionCard(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }

    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            extended.translatorContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguageOptionContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            extended.translatorAccent
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguageOptionBorder",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 1.35.dp else 0.75.dp,
        animationSpec = MemoriesMotion.dpSpec(reducedMotion),
        label = "LanguageOptionStroke",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) {
            extended.onTranslatorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "LanguageOptionTitle",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .archivalPressScale(interactionSource)
            .clip(RoundedCornerShape(12.dp))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = titleColor,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(0.75.dp, if (selected) extended.translatorBorder else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) extended.translatorAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Selected",
                    tint = extended.translatorAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

internal fun formatResponseLanguagePillLabel(
    resolvedLanguage: ResolvedResponseLanguage,
    workType: WorkType,
): String {
    val badge = resolvedLanguage.compactBadge
    return when {
        resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE -> "$badge · Native"
        resolvedLanguage.isBookOverride -> {
            val scope = if (workType == WorkType.BOOK) "Book" else "Film"
            "$badge · $scope"
        }
        else -> "$badge · Global"
    }
}

/**
 * Editorial salon dialog for convening a Historical Figures Book Club table:
 * - Choose any Book (with optional ISBN) or Film — either entered directly or picked from your own Archive.
 * - Seat 2–3 Historical Figures by name (with optional voice gender toggle and 1-tap quick-seat chips
 *   from figures already in your Archive).
 * - Optionally pin a starting passage or film scene.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookClubSetupDialog(
    onDismiss: () -> Unit,
    onStartCustomClub: (BookClubSetupRequest) -> Unit,
    existingConversations: List<Conversation> = emptyList(),
    autocompleteSuggestions: List<WorkAutocompleteSuggestion> = emptyList(),
    isSearchingAutocomplete: Boolean = false,
    onSearchAutocomplete: (String, WorkType) -> Unit = { _, _ -> },
    onClearAutocomplete: () -> Unit = {},
    activeFigureSeatSearchIndex: Int? = null,
    figureAutocompleteSuggestions: List<CreatorResearchProfile> = emptyList(),
    isSearchingFigureAutocomplete: Boolean = false,
    onSearchFigureAutocomplete: (Int, String) -> Unit = { _, _ -> },
    onClearFigureAutocomplete: () -> Unit = {},
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current

    val archiveBooks = remember(existingConversations) {
        existingConversations
            .map { it.work }
            .filter { it.workType == WorkType.BOOK }
            .distinctBy { it.disambiguationKey }
    }
    val archiveMovies = remember(existingConversations) {
        existingConversations
            .map { it.work }
            .filter { it.workType == WorkType.MOVIE }
            .distinctBy { it.disambiguationKey }
    }
    val archiveFigures = remember(existingConversations) {
        existingConversations
            .flatMap { conv ->
                if (conv.isBookClub) conv.clubParticipants else listOf(conv.creator)
            }
            .distinctBy { it.name.trim().lowercase() }
    }

    var selectedWorkType by rememberSaveable { mutableStateOf(WorkType.BOOK) }
    var useArchiveWork by rememberSaveable { mutableStateOf(false) }
    var selectedArchiveWorkKey by rememberSaveable { mutableStateOf("") }
    var customWorkTitle by rememberSaveable { mutableStateOf("") }
    var customWorkCreator by rememberSaveable { mutableStateOf("") }
    var customWorkIsbn by rememberSaveable { mutableStateOf("") }
    var customWorkCoverUrl by rememberSaveable { mutableStateOf("") }

    var seat1Name by rememberSaveable { mutableStateOf("") }
    var seat1Gender by rememberSaveable { mutableStateOf(VoiceGender.MALE) }
    var seat1GenderManual by rememberSaveable { mutableStateOf(false) }
    var seat1Profile by remember { mutableStateOf<CreatorResearchProfile?>(null) }
    var seat2Name by rememberSaveable { mutableStateOf("") }
    var seat2Gender by rememberSaveable { mutableStateOf(VoiceGender.MALE) }
    var seat2GenderManual by rememberSaveable { mutableStateOf(false) }
    var seat2Profile by remember { mutableStateOf<CreatorResearchProfile?>(null) }
    var seat3Name by rememberSaveable { mutableStateOf("") }
    var seat3Gender by rememberSaveable { mutableStateOf(VoiceGender.FEMALE) }
    var seat3GenderManual by rememberSaveable { mutableStateOf(false) }
    var seat3Profile by remember { mutableStateOf<CreatorResearchProfile?>(null) }

    var showOptionalPassage by rememberSaveable { mutableStateOf(false) }
    var sectionOrScene by rememberSaveable { mutableStateOf("") }
    var pageOrTimestamp by rememberSaveable { mutableStateOf("") }
    var excerptOrPlotline by rememberSaveable { mutableStateOf("") }

    var lastLaunchKey by remember { mutableStateOf<String?>(null) }
    var lastLaunchUptimeMs by remember { mutableLongStateOf(0L) }
    val guardSalonLaunch: (String, () -> Unit) -> Unit = { launchKey, action ->
        val now = SystemClock.uptimeMillis()
        if (launchKey != lastLaunchKey || now - lastLaunchUptimeMs >= 600L) {
            lastLaunchKey = launchKey
            lastLaunchUptimeMs = now
            action()
        }
    }

    val availableArchiveWorks = if (selectedWorkType == WorkType.BOOK) archiveBooks else archiveMovies
    val selectedArchiveWork = remember(selectedArchiveWorkKey, availableArchiveWorks) {
        availableArchiveWorks.firstOrNull { it.disambiguationKey == selectedArchiveWorkKey }
            ?: availableArchiveWorks.firstOrNull()
    }
    val effectiveUseArchiveWork = useArchiveWork && selectedArchiveWork != null

    data class SeatEntry(
        val name: String,
        val gender: VoiceGender,
        val isGenderManual: Boolean,
        val researchedProfile: CreatorResearchProfile?,
    )

    val rawSeatEntries = listOf(
        SeatEntry(seat1Name.trim(), seat1Gender, seat1GenderManual, seat1Profile),
        SeatEntry(seat2Name.trim(), seat2Gender, seat2GenderManual, seat2Profile),
        SeatEntry(seat3Name.trim(), seat3Gender, seat3GenderManual, seat3Profile),
    ).filter { it.name.isNotEmpty() }

    val distinctSeatEntries = rawSeatEntries.distinctBy { it.name.lowercase() }
    val hasDuplicateFigureName = rawSeatEntries.size != distinctSeatEntries.size

    val hasValidWork = if (effectiveUseArchiveWork) {
        true
    } else {
        customWorkTitle.trim().isNotEmpty()
    }
    val canStartCustom = distinctSeatEntries.size in 2..3 && !hasDuplicateFigureName && hasValidWork

    val passageChevronRotation by animateFloatAsState(
        targetValue = if (showOptionalPassage) 180f else 0f,
        animationSpec = MemoriesMotion.floatSpec(reducedMotion),
        label = "BookClubPassageChevron",
    )

    fun toggleArchiveFigure(figure: CreatorPersona) {
        val targetLower = figure.name.trim().lowercase()
        when {
            seat1Name.trim().lowercase() == targetLower -> {
                seat1Name = ""
                seat1GenderManual = false
                seat1Profile = null
            }
            seat2Name.trim().lowercase() == targetLower -> {
                seat2Name = ""
                seat2GenderManual = false
                seat2Profile = null
            }
            seat3Name.trim().lowercase() == targetLower -> {
                seat3Name = ""
                seat3GenderManual = false
                seat3Profile = null
            }
            seat1Name.isBlank() -> {
                seat1Name = figure.name
                seat1Gender = figure.defaultVoiceProfile.voiceGender
                seat1GenderManual = true
                seat1Profile = null
            }
            seat2Name.isBlank() -> {
                seat2Name = figure.name
                seat2Gender = figure.defaultVoiceProfile.voiceGender
                seat2GenderManual = true
                seat2Profile = null
            }
            seat3Name.isBlank() -> {
                seat3Name = figure.name
                seat3Gender = figure.defaultVoiceProfile.voiceGender
                seat3GenderManual = true
                seat3Profile = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 520.dp),
        title = {
            Text(
                text = "Historical Figures Book Club",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Text(
                    text = "Convene 2–3 historical figures around any book or film. Each speaks strictly from their own primary sources in a distinct locked Gemini voice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Step 1: Work Medium & Selection
                Text(
                    text = "1 · WORK FOR DISCUSSION",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val booksActive = selectedWorkType == WorkType.BOOK
                    FilterChip(
                        selected = booksActive,
                        onClick = {
                            if (!booksActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedWorkType = WorkType.BOOK
                                if (archiveBooks.isEmpty()) useArchiveWork = false
                                archiveBooks.firstOrNull()?.let { selectedArchiveWorkKey = it.disambiguationKey }
                                onClearAutocomplete()
                                if (!useArchiveWork && customWorkTitle.trim().length >= 2) {
                                    onSearchAutocomplete(customWorkTitle, WorkType.BOOK)
                                }
                            }
                        },
                        label = { Text("Book") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.AutoStories,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            iconColor = extended.bookAccent,
                            selectedContainerColor = extended.bookContainer,
                            selectedLabelColor = extended.onBookContainer,
                            selectedLeadingIconColor = extended.onBookContainer,
                        ),
                    )
                    val filmsActive = selectedWorkType == WorkType.MOVIE
                    FilterChip(
                        selected = filmsActive,
                        onClick = {
                            if (!filmsActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedWorkType = WorkType.MOVIE
                                if (archiveMovies.isEmpty()) useArchiveWork = false
                                archiveMovies.firstOrNull()?.let { selectedArchiveWorkKey = it.disambiguationKey }
                                onClearAutocomplete()
                                if (!useArchiveWork && customWorkTitle.trim().length >= 2) {
                                    onSearchAutocomplete(customWorkTitle, WorkType.MOVIE)
                                }
                            }
                        },
                        label = { Text("Film") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            iconColor = extended.movieAccent,
                            selectedContainerColor = extended.movieContainer,
                            selectedLabelColor = extended.onMovieContainer,
                            selectedLeadingIconColor = extended.onMovieContainer,
                        ),
                    )
                    if (availableArchiveWorks.isNotEmpty()) {
                        FilterChip(
                            selected = effectiveUseArchiveWork,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                useArchiveWork = !effectiveUseArchiveWork
                                if (useArchiveWork && selectedArchiveWorkKey.isBlank()) {
                                    availableArchiveWorks.firstOrNull()?.let {
                                        selectedArchiveWorkKey = it.disambiguationKey
                                    }
                                }
                            },
                            label = { Text("Archive") },
                        )
                    }
                }

                if (effectiveUseArchiveWork) {
                    val activeArchiveWork = selectedArchiveWork!!
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        availableArchiveWorks.forEach { work ->
                            val isSelected = work.disambiguationKey == activeArchiveWork.disambiguationKey
                            val workAccent = if (work.workType == WorkType.BOOK) {
                                extended.bookAccent
                            } else {
                                extended.movieAccent
                            }
                            val workContainer = if (work.workType == WorkType.BOOK) {
                                extended.bookContainer
                            } else {
                                extended.movieContainer
                            }
                            val bg by animateColorAsState(
                                targetValue = if (isSelected) workContainer else MaterialTheme.colorScheme.surface,
                                animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                                label = "ClubArchiveWorkBg",
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (isSelected) workAccent else MaterialTheme.colorScheme.outlineVariant,
                                animationSpec = MemoriesMotion.colorSpec(reducedMotion),
                                label = "ClubArchiveWorkBorder",
                            )
                            Surface(
                                modifier = Modifier
                                    .width(194.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedArchiveWorkKey = work.disambiguationKey
                                    },
                                shape = RoundedCornerShape(11.dp),
                                color = bg,
                                border = BorderStroke(if (isSelected) 1.25.dp else 0.75.dp, borderColor),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = work.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(work.creatorName)
                                            if (work.isTranslation) {
                                                append(" · Tr. ${work.translatorName}")
                                            } else if (work.yearOrEra.isNotBlank()) {
                                                append(" · ${work.yearOrEra}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (work.formattedIsbn.isNotBlank()) {
                                        Text(
                                            text = "ISBN ${work.formattedIsbn}",
                                            style = MemoriesTextStyles.monoMetadata.copy(fontSize = 10.sp),
                                            color = workAccent,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = customWorkTitle,
                        onValueChange = { nextTitle ->
                            customWorkTitle = nextTitle
                            onSearchAutocomplete(nextTitle, selectedWorkType)
                        },
                        label = { Text(if (selectedWorkType == WorkType.BOOK) "Book Title *" else "Film Title *") },
                        placeholder = {
                            Text(if (selectedWorkType == WorkType.BOOK) "e.g. The Republic" else "e.g. Citizen Kane")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    WorkAutocompleteSuggestionsPanel(
                        suggestions = autocompleteSuggestions,
                        isSearching = isSearchingAutocomplete,
                        workType = selectedWorkType,
                        onSelect = { suggestion ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            customWorkTitle = suggestion.title
                            if (suggestion.creatorName.isNotBlank()) {
                                customWorkCreator = suggestion.creatorName
                            }
                            if (selectedWorkType == WorkType.BOOK && suggestion.formattedIsbn.isNotBlank()) {
                                customWorkIsbn = suggestion.formattedIsbn
                            }
                            if (suggestion.coverImageUrl.isNotBlank()) {
                                customWorkCoverUrl = suggestion.coverImageUrl
                            }
                            onClearAutocomplete()
                        },
                    )
                    OutlinedTextField(
                        value = customWorkCreator,
                        onValueChange = { customWorkCreator = it },
                        label = { Text(if (selectedWorkType == WorkType.BOOK) "Author (optional)" else "Director (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (selectedWorkType == WorkType.BOOK) {
                        OutlinedTextField(
                            value = customWorkIsbn,
                            onValueChange = { customWorkIsbn = it },
                            label = { Text("ISBN (optional)") },
                            placeholder = { Text("978-0-14-045511-3") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Step 2: Seat 2–3 Historical Figures
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "2 · SEAT 2–3 FIGURES",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val ready = distinctSeatEntries.size in 2..3 && !hasDuplicateFigureName
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (ready) extended.statusSuccessContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "${distinctSeatEntries.size} / 3 seated",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ready) extended.onStatusSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                if (archiveFigures.isNotEmpty()) {
                    Text(
                        text = "Quick-seat from your Archive",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val seatedNamesLower = setOf(
                            seat1Name.trim().lowercase(),
                            seat2Name.trim().lowercase(),
                            seat3Name.trim().lowercase(),
                        ).filter { it.isNotEmpty() }.toSet()
                        archiveFigures.forEach { figure ->
                            val isSeated = figure.name.trim().lowercase() in seatedNamesLower
                            FilterChip(
                                selected = isSeated,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    toggleArchiveFigure(figure)
                                },
                                label = { Text(figure.name) },
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = hasDuplicateFigureName,
                    enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                    exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = extended.voiceBrassContainer,
                        border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Enter 2–3 distinct historical figures to seat at the table.",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onVoiceBrassContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        )
                    }
                }

                BookClubFigureSeatInput(
                    seatIndex = 0,
                    label = "Seat 1 · Figure *",
                    placeholder = "e.g. Aristotle",
                    name = seat1Name,
                    onNameChange = { next ->
                        seat1Name = next
                        seat1Profile = null
                        onSearchFigureAutocomplete(0, next)
                    },
                    gender = seat1Gender,
                    onGenderChange = {
                        seat1Gender = it
                        seat1GenderManual = true
                    },
                    researchedProfile = seat1Profile,
                    autocompleteSuggestions = if (activeFigureSeatSearchIndex == 0) figureAutocompleteSuggestions else emptyList(),
                    isSearchingAutocomplete = activeFigureSeatSearchIndex == 0 && isSearchingFigureAutocomplete,
                    onSelectSuggestion = { profile ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seat1Name = profile.name
                        profile.voiceGender?.let {
                            seat1Gender = it
                            seat1GenderManual = false
                        }
                        seat1Profile = profile
                        onClearFigureAutocomplete()
                    },
                )
                BookClubFigureSeatInput(
                    seatIndex = 1,
                    label = "Seat 2 · Figure *",
                    placeholder = "e.g. Hannah Arendt",
                    name = seat2Name,
                    onNameChange = { next ->
                        seat2Name = next
                        seat2Profile = null
                        onSearchFigureAutocomplete(1, next)
                    },
                    gender = seat2Gender,
                    onGenderChange = {
                        seat2Gender = it
                        seat2GenderManual = true
                    },
                    researchedProfile = seat2Profile,
                    autocompleteSuggestions = if (activeFigureSeatSearchIndex == 1) figureAutocompleteSuggestions else emptyList(),
                    isSearchingAutocomplete = activeFigureSeatSearchIndex == 1 && isSearchingFigureAutocomplete,
                    onSelectSuggestion = { profile ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seat2Name = profile.name
                        profile.voiceGender?.let {
                            seat2Gender = it
                            seat2GenderManual = false
                        }
                        seat2Profile = profile
                        onClearFigureAutocomplete()
                    },
                )
                BookClubFigureSeatInput(
                    seatIndex = 2,
                    label = "Seat 3 · Optional",
                    placeholder = "e.g. Michel de Montaigne",
                    name = seat3Name,
                    onNameChange = { next ->
                        seat3Name = next
                        seat3Profile = null
                        onSearchFigureAutocomplete(2, next)
                    },
                    gender = seat3Gender,
                    onGenderChange = {
                        seat3Gender = it
                        seat3GenderManual = true
                    },
                    researchedProfile = seat3Profile,
                    autocompleteSuggestions = if (activeFigureSeatSearchIndex == 2) figureAutocompleteSuggestions else emptyList(),
                    isSearchingAutocomplete = activeFigureSeatSearchIndex == 2 && isSearchingFigureAutocomplete,
                    onSelectSuggestion = { profile ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seat3Name = profile.name
                        profile.voiceGender?.let {
                            seat3Gender = it
                            seat3GenderManual = false
                        }
                        seat3Profile = profile
                        onClearFigureAutocomplete()
                    },
                )

                // Step 3: Optional Starting Passage / Scene
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics {
                            stateDescription = if (showOptionalPassage) "Expanded" else "Collapsed"
                        }
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showOptionalPassage = !showOptionalPassage
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (selectedWorkType == WorkType.BOOK) {
                                "Starting Passage (Optional)"
                            } else {
                                "Starting Scene (Optional)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = passageChevronRotation },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showOptionalPassage,
                    enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                    exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = sectionOrScene,
                            onValueChange = { sectionOrScene = it },
                            label = { Text(if (selectedWorkType == WorkType.BOOK) "Chapter / Section" else "Scene / Act") },
                            placeholder = { Text(selectedWorkType.sectionPlaceholder) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = pageOrTimestamp,
                            onValueChange = { pageOrTimestamp = it },
                            label = { Text(if (selectedWorkType == WorkType.BOOK) "Page" else "Timestamp") },
                            placeholder = { Text(selectedWorkType.positionPlaceholder) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = excerptOrPlotline,
                            onValueChange = { excerptOrPlotline = it },
                            label = { Text(if (selectedWorkType == WorkType.BOOK) "Passage Quote" else "Scene / Plotline") },
                            placeholder = { Text(selectedWorkType.excerptPlaceholder) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosenWork = if (effectiveUseArchiveWork) {
                        selectedArchiveWork!!
                    } else {
                        val (_, customWork) = CuratedCatalog.createCustomCreatorAndWork(
                            workType = selectedWorkType,
                            creatorName = customWorkCreator.trim(),
                            workTitle = customWorkTitle.trim(),
                            isbn = customWorkIsbn.trim(),
                            coverImageUrl = customWorkCoverUrl.trim(),
                        )
                        customWork
                    }
                    val archiveFigureByLowerName = archiveFigures.associateBy { it.name.trim().lowercase() }
                    val manualGenderIds = mutableSetOf<String>()
                    val participants = distinctSeatEntries.map { seat ->
                        val profile = seat.researchedProfile
                        val resolved = if (profile != null) {
                            CuratedCatalog.createCustomHistoricalFigure(
                                name = profile.name.ifBlank { seat.name },
                                eraAndOrigin = profile.eraAndOrigin,
                                lifespan = profile.lifespan,
                                shortBio = profile.shortBio,
                                intellectualStyle = profile.intellectualStyle,
                                nativeLanguages = listOfNotNull(profile.nativeLanguage.takeIf { it.isNotBlank() }),
                                primarySources = profile.primarySources,
                                accentLabel = profile.accentHint,
                                workType = selectedWorkType,
                                voiceGender = if (seat.isGenderManual) {
                                    seat.gender
                                } else {
                                    profile.voiceGender ?: seat.gender
                                },
                            )
                        } else {
                            archiveFigureByLowerName[seat.name.lowercase()]
                                ?: CuratedCatalog.createCustomHistoricalFigure(
                                    name = seat.name,
                                    workType = selectedWorkType,
                                    voiceGender = seat.gender,
                                )
                        }
                        if (seat.isGenderManual) manualGenderIds += resolved.id
                        resolved
                    }
                    val launchKey = "custom:${chosenWork.disambiguationKey}:${participants.joinToString(",") { it.id }}"
                    guardSalonLaunch(launchKey) {
                        val initialRef = ContextReference(
                            workType = chosenWork.workType,
                            workTitle = chosenWork.title,
                            sectionOrScene = sectionOrScene.trim(),
                            pageOrTimestamp = pageOrTimestamp.trim(),
                            excerptOrPlotline = excerptOrPlotline.trim(),
                        ).takeUnless { it.isEmpty }
                        onStartCustomClub(
                            BookClubSetupRequest(
                                work = chosenWork,
                                participants = participants,
                                title = chosenWork.title,
                                initialReference = initialRef,
                                manuallySelectedGenderParticipantIds = manualGenderIds,
                            ),
                        )
                    }
                },
                enabled = canStartCustom,
            ) {
                Text("Start Book Club")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun BookClubFigureSeatInput(
    seatIndex: Int,
    label: String,
    placeholder: String,
    name: String,
    onNameChange: (String) -> Unit,
    gender: VoiceGender,
    onGenderChange: (VoiceGender) -> Unit,
    researchedProfile: CreatorResearchProfile? = null,
    autocompleteSuggestions: List<CreatorResearchProfile> = emptyList(),
    isSearchingAutocomplete: Boolean = false,
    onSelectSuggestion: (CreatorResearchProfile) -> Unit = {},
) {
    val palette = bookClubSeatColors(seatIndex)
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    AnimatedVisibility(
        visible = isSearchingAutocomplete || autocompleteSuggestions.isNotEmpty(),
        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(11.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isSearchingAutocomplete && autocompleteSuggestions.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent,
                        )
                        Text(
                            text = "Searching historical figures…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                autocompleteSuggestions.take(5).forEachIndexed { idx, suggestion ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelectSuggestion(suggestion) }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = buildString {
                                    append(suggestion.name)
                                    if (suggestion.lifespan.isNotBlank()) {
                                        append(" (${suggestion.lifespan})")
                                    }
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                suggestion.shortBio.trimEnd('.').takeIf { it.isNotBlank() }
                                    ?: suggestion.eraAndOrigin.takeIf { it.isNotBlank() },
                                suggestion.voiceGender?.let { if (it == VoiceGender.FEMALE) "Female" else "Male" },
                            ).joinToString(" · ")
                            if (meta.isNotEmpty()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (researchedProfile != null) {
        val summary = listOfNotNull(
            researchedProfile.voiceGender?.let { if (it == VoiceGender.FEMALE) "Female voice" else "Male voice" },
            researchedProfile.shortBio.trimEnd('.').takeIf { it.isNotBlank() }
                ?: researchedProfile.eraAndOrigin.takeIf { it.isNotBlank() },
            researchedProfile.accentHint.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (summary.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = extended.statusSuccessContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Auto-populated · $summary",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.onStatusSuccessContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Seat ${seatIndex + 1} voice:",
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent,
        )
        FilterChip(
            selected = gender == VoiceGender.MALE,
            onClick = {
                if (gender != VoiceGender.MALE) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGenderChange(VoiceGender.MALE)
                }
            },
            label = { Text("Male") },
        )
        FilterChip(
            selected = gender == VoiceGender.FEMALE,
            onClick = {
                if (gender != VoiceGender.FEMALE) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGenderChange(VoiceGender.FEMALE)
                }
            },
            label = { Text("Female") },
        )
    }
}

private val WORK_FALLBACK_SWATCHES_LIGHT: List<Color> = listOf(
    Color(0xFFB35337), // Terracotta
    Color(0xFF426A5A), // Forest Sage
    Color(0xFF3E5C76), // Cinema Slate
    Color(0xFF9C7133), // Burnished Ochre
    Color(0xFF7B3F52), // Burgundy Plum
    Color(0xFF2F6F73), // Deep Teal
    Color(0xFF8C5A3C), // Dusty Cedar
    Color(0xFF535D8A), // Indigo Dusk
    Color(0xFF6B7042), // Olive Moss
    Color(0xFFA05B45), // Copper Clay
)

private val WORK_FALLBACK_SWATCHES_DARK: List<Color> = listOf(
    Color(0xFFC76B4E), // Warm Terracotta
    Color(0xFF578673), // Soft Sage
    Color(0xFF567996), // Muted Slate
    Color(0xFFB88944), // Warm Ochre
    Color(0xFF99576B), // Soft Plum
    Color(0xFF46898D), // Dusk Teal
    Color(0xFFA67050), // Warm Cedar
    Color(0xFF6B76A8), // Soft Indigo
    Color(0xFF828856), // Warm Olive
    Color(0xFFBC745C), // Burnished Copper
)

internal fun signatureColorForWork(work: WorkContext, darkTheme: Boolean): Color {
    val palette = if (darkTheme) WORK_FALLBACK_SWATCHES_DARK else WORK_FALLBACK_SWATCHES_LIGHT
    val hash = abs(work.disambiguationKey.hashCode())
    return palette[hash % palette.size]
}

/**
 * Crisp right-edge visual preview (`[      |**]`) for Archive and Book Club cards so users can
 * immediately identify each chat at a glance.
 *
 * - Fetches the real book cover or film poster from reliable public sources (Open Library Covers,
 *   Google Books, Wikipedia / Wikimedia Commons) via [LocalCoverImageLoader] — NEVER generates art.
 * - When no reliable cover image is available (offline, 404, or custom work without cover),
 *   cleanly renders a deterministic signature colour for the work.
 * - Smoothly blends the left edge into [surfaceColor] while keeping the right side vivid and clear.
 */
@Composable
internal fun WorkCardTitlePreview(
    work: WorkContext,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
) {
    val coverLoader = LocalCoverImageLoader.current
    val coverUrl = remember(work.coverImageUrl, work.isbn, work.workType) {
        work.effectiveCoverImageUrl()
    }
    var coverBitmap by remember(coverUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(coverUrl, coverLoader) {
        if (coverUrl.isBlank()) {
            coverBitmap = null
            return@LaunchedEffect
        }
        val bytes = coverLoader.loadCoverBytes(coverUrl)
        coverBitmap = if (bytes != null && bytes.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                runCatching {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        } else {
            null
        }
    }

    val isDark = MaterialTheme.colorScheme.background.red < 0.25f
    val fallbackSwatch = remember(work.disambiguationKey, isDark) {
        signatureColorForWork(work, darkTheme = isDark)
    }

    Box(
        modifier = modifier.clearAndSetSemantics {},
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.35f)
                .clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            val loaded = coverBitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.90f,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                // Reliable image unavailable: clean deterministic signature color (no generated art)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(fallbackSwatch.copy(alpha = if (isDark) 0.62f else 0.72f)),
                )
            }

            // Crisp left-edge blend into card surface so text stays effortless to read while the
            // right side stays vivid and instantly recognizable
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to surfaceColor,
                            0.22f to surfaceColor.copy(alpha = 0.56f),
                            0.52f to Color.Transparent,
                        ),
                    ),
            )
        }
    }
}

/**
 * Inline keyless autocomplete suggestion dropdown rendered below the Book/Movie title input
 * in [CustomWorkDialog] and [BookClubSetupDialog].
 */
@Composable
private fun WorkAutocompleteSuggestionsPanel(
    suggestions: List<WorkAutocompleteSuggestion>,
    isSearching: Boolean,
    workType: WorkType,
    onSelect: (WorkAutocompleteSuggestion) -> Unit,
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val visibleSuggestions = remember(suggestions, workType) {
        suggestions.filter { it.workType == workType }.take(5)
    }
    val accent = if (workType == WorkType.BOOK) extended.bookAccent else extended.movieAccent

    AnimatedVisibility(
        visible = isSearching || visibleSuggestions.isNotEmpty(),
        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(11.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isSearching && visibleSuggestions.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = accent,
                        )
                        Text(
                            text = if (workType == WorkType.BOOK) "Searching books…" else "Searching films…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                visibleSuggestions.forEachIndexed { index, suggestion ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelect(suggestion) }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (workType == WorkType.BOOK) Icons.Outlined.AutoStories else Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = buildString {
                                    append(suggestion.title)
                                    if (suggestion.yearOrEra.isNotBlank()) {
                                        append(" (${suggestion.yearOrEra})")
                                    }
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val detail = listOfNotNull(
                                suggestion.creatorName.takeIf { it.isNotBlank() },
                                suggestion.formattedIsbn.takeIf { it.isNotBlank() }?.let { "ISBN $it" },
                            ).joinToString(" · ")
                            if (detail.isNotEmpty()) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
