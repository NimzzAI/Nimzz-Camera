package com.example.ui.camera

import androidx.annotation.DrawableRes
import com.example.ui.theme.FaIcon
import androidx.compose.ui.res.painterResource
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.MediaThumb
import com.example.R
import com.example.camera.NimzzCameraController
import com.example.camera.ViewfinderTelemetry
import com.example.filter.AgslPreviewEffect
import com.example.model.BuiltInPresets
import com.example.model.CaptureMode
import com.example.model.GridGuide
import com.example.model.SelfTimerOption
import com.example.model.StabilizerMode
import com.example.model.WhiteBalanceMode
import com.example.model.formatEvValue
import com.example.model.formatShutterSpeed
import com.example.ui.components.NimzzBrushes
import com.example.ui.components.rememberFirmClick
import com.example.ui.components.rememberSoftTick
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.LeicaCrimson
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import com.example.viewmodel.ActiveDrawer
import com.example.viewmodel.CameraUiState
import com.example.viewmodel.CameraViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenGallery: () -> Unit,
    volumeShutterEvents: Flow<Unit> = emptyFlow(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val softTick = rememberSoftTick()
    val firmClick = rememberFirmClick()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allPresets by viewModel.allPresets.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshLatestMedia()
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.setRecordAudioEnabled(true)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onGrantClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            },
            modifier = modifier
        )
        return
    }

    val cameraController = remember(context.applicationContext) {
        NimzzCameraController(context.applicationContext)
    }
    DisposableEffect(cameraController) {
        onDispose {
            cameraController.release()
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var previewSize by remember { mutableStateOf(Pair(0, 0)) }
    var focusReticleOffset by remember { mutableStateOf<Offset?>(null) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var showCreatePresetDialog by remember { mutableStateOf(false) }
    var telemetry by remember { mutableStateOf(ViewfinderTelemetry()) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var intervalometerJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            countdownJob?.cancel()
            intervalometerJob?.cancel()
            viewModel.setCountdownSeconds(0)
            viewModel.setIntervalometerRunning(false, 0)
        }
    }

    // Clear focus reticle shortly after tap (unless AE/AF locked)
    LaunchedEffect(focusReticleOffset, uiState.aeAfLocked) {
        if (focusReticleOffset != null && !uiState.aeAfLocked) {
            delay(1500L)
            focusReticleOffset = null
        }
    }

    // Subtle shutter blackout pulse on capture
    LaunchedEffect(uiState.shutterFlashPulse) {
        if (uiState.shutterFlashPulse > 0L) {
            showShutterFlash = true
            delay(95L)
            showShutterFlash = false
        }
    }

    // Auto-dismiss status pill
    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(2400L)
            viewModel.clearStatusMessage()
        }
    }

    // Real-time GPU filter parameter sync (zero camera rebind!)
    val activeGradeParams = remember(uiState.activePresetId, uiState.filterIntensity, allPresets) {
        viewModel.resolveActiveGradeParams(allPresets)
    }
    LaunchedEffect(activeGradeParams, previewViewRef, previewSize) {
        cameraController.updateLiveFilterParams(activeGradeParams)
        val pv = previewViewRef
        if (pv != null &&
            previewSize.first > 0 &&
            previewSize.second > 0 &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            AgslPreviewEffect.applyToView(pv, activeGradeParams)
        }
    }

    // Dynamic hardware controls (zero camera rebind!)
    LaunchedEffect(uiState.flashMode) {
        cameraController.applyFlashMode(uiState.flashMode)
    }
    LaunchedEffect(uiState.exposureIndex) {
        cameraController.setExposureCompensationIndex(uiState.exposureIndex)
    }
    LaunchedEffect(
        uiState.manualFocusEnabled,
        uiState.manualFocusProgress,
        uiState.capabilities.supportsManualFocus,
        uiState.manualExposureEnabled,
        uiState.manualIso,
        uiState.manualShutterNs,
        uiState.whiteBalanceMode,
        uiState.whiteBalanceKelvin
    ) {
        cameraController.applyManualControls(
            manualFocusEnabled = uiState.capabilities.supportsManualFocus && uiState.manualFocusEnabled,
            focusDistanceDiopters = uiState.focusDistanceDiopters,
            manualExposureEnabled = uiState.capabilities.supportsProManualExposure && uiState.manualExposureEnabled,
            iso = uiState.manualIso,
            exposureTimeNs = uiState.manualShutterNs,
            whiteBalanceMode = uiState.whiteBalanceMode,
            whiteBalanceKelvin = uiState.whiteBalanceKelvin
        )
    }
    LaunchedEffect(
        uiState.showHistogram,
        uiState.showZebraStripes,
        uiState.showFocusPeaking,
        uiState.focusPeakingColor,
        uiState.captureMode
    ) {
        val inPhoto = uiState.captureMode == CaptureMode.PHOTO
        val histOn = inPhoto && uiState.showHistogram
        val zebraOn = inPhoto && uiState.showZebraStripes
        val peakOn = inPhoto && uiState.showFocusPeaking
        cameraController.updateViewfinderAssists(
            histogramEnabled = histOn,
            zebraEnabled = zebraOn,
            focusPeakingEnabled = peakOn,
            focusPeakingColor = uiState.focusPeakingColor,
            onTelemetry = { telemetry = it }
        )
        if (!histOn && !zebraOn && !peakOn) {
            telemetry = ViewfinderTelemetry()
        }
    }

    // Bind CameraX session when structural session configuration changes
    LaunchedEffect(
        previewViewRef,
        lifecycleOwner,
        uiState.lensFacing,
        uiState.captureMode,
        uiState.selectedResolution?.key,
        uiState.selectedPhoneMode,
        uiState.selectedFps,
        uiState.stabilizerMode,
        uiState.selectedVideoQualityKey,
        uiState.stabilizerFlip,
        uiState.steadyShutter,
        uiState.livePhotoEnabled,
        uiState.livePhotoAudio,
        hasAudioPermission,
        uiState.needsAnalysisOverlay
    ) {
        val pv = previewViewRef ?: return@LaunchedEffect
        cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = pv,
            lensFacing = uiState.lensFacing,
            captureMode = uiState.captureMode,
            flashMode = uiState.flashMode,
            selectedResolution = uiState.selectedResolution,
            selectedPhoneMode = uiState.selectedPhoneMode,
            selectedFps = uiState.selectedFps,
            previewStabilizationEnabled = uiState.stabilizerMode == StabilizerMode.STANDARD,
            videoStabilizationEnabled = uiState.stabilizerMode == StabilizerMode.STANDARD,
            selectedVideoQuality = uiState.selectedVideoQuality,
            softStabilizerEnabled = uiState.stabilizerMode == StabilizerMode.GYRO,
            stabilizerFlipDirection = uiState.stabilizerFlip,
            steadyShutterEnabled = uiState.steadyShutter,
            livePhotoEnabled = uiState.livePhotoEnabled,
            livePhotoAudioEnabled = uiState.livePhotoAudio && hasAudioPermission,
            needsAnalysisOverlay = uiState.needsAnalysisOverlay,
            onCapabilitiesDetected = viewModel::onCapabilitiesDetected,
            onZoomChanged = viewModel::onZoomChanged,
            onError = viewModel::postStatusMessage
        )
    }

    val photoSavedMsg = stringResource(R.string.msg_photo_saved)
    val livePhotoSavedMsg = stringResource(R.string.msg_live_photo_saved)
    val videoSavedMsg = stringResource(R.string.msg_video_saved)
    val liveOnMsg = stringResource(R.string.live_photo_on)
    val liveOffMsg = stringResource(R.string.live_photo_off)
    val aeAfLockedMsg = stringResource(R.string.ae_af_lock_hint)
    val aeAfUnlockedMsg = stringResource(R.string.ae_af_unlocked)

    fun fireImmediatePhotoCapture() {
        if (uiState.isCapturingPhoto) return
        viewModel.onPhotoCaptureStarted()
        cameraController.capturePhoto(
            scope = coroutineScope,
            params = activeGradeParams,
            steadyShutter = uiState.steadyShutter,
            aspectRatio = uiState.aspectRatio,
            livePhotoEnabled = uiState.livePhotoEnabled && uiState.activePhoneMode == null,
            onLiveCapturingChanged = viewModel::setCapturingLivePost,
            onSaved = { uri, isLive ->
                viewModel.onPhotoSaved(uri, if (isLive) livePhotoSavedMsg else photoSavedMsg)
            },
            onError = viewModel::onPhotoCaptureError
        )
    }

    fun stopIntervalometer() {
        intervalometerJob?.cancel()
        intervalometerJob = null
        viewModel.setIntervalometerRunning(false, 0)
    }

    fun startIntervalometer() {
        if (uiState.intervalometerRunning) {
            stopIntervalometer()
            return
        }
        if (uiState.captureMode != CaptureMode.PHOTO) {
            viewModel.setCaptureMode(CaptureMode.PHOTO)
        }
        val cfg = uiState.intervalometer
        intervalometerJob?.cancel()
        intervalometerJob = coroutineScope.launch {
            viewModel.setIntervalometerRunning(true, 0)
            var shot = 0
            while (cfg.totalShots <= 0 || shot < cfg.totalShots) {
                fireImmediatePhotoCapture()
                shot++
                viewModel.setIntervalometerRunning(true, shot)
                if (cfg.totalShots > 0 && shot >= cfg.totalShots) break
                delay(cfg.intervalSeconds * 1000L)
            }
            viewModel.setIntervalometerRunning(false, 0)
            viewModel.postStatusMessage(context.getString(R.string.interval_done, shot))
        }
    }

    fun triggerShutterAction() {
        firmClick()
        if (uiState.intervalometerRunning) {
            stopIntervalometer()
            return
        }
        if (uiState.countdownSecondsRemaining > 0) {
            countdownJob?.cancel()
            countdownJob = null
            viewModel.setCountdownSeconds(0)
            return
        }
        if (uiState.captureMode == CaptureMode.PHOTO) {
            if (uiState.selfTimer != SelfTimerOption.OFF) {
                countdownJob?.cancel()
                val totalSec = uiState.selfTimer.seconds
                countdownJob = coroutineScope.launch {
                    for (rem in totalSec downTo 1) {
                        viewModel.setCountdownSeconds(rem)
                        softTick()
                        delay(1000L)
                    }
                    viewModel.setCountdownSeconds(0)
                    fireImmediatePhotoCapture()
                }
            } else {
                fireImmediatePhotoCapture()
            }
        } else {
            if (uiState.isRecordingVideo) {
                cameraController.stopVideoRecording()
            } else {
                val enableAudio = uiState.recordAudioEnabled && hasAudioPermission
                cameraController.startVideoRecording(
                    enableAudio = enableAudio,
                    onStarted = viewModel::onVideoRecordingStarted,
                    onDurationTick = viewModel::onVideoDurationUpdated,
                    onFinalized = { uri ->
                        viewModel.onVideoRecordingFinalized(uri, videoSavedMsg)
                    },
                    onError = viewModel::postStatusMessage
                )
            }
        }
    }

    // Volume Up / Down hardware shutter trigger (always invokes latest state)
    val latestShutterAction by rememberUpdatedState(newValue = { triggerShutterAction() })
    LaunchedEffect(volumeShutterEvents, uiState.volumeButtonShutter) {
        if (!uiState.volumeButtonShutter) return@LaunchedEffect
        volumeShutterEvents.collect {
            latestShutterAction()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uiState.capabilities.supportsZoom) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (uiState.capabilities.supportsZoom && zoomChange != 1f) {
                            cameraController.zoomByScaleFactor(zoomChange)
                        }
                    }
                }
                .pointerInput(previewViewRef, uiState.aeAfLocked) {
                    detectTapGestures(
                        onTap = { offset ->
                            val pv = previewViewRef ?: return@detectTapGestures
                            viewModel.closeDrawer()
                            focusReticleOffset = offset
                            val wasLocked = uiState.aeAfLocked
                            viewModel.onTapFocusInvoked()
                            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                            cameraController.tapToFocus(point)
                            if (wasLocked) {
                                viewModel.postStatusMessage(aeAfUnlockedMsg)
                            }
                        },
                        onLongPress = { offset ->
                            val pv = previewViewRef ?: return@detectTapGestures
                            firmClick()
                            viewModel.closeDrawer()
                            focusReticleOffset = offset
                            viewModel.setAeAfLocked(true)
                            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                            cameraController.lockFocusAndExposure(point)
                            viewModel.postStatusMessage(aeAfLockedMsg)
                        }
                    )
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                            val w = right - left
                            val h = bottom - top
                            if (w > 0 && h > 0 && (previewSize.first != w || previewSize.second != h)) {
                                previewSize = Pair(w, h)
                            }
                        }
                        previewViewRef = this
                    }
                },
                update = { pv ->
                    if (previewViewRef !== pv) {
                        previewViewRef = pv
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("camera_preview_view")
            )

            ViewfinderAssistBitmapOverlay(bitmap = telemetry.assistOverlay)

            AspectRatioMaskOverlay(aspectRatio = uiState.aspectRatio)

            CompositionGridOverlay(guide = uiState.gridGuide)

            if (uiState.gridGuide != GridGuide.OFF) {
                HorizonLevelIndicator()
            }

            FocusReticleOverlay(
                focusPoint = focusReticleOffset,
                isManualMode = uiState.manualFocusEnabled,
                isLocked = uiState.aeAfLocked
            )

            CountdownTimerOverlay(
                secondsRemaining = uiState.countdownSecondsRemaining,
                onCancel = {
                    countdownJob?.cancel()
                    countdownJob = null
                    viewModel.setCountdownSeconds(0)
                }
            )

            AnimatedVisibility(
                visible = showShutterFlash,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBlack.copy(alpha = 0.72f))
                )
            }
        }

        CameraTopHudBar(
            state = uiState,
            onToggleLivePhoto = {
                softTick()
                val willEnable = !uiState.livePhotoEnabled
                viewModel.setLivePhotoEnabled(willEnable)
                viewModel.postStatusMessage(if (willEnable) liveOnMsg else liveOffMsg)
            },
            onCycleTimer = {
                softTick()
                viewModel.cycleSelfTimer()
            },
            onCycleFlash = {
                softTick()
                viewModel.cycleFlashMode()
            },
            onCycleGrid = {
                softTick()
                viewModel.cycleGridGuide()
            },
            onOpenSettings = { viewModel.toggleDrawer(ActiveDrawer.SETTINGS) },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (uiState.showHistogram && uiState.captureMode == CaptureMode.PHOTO) {
            LiveHistogramOverlay(
                data = telemetry.histogram,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(start = 14.dp, top = 58.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = uiState.isCapturingLivePost,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiveCapturingBadge()
            }

            AnimatedVisibility(
                visible = uiState.aeAfLocked,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                AeAfLockBadge(
                    onUnlock = {
                        softTick()
                        viewModel.setAeAfLocked(false)
                        focusReticleOffset = null
                        cameraController.unlockFocusAndExposure()
                        viewModel.postStatusMessage(aeAfUnlockedMsg)
                    }
                )
            }

            AnimatedVisibility(
                visible = uiState.intervalometerRunning,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                IntervalometerStatusPill(
                    shotsTaken = uiState.intervalometerShotCount,
                    totalShots = uiState.intervalometer.totalShots,
                    intervalSeconds = uiState.intervalometer.intervalSeconds,
                    onStop = { stopIntervalometer() }
                )
            }

            AnimatedVisibility(
                visible = uiState.statusMessage != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 }
            ) {
                uiState.statusMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(OpticalWhite)
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                            .testTag("camera_status_pill")
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianBlack
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(NimzzBrushes.bottomScrim)
                .padding(top = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZoomSelectorBar(
                capabilities = uiState.capabilities,
                currentZoom = uiState.zoomRatio,
                onSelectZoom = { target -> cameraController.setZoomRatio(target) },
                modifier = Modifier.padding(bottom = 14.dp)
            )

            AnimatedVisibility(
                visible = uiState.activeDrawer == ActiveDrawer.FILTERS &&
                    uiState.captureMode == CaptureMode.PHOTO,
                enter = fadeIn() + slideInVertically { it / 3 },
                exit = fadeOut() + slideOutVertically { it / 3 }
            ) {
                FilterPresetDrawer(
                    presets = allPresets,
                    activePresetId = uiState.activePresetId,
                    intensity = uiState.filterIntensity,
                    onSelectPreset = { presetId ->
                        softTick()
                        viewModel.selectPreset(presetId)
                    },
                    onIntensityChange = viewModel::setFilterIntensity,
                    onOpenCreatePreset = { showCreatePresetDialog = true },
                    onDeleteCustomPreset = viewModel::deleteCustomPreset,
                    latestMediaUri = uiState.latestMediaUri,
                    latestMediaIsVideo = uiState.latestMediaIsVideo
                )
            }

            AnimatedVisibility(
                visible = uiState.activeDrawer == ActiveDrawer.MANUAL,
                enter = fadeIn() + slideInVertically { it / 3 },
                exit = fadeOut() + slideOutVertically { it / 3 }
            ) {
                ManualControlDrawer(
                    state = uiState,
                    onExposureIndexChange = viewModel::setExposureIndex,
                    onManualExposureToggle = viewModel::setManualExposureEnabled,
                    onManualIsoChange = viewModel::setManualIso,
                    onManualShutterChange = viewModel::setManualShutterNs,
                    onWhiteBalanceModeChange = viewModel::setWhiteBalanceMode,
                    onWhiteBalanceKelvinChange = viewModel::setWhiteBalanceKelvin,
                    onManualFocusToggle = viewModel::setManualFocusEnabled,
                    onManualFocusProgressChange = viewModel::setManualFocusProgress,
                    onToggleFocusPeaking = viewModel::setShowFocusPeaking
                )
            }

            CameraBottomDeck(
                state = uiState,
                activePresetCode = allPresets.firstOrNull { it.id == uiState.activePresetId }?.shortCode
                    ?: "STD",
                isFilterActive = uiState.activePresetId != BuiltInPresets.ORIGINAL_ID &&
                    uiState.filterIntensity > 0.01f,
                onSelectMode = { mode ->
                    if (mode != uiState.captureMode) softTick()
                    viewModel.setCaptureMode(mode)
                    if (mode == CaptureMode.VIDEO && !hasAudioPermission && uiState.recordAudioEnabled) {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onToggleManual = {
                    softTick()
                    viewModel.toggleDrawer(ActiveDrawer.MANUAL)
                },
                onToggleFilters = {
                    softTick()
                    viewModel.toggleDrawer(ActiveDrawer.FILTERS)
                },
                onShutterClick = { triggerShutterAction() },
                onSwitchCamera = {
                    softTick()
                    viewModel.toggleLensFacing()
                },
                onOpenGallery = onOpenGallery
            )
        }
    }

    if (uiState.activeDrawer == ActiveDrawer.SETTINGS) {
        CameraSettingsSheet(
            state = uiState,
            hasAudioPermission = hasAudioPermission,
            onDismiss = viewModel::closeDrawer,
            onSelectLanguage = viewModel::setAppLanguage,
            onSelectResolution = viewModel::selectResolution,
            onSelectPhoneMode = viewModel::selectPhoneMode,
            onSelectGrid = viewModel::setGridGuide,
            onSelectAspectRatio = viewModel::setAspectRatio,
            onToggleLivePhoto = viewModel::setLivePhotoEnabled,
            onToggleLivePhotoAudio = viewModel::setLivePhotoAudio,
            onToggleHistogram = viewModel::setShowHistogram,
            onToggleZebra = viewModel::setShowZebraStripes,
            onToggleFocusPeaking = viewModel::setShowFocusPeaking,
            onSelectPeakingColor = viewModel::setFocusPeakingColor,
            onToggleVolumeShutter = viewModel::setVolumeButtonShutter,
            onUpdateIntervalometer = viewModel::updateIntervalometerConfig,
            onStartStopIntervalometer = { startIntervalometer() },
            onSelectFps = viewModel::selectFps,
            onSelectVideoQuality = viewModel::selectVideoQuality,
            onSelectStabilizer = viewModel::selectStabilizerMode,
            onToggleStabilizerFlip = viewModel::setStabilizerFlip,
            onToggleSteadyShutter = viewModel::setSteadyShutter,
            onToggleRecordAudio = viewModel::setRecordAudioEnabled,
            onRequestAudioPermission = {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        )
    }

    if (showCreatePresetDialog) {
        CreateCustomPresetDialog(
            initialParams = activeGradeParams,
            onDismiss = { showCreatePresetDialog = false },
            onSave = { name, params ->
                viewModel.saveCustomPreset(name, params)
                showCreatePresetDialog = false
            }
        )
    }
}

@Composable
private fun CameraBottomDeck(
    state: CameraUiState,
    activePresetCode: String,
    isFilterActive: Boolean,
    onSelectMode: (CaptureMode) -> Unit,
    onToggleManual: () -> Unit,
    onToggleFilters: () -> Unit,
    onShutterClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 4.dp, bottom = 16.dp, start = 22.dp, end = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                val manualHighlight = state.activeDrawer == ActiveDrawer.MANUAL ||
                    state.hasAnyProManualActive
                QuickControlChip(
                    icon = FaIcon.PlusMinus,
                    label = when {
                        state.manualExposureEnabled -> "ISO${state.manualIso}"
                        state.exposureIndex != 0 -> "EV ${formatEvValue(state.currentEv)}"
                        state.whiteBalanceMode != WhiteBalanceMode.AUTO -> {
                            if (state.whiteBalanceMode == WhiteBalanceMode.KELVIN) "${state.whiteBalanceKelvin}K" else "WB"
                        }
                        state.manualFocusEnabled -> "MF"
                        else -> stringResource(R.string.label_manual)
                    },
                    highlighted = manualHighlight,
                    onClick = onToggleManual,
                    contentDescription = stringResource(R.string.action_toggle_manual),
                    modifier = Modifier.testTag("manual_controls_button")
                )
            }

            ModeSwitcher(
                captureMode = state.captureMode,
                enabled = !state.isRecordingVideo,
                onSelectMode = onSelectMode
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (state.captureMode == CaptureMode.PHOTO) {
                    QuickControlChip(
                        icon = FaIcon.Film,
                        label = activePresetCode,
                        highlighted = state.activeDrawer == ActiveDrawer.FILTERS || isFilterActive,
                        onClick = onToggleFilters,
                        contentDescription = stringResource(R.string.action_toggle_filters),
                        modifier = Modifier.testTag("filter_drawer_button")
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AnodizedSurface)
                    .border(1.dp, HairlineTitanium, RoundedCornerShape(16.dp))
                    .clickable(enabled = !state.isRecordingVideo, onClick = onOpenGallery)
                    .testTag("open_gallery_button"),
                contentAlignment = Alignment.Center
            ) {
                if (state.latestMediaUri != null) {
                    MediaThumb(
                        uri = state.latestMediaUri,
                        isVideo = state.latestMediaIsVideo,
                        contentDescription = stringResource(R.string.action_open_gallery),
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(ObsidianBlack.copy(alpha = 0.78f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                if (state.latestMediaIsVideo) FaIcon.Play else FaIcon.Images
                            ),
                            contentDescription = null,
                            tint = OpticalWhite,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                } else {
                    Icon(
                        painter = painterResource(FaIcon.Images),
                        contentDescription = stringResource(R.string.action_open_gallery),
                        tint = SilverEngraving,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            ShutterReleaseButton(
                captureMode = state.captureMode,
                isCapturingPhoto = state.isCapturingPhoto,
                isRecordingVideo = state.isRecordingVideo,
                recordingDurationMs = state.recordingDurationMs,
                onClick = onShutterClick
            )

            val canSwitchCamera = state.capabilities.hasBackCamera &&
                state.capabilities.hasFrontCamera &&
                !state.isRecordingVideo
            if (state.capabilities.hasBackCamera && state.capabilities.hasFrontCamera) {
                IconButton(
                    onClick = onSwitchCamera,
                    enabled = canSwitchCamera,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(AnodizedSurface)
                        .border(1.dp, HairlineTitanium, CircleShape)
                        .testTag("switch_camera_button")
                ) {
                    Icon(
                        painter = painterResource(FaIcon.CameraRotate),
                        contentDescription = stringResource(R.string.action_switch_camera),
                        tint = if (canSwitchCamera) OpticalWhite else MutedTitanium,
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(56.dp))
            }
        }
    }
}

@Composable
private fun ShutterReleaseButton(
    captureMode: CaptureMode,
    isCapturingPhoto: Boolean,
    isRecordingVideo: Boolean,
    recordingDurationMs: Long,
    onClick: () -> Unit
) {
    val contentDesc = when {
        captureMode == CaptureMode.PHOTO -> stringResource(R.string.action_capture_photo)
        isRecordingVideo -> stringResource(R.string.action_stop_recording)
        else -> stringResource(R.string.action_start_recording)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "shutter_press_scale"
    )
    val innerSize by animateDpAsState(
        targetValue = when {
            isRecordingVideo -> 30.dp
            captureMode == CaptureMode.PHOTO -> 64.dp
            else -> 62.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_inner_size"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecordingVideo) 8.dp else 40.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_inner_corner"
    )
    val innerColor by animateColorAsState(
        targetValue = if (captureMode == CaptureMode.PHOTO) OpticalWhite else LeicaCrimson,
        label = "shutter_inner_color"
    )

    Box(
        modifier = Modifier
            .size(84.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics { contentDescription = contentDesc }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isCapturingPhoto,
                onClick = onClick
            )
            .testTag("shutter_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = if (isRecordingVideo) LeicaCrimson.copy(alpha = 0.28f) else OpticalWhite,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke)
            )
            if (isRecordingVideo) {
                val sweep = ((recordingDurationMs % 60000L) / 60000f) * 360f
                drawArc(
                    color = LeicaCrimson,
                    startAngle = -90f,
                    sweepAngle = sweep.coerceAtLeast(2f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }

        if (isCapturingPhoto) {
            CircularProgressIndicator(
                color = OpticalWhite,
                strokeWidth = 2.dp,
                modifier = Modifier.size(30.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(RoundedCornerShape(innerCorner))
                    .background(innerColor)
            )
        }
    }
}

@Composable
private fun ModeSwitcher(
    captureMode: CaptureMode,
    enabled: Boolean,
    onSelectMode: (CaptureMode) -> Unit
) {
    val segmentWidth: Dp = 78.dp
    val segmentHeight: Dp = 34.dp
    val isVideo = captureMode == CaptureMode.VIDEO
    val indicatorOffset by animateDpAsState(
        targetValue = if (isVideo) segmentWidth else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "mode_indicator_offset"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (isVideo) LeicaCrimson else OpticalWhite,
        label = "mode_indicator_color"
    )

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(ScrimDark)
            .border(0.75.dp, HairlineTitanium, CircleShape)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .size(width = segmentWidth, height = segmentHeight)
                .clip(CircleShape)
                .background(indicatorColor)
        )
        Row {
            ModeSegment(
                label = stringResource(R.string.mode_photo),
                selected = !isVideo,
                selectedContentColor = ObsidianBlack,
                enabled = enabled,
                onClick = { onSelectMode(CaptureMode.PHOTO) },
                modifier = Modifier
                    .size(width = segmentWidth, height = segmentHeight)
                    .testTag("mode_photo_tab")
            )
            ModeSegment(
                label = stringResource(R.string.mode_video),
                selected = isVideo,
                selectedContentColor = OpticalWhite,
                enabled = enabled,
                onClick = { onSelectMode(CaptureMode.VIDEO) },
                modifier = Modifier
                    .size(width = segmentWidth, height = segmentHeight)
                    .testTag("mode_video_tab")
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    selectedContentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                selected -> selectedContentColor
                enabled -> SilverEngraving
                else -> MutedTitanium
            }
        )
    }
}

@Composable
private fun QuickControlChip(
    @DrawableRes icon: Int,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (highlighted) TelemetryAmber.copy(alpha = 0.16f) else ScrimDark)
            .border(
                width = 0.85.dp,
                color = if (highlighted) TelemetryAmber.copy(alpha = 0.75f) else HairlineTitanium,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = if (highlighted) TelemetryAmber else SilverEngraving,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) OpticalWhite else SilverEngraving,
            maxLines = 1
        )
    }
}

@Composable
private fun CameraPermissionGate(
    onGrantClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 28.dp, vertical = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(LeicaCrimson)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Nimzz",
                style = MaterialTheme.typography.titleMedium,
                color = OpticalWhite
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(190.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCornerBrackets(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        arm = 34.dp.toPx(),
                        color = OpticalWhite,
                        strokeWidth = 2.dp.toPx()
                    )
                }
                Icon(
                    painter = painterResource(FaIcon.Camera),
                    contentDescription = null,
                    tint = OpticalWhite,
                    modifier = Modifier.size(46.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.permission_camera_title),
            style = MaterialTheme.typography.headlineSmall,
            color = OpticalWhite
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_camera_rationale),
            style = MaterialTheme.typography.bodyMedium,
            color = SilverEngraving
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onGrantClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = OpticalWhite,
                contentColor = ObsidianBlack
            ),
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("grant_camera_permission_button")
        ) {
            Text(
                text = stringResource(R.string.permission_camera_grant),
                style = MaterialTheme.typography.labelLarge
            )
        }
        TextButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("open_app_settings_button")
        ) {
            Text(
                text = stringResource(R.string.permission_open_settings),
                style = MaterialTheme.typography.labelLarge,
                color = SilverEngraving
            )
        }
    }
}
