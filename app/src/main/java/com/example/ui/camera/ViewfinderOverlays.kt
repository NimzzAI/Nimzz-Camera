package com.example.ui.camera

import com.example.ui.theme.FaIcon
import androidx.compose.ui.res.painterResource
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CaptureMode
import com.example.model.FlashMode
import com.example.model.GridGuide
import com.example.model.PhoneMode
import com.example.model.formatDurationTimer
import com.example.ui.components.NimzzBrushes
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.LeicaCrimson
import com.example.ui.theme.NimzzReadout
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import com.example.viewmodel.CameraUiState
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

@Composable
fun CompositionGridOverlay(
    guide: GridGuide,
    modifier: Modifier = Modifier
) {
    if (guide == GridGuide.OFF) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val shadowColor = Color.Black.copy(alpha = 0.35f)
        val lineColor = OpticalWhite.copy(alpha = 0.38f)
        val strokePx = 1.dp.toPx()

        when (guide) {
            GridGuide.OFF -> Unit
            GridGuide.RULE_OF_THIRDS -> {
                val x1 = w / 3f
                val x2 = 2f * w / 3f
                val y1 = h / 3f
                val y2 = 2f * h / 3f
                drawHairline(Offset(x1, 0f), Offset(x1, h), shadowColor, lineColor, strokePx)
                drawHairline(Offset(x2, 0f), Offset(x2, h), shadowColor, lineColor, strokePx)
                drawHairline(Offset(0f, y1), Offset(w, y1), shadowColor, lineColor, strokePx)
                drawHairline(Offset(0f, y2), Offset(w, y2), shadowColor, lineColor, strokePx)
            }

            GridGuide.GOLDEN_RATIO -> {
                val phiA = 0.382f
                val phiB = 0.618f
                drawHairline(Offset(w * phiA, 0f), Offset(w * phiA, h), shadowColor, lineColor, strokePx)
                drawHairline(Offset(w * phiB, 0f), Offset(w * phiB, h), shadowColor, lineColor, strokePx)
                drawHairline(Offset(0f, h * phiA), Offset(w, h * phiA), shadowColor, lineColor, strokePx)
                drawHairline(Offset(0f, h * phiB), Offset(w, h * phiB), shadowColor, lineColor, strokePx)
            }

            GridGuide.CENTER_CROSS -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = 22.dp.toPx()
                val gap = 6.dp.toPx()
                drawHairline(Offset(cx - arm, cy), Offset(cx - gap, cy), shadowColor, lineColor, strokePx)
                drawHairline(Offset(cx + gap, cy), Offset(cx + arm, cy), shadowColor, lineColor, strokePx)
                drawHairline(Offset(cx, cy - arm), Offset(cx, cy - gap), shadowColor, lineColor, strokePx)
                drawHairline(Offset(cx, cy + gap), Offset(cx, cy + arm), shadowColor, lineColor, strokePx)

                // Subtle 1:1 square framing reference ticks
                val sq = minOf(w, h) * 0.78f
                val left = cx - sq / 2f
                val top = cy - sq / 2f
                val corner = 18.dp.toPx()
                drawHairline(Offset(left, top), Offset(left + corner, top), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left, top), Offset(left, top + corner), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left + sq - corner, top), Offset(left + sq, top), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left + sq, top), Offset(left + sq, top + corner), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left, top + sq), Offset(left + corner, top + sq), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left, top + sq - corner), Offset(left, top + sq), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left + sq - corner, top + sq), Offset(left + sq, top + sq), shadowColor, lineColor, strokePx)
                drawHairline(Offset(left + sq, top + sq - corner), Offset(left + sq, top + sq), shadowColor, lineColor, strokePx)
            }

            GridGuide.DIAGONAL -> {
                drawHairline(Offset(0f, 0f), Offset(w, h), shadowColor, lineColor, strokePx)
                drawHairline(Offset(w, 0f), Offset(0f, h), shadowColor, lineColor, strokePx)
            }
        }
    }
}

