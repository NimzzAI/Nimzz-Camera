package com.example.ui.editor

import com.example.ui.theme.FaIcon
import androidx.compose.ui.res.painterResource
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.BuiltInPresets
import com.example.data.SavedLook
import com.example.model.EditRecipe
import com.example.model.FilterPreset
import com.example.model.LocalKind
import com.example.model.Pt
import com.example.ui.camera.PresetFilmChip
import com.example.ui.components.rememberPresetThumbnails
import com.example.ui.camera.drawCornerBrackets
import com.example.ui.components.NimzzSlider
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.FilmBase
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.MachinedElevated
import com.example.ui.theme.MatteChassis
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.NimzzReadout
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import com.example.viewmodel.EditorAdjustment
import com.example.viewmodel.PhotoEditorUiState
import com.example.viewmodel.PhotoEditorViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class EditorTab {
    ADJUST,
    PROFILES,
    COLOR,
    CURVES,
    EFFECTS,
    LOCAL,
    CROP,
    FRAME,
    LOOKS
}

@Composable
fun PhotoEditorScreen(
    initialUri: Uri?,
    presets: List<FilterPreset>,
    viewModel: PhotoEditorViewModel,
    onBack: () -> Unit,
    onPhotoExported: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(EditorTab.ADJUST) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var localIndex by remember { mutableStateOf(0) }
    val lookSavedMsg = stringResource(R.string.msg_look_saved)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { selectedUri ->
        if (selectedUri != null) {
            viewModel.loadImage(selectedUri)
        }
    }

    val secondPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { selectedUri ->
        if (selectedUri != null) viewModel.setSecondExposure(selectedUri)
    }

    LaunchedEffect(presets) {
        viewModel.updateAvailablePresets(presets)
    }

    LaunchedEffect(initialUri) {
        if (initialUri != null && uiState.sourceUri != initialUri) {
            viewModel.loadImage(initialUri)
        }
    }

    LaunchedEffect(uiState.message) {
        if (uiState.message != null) {
            delay(2500L)
            viewModel.clearMessage()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val exportSavedMsg = stringResource(R.string.msg_export_saved)
        EditorTopBar(
            hasImage = uiState.originalPreview != null,
            hasChanges = uiState.hasChanges(),
            isExporting = uiState.isExporting,
            onBack = onBack,
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSavePreset = { showSavePresetDialog = true },
            onExport = { viewModel.exportFullResolution(exportSavedMsg, onPhotoExported) }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ObsidianBlack),
            contentAlignment = Alignment.Center
        ) {
            when {
                uiState.isLoadingImage -> {
                    CircularProgressIndicator(
                        color = OpticalWhite,
                        strokeWidth = 2.dp
                    )
                }

                uiState.originalPreview == null -> {
                    EmptyEditorPrompt(
                        onImportClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    )
                }

                else -> {
                    val original = uiState.originalPreview!!
                    val edited = uiState.editedPreview ?: original

                    val activeLocal = uiState.recipe.locals.getOrNull(localIndex)
                    val paintEnabled = activeTab == EditorTab.LOCAL && activeLocal != null &&
                        activeLocal.kind != LocalKind.LUMA
                    BeforeAfterPhotoCanvas(
                        paintEnabled = paintEnabled,
                        onPaint = { pt, start ->
                            viewModel.updateRecipe { r -> applyLocalGesture(r, localIndex, pt, start) }
                        },
                        original = original,
                        edited = edited,
                        splitCompareEnabled = uiState.splitCompareEnabled,
                        splitRatio = uiState.splitRatio,
                        isHoldingCompare = uiState.isHoldingCompare,
                        onSplitDelta = viewModel::adjustSplitRatioBy,
                        onHoldingCompareChange = viewModel::setHoldingCompare
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.message != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                uiState.message?.let { msg ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(OpticalWhite)
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                            .testTag("editor_status_pill")
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianBlack
                        )
                    }
                }
            }
        }

        if (uiState.originalPreview != null) {
            EditorControlConsole(
                state = uiState,
                presets = presets,
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
                onSelectAdjustment = viewModel::selectAdjustment,
                onAdjustmentValueChange = viewModel::updateAdjustmentValue,
                onSelectPreset = viewModel::selectPreset,
                onPresetIntensityChange = viewModel::updatePresetIntensity,
                onToggleSplitCompare = viewModel::toggleSplitCompare,
                onResetAll = viewModel::resetAll,
                localIndex = localIndex,
                onLocalIndex = { localIndex = it },
                onRecipe = viewModel::updateRecipe,
                onPickSecond = {
                    secondPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClearSecond = viewModel::clearSecondExposure,
                onSaveLook = { viewModel.saveLook(it, lookSavedMsg) },
                onApplyLook = viewModel::applyLook,
                onDeleteLook = viewModel::deleteLook
            )
        }
    }

    if (showSavePresetDialog) {
        val presetSavedMsg = stringResource(R.string.msg_preset_saved)
        SaveEditorPresetDialog(
            onDismiss = { showSavePresetDialog = false },
            onSave = { name ->
                viewModel.saveCurrentAsPreset(name, presetSavedMsg)
                showSavePresetDialog = false
            }
        )
    }
}

@Composable
private fun EditorTopBar(
    hasImage: Boolean,
    hasChanges: Boolean,
    isExporting: Boolean,
    onBack: () -> Unit,
    onPickPhoto: () -> Unit,
    onSavePreset: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("editor_back_button")
            ) {
                Icon(
                    painter = painterResource(FaIcon.ArrowLeft),
                    contentDescription = stringResource(R.string.action_back),
                    tint = OpticalWhite
                )
            }
            Text(
                text = stringResource(R.string.editor_title),
                style = MaterialTheme.typography.titleMedium,
                color = OpticalWhite
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onPickPhoto,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("editor_pick_photo_button")
            ) {
                Icon(
                    painter = painterResource(FaIcon.Image),
                    contentDescription = stringResource(R.string.action_pick_photo),
                    tint = SilverEngraving,
                    modifier = Modifier.size(22.dp)
                )
            }

            if (hasImage && hasChanges) {
                IconButton(
                    onClick = onSavePreset,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("editor_save_preset_button")
                ) {
                    Icon(
                        painter = painterResource(FaIcon.Bookmark),
                        contentDescription = stringResource(R.string.editor_save_preset),
                        tint = TelemetryAmber,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (hasImage) {
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp, end = 8.dp)
                        .clip(CircleShape)
                        .background(OpticalWhite)
                        .clickable(enabled = !isExporting, onClick = onExport)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .testTag("editor_export_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            color = ObsidianBlack,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(FaIcon.Download),
                                contentDescription = null,
                                tint = ObsidianBlack,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(R.string.editor_export),
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianBlack
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparePillBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(ScrimDark)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = OpticalWhite
        )
    }
}

@Composable
private fun EditorControlConsole(
    state: PhotoEditorUiState,
    presets: List<FilterPreset>,
    activeTab: EditorTab,
    onSelectTab: (EditorTab) -> Unit,
    onSelectAdjustment: (EditorAdjustment) -> Unit,
    onAdjustmentValueChange: (EditorAdjustment, Float) -> Unit,
    onSelectPreset: (String) -> Unit,
    onPresetIntensityChange: (Float) -> Unit,
    onToggleSplitCompare: () -> Unit,
    onResetAll: () -> Unit,
    localIndex: Int,
    onLocalIndex: (Int) -> Unit,
    onRecipe: RecipeEdit,
    onPickSecond: () -> Unit,
    onClearSecond: () -> Unit,
    onSaveLook: (String) -> Unit,
    onApplyLook: (SavedLook) -> Unit,
    onDeleteLook: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(MatteChassis)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val tabItems = listOf(
                EditorTab.ADJUST to R.string.editor_tab_adjust,
                EditorTab.PROFILES to R.string.editor_tab_presets,
                EditorTab.COLOR to R.string.tab_color,
                EditorTab.CURVES to R.string.tab_curves,
                EditorTab.EFFECTS to R.string.tab_effects,
                EditorTab.LOCAL to R.string.tab_local,
                EditorTab.CROP to R.string.tab_crop,
                EditorTab.FRAME to R.string.tab_frame,
                EditorTab.LOOKS to R.string.tab_looks
            )
            LazyRow(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clip(CircleShape)
                    .background(AnodizedSurface)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(tabItems, key = { it.first.name }) { (tab, labelRes) ->
                    EditorConsoleTab(
                        label = stringResource(labelRes),
                        selected = activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.testTag("editor_tab_" + tab.name.lowercase())
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (state.splitCompareEnabled) {
                                TelemetryAmber.copy(alpha = 0.16f)
                            } else {
                                AnodizedSurface
                            }
                        )
                        .border(
                            width = 0.85.dp,
                            color = if (state.splitCompareEnabled) {
                                TelemetryAmber.copy(alpha = 0.75f)
                            } else {
                                Color.Transparent
                            },
                            shape = CircleShape
                        )
                        .clickable(onClick = onToggleSplitCompare)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("editor_split_compare_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(FaIcon.LeftRight),
                        contentDescription = stringResource(R.string.editor_compare_split),
                        tint = if (state.splitCompareEnabled) TelemetryAmber else SilverEngraving,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = stringResource(R.string.editor_compare_split),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.splitCompareEnabled) OpticalWhite else SilverEngraving
                    )
                }

                if (state.hasChanges()) {
                    IconButton(
                        onClick = onResetAll,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("editor_reset_all_button")
                    ) {
                        Icon(
                            painter = painterResource(FaIcon.RotateLeft),
                            contentDescription = stringResource(R.string.editor_reset),
                            tint = SilverEngraving,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (activeTab == EditorTab.ADJUST) {
            val activeAdj = state.activeAdjustment
            val activeLabel = stringResource(adjustmentLabelRes(activeAdj))
            val currentVal = state.getAdjustmentValue(activeAdj)
            val displayVal = if (activeAdj == EditorAdjustment.EXPOSURE) {
                String.format("%+.2f EV", currentVal)
            } else {
                val scaled = (currentVal * activeAdj.unitScale).roundToInt()
                if (scaled > 0) "+$scaled" else "$scaled"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = OpticalWhite
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = displayVal,
                        style = NimzzReadout,
                        color = if (abs(currentVal) > 0.005f) TelemetryAmber else SilverEngraving
                    )
                    if (abs(currentVal) > 0.005f) {
                        Text(
                            text = stringResource(R.string.label_reset),
                            style = MaterialTheme.typography.labelSmall,
                            color = SilverEngraving,
                            modifier = Modifier
                                .clip(CircleShape)
                                .border(0.75.dp, HairlineTitanium, CircleShape)
                                .clickable { onAdjustmentValueChange(activeAdj, 0f) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("editor_reset_single_button")
                        )
                    }
                }
            }

            NimzzSlider(
                value = currentVal,
                onValueChange = { onAdjustmentValueChange(activeAdj, it) },
                valueRange = activeAdj.min..activeAdj.max,
                activeColor = TelemetryAmber,
                fromZero = activeAdj.min < 0f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(34.dp)
                    .testTag("editor_adjustment_slider")
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.testTag("editor_tools_strip")
            ) {
                items(EditorAdjustment.entries, key = { it.name }) { adj ->
                    val isSelected = adj == activeAdj
                    val isModified = abs(state.getAdjustmentValue(adj)) > 0.005f
                    AdjustmentToolTile(
                        adjustment = adj,
                        selected = isSelected,
                        modified = isModified,
                        onClick = { onSelectAdjustment(adj) }
                    )
                }
            }
        } else if (activeTab == EditorTab.PROFILES) {
            val activePreset = presets.firstOrNull { it.id == state.selectedPresetId }
                ?: BuiltInPresets.list.first()
            val showIntensity = activePreset.id != BuiltInPresets.ORIGINAL_ID

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePreset.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = OpticalWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activePreset.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedTitanium
                    )
                }
                if (showIntensity) {
                    Text(
                        text = "${(state.presetIntensity * 100f).roundToInt()}%",
                        style = NimzzReadout,
                        color = TelemetryAmber
                    )
                }
            }

            if (showIntensity) {
                NimzzSlider(
                    value = state.presetIntensity,
                    onValueChange = onPresetIntensityChange,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(34.dp)
                        .testTag("editor_preset_intensity_slider")
                )
            }

            val thumbnails = rememberPresetThumbnails(
                source = state.originalPreview,
                sourceKey = "editor:${state.sourceUri}",
                presets = presets
            )
            val categories = remember(presets) { presets.map { it.category }.distinct() }
            var categoryFilter by remember { mutableStateOf<String?>(null) }
            val visiblePresets = remember(presets, categoryFilter) {
                categoryFilter?.let { c -> presets.filter { it.category == c } } ?: presets
            }

            if (categories.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "all") {
                        CategoryChip(
                            label = stringResource(R.string.preset_filter_all),
                            selected = categoryFilter == null,
                            onClick = { categoryFilter = null }
                        )
                    }
                    items(categories, key = { it }) { category ->
                        CategoryChip(
                            label = category,
                            selected = categoryFilter == category,
                            onClick = { categoryFilter = category }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FilmBase)
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier.testTag("editor_preset_list")
                ) {
                    items(visiblePresets, key = { it.id }) { preset ->
                        PresetFilmChip(
                            preset = preset,
                            selected = preset.id == state.selectedPresetId,
                            onClick = { onSelectPreset(preset.id) },
                            frameIndex = presets.indexOf(preset) + 1,
                            thumbnail = thumbnails[preset.id],
                            frameWidth = 104.dp,
                            windowHeight = 96.dp
                        )
                    }
                }
            }
        } else {
            AdvancedEditorPanel(
                tab = activeTab,
                state = state,
                localIndex = localIndex,
                onLocalIndex = onLocalIndex,
                onRecipe = onRecipe,
                onPickSecond = onPickSecond,
                onClearSecond = onClearSecond,
                onSaveLook = onSaveLook,
                onApplyLook = onApplyLook,
                onDeleteLook = onDeleteLook
            )
        }
    }
}

