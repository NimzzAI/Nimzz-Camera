package com.example.camera

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.FocusPeakingColor
import kotlin.math.abs

@Immutable
data class PhotoHistogramData(
    val r: FloatArray = FloatArray(64),
    val g: FloatArray = FloatArray(64),
    val b: FloatArray = FloatArray(64),
    val luma: FloatArray = FloatArray(64),
    val highlightClipPercent: Float = 0f,
    val shadowClipPercent: Float = 0f
)

@Immutable
data class ViewfinderTelemetry(
    val histogram: PhotoHistogramData? = null,
    val assistOverlay: ImageBitmap? = null,
    val timestampMs: Long = 0L
)

/**
 * Real-time lightweight YUV_420_888 analyzer computing:
 * 1. Live RGB + Luminance 64-bin histogram and highlight/shadow clipping percentages
 * 2. Highlight Zebra clipping overlay (>96% brightness)
 * 3. Sobel edge-detection Focus Peaking overlay for manual focus precision
 */
class ViewfinderAnalyzer {

    @Volatile
    var histogramEnabled: Boolean = false

    @Volatile
    var zebraEnabled: Boolean = false

    @Volatile
    var focusPeakingEnabled: Boolean = false

    @Volatile
    var focusPeakingColor: FocusPeakingColor = FocusPeakingColor.CYAN

    private var lastAnalyzedMs: Long = 0L

    val isAnyAssistActive: Boolean
        get() = histogramEnabled || zebraEnabled || focusPeakingEnabled

    fun analyze(
        imageProxy: ImageProxy,
        mirrorHorizontally: Boolean,
        onTelemetry: (ViewfinderTelemetry) -> Unit
    ) {
        if (!isAnyAssistActive) return
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedMs < MIN_ANALYZE_INTERVAL_MS) return
        lastAnalyzedMs = now

