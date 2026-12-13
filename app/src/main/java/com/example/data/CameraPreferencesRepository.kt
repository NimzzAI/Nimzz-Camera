package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.BuiltInPresets
import com.example.model.FlashMode
import com.example.model.GridGuide
import com.example.model.PhoneMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cameraPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nimzz_camera_prefs"
)

data class StoredCameraPrefs(
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val gridGuide: GridGuide = GridGuide.RULE_OF_THIRDS,
    val flashMode: FlashMode = FlashMode.OFF,
    val activePresetId: String = BuiltInPresets.ORIGINAL_ID,
    val filterIntensity: Float = 1.0f,
    val videoStabilizationEnabled: Boolean = true,
    val previewStabilizationEnabled: Boolean = true,
    val recordAudioEnabled: Boolean = true,
    val selectedResolutionKey: String? = null,
    val selectedPhoneMode: PhoneMode? = null
)

class CameraPreferencesRepository(private val context: Context) {

    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val GRID_GUIDE = stringPreferencesKey("grid_guide")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val FILTER_INTENSITY = floatPreferencesKey("filter_intensity")
        val VIDEO_STAB = booleanPreferencesKey("video_stabilization")
        val PREVIEW_STAB = booleanPreferencesKey("preview_stabilization")
        val RECORD_AUDIO = booleanPreferencesKey("record_audio")
        val PHOTO_RES_KEY = stringPreferencesKey("photo_resolution_key")
        val PHONE_MODE = stringPreferencesKey("phone_mode")
    }

    val preferences: Flow<StoredCameraPrefs> = context.cameraPrefsDataStore.data.map { prefs ->
        StoredCameraPrefs(
            appLanguage = prefs[Keys.APP_LANGUAGE]
                ?.let { name -> AppLanguage.entries.firstOrNull { it.name == name } }
                ?: AppLanguage.SYSTEM,
            gridGuide = prefs[Keys.GRID_GUIDE]
                ?.let { name -> GridGuide.entries.firstOrNull { it.name == name } }
                ?: GridGuide.RULE_OF_THIRDS,
            flashMode = prefs[Keys.FLASH_MODE]
                ?.let { name -> FlashMode.entries.firstOrNull { it.name == name } }
                ?: FlashMode.OFF,
            activePresetId = prefs[Keys.ACTIVE_PRESET_ID] ?: BuiltInPresets.ORIGINAL_ID,
            filterIntensity = (prefs[Keys.FILTER_INTENSITY] ?: 1.0f).coerceIn(0f, 1f),
            videoStabilizationEnabled = prefs[Keys.VIDEO_STAB] ?: true,
            previewStabilizationEnabled = prefs[Keys.PREVIEW_STAB] ?: true,
            recordAudioEnabled = prefs[Keys.RECORD_AUDIO] ?: true,
            selectedResolutionKey = prefs[Keys.PHOTO_RES_KEY],
            selectedPhoneMode = prefs[Keys.PHONE_MODE]
                ?.let { name -> PhoneMode.entries.firstOrNull { it.name == name } }
        )
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.cameraPrefsDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setGridGuide(guide: GridGuide) {
        context.cameraPrefsDataStore.edit { it[Keys.GRID_GUIDE] = guide.name }
    }

    suspend fun setFlashMode(mode: FlashMode) {
        context.cameraPrefsDataStore.edit { it[Keys.FLASH_MODE] = mode.name }
    }

    suspend fun setActivePreset(presetId: String) {
        context.cameraPrefsDataStore.edit { it[Keys.ACTIVE_PRESET_ID] = presetId }
    }

    suspend fun setFilterIntensity(intensity: Float) {
        context.cameraPrefsDataStore.edit { it[Keys.FILTER_INTENSITY] = intensity.coerceIn(0f, 1f) }
    }

    suspend fun setVideoStabilization(enabled: Boolean) {
        context.cameraPrefsDataStore.edit { it[Keys.VIDEO_STAB] = enabled }
    }

    suspend fun setPreviewStabilization(enabled: Boolean) {
        context.cameraPrefsDataStore.edit { it[Keys.PREVIEW_STAB] = enabled }
    }

    suspend fun setRecordAudio(enabled: Boolean) {
        context.cameraPrefsDataStore.edit { it[Keys.RECORD_AUDIO] = enabled }
    }

    suspend fun setSelectedPhoneMode(mode: PhoneMode?) {
        context.cameraPrefsDataStore.edit {
            if (mode == null) it.remove(Keys.PHONE_MODE) else it[Keys.PHONE_MODE] = mode.name
        }
    }

    suspend fun setSelectedResolutionKey(key: String) {
        context.cameraPrefsDataStore.edit { it[Keys.PHOTO_RES_KEY] = key }
    }
}
