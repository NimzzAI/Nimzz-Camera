package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import com.example.filter.EditPipeline
import com.example.filter.MediaStorageHelper
import com.example.model.BuiltInPresets
import com.example.model.ColorGradeParams
import com.example.model.DoubleExposure
import com.example.model.EditRecipe
import com.example.model.FilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

object BatchExporter {

    suspend fun allPresets(context: Context): List<FilterPreset> {
        val dao = NimzzDatabase.getInstance(context).presetDao()
        val custom = try {
            PresetRepository(dao).customPresets.first()
        } catch (_: Exception) {
            emptyList()
        }
        return BuiltInPresets.list + custom
    }

    suspend fun exportAll(
        context: Context,
        uris: List<Uri>,
        look: SavedLook,
        onProgress: (Int, Int) -> Unit
    ): Int {
        val presets = allPresets(context)
        val params = look.effectiveParams(presets)
        val recipe = look.recipe.copy(doubleExposure = DoubleExposure())
        val maxDim = MediaStorageHelper.safeMaxPhotoDimension(context)
        var done = 0
        uris.forEachIndexed { index, uri ->
            onProgress(index, uris.size)
            val saved = renderOne(context, uri, params, recipe, maxDim)
            if (saved != null) done++
        }
        onProgress(uris.size, uris.size)
        return done
    }

    private suspend fun renderOne(
        context: Context,
        uri: Uri,
        params: ColorGradeParams,
        recipe: EditRecipe,
        maxDim: Int
    ): Uri? {
        val source = MediaStorageHelper.decodeUriOriented(context, uri, maxDim) ?: return null
        val rendered = try {
            if (params.isNeutral() && recipe.isNeutral()) source
            else EditPipeline.render(source, params, recipe, null, maxDim).also {
                if (it !== source) source.recycle()
            }
        } catch (e: Exception) {
            source.recycle()
            return null
        }
        return try {
            MediaStorageHelper.saveBitmapToGallery(context, rendered, "NIMZZ_BATCH", 95)
        } finally {
            rendered.recycle()
        }
    }

    suspend fun halfFrame(context: Context, first: Uri, second: Uri, look: SavedLook?): Uri? {
        val presets = allPresets(context)
        val params = look?.effectiveParams(presets) ?: ColorGradeParams()
        val recipe = (look?.recipe ?: EditRecipe()).copy(doubleExposure = DoubleExposure())
        val panelMax = min(MediaStorageHelper.safeMaxPhotoDimension(context), 3072)
        val panels = ArrayList<Bitmap>(2)
        try {
            for (uri in listOf(first, second)) {
                val src = MediaStorageHelper.decodeUriOriented(context, uri, panelMax) ?: return null
                val cropped = cropToPortrait(src)
                if (cropped !== src) src.recycle()
                val rendered = if (params.isNeutral() && recipe.isNeutral()) {
                    cropped
                } else {
                    EditPipeline.render(cropped, params, recipe, null, panelMax).also {
                        if (it !== cropped) cropped.recycle()
                    }
                }
                panels.add(rendered)
            }
            val ph = min(panels[0].height, panels[1].height)
            val pw = min(panels[0].width, panels[1].width)
            val gap = max(ph / 90, 6)
            val margin = max(ph / 40, 12)
            val out = withContext(Dispatchers.Default) {
                val bmp = Bitmap.createBitmap(pw * 2 + gap + margin * 2, ph + margin * 2, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(Color.rgb(10, 9, 8))
                canvas.drawBitmap(panels[0], Rect(0, 0, panels[0].width, panels[0].height), Rect(margin, margin, margin + pw, margin + ph), null)
                canvas.drawBitmap(panels[1], Rect(0, 0, panels[1].width, panels[1].height), Rect(margin + pw + gap, margin, margin + pw * 2 + gap, margin + ph), null)
                bmp
            }
            return try {
                MediaStorageHelper.saveBitmapToGallery(context, out, "NIMZZ_HALF", 95)
            } finally {
                out.recycle()
            }
        } finally {
            panels.forEach { it.recycle() }
        }
    }

    private fun cropToPortrait(src: Bitmap): Bitmap {
        val target = 0.75f
        val ratio = src.width.toFloat() / src.height.toFloat()
        val cw: Int
        val ch: Int
        if (ratio > target) {
            ch = src.height
            cw = (src.height * target).toInt()
        } else {
            cw = src.width
            ch = (src.width / target).toInt()
        }
        val x = (src.width - cw) / 2
        val y = (src.height - ch) / 2
        return Bitmap.createBitmap(src, x, y, max(cw, 1), max(ch, 1))
    }
}

class CullStore(context: Context) {

    private val prefs = context.getSharedPreferences("cull", Context.MODE_PRIVATE)

    fun rejected(): Set<String> = prefs.getStringSet("rejected", emptySet()) ?: emptySet()

    fun set(uris: Collection<String>, rejected: Boolean) {
        val next = rejected().toMutableSet()
        if (rejected) next.addAll(uris) else next.removeAll(uris.toSet())
        prefs.edit().putStringSet("rejected", next).apply()
    }
}