        val planes = imageProxy.planes
        if (planes.size < 3) return
        val w = imageProxy.width
        val h = imageProxy.height
        if (w < 32 || h < 32) return

        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]
        val yBuf = yPlane.buffer.duplicate()
        val uBuf = uPlane.buffer.duplicate()
        val vBuf = vPlane.buffer.duplicate()
        val yRowStride = yPlane.rowStride
        val yPixStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixStride = vPlane.pixelStride
        val yLimit = yBuf.limit()
        val uLimit = uBuf.limit()
        val vLimit = vBuf.limit()

        val rotation = imageProxy.imageInfo.rotationDegrees

        var histData: PhotoHistogramData? = null
        if (histogramEnabled) {
            val rBins = IntArray(64)
            val gBins = IntArray(64)
            val bBins = IntArray(64)
            val lBins = IntArray(64)
            val stepX = (w / 64).coerceAtLeast(2)
            val stepY = (h / 48).coerceAtLeast(2)
            var total = 0
            var hiClip = 0
            var loClip = 0

            var py = 0
            while (py < h) {
                val yRow = py * yRowStride
                val uvRow = (py shr 1) * uRowStride
                val vRow = (py shr 1) * vRowStride
                var px = 0
                while (px < w) {
                    val yIdx = yRow + px * yPixStride
                    val uIdx = uvRow + (px shr 1) * uPixStride
                    val vIdx = vRow + (px shr 1) * vPixStride
                    if (yIdx < yLimit && uIdx < uLimit && vIdx < vLimit) {
                        val yVal = yBuf.get(yIdx).toInt() and 0xFF
                        val uVal = (uBuf.get(uIdx).toInt() and 0xFF) - 128
                        val vVal = (vBuf.get(vIdx).toInt() and 0xFF) - 128

                        val r = (yVal + ((1436 * vVal) shr 10)).coerceIn(0, 255)
                        val g = (yVal - ((352 * uVal + 731 * vVal) shr 10)).coerceIn(0, 255)
                        val b = (yVal + ((1815 * uVal) shr 10)).coerceIn(0, 255)

                        rBins[r shr 2]++
                        gBins[g shr 2]++
                        bBins[b shr 2]++
                        lBins[yVal shr 2]++
                        if (yVal >= 246) hiClip++
                        if (yVal <= 6) loClip++
                        total++
                    }
                    px += stepX
                }
                py += stepY
            }
            if (total > 0) {
                histData = normalizeHistogram(rBins, gBins, bBins, lBins, total, hiClip, loClip)
            }
        }

        var overlayImage: ImageBitmap? = null
        if (zebraEnabled || focusPeakingEnabled) {
            val gridW = 160
            val gridH = (gridW * h / w).coerceIn(80, 160)
            val lumaGrid = IntArray(gridW * gridH)
            for (gy in 0 until gridH) {
                val srcY = (gy * h) / gridH
                val rowOff = srcY * yRowStride
                val dstRow = gy * gridW
                for (gx in 0 until gridW) {
                    val srcX = (gx * w) / gridW
                    val idx = rowOff + srcX * yPixStride
                    lumaGrid[dstRow + gx] = if (idx < yLimit) (yBuf.get(idx).toInt() and 0xFF) else 0
                }
            }

            val swapped = rotation == 90 || rotation == 270
            val outW = if (swapped) gridH else gridW
            val outH = if (swapped) gridW else gridH
            val pixels = IntArray(outW * outH)

            val peakArgb = when (focusPeakingColor) {
                FocusPeakingColor.CYAN -> 0xE656A8D8.toInt()
                FocusPeakingColor.AMBER -> 0xE6FFB020.toInt()
                FocusPeakingColor.RED -> 0xE6E5392F.toInt()
            }
            val zebraLight = 0xCCFFB020.toInt()
            val zebraDark = 0x99121213.toInt()

            for (gy in 1 until gridH - 1) {
                val rowPrev = (gy - 1) * gridW
                val rowCurr = gy * gridW
                val rowNext = (gy + 1) * gridW
                for (gx in 1 until gridW - 1) {
                    val c = lumaGrid[rowCurr + gx]
                    var color = 0

                    if (focusPeakingEnabled) {
                        val tl = lumaGrid[rowPrev + gx - 1]
                        val tc = lumaGrid[rowPrev + gx]
                        val tr = lumaGrid[rowPrev + gx + 1]
                        val ml = lumaGrid[rowCurr + gx - 1]
                        val mr = lumaGrid[rowCurr + gx + 1]
                        val bl = lumaGrid[rowNext + gx - 1]
                        val bc = lumaGrid[rowNext + gx]
                        val br = lumaGrid[rowNext + gx + 1]

                        val gradX = -tl - 2 * ml - bl + tr + 2 * mr + br
                        val gradY = -tl - 2 * tc - tr + bl + 2 * bc + br
                        val mag = abs(gradX) + abs(gradY)
                        if (mag > PEAKING_THRESHOLD) {
                            color = peakArgb
                        }
                    }

                    if (zebraEnabled && c >= ZEBRA_THRESHOLD) {
                        val stripe = ((gx + gy) and 3) < 2
                        color = if (stripe) zebraLight else zebraDark
                    }

                    if (color != 0) {
                        var dx: Int
                        var dy: Int
                        when (rotation) {
                            90 -> {
                                dx = gridH - 1 - gy
                                dy = gx
                            }
                            180 -> {
                                dx = gridW - 1 - gx
                                dy = gridH - 1 - gy
                            }
                            270 -> {
                                dx = gy
                                dy = gridW - 1 - gx
                            }
                            else -> {
                                dx = gx
                                dy = gy
                            }
                        }
                        if (mirrorHorizontally) {
                            dx = outW - 1 - dx
                        }
                        if (dx in 0 until outW && dy in 0 until outH) {
                            pixels[dy * outW + dx] = color
                        }
                    }
                }
            }

            val bmp = Bitmap.createBitmap(pixels, outW, outH, Bitmap.Config.ARGB_8888)
            overlayImage = bmp.asImageBitmap()
        }

        onTelemetry(
            ViewfinderTelemetry(
                histogram = histData,
                assistOverlay = overlayImage,
                timestampMs = now
            )
        )
    }

    companion object {
        private const val MIN_ANALYZE_INTERVAL_MS = 95L // ~10.5 fps
        private const val ZEBRA_THRESHOLD = 245 // ~96% brightness
        private const val PEAKING_THRESHOLD = 135

        fun computeBitmapHistogram(bitmap: Bitmap): PhotoHistogramData {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return PhotoHistogramData()

            val rBins = IntArray(64)
            val gBins = IntArray(64)
            val bBins = IntArray(64)
            val lBins = IntArray(64)
            val stepX = (w / 96).coerceAtLeast(1)
            val stepY = (h / 96).coerceAtLeast(1)
            var total = 0
            var hiClip = 0
            var loClip = 0

            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val px = bitmap.getPixel(x, y)
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    val luma = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
                    rBins[r shr 2]++
                    gBins[g shr 2]++
                    bBins[b shr 2]++
                    lBins[luma shr 2]++
                    if (luma >= 246) hiClip++
                    if (luma <= 6) loClip++
                    total++
                    x += stepX
                }
                y += stepY
            }
            return if (total > 0) {
                normalizeHistogram(rBins, gBins, bBins, lBins, total, hiClip, loClip)
            } else {
                PhotoHistogramData()
            }
        }

        private fun normalizeHistogram(
            rBins: IntArray,
            gBins: IntArray,
            bBins: IntArray,
            lBins: IntArray,
            total: Int,
            hiClip: Int,
            loClip: Int
        ): PhotoHistogramData {
            // Normalize against the 97th-percentile peak (ignoring extreme edge spikes) for readable curves
            var peak = 1
            for (i in 2..61) {
                if (rBins[i] > peak) peak = rBins[i]
                if (gBins[i] > peak) peak = gBins[i]
                if (bBins[i] > peak) peak = bBins[i]
                if (lBins[i] > peak) peak = lBins[i]
            }
            if (peak <= 1) {
                for (i in 0..63) {
                    if (lBins[i] > peak) peak = lBins[i]
                }
            }
            val invPeak = 1f / peak.toFloat().coerceAtLeast(1f)
            val rOut = FloatArray(64) { (rBins[it] * invPeak).coerceIn(0f, 1f) }
            val gOut = FloatArray(64) { (gBins[it] * invPeak).coerceIn(0f, 1f) }
            val bOut = FloatArray(64) { (bBins[it] * invPeak).coerceIn(0f, 1f) }
            val lOut = FloatArray(64) { (lBins[it] * invPeak).coerceIn(0f, 1f) }
            return PhotoHistogramData(
                r = rOut,
                g = gOut,
                b = bOut,
                luma = lOut,
                highlightClipPercent = (hiClip * 100f) / total,
                shadowClipPercent = (loClip * 100f) / total
            )
        }
    }
}
