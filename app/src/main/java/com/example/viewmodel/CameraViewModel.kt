package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CameraPreferencesRepository
import com.example.data.MediaRepository
import com.example.data.NimzzDatabase
import com.example.data.PresetRepository
import com.example.model.AppLanguage
import com.example.model.BuiltInPresets
import com.example.model.CameraCapabilities
import com.example.model.CaptureAspectRatio
import com.example.model.CaptureMode
import com.example.model.ColorGradeParams
import com.example.model.FilterPreset
import com.example.model.FlashMode
import com.example.model.FocusPeakingColor
import com.example.model.FpsOption
import com.example.model.GridGuide
import com.example.model.IntervalometerConfig
import com.example.model.PhoneMode
import com.example.model.SelfTimerOption
import com.example.model.StabilizerMode
import com.example.model.VideoQualityOption
import com.example.model.ResolutionOption
import com.example.model.WhiteBalanceMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ActiveDrawer {
    NONE,
    FILTERS,
    MANUAL,
    SETTINGS
}

data class CameraUiState(
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashMode: FlashMode = FlashMode.OFF,
    val gridGuide: GridGuide = GridGuide.RULE_OF_THIRDS,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val zoomRatio: Float = 1f,
    val exposureIndex: Int = 0,
    val manualFocusEnabled: Boolean = false,
    val manualFocusProgress: Float = 0f, // 0f = Infinity, 1f = Macro (min focus distance)
    val manualExposureEnabled: Boolean = false,
    val manualIso: Int = 200,
    val manualShutterNs: Long = 10_000_000L, // 1/100s default
    val whiteBalanceMode: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val whiteBalanceKelvin: Int = 5500,
    val aeAfLocked: Boolean = false,
    val livePhotoEnabled: Boolean = false,
    val livePhotoAudio: Boolean = true,
    val isCapturingLivePost: Boolean = false,
    val selfTimer: SelfTimerOption = SelfTimerOption.OFF,
    val countdownSecondsRemaining: Int = 0,
    val aspectRatio: CaptureAspectRatio = CaptureAspectRatio.FULL,
    val showHistogram: Boolean = false,
    val showZebraStripes: Boolean = false,
    val showFocusPeaking: Boolean = false,
    val focusPeakingColor: FocusPeakingColor = FocusPeakingColor.CYAN,
    val volumeButtonShutter: Boolean = true,
    val intervalometer: IntervalometerConfig = IntervalometerConfig(),
    val intervalometerRunning: Boolean = false,
    val intervalometerShotCount: Int = 0,
    val selectedResolution: ResolutionOption? = null,
    val selectedPhoneMode: PhoneMode? = null,
    val stabilizerMode: StabilizerMode = StabilizerMode.STANDARD,
    val selectedVideoQualityKey: String? = null,
    val stabilizerFlip: Boolean = false,
    val steadyShutter: Boolean = true,
    val selectedFps: FpsOption? = null,
    val videoStabilizationEnabled: Boolean = true,
    val previewStabilizationEnabled: Boolean = true,
    val recordAudioEnabled: Boolean = true,
    val activePresetId: String = BuiltInPresets.ORIGINAL_ID,
    val filterIntensity: Float = 1.0f,
    val activeDrawer: ActiveDrawer = ActiveDrawer.NONE,
    val isCapturingPhoto: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val lastCapturedPhotoUri: Uri? = null,
    val lastCapturedVideoUri: Uri? = null,
    val latestMediaUri: Uri? = null,
    val latestMediaIsVideo: Boolean = false,
    val shutterFlashPulse: Long = 0L,
    val statusMessage: String? = null
) {
    val currentEv: Float
        get() = exposureIndex * capabilities.exposureStepEv

    val selectedVideoQuality: VideoQualityOption?
        get() = capabilities.supportedVideoQualities.firstOrNull { it.key == selectedVideoQualityKey }
            ?: capabilities.defaultVideoQuality

    val activePhoneMode: PhoneMode?
        get() = selectedPhoneMode?.takeIf {
            captureMode == CaptureMode.PHOTO && capabilities.supportedPhoneModes.contains(it)
        }

    val focusDistanceDiopters: Float
        get() = manualFocusProgress * capabilities.minFocusDistanceDiopters

    val needsAnalysisOverlay: Boolean
        get() = captureMode == CaptureMode.PHOTO && (showHistogram || showZebraStripes || showFocusPeaking)

    val hasAnyProManualActive: Boolean
        get() = exposureIndex != 0 ||
            manualFocusEnabled ||
            manualExposureEnabled ||
            whiteBalanceMode != WhiteBalanceMode.AUTO
}

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val database = NimzzDatabase.getInstance(application)
    val presetRepository = PresetRepository(database.presetDao())
    private val prefsRepository = CameraPreferencesRepository(application)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val allPresets: StateFlow<List<FilterPreset>> = presetRepository.customPresets
        .combine(MutableStateFlow(BuiltInPresets.list)) { custom, builtIn ->
            builtIn + custom
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = BuiltInPresets.list
        )

    private var savedResolutionKey: String? = null

    fun refreshLatestMedia() {
        viewModelScope.launch {
            val latest = MediaRepository.latest(getApplication())
            _uiState.update {
                it.copy(latestMediaUri = latest?.uri, latestMediaIsVideo = latest?.isVideo ?: false)
            }
        }
    }

    init {
        refreshLatestMedia()
        viewModelScope.launch {
            prefsRepository.preferences.collect { prefs ->
                savedResolutionKey = prefs.selectedResolutionKey
                _uiState.update { state ->
                    state.copy(
                        appLanguage = prefs.appLanguage,
                        gridGuide = prefs.gridGuide,
                        flashMode = prefs.flashMode,
                        activePresetId = prefs.activePresetId,
                        selectedPhoneMode = prefs.selectedPhoneMode,
                        stabilizerMode = prefs.stabilizerMode,
                        selectedVideoQualityKey = prefs.selectedVideoQualityKey,
                        stabilizerFlip = prefs.stabilizerFlip,
                        steadyShutter = prefs.steadyShutter,
                        filterIntensity = prefs.filterIntensity,
                        videoStabilizationEnabled = prefs.videoStabilizationEnabled,
                        previewStabilizationEnabled = prefs.previewStabilizationEnabled,
                        recordAudioEnabled = prefs.recordAudioEnabled,
                        livePhotoEnabled = prefs.livePhotoEnabled,
                        livePhotoAudio = prefs.livePhotoAudio,
                        selfTimer = prefs.selfTimer,
                        aspectRatio = prefs.aspectRatio,
                        showHistogram = prefs.showHistogram,
                        showZebraStripes = prefs.showZebraStripes,
                        showFocusPeaking = prefs.showFocusPeaking,
                        focusPeakingColor = prefs.focusPeakingColor,
                        volumeButtonShutter = prefs.volumeButtonShutter
                    )
                }
            }
        }
    }

    fun resolveActiveGradeParams(presets: List<FilterPreset> = allPresets.value): ColorGradeParams {
        val state = _uiState.value
        val preset = presets.firstOrNull { it.id == state.activePresetId } ?: BuiltInPresets.list.first()
        return preset.params.scaledBy(state.filterIntensity)
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (_uiState.value.isRecordingVideo) return
        _uiState.update {
            it.copy(
                captureMode = mode,
                activeDrawer = if (mode == CaptureMode.VIDEO && it.activeDrawer == ActiveDrawer.FILTERS) {
                    ActiveDrawer.NONE
                } else {
                    it.activeDrawer
                }
            )
        }
    }

    fun toggleLensFacing() {
        val state = _uiState.value
        if (state.isRecordingVideo) return
        val nextLens = if (state.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        _uiState.update {
            it.copy(
                lensFacing = nextLens,
                exposureIndex = 0,
                manualFocusEnabled = false,
                manualFocusProgress = 0f,
                manualExposureEnabled = false,
                whiteBalanceMode = WhiteBalanceMode.AUTO,
                aeAfLocked = false,
                zoomRatio = 1f,
                selectedResolution = null
            )
        }
    }

    fun cycleFlashMode() {
        val state = _uiState.value
        if (!state.capabilities.hasFlashUnit) return
        val next = when (state.flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.TORCH
            FlashMode.TORCH -> FlashMode.OFF
        }
        _uiState.update { it.copy(flashMode = next) }
        viewModelScope.launch { prefsRepository.setFlashMode(next) }
    }

    fun setAppLanguage(language: AppLanguage) {
        _uiState.update { it.copy(appLanguage = language) }
        viewModelScope.launch { prefsRepository.setAppLanguage(language) }
    }

    fun setGridGuide(guide: GridGuide) {
        _uiState.update { it.copy(gridGuide = guide) }
        viewModelScope.launch { prefsRepository.setGridGuide(guide) }
    }

    fun cycleGridGuide() {
        val entries = GridGuide.entries
        val nextIndex = (entries.indexOf(_uiState.value.gridGuide) + 1) % entries.size
        setGridGuide(entries[nextIndex])
    }

    fun toggleDrawer(drawer: ActiveDrawer) {
        _uiState.update { state ->
            state.copy(
                activeDrawer = if (state.activeDrawer == drawer) ActiveDrawer.NONE else drawer
            )
        }
    }

    fun closeDrawer() {
        _uiState.update { it.copy(activeDrawer = ActiveDrawer.NONE) }
    }

    fun onCapabilitiesDetected(capabilities: CameraCapabilities) {
        _uiState.update { state ->
            val resolvedResolution = state.selectedResolution
                ?.takeIf { sel -> capabilities.supportedPhotoResolutions.any { it.key == sel.key } }
                ?: capabilities.supportedPhotoResolutions.firstOrNull { it.key == savedResolutionKey }
                ?: capabilities.defaultPhotoResolution

            val resolvedFps = state.selectedFps
                ?.takeIf { sel -> capabilities.supportedVideoFpsOptions.contains(sel) }
                ?: capabilities.supportedVideoFpsOptions.firstOrNull { it.maxFps == 30 }
                ?: capabilities.supportedVideoFpsOptions.firstOrNull()

            val clampedZoom = state.zoomRatio.coerceIn(
                capabilities.minZoomRatio,
                capabilities.maxZoomRatio
            )
            val clampedEv = if (capabilities.supportsExposureCompensation) {
                state.exposureIndex.coerceIn(
                    capabilities.exposureRangeMin,
                    capabilities.exposureRangeMax
                )
            } else {
                0
            }

            val clampedIso = if (capabilities.supportsManualIso) {
                state.manualIso.coerceIn(capabilities.isoRangeMin, capabilities.isoRangeMax)
            } else {
                state.manualIso
            }
            val clampedShutter = if (capabilities.supportsManualShutter && capabilities.shutterRangeMaxNs > capabilities.shutterRangeMinNs) {
                state.manualShutterNs.coerceIn(capabilities.shutterRangeMinNs, capabilities.shutterRangeMaxNs)
            } else {
                state.manualShutterNs
            }
            val resolvedWb = if (capabilities.supportedWhiteBalanceModes.contains(state.whiteBalanceMode)) {
                state.whiteBalanceMode
            } else {
                WhiteBalanceMode.AUTO
            }

            state.copy(
                capabilities = capabilities,
                selectedResolution = resolvedResolution,
                selectedFps = resolvedFps,
                zoomRatio = clampedZoom,
                exposureIndex = clampedEv,
                manualFocusEnabled = state.manualFocusEnabled && capabilities.supportsManualFocus,
                manualExposureEnabled = state.manualExposureEnabled && capabilities.supportsProManualExposure,
                manualIso = clampedIso,
                manualShutterNs = clampedShutter,
                whiteBalanceMode = resolvedWb,
                flashMode = if (capabilities.hasFlashUnit) state.flashMode else FlashMode.OFF
            )
        }
    }

    fun onZoomChanged(ratio: Float) {
        _uiState.update { it.copy(zoomRatio = ratio) }
    }

    fun setExposureIndex(index: Int) {
        val caps = _uiState.value.capabilities
        if (!caps.supportsExposureCompensation) return
        val clamped = index.coerceIn(caps.exposureRangeMin, caps.exposureRangeMax)
        _uiState.update { it.copy(exposureIndex = clamped) }
    }

    fun setManualFocusEnabled(enabled: Boolean) {
        if (!_uiState.value.capabilities.supportsManualFocus) return
        _uiState.update { it.copy(manualFocusEnabled = enabled) }
    }

    fun setManualFocusProgress(progress: Float) {
        if (!_uiState.value.capabilities.supportsManualFocus) return
        _uiState.update {
            it.copy(
                manualFocusEnabled = true,
                manualFocusProgress = progress.coerceIn(0f, 1f)
            )
        }
    }

    fun onTapFocusInvoked() {
        _uiState.update {
            it.copy(
                manualFocusEnabled = false,
                aeAfLocked = false
            )
        }
    }

    fun setAeAfLocked(locked: Boolean) {
        _uiState.update {
            it.copy(
                aeAfLocked = locked,
                manualFocusEnabled = if (locked) false else it.manualFocusEnabled
            )
        }
    }

    fun setManualExposureEnabled(enabled: Boolean) {
        if (!_uiState.value.capabilities.supportsProManualExposure) return
        _uiState.update { it.copy(manualExposureEnabled = enabled) }
    }

    fun setManualIso(iso: Int) {
        val caps = _uiState.value.capabilities
        if (!caps.supportsProManualExposure) return
        val clamped = iso.coerceIn(caps.isoRangeMin, caps.isoRangeMax)
        _uiState.update {
            it.copy(
                manualExposureEnabled = true,
                manualIso = clamped
            )
        }
    }

    fun setManualShutterNs(shutterNs: Long) {
        val caps = _uiState.value.capabilities
        if (!caps.supportsProManualExposure) return
        val clamped = shutterNs.coerceIn(caps.shutterRangeMinNs, caps.shutterRangeMaxNs)
        _uiState.update {
            it.copy(
                manualExposureEnabled = true,
                manualShutterNs = clamped
            )
        }
    }

    fun setWhiteBalanceMode(mode: WhiteBalanceMode) {
        if (!_uiState.value.capabilities.supportedWhiteBalanceModes.contains(mode)) return
        _uiState.update { it.copy(whiteBalanceMode = mode) }
    }

    fun setWhiteBalanceKelvin(kelvin: Int) {
        if (!_uiState.value.capabilities.supportsManualKelvin) return
        _uiState.update {
            it.copy(
                whiteBalanceMode = WhiteBalanceMode.KELVIN,
                whiteBalanceKelvin = kelvin.coerceIn(2500, 8000)
            )
        }
    }

    fun toggleLivePhoto() {
        val next = !_uiState.value.livePhotoEnabled
        setLivePhotoEnabled(next)
    }

    fun setLivePhotoEnabled(enabled: Boolean) {
        _uiState.update { it.copy(livePhotoEnabled = enabled) }
        viewModelScope.launch { prefsRepository.setLivePhotoEnabled(enabled) }
    }

    fun setLivePhotoAudio(enabled: Boolean) {
        _uiState.update { it.copy(livePhotoAudio = enabled) }
        viewModelScope.launch { prefsRepository.setLivePhotoAudio(enabled) }
    }

    fun setCapturingLivePost(capturing: Boolean) {
        _uiState.update { it.copy(isCapturingLivePost = capturing) }
    }

    fun cycleSelfTimer() {
        val entries = SelfTimerOption.entries
        val next = entries[(entries.indexOf(_uiState.value.selfTimer) + 1) % entries.size]
        setSelfTimer(next)
    }

    fun setSelfTimer(option: SelfTimerOption) {
        _uiState.update { it.copy(selfTimer = option) }
        viewModelScope.launch { prefsRepository.setSelfTimer(option) }
    }

    fun setCountdownSeconds(seconds: Int) {
        _uiState.update { it.copy(countdownSecondsRemaining = seconds.coerceAtLeast(0)) }
    }

    fun setAspectRatio(ratio: CaptureAspectRatio) {
        _uiState.update { it.copy(aspectRatio = ratio) }
        viewModelScope.launch { prefsRepository.setAspectRatio(ratio) }
    }

    fun setShowHistogram(enabled: Boolean) {
        _uiState.update { it.copy(showHistogram = enabled) }
        viewModelScope.launch { prefsRepository.setShowHistogram(enabled) }
    }

    fun setShowZebraStripes(enabled: Boolean) {
        _uiState.update { it.copy(showZebraStripes = enabled) }
        viewModelScope.launch { prefsRepository.setShowZebraStripes(enabled) }
    }

    fun setShowFocusPeaking(enabled: Boolean) {
        _uiState.update { it.copy(showFocusPeaking = enabled) }
        viewModelScope.launch { prefsRepository.setShowFocusPeaking(enabled) }
    }

    fun setFocusPeakingColor(color: FocusPeakingColor) {
        _uiState.update { it.copy(focusPeakingColor = color) }
        viewModelScope.launch { prefsRepository.setFocusPeakingColor(color) }
    }

    fun setVolumeButtonShutter(enabled: Boolean) {
        _uiState.update { it.copy(volumeButtonShutter = enabled) }
        viewModelScope.launch { prefsRepository.setVolumeButtonShutter(enabled) }
    }

    fun updateIntervalometerConfig(intervalSeconds: Int? = null, totalShots: Int? = null) {
        _uiState.update { state ->
            state.copy(
                intervalometer = state.intervalometer.copy(
                    intervalSeconds = intervalSeconds ?: state.intervalometer.intervalSeconds,
                    totalShots = totalShots ?: state.intervalometer.totalShots
                )
            )
        }
    }

    fun setIntervalometerRunning(running: Boolean, shotCount: Int = 0) {
        _uiState.update {
            it.copy(
                intervalometerRunning = running,
                intervalometerShotCount = shotCount
            )
        }
    }

    fun selectResolution(option: ResolutionOption) {
        _uiState.update { it.copy(selectedResolution = option) }
        viewModelScope.launch { prefsRepository.setSelectedResolutionKey(option.key) }
    }

    fun selectStabilizerMode(mode: StabilizerMode) {
        _uiState.update { it.copy(stabilizerMode = mode) }
        viewModelScope.launch { prefsRepository.setStabilizerMode(mode) }
    }

    fun selectVideoQuality(option: VideoQualityOption) {
        _uiState.update { it.copy(selectedVideoQualityKey = option.key) }
        viewModelScope.launch { prefsRepository.setSelectedVideoQualityKey(option.key) }
    }

    fun setStabilizerFlip(enabled: Boolean) {
        _uiState.update { it.copy(stabilizerFlip = enabled) }
        viewModelScope.launch { prefsRepository.setStabilizerFlip(enabled) }
    }

    fun setSteadyShutter(enabled: Boolean) {
        _uiState.update { it.copy(steadyShutter = enabled) }
        viewModelScope.launch { prefsRepository.setSteadyShutter(enabled) }
    }

    fun selectPhoneMode(mode: PhoneMode?) {
        _uiState.update { it.copy(selectedPhoneMode = mode) }
        viewModelScope.launch { prefsRepository.setSelectedPhoneMode(mode) }
    }

    fun selectFps(option: FpsOption) {
        _uiState.update { it.copy(selectedFps = option) }
    }

    fun setVideoStabilization(enabled: Boolean) {
        if (!_uiState.value.capabilities.supportsVideoStabilization) return
        _uiState.update { it.copy(videoStabilizationEnabled = enabled) }
        viewModelScope.launch { prefsRepository.setVideoStabilization(enabled) }
    }

    fun setPreviewStabilization(enabled: Boolean) {
        if (!_uiState.value.capabilities.supportsPreviewStabilization) return
        _uiState.update { it.copy(previewStabilizationEnabled = enabled) }
        viewModelScope.launch { prefsRepository.setPreviewStabilization(enabled) }
    }

    fun setRecordAudioEnabled(enabled: Boolean) {
        _uiState.update { it.copy(recordAudioEnabled = enabled) }
        viewModelScope.launch { prefsRepository.setRecordAudio(enabled) }
    }

    fun selectPreset(presetId: String) {
        _uiState.update { it.copy(activePresetId = presetId) }
        viewModelScope.launch { prefsRepository.setActivePreset(presetId) }
    }

    fun setFilterIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        _uiState.update { it.copy(filterIntensity = clamped) }
        viewModelScope.launch { prefsRepository.setFilterIntensity(clamped) }
    }

    fun saveCustomPreset(name: String, params: ColorGradeParams) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = presetRepository.saveCustomPreset(name, params)
            val fullId = "custom_$id"
            _uiState.update {
                it.copy(
                    activePresetId = fullId,
                    filterIntensity = 1.0f,
                    statusMessage = "Saved preset \"$name\""
                )
            }
            prefsRepository.setActivePreset(fullId)
        }
    }

    fun deleteCustomPreset(dbId: Long, presetId: String) {
        viewModelScope.launch {
            presetRepository.deleteCustomPreset(dbId)
            if (_uiState.value.activePresetId == presetId) {
                selectPreset(BuiltInPresets.ORIGINAL_ID)
            }
            _uiState.update { it.copy(statusMessage = "Custom preset removed") }
        }
    }

    fun onPhotoCaptureStarted() {
        _uiState.update {
            it.copy(
                isCapturingPhoto = true,
                shutterFlashPulse = System.currentTimeMillis()
            )
        }
    }

    fun onPhotoSaved(uri: Uri, message: String? = null) {
        _uiState.update {
            it.copy(
                isCapturingPhoto = false,
                lastCapturedPhotoUri = uri,
                latestMediaUri = uri,
                latestMediaIsVideo = false,
                statusMessage = message ?: it.statusMessage
            )
        }
    }

    fun onPhotoCaptureError(error: String) {
        _uiState.update {
            it.copy(
                isCapturingPhoto = false,
                statusMessage = error
            )
        }
    }

    fun onVideoRecordingStarted() {
        _uiState.update {
            it.copy(
                isRecordingVideo = true,
                recordingDurationMs = 0L,
                activeDrawer = ActiveDrawer.NONE
            )
        }
    }

    fun onVideoDurationUpdated(durationMs: Long) {
        _uiState.update { it.copy(recordingDurationMs = durationMs) }
    }

    fun onVideoRecordingFinalized(uri: Uri?, savedMessage: String? = null) {
        _uiState.update {
            it.copy(
                isRecordingVideo = false,
                recordingDurationMs = 0L,
                lastCapturedVideoUri = uri ?: it.lastCapturedVideoUri,
                latestMediaUri = uri ?: it.latestMediaUri,
                latestMediaIsVideo = if (uri != null) true else it.latestMediaIsVideo,
                statusMessage = if (uri != null) savedMessage ?: it.statusMessage else it.statusMessage
            )
        }
    }

    fun postStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
