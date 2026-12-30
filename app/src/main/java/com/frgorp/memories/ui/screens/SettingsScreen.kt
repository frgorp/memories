package com.frgorp.memories.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.FirebaseConfig
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.LanguageOption
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SyncStatus
import com.frgorp.memories.ui.MemoriesUiState
import com.frgorp.memories.ui.components.SyncStatusPill
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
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
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onApplyFirebaseOverride: (FirebaseConfig?) -> Unit,
    onDismissAuthError: () -> Unit,
    onDismissInfoMessage: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectDefaultResponseLanguageMode: (ResponseLanguageMode) -> Unit = {},
    onSelectPreferredExplanationLanguage: (String) -> Unit = {},
    onClearBookLanguageOverrides: () -> Unit = {},
    onReturnToChat: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    val extended = MemoriesTheme.extendedColors
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val settings = state.settings

    var apiKeyDraft by rememberSaveable(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }

    var showFirebaseOverride by rememberSaveable { mutableStateOf(false) }
    val existingOverride = settings.firebaseConfigOverride
    var fbApiKey by rememberSaveable(existingOverride?.apiKey) { mutableStateOf(existingOverride?.apiKey.orEmpty()) }
    var fbProjectId by rememberSaveable(existingOverride?.projectId) { mutableStateOf(existingOverride?.projectId.orEmpty()) }
    var fbAppId by rememberSaveable(existingOverride?.appId) { mutableStateOf(existingOverride?.appId.orEmpty()) }
    var fbWebClientId by rememberSaveable(existingOverride?.googleWebClientId) { mutableStateOf(existingOverride?.googleWebClientId.orEmpty()) }

    var lastInfoMessage by remember { mutableStateOf(state.infoMessage) }
    if (!state.infoMessage.isNullOrBlank()) {
        lastInfoMessage = state.infoMessage
    }

    var lastAuthError by remember { mutableStateOf(state.authError) }
    if (!state.authError.isNullOrBlank()) {
        lastAuthError = state.authError
    }

    val firebaseChevronRotation by animateFloatAsState(
        targetValue = if (showFirebaseOverride) 180f else 0f,
        animationSpec = MemoriesMotion.floatSpec(reducedMotion),
        label = "FirebaseConfigChevron",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Anchored Edge-to-Edge Archival Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (onReturnToChat != null) 4.dp else 16.dp,
                            end = 16.dp,
                            top = 10.dp,
                            bottom = 10.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onReturnToChat != null) {
                        IconButton(
                            onClick = onReturnToChat,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back to conversation",
                            )
                        }
                    }
                    Column(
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
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Smooth status toast banner
        AnimatedVisibility(
            visible = !state.infoMessage.isNullOrBlank(),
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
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
                        Text("OK")
                    }
                }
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
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.size(48.dp),
                            ) {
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
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSaveApiKey(apiKeyDraft)
                            },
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
                            val selected = settings.chatModel == model
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectChatModel(model)
                                },
                                label = { Text(model, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = extended.bookBorder,
                                    selectedBorderWidth = 0.85.dp,
                                ),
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
                            val selected = settings.ttsModel == model
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTtsModel(model)
                                },
                                label = { Text(model, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = extended.bookBorder,
                                    selectedBorderWidth = 0.85.dp,
                                ),
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Strict Primary-Source Mode",
                        description = "Prioritize primary texts, films & creator interviews; allow credible third-party historical/scholarly sources only at much lower weight when primary texts are sparse—never forums or fan theories.",
                        checked = settings.strictPrimarySourceMode,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleStrictPrimarySource(it)
                        },
                    )
                    SettingsSwitchRow(
                        title = "Show Primary-Source Citations",
                        description = "Display expandable source pills beneath each author or director response.",
                        checked = settings.showPrimarySourceCitations,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShowCitations(it)
                        },
                    )
                }
            }

            // Card 2: Response Language (Global Default + Per-Book Overrides)
            item(key = "response_language_card") {
                val selectedExplanation = remember(settings.preferredExplanationLanguageCode) {
                    LanguageCatalog.byCode(settings.preferredExplanationLanguageCode)
                }
                val isExplanationMode = settings.defaultResponseLanguageMode == ResponseLanguageMode.EXPLANATION_LANGUAGE
                val overrideCount = settings.perBookLanguageOverrides.size
                val headerPillText = if (isExplanationMode) {
                    "${selectedExplanation.compactBadge} · Explain"
                } else {
                    "Native"
                }

                SettingsCard(
                    icon = Icons.Outlined.Translate,
                    title = "Response Language",
                    subtitle = "Global default · Override anytime per book or film",
                    headerTrailing = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extended.translatorContainer,
                            border = BorderStroke(0.75.dp, extended.translatorBorder),
                        ) {
                            AnimatedContent(
                                targetState = headerPillText,
                                transitionSpec = {
                                    fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                                        fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                                },
                                label = "SettingsLanguageHeaderPill",
                            ) { label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.onTranslatorContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    },
                ) {
                    Text(
                        text = "DEFAULT RESPONSE MODE",
                        style = MemoriesTextStyles.archivalOverline,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        val explainSelected = isExplanationMode
                        FilterChip(
                            selected = explainSelected,
                            onClick = {
                                if (!explainSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectDefaultResponseLanguageMode(ResponseLanguageMode.EXPLANATION_LANGUAGE)
                                }
                            },
                            label = { Text("Explain in My Language", style = MaterialTheme.typography.labelSmall) },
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

                        val nativeSelected = !isExplanationMode
                        FilterChip(
                            selected = nativeSelected,
                            onClick = {
                                if (!nativeSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectDefaultResponseLanguageMode(ResponseLanguageMode.NATIVE_WORK_LANGUAGE)
                                }
                            },
                            label = { Text("Native Book / Film Language", style = MaterialTheme.typography.labelSmall) },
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

                    AnimatedContent(
                        targetState = Pair(settings.defaultResponseLanguageMode, selectedExplanation.displayName),
                        transitionSpec = {
                            fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                                fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                        },
                        label = "ResponseLanguageModeDescription",
                    ) { (mode, langName) ->
                        val description = if (mode == ResponseLanguageMode.EXPLANATION_LANGUAGE) {
                            "Reading a Chinese book? Explain in $langName while quoting key original terms, or switch to native Mandarin anytime—globally or per book."
                        } else {
                            "Authors, directors, and translators respond directly in each work's native language with natural Gemini TTS speech—you can still override any book to $langName explanations."
                        }
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(
                        visible = isExplanationMode,
                        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "MY EXPLANATION LANGUAGE",
                                style = MemoriesTextStyles.archivalOverline,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                LanguageCatalog.explanationLanguages.forEach { option ->
                                    val selected = LanguageCatalog.samePrimaryLanguage(
                                        selectedExplanation.bcp47Code,
                                        option.bcp47Code,
                                    )
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (!selected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectPreferredExplanationLanguage(option.bcp47Code)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = formatExplanationChipLabel(option),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                                            selectedBorderColor = extended.bookBorder,
                                            selectedBorderWidth = 0.85.dp,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = overrideCount > 0,
                        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (overrideCount == 1) {
                                        "1 per-book override saved"
                                    } else {
                                        "$overrideCount per-book overrides saved"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onClearBookLanguageOverrides()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "Reset book overrides",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: Voice & Accent Defaults (for New Conversations)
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
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAutoSpeak(it)
                        },
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Text(
                            text = "ACCENT POLICY",
                            style = MemoriesTextStyles.archivalOverline,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            AccentPolicy.entries.forEach { policy ->
                                val selected = settings.accentPolicy == policy
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectAccentPolicy(policy)
                                    },
                                    label = { Text(policy.displayName, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                                        selectedBorderColor = extended.bookBorder,
                                        selectedBorderWidth = 0.85.dp,
                                    ),
                                )
                            }
                        }
                    }

                    val accentEnabled = settings.accentPolicy != AccentPolicy.NEUTRAL
                    val accentIntensityAlpha by animateFloatAsState(
                        targetValue = if (accentEnabled) 1f else 0.45f,
                        animationSpec = MemoriesMotion.floatSpec(reducedMotion),
                        label = "AccentIntensityAlpha",
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                            modifier = Modifier.graphicsLayer { alpha = accentIntensityAlpha },
                        ) {
                            Text(
                                text = "ACCENT INTENSITY",
                                style = MemoriesTextStyles.archivalOverline,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                AccentIntensity.entries.forEach { intensity ->
                                    val selected = settings.accentIntensity == intensity
                                    FilterChip(
                                        selected = selected,
                                        enabled = accentEnabled,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectAccentIntensity(intensity)
                                        },
                                        label = { Text(intensity.displayName, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = accentEnabled,
                                            selected = selected,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                                            selectedBorderColor = extended.bookBorder,
                                            selectedBorderWidth = 0.85.dp,
                                        ),
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = !accentEnabled,
                            enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                            exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                        ) {
                            Text(
                                text = "Disabled while Accent Policy is Neutral",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Prompted Voice Design (Gemini 3.8)",
                        description = "Optional custom 3.8 voice on turn 1; falls back cleanly to base voice.",
                        checked = settings.usePromptedVoiceDesign,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePromptedVoiceDesign(it)
                        },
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

            // Card 3: Optional Firebase Cloud Sync (Google Sign-In Only · Zero PII)
            item(key = "firebase_card") {
                SettingsCard(
                    icon = Icons.Outlined.CloudSync,
                    title = "Firebase Cloud Sync",
                    subtitle = "Optional · Sync settings, reading notes & archive",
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
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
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
                                        text = "Signed in with Google",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Zero PII · UID namespace only",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSyncNow()
                                    },
                                    enabled = !state.isAuthBusy && state.syncStatus !is SyncStatus.Syncing,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("Sync", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = onSignOut,
                                    enabled = !state.isAuthBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text("Sign Out", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSignInWithGoogle()
                                },
                                enabled = state.effectiveFirebaseConfig.hasGoogleSignInConfigured && !state.isAuthBusy,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text("Sign in with Google", style = MaterialTheme.typography.labelMedium)
                            }
                            if (!state.effectiveFirebaseConfig.hasGoogleSignInConfigured) {
                                Text(
                                    text = "Add a Google Web Client ID in .env or Runtime Config to enable Google Sign-In.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !state.authError.isNullOrBlank(),
                        enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                        exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = lastAuthError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onDismissAuthError,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                                ) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }

                    Text(
                        text = "Google Sign-In only · Zero PII in users/{uid} (no email, name, or photo) · Local audio URIs & Gemini API key never synced.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Expandable Runtime Firebase Configuration Override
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
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .semantics {
                                        stateDescription = if (showFirebaseOverride) "Expanded" else "Collapsed"
                                    }
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showFirebaseOverride = !showFirebaseOverride
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Runtime Firebase Configuration",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = formatFirebaseConfigSummary(state.effectiveFirebaseConfig),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.graphicsLayer {
                                        rotationZ = firebaseChevronRotation
                                    },
                                )
                            }

                            AnimatedVisibility(
                                visible = showFirebaseOverride,
                                enter = MemoriesMotion.enterFadeExpand(reducedMotion),
                                exit = MemoriesMotion.exitFadeShrink(reducedMotion),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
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
                                    modifier = Modifier.semantics { heading() },
                                )
                            }
                        }
                        Text(
                            text = "AI-Generated Project: Memories—code, UI, and docs—was built with AI assistance under human review.",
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

private fun formatExplanationChipLabel(option: LanguageOption): String = when (option.bcp47Code) {
    "en-US" -> "English"
    "zh-CN" -> "中文 · Mandarin"
    "ja-JP" -> "日本語"
    "ko-KR" -> "한국어"
    "ru-RU" -> "Русский"
    "el-GR" -> "Ελληνικά"
    else -> option.nativeName
}

private fun formatFirebaseConfigSummary(config: FirebaseConfig): String {
    if (!config.isConfigured) {
        return "Not configured · Local-only archive"
    }
    val project = config.projectId.trim().ifBlank { "Configured" }
    val authMode = if (config.hasGoogleSignInConfigured) "Google Sign-In ready" else "Add Google Web Client ID"
    return "Project: $project · $authMode"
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
                        modifier = Modifier.semantics { heading() },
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 2.dp),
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
            onCheckedChange = null,
        )
    }
}
