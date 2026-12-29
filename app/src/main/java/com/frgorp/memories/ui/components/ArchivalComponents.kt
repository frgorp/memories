package com.frgorp.memories.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.AuthUser
import com.frgorp.memories.model.GeminiVoiceCatalog
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkType
import com.frgorp.memories.ui.CustomWorkRequest
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme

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
            style = MemoriesTextStyles.monoMetadata,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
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
    lockedTranslatorVoiceProfile: VoiceProfile? = null,
    translatorName: String = "",
    formattedIsbn: String = "",
) {
    val extended = MemoriesTheme.extendedColors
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                VoiceLockSection(
                    heading = if (lockedTranslatorVoiceProfile != null) {
                        "AUTHOR VOICE · $creatorName (ORIGINAL TEXT)"
                    } else {
                        "LOCKED VOICE · $creatorName"
                    },
                    accentColor = extended.bookAccent,
                    voiceProfile = voiceProfile,
                )
                if (lockedTranslatorVoiceProfile != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = heading.uppercase(),
            style = MemoriesTextStyles.archivalOverline,
            color = accentColor,
        )
        VoiceMetadataRow("Base Prebuilt Voice", "${voiceProfile.prebuiltVoiceName} (${voiceProfile.voiceGender.apiValue})")
        if (!voiceProfile.designedVoiceId.isNullOrBlank()) {
            val status = if (voiceProfile.isDesignedVoiceExpired()) "Expired (falls back to base)" else "Active"
            VoiceMetadataRow("Prompted 3.8 Voice ID", "${voiceProfile.designedVoiceId} · $status")
        }
        VoiceMetadataRow("Accent Style", "${voiceProfile.accentPolicy.displayName} · ${voiceProfile.accentIntensity.displayName}")
        VoiceMetadataRow("Cadence Label", voiceProfile.accentLabel)
        VoiceMetadataRow("Sticky TTS Model", voiceProfile.ttsModel)
        VoiceMetadataRow("Language / Seed", "${voiceProfile.languageCode} · #${voiceProfile.voiceSeed}")
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "LOCKED ACCENT DIRECTIVE",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = voiceProfile.accentDirective,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun VoiceMetadataRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MemoriesTextStyles.archivalOverline,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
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
    val (label, bg, fg, icon) = when {
        !isFirebaseConfigured || syncStatus is SyncStatus.Disabled -> StatusVisual(
            label = "Not Configured",
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Outlined.CloudOff,
        )
        syncStatus is SyncStatus.Syncing -> StatusVisual(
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

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
            )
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
 * Modal dialog for creating any custom Book+Author or Movie+Director conversation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomWorkDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onCreate: (CustomWorkRequest) -> Unit,
) {
    var workType by remember { mutableStateOf(WorkType.BOOK) }
    var workTitle by remember { mutableStateOf("") }
    var creatorName by remember { mutableStateOf("") }
    var eraAndOrigin by remember { mutableStateOf("") }
    var yearOrEra by remember { mutableStateOf("") }
    var primarySourcesRaw by remember { mutableStateOf("") }
    var isbn by remember { mutableStateOf("") }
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
                    FilterChip(
                        selected = workType == WorkType.BOOK,
                        onClick = { workType = WorkType.BOOK },
                        label = { Text("Book · Author") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.AutoStories,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                    FilterChip(
                        selected = workType == WorkType.MOVIE,
                        onClick = { workType = WorkType.MOVIE },
                        label = { Text("Movie · Director") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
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

                if (workType == WorkType.BOOK) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "ISBN & TRANSLATION EDITION (OPTIONAL)",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val trimmedIsbn = isbn.trim()
                    val isbnValid = trimmedIsbn.isNotEmpty() && IsbnUtils.isValidIsbn(trimmedIsbn)
                    OutlinedTextField(
                        value = isbn,
                        onValueChange = { isbn = it },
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
                        modifier = Modifier.fillMaxWidth(),
                    )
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
                    if (translatorName.isNotBlank()) {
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
                            onClick = { selectedVoiceName = voice.name },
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "STARTING ${workType.referenceUnitLabel.uppercase()} (OPTIONAL)",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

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
