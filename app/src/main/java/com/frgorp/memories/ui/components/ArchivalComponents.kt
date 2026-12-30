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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.GeminiVoiceCatalog
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.CustomWorkRequest
import com.frgorp.memories.ui.IsbnLookupUiState
import com.frgorp.memories.ui.NoteDraftRequest
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme
import com.frgorp.memories.ui.theme.archivalPressScale
import kotlin.math.PI
import kotlin.math.sin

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

    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        ),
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
 * Modal dialog inspecting the immutable per-conversation [VoiceProfile] lock
 * (and, for translated books, the distinct locked [lockedTranslatorVoiceProfile]).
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
    formattedIsbn: String = "",
) {
    val extended = MemoriesTheme.extendedColors
    val creatorAccent = if (workType == WorkType.BOOK) extended.bookAccent else extended.movieAccent
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.RecordVoiceOver,
                contentDescription = null,
                tint = extended.voiceBrass,
            )
        },
        title = {
            Text(
                text = if (lockedTranslatorVoiceProfile != null) {
                    "Locked Conversation Voices"
                } else {
                    "Locked Conversation Voice"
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
                    text = if (lockedTranslatorVoiceProfile != null) {
                        "Both speakers have distinct, immutable voices locked for $workTitle so $creatorName and $translatorName remain acoustically consistent on every turn."
                    } else {
                        "To preserve acoustic and accent consistency for $creatorName ($workTitle), this voice profile was locked when the conversation began and is sent identically on every spoken turn."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VoiceLockSection(
                    heading = if (lockedTranslatorVoiceProfile != null) {
                        "AUTHOR VOICE · $creatorName (ORIGINAL TEXT)"
                    } else {
                        "${workType.creatorRoleLabel.uppercase()} VOICE · $creatorName"
                    },
                    accentColor = creatorAccent,
                    voiceProfile = voiceProfile,
                )
                if (lockedTranslatorVoiceProfile != null) {
                    val isbnLabel = formattedIsbn.takeIf { it.isNotBlank() }?.let { " · ISBN $it" }.orEmpty()
                    VoiceLockSection(
                        heading = "TRANSLATOR VOICE · ${translatorName.ifBlank { "Edition Translator" }}$isbnLabel",
                        accentColor = extended.translatorAccent,
                        voiceProfile = lockedTranslatorVoiceProfile,
                    )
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
            .then(if (onOpenDisclosure != null) Modifier.clickable(onClick = onOpenDisclosure) else Modifier),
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
    initialIsbn: String = "",
    isbnLookupState: IsbnLookupUiState = IsbnLookupUiState.Idle,
    onLookupIsbn: (String) -> Unit = {},
    onClearLookup: () -> Unit = {},
) {
    var workType by remember { mutableStateOf(WorkType.BOOK) }
    var workTitle by remember { mutableStateOf("") }
    var creatorName by remember { mutableStateOf("") }
    var eraAndOrigin by remember { mutableStateOf("") }
    var yearOrEra by remember { mutableStateOf("") }
    var primarySourcesRaw by remember { mutableStateOf("") }
    var isbn by remember(initialIsbn) { mutableStateOf(initialIsbn) }
    var editionLabel by remember { mutableStateOf("") }
    var originalLanguage by remember { mutableStateOf("") }
    var translatorName by remember { mutableStateOf("") }
    var translatorNotes by remember { mutableStateOf("") }
    var voiceGender by remember { mutableStateOf(VoiceGender.MALE) }
    var selectedVoiceName by remember { mutableStateOf(GeminiVoiceCatalog.defaultForGender(VoiceGender.MALE).name) }
    var accentHint by remember { mutableStateOf("") }
    var initialSection by remember { mutableStateOf("") }
    var initialPosition by remember { mutableStateOf("") }
    var initialExcerpt by remember { mutableStateOf("") }
    var responseLanguageOverride by remember { mutableStateOf<ResponseLanguageMode?>(null) }
    var showStartingReference by remember { mutableStateOf(false) }
    var showIsbnScanner by remember { mutableStateOf(false) }
    var lastAppliedLookupKey by remember { mutableStateOf<String?>(null) }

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
        if (meta.formattedAuthors.isNotBlank()) {
            creatorName = meta.formattedAuthors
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
                            if (!bookSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            workType = WorkType.BOOK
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
                            if (!movieSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            workType = WorkType.MOVIE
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
                    onValueChange = { workTitle = it },
                    label = { Text(if (workType == WorkType.BOOK) "Book Title *" else "Movie Title *") },
                    placeholder = {
                        Text(if (workType == WorkType.BOOK) "e.g. Invisible Cities" else "e.g. Mulholland Drive")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = creatorName,
                    onValueChange = { creatorName = it },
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
                                            modifier = Modifier.height(34.dp),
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
                            label = { Text("Translator Name (enables side-by-side Translator mode)") },
                            placeholder = { Text("e.g. Gregory Hays") },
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = voiceGender == VoiceGender.MALE,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                contentDescription = "Toggle starting ${workType.referenceUnitLabel.lowercase()}",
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
                            voiceGender = voiceGender,
                            preferredVoiceName = selectedVoiceName,
                            accentHint = accentHint,
                            initialSectionOrScene = initialSection,
                            initialPageOrTimestamp = initialPosition,
                            initialExcerptOrPlotline = initialExcerpt,
                            responseLanguageOverride = responseLanguageOverride,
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

    var workType by remember(initial) { mutableStateOf(initial?.workType ?: WorkType.BOOK) }
    var workTitle by remember(initial) { mutableStateOf(initial?.reference?.workTitle.orEmpty()) }
    var creatorName by remember(initial) { mutableStateOf(initial?.creatorName.orEmpty()) }
    var isbn by remember(initial) { mutableStateOf(initial?.isbn?.let(IsbnUtils::formatIsbnDisplay).orEmpty()) }
    var sectionOrScene by remember(initial) { mutableStateOf(initial?.reference?.sectionOrScene.orEmpty()) }
    var pageOrTimestamp by remember(initial) { mutableStateOf(initial?.reference?.pageOrTimestamp.orEmpty()) }
    var excerptOrPlotline by remember(initial) { mutableStateOf(initial?.reference?.excerptOrPlotline.orEmpty()) }
    var personalReflection by remember(initial) { mutableStateOf(initial?.reference?.readerQuestionContext.orEmpty()) }
    var showScanner by remember { mutableStateOf(false) }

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

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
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
            .archivalPressScale(interactionSource)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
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
