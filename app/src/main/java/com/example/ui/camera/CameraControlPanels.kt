package com.example.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.CameraCapabilities
import com.example.model.FpsOption
import com.example.model.GridGuide
import com.example.model.PhoneMode
import com.example.model.ResolutionOption
import com.example.model.StabilizerMode
import com.example.model.VideoQualityOption
import com.example.model.formatEvValue
import com.example.ui.components.NimzzSlider
import com.example.ui.components.rememberSoftTick
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.MatteChassis
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.NimzzReadout
import com.example.ui.theme.NimzzReadoutSmall
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import com.example.viewmodel.CameraUiState
import kotlin.math.abs
import kotlin.math.roundToInt

private val DrawerShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

@Composable
fun ZoomSelectorBar(
    capabilities: CameraCapabilities,
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!capabilities.supportsZoom) return

    val tick = rememberSoftTick()
    val stops = remember(capabilities.minZoomRatio, capabilities.maxZoomRatio) {
        buildList {
            if (capabilities.minZoomRatio <= 0.65f) add(0.5f)
            add(1.0f)
            if (capabilities.maxZoomRatio >= 2.0f) add(2.0f)
            if (capabilities.maxZoomRatio >= 5.0f) add(5.0f)
            else if (capabilities.maxZoomRatio >= 3.0f) add(3.0f)
        }.filter { it >= capabilities.minZoomRatio - 0.05f && it <= capabilities.maxZoomRatio + 0.05f }
            .distinct()
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(ScrimDark)
            .border(0.75.dp, HairlineTitanium, CircleShape)
            .padding(horizontal = 5.dp, vertical = 5.dp)
            .testTag("zoom_selector_bar"),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val closestStop = stops.minByOrNull { abs(it - currentZoom) }
        stops.forEach { stop ->
            val isSelected = closestStop == stop && abs(stop - currentZoom) < 0.35f
            val label = if (isSelected && abs(stop - currentZoom) >= 0.08f) {
                String.format("%.1f×", currentZoom)
            } else if (stop < 1f) {
                ".5×"
            } else {
                "${stop.toInt()}×"
            }

            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 34.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) OpticalWhite else Color.Transparent)
                    .clickable {
                        tick()
                        onSelectZoom(stop)
                    }
                    .testTag("zoom_stop_${stop}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) ObsidianBlack else SilverEngraving
                )
            }
        }
    }
}

@Composable
fun ManualControlDrawer(
    state: CameraUiState,
    onExposureIndexChange: (Int) -> Unit,
    onManualFocusToggle: (Boolean) -> Unit,
    onManualFocusProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val caps = state.capabilities

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(DrawerShape)
            .background(MatteChassis.copy(alpha = 0.96f))
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)
            .testTag("manual_control_drawer"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.label_ev),
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalWhite
                )
                Spacer(modifier = Modifier.width(12.dp))
                if (caps.supportsExposureCompensation) {
                    Text(
                        text = "${formatEvValue(state.currentEv)} EV",
                        style = NimzzReadout,
                        color = if (state.exposureIndex != 0) TelemetryAmber else SilverEngraving
                    )
                } else {
                    Text(
                        text = stringResource(R.string.label_unsupported),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedTitanium
                    )
                }
            }

            if (caps.supportsExposureCompensation && state.exposureIndex != 0) {
                Text(
                    text = stringResource(R.string.label_reset),
                    style = MaterialTheme.typography.labelMedium,
                    color = TelemetryAmber,
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(0.75.dp, TelemetryAmber.copy(alpha = 0.6f), CircleShape)
                        .clickable { onExposureIndexChange(0) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .testTag("reset_ev_button")
                )
            }
        }

        if (caps.supportsExposureCompensation) {
            NimzzSlider(
                value = state.exposureIndex.toFloat(),
                onValueChange = { onExposureIndexChange(it.roundToInt()) },
                valueRange = caps.exposureRangeMin.toFloat()..caps.exposureRangeMax.toFloat(),
                activeColor = TelemetryAmber,
                fromZero = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .testTag("exposure_slider")
            )
        }

        HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.label_focus_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalWhite
                )
                Spacer(modifier = Modifier.width(12.dp))
                val focusText = when {
                    !caps.supportsManualFocus -> stringResource(R.string.label_af_only)
                    !state.manualFocusEnabled -> stringResource(R.string.label_af_auto)
                    state.manualFocusProgress <= 0.03f -> stringResource(R.string.label_infinity)
                    else -> {
                        val diopters = state.focusDistanceDiopters
                        val meters = if (diopters > 0.05f) 1f / diopters else 99f
                        if (meters >= 10f) "∞" else String.format("%.2f m", meters)
                    }
                }
                Text(
                    text = focusText,
                    style = if (state.manualFocusEnabled) NimzzReadout else MaterialTheme.typography.bodySmall,
                    color = if (state.manualFocusEnabled) TelemetryAmber else SilverEngraving
                )
            }

            if (caps.supportsManualFocus) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AnodizedSurface)
                        .padding(3.dp)
                ) {
                    FocusModeChip(
                        label = stringResource(R.string.label_af),
                        selected = !state.manualFocusEnabled,
                        onClick = { onManualFocusToggle(false) },
                        modifier = Modifier.testTag("af_mode_chip")
                    )
                    FocusModeChip(
                        label = stringResource(R.string.label_focus),
                        selected = state.manualFocusEnabled,
                        onClick = { onManualFocusToggle(true) },
                        modifier = Modifier.testTag("mf_mode_chip")
                    )
                }
            }
        }

        if (caps.supportsManualFocus && state.manualFocusEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("∞", style = MaterialTheme.typography.labelLarge, color = SilverEngraving)
                NimzzSlider(
                    value = state.manualFocusProgress,
                    onValueChange = onManualFocusProgressChange,
                    valueRange = 0f..1f,
                    activeColor = TelemetryAmber,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag("manual_focus_slider")
                )
                Text(
                    text = stringResource(R.string.label_macro),
                    style = MaterialTheme.typography.labelMedium,
                    color = SilverEngraving
                )
            }
        }
    }
}

