package com.example.model

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

enum class AppLanguage {
    SYSTEM,
    INDONESIAN,
    ENGLISH
}

enum class CaptureMode {
    PHOTO,
    VIDEO
}

enum class FlashMode {
    OFF,
    AUTO,
    ON,
    TORCH
}

enum class GridGuide(val label: String) {
    OFF("Off"),
    RULE_OF_THIRDS("3×3 Thirds"),
    GOLDEN_RATIO("Golden Φ"),
    CENTER_CROSS("Crosshair"),
    DIAGONAL("Diagonal")
}

enum class StabilizerMode {
    OFF,
    STANDARD,
    GYRO
}

enum class SelfTimerOption(val seconds: Int) {
    OFF(0),
    SEC_3(3),
    SEC_5(5),
    SEC_10(10)
}

enum class CaptureAspectRatio(
    val ratioWidth: Int,
    val ratioHeight: Int,
    val label: String
) {
    FULL(0, 0, "Full"),
    RATIO_4_3(4, 3, "4:3"),
    RATIO_3_2(3, 2, "3:2"),
    RATIO_16_9(16, 9, "16:9"),
    RATIO_1_1(1, 1, "1:1"),
    RATIO_239(239, 100, "2.39:1");

    val targetRatio: Float
        get() = if (ratioWidth > 0 && ratioHeight > 0) ratioWidth.toFloat() / ratioHeight.toFloat() else 0f
}

enum class WhiteBalanceMode {
    AUTO,
    DAYLIGHT,
    CLOUDY,
    TUNGSTEN,
    FLUORESCENT,
    SHADE,
    KELVIN
}

enum class FocusPeakingColor {
    CYAN,
    AMBER,
    RED
}

@Immutable
data class IntervalometerConfig(
    val enabled: Boolean = false,
    val intervalSeconds: Int = 3,
    val totalShots: Int = 10 // 0 = unlimited until stopped
)

@Immutable
data class VideoQualityOption(
    val key: String,
    val label: String,
    val width: Int,
    val height: Int
)

enum class PhoneMode {
    AUTO,
    HDR,
    NIGHT,
    BOKEH,
    FACE_RETOUCH
}

@Immutable
data class ResolutionOption(
    val width: Int,
    val height: Int,
    val isHighRes: Boolean = false
) {
    val megapixels: Double
        get() = (width.toLong() * height.toLong()) / 1_000_000.0

    val label: String
        get() = if (megapixels >= 1.0) {
            String.format("%.1f MP  (%d×%d)", megapixels, width, height)
        } else {
            "${width}×${height}"
        }

    val shortLabel: String
        get() = if (megapixels >= 1.0) {
            String.format("%.1fMP", megapixels)
        } else {
            "${height}p"
        }

    val key: String
        get() = if (isHighRes) "${width}x${height}-hr" else "${width}x${height}"
}

@Immutable
data class FpsOption(
    val minFps: Int,
    val maxFps: Int
) {
    val label: String
        get() = if (minFps == maxFps) "${maxFps} FPS" else "${minFps}–${maxFps} FPS"

    val shortLabel: String
        get() = "${maxFps}fps"
}

