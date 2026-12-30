package com.frgorp.memories.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.frgorp.memories.model.IsbnUtils
import com.frgorp.memories.ui.camera.IsbnBarcodeAnalyzer
import com.frgorp.memories.ui.theme.BurnishedBrassDark
import com.frgorp.memories.ui.theme.DarkOutlineVariant
import com.frgorp.memories.ui.theme.DarkWalnutSurface
import com.frgorp.memories.ui.theme.EspressoBackground
import com.frgorp.memories.ui.theme.LocalReducedMotion
import com.frgorp.memories.ui.theme.MemoriesMotion
import com.frgorp.memories.ui.theme.MemoriesTextStyles
import com.frgorp.memories.ui.theme.MutedParchmentDark
import com.frgorp.memories.ui.theme.OnBurnishedBrassDark
import com.frgorp.memories.ui.theme.ParchmentInkDark
import com.frgorp.memories.ui.theme.SuccessContainerDark
import com.frgorp.memories.ui.theme.SuccessDark
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

/**
 * UI states for the archival CameraX + ML Kit ISBN barcode scanner overlay.
 */
sealed interface IsbnScannerUiState {
    data object PermissionRequired : IsbnScannerUiState
    data object PermissionDenied : IsbnScannerUiState
    data object NoCameraHardware : IsbnScannerUiState
    data class Scanning(
        val torchAvailable: Boolean = false,
        val torchEnabled: Boolean = false,
    ) : IsbnScannerUiState
    data class Locked(val isbn: String) : IsbnScannerUiState
    data class Error(val message: String) : IsbnScannerUiState
}

/**
 * Full-screen archival modal dialog hosting the CameraX + ML Kit ISBN barcode scanner.
 *
 * Handles `PackageManager.FEATURE_CAMERA_ANY`, runtime `CAMERA` permission requests,
 * lifecycle-bound CameraX preview & image analysis, torch toggle, haptic lock confirmation,
 * and deterministic cleanup in `DisposableEffect.onDispose`.
 */
@Composable
fun IsbnScannerSheet(
    onIsbnScanned: (String) -> Unit,
    onEnterManually: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current

    val hasCameraHardware = remember(context) {
        context.packageManager?.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) == true
    }
    var hasCameraPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var torchEnabled by rememberSaveable { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var lockedIsbn by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by rememberSaveable { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permissionDeniedOnce = true
        }
    }

    LaunchedEffect(lockedIsbn) {
        val isbn = lockedIsbn ?: return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!reducedMotion) {
            delay(320L)
        }
        onIsbnScanned(isbn)
    }

    val uiState = when {
        !hasCameraHardware -> IsbnScannerUiState.NoCameraHardware
        lockedIsbn != null -> IsbnScannerUiState.Locked(lockedIsbn!!)
        !hasCameraPermission -> if (permissionDeniedOnce) {
            IsbnScannerUiState.PermissionDenied
        } else {
            IsbnScannerUiState.PermissionRequired
        }
        cameraError != null -> IsbnScannerUiState.Error(cameraError!!)
        else -> IsbnScannerUiState.Scanning(
            torchAvailable = torchAvailable,
            torchEnabled = torchEnabled,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        IsbnScannerSheetContent(
            state = uiState,
            onRequestCameraPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onToggleTorch = {
                val camera = boundCamera ?: return@IsbnScannerSheetContent
                if (camera.cameraInfo.hasFlashUnit()) {
                    val next = !torchEnabled
                    torchEnabled = next
                    camera.cameraControl.enableTorch(next)
                }
            },
            onEnterManually = onEnterManually,
            onClose = onDismiss,
            cameraPreview = {
                if (hasCameraHardware && hasCameraPermission && cameraError == null) {
                    CameraXIsbnPreview(
                        onCameraBound = { camera ->
                            boundCamera = camera
                            torchAvailable = camera.cameraInfo.hasFlashUnit()
                            if (torchEnabled && camera.cameraInfo.hasFlashUnit()) {
                                camera.cameraControl.enableTorch(true)
                            }
                        },
                        onIsbnDetected = { isbn ->
                            if (lockedIsbn == null) {
                                lockedIsbn = isbn
                            }
                        },
                        onError = { message ->
                            cameraError = message
                        },
                    )
                }
            },
        )
    }
}

