package com.example.filter

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.util.Log
import com.example.model.ColorGradeParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Shared OpenGL ES 2.0 photographic color grading shader program.
 * Supports both CameraX external OES preview textures and standard 2D bitmap textures
 * so live viewfinder previews, saved photos, and the Photo Editor match identically.
 */
class GlColorGradeProgram(private val isExternalOes: Boolean) {

    private var programId: Int = 0

    private var aPositionLoc = -1
    private var aTexCoordLoc = -1
    private var uTexMatrixLoc = -1
    private var uTextureLoc = -1
    private var uTexelSizeLoc = -1
    private var uStabMatLoc = -1
    private var uStabOffsetLoc = -1

    private var uExposureLoc = -1
    private var uContrastLoc = -1
    private var uHighlightsLoc = -1
    private var uShadowsLoc = -1
    private var uTemperatureLoc = -1
    private var uTintLoc = -1
    private var uSaturationLoc = -1
    private var uSharpnessLoc = -1
    private var uGrainLoc = -1
    private var uVignetteLoc = -1
    private var uFadeLoc = -1
    private var uShadowTintLoc = -1
    private var uHighlightTintLoc = -1
    private var uMonochromeLoc = -1
    private var uBwWeightsLoc = -1
    private var uGrainSeedLoc = -1

    private val stabMatrix = FloatArray(4)

    private val vertexBuffer: FloatBuffer = createFloatBuffer(QUAD_VERTICES)
    private val texCoordBuffer: FloatBuffer = createFloatBuffer(QUAD_TEX_COORDS)

    init {
        val fragSource = buildFragmentShader(isExternalOes)
        programId = createProgram(VERTEX_SHADER, fragSource)
        if (programId != 0) {
            aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
            aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
            uTexMatrixLoc = GLES20.glGetUniformLocation(programId, "uTexMatrix")
            uTextureLoc = GLES20.glGetUniformLocation(programId, "uTexture")
            uTexelSizeLoc = GLES20.glGetUniformLocation(programId, "uTexelSize")
            uStabMatLoc = GLES20.glGetUniformLocation(programId, "uStabMat")
            uStabOffsetLoc = GLES20.glGetUniformLocation(programId, "uStabOffset")

            uExposureLoc = GLES20.glGetUniformLocation(programId, "uExposure")
            uContrastLoc = GLES20.glGetUniformLocation(programId, "uContrast")
            uHighlightsLoc = GLES20.glGetUniformLocation(programId, "uHighlights")
            uShadowsLoc = GLES20.glGetUniformLocation(programId, "uShadows")
            uTemperatureLoc = GLES20.glGetUniformLocation(programId, "uTemperature")
            uTintLoc = GLES20.glGetUniformLocation(programId, "uTint")
            uSaturationLoc = GLES20.glGetUniformLocation(programId, "uSaturation")
            uSharpnessLoc = GLES20.glGetUniformLocation(programId, "uSharpness")
            uGrainLoc = GLES20.glGetUniformLocation(programId, "uGrain")
            uVignetteLoc = GLES20.glGetUniformLocation(programId, "uVignette")
            uFadeLoc = GLES20.glGetUniformLocation(programId, "uFade")
            uShadowTintLoc = GLES20.glGetUniformLocation(programId, "uShadowTint")
            uHighlightTintLoc = GLES20.glGetUniformLocation(programId, "uHighlightTint")
            uMonochromeLoc = GLES20.glGetUniformLocation(programId, "uMonochrome")
            uBwWeightsLoc = GLES20.glGetUniformLocation(programId, "uBwWeights")
            uGrainSeedLoc = GLES20.glGetUniformLocation(programId, "uGrainSeed")
        }
    }

    val isReady: Boolean
        get() = programId != 0

