package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SavedLook
import com.example.filter.CurveLut
import com.example.model.BlendKind
import com.example.model.CropAspect
import com.example.model.CurveChannel
import com.example.model.EditRecipe
import com.example.model.FrameStyle
import com.example.model.HslBand
import com.example.model.LeakStyle
import com.example.model.LocalKind
import com.example.model.LocalLayer
import com.example.model.MarkPosition
import com.example.model.Pt
import com.example.model.ToneWheel
import com.example.ui.components.NimzzSlider
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.FaIcon
import com.example.ui.theme.HairlineTitanium
import com.example.ui.theme.MutedTitanium
import com.example.ui.theme.NimzzReadout
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.SilverEngraving
import com.example.ui.theme.TelemetryAmber
import com.example.viewmodel.PhotoEditorUiState
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal typealias RecipeEdit = ((EditRecipe) -> EditRecipe) -> Unit

@Composable
internal fun AdvancedEditorPanel(
    tab: EditorTab,
    state: PhotoEditorUiState,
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
            .heightIn(max = 236.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val recipe = state.recipe
        when (tab) {
            EditorTab.COLOR -> ColorPanel(recipe, onRecipe)
            EditorTab.CURVES -> CurvesPanel(recipe, onRecipe)
            EditorTab.EFFECTS -> EffectsPanel(recipe, onRecipe, onPickSecond, onClearSecond)
            EditorTab.LOCAL -> LocalPanel(recipe, localIndex, onLocalIndex, onRecipe)
            EditorTab.CROP -> CropPanel(recipe, onRecipe)
            EditorTab.FRAME -> FramePanel(recipe, onRecipe)
            EditorTab.LOOKS -> LooksPanel(state.looks, onSaveLook, onApplyLook, onDeleteLook)
            else -> Unit
        }
    }
}

@Composable
private fun PanelSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    bipolar: Boolean = false,
    scale: Float = 100f
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = SilverEngraving)
            val shown = (value * scale).roundToInt()
            Text(
                text = if (bipolar && shown > 0) "+$shown" else "$shown",
                style = NimzzReadout,
                color = if (abs(value) > 0.005f) TelemetryAmber else MutedTitanium
            )
        }
        NimzzSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            activeColor = TelemetryAmber,
            fromZero = bipolar,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        )
    }
}

@Composable
private fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(labels, key = { i, _ -> i }) { i, label ->
            CategoryChip(label = label, selected = i == selected, onClick = { onSelect(i) })
        }
    }
}

@Composable
private fun ActionPill(label: String, icon: Int?, onClick: () -> Unit, active: Boolean = false) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) TelemetryAmber.copy(alpha = 0.16f) else AnodizedSurface)
            .border(0.85.dp, if (active) TelemetryAmber.copy(alpha = 0.75f) else Color.Transparent, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (active) TelemetryAmber else SilverEngraving,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) OpticalWhite else SilverEngraving
        )
    }
}

