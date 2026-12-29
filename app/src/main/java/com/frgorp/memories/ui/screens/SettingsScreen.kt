package com.frgorp.memories.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.ui.MemoriesUiState
import com.frgorp.memories.ui.components.SyncStatusPill
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MemoriesTheme

/**
 * Stateless Settings screen covering BYOK Gemini API & Models, Voice & Accent defaults,
 * optional Firebase Cloud Sync, and the mandatory About Memories · AI Disclosure card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreenContent(
    state: MemoriesUiState,
    onSaveApiKey: (String) -> Unit,
    onSelectChatModel: (String) -> Unit,
    onSelectTtsModel: (String) -> Unit,
    onToggleStrictPrimarySource: (Boolean) -> Unit,
    onToggleShowCitations: (Boolean) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onSelectAccentPolicy: (AccentPolicy) -> Unit,
    onSelectAccentIntensity: (AccentIntensity) -> Unit,
    onTogglePromptedVoiceDesign: (Boolean) -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignInAnonymously: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onApplyFirebaseOverride: (FirebaseConfig?) -> Unit,
    onDismissAuthError: () -> Unit,
    onDismissInfoMessage: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val extended = MemoriesTheme.extendedColors
    val settings = state.settings

    var apiKeyDraft by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }

    var showFirebaseOverride by remember { mutableStateOf(false) }
    val existingOverride = settings.firebaseConfigOverride
    var fbApiKey by remember(existingOverride) { mutableStateOf(existingOverride?.apiKey.orEmpty()) }
    var fbProjectId by remember(existingOverride) { mutableStateOf(existingOverride?.projectId.orEmpty()) }
    var fbAppId by remember(existingOverride) { mutableStateOf(existingOverride?.appId.orEmpty()) }
    var fbWebClientId by remember(existingOverride) { mutableStateOf(existingOverride?.googleWebClientId.orEmpty()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Anchored Archival Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "PREFERENCES & PRIVACY",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Optional status toast
        if (!state.infoMessage.isNullOrBlank()) {
            item(key = "settings_info") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extended.statusSuccessContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.infoMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.onStatusSuccessContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissInfoMessage) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        // Card 1: Gemini API & Models
        item(key = "gemini_card") {
            SettingsCard(
                icon = Icons.Outlined.Key,
                title = "Gemini API & Models",
                subtitle = "Bring your own Gemini Developer API key",
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = extended.statusSuccessContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = extended.onStatusSuccessContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Stored locally only — never synced to Firebase",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onStatusSuccessContainer,
                        )
                    }
                }

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Gemini API Key (BYOK)") },
                    placeholder = { Text("AIza…") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = { onSaveApiKey(apiKeyDraft) },
                        enabled = apiKeyDraft.trim() != settings.geminiApiKey,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text("Save Locally")
                    }
                    if (settings.geminiApiKey.isNotBlank()) {
                        TextButton(
                            onClick = {
                                apiKeyDraft = ""
                                onSaveApiKey("")
                            },
                        ) {
                            Text("Clear Key")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "CHAT MODEL",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GeminiModels.CHAT_MODEL_OPTIONS.forEach { model ->
                        FilterChip(
                            selected = settings.chatModel == model,
                            onClick = { onSelectChatModel(model) },
                            label = { Text(model, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Text(
                    text = "GEMINI TTS MODEL",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GeminiModels.TTS_MODEL_OPTIONS.forEach { model ->
                        FilterChip(
                            selected = settings.ttsModel == model,
                            onClick = { onSelectTtsModel(model) },
                            label = { Text(model, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                SettingsSwitchRow(
                    title = "Strict Primary-Source Mode",
                    description = "Ground replies exclusively in primary texts, films, scripts & creator interviews—never forums or fan theories.",
                    checked = settings.strictPrimarySourceMode,
                    onCheckedChange = onToggleStrictPrimarySource,
                )
                SettingsSwitchRow(
                    title = "Show Primary-Source Citations",
                    description = "Display expandable source pills beneath each author or director response.",
                    checked = settings.showPrimarySourceCitations,
                    onCheckedChange = onToggleShowCitations,
                )
            }
        }

        // Card 2: Voice & Accent Defaults (for New Conversations)
        item(key = "voice_card") {
            SettingsCard(
                icon = Icons.Outlined.RecordVoiceOver,
                title = "Voice & Accent Defaults",
                subtitle = "Applied to new conversations",
            ) {
                SettingsSwitchRow(
                    title = "Auto-Speak Replies",
                    description = "Synthesize & play replies via Gemini TTS.",
                    checked = settings.autoSpeakReplies,
                    onCheckedChange = onToggleAutoSpeak,
                )

                Text(
                    text = "ACCENT POLICY",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AccentPolicy.entries.forEach { policy ->
                        val label = when (policy) {
                            AccentPolicy.HISTORICAL_AUTHENTIC -> "Authentic Historical"
                            AccentPolicy.SUBTLE_HINT -> "Subtle Regional"
                            AccentPolicy.NEUTRAL -> "Neutral"
                        }
                        FilterChip(
                            selected = settings.accentPolicy == policy,
                            onClick = { onSelectAccentPolicy(policy) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.height(30.dp),
                        )
                    }
                }

                Text(
                    text = "ACCENT INTENSITY",
                    style = MemoriesTextStyles.archivalOverline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val accentEnabled = settings.accentPolicy != AccentPolicy.NEUTRAL
                    AccentIntensity.entries.forEach { intensity ->
                        val label = if (intensity == AccentIntensity.EXPRESSIVE) "Immersive" else intensity.displayName
                        FilterChip(
                            selected = settings.accentIntensity == intensity,
                            enabled = accentEnabled,
                            onClick = { onSelectAccentIntensity(intensity) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.height(30.dp),
                        )
                    }
                }

                SettingsSwitchRow(
                    title = "Prompted Voice Design (Gemini 3.8)",
                    description = "Optional custom 3.8 voice on turn 1; falls back cleanly to base voice.",
                    checked = settings.usePromptedVoiceDesign,
                    onCheckedChange = onTogglePromptedVoiceDesign,
                )

                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = extended.voiceBrassContainer,
                    border = BorderStroke(0.75.dp, extended.voiceBrassBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 9.dp, vertical = 5.dp),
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
                            text = "Active conversations keep their locked voice & accent.",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.onVoiceBrassContainer,
                        )
                    }
                }
            }
        }

        // Card 3: Firebase Cloud Sync
        item(key = "firebase_card") {
            SettingsCard(
                icon = Icons.Outlined.CloudSync,
                title = "Firebase Cloud Sync",
                subtitle = "Optional cross-device archive & preference sync",
                headerTrailing = {
                    SyncStatusPill(
                        syncStatus = state.syncStatus,
                        authUser = state.authUser,
                        isFirebaseConfigured = state.isFirebaseConfigured,
                    )
                },
            ) {
                val user = state.authUser
                if (user != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PersonOutline,
                                contentDescription = null,
                                tint = extended.movieAccent,
                                modifier = Modifier.size(17.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName ?: user.email ?: if (user.isAnonymous) "Anonymous Archive Account" else "Signed-In Account",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = user.email ?: "UID ${user.uid.take(10)}… · Local Auth only",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FilledTonalButton(
                                onClick = onSyncNow,
                                enabled = !state.isAuthBusy && state.syncStatus !is SyncStatus.Syncing,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Text("Sync", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = onSignOut,
                                enabled = !state.isAuthBusy,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Text("Sign Out", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSignInWithGoogle,
                            enabled = state.isFirebaseConfigured && !state.isAuthBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text("Google Sign-In", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onSignInAnonymously,
                            enabled = state.isFirebaseConfigured && !state.isAuthBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text("Anonymous", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (!state.authError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.authError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onDismissAuthError) {
                                Text("Dismiss")
                            }
                        }
                    }
                }

                Text(
                    text = "Zero PII in users/{uid} · Local audio URIs stripped · Gemini API key never synced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Expandable Runtime Firebase Configuration Override
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFirebaseOverride = !showFirebaseOverride },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Runtime Firebase Configuration",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = state.effectiveFirebaseConfig.redactedSummary(),
                                    style = MemoriesTextStyles.monoMetadata,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = if (showFirebaseOverride) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = "Toggle Firebase configuration",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (showFirebaseOverride) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            OutlinedTextField(
                                value = fbApiKey,
                                onValueChange = { fbApiKey = it },
                                label = { Text("Firebase API Key") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = fbProjectId,
                                onValueChange = { fbProjectId = it },
                                label = { Text("Firebase Project ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = fbAppId,
                                onValueChange = { fbAppId = it },
                                label = { Text("Firebase App ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = fbWebClientId,
                                onValueChange = { fbWebClientId = it },
                                label = { Text("Google Web Client ID (for Google Sign-In)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        onApplyFirebaseOverride(
                                            FirebaseConfig(
                                                apiKey = fbApiKey,
                                                projectId = fbProjectId,
                                                appId = fbAppId,
                                                googleWebClientId = fbWebClientId,
                                            ),
                                        )
                                    },
                                    enabled = fbApiKey.isNotBlank() && fbProjectId.isNotBlank() && fbAppId.isNotBlank(),
                                ) {
                                    Text("Apply Override")
                                }
                                if (existingOverride != null) {
                                    TextButton(onClick = { onApplyFirebaseOverride(null) }) {
                                        Text("Use Build Defaults")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 4: Mandatory About Memories · AI Disclosure Card
        item(key = "ai_disclosure_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = extended.disclaimerContainer,
                border = BorderStroke(1.dp, extended.disclaimerBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = extended.voiceBrass,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = "TRANSPARENCY",
                                style = MemoriesTextStyles.archivalOverline,
                                color = extended.voiceBrass,
                            )
                            Text(
                                text = "About Memories · AI Disclosure",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Text(
                        text = "AI-Generated Project: Memories—code, UI, curated archive, and docs—was built with AI assistance under human review.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onDisclaimerContainer,
                    )
                    Text(
                        text = "Runtime AI Extrapolation & Voices: Author/director replies and Gemini TTS voices are AI extrapolations from primary sources—not real communications from historical or living figures.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onDisclaimerContainer,
                    )
                }
            }
        }

        item(key = "settings_bottom_spacer") {
            Spacer(modifier = Modifier.height(10.dp))
        }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (headerTrailing != null) {
                    headerTrailing()
                }
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
