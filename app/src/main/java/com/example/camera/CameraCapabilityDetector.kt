package com.example.camera

import android.graphics.ImageFormat
import android.os.Build
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.media.CamcorderProfile
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Quality
import androidx.camera.video.Recorder
import com.example.model.CameraCapabilities
import com.example.model.FpsOption
import com.example.model.ResolutionOption
import com.example.model.VideoQualityOption
import com.example.model.WhiteBalanceMode

/**
 * Inspects real device camera hardware via CameraX [CameraInfo] and Camera2 [CameraCharacteristics].
 * Pre-checks hardware CamcorderProfile availability before querying CameraX VideoCapabilities
 * so virtual/emulated cameras without EncoderProfiles do not emit CapabilitiesByQuality errors.
 */
object CameraCapabilityDetector {

    @OptIn(ExperimentalCamera2Interop::class)
    fun inspect(
        cameraProvider: ProcessCameraProvider,
        cameraInfo: CameraInfo
    ): CameraCapabilities {
        val hasBack = runCatching {
            cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        }.getOrDefault(false)
        val hasFront = runCatching {
            cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        }.getOrDefault(false)

        val zoomState = cameraInfo.zoomState.value
        val minZoom = zoomState?.minZoomRatio ?: 1f
        val maxZoom = zoomState?.maxZoomRatio ?: 1f

        val exposureState = cameraInfo.exposureState
        val expRange = exposureState.exposureCompensationRange
        val expStep = exposureState.exposureCompensationStep.toFloat()

        val previewCaps = runCatching {
            Preview.getPreviewCapabilities(cameraInfo)
        }.getOrNull()
        val supportsPreviewStab = previewCaps?.isStabilizationSupported ?: false

        val c2Info = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull()
        val hasHardwareEncoderProfiles = hasAnyVideoEncoderProfile(c2Info?.cameraId)

        var supportsVideoStab = false
        var supportsFhd = false
        var supportsVideoRecording = false
        var videoQualityLabel = "N/A"
        var videoQualityOptions: List<VideoQualityOption> = emptyList()

        if (hasHardwareEncoderProfiles) {
            val videoCaps = runCatching {
                Recorder.getVideoCapabilities(cameraInfo)
            }.getOrNull()
            val supportedQualities = videoCaps
                ?.getSupportedQualities(DynamicRange.SDR)
                .orEmpty()

            supportsVideoRecording = supportedQualities.isNotEmpty()
            supportsVideoStab = supportsVideoRecording && (videoCaps?.isStabilizationSupported ?: false)
            supportsFhd = supportedQualities.contains(Quality.FHD)
            videoQualityOptions = buildList {
                if (supportedQualities.contains(Quality.UHD)) add(VideoQualityOption("UHD", "4K", 3840, 2160))
                if (supportedQualities.contains(Quality.FHD)) add(VideoQualityOption("FHD", "1080p", 1920, 1080))
                if (supportedQualities.contains(Quality.HD)) add(VideoQualityOption("HD", "720p", 1280, 720))
                if (supportedQualities.contains(Quality.SD)) add(VideoQualityOption("SD", "480p", 720, 480))
            }
            videoQualityLabel = when {
                supportsFhd -> "1080p"
                supportedQualities.contains(Quality.HD) -> "720p"
                supportedQualities.contains(Quality.SD) -> "480p"
                supportedQualities.contains(Quality.UHD) -> "4K"
                supportsVideoRecording -> "AUTO"
                else -> "N/A"
            }
        }

        val minFocusDistance = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            ?: 0f
        val afModes = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            ?: IntArray(0)
        val supportsManualFocus = minFocusDistance > 0f &&
            afModes.contains(CameraMetadata.CONTROL_AF_MODE_OFF)

        val hardwareLevel = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        val hardwareLevelLabel = when (hardwareLevel) {
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL 3"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "STANDARD"
        }

        val focalLengthMm = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.firstOrNull()
            ?: 0f
        val sensorWidthMm = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            ?.width
            ?: 0f
        val sensorOrientation = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION)
            ?: 90

        val photoResolutions = extractPhotoResolutions(c2Info)
        val fpsOptions = extractVideoFpsOptions(c2Info)

        val aeModes = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            ?: IntArray(0)
        val supportsAeOff = aeModes.contains(CameraMetadata.CONTROL_AE_MODE_OFF)

        val isoRange = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val supportsManualIso = supportsAeOff && isoRange != null && isoRange.upper > isoRange.lower

        val exposureTimeRange = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val supportsManualShutter = supportsAeOff &&
            exposureTimeRange != null &&
            exposureTimeRange.upper > exposureTimeRange.lower

        val awbModesRaw = c2Info
            ?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
            ?: IntArray(0)
        val supportsManualKelvin = awbModesRaw.contains(CameraMetadata.CONTROL_AWB_MODE_OFF) &&
            hardwareLevel != CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY
        val supportedWbModes = buildList {
            add(WhiteBalanceMode.AUTO)
            if (awbModesRaw.contains(CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT)) add(WhiteBalanceMode.DAYLIGHT)
            if (awbModesRaw.contains(CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT)) add(WhiteBalanceMode.CLOUDY)
            if (awbModesRaw.contains(CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT)) add(WhiteBalanceMode.TUNGSTEN)
            if (awbModesRaw.contains(CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT)) add(WhiteBalanceMode.FLUORESCENT)
            if (awbModesRaw.contains(CameraMetadata.CONTROL_AWB_MODE_SHADE)) add(WhiteBalanceMode.SHADE)
            if (supportsManualKelvin) add(WhiteBalanceMode.KELVIN)
        }