@Composable
private fun FocusModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) OpticalWhite else AnodizedSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ObsidianBlack else SilverEngraving
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraSettingsSheet(
    state: CameraUiState,
    hasAudioPermission: Boolean,
    onDismiss: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectResolution: (ResolutionOption) -> Unit,
    onSelectPhoneMode: (PhoneMode?) -> Unit,
    onSelectGrid: (GridGuide) -> Unit,
    onSelectFps: (FpsOption) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onSelectStabilizer: (StabilizerMode) -> Unit,
    onToggleStabilizerFlip: (Boolean) -> Unit,
    onToggleSteadyShutter: (Boolean) -> Unit,
    onToggleRecordAudio: (Boolean) -> Unit,
    onRequestAudioPermission: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val caps = state.capabilities

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MatteChassis,
        contentColor = OpticalWhite,
        shape = DrawerShape,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(HairlineTitanium)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("camera_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = OpticalWhite
                )
                Text(
                    text = "Camera2 ${caps.hardwareLevelLabel.lowercase().replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TelemetryAmber,
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(0.75.dp, TelemetryAmber.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            SettingsSectionHeader(stringResource(R.string.settings_language))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SelectableSpecChip(
                    title = stringResource(R.string.lang_system),
                    subtitle = null,
                    selected = state.appLanguage == AppLanguage.SYSTEM,
                    onClick = { onSelectLanguage(AppLanguage.SYSTEM) },
                    modifier = Modifier.testTag("lang_chip_system")
                )
                SelectableSpecChip(
                    title = stringResource(R.string.lang_indonesian),
                    subtitle = "ID",
                    selected = state.appLanguage == AppLanguage.INDONESIAN,
                    onClick = { onSelectLanguage(AppLanguage.INDONESIAN) },
                    modifier = Modifier.testTag("lang_chip_indonesian")
                )
                SelectableSpecChip(
                    title = stringResource(R.string.lang_english),
                    subtitle = "EN",
                    selected = state.appLanguage == AppLanguage.ENGLISH,
                    onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                    modifier = Modifier.testTag("lang_chip_english")
                )
            }

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            SettingsSectionHeader(stringResource(R.string.settings_phone_mode))
            if (caps.supportedPhoneModes.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_phone_mode_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedTitanium
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectableSpecChip(
                        title = stringResource(R.string.phone_mode_off),
                        subtitle = null,
                        selected = state.activePhoneMode == null,
                        onClick = { onSelectPhoneMode(null) },
                        modifier = Modifier.testTag("phone_mode_chip_off")
                    )
                    caps.supportedPhoneModes.forEach { mode ->
                        val label = when (mode) {
                            PhoneMode.AUTO -> stringResource(R.string.phone_mode_auto)
                            PhoneMode.HDR -> stringResource(R.string.phone_mode_hdr)
                            PhoneMode.NIGHT -> stringResource(R.string.phone_mode_night)
                            PhoneMode.BOKEH -> stringResource(R.string.phone_mode_bokeh)
                            PhoneMode.FACE_RETOUCH -> stringResource(R.string.phone_mode_face)
                        }
                        SelectableSpecChip(
                            title = label,
                            subtitle = null,
                            selected = state.activePhoneMode == mode,
                            onClick = { onSelectPhoneMode(mode) },
                            modifier = Modifier.testTag("phone_mode_chip_${mode.name}")
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_phone_mode_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedTitanium
                )
            }

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            if (caps.supportedPhotoResolutions.isNotEmpty()) {
                SettingsSectionHeader(stringResource(R.string.settings_photo_resolution))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    caps.supportedPhotoResolutions.forEach { res ->
                        val selected = state.selectedResolution?.key == res.key
                        SelectableSpecChip(
                            title = if (res.isHighRes) {
                                "${res.shortLabel} ${stringResource(R.string.label_high_res)}"
                            } else {
                                res.shortLabel
                            },
                            subtitle = "${res.width}×${res.height}",
                            selected = selected,
                            onClick = { onSelectResolution(res) },
                            modifier = Modifier.testTag("resolution_chip_${res.key}")
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_resolution_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedTitanium
                )
            }

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            SettingsSectionHeader(stringResource(R.string.settings_composition_grid))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GridGuide.entries.forEach { guide ->
                    val label = when (guide) {
                        GridGuide.OFF -> stringResource(R.string.grid_off)
                        GridGuide.RULE_OF_THIRDS -> stringResource(R.string.grid_thirds)
                        GridGuide.GOLDEN_RATIO -> stringResource(R.string.grid_golden)
                        GridGuide.CENTER_CROSS -> stringResource(R.string.grid_crosshair)
                        GridGuide.DIAGONAL -> stringResource(R.string.grid_diagonal)
                    }
                    SelectableSpecChip(
                        title = label,
                        subtitle = null,
                        selected = state.gridGuide == guide,
                        onClick = { onSelectGrid(guide) },
                        modifier = Modifier.testTag("grid_chip_${guide.name}")
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_level_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MutedTitanium
            )

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsSectionHeader(stringResource(R.string.settings_video_fps))
                Text(
                    text = stringResource(R.string.settings_target_quality, state.selectedVideoQuality?.label ?: caps.videoQualityLabel),
                    style = MaterialTheme.typography.labelMedium,
                    color = SilverEngraving
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                caps.supportedVideoFpsOptions.forEach { fps ->
                    SelectableSpecChip(
                        title = fps.label,
                        subtitle = null,
                        selected = state.selectedFps == fps,
                        onClick = { onSelectFps(fps) },
                        modifier = Modifier.testTag("fps_chip_${fps.maxFps}")
                    )
                }
            }

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            if (caps.supportedVideoQualities.isNotEmpty()) {
                SettingsSectionHeader(stringResource(R.string.settings_video_resolution))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    caps.supportedVideoQualities.forEach { quality ->
                        SelectableSpecChip(
                            title = quality.label,
                            subtitle = "${quality.width}×${quality.height}",
                            selected = state.selectedVideoQuality?.key == quality.key,
                            onClick = { onSelectVideoQuality(quality) },
                            modifier = Modifier.testTag("video_quality_chip_${quality.key}")
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_video_quality_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedTitanium
                )

                HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))
            }

            SettingsSectionHeader(stringResource(R.string.settings_stabilization))
            val hardwareStab = caps.supportsVideoStabilization || caps.supportsPreviewStabilization
            val shownStabilizer = when {
                state.stabilizerMode == StabilizerMode.GYRO && !caps.supportsGyroStabilizer ->
                    StabilizerMode.OFF
                state.stabilizerMode == StabilizerMode.STANDARD && !hardwareStab ->
                    StabilizerMode.OFF
                else -> state.stabilizerMode
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SelectableSpecChip(
                    title = stringResource(R.string.stabilizer_off),
                    subtitle = null,
                    selected = shownStabilizer == StabilizerMode.OFF,
                    onClick = { onSelectStabilizer(StabilizerMode.OFF) },
                    modifier = Modifier.testTag("stabilizer_chip_off")
                )
                if (hardwareStab) {
                    SelectableSpecChip(
                        title = stringResource(R.string.stabilizer_standard),
                        subtitle = null,
                        selected = shownStabilizer == StabilizerMode.STANDARD,
                        onClick = { onSelectStabilizer(StabilizerMode.STANDARD) },
                        modifier = Modifier.testTag("stabilizer_chip_standard")
                    )
                }
                if (caps.supportsGyroStabilizer) {
                    SelectableSpecChip(
                        title = stringResource(R.string.stabilizer_gyro),
                        subtitle = null,
                        selected = shownStabilizer == StabilizerMode.GYRO,
                        onClick = { onSelectStabilizer(StabilizerMode.GYRO) },
                        modifier = Modifier.testTag("stabilizer_chip_gyro")
                    )
                }
            }
            Text(
                text = when {
                    !hardwareStab && !caps.supportsGyroStabilizer ->
                        stringResource(R.string.settings_stabilizer_none)
                    shownStabilizer == StabilizerMode.GYRO ->
                        stringResource(R.string.settings_stabilizer_hint_gyro)
                    shownStabilizer == StabilizerMode.STANDARD ->
                        stringResource(R.string.settings_stabilizer_hint_standard)
                    else -> stringResource(R.string.settings_stabilizer_hint_off)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MutedTitanium
            )
            if (shownStabilizer == StabilizerMode.GYRO) {
                HardwareToggleRow(
                    title = stringResource(R.string.settings_stabilizer_flip),
                    subtitle = stringResource(R.string.settings_stabilizer_flip_hint),
                    checked = state.stabilizerFlip,
                    enabled = true,
                    onCheckedChange = onToggleStabilizerFlip,
                    testTag = "stabilizer_flip_switch"
                )
            }
            HardwareToggleRow(
                title = stringResource(R.string.settings_steady_shutter),
                subtitle = if (caps.hasGyroscope) {
                    stringResource(R.string.settings_steady_shutter_hint)
                } else {
                    stringResource(R.string.settings_hardware_unsupported)
                },
                checked = caps.hasGyroscope && state.steadyShutter,
                enabled = caps.hasGyroscope,
                onCheckedChange = onToggleSteadyShutter,
                testTag = "steady_shutter_switch"
            )

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            HardwareToggleRow(
                title = stringResource(R.string.settings_audio_recording),
                subtitle = if (hasAudioPermission) {
                    stringResource(R.string.settings_audio_enabled)
                } else {
                    stringResource(R.string.settings_audio_tap_grant)
                },
                checked = hasAudioPermission && state.recordAudioEnabled,
                enabled = true,
                onCheckedChange = { wantAudio ->
                    if (wantAudio && !hasAudioPermission) {
                        onRequestAudioPermission()
                    } else {
                        onToggleRecordAudio(wantAudio)
                    }
                },
                testTag = "record_audio_switch"
            )

            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))

            SettingsSectionHeader(stringResource(R.string.settings_hardware_profile))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AnodizedSurface)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                SpecRow(
                    label = stringResource(R.string.settings_spec_zoom),
                    value = String.format("%.1f× – %.1f×", caps.minZoomRatio, caps.maxZoomRatio),
                    showDivider = true
                )
                SpecRow(
                    label = stringResource(R.string.settings_spec_manual_focus),
                    value = if (caps.supportsManualFocus) {
                        stringResource(R.string.value_supported)
                    } else {
                        stringResource(R.string.value_unavailable)
                    },
                    showDivider = true
                )
                SpecRow(
                    label = stringResource(R.string.settings_spec_flash),
                    value = if (caps.hasFlashUnit) {
                        stringResource(R.string.value_yes)
                    } else {
                        stringResource(R.string.value_none)
                    },
                    showDivider = false
                )
            }
        }
    }
}

@Composable
private fun SpecRow(
    label: String,
    value: String,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = SilverEngraving
            )
            Text(
                text = value,
                style = NimzzReadoutSmall,
                color = OpticalWhite
            )
        }
        if (showDivider) {
            HorizontalDivider(color = HairlineTitanium.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = SilverEngraving
    )
}

@Composable
private fun SelectableSpecChip(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) OpticalWhite else AnodizedSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ObsidianBlack else OpticalWhite
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) HairlineTitanium else MutedTitanium
            )
        }
    }
}

@Composable
private fun HardwareToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) OpticalWhite else MutedTitanium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedTitanium
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = OpticalWhite,
                checkedBorderColor = OpticalWhite,
                uncheckedThumbColor = SilverEngraving,
                uncheckedTrackColor = AnodizedSurface,
                uncheckedBorderColor = HairlineTitanium,
                disabledCheckedThumbColor = MutedTitanium,
                disabledCheckedTrackColor = AnodizedSurface,
                disabledUncheckedThumbColor = MutedTitanium,
                disabledUncheckedTrackColor = ObsidianBlack,
                disabledUncheckedBorderColor = HairlineTitanium
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