internal fun applyLocalGesture(r: EditRecipe, index: Int, pt: Pt, start: Boolean): EditRecipe {
    val layer = r.locals.getOrNull(index) ?: return r
    val updated = when (layer.kind) {
        LocalKind.BRUSH -> if (start || layer.strokes.isEmpty()) {
            layer.copy(strokes = layer.strokes + listOf(listOf(pt)))
        } else {
            layer.copy(strokes = layer.strokes.dropLast(1) + listOf(layer.strokes.last() + pt))
        }
        LocalKind.LINEAR, LocalKind.RADIAL -> layer.copy(cx = pt.x, cy = pt.y)
        LocalKind.LUMA -> layer
    }
    return r.copy(locals = r.locals.mapIndexed { i, l -> if (i == index) updated else l })
}

@Composable
internal fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) ObsidianBlack else SilverEngraving,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) OpticalWhite else AnodizedSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun EditorConsoleTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) MachinedElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) OpticalWhite else MutedTitanium
        )
    }
}

@Composable
private fun AdjustmentToolTile(
    adjustment: EditorAdjustment,
    selected: Boolean,
    modified: Boolean,
    onClick: () -> Unit
) {
    val label = stringResource(adjustmentLabelRes(adjustment))
    Column(
        modifier = Modifier
            .width(80.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("editor_tool_${adjustment.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (selected) OpticalWhite else AnodizedSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(adjustmentIcon(adjustment)),
                contentDescription = label,
                tint = if (selected) ObsidianBlack else SilverEngraving,
                modifier = Modifier.size(22.dp)
            )
            if (modified) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(TelemetryAmber)
                        .border(1.5.dp, if (selected) OpticalWhite else AnodizedSurface, CircleShape)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) OpticalWhite else MutedTitanium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BeforeAfterPhotoCanvas(
    paintEnabled: Boolean,
    onPaint: (Pt, Boolean) -> Unit,
    original: Bitmap,
    edited: Bitmap,
    splitCompareEnabled: Boolean,
    splitRatio: Float,
    isHoldingCompare: Boolean,
    onSplitDelta: (Float) -> Unit,
    onHoldingCompareChange: (Boolean) -> Unit
) {
    val paintNow by rememberUpdatedState(onPaint)
    val origImage = remember(original) { original.asImageBitmap() }
    val editImage = remember(edited) { edited.asImageBitmap() }
    var photoWidthPx by remember { mutableStateOf(1f) }
    val photoShape = RoundedCornerShape(14.dp)
    val aspect = original.width.toFloat() / original.height.toFloat().coerceAtLeast(1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val fitsByWidth = maxWidth.value / maxHeight.value.coerceAtLeast(1f) < aspect
        val photoWidth = if (fitsByWidth) maxWidth else maxHeight * aspect
        val photoHeight = if (fitsByWidth) maxWidth / aspect else maxHeight

        Box(
            modifier = Modifier
                .size(photoWidth, photoHeight)
                .clip(photoShape)
                .border(0.75.dp, HairlineTitanium, photoShape)
                .onSizeChanged { photoWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(paintEnabled) {
                    if (paintEnabled) {
                        detectDragGestures(
                            onDragStart = { o ->
                                paintNow(Pt(o.x / size.width, o.y / size.height), true)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                paintNow(Pt(change.position.x / size.width, change.position.y / size.height), false)
                            }
                        )
                    }
                }
                .pointerInput(paintEnabled) {
                    if (paintEnabled) {
                        detectTapGestures(
                            onTap = { o -> paintNow(Pt(o.x / size.width, o.y / size.height), true) }
                        )
                    }
                }
                .pointerInput(splitCompareEnabled, photoWidthPx, paintEnabled) {
                    if (paintEnabled) {
                        return@pointerInput
                    }
                    if (splitCompareEnabled) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            onSplitDelta(dragAmount / photoWidthPx)
                        }
                    } else {
                        detectTapGestures(
                            onPress = {
                                onHoldingCompareChange(true)
                                tryAwaitRelease()
                                onHoldingCompareChange(false)
                            }
                        )
                    }
                }
                .testTag("editor_photo_canvas")
        ) {
            if (splitCompareEnabled) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dst = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    val dividerX = size.width * splitRatio
                    clipRect(left = 0f, top = 0f, right = dividerX, bottom = size.height) {
                        drawImage(image = origImage, dstSize = dst)
                    }
                    clipRect(left = dividerX, top = 0f, right = size.width, bottom = size.height) {
                        drawImage(image = editImage, dstSize = dst)
                    }
                    drawLine(
                        color = Color.Black.copy(alpha = 0.55f),
                        start = Offset(dividerX, 0f),
                        end = Offset(dividerX, size.height),
                        strokeWidth = 3.dp.toPx()
                    )
                    drawLine(
                        color = OpticalWhite,
                        start = Offset(dividerX, 0f),
                        end = Offset(dividerX, size.height),
                        strokeWidth = 1.25.dp.toPx()
                    )
                    val handleCenter = Offset(dividerX, size.height / 2f)
                    drawCircle(ObsidianBlack, radius = 15.dp.toPx(), center = handleCenter)
                    drawCircle(OpticalWhite, radius = 13.dp.toPx(), center = handleCenter)
                    drawCircle(ObsidianBlack, radius = 4.dp.toPx(), center = handleCenter)
                }
                ComparePillBadge(
                    text = stringResource(R.string.editor_before),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                )
                ComparePillBadge(
                    text = stringResource(R.string.editor_after),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                )
            } else {
                Image(
                    bitmap = if (isHoldingCompare) origImage else editImage,
                    contentDescription = if (isHoldingCompare) {
                        stringResource(R.string.editor_before)
                    } else {
                        stringResource(R.string.editor_after)
                    },
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                if (isHoldingCompare) {
                    ComparePillBadge(
                        text = stringResource(R.string.editor_before),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    )
                }
            }
        }
    }
}

