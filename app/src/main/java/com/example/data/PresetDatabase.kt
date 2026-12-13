package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.ColorGradeParams
import com.example.model.FilterPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "custom_presets")
data class CustomPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val exposure: Float,
    val contrast: Float,
    val highlights: Float,
    val shadows: Float,
    val temperature: Float,
    val tint: Float,
    val saturation: Float,
    val sharpness: Float,
    val grain: Float,
    val vignette: Float,
    val fade: Float,
    val shadowTintR: Float,
    val shadowTintG: Float,
    val shadowTintB: Float,
    val highlightTintR: Float,
    val highlightTintG: Float,
    val highlightTintB: Float,
    val monochrome: Float,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface PresetDao {
    @Query("SELECT * FROM custom_presets ORDER BY createdAt DESC")
    fun getAllCustomPresets(): Flow<List<CustomPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: CustomPresetEntity): Long

    @Query("DELETE FROM custom_presets WHERE id = :id")
    suspend fun deletePresetById(id: Long)
}

@Database(entities = [CustomPresetEntity::class], version = 1, exportSchema = false)
abstract class NimzzDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao

    companion object {
        @Volatile
        private var INSTANCE: NimzzDatabase? = null

        fun getInstance(context: Context): NimzzDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NimzzDatabase::class.java,
                    "nimzz_camera.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class PresetRepository(private val presetDao: PresetDao) {

    val customPresets: Flow<List<FilterPreset>> = presetDao.getAllCustomPresets().map { entities ->
        entities.map { entity ->
            val short = entity.name
                .trim()
                .uppercase()
                .filter { it.isLetterOrDigit() }
                .take(4)
                .ifEmpty { "USR" }

            FilterPreset(
                id = "custom_${entity.id}",
                name = entity.name,
                shortCode = short,
                category = "Custom",
                params = ColorGradeParams(
                    exposure = entity.exposure,
                    contrast = entity.contrast,
                    highlights = entity.highlights,
                    shadows = entity.shadows,
                    temperature = entity.temperature,
                    tint = entity.tint,
                    saturation = entity.saturation,
                    sharpness = entity.sharpness,
                    grain = entity.grain,
                    vignette = entity.vignette,
                    fade = entity.fade,
                    shadowTintR = entity.shadowTintR,
                    shadowTintG = entity.shadowTintG,
                    shadowTintB = entity.shadowTintB,
                    highlightTintR = entity.highlightTintR,
                    highlightTintG = entity.highlightTintG,
                    highlightTintB = entity.highlightTintB,
                    monochrome = entity.monochrome
                ),
                swatchPrimaryHex = 0xFF28221D,
                swatchAccentHex = 0xFFE5A93C,
                isCustom = true,
                customDbId = entity.id
            )
        }
    }

    suspend fun saveCustomPreset(name: String, params: ColorGradeParams): Long {
        val entity = CustomPresetEntity(
            name = name.trim().take(24),
            exposure = params.exposure,
            contrast = params.contrast,
            highlights = params.highlights,
            shadows = params.shadows,
            temperature = params.temperature,
            tint = params.tint,
            saturation = params.saturation,
            sharpness = params.sharpness,
            grain = params.grain,
            vignette = params.vignette,
            fade = params.fade,
            shadowTintR = params.shadowTintR,
            shadowTintG = params.shadowTintG,
            shadowTintB = params.shadowTintB,
            highlightTintR = params.highlightTintR,
            highlightTintG = params.highlightTintG,
            highlightTintB = params.highlightTintB,
            monochrome = params.monochrome
        )
        return presetDao.insertPreset(entity)
    }

    suspend fun deleteCustomPreset(dbId: Long) {
        presetDao.deletePresetById(dbId)
    }
}