@Immutable
data class CameraCapabilities(
    val hasBackCamera: Boolean = true,
    val hasFrontCamera: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val exposureRangeMin: Int = 0,
    val exposureRangeMax: Int = 0,
    val exposureStepEv: Float = 0f,
    val supportsManualFocus: Boolean = false,
    val minFocusDistanceDiopters: Float = 0f,
    val supportsPreviewStabilization: Boolean = false,
    val supportsVideoStabilization: Boolean = false,
    val supportsVideoRecording: Boolean = true,
    val supports1080pVideo: Boolean = true,
    val videoQualityLabel: String = "1080p",
    val supportedPhotoResolutions: List<ResolutionOption> = emptyList(),
    val supportedVideoFpsOptions: List<FpsOption> = listOf(FpsOption(30, 30)),
    val supportedPhoneModes: List<PhoneMode> = emptyList(),
    val supportedVideoQualities: List<VideoQualityOption> = emptyList(),
    val focalLengthMm: Float = 0f,
    val sensorWidthMm: Float = 0f,
    val sensorOrientation: Int = 90,
    val hasGyroscope: Boolean = false,
    val hardwareLevelLabel: String = "STANDARD",
    val supportsManualIso: Boolean = false,
    val isoRangeMin: Int = 100,
    val isoRangeMax: Int = 1600,
    val supportsManualShutter: Boolean = false,
    val shutterRangeMinNs: Long = 0L,
    val shutterRangeMaxNs: Long = 0L,
    val supportedWhiteBalanceModes: List<WhiteBalanceMode> = listOf(WhiteBalanceMode.AUTO),
    val supportsManualKelvin: Boolean = false
) {
    val supportsProManualExposure: Boolean
        get() = supportsManualIso && supportsManualShutter && shutterRangeMaxNs > shutterRangeMinNs

    val defaultVideoQuality: VideoQualityOption?
        get() = supportedVideoQualities.firstOrNull { it.key == "FHD" }
            ?: supportedVideoQualities.firstOrNull()

    val supportsGyroStabilizer: Boolean
        get() = hasGyroscope && focalLengthMm > 0f && sensorWidthMm > 0f

    val defaultPhotoResolution: ResolutionOption?
        get() = supportedPhotoResolutions.firstOrNull { !it.isHighRes }
            ?: supportedPhotoResolutions.firstOrNull()

    val supportsExposureCompensation: Boolean
        get() = exposureRangeMax > exposureRangeMin && exposureStepEv > 0f

    val supportsZoom: Boolean
        get() = maxZoomRatio > minZoomRatio + 0.05f
}

/**
 * Unified GPU color grading parameters shared across:
 * 1. Real-time CameraX OpenGL ES preview shader
 * 2. Full-resolution GPU photo capture pipeline
 * 3. Native Photo Editor GPU preview and export
 */