private fun DrawScope.drawHairline(
    start: Offset,
    end: Offset,
    shadowColor: Color,
    lineColor: Color,
    strokeWidth: Float
) {
    drawLine(
        color = shadowColor,
        start = start,
        end = end,
        strokeWidth = strokeWidth * 2f
    )
    drawLine(
        color = lineColor,
        start = start,
        end = end,
        strokeWidth = strokeWidth
    )
}

internal fun DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    arm: Float,
    color: Color,
    strokeWidth: Float
) {
    drawLine(color, Offset(left, top), Offset(left + arm, top), strokeWidth)
    drawLine(color, Offset(left, top), Offset(left, top + arm), strokeWidth)
    drawLine(color, Offset(right, top), Offset(right - arm, top), strokeWidth)
    drawLine(color, Offset(right, top), Offset(right, top + arm), strokeWidth)
    drawLine(color, Offset(left, bottom), Offset(left + arm, bottom), strokeWidth)
    drawLine(color, Offset(left, bottom), Offset(left, bottom - arm), strokeWidth)
    drawLine(color, Offset(right, bottom), Offset(right - arm, bottom), strokeWidth)
    drawLine(color, Offset(right, bottom), Offset(right, bottom - arm), strokeWidth)
}

@Composable
fun FocusReticleOverlay(
    focusPoint: Offset?,
    isManualMode: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = focusPoint != null,
        enter = fadeIn(tween(90)),
        exit = fadeOut(tween(260)),
        modifier = modifier
    ) {
        val pt = focusPoint ?: return@AnimatedVisibility
        val accent = if (isManualMode) TelemetryAmber else OpticalWhite
        val lockScale = remember(pt) { Animatable(1.45f) }
        LaunchedEffect(pt) {
            lockScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseHalf = 30.dp.toPx()
            val half = baseHalf * lockScale.value
            val cx = pt.x.coerceIn(baseHalf, size.width - baseHalf)
            val cy = pt.y.coerceIn(baseHalf, size.height - baseHalf)
            val stroke = 1.75.dp.toPx()
            drawCornerBrackets(
                left = cx - half,
                top = cy - half,
                right = cx + half,
                bottom = cy + half,
                arm = 10.dp.toPx(),
                color = Color.Black.copy(alpha = 0.35f),
                strokeWidth = stroke * 2f
            )
            drawCornerBrackets(
                left = cx - half,
                top = cy - half,
                right = cx + half,
                bottom = cy + half,
                arm = 10.dp.toPx(),
                color = accent,
                strokeWidth = stroke
            )
            drawCircle(color = accent, radius = 2.dp.toPx(), center = Offset(cx, cy))
        }
    }
}

@Composable
fun HorizonLevelIndicator(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var rollDegrees by remember { mutableFloatStateOf(0f) }
    var tiltAvailable by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                if (hypot(x, y) < 4f) {
                    tiltAvailable = false
                    return
                }
                var angle = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
                angle %= 90f
                if (angle > 45f) angle -= 90f
                if (angle < -45f) angle += 90f
                rollDegrees += (angle - rollDegrees) * 0.25f
                tiltAvailable = true
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sensorManager?.unregisterListener(listener) }
    }

    val isLevel by remember { derivedStateOf { tiltAvailable && abs(rollDegrees) < 1.2f } }
    val lineColor by animateColorAsState(
        targetValue = if (isLevel) SignalGreen else OpticalWhite.copy(alpha = 0.72f),
        label = "level_line_color"
    )

    if (!tiltAvailable) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val stroke = 2.dp.toPx()
        val half = (if (isLevel) 64.dp else 46.dp).toPx()
        val refGap = 84.dp.toPx()
        val refLen = 14.dp.toPx()

        val refColor = lineColor.copy(alpha = 0.55f)
        drawLine(refColor, Offset(cx - refGap - refLen, cy), Offset(cx - refGap, cy), stroke)
        drawLine(refColor, Offset(cx + refGap, cy), Offset(cx + refGap + refLen, cy), stroke)

        rotate(degrees = rollDegrees, pivot = Offset(cx, cy)) {
            drawLine(
                color = Color.Black.copy(alpha = 0.35f),
                start = Offset(cx - half, cy),
                end = Offset(cx + half, cy),
                strokeWidth = stroke * 2f
            )
            drawLine(
                color = lineColor,
                start = Offset(cx - half, cy),
                end = Offset(cx + half, cy),
                strokeWidth = stroke
            )
        }
    }
}