@Composable
private fun PanelTextField(value: String, hint: String, maxLen: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= maxLen) onChange(it) },
        placeholder = { Text(text = hint, style = MaterialTheme.typography.bodySmall, color = MutedTitanium) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = OpticalWhite,
            unfocusedBorderColor = HairlineTitanium,
            focusedTextColor = OpticalWhite,
            unfocusedTextColor = OpticalWhite,
            cursorColor = TelemetryAmber
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ColorPanel(recipe: EditRecipe, onRecipe: RecipeEdit) {
    var sub by remember { mutableIntStateOf(0) }
    var band by remember { mutableIntStateOf(0) }
    var mixOut by remember { mutableIntStateOf(0) }
    val subs = listOf(
        stringResource(R.string.color_sub_hsl),
        stringResource(R.string.color_sub_balance),
        stringResource(R.string.color_sub_mixer)
    )
    ChipRow(subs, sub) { sub = it }
    val bandNames = listOf(
        stringResource(R.string.hsl_red), stringResource(R.string.hsl_orange),
        stringResource(R.string.hsl_yellow), stringResource(R.string.hsl_green),
        stringResource(R.string.hsl_aqua), stringResource(R.string.hsl_blue),
        stringResource(R.string.hsl_purple), stringResource(R.string.hsl_magenta)
    )
    when (sub) {
        0 -> {
            ChipRow(bandNames, band) { band = it }
            val b = recipe.hsl[band]
            fun set(t: (HslBand) -> HslBand) = onRecipe { r ->
                r.copy(hsl = r.hsl.mapIndexed { i, x -> if (i == band) t(x) else x })
            }
            PanelSlider(stringResource(R.string.hsl_hue), b.hue, -1f..1f, { v -> set { it.copy(hue = v) } }, true)
            PanelSlider(stringResource(R.string.hsl_sat), b.sat, -1f..1f, { v -> set { it.copy(sat = v) } }, true)
            PanelSlider(stringResource(R.string.hsl_lum), b.lum, -1f..1f, { v -> set { it.copy(lum = v) } }, true)
        }

        1 -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ColorWheel(stringResource(R.string.wheel_shadows), recipe.shadows) { w ->
                    onRecipe { it.copy(shadows = w) }
                }
                ColorWheel(stringResource(R.string.wheel_mids), recipe.mids) { w ->
                    onRecipe { it.copy(mids = w) }
                }
                ColorWheel(stringResource(R.string.wheel_highlights), recipe.highlights) { w ->
                    onRecipe { it.copy(highlights = w) }
                }
            }
        }

        else -> {
            val outs = listOf(
                stringResource(R.string.mixer_out_red),
                stringResource(R.string.mixer_out_green),
                stringResource(R.string.mixer_out_blue)
            )
            ChipRow(outs, mixOut) { mixOut = it }
            val ins = listOf(
                stringResource(R.string.hsl_red),
                stringResource(R.string.hsl_green),
                stringResource(R.string.hsl_blue)
            )
            for (k in 0..2) {
                PanelSlider(
                    label = ins[k],
                    value = recipe.mixer.values[mixOut * 3 + k],
                    range = -0.5f..1.5f,
                    onChange = { v -> onRecipe { r -> r.copy(mixer = r.mixer.with(mixOut * 3 + k, v)) } }
                )
            }
        }
    }
}

@Composable
private fun ColorWheel(label: String, wheel: ToneWheel, onChange: (ToneWheel) -> Unit) {
    val current by rememberUpdatedState(wheel)
    val emit by rememberUpdatedState(onChange)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .size(92.dp)
                .pointerInput(Unit) {
                    fun update(o: Offset) {
                        val half = size.width / 2f
                        val dx = o.x - half
                        val dy = o.y - half
                        val amount = (hypot(dx, dy) / half).coerceIn(0f, 1f)
                        val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360.0) % 360.0).toFloat()
                        emit(ToneWheel(hue, amount))
                    }
                    detectDragGestures(
                        onDragStart = { update(it) },
                        onDrag = { change, _ ->
                            change.consume()
                            update(change.position)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { emit(ToneWheel()) })
                }
        ) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val colors = List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) }
            drawCircle(brush = Brush.sweepGradient(colors, c), radius = r, center = c)
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF808080), Color.Transparent), c, r),
                radius = r,
                center = c
            )
            drawCircle(color = Color.White.copy(alpha = 0.25f), radius = r, center = c, style = Stroke(1.dp.toPx()))
            val rad = Math.toRadians(current.hue.toDouble())
            val hp = Offset(c.x + (cos(rad) * current.amount * r).toFloat(), c.y + (sin(rad) * current.amount * r).toFloat())
            drawCircle(Color.Black, radius = 7.dp.toPx(), center = hp)
            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = hp)
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = SilverEngraving)
    }
}