@Immutable
data class ColorGradeParams(
    val exposure: Float = 0f,          // -2.0 .. +2.0 EV stops
    val contrast: Float = 0f,          // -1.0 .. +1.0
    val highlights: Float = 0f,        // -1.0 .. +1.0
    val shadows: Float = 0f,           // -1.0 .. +1.0
    val temperature: Float = 0f,       // -1.0 (cool) .. +1.0 (warm)
    val tint: Float = 0f,              // -1.0 (green) .. +1.0 (magenta)
    val saturation: Float = 0f,        // -1.0 .. +1.0
    val sharpness: Float = 0f,         //  0.0 ..  1.0
    val grain: Float = 0f,             //  0.0 ..  1.0
    val vignette: Float = 0f,          //  0.0 ..  1.0
    val fade: Float = 0f,              //  0.0 ..  0.40 (film black lift)
    val shadowTintR: Float = 0f,       // -0.25 .. +0.25 split tone
    val shadowTintG: Float = 0f,
    val shadowTintB: Float = 0f,
    val highlightTintR: Float = 0f,
    val highlightTintG: Float = 0f,
    val highlightTintB: Float = 0f,
    val monochrome: Float = 0f,        // 0.0 (color) .. 1.0 (B&W)
    val bwWeightR: Float = 0.299f,
    val bwWeightG: Float = 0.587f,
    val bwWeightB: Float = 0.114f
) {
    fun isNeutral(): Boolean {
        return exposure == 0f &&
            contrast == 0f &&
            highlights == 0f &&
            shadows == 0f &&
            temperature == 0f &&
            tint == 0f &&
            saturation == 0f &&
            sharpness == 0f &&
            grain == 0f &&
            vignette == 0f &&
            fade == 0f &&
            shadowTintR == 0f && shadowTintG == 0f && shadowTintB == 0f &&
            highlightTintR == 0f && highlightTintG == 0f && highlightTintB == 0f &&
            monochrome == 0f
    }

    /**
     * Scales all non-neutral grading values by [intensity] in 0f..1f for real-time preset blending.
     */
    fun scaledBy(intensity: Float): ColorGradeParams {
        val t = intensity.coerceIn(0f, 1f)
        if (t <= 0.001f) return ColorGradeParams()
        if (t >= 0.999f) return this
        return ColorGradeParams(
            exposure = exposure * t,
            contrast = contrast * t,
            highlights = highlights * t,
            shadows = shadows * t,
            temperature = temperature * t,
            tint = tint * t,
            saturation = saturation * t,
            sharpness = sharpness * t,
            grain = grain * t,
            vignette = vignette * t,
            fade = fade * t,
            shadowTintR = shadowTintR * t,
            shadowTintG = shadowTintG * t,
            shadowTintB = shadowTintB * t,
            highlightTintR = highlightTintR * t,
            highlightTintG = highlightTintG * t,
            highlightTintB = highlightTintB * t,
            monochrome = monochrome * t,
            bwWeightR = bwWeightR,
            bwWeightG = bwWeightG,
            bwWeightB = bwWeightB
        )
    }

    /**
     * Combines a base preset with fine user editor adjustments.
     */
    fun combineWith(delta: ColorGradeParams): ColorGradeParams {
        return ColorGradeParams(
            exposure = (exposure + delta.exposure).coerceIn(-2.0f, 2.0f),
            contrast = (contrast + delta.contrast).coerceIn(-1.0f, 1.0f),
            highlights = (highlights + delta.highlights).coerceIn(-1.0f, 1.0f),
            shadows = (shadows + delta.shadows).coerceIn(-1.0f, 1.0f),
            temperature = (temperature + delta.temperature).coerceIn(-1.0f, 1.0f),
            tint = (tint + delta.tint).coerceIn(-1.0f, 1.0f),
            saturation = (saturation + delta.saturation).coerceIn(-1.0f, 1.0f),
            sharpness = (sharpness + delta.sharpness).coerceIn(0f, 1.0f),
            grain = (grain + delta.grain).coerceIn(0f, 1.0f),
            vignette = (vignette + delta.vignette).coerceIn(0f, 1.0f),
            fade = (fade + delta.fade).coerceIn(0f, 0.4f),
            shadowTintR = (shadowTintR + delta.shadowTintR).coerceIn(-0.25f, 0.25f),
            shadowTintG = (shadowTintG + delta.shadowTintG).coerceIn(-0.25f, 0.25f),
            shadowTintB = (shadowTintB + delta.shadowTintB).coerceIn(-0.25f, 0.25f),
            highlightTintR = (highlightTintR + delta.highlightTintR).coerceIn(-0.25f, 0.25f),
            highlightTintG = (highlightTintG + delta.highlightTintG).coerceIn(-0.25f, 0.25f),
            highlightTintB = (highlightTintB + delta.highlightTintB).coerceIn(-0.25f, 0.25f),
            monochrome = (monochrome + delta.monochrome).coerceIn(0f, 1f),
            bwWeightR = bwWeightR,
            bwWeightG = bwWeightG,
            bwWeightB = bwWeightB
        )
    }
}

@Immutable
data class FilterPreset(
    val id: String,
    val name: String,
    val shortCode: String,
    val category: String,
    val params: ColorGradeParams,
    val swatchPrimaryHex: Long,
    val swatchAccentHex: Long,
    val isCustom: Boolean = false,
    val customDbId: Long? = null
)

object BuiltInPresets {
    const val ORIGINAL_ID = "builtin_original"

