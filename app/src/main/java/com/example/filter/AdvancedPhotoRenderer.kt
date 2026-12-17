package com.example.filter

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import com.example.model.BlendKind
import com.example.model.CurveSet
import com.example.model.EditRecipe
import com.example.model.LocalKind
import com.example.model.LocalLayer
import com.example.model.Pt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object CurveLut {
    fun build(points: List<Pt>): FloatArray {
        val out = FloatArray(256) { it / 255f }
        val p = points.sortedBy { it.x }
        val n = p.size
        if (n < 2) return out
        val dx = FloatArray(n - 1) { max(p[it + 1].x - p[it].x, 1e-4f) }
        val m = FloatArray(n - 1) { (p[it + 1].y - p[it].y) / dx[it] }
        val t = FloatArray(n)
        t[0] = m[0]
        t[n - 1] = m[n - 2]
        for (i in 1 until n - 1) {
            t[i] = if (m[i - 1] * m[i] <= 0f) 0f else (m[i - 1] + m[i]) / 2f
        }
        for (i in 0 until n - 1) {
            if (abs(m[i]) < 1e-6f) {
                t[i] = 0f
                t[i + 1] = 0f
            } else {
                val a = t[i] / m[i]
                val b = t[i + 1] / m[i]
                val s = a * a + b * b
                if (s > 9f) {
                    val tau = 3f / sqrt(s)
                    t[i] = tau * a * m[i]
                    t[i + 1] = tau * b * m[i]
                }
            }
        }
        for (k in 0..255) {
            val x = k / 255f
            val y = when {
                x <= p[0].x -> p[0].y
                x >= p[n - 1].x -> p[n - 1].y
                else -> {
                    var seg = 0
                    while (seg < n - 2 && x > p[seg + 1].x) seg++
                    val h = dx[seg]
                    val u = (x - p[seg].x) / h
                    val u2 = u * u
                    val u3 = u2 * u
                    (2 * u3 - 3 * u2 + 1) * p[seg].y +
                        (u3 - 2 * u2 + u) * h * t[seg] +
                        (-2 * u3 + 3 * u2) * p[seg + 1].y +
                        (u3 - u2) * h * t[seg + 1]
                }
            }
            out[k] = y.coerceIn(0f, 1f)
        }
        return out
    }

    fun toRgbaBytes(curves: CurveSet): ByteBuffer {
        val master = build(curves.master)
        val r = build(curves.red)
        val g = build(curves.green)
        val b = build(curves.blue)
        val buf = ByteBuffer.allocateDirect(256 * 4).order(ByteOrder.nativeOrder())
        for (i in 0..255) {
            fun mapped(channel: FloatArray): Byte {
                val idx = (master[i] * 255f).toInt().coerceIn(0, 255)
                return (channel[idx] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
            buf.put(mapped(r))
            buf.put(mapped(g))
            buf.put(mapped(b))
            buf.put(255.toByte())
        }
        buf.rewind()
        return buf
    }
}

object SoftBlur {
    fun make(source: Bitmap, target: Int = 192): Bitmap {
        var cur = source
        var owned = false
        while (max(cur.width, cur.height) > target * 2) {
            val next = Bitmap.createScaledBitmap(cur, max(cur.width / 2, 1), max(cur.height / 2, 1), true)
            if (owned) cur.recycle()
            cur = next
            owned = true
        }
        val scale = target.toFloat() / max(cur.width, cur.height).toFloat()
        val w = max((cur.width * scale).toInt(), 2)
        val h = max((cur.height * scale).toInt(), 2)
        val scaled = Bitmap.createScaledBitmap(cur, w, h, true)
        val small = if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888 && scaled !== source) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, true).also { if (scaled !== source && scaled !== cur) scaled.recycle() }
        }
        if (owned && small !== cur) cur.recycle()
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        repeat(2) { boxPass(px, w, h, 4, true); boxPass(px, w, h, 4, false) }
        small.setPixels(px, 0, w, 0, 0, w, h)
        return small
    }

    private fun boxPass(px: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val line = IntArray(len)
        val diameter = radius * 2 + 1
        for (l in 0 until lines) {
            for (i in 0 until len) {
                line[i] = if (horizontal) px[l * w + i] else px[i * w + l]
            }
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -radius..radius) {
                val c = line[k.coerceIn(0, len - 1)]
                sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c)
            }
            for (i in 0 until len) {
                val o = Color.rgb(sr / diameter, sg / diameter, sb / diameter)
                if (horizontal) px[l * w + i] = o else px[i * w + l] = o
                val addC = line[(i + radius + 1).coerceIn(0, len - 1)]
                val subC = line[(i - radius).coerceIn(0, len - 1)]
                sr += Color.red(addC) - Color.red(subC)
                sg += Color.green(addC) - Color.green(subC)
                sb += Color.blue(addC) - Color.blue(subC)
            }
        }
    }
}

