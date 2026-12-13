package com.example.ui.camera

import com.example.ui.theme.FaIcon
import androidx.compose.ui.res.painterResource
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.example.ui.components.rememberLatestThumbSource
import com.example.ui.components.rememberPresetThumbnails
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BuiltInPresets
import com.example.model.ColorGradeParams
import com.example.model.FilterPreset
import com.example.ui.components.NimzzSlider
import com.example.ui.components.filmPerforations
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.FilmBase
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.LeicaCrimson
import com.example.ui.theme.MatteChassis
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.NimzzReadout
import com.example.ui.theme.NimzzReadoutSmall
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import kotlin.math.roundToInt

private val DrawerShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
private val FrameWidth = 88.dp
private val WindowShape = RoundedCornerShape(3.dp)

@Composable
fun FilterPresetDrawer(
    presets: List<FilterPreset>,
    activePresetId: String,
    intensity: Float,
    onSelectPreset: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenCreatePreset: () -> Unit,
    onDeleteCustomPreset: (Long, String) -> Unit,
    latestMediaUri: Uri? = null,
    latestMediaIsVideo: Boolean = false,
    modifier: Modifier = Modifier
) {
    val thumbSource = rememberLatestThumbSource(latestMediaUri, latestMediaIsVideo)
    val thumbnails = rememberPresetThumbnails(
        source = thumbSource?.bitmap,
        sourceKey = thumbSource?.key ?: "none",
        presets = presets
    )
    val activePreset = presets.firstOrNull { it.id == activePresetId } ?: BuiltInPresets.list.first()
    val showIntensity = activePreset.id != BuiltInPresets.ORIGINAL_ID

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(DrawerShape)
            .background(MatteChassis.copy(alpha = 0.96f))
            .padding(top = 16.dp)
            .testTag("filter_preset_drawer"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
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

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (activePreset.isCustom && activePreset.customDbId != null) {
                    IconButton(
                        onClick = { onDeleteCustomPreset(activePreset.customDbId, activePreset.id) },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("delete_custom_preset_button")
                    ) {
                        Icon(
                            painter = painterResource(FaIcon.TrashCan),
                            contentDescription = stringResource(R.string.preset_delete),
                            tint = LeicaCrimson,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (showIntensity) {
                    Text(
                        text = "${(intensity * 100f).roundToInt()}%",
                        style = NimzzReadout,
                        color = TelemetryAmber
                    )
                }
            }
        }

        if (showIntensity) {
            NimzzSlider(
                value = intensity,
                onValueChange = onIntensityChange,
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(32.dp)
                    .testTag("filter_intensity_slider")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .background(FilmBase)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                modifier = Modifier.testTag("filter_preset_list")
            ) {
                itemsIndexed(presets, key = { _, preset -> preset.id }) { index, preset ->
                    PresetFilmChip(
                        preset = preset,
                        selected = preset.id == activePresetId,
                        onClick = { onSelectPreset(preset.id) },
                        frameIndex = index + 1,
                        thumbnail = thumbnails[preset.id]
                    )
                }

                item(key = "create_new_preset") {
                    BlankFrame(onClick = onOpenCreatePreset)
                }
            }
        }
    }
}

@Composable
private fun BlankFrame(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(FrameWidth)
            .background(FilmBase)
            .filmPerforations()
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 14.dp)
            .testTag("create_custom_preset_button"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .drawBehind {
                    drawRoundRect(
                        color = TelemetryAmber.copy(alpha = 0.7f),
                        topLeft = Offset(0f, 0f),
                        size = size,
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        style = Stroke(
                            width = 1.25.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(5.dp.toPx(), 4.dp.toPx())
                            )
                        )
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(FaIcon.Plus),
                contentDescription = stringResource(R.string.preset_create_new),
                tint = TelemetryAmber,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = stringResource(R.string.label_new),
            style = MaterialTheme.typography.labelSmall,
            color = TelemetryAmber,
            maxLines = 1
        )
    }
}