@Composable
private fun CurvesPanel(recipe: EditRecipe, onRecipe: RecipeEdit) {
    var channelIdx by remember { mutableIntStateOf(0) }
    val channels = CurveChannel.entries
    val names = listOf(
        stringResource(R.string.curve_master), stringResource(R.string.curve_red),
        stringResource(R.string.curve_green), stringResource(R.string.curve_blue)
    )
    val channel = channels[channelIdx]
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) { ChipRow(names, channelIdx) { channelIdx = it } }
        ActionPill(
            label = stringResource(R.string.curve_reset),
            icon = FaIcon.RotateLeft,
            onClick = { onRecipe { r -> r.copy(curves = r.curves.with(channel, com.example.model.CurveSet.DEFAULT_LINE)) } }
        )
    }
    val points = recipe.curves.of(channel)
    val pointsNow by rememberUpdatedState(points)
    val emit by rememberUpdatedState<(List<Pt>) -> Unit> { list ->
        onRecipe { r -> r.copy(curves = r.curves.with(channel, list)) }
    }
    val lineColor = when (channel) {
        CurveChannel.MASTER -> OpticalWhite
        CurveChannel.RED -> Color(0xFFFF6B5E)
        CurveChannel.GREEN -> Color(0xFF6BE08F)
        CurveChannel.BLUE -> Color(0xFF6FB6FF)
    }
    var dragIndex by remember { mutableIntStateOf(-1) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AnodizedSurface)
            .pointerInput(channel) {
                fun toPt(o: Offset) = Pt(
                    (o.x / size.width).coerceIn(0f, 1f),
                    (1f - o.y / size.height).coerceIn(0f, 1f)
                )
                detectDragGestures(
                    onDragStart = { o ->
                        val list = pointsNow
                        val p = toPt(o)
                        var best = -1
                        var bestD = 0.09f
                        list.forEachIndexed { i, q ->
                            val d = hypot(q.x - p.x, q.y - p.y)
                            if (d < bestD) {
                                bestD = d
                                best = i
                            }
                        }
                        if (best < 0) {
                            val inserted = (list + Pt(p.x.coerceIn(0.03f, 0.97f), p.y)).sortedBy { it.x }
                            emit(inserted)
                            best = inserted.indexOfFirst { it.x == p.x.coerceIn(0.03f, 0.97f) }
                        }
                        dragIndex = best
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val list = pointsNow
                        val i = dragIndex
                        if (i in list.indices) {
                            val p = toPt(change.position)
                            val isEnd = i == 0 || i == list.lastIndex
                            val lo = if (isEnd) list[i].x else (list[i - 1].x + 0.02f)
                            val hi = if (isEnd) list[i].x else (list[i + 1].x - 0.02f)
                            val nx = if (isEnd) list[i].x else p.x.coerceIn(lo, hi.coerceAtLeast(lo))
                            emit(list.mapIndexed { idx, q -> if (idx == i) Pt(nx, p.y) else q })
                        }
                    },
                    onDragEnd = { dragIndex = -1 },
                    onDragCancel = { dragIndex = -1 }
                )
            }
            .pointerInput(channel) {
                detectTapGestures(onDoubleTap = { o ->
                    val list = pointsNow
                    val px = o.x / size.width
                    val py = 1f - o.y / size.height
                    val idx = list.indices.firstOrNull { i ->
                        i != 0 && i != list.lastIndex && hypot(list[i].x - px, list[i].y - py) < 0.09f
                    }
                    if (idx != null) emit(list.filterIndexed { i, _ -> i != idx })
                })
            }
            .testTag("editor_curves_canvas")
    ) {
        val grid = Color.White.copy(alpha = 0.07f)
        for (i in 1..3) {
            drawLine(grid, Offset(size.width * i / 4f, 0f), Offset(size.width * i / 4f, size.height), 1f)
            drawLine(grid, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f), 1f)
        }
        drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, size.height), Offset(size.width, 0f), 1f)
        val lut = CurveLut.build(points)
        val path = Path()
        for (k in 0..255) {
            val x = k / 255f * size.width
            val y = (1f - lut[k]) * size.height
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, lineColor, style = Stroke(2.dp.toPx()))
        points.forEach { p ->
            val c = Offset(p.x * size.width, (1f - p.y) * size.height)
            drawCircle(Color.Black, radius = 7.dp.toPx(), center = c)
            drawCircle(lineColor, radius = 5.dp.toPx(), center = c)
        }
        drawRect(Color.Transparent, size = Size(size.width, size.height))
    }
}