@Composable
private fun HudDivider() {
    Box(
        modifier = Modifier
            .size(width = 1.dp, height = 11.dp)
            .background(HairlineTitanium)
    )
}

@Composable
fun CameraTopHudBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onCycleGrid: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(NimzzBrushes.topScrim)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (state.isRecordingVideo) {
                val pulse = rememberInfiniteTransition(label = "rec_pulse")
                val dotAlpha by pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.2f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 700),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "rec_dot_alpha"
                )
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(LeicaCrimson.copy(alpha = 0.2f))
                        .border(1.dp, LeicaCrimson.copy(alpha = 0.65f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("recording_timer_badge"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(dotAlpha)
                            .clip(CircleShape)
                            .background(LeicaCrimson)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatDurationTimer(state.recordingDurationMs),
                        style = NimzzReadout,
                        color = OpticalWhite
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(LeicaCrimson)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Nimzz",
                        style = MaterialTheme.typography.titleMedium,
                        color = OpticalWhite
                    )
                }
            }
        }

        val telemetry = buildList<Pair<String, Color>> {
            if (state.captureMode == CaptureMode.PHOTO) {
                add((state.selectedResolution?.shortLabel ?: "Auto") to SilverEngraving)
                state.activePhoneMode?.let { mode ->
                    add(
                        when (mode) {
                            PhoneMode.AUTO -> "Auto"
                            PhoneMode.HDR -> "HDR"
                            PhoneMode.NIGHT -> "Night"
                            PhoneMode.BOKEH -> "Bokeh"
                            PhoneMode.FACE_RETOUCH -> "Face"
                        } to TelemetryAmber
                    )
                }
            } else {
                add((state.selectedVideoQuality?.label ?: state.capabilities.videoQualityLabel) to SilverEngraving)
                add((state.selectedFps?.shortLabel ?: "30fps") to SilverEngraving)
                if (state.capabilities.supportsVideoStabilization && state.videoStabilizationEnabled) {
                    add("EIS" to TelemetryAmber)
                }
            }
            if (state.manualFocusEnabled) {
                add("MF" to TelemetryAmber)
            }
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(ScrimDark)
                .border(0.75.dp, HairlineTitanium, CircleShape)
                .clickable(enabled = !state.isRecordingVideo, onClick = onOpenSettings)
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .semantics(mergeDescendants = true) {}
                .testTag("telemetry_pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            telemetry.forEachIndexed { index, (label, color) ->
                if (index > 0) HudDivider()
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = color
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            if (state.capabilities.hasFlashUnit) {
                IconButton(
                    onClick = onCycleFlash,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("flash_button")
                ) {
                    val flashIcon = when (state.flashMode) {
                        FlashMode.OFF -> FaIcon.Ban
                        FlashMode.AUTO -> FaIcon.WandMagic
                        FlashMode.ON -> FaIcon.Bolt
                        FlashMode.TORCH -> FaIcon.Lightbulb
                    }
                    Icon(
                        painter = painterResource(flashIcon),
                        contentDescription = stringResource(R.string.action_toggle_flash),
                        tint = if (state.flashMode == FlashMode.OFF) SilverEngraving else TelemetryAmber,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (!state.isRecordingVideo) {
                IconButton(
                    onClick = onCycleGrid,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("grid_button")
                ) {
                    Icon(
                        painter = painterResource(
                            if (state.gridGuide == GridGuide.OFF) FaIcon.BorderNone else FaIcon.BorderAll
                        ),
                        contentDescription = stringResource(R.string.action_toggle_grid),
                        tint = if (state.gridGuide == GridGuide.OFF) SilverEngraving else OpticalWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    enabled = !state.isRecordingVideo,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("settings_button")
                ) {
                    Icon(
                        painter = painterResource(FaIcon.Sliders),
                        contentDescription = stringResource(R.string.action_camera_settings),
                        tint = if (state.isRecordingVideo) HairlineTitanium else OpticalWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