@Composable
private fun CameraXIsbnPreview(
    onCameraBound: (Camera) -> Unit,
    onIsbnDetected: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )

    DisposableEffect(lifecycleOwner, previewView) {
        val mainHandler = Handler(Looper.getMainLooper())
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val analyzer = IsbnBarcodeAnalyzer(
            onIsbnDetected = { isbn ->
                mainHandler.post { onIsbnDetected(isbn) }
            },
        )
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null
        var disposed = false

        cameraProviderFuture.addListener(
            {
                if (disposed) return@addListener
                runCatching {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(analysisExecutor, analyzer)
                        }
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis,
                    )
                    onCameraBound(camera)
                }.onFailure { err ->
                    onError(err.message ?: "Unable to start camera preview on this device.")
                }
            },
            ContextCompat.getMainExecutor(context),
        )

        onDispose {
            disposed = true
            runCatching {
                boundProvider?.unbindAll()
                if (boundProvider == null && cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            }
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }
}

/**
 * Stateless editorial viewfinder & permission/fallback overlay for ISBN barcode capture.
 *
 * Exposed for deterministic Compose/Robolectric testing across all [IsbnScannerUiState] modes
 * without requiring physical camera hardware.
 */
@Composable
fun IsbnScannerSheetContent(
    state: IsbnScannerUiState,
    onRequestCameraPermission: () -> Unit,
    onToggleTorch: () -> Unit,
    onEnterManually: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    cameraPreview: @Composable () -> Unit = {},
) {
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val isLiveViewfinder = state is IsbnScannerUiState.Scanning || state is IsbnScannerUiState.Locked
    val isLocked = state is IsbnScannerUiState.Locked
    val scanningState = state as? IsbnScannerUiState.Scanning

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EspressoBackground),
    ) {
        if (isLiveViewfinder) {
            cameraPreview()
            IsbnViewfinderOverlay(
                isLocked = isLocked,
                reducedMotion = reducedMotion,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top editorial chrome bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = DarkWalnutSurface.copy(alpha = 0.85f),
                    border = BorderStroke(0.75.dp, DarkOutlineVariant),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close scanner",
                            tint = ParchmentInkDark,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "SCAN BOOK ISBN",
                    style = MemoriesTextStyles.archivalOverline,
                    color = BurnishedBrassDark,
                )
                Text(
                    text = "Back-Cover Barcode",
                    style = MaterialTheme.typography.titleMedium,
                    color = ParchmentInkDark,
                    modifier = Modifier.semantics { heading() },
                )
            }

            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = scanningState?.torchAvailable == true,
                    enter = fadeIn(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)),
                    exit = fadeOut(tween(if (reducedMotion) 1 else MemoriesMotion.DurationQuick)),
                ) {
                    val torchOn = scanningState?.torchEnabled == true
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTorch()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (torchOn) {
                                BurnishedBrassDark
                            } else {
                                DarkWalnutSurface.copy(alpha = 0.85f)
                            },
                            border = BorderStroke(
                                0.75.dp,
                                if (torchOn) BurnishedBrassDark else DarkOutlineVariant,
                            ),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (torchOn) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                                    contentDescription = if (torchOn) "Turn off flashlight" else "Turn on flashlight",
                                    tint = if (torchOn) OnBurnishedBrassDark else ParchmentInkDark,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Center content: Locked confirmation badge OR Permission / Hardware fallback card
        when (state) {
            is IsbnScannerUiState.Scanning -> Unit

            is IsbnScannerUiState.Locked -> {
                AnimatedContent(
                    targetState = state.isbn,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (scaleIn(initialScale = 0.92f, animationSpec = tween(MemoriesMotion.DurationQuick)) +
                                fadeIn(tween(MemoriesMotion.DurationQuick))) togetherWith
                                (scaleOut(targetScale = 0.92f) + fadeOut(tween(MemoriesMotion.DurationInstant)))
                        }
                    },
                    modifier = Modifier.align(Alignment.Center),
                    label = "IsbnLockedBadge",
                ) { isbn ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SuccessContainerDark.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, SuccessDark),
                        modifier = Modifier.semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = SuccessDark,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "ISBN CAPTURED",
                                    style = MemoriesTextStyles.archivalOverline,
                                    color = SuccessDark,
                                )
                                Text(
                                    text = IsbnUtils.formatIsbnDisplay(isbn),
                                    style = MemoriesTextStyles.monoMetadata,
                                    color = ParchmentInkDark,
                                )
                            }
                        }
                    }
                }
            }

            IsbnScannerUiState.PermissionRequired,
            IsbnScannerUiState.PermissionDenied,
            IsbnScannerUiState.NoCameraHardware,
            is IsbnScannerUiState.Error,
            -> {
                ScannerFallbackCard(
                    state = state,
                    onRequestCameraPermission = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRequestCameraPermission()
                    },
                    onEnterManually = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEnterManually()
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                )
            }
        }

        // Bottom prompt & manual entry control when scanning / locked
        if (isLiveViewfinder) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = DarkWalnutSurface.copy(alpha = 0.88f),
                    border = BorderStroke(0.75.dp, DarkOutlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = null,
                            tint = BurnishedBrassDark,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (isLocked) {
                                "Barcode locked — looking up edition…"
                            } else {
                                "Align the ISBN barcode on the back cover"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ParchmentInkDark,
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEnterManually()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = DarkWalnutSurface.copy(alpha = 0.72f),
                        contentColor = ParchmentInkDark,
                    ),
                    border = BorderStroke(0.85.dp, DarkOutlineVariant),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enter ISBN Manually", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun IsbnViewfinderOverlay(
    isLocked: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val reticleColor by animateColorAsState(
        targetValue = if (isLocked) SuccessDark else BurnishedBrassDark,
        animationSpec = MemoriesMotion.colorSpec(reducedMotion),
        label = "ViewfinderReticleColor",
    )

    val beamFraction = if (!isLocked && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "IsbnBeamTransition")
        val fraction by infiniteTransition.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.86f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = MemoriesMotion.DurationPulse,
                    easing = MemoriesMotion.ArchivalEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "IsbnBeamFraction",
        )
        fraction
    } else {
        0.5f
    }

    Canvas(modifier = modifier) {
        val reticleWidth = (size.width * 0.78f).coerceAtMost(310.dp.toPx())
        val reticleHeight = (reticleWidth * 0.58f).coerceIn(148.dp.toPx(), 190.dp.toPx())
        val left = (size.width - reticleWidth) / 2f
        val top = (size.height - reticleHeight) / 2f
        val cornerRadiusPx = 16.dp.toPx()

        // Dim surrounding scrim with clean rounded cutout via EvenOdd path
        val scrimPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(
                RoundRect(
                    rect = Rect(left, top, left + reticleWidth, top + reticleHeight),
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                ),
            )
        }
        drawPath(
            path = scrimPath,
            color = EspressoBackground.copy(alpha = 0.64f),
        )

        // Subtle inner frame hairline
        drawRoundRect(
            color = reticleColor.copy(alpha = 0.28f),
            topLeft = Offset(left, top),
            size = Size(reticleWidth, reticleHeight),
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
            style = Stroke(width = 1.dp.toPx()),
        )

        // Sweeping Burnished Brass scan beam (static centered beam under LocalReducedMotion)
        if (!isLocked) {
            val beamY = top + reticleHeight * beamFraction
            val beamInset = 14.dp.toPx()
            val beamStart = left + beamInset
            val beamEnd = left + reticleWidth - beamInset
            val glowHeight = 14.dp.toPx()

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        reticleColor.copy(alpha = 0.24f),
                        Color.Transparent,
                    ),
                    startY = beamY - glowHeight / 2f,
                    endY = beamY + glowHeight / 2f,
                ),
                topLeft = Offset(beamStart, beamY - glowHeight / 2f),
                size = Size(beamEnd - beamStart, glowHeight),
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        reticleColor.copy(alpha = 0.15f),
                        reticleColor,
                        reticleColor.copy(alpha = 0.15f),
                    ),
                    startX = beamStart,
                    endX = beamEnd,
                ),
                start = Offset(beamStart, beamY),
                end = Offset(beamEnd, beamY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Precision corner reticle brackets
        val strokePx = 3.2.dp.toPx()
        val armPx = 24.dp.toPx()
        val r = cornerRadiusPx
        val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round)

        // Top-left
        val topLeftPath = Path().apply {
            moveTo(left, top + armPx)
            lineTo(left, top + r)
            arcTo(Rect(left, top, left + 2 * r, top + 2 * r), 180f, 90f, false)
            lineTo(left + armPx, top)
        }
        drawPath(topLeftPath, color = reticleColor, style = strokeStyle)

        // Top-right
        val right = left + reticleWidth
        val topRightPath = Path().apply {
            moveTo(right - armPx, top)
            lineTo(right - r, top)
            arcTo(Rect(right - 2 * r, top, right, top + 2 * r), 270f, 90f, false)
            lineTo(right, top + armPx)
        }
        drawPath(topRightPath, color = reticleColor, style = strokeStyle)

        // Bottom-right
        val bottom = top + reticleHeight
        val bottomRightPath = Path().apply {
            moveTo(right, bottom - armPx)
            lineTo(right, bottom - r)
            arcTo(Rect(right - 2 * r, bottom - 2 * r, right, bottom), 0f, 90f, false)
            lineTo(right - armPx, bottom)
        }
        drawPath(bottomRightPath, color = reticleColor, style = strokeStyle)

        // Bottom-left
        val bottomLeftPath = Path().apply {
            moveTo(left + armPx, bottom)
            lineTo(left + r, bottom)
            arcTo(Rect(left, bottom - 2 * r, left + 2 * r, bottom), 90f, 90f, false)
            lineTo(left, bottom - armPx)
        }
        drawPath(bottomLeftPath, color = reticleColor, style = strokeStyle)
    }
}

