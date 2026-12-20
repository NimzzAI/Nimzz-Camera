package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.RggbChannelVector
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.example.filter.GlCameraSurfaceProcessor
import com.example.filter.GyroStabilizer
import com.example.filter.GpuPhotoRenderer
import com.example.filter.MediaStorageHelper
import com.example.model.CameraCapabilities
import com.example.model.CaptureAspectRatio
import com.example.model.CaptureMode
import com.example.model.ColorGradeParams
import com.example.model.FlashMode
import com.example.model.FocusPeakingColor
import com.example.model.FpsOption
import com.example.model.PhoneMode
import com.example.model.VideoQualityOption
import com.example.model.ResolutionOption
import com.example.model.WhiteBalanceMode
import com.example.model.kelvinToRggbGains
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private class ColorGradeCameraEffect(
    targets: Int,
    executor: Executor,
    surfaceProcessor: SurfaceProcessor,
    errorListener: Consumer<Throwable>
) : CameraEffect(targets, executor, surfaceProcessor, errorListener)

private data class SessionBindConfig(
    val lensFacing: Int,
    val captureMode: CaptureMode,
    val resolutionKey: String?,
    val fpsOption: FpsOption?,
    val previewStabilization: Boolean,
    val videoStabilization: Boolean,
    val useLegacyGlEffect: Boolean,
    val phoneMode: PhoneMode?,
    val softStabilizer: Boolean,
    val videoQualityKey: String?,
    val bindImageAnalysis: Boolean
)

/**
 * Core native CameraX + Camera2 Interop controller for Nimzz Camera.
 * - On Android 13+ (API 33+): real-time GPU preview filters run via hardware AGSL RenderEffect
 *   directly on PreviewView (avoiding secondary EGL window surface issues on virtual GPUs).
 * - On Android 7–12 (API 24–32): real-time GPU preview filters run via [GlCameraSurfaceProcessor].
 * - Captured photos always use the OpenGL ES 2.0 [GpuPhotoRenderer] on all API levels.
 */
