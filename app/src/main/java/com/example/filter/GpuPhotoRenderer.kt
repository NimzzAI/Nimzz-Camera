package com.example.filter

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import com.example.model.ColorGradeParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Offscreen OpenGL ES 2.0 GPU image renderer using FBO + Pbuffer.
 * Used both for applying live filters to saved photos and for Photo Editor preview/export.
 * Memory-bounded for 6GB RAM Android devices.
 */
object GpuPhotoRenderer {

    private const val TAG = "GpuPhotoRenderer"
    private const val SAFE_MAX_EXPORT_DIMENSION = 4096

    // Serialize offscreen EGL jobs to prevent concurrent GPU memory spikes on 6GB RAM phones.
    private val renderMutex = Mutex()

    suspend fun renderBitmap(
        source: Bitmap,
        params: ColorGradeParams,
        maxDimension: Int = SAFE_MAX_EXPORT_DIMENSION
    ): Bitmap = withContext(Dispatchers.Default) {
        if (params.isNeutral()) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, false)
        }

        renderMutex.withLock {
            renderInternal(source, params, maxDimension)
        }
    }

    private fun renderInternal(
        source: Bitmap,
        params: ColorGradeParams,
        maxDimension: Int
    ): Bitmap {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
        var program: GlColorGradeProgram? = null
        val srcTex = IntArray(1)
        val dstTex = IntArray(1)
        val fbo = IntArray(1)

        var workingSource: Bitmap? = null
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                throw IllegalStateException("No EGL display available")
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                throw IllegalStateException("EGL initialization failed")
            }

            val configAttribs = intArrayOf(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                configs[0] == null
            ) {
                throw IllegalStateException("EGL config selection failed")
            }

            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (context == EGL14.EGL_NO_CONTEXT) {
                throw IllegalStateException("EGL context creation failed")
            }

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 16,
                EGL14.EGL_HEIGHT, 16,
                EGL14.EGL_NONE
            )
            pbuffer = EGL14.eglCreatePbufferSurface(display, configs[0], pbufferAttribs, 0)
            if (pbuffer == EGL14.EGL_NO_SURFACE ||
                !EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
            ) {
                throw IllegalStateException("EGL makeCurrent failed")
            }

            val maxTexArr = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTexArr, 0)
            val hwMax = if (maxTexArr[0] > 0) maxTexArr[0] else 2048
            val limit = min(maxDimension, hwMax)

            val srcW = source.width
            val srcH = source.height
            val inputBitmap = if (srcW > limit || srcH > limit) {
                val scale = limit.toFloat() / maxOf(srcW, srcH).toFloat()
                val targetW = (srcW * scale).toInt().coerceAtLeast(1)
                val targetH = (srcH * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, targetW, targetH, true).also {
                    workingSource = it
                }
            } else if (source.config != Bitmap.Config.ARGB_8888) {
                source.copy(Bitmap.Config.ARGB_8888, false).also { workingSource = it }
            } else {
                source
            }

            val width = inputBitmap.width
            val height = inputBitmap.height

            // Upload source bitmap into GL_TEXTURE_2D
            GLES20.glGenTextures(1, srcTex, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, inputBitmap, 0)

            // Create output FBO texture
            GLES20.glGenTextures(1, dstTex, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, dstTex[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                width,
                height,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                null
            )

            GLES20.glGenFramebuffers(1, fbo, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER,
                GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D,
                dstTex[0],
                0
            )
            val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                throw IllegalStateException("Incomplete FBO status: $status")
            }

            program = GlColorGradeProgram(isExternalOes = false)
            if (!program.isReady) {
                throw IllegalStateException("Color grading shader failed to compile")
            }

            val identityMatrix = FloatArray(16)
            Matrix.setIdentityM(identityMatrix, 0)

            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            program.draw(
                textureId = srcTex[0],
                texMatrix = identityMatrix,
                width = width,
                height = height,
                params = params,
                grainSeed = 1.0f
            )
            GLES20.glFinish()

            val pixelBuffer = ByteBuffer.allocateDirect(width * height * 4)
                .order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(
                0,
                0,
                width,
                height,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                pixelBuffer
            )
            pixelBuffer.rewind()

            val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            outputBitmap.copyPixelsFromBuffer(pixelBuffer)
            return outputBitmap
        } catch (e: Throwable) {
            Log.e(TAG, "GPU offscreen render failed, returning ungraded copy: ${e.message}", e)
            return source.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            workingSource?.recycle()
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (context != EGL14.EGL_NO_CONTEXT && pbuffer != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
                }
                program?.release()
                if (fbo[0] != 0) GLES20.glDeleteFramebuffers(1, fbo, 0)
                if (srcTex[0] != 0) GLES20.glDeleteTextures(1, srcTex, 0)
                if (dstTex[0] != 0) GLES20.glDeleteTextures(1, dstTex, 0)
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, pbuffer)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }
}
