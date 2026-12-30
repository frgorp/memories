package com.frgorp.memories.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frgorp.memories.di.AppContainer
import com.frgorp.memories.ui.components.LocalCoverImageLoader
import com.frgorp.memories.ui.screens.BookClubScreenContent
import com.frgorp.memories.ui.screens.ChatScreenContent
import com.frgorp.memories.ui.screens.LibraryScreenContent
import com.frgorp.memories.ui.screens.SettingsScreenContent
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTheme
import kotlin.math.roundToInt

/**
 * Top-level Jetpack Compose entry point for **Memories**.
 *
 * `MainActivity` wires this in a single line while optionally supplying a Credential Manager
 * Google ID token callback for native Firebase Google Sign-In.
 */
@Composable
fun MemoriesApp(
    container: AppContainer,
    onRequestGoogleIdToken: (suspend (String) -> Result<String>)? = null,
) {
    val context = LocalContext.current
    val currentRequestGoogleIdToken by rememberUpdatedState(onRequestGoogleIdToken)
    val factory = remember(container) {
        MemoriesViewModelFactory(container = container)
    }
    val viewModel: MemoriesViewModel = viewModel(factory = factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onRecordPermissionResult(granted)
    }

    BackHandler(enabled = uiState.destination != MemoriesDestination.Library) {
        viewModel.handleBackNavigation()
    }

    MemoriesTheme {
        CompositionLocalProvider(LocalCoverImageLoader provides container.coverImageLoader) {
        val reducedMotion = MemoriesTheme.reducedMotion
        val showBottomBar = uiState.destination !is MemoriesDestination.Chat

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = if (reducedMotion) {
                        fadeIn(animationSpec = tween(MemoriesMotion.DurationInstant))
                    } else {
                        slideInVertically(
                            animationSpec = tween(
                                durationMillis = MemoriesMotion.DurationStandard,
                                easing = MemoriesMotion.ArchivalEasing,
                            ),
                        ) { it } + fadeIn(
                            animationSpec = tween(
                                durationMillis = MemoriesMotion.DurationStandard,
                                easing = MemoriesMotion.ArchivalEasing,
                            ),
                        )
                    },
                    exit = if (reducedMotion) {
                        fadeOut(animationSpec = tween(MemoriesMotion.DurationInstant))
                    } else {
                        slideOutVertically(
                            animationSpec = tween(
                                durationMillis = MemoriesMotion.DurationQuick,
                                easing = MemoriesMotion.ArchivalEasing,
                            ),
                        ) { it } + fadeOut(
                            animationSpec = tween(
                                durationMillis = MemoriesMotion.DurationQuick,
                                easing = MemoriesMotion.ArchivalEasing,
                            ),
                        )
                    },
                ) {
                    MemoriesBottomBar(
                        destination = uiState.destination,
                        onSelectLibrary = viewModel::navigateToLibrary,
                        onSelectBookClub = viewModel::navigateToBookClub,
                        onSelectSettings = viewModel::navigateToSettings,
                    )
                }
            },
        ) { innerPadding ->
            AnimatedContent(
                targetState = uiState.destination,
                contentKey = { dest ->
                    when (dest) {
                        MemoriesDestination.Library -> "library"
                        MemoriesDestination.BookClub -> "book_club"
                        MemoriesDestination.Settings -> "settings"
                        is MemoriesDestination.Chat -> "chat_${dest.conversationId}"
                    }
                },
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(animationSpec = tween(MemoriesMotion.DurationInstant)) togetherWith
                            fadeOut(animationSpec = tween(MemoriesMotion.DurationInstant))
                    } else {
                        val enteringChat = targetState is MemoriesDestination.Chat &&
                            initialState !is MemoriesDestination.Chat
                        val leavingChat = initialState is MemoriesDestination.Chat &&
                            targetState !is MemoriesDestination.Chat
                        when {
                            enteringChat -> {
                                (slideInHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationScreen,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ) { (it * 0.09f).roundToInt() } + fadeIn(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationScreen,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationScreen,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ) { -(it * 0.04f).roundToInt() } + fadeOut(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationStandard,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ))
                            }

                            leavingChat -> {
                                (slideInHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationScreen,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ) { -(it * 0.04f).roundToInt() } + fadeIn(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationScreen,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationScreen,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ) { (it * 0.09f).roundToInt() } + fadeOut(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationStandard,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ))
                            }

                            else -> {
                                (fadeIn(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationTabCrossfade,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                ) + scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationTabCrossfade,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                )) togetherWith fadeOut(
                                    animationSpec = tween(
                                        durationMillis = MemoriesMotion.DurationQuick,
                                        easing = MemoriesMotion.ArchivalEasing,
                                    ),
                                )
                            }
                        }
                    }
                },
                label = "MemoriesDestinationTransition",
            ) { dest ->
                when (dest) {
                    MemoriesDestination.Library -> {
                        LibraryScreenContent(
                            state = uiState,
                            onSelectFilter = viewModel::selectLibraryFilter,
                            onOpenConversation = viewModel::openConversation,
                            onDeleteConversation = viewModel::deleteConversation,
                            onCreateCustomConversation = viewModel::createCustomConversation,
                            onDeleteSavedReference = viewModel::deleteSavedReference,
                            onOpenAiDisclosure = viewModel::navigateToSettings,
                            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
                            onUpdateIsbnQuery = viewModel::updateLibraryIsbnQuery,
                            onIsbnScanned = viewModel::onIsbnScannedFromLibrary,
                            onLookupIsbn = viewModel::lookupBookByIsbn,
                            onConsumeCustomWorkPrefill = viewModel::consumeCustomWorkPrefill,
                            onClearIsbnLookupState = viewModel::clearIsbnLookupState,
                            onSaveOrUpdateNote = viewModel::saveOrUpdateNote,
                            onDismissInfoMessage = viewModel::dismissInfoMessage,
                            onSearchWorkAutocomplete = viewModel::searchWorkAutocomplete,
                            onClearWorkAutocomplete = viewModel::clearWorkAutocomplete,
                            onResearchCreator = viewModel::researchCreatorProfile,
                            onClearCreatorResearch = viewModel::clearCreatorResearch,
                        )
                    }

                    MemoriesDestination.BookClub -> {
                        BookClubScreenContent(
                            state = uiState,
                            onOpenConversation = viewModel::openConversation,
                            onDeleteConversation = viewModel::deleteConversation,
                            onStartBookClub = viewModel::startBookClubConversation,
                            onOpenAiDisclosure = viewModel::navigateToSettings,
                            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
                            onDismissInfoMessage = viewModel::dismissInfoMessage,
                            onSearchWorkAutocomplete = viewModel::searchWorkAutocomplete,
                            onClearWorkAutocomplete = viewModel::clearWorkAutocomplete,
                            onSearchFigureAutocomplete = viewModel::searchBookClubFigureAutocomplete,
                            onClearFigureAutocomplete = viewModel::clearBookClubFigureAutocomplete,
                        )
                    }

                    is MemoriesDestination.Chat -> {
                        val activeConversation = uiState.conversations
                            .firstOrNull { it.id == dest.conversationId }
                            ?: uiState.activeConversation
                        if (activeConversation != null) {
                            ChatScreenContent(
                                conversation = activeConversation,
                                composerText = uiState.composerText,
                                isGeneratingReply = uiState.isGeneratingReply,
                                autoSpeakReplies = uiState.settings.autoSpeakReplies,
                                showPrimarySourceCitations = uiState.settings.showPrimarySourceCitations,
                                audioState = uiState.audioState,
                                voiceInputState = uiState.voiceInputState,
                                chatError = uiState.chatError,
                                infoMessage = uiState.infoMessage,
                                onBack = viewModel::navigateBackFromChat,
                                onComposerTextChanged = viewModel::updateComposerText,
                                onSendMessage = viewModel::sendMessage,
                                onToggleAutoSpeak = viewModel::updateAutoSpeakReplies,
                                onMicPressStart = {
                                    if (!uiState.isVoiceRecognizerAvailable) {
                                        viewModel.startVoiceListening(hasRecordPermission = false)
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            viewModel.startVoiceListening(hasRecordPermission = true)
                                        } else {
                                            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                onMicPressEnd = viewModel::stopVoiceListening,
                                onDismissVoiceError = viewModel::dismissVoiceError,
                                onUpdatePinnedReference = viewModel::updatePinnedReference,
                                onBookmarkReference = viewModel::bookmarkActiveReference,
                                onTogglePlayback = viewModel::toggleMessagePlayback,
                                onReplayMessage = viewModel::replayMessage,
                                onRetryAudio = viewModel::retryMessageAudio,
                                onStopAudio = viewModel::stopAudioPlayback,
                                onDismissChatError = viewModel::dismissChatError,
                                onDismissInfoMessage = viewModel::dismissInfoMessage,
                                modifier = Modifier.fillMaxSize(),
                                isDesigningVoice = uiState.isDesigningVoice,
                                settings = uiState.settings,
                                onSelectSpeakerPerspective = viewModel::selectSpeakerPerspective,
                                onSelectEditionSpeaker = viewModel::selectEditionSpeaker,
                                onAskPerspectiveAboutPassage = viewModel::askPerspectiveAboutCurrentPassage,
                                onSelectBookLanguageOverride = { mode ->
                                    viewModel.setBookResponseLanguageOverride(
                                        work = activeConversation.work,
                                        conversationId = activeConversation.id,
                                        mode = mode,
                                    )
                                },
                                audioQueueState = uiState.audioQueueState,
                                pendingClubTargetIds = uiState.pendingClubTargetIds,
                                onSelectClubSpeaker = viewModel::selectActiveClubSpeaker,
                                onInviteClubParticipant = viewModel::inviteClubParticipant,
                                onPlayBookClubTable = viewModel::playBookClubTable,
                                onSkipNextQueuedAudio = viewModel::skipToNextQueuedAudio,
                                chatErrorRequiresSettings = uiState.chatErrorRequiresSettings,
                                hasEffectiveGeminiApiKey = uiState.hasEffectiveGeminiApiKey,
                                onCancelGeneratingReply = viewModel::cancelGeneratingReply,
                                onRetryLastTurn = viewModel::retryLastFailedTurn,
                                onOpenSettings = viewModel::navigateToSettings,
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }

                    MemoriesDestination.Settings -> {
                        SettingsScreenContent(
                            state = uiState,
                            onSaveApiKey = viewModel::saveGeminiApiKey,
                            onSelectChatModel = viewModel::updateChatModel,
                            onSelectTtsModel = viewModel::updateTtsModel,
                            onToggleStrictPrimarySource = viewModel::updateStrictPrimarySourceMode,
                            onToggleShowCitations = viewModel::updateShowPrimarySourceCitations,
                            onToggleAutoSpeak = viewModel::updateAutoSpeakReplies,
                            onSelectAccentPolicy = viewModel::updateAccentPolicy,
                            onSelectAccentIntensity = viewModel::updateAccentIntensity,
                            onTogglePromptedVoiceDesign = viewModel::updateUsePromptedVoiceDesign,
                            onSignInWithGoogle = {
                                viewModel.signInWithGoogle(currentRequestGoogleIdToken)
                            },
                            onSyncNow = viewModel::syncNow,
                            onSignOut = viewModel::signOut,
                            onApplyFirebaseOverride = viewModel::updateFirebaseConfigOverride,
                            onDismissAuthError = viewModel::dismissAuthError,
                            onDismissInfoMessage = viewModel::dismissInfoMessage,
                            onSelectDefaultResponseLanguageMode = viewModel::updateDefaultResponseLanguageMode,
                            onSelectPreferredExplanationLanguage = viewModel::updatePreferredExplanationLanguage,
                            onClearBookLanguageOverrides = viewModel::clearAllBookLanguageOverrides,
                            onReturnToChat = if (uiState.returnToChatConversationId != null) {
                                viewModel::returnFromSettingsToChat
                            } else {
                                null
                            },
                            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun MemoriesBottomBar(
    destination: MemoriesDestination,
    onSelectLibrary: () -> Unit,
    onSelectBookClub: () -> Unit = {},
    onSelectSettings: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = MemoriesTheme.reducedMotion
    val itemColors = NavigationBarItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column {
        HorizontalDivider(
            thickness = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            val librarySelected = destination == MemoriesDestination.Library
            NavigationBarItem(
                selected = librarySelected,
                onClick = {
                    if (!librarySelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectLibrary()
                },
                colors = itemColors,
                icon = {
                    AnimatedContent(
                        targetState = librarySelected,
                        transitionSpec = {
                            fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                                fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                        },
                        label = "LibraryNavIcon",
                    ) { selected ->
                        Icon(
                            imageVector = if (selected) Icons.Filled.AutoStories else Icons.Outlined.AutoStories,
                            contentDescription = null,
                        )
                    }
                },
                label = { Text("Archive") },
            )
            val bookClubSelected = destination == MemoriesDestination.BookClub
            NavigationBarItem(
                selected = bookClubSelected,
                onClick = {
                    if (!bookClubSelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectBookClub()
                },
                colors = itemColors,
                icon = {
                    AnimatedContent(
                        targetState = bookClubSelected,
                        transitionSpec = {
                            fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                                fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                        },
                        label = "BookClubNavIcon",
                    ) { selected ->
                        Icon(
                            imageVector = if (selected) Icons.Filled.Groups else Icons.Outlined.Groups,
                            contentDescription = null,
                        )
                    }
                },
                label = { Text("Book Club") },
            )
            val settingsSelected = destination == MemoriesDestination.Settings
            NavigationBarItem(
                selected = settingsSelected,
                onClick = {
                    if (!settingsSelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectSettings()
                },
                colors = itemColors,
                icon = {
                    AnimatedContent(
                        targetState = settingsSelected,
                        transitionSpec = {
                            fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)) togetherWith
                                fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick))
                        },
                        label = "SettingsNavIcon",
                    ) { selected ->
                        Icon(
                            imageVector = if (selected) Icons.Filled.Settings else Icons.Outlined.Settings,
                            contentDescription = null,
                        )
                    }
                },
                label = { Text("Settings") },
            )
        }
    }
}
