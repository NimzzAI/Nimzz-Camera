package com.example.filter

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import com.example.model.ColorGradeParams
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CameraX [SurfaceProcessor] executing real-time OpenGL ES 2.0 GPU color grading directly
 * on the live camera preview stream without rebinding the camera session when filters change.
 * Each [SurfaceRequest] owns its own OES texture to avoid surface/texture race conditions
 * during lens switches or rapid rebinds.
 */
class GlCameraSurfaceProcessor : SurfaceProcessor {

    @Volatile
    var activeParams: ColorGradeParams = ColorGradeParams()

    @Volatile
    var stabilizer: GyroStabilizer? = null

    @Volatile
    var stabilizerEnabled: Boolean = false

    private val glThread = HandlerThread("NimzzGlCameraProcessor").apply { start() }
    private val glHandler = Handler(glThread.looper)
    val glExecutor: Executor = Executor { command ->
        if (!released.get()) {
            glHandler.post(command)
        }
    }

    private val released = AtomicBoolean(false)

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var dummySurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var shaderProgram: GlColorGradeProgram? = null

    private data class InputSource(
        val oesTextureId: Int,
        val surfaceTexture: SurfaceTexture,
        val surface: Surface,
        val width: Int,
        val height: Int
    )

    private var activeInput: InputSource? = null
    private val outputSurfaces = LinkedHashMap<SurfaceOutput, OutputTarget>()
    private val stMatrix = FloatArray(16)
    private val outputMatrix = FloatArray(16)
    private var frameCounter = 0f

    private data class OutputTarget(
        val surface: Surface,
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int
    )

    init {
        glHandler.post { initEgl() }
    }

    private fun initEgl() {
        if (released.get() || eglDisplay != EGL14.EGL_NO_DISPLAY) return

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            Log.e(TAG, "Unable to get EGL14 display")
            return
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            Log.e(TAG, "Unable to initialize EGL14")
            return
        }