class NimzzCameraController(private val appContext: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCaptureUseCase: ImageCapture? = null
    private var videoCaptureUseCase: VideoCapture<Recorder>? = null
    private var imageAnalysisUseCase: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private var zoomObserver: Observer<ZoomState>? = null

    private var surfaceProcessor: GlCameraSurfaceProcessor? = null
    private var legacyGlEffectFailed = false
    private var lastBoundConfig: SessionBindConfig? = null
    private var manualOptionsCurrentlyApplied = false
    private var extensionsManager: ExtensionsManager? = null
    private var extensionsUnavailable = false
    private var softStabilizerFailed = false
    private var processorFiltersEnabled = true
    private var wantMotionSensor = false
    private var wantLivePhotoRecorder = false
    private var livePhotoAudioFlag = false
    private var observedOwner: LifecycleOwner? = null
    private val gyroStabilizer = GyroStabilizer(appContext)
    private val livePhotoRecorder = LivePhotoRecorder(appContext)
    private val viewfinderAnalyzer = ViewfinderAnalyzer()

    @Volatile
    private var onTelemetryCallback: ((ViewfinderTelemetry) -> Unit)? = null

    // Cache inspected capabilities per camera ID so hardware probing runs once per lens.
    private val capabilitiesCache = HashMap<String, CameraCapabilities>()

    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(appContext)

    @Volatile
    private var currentLensFacing: Int = CameraSelector.LENS_FACING_BACK

    @Volatile
    private var currentFilterParams: ColorGradeParams = ColorGradeParams()

    fun updateLiveFilterParams(params: ColorGradeParams) {
        currentFilterParams = params
        if (processorFiltersEnabled) {
            surfaceProcessor?.activeParams = params
        }
    }

    fun updateViewfinderAssists(
        histogramEnabled: Boolean,
        zebraEnabled: Boolean,
        focusPeakingEnabled: Boolean,
        focusPeakingColor: FocusPeakingColor,
        onTelemetry: (ViewfinderTelemetry) -> Unit
    ) {
        viewfinderAnalyzer.histogramEnabled = histogramEnabled
        viewfinderAnalyzer.zebraEnabled = zebraEnabled
        viewfinderAnalyzer.focusPeakingEnabled = focusPeakingEnabled
        viewfinderAnalyzer.focusPeakingColor = focusPeakingColor
        onTelemetryCallback = onTelemetry
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        captureMode: CaptureMode,
        flashMode: FlashMode,
        selectedResolution: ResolutionOption?,
        selectedPhoneMode: PhoneMode?,
        selectedFps: FpsOption?,
        previewStabilizationEnabled: Boolean,
        videoStabilizationEnabled: Boolean,
        selectedVideoQuality: VideoQualityOption?,
        softStabilizerEnabled: Boolean,
        stabilizerFlipDirection: Boolean,
        steadyShutterEnabled: Boolean,
        livePhotoEnabled: Boolean,
        livePhotoAudioEnabled: Boolean,
        needsAnalysisOverlay: Boolean,
        onCapabilitiesDetected: (CameraCapabilities) -> Unit,
        onZoomChanged: (Float) -> Unit,
        onError: (String) -> Unit
    ) {
        currentLensFacing = lensFacing

        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener({
            val provider = try {
                providerFuture.get()
            } catch (e: Exception) {
                Log.e(TAG, "Unable to acquire ProcessCameraProvider", e)
                onError("Unable to initialize camera provider.")
                return@addListener
            }
            cameraProvider = provider

            withExtensions(provider) { extManager ->

            val selector = resolveSelector(provider, lensFacing)
            if (selector == null) {
                onError("No usable camera sensor detected on this device.")
                return@withExtensions
            }

            val capabilities = try {
                val cameraInfo = provider.getCameraInfo(selector)
                val cacheKey = runCatching { Camera2CameraInfo.from(cameraInfo).cameraId }
                    .getOrDefault("lens_$currentLensFacing")
                capabilitiesCache.getOrPut(cacheKey) {
                    CameraCapabilityDetector.inspect(provider, cameraInfo)
                        .copy(
                            supportedPhoneModes = detectPhoneModes(extManager, selector),
                            hasGyroscope = gyroStabilizer.isAvailable
                        )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Capability inspection fallback: ${e.message}")
                CameraCapabilities(supportsVideoRecording = false)
            }
            onCapabilitiesDetected(capabilities)

            val effectivePhoneMode = selectedPhoneMode?.takeIf {
                extManager != null &&
                    captureMode == CaptureMode.PHOTO &&
                    capabilities.supportedPhoneModes.contains(it)
            }

            val effectiveResolution = selectedResolution
                ?.takeIf { sel -> capabilities.supportedPhotoResolutions.any { it.key == sel.key } }
                ?: capabilities.defaultPhotoResolution

            val effectiveFps = selectedFps
                ?.takeIf { sel -> capabilities.supportedVideoFpsOptions.contains(sel) }
                ?: capabilities.supportedVideoFpsOptions.firstOrNull { it.maxFps == 30 }
                ?: capabilities.supportedVideoFpsOptions.firstOrNull()

            val effectiveVideoQuality = selectedVideoQuality
                ?.takeIf { sel -> capabilities.supportedVideoQualities.any { it.key == sel.key } }
                ?: capabilities.defaultVideoQuality

            val effectiveSoftStab = softStabilizerEnabled &&
                captureMode == CaptureMode.VIDEO &&
                currentLensFacing == CameraSelector.LENS_FACING_BACK &&
                capabilities.supportsGyroStabilizer &&
                capabilities.supportsVideoRecording &&
                !softStabilizerFailed

            val effectivePreviewStab =
                capabilities.supportsPreviewStabilization &&
                    previewStabilizationEnabled &&
                    effectivePhoneMode == null &&
                    !effectiveSoftStab
            val effectiveVideoStab =
                capabilities.supportsVideoStabilization &&
                    videoStabilizationEnabled &&
                    !effectiveSoftStab

            val effectiveLivePhoto = livePhotoEnabled &&
                captureMode == CaptureMode.PHOTO &&
                effectivePhoneMode == null

            val bindImageAnalysis = effectivePhoneMode == null &&
                (effectiveLivePhoto || (needsAnalysisOverlay && captureMode == CaptureMode.PHOTO))

            applyMotionSensors(
                lifecycleOwner = lifecycleOwner,
                capabilities = capabilities,
                flip = stabilizerFlipDirection,
                wanted = effectiveSoftStab ||
                    (steadyShutterEnabled && captureMode == CaptureMode.PHOTO),
                wantLivePhoto = effectiveLivePhoto,
                liveAudio = livePhotoAudioEnabled
            )

            // On API 33+, AGSL RenderEffect handles live GPU preview directly on PreviewView.
            // Use CameraX SurfaceProcessor only on API 24-32.
            val useLegacyGlEffect = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                captureMode == CaptureMode.PHOTO &&
                effectivePhoneMode == null &&
                !legacyGlEffectFailed

            val desiredConfig = SessionBindConfig(
                lensFacing = currentLensFacing,
                captureMode = captureMode,
                resolutionKey = if (captureMode == CaptureMode.PHOTO) effectiveResolution?.key else null,
                fpsOption = if (captureMode == CaptureMode.VIDEO) effectiveFps else null,
                previewStabilization = effectivePreviewStab,
                videoStabilization = effectiveVideoStab,
                useLegacyGlEffect = useLegacyGlEffect,
                phoneMode = effectivePhoneMode,
                softStabilizer = effectiveSoftStab,
                videoQualityKey = if (captureMode == CaptureMode.VIDEO) effectiveVideoQuality?.key else null,
                bindImageAnalysis = bindImageAnalysis
            )

            // Skip redundant rebind when active session already matches desired config.
            if (activeCamera != null && lastBoundConfig == desiredConfig) {
                applyFlashMode(flashMode)
                return@withExtensions
            }

            val bound = tryBindSession(
                provider = provider,
                lifecycleOwner = lifecycleOwner,
                selector = selector,
                previewView = previewView,
                captureMode = captureMode,
                flashMode = flashMode,
                capabilities = capabilities,
                resolution = effectiveResolution,
                fps = effectiveFps,
                previewStab = effectivePreviewStab,
                videoStab = effectiveVideoStab,
                useLegacyGlEffect = useLegacyGlEffect,
                phoneMode = effectivePhoneMode,
                extensionsManager = extManager,
                softStabilizer = effectiveSoftStab,
                videoQuality = effectiveVideoQuality,
                bindImageAnalysis = bindImageAnalysis,
                onZoomChanged = onZoomChanged
            )

            if (bound) {
                lastBoundConfig = desiredConfig
                return@withExtensions
            }

            // Progressive safe fallback on restricted hardware
            if (useLegacyGlEffect) {
                legacyGlEffectFailed = true
                releaseSurfaceProcessor()
            }
            if (effectiveSoftStab) {
                softStabilizerFailed = true
                releaseSurfaceProcessor()
                onError("Gyro stabilizer could not start on this phone. Using the standard camera.")
            }
            val fallbackBound = tryBindSession(
                provider = provider,
                lifecycleOwner = lifecycleOwner,
                selector = selector,
                previewView = previewView,
                captureMode = captureMode,
                flashMode = flashMode,
                capabilities = capabilities,
                resolution = null,
                fps = null,
                previewStab = false,
                videoStab = false,
                useLegacyGlEffect = false,
                phoneMode = null,
                extensionsManager = null,
                softStabilizer = false,
                videoQuality = null,
                bindImageAnalysis = false,
                onZoomChanged = onZoomChanged
            )
            if (fallbackBound) {
                lastBoundConfig = desiredConfig.copy(
                    resolutionKey = null,
                    fpsOption = null,
                    previewStabilization = false,
                    videoStabilization = false,
                    useLegacyGlEffect = false,
                    phoneMode = null,
                    softStabilizer = false,
                    videoQualityKey = null,
                    bindImageAnalysis = false
                )
                if (effectivePhoneMode != null) {
                    onError("This phone mode could not start. Using the standard camera.")
                }
            } else {
                onError("Unable to start camera session on this device.")
            }
            }
        }, mainExecutor)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun tryBindSession(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        selector: CameraSelector,
        previewView: PreviewView,
        captureMode: CaptureMode,
        flashMode: FlashMode,
        capabilities: CameraCapabilities,
        resolution: ResolutionOption?,
        fps: FpsOption?,
        previewStab: Boolean,
        videoStab: Boolean,
        useLegacyGlEffect: Boolean,
        phoneMode: PhoneMode?,
        extensionsManager: ExtensionsManager?,
        softStabilizer: Boolean,
        videoQuality: VideoQualityOption?,
        bindImageAnalysis: Boolean,
        onZoomChanged: (Float) -> Unit
    ): Boolean {
        return try {
            detachZoomObserver()

            val previewBuilder = Preview.Builder()
            if (previewStab) {
                previewBuilder.setPreviewStabilizationEnabled(true)
            }
            if (captureMode == CaptureMode.VIDEO && fps != null) {
                val range = Range(fps.minFps, fps.maxFps)
                Camera2Interop.Extender(previewBuilder)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, range)
            }

            val preview = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            previewUseCase = preview

            val useCaseGroupBuilder = UseCaseGroup.Builder().addUseCase(preview)
            if (previewView.width > 0 && previewView.height > 0) {
                previewView.viewPort?.let { useCaseGroupBuilder.setViewPort(it) }
            }

            processorFiltersEnabled = !softStabilizer
            if (useLegacyGlEffect || softStabilizer) {
                val processor = ensureSurfaceProcessor()
                processor.activeParams = if (softStabilizer) ColorGradeParams() else currentFilterParams
                processor.stabilizer = gyroStabilizer
                processor.stabilizerEnabled = softStabilizer
                val effectTargets = if (softStabilizer) {
                    CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE
                } else {
                    CameraEffect.PREVIEW
                }
                val effect = ColorGradeCameraEffect(
                    targets = effectTargets,
                    executor = processor.glExecutor,
                    surfaceProcessor = processor,
                    errorListener = Consumer { err ->
                        Log.e(TAG, "GPU SurfaceProcessor error: ${err.message}", err)
                        if (softStabilizer) {
                            softStabilizerFailed = true
                        } else {
                            legacyGlEffectFailed = true
                        }
                    }
                )
                useCaseGroupBuilder.addEffect(effect)
            }

            if (captureMode == CaptureMode.PHOTO) {
                videoCaptureUseCase = null
                val imageBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(mapFlashToImageCapture(flashMode))

                if (resolution != null) {
                    val selectorBuilder = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(resolution.width, resolution.height),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                    if (resolution.isHighRes && phoneMode == null) {
                        selectorBuilder.setAllowedResolutionMode(
                            ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE
                        )
                    }
                    imageBuilder.setResolutionSelector(selectorBuilder.build())
                }

                val imageCapture = imageBuilder.build()
                imageCaptureUseCase = imageCapture
                useCaseGroupBuilder.addUseCase(imageCapture)

                if (bindImageAnalysis) {
                    val analysisSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(960, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(analysisSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .build()
                    analysis.setAnalyzer(analysisExecutor) { proxy ->
                        try {
                            val mirror = currentLensFacing == CameraSelector.LENS_FACING_FRONT
                            if (wantLivePhotoRecorder) {
                                livePhotoRecorder.offerFrame(proxy, mirror)
                            }
                            if (viewfinderAnalyzer.isAnyAssistActive) {
                                viewfinderAnalyzer.analyze(proxy, mirror) { telemetry ->
                                    mainExecutor.execute {
                                        onTelemetryCallback?.invoke(telemetry)
                                    }
                                }
                            }
                        } finally {
                            proxy.close()
                        }
                    }
                    imageAnalysisUseCase = analysis
                    useCaseGroupBuilder.addUseCase(analysis)
                } else {
                    imageAnalysisUseCase = null
                }
            } else {
                imageCaptureUseCase = null
                imageAnalysisUseCase = null
                if (capabilities.supportsVideoRecording) {
                    val targetQuality = when (videoQuality?.key) {
                        "UHD" -> Quality.UHD
                        "HD" -> Quality.HD
                        "SD" -> Quality.SD
                        else -> Quality.FHD
                    }
                    val qualitySelector = QualitySelector.from(
                        targetQuality,
                        FallbackStrategy.lowerQualityOrHigherThan(targetQuality)
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()

                    val videoBuilder = VideoCapture.Builder(recorder)
                    if (videoStab) {
                        videoBuilder.setVideoStabilizationEnabled(true)
                    }
                    if (fps != null) {
                        val range = Range(fps.minFps, fps.maxFps)
                        Camera2Interop.Extender(videoBuilder)
                            .setCaptureRequestOption(
                                CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                                range
                            )
                    }
                    val videoCapture = videoBuilder.build()
                    videoCaptureUseCase = videoCapture
                    useCaseGroupBuilder.addUseCase(videoCapture)
                } else {
                    // Virtual/emulated camera reports no video EncoderProfiles; bind Preview only
                    // without invoking VideoCapture so CapabilitiesByQuality errors are avoided.
                    videoCaptureUseCase = null
                }
            }

            val bindSelector = if (phoneMode != null && extensionsManager != null) {
                extensionsManager.getExtensionEnabledCameraSelector(
                    selector,
                    phoneMode.toExtensionMode()
                )
            } else {
                selector
            }

            provider.unbindAll()
            val camera = provider.bindToLifecycle(
                lifecycleOwner,
                bindSelector,
                useCaseGroupBuilder.build()
            )
            activeCamera = camera
            manualOptionsCurrentlyApplied = false

            if (capabilities.hasFlashUnit) {
                camera.cameraControl.enableTorch(flashMode == FlashMode.TORCH)
            }

            val observer = Observer<ZoomState> { zoomState ->
                gyroStabilizer.zoomRatio = zoomState.zoomRatio
                onZoomChanged(zoomState.zoomRatio)
            }
            zoomObserver = observer
            camera.cameraInfo.zoomState.observe(lifecycleOwner, observer)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Camera bind attempt failed (legacyGl=$useLegacyGlEffect): ${e.message}", e)
            false
        }
    }

    private fun applyMotionSensors(
        lifecycleOwner: LifecycleOwner,
        capabilities: CameraCapabilities,
        flip: Boolean,
        wanted: Boolean,
        wantLivePhoto: Boolean,
        liveAudio: Boolean
    ) {
        gyroStabilizer.focalLengthMm = capabilities.focalLengthMm
        gyroStabilizer.sensorWidthMm = capabilities.sensorWidthMm
        gyroStabilizer.sensorOrientation = capabilities.sensorOrientation
        gyroStabilizer.flipDirection = flip
        wantMotionSensor = wanted
        val audioChanged = livePhotoAudioFlag != liveAudio
        wantLivePhotoRecorder = wantLivePhoto
        livePhotoAudioFlag = liveAudio
        if (observedOwner !== lifecycleOwner) {
            observedOwner = lifecycleOwner
            lifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    if (wantMotionSensor) gyroStabilizer.start()
                    if (wantLivePhotoRecorder) livePhotoRecorder.start(livePhotoAudioFlag)
                }

                override fun onStop(owner: LifecycleOwner) {
                    gyroStabilizer.stop()
                    livePhotoRecorder.stop()
                }
            })
        }
        if (wanted) gyroStabilizer.start() else gyroStabilizer.stop()
        if (wantLivePhoto) {
            if (audioChanged) livePhotoRecorder.stop()
            livePhotoRecorder.start(liveAudio)
        } else {
            livePhotoRecorder.stop()
        }
    }

    private fun withExtensions(
        provider: ProcessCameraProvider,
        block: (ExtensionsManager?) -> Unit
    ) {
        val cached = extensionsManager
        if (cached != null || extensionsUnavailable) {
            block(cached)
            return
        }
        val future = runCatching {
            ExtensionsManager.getInstanceAsync(appContext, provider)
        }.getOrNull()
        if (future == null) {
            extensionsUnavailable = true
            block(null)
            return
        }
        future.addListener({
            val manager = runCatching { future.get() }.getOrNull()
            if (manager == null) {
                extensionsUnavailable = true
            } else {
                extensionsManager = manager
            }
            block(manager)
        }, mainExecutor)
    }

    private fun detectPhoneModes(
        manager: ExtensionsManager?,
        selector: CameraSelector
    ): List<PhoneMode> {
        if (manager == null) return emptyList()
        return PhoneMode.entries.filter { mode ->
            runCatching {
                manager.isExtensionAvailable(selector, mode.toExtensionMode())
            }.getOrDefault(false)
        }
    }

    private fun PhoneMode.toExtensionMode(): Int = when (this) {
        PhoneMode.AUTO -> ExtensionMode.AUTO
        PhoneMode.HDR -> ExtensionMode.HDR
        PhoneMode.NIGHT -> ExtensionMode.NIGHT
        PhoneMode.BOKEH -> ExtensionMode.BOKEH
        PhoneMode.FACE_RETOUCH -> ExtensionMode.FACE_RETOUCH
    }

    private fun detachZoomObserver() {
        val observer = zoomObserver
        if (observer != null) {
            activeCamera?.cameraInfo?.zoomState?.removeObserver(observer)
            zoomObserver = null
        }
    }

    private fun resolveSelector(
        provider: ProcessCameraProvider,
        preferredLens: Int
    ): CameraSelector? {
        val primary = CameraSelector.Builder().requireLensFacing(preferredLens).build()
        if (runCatching { provider.hasCamera(primary) }.getOrDefault(false)) {
            return primary
        }
        val fallbackLens = if (preferredLens == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        val fallback = CameraSelector.Builder().requireLensFacing(fallbackLens).build()
        if (runCatching { provider.hasCamera(fallback) }.getOrDefault(false)) {
            currentLensFacing = fallbackLens
            return fallback
        }
        return null
    }

    private fun ensureSurfaceProcessor(): GlCameraSurfaceProcessor {
        return surfaceProcessor ?: GlCameraSurfaceProcessor().also { surfaceProcessor = it }
    }

    private fun releaseSurfaceProcessor() {
        surfaceProcessor?.release()
        surfaceProcessor = null
    }

    fun setZoomRatio(ratio: Float) {
        val camera = activeCamera ?: return
        val zoomState = camera.cameraInfo.zoomState.value ?: return
        val clamped = ratio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        camera.cameraControl.setZoomRatio(clamped)
    }

    fun zoomByScaleFactor(scaleFactor: Float) {
        val camera = activeCamera ?: return
        val zoomState = camera.cameraInfo.zoomState.value ?: return
        val target = (zoomState.zoomRatio * scaleFactor)
            .coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        camera.cameraControl.setZoomRatio(target)
    }

    fun setExposureCompensationIndex(index: Int) {
        val camera = activeCamera ?: return
        val state = camera.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return
        val range = state.exposureCompensationRange
        camera.cameraControl.setExposureCompensationIndex(index.coerceIn(range.lower, range.upper))
    }

    fun applyFlashMode(flashMode: FlashMode) {
        val camera = activeCamera
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            camera.cameraControl.enableTorch(flashMode == FlashMode.TORCH)
        }
        imageCaptureUseCase?.flashMode = mapFlashToImageCapture(flashMode)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyManualControls(
        manualFocusEnabled: Boolean,
        focusDistanceDiopters: Float,
        manualExposureEnabled: Boolean,
        iso: Int,
        exposureTimeNs: Long,
        whiteBalanceMode: WhiteBalanceMode,
        whiteBalanceKelvin: Int
    ) {
        val camera = activeCamera ?: return
        val anyManual = manualFocusEnabled || manualExposureEnabled || whiteBalanceMode != WhiteBalanceMode.AUTO
        if (!anyManual && !manualOptionsCurrentlyApplied) return

        runCatching {
            val c2Control = Camera2CameraControl.from(camera.cameraControl)
            val builder = CaptureRequestOptions.Builder()

            if (manualFocusEnabled) {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CameraMetadata.CONTROL_AF_MODE_OFF
                )
                builder.setCaptureRequestOption(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    focusDistanceDiopters.coerceAtLeast(0f)
                )
            }

            if (manualExposureEnabled && exposureTimeNs > 0L && iso > 0) {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CameraMetadata.CONTROL_AE_MODE_OFF
                )
                builder.setCaptureRequestOption(
                    CaptureRequest.SENSOR_SENSITIVITY,
                    iso
                )
                builder.setCaptureRequestOption(
                    CaptureRequest.SENSOR_EXPOSURE_TIME,
                    exposureTimeNs
                )
            }

            when (whiteBalanceMode) {
                WhiteBalanceMode.AUTO -> Unit
                WhiteBalanceMode.DAYLIGHT -> builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT
                )
                WhiteBalanceMode.CLOUDY -> builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                )
                WhiteBalanceMode.TUNGSTEN -> builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT
                )
                WhiteBalanceMode.FLUORESCENT -> builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT
                )
                WhiteBalanceMode.SHADE -> builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_SHADE
                )
                WhiteBalanceMode.KELVIN -> {
                    val gains = kelvinToRggbGains(whiteBalanceKelvin)
                    builder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AWB_MODE,
                        CameraMetadata.CONTROL_AWB_MODE_OFF
                    )
                    builder.setCaptureRequestOption(
                        CaptureRequest.COLOR_CORRECTION_MODE,
                        CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
                    )
                    builder.setCaptureRequestOption(
                        CaptureRequest.COLOR_CORRECTION_GAINS,
                        RggbChannelVector(gains[0], gains[1], gains[2], gains[3])
                    )
                }
            }

            c2Control.setCaptureRequestOptions(builder.build())
            manualOptionsCurrentlyApplied = anyManual
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun tapToFocus(meteringPoint: MeteringPoint) {
        val camera = activeCamera ?: return
        val action = FocusMeteringAction.Builder(
            meteringPoint,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        runCatching {
            camera.cameraControl.startFocusAndMetering(action)
        }
    }

    fun lockFocusAndExposure(meteringPoint: MeteringPoint) {
        val camera = activeCamera ?: return
        val action = FocusMeteringAction.Builder(
            meteringPoint,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .disableAutoCancel()
            .build()
        runCatching {
            camera.cameraControl.startFocusAndMetering(action)
        }
    }

    fun unlockFocusAndExposure() {
        val camera = activeCamera ?: return
        runCatching {
            camera.cameraControl.cancelFocusAndMetering()
        }
    }

    fun capturePhoto(
        scope: CoroutineScope,
        params: ColorGradeParams,
        steadyShutter: Boolean,
        aspectRatio: CaptureAspectRatio = CaptureAspectRatio.FULL,
        livePhotoEnabled: Boolean = false,
        onLiveCapturingChanged: (Boolean) -> Unit = {},
        onSaved: (Uri, Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        val imageCapture = imageCaptureUseCase
        if (imageCapture == null) {
            onError("Photo capture is not ready.")
            return
        }

        val mirrorFront = currentLensFacing == CameraSelector.LENS_FACING_FRONT
        val maxPhotoDimension = MediaStorageHelper.safeMaxPhotoDimension(appContext)
        val shouldCaptureLive = livePhotoEnabled && wantLivePhotoRecorder

        val shoot: () -> Unit = {
            val shutterPtsUs = System.nanoTime() / 1000L
            val liveClipDeferred = if (shouldCaptureLive) {
                onLiveCapturingChanged(true)
                scope.async(Dispatchers.IO) {
                    try {
                        livePhotoRecorder.captureClipAroundShutter(shutterPtsUs)
                    } finally {
                        withContext(Dispatchers.Main) {
                            onLiveCapturingChanged(false)
                        }
                    }
                }
            } else {
                null
            }

            imageCapture.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val jpegBytes = try {
                            if (image.planes.isEmpty()) {
                                null
                            } else {
                                val buffer = image.planes[0].buffer
                                ByteArray(buffer.remaining()).also { buffer.get(it) }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to read captured image buffer", e)
                            null
                        } finally {
                            image.close()
                        }

                        if (jpegBytes == null) {
                            liveClipDeferred?.cancel()
                            scope.launch(Dispatchers.Main) {
                                onLiveCapturingChanged(false)
                                onError("Failed to read captured image data.")
                            }
                            return
                        }

                        scope.launch(Dispatchers.IO) {
                            val needsBitmapProcessing = !params.isNeutral() ||
                                mirrorFront ||
                                aspectRatio != CaptureAspectRatio.FULL

                            val processedStillBytes: ByteArray? = if (!needsBitmapProcessing) {
                                jpegBytes
                            } else {
                                val decoded = MediaStorageHelper.decodeJpegBytesOriented(
                                    jpegBytes = jpegBytes,
                                    maxDimension = maxPhotoDimension,
                                    mirrorHorizontally = mirrorFront
                                )
                                if (decoded == null) {
                                    null
                                } else {
                                    val cropped = MediaStorageHelper.cropBitmapToAspectRatio(decoded, aspectRatio)
                                    val graded = if (params.isNeutral()) {
                                        cropped
                                    } else {
                                        GpuPhotoRenderer.renderBitmap(cropped, params, maxDimension = maxPhotoDimension).also {
                                            if (it !== cropped) cropped.recycle()
                                        }
                                    }
                                    try {
                                        MediaStorageHelper.bitmapToJpegBytes(graded)
                                    } finally {
                                        graded.recycle()
                                    }
                                }
                            }

                            val liveClip = runCatching { liveClipDeferred?.await() }.getOrNull()
                            val savedPair: Pair<Uri?, Boolean> = if (processedStillBytes == null) {
                                null to false
                            } else if (liveClip != null && liveClip.mp4Bytes.size >= 1024) {
                                val motionBytes = MotionPhotoCodec.packMotionPhoto(
                                    jpegBytes = processedStillBytes,
                                    mp4Bytes = liveClip.mp4Bytes,
                                    presentationTimestampUs = liveClip.presentationTimestampUs
                                )
                                val uri = MediaStorageHelper.saveRawJpegToGallery(
                                    context = appContext,
                                    jpegBytes = motionBytes,
                                    prefix = "NIMZZ_LIVE"
                                )
                                uri to (uri != null)
                            } else {
                                val uri = MediaStorageHelper.saveRawJpegToGallery(
                                    context = appContext,
                                    jpegBytes = processedStillBytes,
                                    prefix = "NIMZZ"
                                )
                                uri to false
                            }

                            withContext(Dispatchers.Main) {
                                val savedUri = savedPair.first
                                if (savedUri != null) {
                                    onSaved(savedUri, savedPair.second)
                                } else {
                                    onError("Unable to save photograph to gallery.")
                                }
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        liveClipDeferred?.cancel()
                        Log.e(TAG, "Photo capture error: ${exception.message}", exception)
                        scope.launch(Dispatchers.Main) {
                            onLiveCapturingChanged(false)
                            onError("Capture failed: ${exception.localizedMessage ?: "sensor error"}")
                        }
                    }
                }
            )
        }

        if (steadyShutter && gyroStabilizer.isAvailable && wantMotionSensor) {
            scope.launch(Dispatchers.Main) {
                var waited = 0L
                while (waited < STEADY_MAX_WAIT_MS && !gyroStabilizer.isSteady(STEADY_THRESHOLD)) {
                    delay(STEADY_POLL_MS)
                    waited += STEADY_POLL_MS
                }
                shoot()
            }
        } else {
            shoot()
        }
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        enableAudio: Boolean,
        onStarted: () -> Unit,
        onDurationTick: (Long) -> Unit,
        onFinalized: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val videoCapture = videoCaptureUseCase
        if (videoCapture == null) {
            onError("Video recording is not supported by this camera sensor.")
            return
        }
        if (activeRecording != null) return

        val outputOptions = MediaStoreOutputOptions.Builder(
            appContext.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
            .setContentValues(MediaStorageHelper.buildVideoContentValues())
            .build()

        var pending = videoCapture.output.prepareRecording(appContext, outputOptions)
        if (enableAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Status -> {
                    val durationMs = event.recordingStats.recordedDurationNanos / 1_000_000L
                    onDurationTick(durationMs)
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onError("Video recording failed (code ${event.error}).")
                        onFinalized(null)
                    } else {
                        onFinalized(event.outputResults.outputUri)
                    }
                }
            }
        }
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
    }

    fun release() {
        activeRecording?.stop()
        activeRecording = null
        detachZoomObserver()
        gyroStabilizer.stop()
        livePhotoRecorder.stop()
        cameraProvider?.unbindAll()
        activeCamera = null
        lastBoundConfig = null
        capabilitiesCache.clear()
        extensionsManager = null
        extensionsUnavailable = false
        releaseSurfaceProcessor()
        captureExecutor.shutdown()
        analysisExecutor.shutdown()
    }

    private fun mapFlashToImageCapture(mode: FlashMode): Int {
        return when (mode) {
            FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashMode.ON -> ImageCapture.FLASH_MODE_ON
            FlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
        }
    }

    companion object {
        private const val TAG = "NimzzCameraController"
        private const val STEADY_MAX_WAIT_MS = 450L
        private const val STEADY_POLL_MS = 25L
        private const val STEADY_THRESHOLD = 0.14f
    }
}