private fun adjustmentLabelRes(adjustment: EditorAdjustment): Int = when (adjustment) {
    EditorAdjustment.EXPOSURE -> R.string.adj_exposure
    EditorAdjustment.CONTRAST -> R.string.adj_contrast
    EditorAdjustment.HIGHLIGHTS -> R.string.adj_highlights
    EditorAdjustment.SHADOWS -> R.string.adj_shadows
    EditorAdjustment.TEMPERATURE -> R.string.adj_temperature
    EditorAdjustment.TINT -> R.string.adj_tint
    EditorAdjustment.SATURATION -> R.string.adj_saturation
    EditorAdjustment.SHARPNESS -> R.string.adj_sharpness
    EditorAdjustment.GRAIN -> R.string.adj_grain
    EditorAdjustment.VIGNETTE -> R.string.adj_vignette
}

private fun adjustmentIcon(adjustment: EditorAdjustment): Int = when (adjustment) {
    EditorAdjustment.EXPOSURE -> FaIcon.PlusMinus
    EditorAdjustment.CONTRAST -> FaIcon.CircleHalfStroke
    EditorAdjustment.HIGHLIGHTS -> FaIcon.Lightbulb
    EditorAdjustment.SHADOWS -> FaIcon.Moon
    EditorAdjustment.TEMPERATURE -> FaIcon.TemperatureHalf
    EditorAdjustment.TINT -> FaIcon.Droplet
    EditorAdjustment.SATURATION -> FaIcon.Palette
    EditorAdjustment.SHARPNESS -> FaIcon.Gem
    EditorAdjustment.GRAIN -> FaIcon.Braille
    EditorAdjustment.VIGNETTE -> FaIcon.Bullseye
}

