package com.example.filter

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import android.view.View
import androidx.annotation.RequiresApi
import com.example.model.ColorGradeParams

/**
 * Hardware-accelerated GPU preview filter powered by Android AGSL [RuntimeShader] and
 * [RenderEffect] on Android 13+ (API 33+).
 *
 * Runs directly inside Android's native GPU RenderThread compositor on [PreviewView]
 * without creating secondary EGL window surfaces (preventing EGL_BAD_ATTRIBUTE driver
 * issues on virtual/emulated GPUs) and without rebinding CameraX use cases.
 */
object AgslPreviewEffect {

    private const val TAG = "AgslPreviewEffect"

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun applyToView(view: View, params: ColorGradeParams) {
        if (params.isNeutral()) {
            view.setRenderEffect(null)
            return
        }
        val width = view.width.coerceAtLeast(1).toFloat()
        val height = view.height.coerceAtLeast(1).toFloat()
        try {
            val shader = RuntimeShader(AGSL_COLOR_GRADE_SHADER)
            shader.setFloatUniform("uResolution", width, height)
            shader.setFloatUniform("uExposure", params.exposure)
            shader.setFloatUniform("uContrast", params.contrast)
            shader.setFloatUniform("uHighlights", params.highlights)
            shader.setFloatUniform("uShadows", params.shadows)
            shader.setFloatUniform("uTemperature", params.temperature)
            shader.setFloatUniform("uTint", params.tint)
            shader.setFloatUniform("uSaturation", params.saturation)
            shader.setFloatUniform("uSharpness", params.sharpness)
            shader.setFloatUniform("uGrain", params.grain)
            shader.setFloatUniform("uVignette", params.vignette)
            shader.setFloatUniform("uFade", params.fade)
            shader.setFloatUniform(
                "uShadowTint",
                params.shadowTintR,
                params.shadowTintG,
                params.shadowTintB
            )
            shader.setFloatUniform(
                "uHighlightTint",
                params.highlightTintR,
                params.highlightTintG,
                params.highlightTintB
            )
            shader.setFloatUniform("uMonochrome", params.monochrome)
            shader.setFloatUniform(
                "uBwWeights",
                params.bwWeightR,
                params.bwWeightG,
                params.bwWeightB
            )

            val effect = RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
            view.setRenderEffect(effect)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to apply AGSL preview effect: ${e.message}", e)
            view.setRenderEffect(null)
        }
    }

    private const val AGSL_COLOR_GRADE_SHADER = """
        uniform shader inputShader;
        uniform float2 uResolution;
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
        uniform float3 uShadowTint;
        uniform float3 uHighlightTint;
        uniform float uMonochrome;
        uniform float3 uBwWeights;

        float hash12(float2 p) {
            float3 p3 = fract(float3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        half4 main(float2 fragCoord) {
            half4 baseSample = inputShader.eval(fragCoord);
            float3 color = float3(baseSample.rgb);
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));

            // 1. Optical unsharp mask
            if (uSharpness > 0.005) {
                float3 blur = (
                    float3(inputShader.eval(fragCoord + float2(1.5, 0.0)).rgb) +
                    float3(inputShader.eval(fragCoord - float2(1.5, 0.0)).rgb) +
                    float3(inputShader.eval(fragCoord + float2(0.0, 1.5)).rgb) +
                    float3(inputShader.eval(fragCoord - float2(0.0, 1.5)).rgb)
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
            float luma = dot(color, float3(0.2126, 0.7152, 0.0722));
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
                float3 sCurve = color * color * (3.0 - 2.0 * color);
                color = mix(color, sCurve, clamp(uContrast * 0.35, 0.0, 0.35));
            }
            color = clamp(color, 0.0, 1.0);

            // 6. Analog black-point fade / lift
            if (uFade > 0.001) {
                color = color * (1.0 - uFade) + float3(uFade * 0.85);
            }

            // 7. Split toning (shadows + highlights)
            float toneLuma = dot(color, float3(0.2126, 0.7152, 0.0722));
            float shadowWeight = (1.0 - toneLuma) * (1.0 - toneLuma);
            float highlightWeight = toneLuma * toneLuma;
            color += uShadowTint * shadowWeight + uHighlightTint * highlightWeight;
            color = clamp(color, 0.0, 1.0);

            // 8. Saturation & monochrome channel mixer
            float gray = dot(color, float3(0.2126, 0.7152, 0.0722));
            if (abs(uSaturation) > 0.001) {
                color = mix(float3(gray), color, 1.0 + uSaturation);
            }
            if (uMonochrome > 0.001) {
                float bw = dot(clamp(color, 0.0, 1.0), uBwWeights);
                color = mix(color, float3(bw), uMonochrome);
            }
            color = clamp(color, 0.0, 1.0);

            // 9. Midtone-weighted organic silver halide grain
            if (uGrain > 0.005) {
                float2 grainCoord = floor(uv * float2(720.0, 960.0));
                float noise = hash12(grainCoord) - 0.5;
                float midWeight = 1.0 - abs(dot(color, float3(0.3333)) - 0.5) * 1.4;
                color += float3(noise * uGrain * 0.22 * clamp(midWeight, 0.25, 1.0));
            }

            // 10. Optical lens vignette
            if (uVignette > 0.005) {
                float2 centered = uv - float2(0.5, 0.5);
                float distSq = dot(centered, centered);
                float vig = 1.0 - smoothstep(0.12, 0.68, distSq * (1.0 + uVignette * 0.65));
                color *= mix(1.0, vig, uVignette * 0.85);
            }

            return half4(half3(clamp(color, 0.0, 1.0)), baseSample.a);
        }
    """
}
