package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class Pt(val x: Float, val y: Float)

enum class CurveChannel { MASTER, RED, GREEN, BLUE }

data class CurveSet(
    val master: List<Pt> = DEFAULT_LINE,
    val red: List<Pt> = DEFAULT_LINE,
    val green: List<Pt> = DEFAULT_LINE,
    val blue: List<Pt> = DEFAULT_LINE
) {
    fun of(channel: CurveChannel): List<Pt> = when (channel) {
        CurveChannel.MASTER -> master
        CurveChannel.RED -> red
        CurveChannel.GREEN -> green
        CurveChannel.BLUE -> blue
    }

    fun with(channel: CurveChannel, points: List<Pt>): CurveSet = when (channel) {
        CurveChannel.MASTER -> copy(master = points)
        CurveChannel.RED -> copy(red = points)
        CurveChannel.GREEN -> copy(green = points)
        CurveChannel.BLUE -> copy(blue = points)
    }

    fun isIdentity(): Boolean = isLine(master) && isLine(red) && isLine(green) && isLine(blue)

    companion object {
        val DEFAULT_LINE = listOf(Pt(0f, 0f), Pt(1f, 1f))
        fun isLine(points: List<Pt>): Boolean =
            points.all { abs(it.x - it.y) < 0.001f }
    }
}

data class HslBand(val hue: Float = 0f, val sat: Float = 0f, val lum: Float = 0f) {
    fun isNeutral() = hue == 0f && sat == 0f && lum == 0f
}

data class ToneWheel(val hue: Float = 0f, val amount: Float = 0f) {
    fun isNeutral() = amount < 0.005f

    fun rgbOffset(): FloatArray {
        val rad = Math.toRadians(hue.toDouble())
        val r = cos(rad).toFloat()
        val g = cos(rad - 2.0943951).toFloat()
        val b = cos(rad + 2.0943951).toFloat()
        val mean = (r + g + b) / 3f
        val k = amount * 0.35f
        return floatArrayOf((r - mean) * k, (g - mean) * k, (b - mean) * k)
    }
}

data class ChannelMixer(val values: List<Float> = IDENTITY) {
    fun isIdentity(): Boolean = values.indices.all { abs(values[it] - IDENTITY[it]) < 0.002f }

    fun with(index: Int, value: Float): ChannelMixer =
        copy(values = values.toMutableList().also { it[index] = value })

    companion object {
        val IDENTITY = listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    }
}

enum class LeakStyle(val id: Int) { NONE(0), AMBER_EDGE(1), RED_SIDE(2), MAGENTA_TOP(3), WARM_CORNER(4), TEAL_BLEED(5) }

enum class LocalKind { LINEAR, RADIAL, BRUSH, LUMA }

data class LocalLayer(
    val kind: LocalKind = LocalKind.LINEAR,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val angle: Float = 90f,
    val radius: Float = 0.35f,
    val feather: Float = 0.5f,
    val invert: Boolean = false,
    val lumaLow: Float = 0f,
    val lumaHigh: Float = 0.5f,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val strokes: List<List<Pt>> = emptyList(),
    val brushSize: Float = 0.08f
) {
    fun isNeutral() = exposure == 0f && contrast == 0f && saturation == 0f && warmth == 0f
}

enum class CropAspect(val ratio: Float, val keepOrientation: Boolean) {
    ORIGINAL(0f, true),
    SQUARE(1f, false),
    R4_5(1.25f, true),
    R3_2(1.5f, true),
    R4_3(1.3333f, true),
    R16_9(1.7778f, true),
    R185(1.85f, true),
    R239(2.39f, true),
    SUPER8(1.33f, true),
    XPAN(2.7f, true)
}

data class Geometry(
    val rotate90: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val straighten: Float = 0f,
    val perspectiveV: Float = 0f,
    val perspectiveH: Float = 0f,
    val aspect: CropAspect = CropAspect.ORIGINAL,
    val zoom: Float = 1f
) {
    fun isNeutral() = rotate90 % 4 == 0 && !flipH && !flipV && straighten == 0f &&
        perspectiveV == 0f && perspectiveH == 0f && aspect == CropAspect.ORIGINAL && zoom <= 1.001f
}

enum class FrameStyle { NONE, WHITE_BORDER, FILM_35, FILM_120, DATE_BACK }

enum class MarkPosition { BOTTOM_CENTER, BOTTOM_RIGHT, BOTTOM_LEFT, TOP_RIGHT, TOP_LEFT }

enum class BlendKind { SCREEN, LIGHTEN, MULTIPLY, AVERAGE }

data class Overlay(
    val frame: FrameStyle = FrameStyle.NONE,
    val dateText: String = "",
    val watermarkText: String = "",
    val watermarkPos: MarkPosition = MarkPosition.BOTTOM_CENTER,
    val watermarkOpacity: Float = 0.8f,
    val watermarkSize: Float = 0.03f
) {
    fun isNeutral() = frame == FrameStyle.NONE && watermarkText.isBlank()
}

