package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FilmPerforation
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.SilverEngraving

object NimzzBrushes {
    val topScrim: Brush = Brush.verticalGradient(
        listOf(Color(0xD9000000), Color(0x80000000), Color.Transparent)
    )
    val bottomScrim: Brush = Brush.verticalGradient(
        listOf(Color.Transparent, Color(0x99000000), Color(0xF2000000))
    )
}

@Composable
fun rememberSoftTick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) {
        { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

@Composable
fun rememberFirmClick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) {
        { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NimzzSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    activeColor: Color = OpticalWhite,
    fromZero: Boolean = false,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        interactionSource = interactionSource,
        modifier = modifier,
        thumb = {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(OpticalWhite)
                    .border(3.dp, ObsidianBlack, CircleShape)
            )
        },
        track = { sliderState ->
            val rangeStart = sliderState.valueRange.start
            val span = (sliderState.valueRange.endInclusive - rangeStart).coerceAtLeast(0.0001f)
            val valueFraction = ((sliderState.value - rangeStart) / span).coerceIn(0f, 1f)
            val originFraction = if (fromZero) {
                ((0f - rangeStart) / span).coerceIn(0f, 1f)
            } else {
                0f
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            ) {
                val trackHeight = size.height
                val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = HairlineTitanium,
                    size = size,
                    cornerRadius = radius
                )
                val startX = minOf(originFraction, valueFraction) * size.width
                val endX = maxOf(originFraction, valueFraction) * size.width
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(startX, 0f),
                    size = Size((endX - startX).coerceAtLeast(0f), trackHeight),
                    cornerRadius = radius
                )
                if (fromZero) {
                    val originX = originFraction * size.width
                    drawLine(
                        color = SilverEngraving,
                        start = Offset(originX, -5.dp.toPx()),
                        end = Offset(originX, trackHeight + 5.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
        }
    )
}

fun Modifier.filmPerforations(
    color: Color = FilmPerforation,
    holeWidthDp: Float = 7f,
    holeHeightDp: Float = 5f,
    pitchDp: Float = 20f,
    insetDp: Float = 4f
): Modifier = drawBehind {
    val pitch = pitchDp.dp.toPx()
    val holeW = holeWidthDp.dp.toPx()
    val holeH = holeHeightDp.dp.toPx()
    val inset = insetDp.dp.toPx()
    val count = (size.width / pitch).toInt().coerceAtLeast(1)
    val startX = (size.width - count * pitch) / 2f + (pitch - holeW) / 2f
    val radius = CornerRadius(holeH * 0.32f, holeH * 0.32f)
    for (i in 0 until count) {
        val x = startX + i * pitch
        drawRoundRect(
            color = color,
            topLeft = Offset(x, inset),
            size = Size(holeW, holeH),
            cornerRadius = radius
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(x, size.height - inset - holeH),
            size = Size(holeW, holeH),
            cornerRadius = radius
        )
    }
}