    fun draw(
        textureId: Int,
        texMatrix: FloatArray,
        width: Int,
        height: Int,
        params: ColorGradeParams,
        grainSeed: Float = 1.0f,
        stabilizer: StabilizerFrame? = null
    ) {
        if (programId == 0) return

        GLES20.glUseProgram(programId)

        val textureTarget = if (isExternalOes) {
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        } else {
            GLES20.GL_TEXTURE_2D
        }

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(textureTarget, textureId)
        GLES20.glUniform1i(uTextureLoc, 0)
        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        if (stabilizer != null) {
            stabMatrix[0] = stabilizer.m00
            stabMatrix[1] = stabilizer.m10
            stabMatrix[2] = stabilizer.m01
            stabMatrix[3] = stabilizer.m11
            GLES20.glUniformMatrix2fv(uStabMatLoc, 1, false, stabMatrix, 0)
            GLES20.glUniform2f(uStabOffsetLoc, stabilizer.offsetS, stabilizer.offsetT)
        } else {
            GLES20.glUniformMatrix2fv(uStabMatLoc, 1, false, IDENTITY_2X2, 0)
            GLES20.glUniform2f(uStabOffsetLoc, 0f, 0f)
        }

        val safeW = width.coerceAtLeast(1).toFloat()
        val safeH = height.coerceAtLeast(1).toFloat()
        GLES20.glUniform2f(uTexelSizeLoc, 1f / safeW, 1f / safeH)

        GLES20.glUniform1f(uExposureLoc, params.exposure)
        GLES20.glUniform1f(uContrastLoc, params.contrast)
        GLES20.glUniform1f(uHighlightsLoc, params.highlights)
        GLES20.glUniform1f(uShadowsLoc, params.shadows)
        GLES20.glUniform1f(uTemperatureLoc, params.temperature)
        GLES20.glUniform1f(uTintLoc, params.tint)
        GLES20.glUniform1f(uSaturationLoc, params.saturation)
        GLES20.glUniform1f(uSharpnessLoc, params.sharpness)
        GLES20.glUniform1f(uGrainLoc, params.grain)
        GLES20.glUniform1f(uVignetteLoc, params.vignette)
        GLES20.glUniform1f(uFadeLoc, params.fade)
        GLES20.glUniform3f(uShadowTintLoc, params.shadowTintR, params.shadowTintG, params.shadowTintB)
        GLES20.glUniform3f(
            uHighlightTintLoc,
            params.highlightTintR,
            params.highlightTintG,
            params.highlightTintB
        )
        GLES20.glUniform1f(uMonochromeLoc, params.monochrome)
        GLES20.glUniform3f(uBwWeightsLoc, params.bwWeightR, params.bwWeightG, params.bwWeightB)
        GLES20.glUniform1f(uGrainSeedLoc, grainSeed)

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        texCoordBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aTexCoordLoc)
        GLES20.glBindTexture(textureTarget, 0)
        GLES20.glUseProgram(0)
    }

    fun release() {
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
    }

    companion object {
        private const val TAG = "GlColorGradeProgram"

        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )

        private val QUAD_TEX_COORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        private val IDENTITY_2X2 = floatArrayOf(1f, 0f, 0f, 1f)

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uTexMatrix;
            uniform mat2 uStabMat;
            uniform vec2 uStabOffset;
            varying vec2 vTexCoord;
            varying vec2 vScreenUv;
            void main() {
                gl_Position = aPosition;
                vec2 base = (uTexMatrix * aTexCoord).xy;
                vTexCoord = uStabMat * (base - vec2(0.5)) + vec2(0.5) + uStabOffset;
                vScreenUv = aTexCoord.xy;
            }
        """

        private fun buildFragmentShader(isExternalOes: Boolean): String {
            val header = if (isExternalOes) {
                """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                uniform samplerExternalOES uTexture;
                """.trimIndent()
            } else {
                """
                precision highp float;
                uniform sampler2D uTexture;
                """.trimIndent()
            }

            return """
                $header
                varying vec2 vTexCoord;
                varying vec2 vScreenUv;

                uniform vec2 uTexelSize;
                uniform float uExposure;
                uniform float uContrast;
                uniform float uHighlights;
                uniform float uShadows;
                uniform float uTemperature;
                uniform float uTint;
                uniform float uSaturation;
                uniform float uSharpness;
                uniform float uGrain;
                uniform float uVignette;
                uniform float uFade;
                uniform vec3 uShadowTint;
                uniform vec3 uHighlightTint;
                uniform float uMonochrome;
                uniform vec3 uBwWeights;
                uniform float uGrainSeed;

                float hash12(vec2 p) {
                    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                    p3 += dot(p3, p3.yzx + 33.33);
                    return fract((p3.x + p3.y) * p3.z);
                }

                void main() {
                    vec4 baseSample = texture2D(uTexture, vTexCoord);
                    vec3 color = baseSample.rgb;

                    // 1. Optical unsharp mask (micro-contrast & sharpness)
                    if (uSharpness > 0.005) {
                        vec3 blur = (
                            texture2D(uTexture, vTexCoord + vec2(uTexelSize.x, 0.0)).rgb +
                            texture2D(uTexture, vTexCoord - vec2(uTexelSize.x, 0.0)).rgb +
                            texture2D(uTexture, vTexCoord + vec2(0.0, uTexelSize.y)).rgb +
                            texture2D(uTexture, vTexCoord - vec2(0.0, uTexelSize.y)).rgb
                        ) * 0.25;
                        color = clamp(color + (color - blur) * (uSharpness * 1.15), 0.0, 1.0);
                    }

                    // 2. Exposure in photographic EV stops
                    if (abs(uExposure) > 0.001) {
                        color *= exp2(uExposure);
                    }

                    // 3. White Balance: Temperature & Tint
                    if (abs(uTemperature) > 0.001 || abs(uTint) > 0.001) {
                        color.r *= (1.0 + uTemperature * 0.18 + uTint * 0.07);
                        color.g *= (1.0 - uTint * 0.12);
                        color.b *= (1.0 - uTemperature * 0.18 + uTint * 0.07);
                    }
                    color = clamp(color, 0.0, 1.5);

                    // 4. Highlights & Shadows luminance-masked recovery
                    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
                    if (abs(uHighlights) > 0.001) {
                        float hiMask = smoothstep(0.45, 1.0, luma);
                        color += color * (uHighlights * 0.42 * hiMask);
                    }
                    if (abs(uShadows) > 0.001) {
                        float shMask = 1.0 - smoothstep(0.0, 0.55, luma);
                        color += (uShadows * 0.34 * shMask) * (1.0 - color * 0.5);
                    }
                    color = clamp(color, 0.0, 1.0);

                    // 5. Filmic contrast around mid-gray
                    if (abs(uContrast) > 0.001) {
                        float c = 1.0 + uContrast * 0.65;
                        color = (color - 0.5) * c + 0.5;
                        // Soft shoulder & toe compression to emulate optical film roll-off
                        vec3 sCurve = color * color * (3.0 - 2.0 * color);
                        color = mix(color, sCurve, clamp(uContrast * 0.35, 0.0, 0.35));
                    }
                    color = clamp(color, 0.0, 1.0);

                    // 6. Analog black-point fade / lift
                    if (uFade > 0.001) {
                        color = color * (1.0 - uFade) + vec3(uFade * 0.85);
                    }

                    // 7. Split toning (shadows + highlights)
                    float toneLuma = dot(color, vec3(0.2126, 0.7152, 0.0722));
                    float shadowWeight = (1.0 - toneLuma) * (1.0 - toneLuma);
                    float highlightWeight = toneLuma * toneLuma;
                    color += uShadowTint * shadowWeight + uHighlightTint * highlightWeight;
                    color = clamp(color, 0.0, 1.0);

                    // 8. Saturation & monochrome channel mixer
                    float gray = dot(color, vec3(0.2126, 0.7152, 0.0722));
                    if (abs(uSaturation) > 0.001) {
                        color = mix(vec3(gray), color, 1.0 + uSaturation);
                    }
                    if (uMonochrome > 0.001) {
                        float bw = dot(clamp(color, 0.0, 1.0), uBwWeights);
                        color = mix(color, vec3(bw), uMonochrome);
                    }
                    color = clamp(color, 0.0, 1.0);

                    // 9. Midtone-weighted organic silver halide grain
                    if (uGrain > 0.005) {
                        vec2 grainCoord = floor(vScreenUv * vec2(720.0, 960.0)) + vec2(uGrainSeed * 19.7, uGrainSeed * 7.3);
                        float noise = hash12(grainCoord) - 0.5;
                        float midWeight = 1.0 - abs(dot(color, vec3(0.3333)) - 0.5) * 1.4;
                        color += vec3(noise * uGrain * 0.22 * clamp(midWeight, 0.25, 1.0));
                    }

                    // 10. Optical lens vignette
                    if (uVignette > 0.005) {
                        vec2 centered = vScreenUv - vec2(0.5);
                        float distSq = dot(centered, centered);
                        float vig = 1.0 - smoothstep(0.12, 0.68, distSq * (1.0 + uVignette * 0.65));
                        color *= mix(1.0, vig, uVignette * 0.85);
                    }

                    gl_FragColor = vec4(clamp(color, 0.0, 1.0), baseSample.a);
                }
            """.trimIndent()
        }

        private fun createFloatBuffer(coords: FloatArray): FloatBuffer {
            return ByteBuffer.allocateDirect(coords.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(coords)
                    position(0)
                }
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            if (shader == 0) return 0
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                Log.e(TAG, "Shader compile error: ${GLES20.glGetShaderInfoLog(shader)}")
                GLES20.glDeleteShader(shader)
                return 0
            }
            return shader
        }

        private fun createProgram(vertexSource: String, fragmentSource: String): Int {
            val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
            if (vertexShader == 0) return 0
            val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
            if (fragmentShader == 0) {
                GLES20.glDeleteShader(vertexShader)
                return 0
            }
            val program = GLES20.glCreateProgram()
            if (program == 0) {
                GLES20.glDeleteShader(vertexShader)
                GLES20.glDeleteShader(fragmentShader)
                return 0
            }
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            GLES20.glLinkProgram(program)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            GLES20.glDeleteShader(vertexShader)
            GLES20.glDeleteShader(fragmentShader)
            if (linkStatus[0] == 0) {
                Log.e(TAG, "Program link error: ${GLES20.glGetProgramInfoLog(program)}")
                GLES20.glDeleteProgram(program)
                return 0
            }
            return program
        }
    }
}