        return CameraCapabilities(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            hasFlashUnit = cameraInfo.hasFlashUnit(),
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            exposureRangeMin = if (exposureState.isExposureCompensationSupported) expRange.lower else 0,
            exposureRangeMax = if (exposureState.isExposureCompensationSupported) expRange.upper else 0,
            exposureStepEv = if (exposureState.isExposureCompensationSupported) expStep else 0f,
            supportsManualFocus = supportsManualFocus,
            minFocusDistanceDiopters = minFocusDistance,
            supportsPreviewStabilization = supportsPreviewStab,
            supportsVideoStabilization = supportsVideoStab,
            supportsVideoRecording = supportsVideoRecording,
            supports1080pVideo = supportsFhd,
            videoQualityLabel = videoQualityLabel,
            supportedPhotoResolutions = photoResolutions,
            supportedVideoFpsOptions = fpsOptions,
            supportedVideoQualities = videoQualityOptions,
            focalLengthMm = focalLengthMm,
            sensorWidthMm = sensorWidthMm,
            sensorOrientation = sensorOrientation,
            hardwareLevelLabel = hardwareLevelLabel,
            supportsManualIso = supportsManualIso,
            isoRangeMin = isoRange?.lower ?: 100,
            isoRangeMax = isoRange?.upper ?: 1600,
            supportsManualShutter = supportsManualShutter,
            shutterRangeMinNs = exposureTimeRange?.lower ?: 0L,
            shutterRangeMaxNs = exposureTimeRange?.upper ?: 0L,
            supportedWhiteBalanceModes = supportedWbModes,
            supportsManualKelvin = supportsManualKelvin
        )
    }

    /**
     * Checks standard CamcorderProfile availability before querying CameraX VideoCapabilities.
     * Prevents CameraX CapabilitiesByQuality from logging "No supported EncoderProfiles" on
     * virtual/emulated cameras that do not advertise any video encoder profiles.
     */
    @Suppress("DEPRECATION")
    private fun hasAnyVideoEncoderProfile(cameraIdStr: String?): Boolean {
        val camId = cameraIdStr?.toIntOrNull() ?: return false
        val qualitiesToCheck = intArrayOf(
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_480P,
            CamcorderProfile.QUALITY_HIGH,
            CamcorderProfile.QUALITY_LOW
        )
        return qualitiesToCheck.any { quality ->
            runCatching { CamcorderProfile.hasProfile(camId, quality) }.getOrDefault(false)
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun extractPhotoResolutions(c2Info: Camera2CameraInfo?): List<ResolutionOption> {
        val map = c2Info?.getCameraCharacteristic(
            CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP
        ) ?: return emptyList()

        val standardSizes = map.getOutputSizes(ImageFormat.JPEG).orEmpty().toList()
        val standardKeys = standardSizes.map { "${it.width}x${it.height}" }.toSet()
        val burstLimitedSizes = map.getHighResolutionOutputSizes(ImageFormat.JPEG).orEmpty().toList()

        val maxResolutionSizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val capabilities = c2Info?.getCameraCharacteristic(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
            ) ?: IntArray(0)
            if (capabilities.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)) {
                c2Info?.getCameraCharacteristic(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION
                )?.getOutputSizes(ImageFormat.JPEG).orEmpty().toList()
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val regular = standardSizes
            .filter { it.width >= 640 && it.height >= 480 }
            .sortedByDescending { it.width.toLong() * it.height.toLong() }
            .distinctBy { "${it.width}x${it.height}" }
            .take(6)
            .map { ResolutionOption(it.width, it.height) }

        val highRes = (burstLimitedSizes + maxResolutionSizes)
            .filter { "${it.width}x${it.height}" !in standardKeys }
            .sortedByDescending { it.width.toLong() * it.height.toLong() }
            .distinctBy { "${it.width}x${it.height}" }
            .take(2)
            .map { ResolutionOption(it.width, it.height, isHighRes = true) }

        return regular + highRes
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun extractVideoFpsOptions(c2Info: Camera2CameraInfo?): List<FpsOption> {
        val ranges = c2Info?.getCameraCharacteristic(
            CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
        ) ?: return listOf(FpsOption(30, 30))

        val byMax = LinkedHashMap<Int, FpsOption>()
        val sorted = ranges
            .filter { it.upper in 15..120 }
            .sortedWith(
                compareBy<android.util.Range<Int>> { it.upper }
                    .thenByDescending { if (it.lower == it.upper) 1 else 0 }
                    .thenByDescending { it.lower }
            )

        for (range in sorted) {
            val existing = byMax[range.upper]
            if (existing == null || (range.lower == range.upper && existing.minFps != existing.maxFps)) {
                byMax[range.upper] = FpsOption(range.lower, range.upper)
            }
        }

        val result = byMax.values.toList()
        return result.ifEmpty { listOf(FpsOption(30, 30)) }
    }
}