object BrushMask {
    fun build(layers: List<LocalLayer>, aspect: Float): Bitmap? {
        if (layers.none { it.kind == LocalKind.BRUSH && it.strokes.isNotEmpty() }) return null
        val longSide = 512
        val w = if (aspect >= 1f) longSide else max((longSide * aspect).toInt(), 2)
        val h = if (aspect >= 1f) max((longSide / aspect).toInt(), 2) else longSide
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)
        val channels = intArrayOf(Color.rgb(255, 0, 0), Color.rgb(0, 255, 0), Color.rgb(0, 0, 255))
        layers.take(3).forEachIndexed { index, layer ->
            if (layer.kind != LocalKind.BRUSH) return@forEachIndexed
            val width = layer.brushSize * w
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = channels[index]
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = width
                xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                val blur = width * (0.15f + layer.feather * 0.9f)
                if (blur > 0.5f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            }
            layer.strokes.forEach { stroke ->
                if (stroke.isEmpty()) return@forEach
                if (stroke.size == 1) {
                    canvas.drawPoint(stroke[0].x * w, stroke[0].y * h, paint)
                } else {
                    val path = Path()
                    path.moveTo(stroke[0].x * w, stroke[0].y * h)
                    for (i in 1 until stroke.size) path.lineTo(stroke[i].x * w, stroke[i].y * h)
                    canvas.drawPath(path, paint)
                }
            }
        }
        return bmp
    }
}

object AdvancedPhotoRenderer {

    private const val TAG = "AdvancedPhotoRenderer"
    private val mutex = Mutex()