@Composable
private fun ScannerFallbackCard(
    state: IsbnScannerUiState,
    onRequestCameraPermission: () -> Unit,
    onEnterManually: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPermissionState = state is IsbnScannerUiState.PermissionRequired ||
        state is IsbnScannerUiState.PermissionDenied
    val icon = when (state) {
        IsbnScannerUiState.PermissionRequired,
        IsbnScannerUiState.PermissionDenied,
        -> Icons.Outlined.PhotoCamera
        else -> Icons.Outlined.NoPhotography
    }
    val heading = when (state) {
        IsbnScannerUiState.PermissionRequired -> "Camera Access for ISBN Scanning"
        IsbnScannerUiState.PermissionDenied -> "Camera Permission Needed"
        IsbnScannerUiState.NoCameraHardware -> "No Camera Available"
        is IsbnScannerUiState.Error -> "Camera Unavailable"
        else -> ""
    }
    val body = when (state) {
        IsbnScannerUiState.PermissionRequired ->
            "Allow camera access to scan the ISBN barcode on your book’s back cover. Processing happens strictly on-device."
        IsbnScannerUiState.PermissionDenied ->
            "Camera access was declined. You can grant permission to scan back-cover barcodes or enter the ISBN manually."
        IsbnScannerUiState.NoCameraHardware ->
            "This device does not expose a camera for barcode scanning. You can enter any 10- or 13-digit ISBN manually."
        is IsbnScannerUiState.Error -> state.message
        else -> ""
    }

    Surface(
        modifier = modifier.widthIn(max = 340.dp),
        shape = RoundedCornerShape(16.dp),
        color = DarkWalnutSurface,
        border = BorderStroke(0.85.dp, DarkOutlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = BurnishedBrassDark.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, BurnishedBrassDark.copy(alpha = 0.45f)),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BurnishedBrassDark,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(26.dp),
                )
            }
            Text(
                text = heading,
                style = MaterialTheme.typography.titleLarge,
                color = ParchmentInkDark,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MutedParchmentDark,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (isPermissionState) {
                Button(
                    onClick = onRequestCameraPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BurnishedBrassDark,
                        contentColor = OnBurnishedBrassDark,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Allow Camera", style = MaterialTheme.typography.labelLarge)
                }
            }
            OutlinedButton(
                onClick = onEnterManually,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = ParchmentInkDark,
                ),
                border = BorderStroke(0.85.dp, DarkOutlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Enter ISBN Manually", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