        val config = chooseEglConfig(display) ?: run {
            Log.e(TAG, "Unable to choose EGLConfig")
            return
        }

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (context == EGL14.EGL_NO_CONTEXT) {
            Log.e(TAG, "Unable to create EGLContext")
            return
        }

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 1,
            EGL14.EGL_HEIGHT, 1,
            EGL14.EGL_NONE
        )
        val pbuffer = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
        if (pbuffer == EGL14.EGL_NO_SURFACE) {
            Log.e(TAG, "Unable to create dummy pbuffer surface")
            EGL14.eglDestroyContext(display, context)
            return
        }

        if (!EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) {
            Log.e(TAG, "eglMakeCurrent failed during init")
            EGL14.eglDestroySurface(display, pbuffer)
            EGL14.eglDestroyContext(display, context)
            return
        }

        eglDisplay = display
        eglConfig = config
        eglContext = context
        dummySurface = pbuffer
        shaderProgram = GlColorGradeProgram(isExternalOes = true)
    }

    private fun chooseEglConfig(display: EGLDisplay): EGLConfig? {
        val primaryAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (EGL14.eglChooseConfig(display, primaryAttribs, 0, configs, 0, 1, numConfigs, 0) &&
            configs[0] != null
        ) {
            return configs[0]
        }

        val fallbackAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        return if (EGL14.eglChooseConfig(display, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0)) {
            configs[0]
        } else {
            null
        }
    }

    private fun createExternalOesTexture(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        return texId
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (released.get()) {
            request.willNotProvideSurface()
            return
        }
        glHandler.post {
            if (released.get()) {
                request.willNotProvideSurface()
                return@post
            }
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                initEgl()
            }
            if (eglDisplay == EGL14.EGL_NO_DISPLAY || shaderProgram?.isReady != true) {
                request.willNotProvideSurface()
                return@post
            }

            EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
            val texId = createExternalOesTexture()
            if (texId == 0) {
                request.willNotProvideSurface()
                return@post
            }

            val st = SurfaceTexture(texId).apply {
                setDefaultBufferSize(request.resolution.width, request.resolution.height)
            }
            val surface = Surface(st)
            val source = InputSource(
                texId,
                st,
                surface,
                request.resolution.width,
                request.resolution.height
            )

            // Detach callback from previous input without destroying it prematurely;
            // CameraX will invoke its provideSurface completion callback when safe.
            activeInput?.surfaceTexture?.setOnFrameAvailableListener(null)
            activeInput = source

            st.setOnFrameAvailableListener({ renderCurrentFrame(source) }, glHandler)

            request.provideSurface(surface, glExecutor) {
                st.setOnFrameAvailableListener(null)
                if (activeInput === source) {
                    activeInput = null
                }
                runCatching { st.release() }
                runCatching { surface.release() }
                if (eglDisplay != EGL14.EGL_NO_DISPLAY && !released.get()) {
                    EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
                    GLES20.glDeleteTextures(1, intArrayOf(texId), 0)
                }
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (released.get()) {
            surfaceOutput.close()
            return
        }
        glHandler.post {
            if (released.get()) {
                surfaceOutput.close()
                return@post
            }
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                initEgl()
            }
            val config = eglConfig
            if (eglDisplay == EGL14.EGL_NO_DISPLAY || config == null) {
                surfaceOutput.close()
                return@post
            }

            val outputSurface = surfaceOutput.getSurface(glExecutor) {
                removeOutputTarget(surfaceOutput)
            }
            if (!outputSurface.isValid) {
                surfaceOutput.close()
                return@post
            }

            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            val eglSurface = EGL14.eglCreateWindowSurface(
                eglDisplay,
                config,
                outputSurface,
                surfaceAttribs,
                0
            )
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                Log.e(TAG, "Failed to create EGL window surface for output")
                surfaceOutput.close()
                return@post
            }

            val size = surfaceOutput.size
            outputSurfaces[surfaceOutput] = OutputTarget(
                surface = outputSurface,
                eglSurface = eglSurface,
                width = size.width.coerceAtLeast(1),
                height = size.height.coerceAtLeast(1)
            )
        }
    }

    private fun renderCurrentFrame(source: InputSource) {
        if (released.get() || activeInput !== source) return
        val program = shaderProgram ?: return
        if (!program.isReady || eglDisplay == EGL14.EGL_NO_DISPLAY) return

        try {
            EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
            source.surfaceTexture.updateTexImage()
            source.surfaceTexture.getTransformMatrix(stMatrix)
        } catch (e: Exception) {
            Log.w(TAG, "Skipped frame during surface transition: ${e.message}")
            return
        }

        if (outputSurfaces.isEmpty()) return

        val params = activeParams
        val timestampNs = source.surfaceTexture.timestamp
        frameCounter = (frameCounter + 1f) % 60f

        val stabFrame: StabilizerFrame? = if (stabilizerEnabled) {
            stabilizer?.frameFor(timestampNs, source.width, source.height)
                ?: StabilizerFrame(
                    m00 = 1f / GyroStabilizer.CROP_ZOOM,
                    m01 = 0f,
                    m10 = 0f,
                    m11 = 1f / GyroStabilizer.CROP_ZOOM,
                    offsetS = 0f,
                    offsetT = 0f
                )
        } else {
            null
        }

        val entries = outputSurfaces.entries.toList()
        for ((surfaceOutput, target) in entries) {
            if (!target.surface.isValid) {
                removeOutputTarget(surfaceOutput)
                continue
            }
            if (!EGL14.eglMakeCurrent(eglDisplay, target.eglSurface, target.eglSurface, eglContext)) {
                continue
            }

            surfaceOutput.updateTransformMatrix(outputMatrix, stMatrix)
            GLES20.glViewport(0, 0, target.width, target.height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            program.draw(
                textureId = source.oesTextureId,
                texMatrix = outputMatrix,
                width = target.width,
                height = target.height,
                params = params,
                grainSeed = frameCounter,
                stabilizer = stabFrame
            )

            runCatching {
                EGLExt.eglPresentationTimeANDROID(eglDisplay, target.eglSurface, timestampNs)
            }
            EGL14.eglSwapBuffers(eglDisplay, target.eglSurface)
        }
    }

    private fun removeOutputTarget(surfaceOutput: SurfaceOutput) {
        val target = outputSurfaces.remove(surfaceOutput) ?: return
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
            EGL14.eglDestroySurface(eglDisplay, target.eglSurface)
        }
        surfaceOutput.close()
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        glHandler.post {
            activeInput?.let { src ->
                src.surfaceTexture.setOnFrameAvailableListener(null)
                runCatching { src.surfaceTexture.release() }
                runCatching { src.surface.release() }
                if (eglDisplay != EGL14.EGL_NO_DISPLAY && src.oesTextureId != 0) {
                    EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
                    GLES20.glDeleteTextures(1, intArrayOf(src.oesTextureId), 0)
                }
            }
            activeInput = null

            val outputs = outputSurfaces.keys.toList()
            outputs.forEach { removeOutputTarget(it) }
            outputSurfaces.clear()

            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
                shaderProgram?.release()
                shaderProgram = null
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (dummySurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, dummySurface)
                    dummySurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
            }
            glThread.quitSafely()
        }
    }

    companion object {
        private const val TAG = "GlCameraSurfaceProc"
        private const val EGL_RECORDABLE_ANDROID = 0x3142
    }
}
