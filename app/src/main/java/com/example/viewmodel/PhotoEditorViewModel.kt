package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NimzzDatabase
import com.example.data.PresetRepository
import com.example.filter.GpuPhotoRenderer
import com.example.filter.MediaStorageHelper
import com.example.model.BuiltInPresets
import com.example.model.ColorGradeParams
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
        return selectedPresetId != BuiltInPresets.ORIGINAL_ID || !manualAdjustments.isNeutral()
    }
}

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val presetRepository = PresetRepository(
        NimzzDatabase.getInstance(application).presetDao()
    )

    private val _uiState = MutableStateFlow(PhotoEditorUiState())
    val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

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
                splitCompareEnabled = false,
                splitRatio = 0.5f,
                message = null
            )
        }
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
                editedPreview = it.originalPreview
            )
        }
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
                if (params.isNeutral()) {
                    fullBitmap
                } else {
                    GpuPhotoRenderer.renderBitmap(fullBitmap, params, exportMax).also {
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
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            delay(28L)
            val rendered = if (params.isNeutral()) {
                original
            } else {
                GpuPhotoRenderer.renderBitmap(original, params, PREVIEW_MAX_DIMENSION)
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
