package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NimzzDatabase
import com.example.data.PresetRepository
import com.example.data.RecipeStore
import com.example.data.SavedLook
import com.example.filter.EditPipeline
import com.example.filter.MediaStorageHelper
import com.example.model.BuiltInPresets
import com.example.model.ColorGradeParams
import com.example.model.DoubleExposure
import com.example.model.EditRecipe
import com.example.model.FilterPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EditorAdjustment(
    val min: Float,
    val max: Float,
    val unitScale: Int = 100
) {
    EXPOSURE(-2.0f, 2.0f, 1),
    CONTRAST(-1.0f, 1.0f, 100),
    HIGHLIGHTS(-1.0f, 1.0f, 100),
    SHADOWS(-1.0f, 1.0f, 100),
    TEMPERATURE(-1.0f, 1.0f, 100),
    TINT(-1.0f, 1.0f, 100),
    SATURATION(-1.0f, 1.0f, 100),
    SHARPNESS(0.0f, 1.0f, 100),
    GRAIN(0.0f, 1.0f, 100),
    VIGNETTE(0.0f, 1.0f, 100)
}

data class PhotoEditorUiState(
    val sourceUri: Uri? = null,
    val originalPreview: Bitmap? = null,
    val editedPreview: Bitmap? = null,
    val selectedPresetId: String = BuiltInPresets.ORIGINAL_ID,
    val presetIntensity: Float = 1.0f,
    val manualAdjustments: ColorGradeParams = ColorGradeParams(),
    val recipe: EditRecipe = EditRecipe(),
    val looks: List<SavedLook> = emptyList(),
    val activeAdjustment: EditorAdjustment = EditorAdjustment.EXPOSURE,
    val splitCompareEnabled: Boolean = false,
    val splitRatio: Float = 0.5f,
    val isHoldingCompare: Boolean = false,
    val isLoadingImage: Boolean = false,
    val isExporting: Boolean = false,
    val message: String? = null
) {
    fun effectiveParams(presets: List<FilterPreset>): ColorGradeParams {
        val preset = presets.firstOrNull { it.id == selectedPresetId } ?: BuiltInPresets.list.first()
        return preset.params.scaledBy(presetIntensity).combineWith(manualAdjustments)
    }

    fun getAdjustmentValue(adj: EditorAdjustment): Float = when (adj) {
        EditorAdjustment.EXPOSURE -> manualAdjustments.exposure
        EditorAdjustment.CONTRAST -> manualAdjustments.contrast
        EditorAdjustment.HIGHLIGHTS -> manualAdjustments.highlights
        EditorAdjustment.SHADOWS -> manualAdjustments.shadows
        EditorAdjustment.TEMPERATURE -> manualAdjustments.temperature
        EditorAdjustment.TINT -> manualAdjustments.tint
        EditorAdjustment.SATURATION -> manualAdjustments.saturation
        EditorAdjustment.SHARPNESS -> manualAdjustments.sharpness
        EditorAdjustment.GRAIN -> manualAdjustments.grain
        EditorAdjustment.VIGNETTE -> manualAdjustments.vignette
    }

    fun hasChanges(): Boolean {
        return selectedPresetId != BuiltInPresets.ORIGINAL_ID || !manualAdjustments.isNeutral() || !recipe.isNeutral()
    }
}

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val presetRepository = PresetRepository(
        NimzzDatabase.getInstance(application).presetDao()
    )

    private val _uiState = MutableStateFlow(PhotoEditorUiState())
    val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

    private val recipeStore = RecipeStore(application)
    private var secondBitmap: Bitmap? = null
    private var renderJob: Job? = null
    private var cachedPresets: List<FilterPreset> = BuiltInPresets.list

    fun updateAvailablePresets(presets: List<FilterPreset>) {
        cachedPresets = presets
    }

    fun loadImage(uri: Uri) {
        renderJob?.cancel()
        _uiState.update {
            it.copy(
                sourceUri = uri,
                isLoadingImage = true,
                selectedPresetId = BuiltInPresets.ORIGINAL_ID,
                presetIntensity = 1.0f,
                manualAdjustments = ColorGradeParams(),
                recipe = EditRecipe(),
                splitCompareEnabled = false,
                splitRatio = 0.5f,
                message = null
            )
        }
        secondBitmap = null
        refreshLooks()
        viewModelScope.launch {
            val decoded = MediaStorageHelper.decodeUriOriented(
                context = getApplication(),
                uri = uri,
                maxDimension = PREVIEW_MAX_DIMENSION
            )
            if (decoded == null) {
                _uiState.update {
                    it.copy(
                        isLoadingImage = false,
                        message = "Unable to open selected photograph."
                    )
                }
                return@launch
            }
            // Do NOT manually recycle bitmaps previously exposed to Compose RenderThread;
            // NativeAllocationRegistry safely reclaims unreferenced Bitmaps after frame completion.
            _uiState.update {
                it.copy(
                    originalPreview = decoded,
                    editedPreview = decoded,
                    isLoadingImage = false
                )
            }
        }
    }

    fun refreshLooks() {
        viewModelScope.launch {
            val items = recipeStore.list()
            _uiState.update { it.copy(looks = items) }
        }
    }

    fun updateRecipe(transform: (EditRecipe) -> EditRecipe) {
        _uiState.update { it.copy(recipe = transform(it.recipe)) }
        schedulePreviewRender()
    }

    fun setSecondExposure(uri: Uri) {
        viewModelScope.launch {
            val bmp = MediaStorageHelper.decodeUriOriented(getApplication(), uri, 1280)
            if (bmp == null) {
                _uiState.update { it.copy(message = "Unable to open selected photograph.") }
                return@launch
            }
            secondBitmap = bmp
            _uiState.update {
                it.copy(recipe = it.recipe.copy(doubleExposure = DoubleExposure(uri.toString(), it.recipe.doubleExposure.blend, it.recipe.doubleExposure.opacity.coerceAtLeast(0.5f))))
            }
            schedulePreviewRender()
        }
    }

    fun clearSecondExposure() {
        secondBitmap = null
        updateRecipe { it.copy(doubleExposure = DoubleExposure()) }
    }

    fun saveLook(name: String, savedMessage: String) {
        if (name.isBlank()) return
        val s = _uiState.value
        viewModelScope.launch {
            recipeStore.save(name, s.selectedPresetId, s.presetIntensity, s.manualAdjustments, s.recipe)
            _uiState.update { it.copy(message = savedMessage, looks = recipeStore.list()) }
        }
    }

    fun applyLook(look: SavedLook) {
        _uiState.update {
            it.copy(
                selectedPresetId = look.presetId,
                presetIntensity = look.presetIntensity,
                manualAdjustments = look.manual,
                recipe = look.recipe.copy(doubleExposure = it.recipe.doubleExposure)
            )
        }
        schedulePreviewRender()
    }

    fun deleteLook(id: String) {
        viewModelScope.launch {
            recipeStore.delete(id)
            _uiState.update { it.copy(looks = recipeStore.list()) }
        }
    }

    fun selectAdjustment(adjustment: EditorAdjustment) {
        _uiState.update { it.copy(activeAdjustment = adjustment) }
    }

    fun updateAdjustmentValue(adjustment: EditorAdjustment, value: Float) {
        val clamped = value.coerceIn(adjustment.min, adjustment.max)
        _uiState.update { state ->
            val current = state.manualAdjustments
            val updated = when (adjustment) {
                EditorAdjustment.EXPOSURE -> current.copy(exposure = clamped)
                EditorAdjustment.CONTRAST -> current.copy(contrast = clamped)
                EditorAdjustment.HIGHLIGHTS -> current.copy(highlights = clamped)
                EditorAdjustment.SHADOWS -> current.copy(shadows = clamped)
                EditorAdjustment.TEMPERATURE -> current.copy(temperature = clamped)
                EditorAdjustment.TINT -> current.copy(tint = clamped)
                EditorAdjustment.SATURATION -> current.copy(saturation = clamped)
                EditorAdjustment.SHARPNESS -> current.copy(sharpness = clamped)
                EditorAdjustment.GRAIN -> current.copy(grain = clamped)
                EditorAdjustment.VIGNETTE -> current.copy(vignette = clamped)
            }
            state.copy(manualAdjustments = updated)
        }
        schedulePreviewRender()
    }

    fun selectPreset(presetId: String) {
        _uiState.update { it.copy(selectedPresetId = presetId) }
        schedulePreviewRender()
    }

    fun updatePresetIntensity(intensity: Float) {
        _uiState.update { it.copy(presetIntensity = intensity.coerceIn(0f, 1f)) }
        schedulePreviewRender()
    }

    fun resetAll() {
        renderJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPresetId = BuiltInPresets.ORIGINAL_ID,
                presetIntensity = 1.0f,
                manualAdjustments = ColorGradeParams(),
                recipe = EditRecipe(),
                editedPreview = it.originalPreview
            )
        }
        secondBitmap = null
    }

    fun toggleSplitCompare() {
        _uiState.update { it.copy(splitCompareEnabled = !it.splitCompareEnabled) }
    }

    fun adjustSplitRatioBy(delta: Float) {
        _uiState.update { it.copy(splitRatio = (it.splitRatio + delta).coerceIn(0.05f, 0.95f)) }
    }

    fun setHoldingCompare(holding: Boolean) {
        _uiState.update { it.copy(isHoldingCompare = holding) }
    }

    fun saveCurrentAsPreset(name: String, savedMessage: String) {
        if (name.isBlank()) return
        val effective = _uiState.value.effectiveParams(cachedPresets)
        viewModelScope.launch {
            presetRepository.saveCustomPreset(name, effective)
            _uiState.update { it.copy(message = savedMessage) }
        }
    }

    fun exportFullResolution(
        successMessage: String,
        onExported: (Uri) -> Unit
    ) {
        val state = _uiState.value
        val uri = state.sourceUri ?: return
        if (state.isExporting) return

        val params = state.effectiveParams(cachedPresets)
        val recipe = state.recipe
        val exportMax = MediaStorageHelper.safeMaxPhotoDimension(getApplication())
        _uiState.update { it.copy(isExporting = true) }

        viewModelScope.launch {
            val fullBitmap = MediaStorageHelper.decodeUriOriented(
                context = getApplication(),
                uri = uri,
                maxDimension = exportMax
            )
            if (fullBitmap == null) {
                _uiState.update {
                    it.copy(isExporting = false, message = "Failed to read full-resolution image.")
                }
                return@launch
            }

            val rendered = try {
                if (params.isNeutral() && recipe.isNeutral()) {
                    fullBitmap
                } else {
                    val secondFull = if (recipe.doubleExposure.isActive()) secondBitmap else null
                    EditPipeline.render(fullBitmap, params, recipe, secondFull, exportMax).also {
                        if (it !== fullBitmap) fullBitmap.recycle()
                    }
                }
            } catch (e: Exception) {
                fullBitmap.recycle()
                _uiState.update {
                    it.copy(isExporting = false, message = "GPU export failed: ${e.localizedMessage}")
                }
                return@launch
            }

            val savedUri = try {
                MediaStorageHelper.saveBitmapToGallery(
                    context = getApplication(),
                    bitmap = rendered,
                    prefix = "NIMZZ_EDIT",
                    jpegQuality = 95
                )
            } finally {
                rendered.recycle()
            }

            if (savedUri != null) {
                _uiState.update {
                    it.copy(isExporting = false, message = successMessage)
                }
                onExported(savedUri)
            } else {
                _uiState.update {
                    it.copy(isExporting = false, message = "Failed to save edited photo.")
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun schedulePreviewRender() {
        val original = _uiState.value.originalPreview ?: return
        val params = _uiState.value.effectiveParams(cachedPresets)
        val recipe = _uiState.value.recipe
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            delay(28L)
            val rendered = if (params.isNeutral() && recipe.isNeutral()) {
                original
            } else {
                EditPipeline.render(original, params, recipe, secondBitmap, PREVIEW_MAX_DIMENSION)
            }
            _uiState.update { it.copy(editedPreview = rendered) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        renderJob?.cancel()
    }

    companion object {
        private const val PREVIEW_MAX_DIMENSION = 1440
    }
}