data class DoubleExposure(
    val uri: String? = null,
    val blend: BlendKind = BlendKind.SCREEN,
    val opacity: Float = 0.5f
) {
    fun isActive() = uri != null && opacity > 0.01f
}

data class EditRecipe(
    val curves: CurveSet = CurveSet(),
    val hsl: List<HslBand> = List(8) { HslBand() },
    val shadows: ToneWheel = ToneWheel(),
    val mids: ToneWheel = ToneWheel(),
    val highlights: ToneWheel = ToneWheel(),
    val mixer: ChannelMixer = ChannelMixer(),
    val halation: Float = 0f,
    val bloom: Float = 0f,
    val soft: Float = 0f,
    val leak: LeakStyle = LeakStyle.NONE,
    val leakStrength: Float = 0.6f,
    val leakSeed: Float = 0.3f,
    val locals: List<LocalLayer> = emptyList(),
    val geometry: Geometry = Geometry(),
    val overlay: Overlay = Overlay(),
    val doubleExposure: DoubleExposure = DoubleExposure()
) {
    fun needsAdvancedGl(): Boolean =
        !curves.isIdentity() || hsl.any { !it.isNeutral() } ||
            !shadows.isNeutral() || !mids.isNeutral() || !highlights.isNeutral() ||
            !mixer.isIdentity() || halation > 0f || bloom > 0f || soft > 0f ||
            leak != LeakStyle.NONE || locals.any { !it.isNeutral() } || doubleExposure.isActive()

    fun isNeutral(): Boolean = !needsAdvancedGl() && geometry.isNeutral() && overlay.isNeutral()

    fun toJson(): JSONObject = JSONObject().apply {
        put("curves", JSONObject().apply {
            put("master", pts(curves.master)); put("red", pts(curves.red))
            put("green", pts(curves.green)); put("blue", pts(curves.blue))
        })
        put("hsl", JSONArray().also { a -> hsl.forEach { a.put(JSONArray(listOf(it.hue, it.sat, it.lum))) } })
        put("shadows", wheel(shadows)); put("mids", wheel(mids)); put("highlights", wheel(highlights))
        put("mixer", JSONArray(mixer.values))
        put("halation", halation.toDouble()); put("bloom", bloom.toDouble()); put("soft", soft.toDouble())
        put("leak", leak.name); put("leakStrength", leakStrength.toDouble()); put("leakSeed", leakSeed.toDouble())
        put("locals", JSONArray().also { a -> locals.forEach { a.put(localJson(it)) } })
        put("geometry", JSONObject().apply {
            put("rotate90", geometry.rotate90); put("flipH", geometry.flipH); put("flipV", geometry.flipV)
            put("straighten", geometry.straighten.toDouble())
            put("perspectiveV", geometry.perspectiveV.toDouble()); put("perspectiveH", geometry.perspectiveH.toDouble())
            put("aspect", geometry.aspect.name); put("zoom", geometry.zoom.toDouble())
        })
        put("overlay", JSONObject().apply {
            put("frame", overlay.frame.name); put("dateText", overlay.dateText)
            put("watermarkText", overlay.watermarkText); put("watermarkPos", overlay.watermarkPos.name)
            put("watermarkOpacity", overlay.watermarkOpacity.toDouble())
            put("watermarkSize", overlay.watermarkSize.toDouble())
        })
    }

    companion object {
        fun fromJson(o: JSONObject): EditRecipe {
            val cv = o.optJSONObject("curves")
            val curves = if (cv == null) CurveSet() else CurveSet(
                master = readPts(cv.optJSONArray("master")),
                red = readPts(cv.optJSONArray("red")),
                green = readPts(cv.optJSONArray("green")),
                blue = readPts(cv.optJSONArray("blue"))
            )
            val hslArr = o.optJSONArray("hsl")
            val hsl = List(8) { i ->
                val row = hslArr?.optJSONArray(i)
                if (row == null) HslBand() else HslBand(
                    row.optDouble(0).toFloat(), row.optDouble(1).toFloat(), row.optDouble(2).toFloat()
                )
            }
            val mixArr = o.optJSONArray("mixer")
            val mixer = if (mixArr != null && mixArr.length() == 9) {
                ChannelMixer(List(9) { mixArr.optDouble(it).toFloat() })
            } else ChannelMixer()
            val g = o.optJSONObject("geometry")
            val geometry = if (g == null) Geometry() else Geometry(
                rotate90 = g.optInt("rotate90"),
                flipH = g.optBoolean("flipH"),
                flipV = g.optBoolean("flipV"),
                straighten = g.optDouble("straighten").toFloat(),
                perspectiveV = g.optDouble("perspectiveV").toFloat(),
                perspectiveH = g.optDouble("perspectiveH").toFloat(),
                aspect = enumOr(g.optString("aspect"), CropAspect.ORIGINAL),
                zoom = g.optDouble("zoom", 1.0).toFloat()
            )
            val ov = o.optJSONObject("overlay")
            val overlay = if (ov == null) Overlay() else Overlay(
                frame = enumOr(ov.optString("frame"), FrameStyle.NONE),
                dateText = ov.optString("dateText"),
                watermarkText = ov.optString("watermarkText"),
                watermarkPos = enumOr(ov.optString("watermarkPos"), MarkPosition.BOTTOM_CENTER),
                watermarkOpacity = ov.optDouble("watermarkOpacity", 0.8).toFloat(),
                watermarkSize = ov.optDouble("watermarkSize", 0.03).toFloat()
            )
            val locArr = o.optJSONArray("locals")
            val locals = List(locArr?.length() ?: 0) { readLocal(locArr!!.getJSONObject(it)) }
            return EditRecipe(
                curves = curves,
                hsl = hsl,
                shadows = readWheel(o.optJSONObject("shadows")),
                mids = readWheel(o.optJSONObject("mids")),
                highlights = readWheel(o.optJSONObject("highlights")),
                mixer = mixer,
                halation = o.optDouble("halation").toFloat(),
                bloom = o.optDouble("bloom").toFloat(),
                soft = o.optDouble("soft").toFloat(),
                leak = enumOr(o.optString("leak"), LeakStyle.NONE),
                leakStrength = o.optDouble("leakStrength", 0.6).toFloat(),
                leakSeed = o.optDouble("leakSeed", 0.3).toFloat(),
                locals = locals,
                geometry = geometry,
                overlay = overlay
            )
        }

        private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: fallback

        private fun pts(list: List<Pt>) = JSONArray().also { a ->
            list.forEach { a.put(JSONArray(listOf(it.x, it.y))) }
        }

        private fun readPts(a: JSONArray?): List<Pt> {
            if (a == null || a.length() < 2) return CurveSet.DEFAULT_LINE
            return List(a.length()) {
                val p = a.getJSONArray(it)
                Pt(p.optDouble(0).toFloat(), p.optDouble(1).toFloat())
            }
        }

        private fun wheel(w: ToneWheel) = JSONObject().put("hue", w.hue.toDouble()).put("amount", w.amount.toDouble())

        private fun readWheel(o: JSONObject?) =
            if (o == null) ToneWheel() else ToneWheel(o.optDouble("hue").toFloat(), o.optDouble("amount").toFloat())

        private fun localJson(l: LocalLayer) = JSONObject().apply {
            put("kind", l.kind.name); put("cx", l.cx.toDouble()); put("cy", l.cy.toDouble())
            put("angle", l.angle.toDouble()); put("radius", l.radius.toDouble()); put("feather", l.feather.toDouble())
            put("invert", l.invert); put("lumaLow", l.lumaLow.toDouble()); put("lumaHigh", l.lumaHigh.toDouble())
            put("exposure", l.exposure.toDouble()); put("contrast", l.contrast.toDouble())
            put("saturation", l.saturation.toDouble()); put("warmth", l.warmth.toDouble())
            put("brushSize", l.brushSize.toDouble())
            put("strokes", JSONArray().also { a -> l.strokes.forEach { a.put(pts(it)) } })
        }

        private fun readLocal(o: JSONObject): LocalLayer {
            val sArr = o.optJSONArray("strokes")
            val strokes = List(sArr?.length() ?: 0) { i ->
                val s = sArr!!.getJSONArray(i)
                List(s.length()) { j ->
                    val p = s.getJSONArray(j)
                    Pt(p.optDouble(0).toFloat(), p.optDouble(1).toFloat())
                }
            }
            return LocalLayer(
                kind = enumOr(o.optString("kind"), LocalKind.LINEAR),
                cx = o.optDouble("cx", 0.5).toFloat(),
                cy = o.optDouble("cy", 0.5).toFloat(),
                angle = o.optDouble("angle", 90.0).toFloat(),
                radius = o.optDouble("radius", 0.35).toFloat(),
                feather = o.optDouble("feather", 0.5).toFloat(),
                invert = o.optBoolean("invert"),
                lumaLow = o.optDouble("lumaLow", 0.0).toFloat(),
                lumaHigh = o.optDouble("lumaHigh", 0.5).toFloat(),
                exposure = o.optDouble("exposure").toFloat(),
                contrast = o.optDouble("contrast").toFloat(),
                saturation = o.optDouble("saturation").toFloat(),
                warmth = o.optDouble("warmth").toFloat(),
                strokes = strokes,
                brushSize = o.optDouble("brushSize", 0.08).toFloat()
            )
        }
    }
}

object SinHelper {
    fun sinDeg(deg: Float): Float = sin(Math.toRadians(deg.toDouble())).toFloat()
    fun cosDeg(deg: Float): Float = cos(Math.toRadians(deg.toDouble())).toFloat()
}
