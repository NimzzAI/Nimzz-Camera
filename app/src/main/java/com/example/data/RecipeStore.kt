package com.example.data

import android.content.Context
import com.example.model.BuiltInPresets
import com.example.model.ColorGradeParams
import com.example.model.EditRecipe
import com.example.model.FilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedLook(
    val id: String,
    val name: String,
    val presetId: String,
    val presetIntensity: Float,
    val manual: ColorGradeParams,
    val recipe: EditRecipe
) {
    fun effectiveParams(presets: List<FilterPreset>): ColorGradeParams {
        val preset = presets.firstOrNull { it.id == presetId } ?: BuiltInPresets.list.first()
        return preset.params.scaledBy(presetIntensity).combineWith(manual)
    }
}

object ParamsJson {
    fun toJson(p: ColorGradeParams): JSONObject = JSONObject().apply {
        put("exposure", p.exposure.toDouble()); put("contrast", p.contrast.toDouble())
        put("highlights", p.highlights.toDouble()); put("shadows", p.shadows.toDouble())
        put("temperature", p.temperature.toDouble()); put("tint", p.tint.toDouble())
        put("saturation", p.saturation.toDouble()); put("sharpness", p.sharpness.toDouble())
        put("grain", p.grain.toDouble()); put("vignette", p.vignette.toDouble())
        put("fade", p.fade.toDouble())
        put("shadowTintR", p.shadowTintR.toDouble()); put("shadowTintG", p.shadowTintG.toDouble())
        put("shadowTintB", p.shadowTintB.toDouble())
        put("highlightTintR", p.highlightTintR.toDouble()); put("highlightTintG", p.highlightTintG.toDouble())
        put("highlightTintB", p.highlightTintB.toDouble())
        put("monochrome", p.monochrome.toDouble())
    }

    fun fromJson(o: JSONObject): ColorGradeParams = ColorGradeParams(
        exposure = o.optDouble("exposure").toFloat(),
        contrast = o.optDouble("contrast").toFloat(),
        highlights = o.optDouble("highlights").toFloat(),
        shadows = o.optDouble("shadows").toFloat(),
        temperature = o.optDouble("temperature").toFloat(),
        tint = o.optDouble("tint").toFloat(),
        saturation = o.optDouble("saturation").toFloat(),
        sharpness = o.optDouble("sharpness").toFloat(),
        grain = o.optDouble("grain").toFloat(),
        vignette = o.optDouble("vignette").toFloat(),
        fade = o.optDouble("fade").toFloat(),
        shadowTintR = o.optDouble("shadowTintR").toFloat(),
        shadowTintG = o.optDouble("shadowTintG").toFloat(),
        shadowTintB = o.optDouble("shadowTintB").toFloat(),
        highlightTintR = o.optDouble("highlightTintR").toFloat(),
        highlightTintG = o.optDouble("highlightTintG").toFloat(),
        highlightTintB = o.optDouble("highlightTintB").toFloat(),
        monochrome = o.optDouble("monochrome").toFloat()
    )
}

class RecipeStore(context: Context) {

    private val file = File(context.filesDir, "looks.json")

    suspend fun list(): List<SavedLook> = withContext(Dispatchers.IO) { readAll() }

    suspend fun save(
        name: String,
        presetId: String,
        presetIntensity: Float,
        manual: ColorGradeParams,
        recipe: EditRecipe
    ): SavedLook = withContext(Dispatchers.IO) {
        val look = SavedLook(UUID.randomUUID().toString(), name.trim(), presetId, presetIntensity, manual, recipe)
        writeAll(readAll() + look)
        look
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        writeAll(readAll().filterNot { it.id == id })
    }

    private fun readAll(): List<SavedLook> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                SavedLook(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    presetId = o.optString("presetId", BuiltInPresets.ORIGINAL_ID),
                    presetIntensity = o.optDouble("presetIntensity", 1.0).toFloat(),
                    manual = ParamsJson.fromJson(o.getJSONObject("manual")),
                    recipe = EditRecipe.fromJson(o.getJSONObject("recipe"))
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeAll(items: List<SavedLook>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("presetId", it.presetId)
                    .put("presetIntensity", it.presetIntensity.toDouble())
                    .put("manual", ParamsJson.toJson(it.manual))
                    .put("recipe", it.recipe.toJson())
            )
        }
        val tmp = File(file.parentFile, "looks.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}
