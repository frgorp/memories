package com.frgorp.memories.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frgorp.memories.di.AppContainer
import com.frgorp.memories.ui.screens.ChatScreenContent
import com.frgorp.memories.ui.screens.LibraryScreenContent
import com.frgorp.memories.ui.screens.SettingsScreenContent
import com.frgorp.memories.ui.theme.MemoriesTheme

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
    val factory = remember(container, onRequestGoogleIdToken, context.cacheDir) {
        MemoriesViewModelFactory(
            container = container,
            onRequestGoogleIdToken = onRequestGoogleIdToken,
            audioCacheDir = context.cacheDir,
        )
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
        val showBottomBar = uiState.destination !is MemoriesDestination.Chat

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showBottomBar) {
                    MemoriesBottomBar(
                        destination = uiState.destination,
                        onSelectLibrary = viewModel::navigateToLibrary,
                        onSelectSettings = viewModel::navigateToSettings,
                    )
                }
            },
        ) { innerPadding ->
            when (val dest = uiState.destination) {
                MemoriesDestination.Library -> {
                    LibraryScreenContent(
                        state = uiState,
                        onSelectFilter = viewModel::selectLibraryFilter,
                        onOpenConversation = viewModel::openConversation,
                        onDeleteConversation = viewModel::deleteConversation,
                        onStartCuratedConversation = { creator, work ->
                            viewModel.startCuratedConversation(creator = creator, work = work)
                        },
                        onCreateCustomConversation = viewModel::createCustomConversation,
                        onDeleteSavedReference = viewModel::deleteSavedReference,
                        onOpenAiDisclosure = viewModel::navigateToSettings,
                        onUpdateIsbnQuery = viewModel::updateLibraryIsbnQuery,
                        modifier = Modifier.padding(innerPadding),
                    )
                }

                is MemoriesDestination.Chat -> {
                    val activeConversation = uiState.activeConversation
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
                            onBack = viewModel::navigateToLibrary,
                            onComposerTextChanged = viewModel::updateComposerText,
                            onSendMessage = viewModel::sendMessage,
                            onToggleAutoSpeak = viewModel::updateAutoSpeakReplies,
                            onMicClick = {
                                if (!uiState.isVoiceRecognizerAvailable) {
                                    viewModel.toggleVoiceListening(hasRecordPermission = false)
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.toggleVoiceListening(hasRecordPermission = true)
                                    } else {
                                        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            onDismissVoiceError = viewModel::dismissVoiceError,
                            onUpdatePinnedReference = viewModel::updatePinnedReference,
                            onBookmarkReference = viewModel::bookmarkActiveReference,
                            onTogglePlayback = viewModel::toggleMessagePlayback,
                            onReplayMessage = viewModel::replayMessage,
                            onRetryAudio = viewModel::retryMessageAudio,
                            onStopAudio = viewModel::stopAudioPlayback,
                            onDismissChatError = viewModel::dismissChatError,
                            onDismissInfoMessage = viewModel::dismissInfoMessage,
                            onSelectSpeakerPerspective = viewModel::selectSpeakerPerspective,
                            onAskPerspectiveAboutPassage = viewModel::askPerspectiveAboutCurrentPassage,
                            modifier = Modifier.fillMaxSize(),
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
                        onSignInWithGoogle = viewModel::signInWithGoogle,
                        onSignInAnonymously = viewModel::signInAnonymously,
                        onSyncNow = viewModel::syncNow,
                        onSignOut = viewModel::signOut,
                        onApplyFirebaseOverride = viewModel::updateFirebaseConfigOverride,
                        onDismissAuthError = viewModel::dismissAuthError,
                        onDismissInfoMessage = viewModel::dismissInfoMessage,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MemoriesBottomBar(
    destination: MemoriesDestination,
    onSelectLibrary: () -> Unit,
    onSelectSettings: () -> Unit,
) {
    val itemColors = NavigationBarItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        NavigationBarItem(
            selected = destination == MemoriesDestination.Library,
            onClick = onSelectLibrary,
            colors = itemColors,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.AutoStories,
                    contentDescription = "Library",
                )
            },
            label = { Text("Archive") },
        )
        NavigationBarItem(
            selected = destination == MemoriesDestination.Settings,
            onClick = onSelectSettings,
            colors = itemColors,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                )
            },
            label = { Text("Settings") },
        )
    }
}