    private val base: List<FilterPreset> = listOf(
        FilterPreset(
            id = ORIGINAL_ID,
            name = "Original",
            shortCode = "STD",
            category = "Sensor",
            params = ColorGradeParams(),
            swatchPrimaryHex = 0xFF2C2C32,
            swatchAccentHex = 0xFF9A9AA3
        ),
        FilterPreset(
            id = "builtin_leica_cinema",
            name = "Leica Chrome",
            shortCode = "L-CH",
            category = "Leica Inspired",
            params = ColorGradeParams(
                exposure = 0.04f,
                contrast = 0.26f,
                highlights = -0.18f,
                shadows = -0.14f,
                temperature = 0.06f,
                tint = -0.02f,
                saturation = -0.06f,
                sharpness = 0.28f,
                grain = 0.08f,
                vignette = 0.34f,
                shadowTintR = -0.02f,
                shadowTintG = 0.01f,
                shadowTintB = 0.04f,
                highlightTintR = 0.04f,
                highlightTintG = 0.02f,
                highlightTintB = -0.02f
            ),
            swatchPrimaryHex = 0xFF2B201D,
            swatchAccentHex = 0xFFD92B2B
        ),
        FilterPreset(
            id = "builtin_sony_natural",
            name = "Sony Natural",
            shortCode = "S-NT",
            category = "Sony Inspired",
            params = ColorGradeParams(
                exposure = 0.03f,
                contrast = 0.08f,
                highlights = -0.12f,
                shadows = 0.14f,
                temperature = -0.02f,
                tint = 0.01f,
                saturation = 0.08f,
                sharpness = 0.22f,
                vignette = 0.08f
            ),
            swatchPrimaryHex = 0xFF1D2832,
            swatchAccentHex = 0xFF7CB2D9
        ),
        FilterPreset(
            id = "builtin_portra_400",
            name = "Portra 400",
            shortCode = "P400",
            category = "Film Stock",
            params = ColorGradeParams(
                exposure = 0.12f,
                contrast = -0.04f,
                highlights = -0.24f,
                shadows = 0.22f,
                temperature = 0.22f,
                tint = 0.06f,
                saturation = -0.08f,
                sharpness = 0.08f,
                grain = 0.22f,
                vignette = 0.16f,
                fade = 0.06f,
                shadowTintR = 0.03f,
                shadowTintG = 0.01f,
                shadowTintB = -0.02f,
                highlightTintR = 0.06f,
                highlightTintG = 0.04f,
                highlightTintB = -0.03f
            ),
            swatchPrimaryHex = 0xFF423125,
            swatchAccentHex = 0xFFE3B882
        ),
        FilterPreset(
            id = "builtin_fuji_classic",
            name = "Fuji Classic",
            shortCode = "F-CC",
            category = "Film Sim",
            params = ColorGradeParams(
                exposure = 0.0f,
                contrast = 0.20f,
                highlights = -0.14f,
                shadows = 0.08f,
                temperature = -0.06f,
                tint = -0.05f,
                saturation = -0.18f,
                sharpness = 0.18f,
                grain = 0.16f,
                vignette = 0.20f,
                fade = 0.04f,
                shadowTintR = -0.04f,
                shadowTintG = 0.03f,
                shadowTintB = 0.05f,
                highlightTintR = 0.04f,
                highlightTintG = 0.03f,
                highlightTintB = -0.01f
            ),
            swatchPrimaryHex = 0xFF1F302D,
            swatchAccentHex = 0xFF6BA695
        ),
        FilterPreset(
            id = "builtin_fuji_velvia",
            name = "Vivid Slide",
            shortCode = "V-SL",
            category = "Film Sim",
            params = ColorGradeParams(
                exposure = 0.02f,
                contrast = 0.28f,
                highlights = -0.10f,
                shadows = -0.10f,
                temperature = 0.05f,
                tint = 0.05f,
                saturation = 0.36f,
                sharpness = 0.26f,
                grain = 0.06f,
                vignette = 0.18f
            ),
            swatchPrimaryHex = 0xFF2E2238,
            swatchAccentHex = 0xFFC8698F
        ),
        FilterPreset(
            id = "builtin_vintage_analog",
            name = "Analog 78",
            shortCode = "AN78",
            category = "Vintage",
            params = ColorGradeParams(
                exposure = 0.06f,
                contrast = -0.08f,
                highlights = -0.22f,
                shadows = 0.18f,
                temperature = 0.28f,
                tint = -0.08f,
                saturation = -0.22f,
                sharpness = 0.0f,
                grain = 0.36f,
                vignette = 0.42f,
                fade = 0.14f,
                shadowTintR = -0.02f,
                shadowTintG = 0.04f,
                shadowTintB = 0.03f,
                highlightTintR = 0.09f,
                highlightTintG = 0.05f,
                highlightTintB = -0.05f
            ),
            swatchPrimaryHex = 0xFF3E3524,
            swatchAccentHex = 0xFFC9A66B
        ),
        FilterPreset(
            id = "builtin_moody_cinema",
            name = "Noir Cinema",
            shortCode = "NOIR",
            category = "Cinematic",
            params = ColorGradeParams(
                exposure = -0.14f,
                contrast = 0.34f,
                highlights = -0.26f,
                shadows = -0.20f,
                temperature = -0.14f,
                tint = -0.04f,
                saturation = -0.24f,
                sharpness = 0.22f,
                grain = 0.18f,
                vignette = 0.48f,
                fade = 0.05f,
                shadowTintR = -0.07f,
                shadowTintG = 0.02f,
                shadowTintB = 0.09f,
                highlightTintR = 0.08f,
                highlightTintG = 0.04f,
                highlightTintB = -0.05f
            ),
            swatchPrimaryHex = 0xFF152229,
            swatchAccentHex = 0xFF4F879A
        ),
        FilterPreset(
            id = "builtin_monochrom",
            name = "M-Mono B&W",
            shortCode = "MONO",
            category = "Black & White",
            params = ColorGradeParams(
                exposure = 0.04f,
                contrast = 0.38f,
                highlights = -0.12f,
                shadows = -0.16f,
                sharpness = 0.32f,
                grain = 0.24f,
                vignette = 0.32f,
                fade = 0.03f,
                monochrome = 1.0f,
                bwWeightR = 0.42f,
                bwWeightG = 0.44f,
                bwWeightB = 0.14f
            ),
            swatchPrimaryHex = 0xFF1B1B1E,
            swatchAccentHex = 0xFFE5E5E5
        ),
        FilterPreset(
            id = "builtin_warm_golden",
            name = "Golden Hour",
            shortCode = "WARM",
            category = "Tonal",
            params = ColorGradeParams(
                exposure = 0.08f,
                contrast = 0.10f,
                highlights = -0.16f,
                shadows = 0.12f,
                temperature = 0.40f,
                tint = 0.04f,
                saturation = 0.10f,
                sharpness = 0.10f,
                grain = 0.10f,
                vignette = 0.20f,
                highlightTintR = 0.08f,
                highlightTintG = 0.04f,
                highlightTintB = -0.06f
            ),
            swatchPrimaryHex = 0xFF462E18,
            swatchAccentHex = 0xFFE5A93C
        ),
        FilterPreset(
            id = "builtin_cool_arctic",
            name = "Arctic Slate",
            shortCode = "COOL",
            category = "Tonal",
            params = ColorGradeParams(
                exposure = 0.02f,
                contrast = 0.14f,
                highlights = -0.10f,
                shadows = 0.06f,
                temperature = -0.36f,
                tint = 0.02f,
                saturation = -0.12f,
                sharpness = 0.20f,
                grain = 0.08f,
                vignette = 0.22f,
                shadowTintR = -0.05f,
                shadowTintG = 0.01f,
                shadowTintB = 0.08f
            ),
            swatchPrimaryHex = 0xFF1A2838,
            swatchAccentHex = 0xFF6DA8D6
        )
    )