@Composable
private fun EmptyEditorPrompt(
    onImportClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 340.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(150.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCornerBrackets(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    arm = 28.dp.toPx(),
                    color = OpticalWhite,
                    strokeWidth = 2.dp.toPx()
                )
            }
            Icon(
                painter = painterResource(FaIcon.Images),
                contentDescription = null,
                tint = SilverEngraving,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.editor_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = OpticalWhite,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.editor_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = SilverEngraving,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = onImportClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = OpticalWhite,
                contentColor = ObsidianBlack
            ),
            shape = CircleShape,
            modifier = Modifier
                .height(52.dp)
                .testTag("editor_empty_import_button")
        ) {
            Text(
                text = stringResource(R.string.editor_import_photo),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun SaveEditorPresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteChassis,
        titleContentColor = OpticalWhite,
        textContentColor = SilverEngraving,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = stringResource(R.string.preset_save_dialog_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 24) name = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.preset_name_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedTitanium
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OpticalWhite,
                    unfocusedBorderColor = HairlineTitanium,
                    focusedTextColor = OpticalWhite,
                    unfocusedTextColor = OpticalWhite,
                    cursorColor = TelemetryAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_preset_name_input")
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim()) },
                modifier = Modifier.testTag("editor_confirm_preset_button")
            ) {
                Text(
                    text = stringResource(R.string.preset_save),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (name.isNotBlank()) TelemetryAmber else MutedTitanium
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.preset_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = SilverEngraving
                )
            }
        }
    )
}