@Composable
private fun EffectsPanel(
    recipe: EditRecipe,
    onRecipe: RecipeEdit,
    onPickSecond: () -> Unit,
    onClearSecond: () -> Unit
) {
    PanelSlider(stringResource(R.string.fx_halation), recipe.halation, 0f..1f, { v -> onRecipe { it.copy(halation = v) } })
    PanelSlider(stringResource(R.string.fx_bloom), recipe.bloom, 0f..1f, { v -> onRecipe { it.copy(bloom = v) } })
    PanelSlider(stringResource(R.string.fx_soft), recipe.soft, 0f..1f, { v -> onRecipe { it.copy(soft = v) } })

    Text(text = stringResource(R.string.fx_leak), style = MaterialTheme.typography.labelMedium, color = SilverEngraving)
    val leaks = LeakStyle.entries
    val leakNames = listOf(
        stringResource(R.string.leak_none), stringResource(R.string.leak_amber),
        stringResource(R.string.leak_red), stringResource(R.string.leak_magenta),
        stringResource(R.string.leak_warm), stringResource(R.string.leak_teal)
    )
    ChipRow(leakNames, leaks.indexOf(recipe.leak)) { i -> onRecipe { it.copy(leak = leaks[i]) } }
    if (recipe.leak != LeakStyle.NONE) {
        PanelSlider(stringResource(R.string.fx_leak_strength), recipe.leakStrength, 0f..1f, { v -> onRecipe { it.copy(leakStrength = v) } })
        PanelSlider(stringResource(R.string.fx_leak_position), recipe.leakSeed, 0f..1f, { v -> onRecipe { it.copy(leakSeed = v) } })
    }

    Text(text = stringResource(R.string.fx_double), style = MaterialTheme.typography.labelMedium, color = SilverEngraving)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionPill(stringResource(R.string.fx_double_pick), FaIcon.Clone, onPickSecond, active = recipe.doubleExposure.uri != null)
        if (recipe.doubleExposure.uri != null) {
            ActionPill(stringResource(R.string.fx_double_clear), FaIcon.Xmark, onClearSecond)
        }
    }
    if (recipe.doubleExposure.uri != null) {
        val blends = BlendKind.entries
        val names = listOf(
            stringResource(R.string.blend_screen), stringResource(R.string.blend_lighten),
            stringResource(R.string.blend_multiply), stringResource(R.string.blend_average)
        )
        ChipRow(names, blends.indexOf(recipe.doubleExposure.blend)) { i ->
            onRecipe { it.copy(doubleExposure = it.doubleExposure.copy(blend = blends[i])) }
        }
        PanelSlider(
            stringResource(R.string.fx_double_opacity), recipe.doubleExposure.opacity, 0f..1f,
            { v -> onRecipe { it.copy(doubleExposure = it.doubleExposure.copy(opacity = v)) } }
        )
    }
}