    private val extra: List<FilterPreset> = listOf(
        FilterPreset(
            id = "builtin_sunday_200",
            name = "Sunday 200",
            shortCode = "SN20",
            category = "Film Stock",
            params = ColorGradeParams(
                exposure = 0.1f,
                contrast = 0.06f,
                highlights = -0.1f,
                shadows = 0.12f,
                temperature = 0.28f,
                tint = 0.03f,
                saturation = 0.1f,
                grain = 0.1f,
                vignette = 0.16f,
                fade = 0.04f
            ),
            swatchPrimaryHex = 0xFF3A2A18,
            swatchAccentHex = 0xFFF2C46B
        ),
        FilterPreset(
            id = "builtin_harbor_400",
            name = "Harbor 400",
            shortCode = "HB40",
            category = "Film Stock",
            params = ColorGradeParams(
                exposure = 0.06f,
                contrast = 0.1f,
                highlights = -0.16f,
                shadows = 0.1f,
                temperature = -0.1f,
                tint = -0.04f,
                saturation = 0.02f,
                grain = 0.14f,
                vignette = 0.18f,
                shadowTintB = 0.03f,
                shadowTintG = 0.02f
            ),
            swatchPrimaryHex = 0xFF1E2A30,
            swatchAccentHex = 0xFF8FB8B0
        ),
        FilterPreset(
            id = "builtin_neon_800",
            name = "Neon Night 800",
            shortCode = "NN80",
            category = "Film Stock",
            params = ColorGradeParams(
                exposure = 0.14f,
                contrast = 0.18f,
                highlights = -0.2f,
                shadows = 0.16f,
                temperature = -0.06f,
                tint = 0.1f,
                saturation = 0.2f,
                grain = 0.2f,
                vignette = 0.3f,
                shadowTintB = 0.06f,
                highlightTintR = 0.05f
            ),
            swatchPrimaryHex = 0xFF171028,
            swatchAccentHex = 0xFFFF4FA3
        ),
        FilterPreset(
            id = "builtin_tungsten_500",
            name = "Tungsten 500T",
            shortCode = "TG50",
            category = "Cine",
            params = ColorGradeParams(
                exposure = 0.02f,
                contrast = 0.16f,
                highlights = -0.14f,
                shadows = 0.06f,
                temperature = -0.28f,
                tint = 0.0f,
                saturation = 0.04f,
                grain = 0.16f,
                vignette = 0.24f,
                shadowTintB = 0.07f,
                highlightTintR = 0.06f,
                highlightTintG = 0.02f
            ),
            swatchPrimaryHex = 0xFF14202C,
            swatchAccentHex = 0xFFF5A25B
        ),
        FilterPreset(
            id = "builtin_teal_orange",
            name = "Teal and Orange",
            shortCode = "TL-OR",
            category = "Cine",
            params = ColorGradeParams(
                contrast = 0.22f,
                highlights = -0.16f,
                shadows = -0.04f,
                temperature = 0.08f,
                saturation = 0.1f,
                grain = 0.06f,
                vignette = 0.26f,
                shadowTintR = -0.05f,
                shadowTintG = 0.02f,
                shadowTintB = 0.07f,
                highlightTintR = 0.07f,
                highlightTintG = 0.03f,
                highlightTintB = -0.05f
            ),
            swatchPrimaryHex = 0xFF0F3340,
            swatchAccentHex = 0xFFF28C38
        ),
        FilterPreset(
            id = "builtin_bleach_bypass",
            name = "Bleach Bypass",
            shortCode = "BLBY",
            category = "Cine",
            params = ColorGradeParams(
                contrast = 0.34f,
                highlights = -0.1f,
                shadows = -0.08f,
                saturation = -0.42f,
                sharpness = 0.3f,
                grain = 0.18f,
                vignette = 0.22f
            ),
            swatchPrimaryHex = 0xFF2B2B2B,
            swatchAccentHex = 0xFFA8A8A0
        ),
        FilterPreset(
            id = "builtin_cross_process",
            name = "Cross Process",
            shortCode = "XPRO",
            category = "Experimental",
            params = ColorGradeParams(
                contrast = 0.24f,
                highlights = 0.04f,
                shadows = 0.04f,
                temperature = 0.12f,
                tint = -0.16f,
                saturation = 0.26f,
                grain = 0.1f,
                vignette = 0.2f,
                shadowTintR = -0.04f,
                shadowTintG = 0.07f,
                shadowTintB = 0.05f,
                highlightTintR = 0.08f,
                highlightTintG = 0.06f,
                highlightTintB = -0.07f
            ),
            swatchPrimaryHex = 0xFF10341F,
            swatchAccentHex = 0xFFE8E04A
        ),
        FilterPreset(
            id = "builtin_instant_fade",
            name = "Instant Fade",
            shortCode = "INST",
            category = "Instant",
            params = ColorGradeParams(
                exposure = 0.16f,
                contrast = -0.12f,
                highlights = -0.08f,
                shadows = 0.2f,
                temperature = 0.1f,
                tint = 0.04f,
                saturation = -0.1f,
                grain = 0.1f,
                vignette = 0.3f,
                fade = 0.2f,
                shadowTintG = 0.02f,
                shadowTintB = 0.03f
            ),
            swatchPrimaryHex = 0xFF3B3426,
            swatchAccentHex = 0xFFE9D9B5
        ),
        FilterPreset(
            id = "builtin_matte_pastel",
            name = "Matte Pastel",
            shortCode = "MTPS",
            category = "Instant",
            params = ColorGradeParams(
                exposure = 0.12f,
                contrast = -0.16f,
                highlights = -0.12f,
                shadows = 0.24f,
                temperature = 0.04f,
                tint = 0.08f,
                saturation = -0.04f,
                vignette = 0.08f,
                fade = 0.26f,
                shadowTintR = 0.03f,
                shadowTintB = 0.05f
            ),
            swatchPrimaryHex = 0xFF3E3440,
            swatchAccentHex = 0xFFF2C6D8
        ),
        FilterPreset(
            id = "builtin_dusk_cine",
            name = "Dusk Cine",
            shortCode = "DUSK",
            category = "Cine",
            params = ColorGradeParams(
                exposure = -0.06f,
                contrast = 0.2f,
                highlights = -0.22f,
                shadows = 0.04f,
                temperature = -0.04f,
                tint = 0.06f,
                saturation = 0.06f,
                grain = 0.1f,
                vignette = 0.38f,
                shadowTintR = -0.02f,
                shadowTintB = 0.08f,
                highlightTintR = 0.08f,
                highlightTintG = 0.02f
            ),
            swatchPrimaryHex = 0xFF1B1A33,
            swatchAccentHex = 0xFFE58C6A
        ),
        FilterPreset(
            id = "builtin_super8_warm",
            name = "Super 8 Warm",
            shortCode = "S8WM",
            category = "Vintage",
            params = ColorGradeParams(
                exposure = 0.08f,
                contrast = -0.04f,
                highlights = -0.12f,
                shadows = 0.12f,
                temperature = 0.34f,
                tint = 0.04f,
                saturation = -0.04f,
                sharpness = 0.0f,
                grain = 0.34f,
                vignette = 0.4f,
                fade = 0.12f
            ),
            swatchPrimaryHex = 0xFF40281A,
            swatchAccentHex = 0xFFF0B25A
        ),
        FilterPreset(
            id = "builtin_expired_98",
            name = "Expired 1998",
            shortCode = "EX98",
            category = "Vintage",
            params = ColorGradeParams(
                exposure = 0.1f,
                contrast = -0.08f,
                highlights = -0.06f,
                shadows = 0.18f,
                temperature = -0.04f,
                tint = -0.12f,
                saturation = -0.06f,
                grain = 0.28f,
                vignette = 0.34f,
                fade = 0.18f,
                shadowTintG = 0.05f,
                highlightTintR = 0.04f
            ),
            swatchPrimaryHex = 0xFF2E3A2A,
            swatchAccentHex = 0xFFC8D27A
        ),
        FilterPreset(
            id = "builtin_noir_hc",
            name = "Noir High Contrast",
            shortCode = "NOIR",
            category = "Black and White",
            params = ColorGradeParams(
                contrast = 0.46f,
                highlights = -0.06f,
                shadows = -0.16f,
                sharpness = 0.3f,
                grain = 0.22f,
                vignette = 0.4f,
                monochrome = 1.0f
            ),
            swatchPrimaryHex = 0xFF0A0A0A,
            swatchAccentHex = 0xFFF0F0F0
        ),
        FilterPreset(
            id = "builtin_silver_soft",
            name = "Silver Soft",
            shortCode = "SLVR",
            category = "Black and White",
            params = ColorGradeParams(
                exposure = 0.06f,
                contrast = -0.02f,
                highlights = -0.18f,
                shadows = 0.2f,
                sharpness = 0.1f,
                grain = 0.12f,
                vignette = 0.18f,
                fade = 0.1f,
                monochrome = 1.0f
            ),
            swatchPrimaryHex = 0xFF2A2A2C,
            swatchAccentHex = 0xFFC9C9CC
        ),
        FilterPreset(
            id = "builtin_sepia_tone",
            name = "Sepia Tone",
            shortCode = "SEPI",
            category = "Black and White",
            params = ColorGradeParams(
                contrast = 0.1f,
                highlights = -0.1f,
                shadows = 0.08f,
                grain = 0.14f,
                vignette = 0.3f,
                fade = 0.08f,
                monochrome = 1.0f,
                shadowTintR = 0.05f,
                shadowTintG = 0.02f,
                shadowTintB = -0.04f,
                highlightTintR = 0.07f,
                highlightTintG = 0.04f,
                highlightTintB = -0.06f
            ),
            swatchPrimaryHex = 0xFF3A2A1A,
            swatchAccentHex = 0xFFD8B88A
        )
    )

