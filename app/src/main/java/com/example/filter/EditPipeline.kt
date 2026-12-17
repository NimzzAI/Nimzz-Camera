package com.example.filter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.model.ColorGradeParams
import com.example.model.CropAspect
import com.example.model.EditRecipe
import com.example.model.FrameStyle
import com.example.model.Geometry
import com.example.model.MarkPosition
import com.example.model.Overlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object GeometryProcessor {

    fun apply(src: Bitmap, g: Geometry): Bitmap {
        if (g.isNeutral()) return src
        val quarter = ((g.rotate90 % 4) + 4) % 4
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val rw = if (quarter % 2 == 1) sh else sw
        val rh = if (quarter % 2 == 1) sw else sh

        val base = Matrix()
        base.postTranslate(-sw / 2f, -sh / 2f)
        base.postRotate(quarter * 90f)
        if (g.flipH) base.postScale(-1f, 1f)
        if (g.flipV) base.postScale(1f, -1f)
        base.postRotate(g.straighten)
        val theta = Math.toRadians(abs(g.straighten).toDouble())
        val longOverShort = max(rw / rh, rh / rw)
        val cover = (Math.cos(theta) + Math.sin(theta) * longOverShort).toFloat()
        val keystone = 1f + 0.3f * max(abs(g.perspectiveV), abs(g.perspectiveH))
        base.postScale(cover * keystone, cover * keystone)

        val hw = rw / 2f
        val hh = rh / 2f
        val insetTopX = g.perspectiveV * 0.18f * rw
        val insetLeftY = g.perspectiveH * 0.18f * rh
        val srcPts = floatArrayOf(-hw, -hh, hw, -hh, hw, hh, -hw, hh)
        val dstPts = floatArrayOf(
            -hw + max(insetTopX, 0f), -hh + max(insetLeftY, 0f),
            hw - max(insetTopX, 0f), -hh + max(-insetLeftY, 0f),
            hw - max(-insetTopX, 0f), hh - max(-insetLeftY, 0f),
            -hw + max(-insetTopX, 0f), hh - max(insetLeftY, 0f)
        )
        val persp = Matrix()
        persp.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        base.postConcat(persp)

        val ratio = g.aspect.ratio
        var cw = rw
        var ch = rh
        if (g.aspect != CropAspect.ORIGINAL) {
            val target = if (g.aspect.keepOrientation && rh > rw) 1f / ratio else ratio
            if (rw / rh > target) {
                cw = rh * target
            } else {
                ch = rw / target
            }
        }
        val z = max(g.zoom, 1f)
        base.postScale(z, z)
        base.postTranslate(cw / 2f, ch / 2f)

        val outW = max(cw.roundToInt(), 1)
        val outH = max(ch.roundToInt(), 1)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(src, base, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}

object OverlayPainter {

    fun apply(src: Bitmap, overlay: Overlay): Bitmap {
        if (overlay.isNeutral()) return src
        var current = src
        if (overlay.frame != FrameStyle.NONE) {
            current = when (overlay.frame) {
                FrameStyle.WHITE_BORDER -> whiteBorder(current)
                FrameStyle.FILM_35 -> filmStrip(current, 0.11f, true)
                FrameStyle.FILM_120 -> filmStrip(current, 0.07f, false)
                FrameStyle.DATE_BACK -> dateBack(current, overlay.dateText)
                FrameStyle.NONE -> current
            }
        }
        if (overlay.watermarkText.isNotBlank()) {
            current = watermark(current, overlay)
        }
        return current
    }

    private fun copyOf(src: Bitmap): Bitmap = src.copy(Bitmap.Config.ARGB_8888, true)

    private fun whiteBorder(src: Bitmap): Bitmap {
        val side = (min(src.width, src.height) * 0.045f).roundToInt()
        val bottom = (side * 3.2f).roundToInt()
        val out = Bitmap.createBitmap(src.width + side * 2, src.height + side + bottom, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(244, 241, 234))
        canvas.drawBitmap(src, side.toFloat(), side.toFloat(), null)
        return out
    }

    private fun filmStrip(src: Bitmap, barRatio: Float, sprockets: Boolean): Bitmap {
        val bar = (src.height * barRatio).roundToInt().coerceAtLeast(12)
        val out = Bitmap.createBitmap(src.width, src.height + bar * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(12, 11, 10))
        canvas.drawBitmap(src, 0f, bar.toFloat(), null)
        val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 221, 208) }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 176, 32)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = bar * 0.42f
        }
        val ticks = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 176, 32); alpha = 200 }
        if (sprockets) {
            val hw = bar * 0.34f
            val hh = bar * 0.44f
            val pitch = bar * 0.95f
            var x = pitch / 2f
            while (x < src.width - hw) {
                canvas.drawRoundRect(RectF(x, (bar - hh) / 2f, x + hw, (bar + hh) / 2f), 3f, 3f, hole)
                canvas.drawRoundRect(
                    RectF(x, bar + src.height + (bar - hh) / 2f, x + hw, bar + src.height + (bar + hh) / 2f),
                    3f, 3f, hole
                )
                x += pitch
            }
            var n = 1
            var tx = src.width * 0.06f
            while (tx < src.width - bar * 3f) {
                canvas.drawText("$n", tx, bar + src.height + bar * 0.72f, text)
                canvas.drawText("${n}A", tx + bar * 1.4f, bar * 0.68f, text)
                tx += src.width * 0.22f
                n++
            }
        } else {
            var tx = src.width * 0.05f
            var n = 1
            while (tx < src.width - bar * 4f) {
                canvas.drawText("$n", tx, bar * 0.7f, text)
                canvas.drawRect(tx, bar + src.height + bar * 0.35f, tx + bar * 0.9f, bar + src.height + bar * 0.45f, ticks)
                tx += src.width * 0.25f
                n++
            }
        }
        return out
    }

    private fun dateBack(src: Bitmap, text: String): Bitmap {
        val out = copyOf(src)
        val canvas = Canvas(out)
        val label = text.ifBlank { SimpleDateFormat("yy MM dd", Locale.US).format(Date()) }
        val size = min(src.width, src.height) * 0.04f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 120, 24)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = size
            setShadowLayer(size * 0.35f, 0f, 0f, Color.argb(200, 255, 90, 10))
        }
        val w = paint.measureText("'$label")
        canvas.drawText("'$label", src.width - w - size * 1.4f, src.height - size * 1.2f, paint)
        return out
    }

    private fun watermark(src: Bitmap, overlay: Overlay): Bitmap {
        val out = copyOf(src)
        val canvas = Canvas(out)
        val size = max(min(src.width, src.height) * overlay.watermarkSize, 10f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = (overlay.watermarkOpacity * 255f).roundToInt().coerceIn(0, 255)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = size
            letterSpacing = 0.08f
            setShadowLayer(size * 0.25f, 0f, size * 0.06f, Color.argb(160, 0, 0, 0))
        }
        val w = paint.measureText(overlay.watermarkText)
        val pad = size * 1.2f
        val x = when (overlay.watermarkPos) {
            MarkPosition.BOTTOM_CENTER -> (src.width - w) / 2f
            MarkPosition.BOTTOM_RIGHT, MarkPosition.TOP_RIGHT -> src.width - w - pad
            MarkPosition.BOTTOM_LEFT, MarkPosition.TOP_LEFT -> pad
        }
        val y = when (overlay.watermarkPos) {
            MarkPosition.TOP_RIGHT, MarkPosition.TOP_LEFT -> pad + size
            else -> src.height - pad
        }
        canvas.drawText(overlay.watermarkText, x, y, paint)
        return out
    }
}

object EditPipeline {

    suspend fun render(
        source: Bitmap,
        params: ColorGradeParams,
        recipe: EditRecipe,
        second: Bitmap?,
        maxDimension: Int
    ): Bitmap {
        val geo = GeometryProcessor.apply(source, recipe.geometry)
        val geoOwned = geo !== source

        val graded = if (params.isNeutral()) geo else GpuPhotoRenderer.renderBitmap(geo, params, maxDimension)
        val gradedOwned = graded !== geo
        if (geoOwned && gradedOwned) geo.recycle()

        val advanced = if (recipe.needsAdvancedGl()) {
            AdvancedPhotoRenderer.render(graded, recipe, second, maxDimension)
        } else graded
        val advancedOwned = advanced !== graded
        if (advancedOwned && (gradedOwned || geoOwned)) graded.recycle()

        val framed = OverlayPainter.apply(advanced, recipe.overlay)
        if (framed !== advanced && (advancedOwned || gradedOwned || geoOwned)) advanced.recycle()
        return framed
    }
}