@Composable
private fun LocalPanel(recipe: EditRecipe, index: Int, onIndex: (Int) -> Unit, onRecipe: RecipeEdit) {
    val locals = recipe.locals
    val safeIndex = index.coerceIn(0, (locals.size - 1).coerceAtLeast(0))
    fun add(kind: LocalKind) {
        if (locals.size >= 3) return
        val base = when (kind) {
            LocalKind.LUMA -> LocalLayer(kind = kind, lumaLow = 0f, lumaHigh = 0.35f, exposure = 0.4f)
            LocalKind.RADIAL -> LocalLayer(kind = kind, exposure = 0.4f)
            else -> LocalLayer(kind = kind, exposure = -0.4f)
        }
        onRecipe { it.copy(locals = it.locals + base) }
        onIndex(locals.size)
    }
    if (locals.size < 3) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill(stringResource(R.string.local_linear), FaIcon.UpDown, { add(LocalKind.LINEAR) })
            ActionPill(stringResource(R.string.local_radial), FaIcon.Bullseye, { add(LocalKind.RADIAL) })
            ActionPill(stringResource(R.string.local_brush), FaIcon.Paintbrush, { add(LocalKind.BRUSH) })
            ActionPill(stringResource(R.string.local_luma), FaIcon.CircleHalfStroke, { add(LocalKind.LUMA) })
        }
    }
    if (locals.isEmpty()) {
        Text(
            text = stringResource(R.string.local_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MutedTitanium
        )
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            ChipRow(locals.mapIndexed { i, l -> "${i + 1} ${kindLabel(l.kind)}" }, safeIndex, onIndex)
        }
        ActionPill(stringResource(R.string.local_remove), FaIcon.TrashCan, {
            onRecipe { r -> r.copy(locals = r.locals.filterIndexed { i, _ -> i != safeIndex }) }
            onIndex(0)
        })
    }
    val layer = locals[safeIndex]
    fun set(t: (LocalLayer) -> LocalLayer) = onRecipe { r ->
        r.copy(locals = r.locals.mapIndexed { i, x -> if (i == safeIndex) t(x) else x })
    }
    val hint = when (layer.kind) {
        LocalKind.BRUSH -> R.string.local_hint_paint
        LocalKind.LUMA -> R.string.local_hint_luma
        else -> R.string.local_hint_drag
    }
    Text(text = stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MutedTitanium)
    when (layer.kind) {
        LocalKind.LINEAR -> {
            PanelSlider(stringResource(R.string.local_angle), layer.angle / 360f, 0f..1f, { v -> set { it.copy(angle = v * 360f) } }, scale = 360f)
            PanelSlider(stringResource(R.string.local_feather), layer.feather, 0f..1f, { v -> set { it.copy(feather = v) } })
        }

        LocalKind.RADIAL -> {
            PanelSlider(stringResource(R.string.local_radius), layer.radius, 0.05f..0.8f, { v -> set { it.copy(radius = v) } })
            PanelSlider(stringResource(R.string.local_feather), layer.feather, 0f..1f, { v -> set { it.copy(feather = v) } })
        }

        LocalKind.BRUSH -> {
            PanelSlider(stringResource(R.string.local_brush_size), layer.brushSize, 0.02f..0.3f, { v -> set { it.copy(brushSize = v) } })
            PanelSlider(stringResource(R.string.local_feather), layer.feather, 0f..1f, { v -> set { it.copy(feather = v) } })
            ActionPill(stringResource(R.string.local_brush_clear), FaIcon.Eraser, { set { it.copy(strokes = emptyList()) } })
        }

        LocalKind.LUMA -> {
            PanelSlider(stringResource(R.string.local_luma_low), layer.lumaLow, 0f..1f, { v -> set { it.copy(lumaLow = v.coerceAtMost(it.lumaHigh)) } })
            PanelSlider(stringResource(R.string.local_luma_high), layer.lumaHigh, 0f..1f, { v -> set { it.copy(lumaHigh = v.coerceAtLeast(it.lumaLow)) } })
            PanelSlider(stringResource(R.string.local_feather), layer.feather, 0f..1f, { v -> set { it.copy(feather = v) } })
        }
    }
    ActionPill(stringResource(R.string.local_invert), FaIcon.ArrowsLeftRight, { set { it.copy(invert = !it.invert) } }, active = layer.invert)
    PanelSlider(stringResource(R.string.local_exposure), layer.exposure / 2f, -1f..1f, { v -> set { it.copy(exposure = v * 2f) } }, true)
    PanelSlider(stringResource(R.string.local_contrast), layer.contrast, -1f..1f, { v -> set { it.copy(contrast = v) } }, true)
    PanelSlider(stringResource(R.string.local_saturation), layer.saturation, -1f..1f, { v -> set { it.copy(saturation = v) } }, true)
    PanelSlider(stringResource(R.string.local_warmth), layer.warmth, -1f..1f, { v -> set { it.copy(warmth = v) } }, true)
}

@Composable
private fun kindLabel(kind: LocalKind): String = stringResource(
    when (kind) {
        LocalKind.LINEAR -> R.string.local_linear
        LocalKind.RADIAL -> R.string.local_radial
        LocalKind.BRUSH -> R.string.local_brush
        LocalKind.LUMA -> R.string.local_luma
    }
)