    val list: List<FilterPreset> = base + extra

    fun findById(id: String): FilterPreset {
        return list.firstOrNull { it.id == id } ?: list.first()
    }
}

fun formatDurationTimer(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format("%02d:%02d:%02d", hours, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}

fun formatEvValue(ev: Float): String {
    val rounded = (ev * 10f).roundToInt() / 10f
    return when {
        rounded > 0f -> String.format("+%.1f", rounded)
        rounded < 0f -> String.format("%.1f", rounded)
        else -> "0.0"
    }
}

fun formatShutterSpeed(exposureTimeNs: Long): String {
    if (exposureTimeNs <= 0L) return "Auto"
    val seconds = exposureTimeNs / 1_000_000_000.0
    return when {
        seconds >= 1.0 -> String.format("%.1fs", seconds)
        seconds >= 0.4 -> String.format("%.2fs", seconds)
        else -> {
            val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }
}

/**
 * Converts a color temperature in Kelvin (2500..8000K) to Camera2 RGGB channel gains
 * normalized so green = 1.0f, suitable for [android.hardware.camera2.params.RggbChannelVector].
 */
fun kelvinToRggbGains(kelvin: Int): FloatArray {
    val temp = kelvin.coerceIn(2000, 10000) / 100.0
    val r = if (temp <= 66.0) {
        255.0
    } else {
        (329.698727446 * Math.pow(temp - 60.0, -0.1332047592)).coerceIn(1.0, 255.0)
    }
    val g = if (temp <= 66.0) {
        (99.4708025861 * kotlin.math.ln(temp) - 161.1195681661).coerceIn(1.0, 255.0)
    } else {
        (288.1221695283 * Math.pow(temp - 60.0, -0.0755148492)).coerceIn(1.0, 255.0)
    }
    val b = when {
        temp >= 66.0 -> 255.0
        temp <= 19.0 -> 1.0
        else -> (138.5177312231 * kotlin.math.ln(temp - 10.0) - 305.0447927307).coerceIn(1.0, 255.0)
    }
    // White-balance gains compensate for the illuminant: higher Kelvin target = warmer image (more red, less blue).
    // Normalize relative to 5500K neutral daylight reference.
    val rGain = ((r / g) * 1.05).toFloat().coerceIn(0.6f, 3.2f)
    val bGain = ((b / g) * 1.05).toFloat().coerceIn(0.6f, 3.2f)
    // Invert relative to neutral so higher Kelvin warms the scene as photographers expect
    val invR = (1.85f / bGain).coerceIn(0.7f, 3.0f)
    val invB = (1.85f / rGain).coerceIn(0.7f, 3.0f)
    return floatArrayOf(invR, 1.0f, 1.0f, invB)
}