@Composable
fun PresetFilmChip(
    preset: FilterPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    frameIndex: Int? = null,
    thumbnail: ImageBitmap? = null,
    frameWidth: Dp = FrameWidth,
    windowHeight: Dp = 72.dp
) {
    val dimAlpha = if (selected) 1f else 0.78f
    val primaryColor = Color(preset.swatchPrimaryHex)
    val accentColor = Color(preset.swatchAccentHex)

    Column(
        modifier = modifier
            .width(frameWidth)
            .background(FilmBase)
            .filmPerforations()
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 14.dp)
            .testTag("preset_chip_${preset.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(windowHeight)
                .clip(WindowShape)
                .background(Brush.linearGradient(colors = listOf(primaryColor, accentColor)))
                .then(
                    if (selected) {
                        Modifier.border(2.dp, TelemetryAmber, WindowShape)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = preset.name,
                    contentScale = ContentScale.Crop,
                    alpha = dimAlpha,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (preset.isCustom) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(TelemetryAmber)
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (frameIndex != null) {
                Text(
                    text = String.format("%02d", frameIndex),
                    style = NimzzReadoutSmall,
                    color = if (selected) TelemetryAmber else TelemetryAmber.copy(alpha = 0.5f),
                    maxLines = 1
                )
            }
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) OpticalWhite else SilverEngraving,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun CreateCustomPresetDialog(
    initialParams: ColorGradeParams,
    onDismiss: () -> Unit,
    onSave: (String, ColorGradeParams) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var exposure by remember { mutableFloatStateOf(initialParams.exposure) }
    var contrast by remember { mutableFloatStateOf(initialParams.contrast) }
    var temperature by remember { mutableFloatStateOf(initialParams.temperature) }
    var saturation by remember { mutableFloatStateOf(initialParams.saturation) }
    var grain by remember { mutableFloatStateOf(initialParams.grain) }
    var vignette by remember { mutableFloatStateOf(initialParams.vignette) }
    var monochrome by remember { mutableStateOf(initialParams.monochrome > 0.5f) }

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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        .testTag("custom_preset_name_input")
                )

                CompactPresetSlider(stringResource(R.string.adj_exposure), exposure, -1.5f..1.5f) { exposure = it }
                CompactPresetSlider(stringResource(R.string.adj_contrast), contrast, -0.8f..0.8f) { contrast = it }
                CompactPresetSlider(stringResource(R.string.adj_temperature), temperature, -0.8f..0.8f) { temperature = it }
                CompactPresetSlider(stringResource(R.string.adj_saturation), saturation, -1.0f..0.8f) { saturation = it }
                CompactPresetSlider(stringResource(R.string.adj_grain), grain, 0f..0.8f) { grain = it }
                CompactPresetSlider(stringResource(R.string.adj_vignette), vignette, 0f..0.8f) { vignette = it }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.preset_monochrome_bw),
                        style = MaterialTheme.typography.bodyMedium,
                        color = OpticalWhite
                    )
                    Switch(
                        checked = monochrome,
                        onCheckedChange = { monochrome = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBlack,
                            checkedTrackColor = OpticalWhite,
                            checkedBorderColor = OpticalWhite,
                            uncheckedThumbColor = SilverEngraving,
                            uncheckedTrackColor = AnodizedSurface,
                            uncheckedBorderColor = HairlineTitanium
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val params = initialParams.copy(
                        exposure = exposure,
                        contrast = contrast,
                        temperature = temperature,
                        saturation = saturation,
                        grain = grain,
                        vignette = vignette,
                        monochrome = if (monochrome) 1.0f else 0.0f
                    )
                    onSave(name.trim(), params)
                },
                modifier = Modifier.testTag("confirm_save_preset_button")
            ) {
                Text(
                    text = stringResource(R.string.preset_save),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (name.isNotBlank()) TelemetryAmber else MutedTitanium
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_save_preset_button")
            ) {
                Text(
                    text = stringResource(R.string.preset_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = SilverEngraving
                )
            }
        }
    )
}

@Composable
private fun CompactPresetSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = SilverEngraving)
            Text(
                text = String.format("%+.2f", value),
                style = NimzzReadoutSmall,
                color = TelemetryAmber
            )
        }
        NimzzSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            fromZero = range.start < 0f,
            activeColor = TelemetryAmber,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        )
    }
}