@Composable
private fun CropPanel(recipe: EditRecipe, onRecipe: RecipeEdit) {
    val g = recipe.geometry
    val aspects = CropAspect.entries
    val names = listOf(
        stringResource(R.string.aspect_original), stringResource(R.string.aspect_square),
        stringResource(R.string.aspect_4_5), stringResource(R.string.aspect_3_2),
        stringResource(R.string.aspect_4_3), stringResource(R.string.aspect_16_9),
        stringResource(R.string.aspect_185), stringResource(R.string.aspect_239),
        stringResource(R.string.aspect_super8), stringResource(R.string.aspect_xpan)
    )
    ChipRow(names, aspects.indexOf(g.aspect)) { i -> onRecipe { it.copy(geometry = it.geometry.copy(aspect = aspects[i])) } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionPill(stringResource(R.string.crop_rotate), FaIcon.RotateRight, {
            onRecipe { it.copy(geometry = it.geometry.copy(rotate90 = (it.geometry.rotate90 + 1) % 4)) }
        })
        ActionPill(stringResource(R.string.crop_flip_h), FaIcon.ArrowsLeftRight, {
            onRecipe { it.copy(geometry = it.geometry.copy(flipH = !it.geometry.flipH)) }
        }, active = g.flipH)
        ActionPill(stringResource(R.string.crop_flip_v), FaIcon.UpDown, {
            onRecipe { it.copy(geometry = it.geometry.copy(flipV = !it.geometry.flipV)) }
        }, active = g.flipV)
    }
    PanelSlider(stringResource(R.string.crop_straighten), g.straighten / 15f, -1f..1f, { v -> onRecipe { it.copy(geometry = it.geometry.copy(straighten = v * 15f)) } }, true, 15f)
    PanelSlider(stringResource(R.string.crop_persp_v), g.perspectiveV, -1f..1f, { v -> onRecipe { it.copy(geometry = it.geometry.copy(perspectiveV = v)) } }, true)
    PanelSlider(stringResource(R.string.crop_persp_h), g.perspectiveH, -1f..1f, { v -> onRecipe { it.copy(geometry = it.geometry.copy(perspectiveH = v)) } }, true)
    PanelSlider(stringResource(R.string.crop_zoom), g.zoom, 1f..2.5f, { v -> onRecipe { it.copy(geometry = it.geometry.copy(zoom = v)) } }, scale = 100f)
}

@Composable
private fun FramePanel(recipe: EditRecipe, onRecipe: RecipeEdit) {
    val o = recipe.overlay
    val frames = FrameStyle.entries
    val names = listOf(
        stringResource(R.string.frame_none), stringResource(R.string.frame_white),
        stringResource(R.string.frame_35), stringResource(R.string.frame_120),
        stringResource(R.string.frame_date)
    )
    ChipRow(names, frames.indexOf(o.frame)) { i -> onRecipe { it.copy(overlay = it.overlay.copy(frame = frames[i])) } }
    if (o.frame == FrameStyle.DATE_BACK) {
        PanelTextField(o.dateText, stringResource(R.string.frame_date_hint), 12) { v ->
            onRecipe { it.copy(overlay = it.overlay.copy(dateText = v)) }
        }
    }
    PanelTextField(o.watermarkText, stringResource(R.string.wm_hint), 32) { v ->
        onRecipe { it.copy(overlay = it.overlay.copy(watermarkText = v)) }
    }
    if (o.watermarkText.isNotBlank()) {
        val positions = MarkPosition.entries
        val posNames = listOf(
            stringResource(R.string.pos_bottom_center), stringResource(R.string.pos_bottom_right),
            stringResource(R.string.pos_bottom_left), stringResource(R.string.pos_top_right),
            stringResource(R.string.pos_top_left)
        )
        ChipRow(posNames, positions.indexOf(o.watermarkPos)) { i ->
            onRecipe { it.copy(overlay = it.overlay.copy(watermarkPos = positions[i])) }
        }
        PanelSlider(stringResource(R.string.wm_opacity), o.watermarkOpacity, 0.1f..1f, { v -> onRecipe { it.copy(overlay = it.overlay.copy(watermarkOpacity = v)) } })
        PanelSlider(stringResource(R.string.wm_size), o.watermarkSize, 0.015f..0.08f, { v -> onRecipe { it.copy(overlay = it.overlay.copy(watermarkSize = v)) } }, scale = 1000f)
    }
}

@Composable
private fun LooksPanel(
    looks: List<SavedLook>,
    onSave: (String) -> Unit,
    onApply: (SavedLook) -> Unit,
    onDelete: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            PanelTextField(name, stringResource(R.string.looks_name_hint), 24) { name = it }
        }
        ActionPill(stringResource(R.string.looks_save), FaIcon.FloppyDisk, {
            if (name.isNotBlank()) {
                onSave(name.trim())
                name = ""
            }
        }, active = name.isNotBlank())
    }
    if (looks.isEmpty()) {
        Text(
            text = stringResource(R.string.looks_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MutedTitanium
        )
    } else {
        looks.forEach { look ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionPill(look.name, FaIcon.Check, { onApply(look) })
                ActionPill(stringResource(R.string.looks_delete), FaIcon.TrashCan, { onDelete(look.id) })
            }
        }
    }
}
