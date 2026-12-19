package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CapturedPhoto
import com.example.data.LockMode
import com.example.data.SensorTier
import com.example.media.HorizonMediaStore
import com.example.ui.components.CameraCaptureController
import com.example.ui.components.CameraViewfinder
import com.example.ui.components.GalleryOverlay
import com.example.ui.components.HorizonOverlay
import com.example.ui.components.SensorDiagnosticsSheet
import com.example.ui.components.tierShortNameRes
import com.example.ui.theme.AmberDim
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CarbonSurfaceVariant
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.HorizonMint
import com.example.ui.theme.HorizonMintDim
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun HorizonLockScreen(
    viewModel: HorizonViewModel,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var isCameraAvailable by remember { mutableStateOf(true) }
    var currentCropFactor by remember { mutableFloatStateOf(1f) }
    val captureController = remember(context) { CameraCaptureController(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val flashAlpha = remember { Animatable(0f) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    // Lifecycle-aware sensor start/stop
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.startSensors()
                    hasCameraPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                }

                Lifecycle.Event.ON_PAUSE -> viewModel.stopSensors()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopSensors()
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    LaunchedEffect(state.captureFlashTrigger) {
        if (state.captureFlashTrigger > 0) {
            flashAlpha.snapTo(0.75f)
            flashAlpha.animateTo(0f, tween(220))
        }
    }

    val photoSavedMsg = stringResource(R.string.photo_saved)
    val photoErrorMsg = stringResource(R.string.photo_save_error)

    val triggerCapture: () -> Unit = {
        if (hasCameraPermission && isCameraAvailable && !state.isCapturing) {
            captureController.takePhoto(
                onCaptured = { proxy ->
                    viewModel.onPhotoCaptured(
                        imageProxy = proxy,
                        successMessage = photoSavedMsg,
                        errorMessage = photoErrorMsg,
                    )
                },
                onError = {
                    viewModel.onCaptureFailed(photoErrorMsg)
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        // Layer 1: Live CameraX Viewfinder (when permitted & available)
        val showLiveCamera = hasCameraPermission && isCameraAvailable
        if (showLiveCamera) {
            CameraViewfinder(
                controller = captureController,
                isFrontCamera = state.isFrontCamera,
                isFlashOn = state.isFlashOn,
                rotationDeg = state.previewRotationDeg,
                maxCropZoom = state.preferences.maxCropZoom,
                onCameraAvailabilityChanged = { isCameraAvailable = it },
                onCropScaleUpdated = { currentCropFactor = it },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Layer 2: Precision Artificial Horizon HUD Overlay (+ live backdrop if no camera)
        HorizonOverlay(
            calibratedRollDeg = state.calibratedRollDeg,
            pitchDeg = state.reading.pitchDegrees,
            lockMode = state.preferences.lockMode,
            isLevel = state.isLevel,
            showGrid = state.preferences.showGrid,
            showPitchLadder = state.preferences.showPitchLadder,
            drawBackdrop = !showLiveCamera,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle shutter flash overlay
        if (flashAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha.value)),
            )
        }

        // Layer 3: Adaptive HUD Chrome
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 600.dp

            if (isExpanded) {
                // Tablet / Foldable / Landscape side-rail ergonomic layout
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        TopHudBar(
                            state = state,
                            showFlash = showLiveCamera && !state.isFrontCamera,
                            cropFactor = currentCropFactor,
                            onToggleFlash = viewModel::toggleFlash,
                            onToggleGrid = viewModel::toggleGrid,
                            onOpenDiagnostics = { viewModel.setDiagnosticsSheetVisible(true) },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )

                        AngleReadoutBadge(
                            state = state,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 20.dp),
                        )

                        if (!hasCameraPermission) {
                            PermissionCard(
                                onRequestPermission = {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 24.dp),
                            )
                        } else if (!isCameraAvailable) {
                            NoCameraChip(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 74.dp),
                            )
                        }
                    }

                    // Right instrument rail
                    Surface(
                        color = GlassPanel,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier
                            .width(124.dp)
                            .fillMaxHeight(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 18.dp, horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LockMode.entries.forEach { mode ->
                                    LockModePill(
                                        mode = mode,
                                        selected = state.preferences.lockMode == mode,
                                        onClick = { viewModel.setLockMode(mode) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            ShutterButton(
                                isLevel = state.isLevel,
                                isCapturing = state.isCapturing,
                                enabled = showLiveCamera,
                                onClick = triggerCapture,
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                GalleryThumbButton(
                                    latestPhoto = state.latestPhoto,
                                    onClick = { viewModel.setGalleryOverlayVisible(true) },
                                )
                                FlipCameraButton(
                                    enabled = showLiveCamera,
                                    onClick = viewModel::flipCamera,
                                )
                            }
                        }
                    }
                }
            } else {
                // Compact Handheld Layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TopHudBar(
                            state = state,
                            showFlash = showLiveCamera && !state.isFrontCamera,
                            cropFactor = currentCropFactor,
                            onToggleFlash = viewModel::toggleFlash,
                            onToggleGrid = viewModel::toggleGrid,
                            onOpenDiagnostics = { viewModel.setDiagnosticsSheetVisible(true) },
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        if (!isCameraAvailable && hasCameraPermission) {
                            NoCameraChip()
                        }
                    }

                    // Center overlay notices (permission prompt if needed)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        ) {
                            if (!hasCameraPermission) {
                                PermissionCard(
                                    onRequestPermission = {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                )
                            }

                            AngleReadoutBadge(state = state)

                            if (state.reading.activeTier == SensorTier.NONE) {
                                SimulatedTiltControl(
                                    simulatedRollDeg = state.simulatedRollDeg,
                                    onChange = viewModel::setSimulatedRoll,
                                )
                            }
                        }
                    }

                    // Bottom Control Dock
                    Surface(
                        color = GlassPanel,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Lock mode selector row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LockMode.entries.forEach { mode ->
                                    LockModePill(
                                        mode = mode,
                                        selected = state.preferences.lockMode == mode,
                                        onClick = { viewModel.setLockMode(mode) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Main shutter row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GalleryThumbButton(
                                    latestPhoto = state.latestPhoto,
                                    onClick = { viewModel.setGalleryOverlayVisible(true) },
                                )

                                ShutterButton(
                                    isLevel = state.isLevel,
                                    isCapturing = state.isCapturing,
                                    enabled = showLiveCamera,
                                    onClick = triggerCapture,
                                )

                                FlipCameraButton(
                                    enabled = showLiveCamera,
                                    onClick = viewModel::flipCamera,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp, start = 16.dp, end = 16.dp),
        )

        // Diagnostics & Settings Modal Sheet
        if (state.showDiagnosticsSheet) {
            SensorDiagnosticsSheet(
                state = state,
                cropFactor = currentCropFactor,
                onDismiss = { viewModel.setDiagnosticsSheetVisible(false) },
                onCalibrateZero = viewModel::calibrateZero,
                onResetCalibration = viewModel::resetCalibration,
                onSmoothingChange = viewModel::setSmoothing,
                onMaxCropChange = viewModel::setMaxCropZoom,
                onAspectRatioSelected = viewModel::setAspectRatio,
                onHapticToggle = viewModel::setHapticOnLevel,
                onPitchLadderToggle = viewModel::setShowPitchLadder,
            )
        }

        // In-App Gallery Overlay
        AnimatedVisibility(
            visible = state.showGalleryOverlay,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
        ) {
            GalleryOverlay(
                photos = state.recentPhotos,
                onClose = { viewModel.setGalleryOverlayVisible(false) },
                onDeletePhoto = viewModel::deletePhoto,
            )
        }
    }
}

@Composable
private fun TopHudBar(
    state: HorizonUiState,
    showFlash: Boolean,
    cropFactor: Float,
    onToggleFlash: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Active sensor tier pill button
        Surface(
            color = GlassPanel,
            shape = RoundedCornerShape(50),
            border = BorderStroke(
                1.dp,
                if (state.reading.isHardwareLive) HorizonMint.copy(alpha = 0.55f) else AmberSignal.copy(alpha = 0.55f),
            ),
            modifier = Modifier
                .clickable(onClick = onOpenDiagnostics)
                .testTag("sensor_status_pill"),
        ) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = stringResource(R.string.sensors_open),
                    tint = if (state.reading.isHardwareLive) HorizonMint else AmberSignal,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = stringResource(tierShortNameRes(state.reading.activeTier)),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = String.format(Locale.US, "%dHz · %.2fx", state.reading.sampleRateHz, cropFactor),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Right quick tool cluster
        Surface(
            color = GlassPanel,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, GlassBorder),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showFlash) {
                    IconButton(
                        onClick = onToggleFlash,
                        modifier = Modifier.testTag("flash_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (state.isFlashOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = stringResource(R.string.flash_toggle),
                            tint = if (state.isFlashOn) AmberSignal else TextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onToggleGrid,
                    modifier = Modifier.testTag("grid_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (state.preferences.showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                        contentDescription = stringResource(R.string.grid_toggle),
                        tint = if (state.preferences.showGrid) AmberSignal else TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.testTag("settings_open_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.settings_open),
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AngleReadoutBadge(
    state: HorizonUiState,
    modifier: Modifier = Modifier,
) {
    val accent by animateColorAsState(
        targetValue = if (state.isLevel) HorizonMint else AmberSignal,
        animationSpec = tween(120),
        label = "badge_accent",
    )
    val bgTint by animateColorAsState(
        targetValue = if (state.isLevel) HorizonMintDim else GlassPanel,
        animationSpec = tween(120),
        label = "badge_bg",
    )
    val statusText = when {
        state.isLevel -> stringResource(R.string.status_level)
        state.preferences.lockMode == LockMode.GUIDE_ONLY -> stringResource(R.string.status_guide)
        else -> stringResource(R.string.status_locked)
    }

    Surface(
        color = bgTint,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = String.format(Locale.US, "%+.1f°", state.calibratedRollDeg),
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
            )
        }
    }
}

@Composable
private fun LockModePill(
    mode: LockMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelRes = when (mode) {
        LockMode.LOCK_360 -> R.string.mode_lock_360
        LockMode.LOCK_45 -> R.string.mode_lock_45
        LockMode.GUIDE_ONLY -> R.string.mode_guide_only
    }
    val bgColor by animateColorAsState(
        targetValue = if (selected) AmberSignal else CarbonSurfaceVariant,
        animationSpec = spring(),
        label = "mode_pill_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) ObsidianBg else TextSecondary,
        animationSpec = spring(),
        label = "mode_pill_text",
    )

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            1.dp,
            if (selected) AmberSignal else GlassBorder,
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("lock_mode_${mode.name.lowercase()}"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ShutterButton(
    isLevel: Boolean,
    isCapturing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val ringColor by animateColorAsState(
        targetValue = when {
            !enabled -> TextSecondary.copy(alpha = 0.4f)
            isLevel -> HorizonMint
            else -> AmberSignal
        },
        animationSpec = tween(140),
        label = "shutter_ring",
    )
    val cd = stringResource(R.string.shutter_capture)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .border(width = 3.dp, color = ringColor, shape = CircleShape)
            .clickable(enabled = enabled && !isCapturing, onClick = onClick)
            .semantics { contentDescription = cd }
            .testTag("shutter_button"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(if (enabled) TextPrimary else CarbonSurfaceVariant),
        ) {
            if (isCapturing) {
                CircularProgressIndicator(
                    color = ObsidianBg,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = null,
                    tint = if (enabled) ObsidianBg else TextSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun GalleryThumbButton(
    latestPhoto: CapturedPhoto?,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(latestPhoto?.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(latestPhoto?.uri) {
        val uri = latestPhoto?.uri
        thumb = if (uri != null) {
            HorizonMediaStore.loadScaledBitmap(context, uri, maxDimPx = 140)
        } else {
            null
        }
    }

    val cd = stringResource(R.string.gallery_open)
    Surface(
        color = CarbonSurfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = cd }
            .testTag("gallery_thumb_button"),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = cd,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = cd,
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FlipCameraButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = CarbonSurfaceVariant,
        shape = CircleShape,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.size(52.dp),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxSize()
                .testTag("flip_camera_button"),
        ) {
            Icon(
                imageVector = Icons.Default.Cameraswitch,
                contentDescription = stringResource(R.string.flip_camera),
                tint = if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun PermissionCard(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = GlassPanel,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AmberSignal.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.camera_permission_body),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberSignal,
                    contentColor = ObsidianBg,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("grant_camera_permission_button"),
            ) {
                Text(
                    text = stringResource(R.string.camera_permission_action),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun NoCameraChip(modifier: Modifier = Modifier) {
    Surface(
        color = AmberDim,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, AmberSignal.copy(alpha = 0.55f)),
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.camera_unavailable_body),
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SimulatedTiltControl(
    simulatedRollDeg: Float,
    onChange: (Float) -> Unit,
) {
    Surface(
        color = GlassPanel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.simulate_tilt_hint),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            Slider(
                value = simulatedRollDeg,
                onValueChange = onChange,
                valueRange = -180f..180f,
                colors = SliderDefaults.colors(
                    thumbColor = AmberSignal,
                    activeTrackColor = AmberSignal,
                    inactiveTrackColor = CarbonSurfaceVariant,
                ),
                modifier = Modifier.testTag("simulated_tilt_slider"),
            )
        }
    }
}