    suspend fun render(
        source: Bitmap,
        recipe: EditRecipe,
        second: Bitmap?,
        maxDimension: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        if (!recipe.needsAdvancedGl()) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, false)
        }
        mutex.withLock { renderInternal(source, recipe, second, maxDimension) }
    }

    private fun renderInternal(
        source: Bitmap,
        recipe: EditRecipe,
        second: Bitmap?,
        maxDimension: Int
    ): Bitmap {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
        var program = 0
        val textures = IntArray(6)
        val fbo = IntArray(1)
        var working: Bitmap? = null
        var blurBmp: Bitmap? = null
        var maskBmp: Bitmap? = null
        var secondBmp: Bitmap? = null
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "No EGL display" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "EGL init failed" }
            val configAttribs = intArrayOf(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(
                EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) &&
                    configs[0] != null
            ) { "EGL config failed" }
            context = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            check(context != EGL14.EGL_NO_CONTEXT) { "EGL context failed" }
            pbuffer = EGL14.eglCreatePbufferSurface(
                display, configs[0],
                intArrayOf(EGL14.EGL_WIDTH, 16, EGL14.EGL_HEIGHT, 16, EGL14.EGL_NONE), 0
            )
            check(pbuffer != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) {
                "EGL makeCurrent failed"
            }

            val maxTex = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
            val limit = min(maxDimension, if (maxTex[0] > 0) maxTex[0] else 2048)
            val input = if (source.width > limit || source.height > limit) {
                val s = limit.toFloat() / max(source.width, source.height).toFloat()
                Bitmap.createScaledBitmap(
                    source, max((source.width * s).toInt(), 1), max((source.height * s).toInt(), 1), true
                ).also { working = it }
            } else if (source.config != Bitmap.Config.ARGB_8888) {
                source.copy(Bitmap.Config.ARGB_8888, false).also { working = it }
            } else source
            val width = input.width
            val height = input.height
            val aspect = width.toFloat() / height.toFloat()

            GLES20.glGenTextures(6, textures, 0)
            uploadBitmap(textures[0], input)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1])
            setupTex(GLES20.GL_LINEAR)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 256, 1, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, CurveLut.toRgbaBytes(recipe.curves)
            )

            val wantsBlur = recipe.halation > 0f || recipe.bloom > 0f || recipe.soft > 0f
            if (wantsBlur) {
                blurBmp = SoftBlur.make(input)
                uploadBitmap(textures[2], blurBmp)
            } else {
                uploadDummy(textures[2])
            }

            maskBmp = BrushMask.build(recipe.locals, aspect)
            if (maskBmp != null) uploadBitmap(textures[3], maskBmp) else uploadDummy(textures[3])

            val secondOn = recipe.doubleExposure.isActive() && second != null
            if (secondOn) {
                secondBmp = coverFit(second!!, width, height, 1024)
                uploadBitmap(textures[4], secondBmp)
            } else {
                uploadDummy(textures[4])
            }

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[5])
            setupTex(GLES20.GL_LINEAR)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glGenFramebuffers(1, fbo, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, textures[5], 0
            )
            check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) {
                "Incomplete FBO"
            }

            program = buildProgram()
            check(program != 0) { "Advanced shader failed" }
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            bindUniforms(program, recipe, aspect, secondOn, textures)
            drawQuad(program)
            GLES20.glFinish()

            val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            pixels.rewind()
            val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            out.copyPixelsFromBuffer(pixels)
            return out
        } catch (e: Throwable) {
            Log.e(TAG, "Advanced render failed: ${e.message}", e)
            return source.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (context != EGL14.EGL_NO_CONTEXT && pbuffer != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
                }
                if (program != 0) GLES20.glDeleteProgram(program)
                if (fbo[0] != 0) GLES20.glDeleteFramebuffers(1, fbo, 0)
                GLES20.glDeleteTextures(6, textures, 0)
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, pbuffer)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
            working?.recycle()
            blurBmp?.recycle()
            maskBmp?.recycle()
            secondBmp?.recycle()
        }
    }

    private fun coverFit(src: Bitmap, w: Int, h: Int, cap: Int): Bitmap {
        val s = cap.toFloat() / max(w, h).toFloat()
        val tw = if (s < 1f) max((w * s).toInt(), 2) else w
        val th = if (s < 1f) max((h * s).toInt(), 2) else h
        val out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = max(tw.toFloat() / src.width, th.toFloat() / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            src,
            null,
            android.graphics.RectF((tw - dw) / 2f, (th - dh) / 2f, (tw + dw) / 2f, (th + dh) / 2f),
            paint
        )
        return out
    }

    private fun setupTex(filter: Int) {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun uploadBitmap(tex: Int, bmp: Bitmap) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        setupTex(GLES20.GL_LINEAR)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
    }

    private fun uploadDummy(tex: Int) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        setupTex(GLES20.GL_NEAREST)
        val px = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        px.put(0).put(0).put(0).put(255.toByte())
        px.rewind()
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px
        )
    }

    private val BAND_CENTERS = floatArrayOf(0f, 30f / 360f, 60f / 360f, 120f / 360f, 180f / 360f, 240f / 360f, 270f / 360f, 300f / 360f)

    private fun bindUniforms(program: Int, recipe: EditRecipe, aspect: Float, secondOn: Boolean, textures: IntArray) {
        fun loc(name: String) = GLES20.glGetUniformLocation(program, name)
        val samplers = arrayOf("uSrc", "uCurve", "uBlur", "uMask", "uSecond")
        for (i in samplers.indices) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + i)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[i])
            GLES20.glUniform1i(loc(samplers[i]), i)
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        val m = recipe.mixer.values
        val mat = FloatArray(9)
        for (r in 0..2) for (c in 0..2) mat[c * 3 + r] = m[r * 3 + c]
        GLES20.glUniformMatrix3fv(loc("uMixer"), 1, false, mat, 0)
        GLES20.glUniform1f(loc("uMixerOn"), if (recipe.mixer.isIdentity()) 0f else 1f)

        val hsl = FloatArray(32)
        for (i in 0..7) {
            val b = recipe.hsl[i]
            hsl[i * 4] = b.hue
            hsl[i * 4 + 1] = b.sat
            hsl[i * 4 + 2] = b.lum
            hsl[i * 4 + 3] = BAND_CENTERS[i]
        }
        GLES20.glUniform4fv(loc("uHsl"), 8, hsl, 0)
        GLES20.glUniform1f(loc("uHslOn"), if (recipe.hsl.any { !it.isNeutral() }) 1f else 0f)

        val bal = FloatArray(9)
        listOf(recipe.shadows, recipe.mids, recipe.highlights).forEachIndexed { i, w ->
            val o = w.rgbOffset()
            bal[i * 3] = o[0]; bal[i * 3 + 1] = o[1]; bal[i * 3 + 2] = o[2]
        }
        GLES20.glUniform3fv(loc("uBal"), 3, bal, 0)
        val balOn = !recipe.shadows.isNeutral() || !recipe.mids.isNeutral() || !recipe.highlights.isNeutral()
        GLES20.glUniform1f(loc("uBalOn"), if (balOn) 1f else 0f)
        GLES20.glUniform1f(loc("uCurveOn"), if (recipe.curves.isIdentity()) 0f else 1f)

        GLES20.glUniform1f(loc("uHalation"), recipe.halation)
        GLES20.glUniform1f(loc("uBloom"), recipe.bloom)
        GLES20.glUniform1f(loc("uSoft"), recipe.soft)
        GLES20.glUniform1f(loc("uLeak"), recipe.leak.id.toFloat())
        GLES20.glUniform1f(loc("uLeakStrength"), recipe.leakStrength)
        GLES20.glUniform1f(loc("uLeakSeed"), recipe.leakSeed)
        GLES20.glUniform1f(loc("uAspect"), aspect)

        val locA = FloatArray(12)
        val locB = FloatArray(12)
        val locC = FloatArray(12)
        val locL = FloatArray(6)
        recipe.locals.take(3).forEachIndexed { i, l ->
            val kind = when (l.kind) {
                LocalKind.LINEAR -> 0f
                LocalKind.RADIAL -> 1f
                LocalKind.BRUSH -> 2f
                LocalKind.LUMA -> 3f
            }
            locA[i * 4] = kind
            locA[i * 4 + 1] = l.cx
            locA[i * 4 + 2] = l.cy
            locA[i * 4 + 3] = Math.toRadians(l.angle.toDouble()).toFloat()
            locB[i * 4] = l.radius
            locB[i * 4 + 1] = l.feather
            locB[i * 4 + 2] = if (l.invert) 1f else 0f
            locB[i * 4 + 3] = if (l.isNeutral()) 0f else 1f
            locC[i * 4] = l.exposure
            locC[i * 4 + 1] = l.contrast
            locC[i * 4 + 2] = l.saturation
            locC[i * 4 + 3] = l.warmth
            locL[i * 2] = l.lumaLow
            locL[i * 2 + 1] = l.lumaHigh
        }
        GLES20.glUniform4fv(loc("uLocA"), 3, locA, 0)
        GLES20.glUniform4fv(loc("uLocB"), 3, locB, 0)
        GLES20.glUniform4fv(loc("uLocC"), 3, locC, 0)
        GLES20.glUniform2fv(loc("uLocL"), 3, locL, 0)

        GLES20.glUniform1f(loc("uSecondOn"), if (secondOn) 1f else 0f)
        GLES20.glUniform1f(loc("uSecondOpacity"), recipe.doubleExposure.opacity)
        GLES20.glUniform1f(
            loc("uSecondBlend"),
            when (recipe.doubleExposure.blend) {
                BlendKind.SCREEN -> 0f
                BlendKind.LIGHTEN -> 1f
                BlendKind.MULTIPLY -> 2f
                BlendKind.AVERAGE -> 3f
            }
        )
    }

    private val VERTICES = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val UVS = floatBuffer(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(values)
            position(0)
        }

    private fun drawQuad(program: Int) {
        val aPos = GLES20.glGetAttribLocation(program, "aPosition")
        val aUv = GLES20.glGetAttribLocation(program, "aTexCoord")
        VERTICES.position(0)
        UVS.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, VERTICES)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, UVS)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aUv)
    }

    private fun buildProgram(): Int {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT)
        if (vs == 0 || fs == 0) return 0
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        val status = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Link error: ${GLES20.glGetProgramInfoLog(p)}")
            GLES20.glDeleteProgram(p)
            return 0
        }
        return p
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            Log.e(TAG, "Compile error: ${GLES20.glGetShaderInfoLog(s)}")
            GLES20.glDeleteShader(s)
            return 0
        }
        return s
    }

    private const val VERTEX = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vUv;
        void main() {
            gl_Position = aPosition;
            vUv = aTexCoord;
        }
    """

    private const val FRAGMENT = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif
        varying vec2 vUv;
        uniform sampler2D uSrc;
        uniform sampler2D uCurve;
        uniform sampler2D uBlur;
        uniform sampler2D uMask;
        uniform sampler2D uSecond;
        uniform mat3 uMixer;
        uniform float uMixerOn;
        uniform vec4 uHsl[8];
        uniform float uHslOn;
        uniform vec3 uBal[3];
        uniform float uBalOn;
        uniform float uCurveOn;
        uniform float uHalation;
        uniform float uBloom;
        uniform float uSoft;
        uniform float uLeak;
        uniform float uLeakStrength;
        uniform float uLeakSeed;
        uniform float uAspect;
        uniform vec4 uLocA[3];
        uniform vec4 uLocB[3];
        uniform vec4 uLocC[3];
        uniform vec2 uLocL[3];
        uniform float uSecondOn;
        uniform float uSecondOpacity;
        uniform float uSecondBlend;

        float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

        vec3 rgb2hsl(vec3 c) {
            float mx = max(c.r, max(c.g, c.b));
            float mn = min(c.r, min(c.g, c.b));
            float l = (mx + mn) * 0.5;
            float d = mx - mn;
            float h = 0.0;
            float s = 0.0;
            if (d > 0.00001) {
                s = d / (1.0 - abs(2.0 * l - 1.0) + 0.00001);
                if (mx == c.r) {
                    h = mod((c.g - c.b) / d, 6.0);
                } else if (mx == c.g) {
                    h = (c.b - c.r) / d + 2.0;
                } else {
                    h = (c.r - c.g) / d + 4.0;
                }
                h = h / 6.0;
            }
            return vec3(h, s, l);
        }

        vec3 hsl2rgb(vec3 hsl) {
            float h = fract(hsl.x) * 6.0;
            float c = (1.0 - abs(2.0 * hsl.z - 1.0)) * hsl.y;
            float x = c * (1.0 - abs(mod(h, 2.0) - 1.0));
            float m = hsl.z - c * 0.5;
            vec3 rgb;
            if (h < 1.0) { rgb = vec3(c, x, 0.0); }
            else if (h < 2.0) { rgb = vec3(x, c, 0.0); }
            else if (h < 3.0) { rgb = vec3(0.0, c, x); }
            else if (h < 4.0) { rgb = vec3(0.0, x, c); }
            else if (h < 5.0) { rgb = vec3(x, 0.0, c); }
            else { rgb = vec3(c, 0.0, x); }
            return rgb + m;
        }

        void main() {
            vec3 c = texture2D(uSrc, vUv).rgb;

            if (uMixerOn > 0.5) {
                c = clamp(uMixer * c, 0.0, 1.0);
            }

            if (uHslOn > 0.5) {
                vec3 hsl = rgb2hsl(c);
                float dh = 0.0;
                float ds = 0.0;
                float dl = 0.0;
                float gate = smoothstep(0.02, 0.15, hsl.y);
                for (int i = 0; i < 8; i++) {
                    vec4 b = uHsl[i];
                    float d = abs(hsl.x - b.w);
                    d = min(d, 1.0 - d);
                    float w = max(0.0, 1.0 - d / 0.11);
                    w = w * w * (3.0 - 2.0 * w) * gate;
                    dh += b.x * w * 0.0833;
                    ds += b.y * w;
                    dl += b.z * w * 0.25;
                }
                hsl.x = fract(hsl.x + dh + 1.0);
                hsl.y = clamp(hsl.y * (1.0 + ds), 0.0, 1.0);
                hsl.z = clamp(hsl.z + dl, 0.0, 1.0);
                c = hsl2rgb(hsl);
            }

            if (uBalOn > 0.5) {
                float l = luma(c);
                float ws = 1.0 - smoothstep(0.15, 0.55, l);
                float wh = smoothstep(0.45, 0.85, l);
                float wm = max(0.0, 1.0 - ws - wh);
                c = clamp(c + uBal[0] * ws + uBal[1] * wm + uBal[2] * wh, 0.0, 1.0);
            }

            if (uCurveOn > 0.5) {
                vec3 q = clamp(c, 0.0, 1.0) * (255.0 / 256.0) + vec3(0.5 / 256.0);
                c = vec3(
                    texture2D(uCurve, vec2(q.r, 0.5)).r,
                    texture2D(uCurve, vec2(q.g, 0.5)).g,
                    texture2D(uCurve, vec2(q.b, 0.5)).b
                );
            }

            for (int i = 0; i < 3; i++) {
                vec4 A = uLocA[i];
                vec4 B = uLocB[i];
                vec4 C = uLocC[i];
                if (B.w > 0.5) {
                    float m = 0.0;
                    if (A.x < 0.5) {
                        vec2 dir = vec2(cos(A.w), sin(A.w));
                        float t = dot(vUv - vec2(A.y, A.z), dir);
                        float f = 0.02 + B.y * 0.5;
                        m = smoothstep(-f, f, t);
                    } else if (A.x < 1.5) {
                        vec2 d = vUv - vec2(A.y, A.z);
                        d.x = d.x * uAspect;
                        float r = length(d);
                        m = 1.0 - smoothstep(B.x * (1.0 - B.y), B.x + 0.0001, r);
                    } else if (A.x < 2.5) {
                        vec3 mk = texture2D(uMask, vUv).rgb;
                        if (i == 0) { m = mk.r; }
                        else if (i == 1) { m = mk.g; }
                        else { m = mk.b; }
                    } else {
                        float l = luma(c);
                        float f = 0.02 + B.y * 0.2;
                        float lo = uLocL[i].x;
                        float hi = uLocL[i].y;
                        m = smoothstep(lo - f, lo + 0.0001, l) * (1.0 - smoothstep(hi, hi + f, l));
                    }
                    if (B.z > 0.5) { m = 1.0 - m; }
                    m = clamp(m, 0.0, 1.0);
                    c = c * exp2(C.x * m);
                    c = mix(c, (c - 0.5) * (1.0 + C.y) + 0.5, m * step(0.0001, abs(C.y)));
                    float g = luma(c);
                    c = mix(vec3(g), c, 1.0 + C.z * m);
                    c.r = c.r * (1.0 + C.w * 0.15 * m);
                    c.b = c.b * (1.0 - C.w * 0.15 * m);
                    c = clamp(c, 0.0, 1.0);
                }
            }

            if (uHalation > 0.0 || uBloom > 0.0 || uSoft > 0.0) {
                vec3 b = texture2D(uBlur, vUv).rgb;
                vec3 hl = max(b - vec3(0.5), 0.0);
                c = c + hl * vec3(1.0, 0.32, 0.12) * uHalation * 2.2;
                c = c + hl * uBloom * 1.6;
                vec3 screenSoft = vec3(1.0) - (vec3(1.0) - c) * (vec3(1.0) - b);
                c = mix(c, screenSoft, uSoft * 0.5);
                c = clamp(c, 0.0, 1.0);
            }

            if (uLeak > 0.5) {
                vec2 p = vUv;
                float s = uLeakSeed;
                vec3 col = vec3(1.0, 0.55, 0.12);
                float m = 0.0;
                if (uLeak < 1.5) {
                    m = 1.0 - smoothstep(0.0, 0.55, p.x + 0.12 * sin(p.y * 5.0 + s * 6.0));
                    col = vec3(1.0, 0.55, 0.12);
                } else if (uLeak < 2.5) {
                    m = 1.0 - smoothstep(0.0, 0.5, (1.0 - p.x) + 0.1 * sin(p.y * 4.0 + s * 9.0));
                    col = vec3(1.0, 0.12, 0.06);
                } else if (uLeak < 3.5) {
                    m = 1.0 - smoothstep(0.0, 0.45, p.y + 0.1 * sin(p.x * 6.0 + s * 5.0));
                    col = vec3(1.0, 0.2, 0.6);
                } else if (uLeak < 4.5) {
                    vec2 q = vec2(1.0) - p;
                    m = 1.0 - smoothstep(0.0, 0.8, length(q * vec2(1.0, 0.8)) + 0.05 * sin(p.x * 9.0 + s * 7.0));
                    col = vec3(1.0, 0.5, 0.15);
                } else {
                    m = 1.0 - smoothstep(0.0, 0.5, abs(p.x - (0.2 + 0.6 * s)) + 0.15 * sin(p.y * 3.0));
                    col = vec3(0.1, 0.8, 0.9);
                }
                m = m * uLeakStrength;
                c = vec3(1.0) - (vec3(1.0) - c) * (vec3(1.0) - col * m);
            }

            if (uSecondOn > 0.5) {
                vec3 s2 = texture2D(uSecond, vUv).rgb;
                vec3 blended;
                if (uSecondBlend < 0.5) {
                    blended = vec3(1.0) - (vec3(1.0) - c) * (vec3(1.0) - s2);
                } else if (uSecondBlend < 1.5) {
                    blended = max(c, s2);
                } else if (uSecondBlend < 2.5) {
                    blended = c * s2;
                } else {
                    blended = (c + s2) * 0.5;
                }
                c = mix(c, blended, uSecondOpacity);
            }

            gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
        }
    """
}
