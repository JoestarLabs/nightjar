package com.bl4ckswordsman.nightjar.ui.components.aurora

import android.graphics.RuntimeShader
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.bl4ckswordsman.nightjar.ui.effects.EffectsQuality
import org.intellij.lang.annotations.Language

private const val TAG = "AuroraShader"

/**
 * Generates the single-pass AGSL Aurora Borealis shader with compile-time [octaves] and [layers]
 * bounds so the GPU compiler can unroll loops with zero per-pixel branching.
 */
@Language("AGSL")
internal fun buildAuroraAgsl(octaves: Int, layers: Int): String = """
    uniform float2 uResolution;
    uniform float uTime;
    uniform float uProgress;
    uniform float uIntensity;
    uniform float uSubstorm;
    uniform float uLean;
    uniform float uEdgeY;
    uniform float uWindDrift;
    uniform float2 uParallax;
    uniform float4 uStage; // (colorSat, breakup, corona, skyDepth)
    uniform half3 uMilky;
    uniform half3 uGreen;
    uniform half3 uCrimson;
    uniform half3 uViolet;
    uniform half3 uSkyTop;
    uniform half3 uSkyBottom;

    float hash21(float2 p) {
        p = fract(p * float2(123.34, 456.21));
        p += dot(p, p + 45.32);
        return fract(p.x * p.y);
    }

    // Smooth, grid-free multi-harmonic ribbon fold (C-infinity smooth across all GPUs)
    float auroraFold(float x, float t) {
        float w = 0.0;
        float amp = 0.5;
        float freq = 1.0;
        float phase = t;
        for (int k = 0; k < $octaves; k++) {
            w += amp * sin(x * freq + phase + 0.55 * sin(x * freq * 0.63 - phase * 0.72));
            freq *= 2.07;
            phase = phase * 1.37 + 1.9;
            amp *= 0.52;
        }
        return w;
    }

    // Smooth, grid-free vertical ray striations
    float auroraRays(float x, float t, float fold) {
        float u = x * 18.0 + fold * 2.8;
        float r1 = 0.5 + 0.5 * sin(u + t * 1.15);
        float r2 = 0.5 + 0.5 * sin(u * 1.73 - t * 0.85 + 2.1);
        float r3 = 0.5 + 0.5 * sin(u * 2.89 + t * 1.45 + 4.3);
        float combined = r1 * 0.50 + r2 * 0.32 + r3 * 0.18;
        return 0.42 + 0.58 * combined * combined;
    }

    half4 main(float2 frag) {
        float resX = max(uResolution.x, 1.0);
        float resY = max(uResolution.y, 1.0);
        float2 uv = frag / resY;
        float skyT = clamp(frag.y / resY, 0.0, 1.0);
        float aspect = resX / resY;
        float xNorm = uv.x - 0.5 * aspect;

        float colorSat = uStage.x;
        float breakup = uStage.y;
        float coronaW = uStage.z;
        float skyDepth = uStage.w;

        // 1. Darkening night sky gradient
        half3 skyCol = mix(uSkyTop, uSkyBottom, half(skyT));
        float skyAlpha = mix(0.85, 0.35, skyT) * skyDepth;

        // 2. Twinkling starfield (0.2x depth parallax)
        float2 starGrid = (uv + uParallax * 0.025) * 34.0;
        float2 cellId = floor(starGrid);
        float2 cellUv = fract(starGrid) - 0.5;
        float starRnd = hash21(cellId);
        float starVisibility = smoothstep(0.08, 0.65, uProgress) * (1.0 - skyT * 0.65);
        half3 starCol = half3(0.0);
        if (starRnd > 0.82) {
            float2 starOffset = float2(hash21(cellId + 11.3), hash21(cellId + 29.7)) - 0.5;
            float dist = length(cellUv - starOffset * 0.55);
            float twinkle = 0.55 + 0.45 * sin(uTime * 2.4 + starRnd * 47.0);
            float glow = smoothstep(0.085, 0.0, dist) * twinkle * starVisibility;
            starCol = half3(0.88, 0.94, 1.0) * half(glow);
        }

        // 3. Layered aurora curtains (Stage 1 quiet horizon arc -> Stage 2-3 lively dancing curtains)
        half3 auroraAccum = half3(0.0);
        float layerDenom = max(float($layers - 1), 1.0);
        float climax = smoothstep(0.65, 1.0, uProgress);
        float arcCurve = 0.065 * (xNorm * xNorm) * (1.0 - breakup * 0.65);

        for (int i = 0; i < $layers; i++) {
            float fi = float(i);
            float depth = 0.45 + 0.55 * (fi / layerDenom);

            float2 q = uv + uParallax * (0.06 * depth);
            q.x += (q.y - 0.25) * uLean;

            float fold = auroraFold(
                q.x * (3.6 + fi * 1.4) + fi * 2.7 + uWindDrift * (0.5 + 0.35 * fi),
                uTime * (0.26 + fi * 0.07) + fi * 1.9
            );
            float foldAmp = mix(0.028, 0.115, breakup);
            float edge = uEdgeY - arcCurve + foldAmp * fold + (fi - 0.5 * layerDenom) * 0.055;
            float d = edge - q.y;

            // Subtle upward perspective convergence + per-column height pulsing
            float qRayX = (q.x - 0.5 * aspect) * (1.0 + max(d, 0.0) * 0.45 * breakup) + 0.5 * aspect;
            float rayMod = auroraRays(
                qRayX + fi * 0.37,
                uTime * (0.75 + fi * 0.15) + fi * 2.0,
                fold
            );
            float rays = mix(0.92, rayMod, breakup);

            // Sharp lower edge, lively vertical ray stretch modulated by ray intensity
            float stretch = mix(mix(12.0, 7.2, breakup), 4.2, climax) * (1.05 - 0.22 * rays * breakup);
            float body = exp(-max(d, 0.0) * stretch) * smoothstep(-0.026, 0.010, d);

            // Sideways-traveling energy pulse along each curtain
            float travelPulse = 0.78 + 0.22 * sin(q.x * 7.5 - uTime * (1.6 + uSubstorm * 2.2) + fi * 2.1 + fold * 2.5);

            // Natural palette: milky horizon arc -> vivid green + pink/violet lower fringe -> crimson top
            float heightNorm = clamp(d * 3.0, 0.0, 1.0);
            half3 vividCol = mix(
                uGreen,
                uCrimson,
                half(smoothstep(0.26, 0.90, heightNorm + climax * 0.28))
            );
            float fringe = exp(-abs(d) * 48.0);
            vividCol = mix(vividCol, uViolet, half(fringe * (0.55 + climax * 0.25)));
            half3 curCol = mix(uMilky, vividCol, half(colorSat));

            // Substorm horizontal flare wave
            float waveX = fract(uTime * 0.42 + fi * 0.31) * 1.4 - 0.2;
            float flareDx = (q.x - waveX) * 3.2;
            float flare = uSubstorm * exp(-(flareDx * flareDx)) * 1.25;

            auroraAccum += curCol * half(body * rays * travelPulse * (0.52 + flare) * uIntensity);
        }

        // 4. Stage 4: Swirling overhead corona (coherent uniform branch: zero cost before climax)
        if (coronaW > 0.001) {
            float2 zenith = float2(0.5 * aspect, 0.24) + uParallax * 0.08;
            float2 rel = uv - zenith;
            float r = length(rel);
            float theta = atan(rel.y, rel.x);

            float swirl = theta + r * 1.15 - uTime * 0.35 + uWindDrift * 0.35;
            float beam1 = 0.5 + 0.5 * sin(swirl * 6.0 + sin(swirl * 2.0 + uTime * 0.8) * 0.5);
            float beam2 = 0.5 + 0.5 * sin(swirl * 11.0 - uTime * 1.1 + 1.7);
            float beams = beam1 * 0.62 + beam2 * 0.38;

            // Hollow magnetic zenith center + soft radial falloff
            float ring = smoothstep(0.02, 0.16, r) * exp(-r * 2.9);
            half3 coronaCol = mix(uGreen, uCrimson, half(smoothstep(0.10, 0.45, r)));

            auroraAccum += coronaCol * half(ring * (0.35 + 0.65 * beams * beams) * coronaW * 0.48);
        }

        // Tone-map accumulated aurora so overlapping curtains stay luminous without clipping harshly
        half3 auroraTone = half3(1.0) - exp(-auroraAccum);
        float auroraAlpha = clamp(max(auroraTone.r, max(auroraTone.g, auroraTone.b)) * 1.15, 0.0, 1.0);

        float outAlpha = clamp(skyAlpha + auroraAlpha * (1.0 - skyAlpha * 0.35), 0.0, 1.0);
        half3 combined = skyCol * half(skyAlpha) + starCol * half(starVisibility) + auroraTone;

        // Triangular dither (+-0.5/255) to eliminate dark gradient banding
        float dither = (hash21(frag) + hash21(frag + float2(13.7, 7.1)) - 1.0) * (0.5 / 255.0);
        combined = clamp(combined + half3(dither), half3(0.0), half3(1.0));

        return half4(combined * half(outAlpha), half(outAlpha));
    }
""".trimIndent()

/**
 * Holds a compiled AGSL aurora [RuntimeShader] and reusable [ShaderBrush], updating uniforms
 * in place with zero per-frame allocations.
 */
internal class AuroraShaderHolder(
    private val shader: RuntimeShader,
) {
    val brush: ShaderBrush = ShaderBrush(shader)

    fun applyUniforms(
        widthPx: Float,
        heightPx: Float,
        time: Float,
        progress: Float,
        intensity: Float,
        substorm: Float,
        lean: Float,
        edgeY: Float,
        windDrift: Float,
        parallaxX: Float,
        parallaxY: Float,
        colorSat: Float,
        breakup: Float,
        corona: Float,
        skyDepth: Float,
        milky: Color,
        green: Color,
        crimson: Color,
        violet: Color,
        skyTop: Color,
        skyBottom: Color,
    ) {
        shader.setFloatUniform("uResolution", widthPx, heightPx)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uProgress", progress)
        shader.setFloatUniform("uIntensity", intensity)
        shader.setFloatUniform("uSubstorm", substorm)
        shader.setFloatUniform("uLean", lean)
        shader.setFloatUniform("uEdgeY", edgeY)
        shader.setFloatUniform("uWindDrift", windDrift)
        shader.setFloatUniform("uParallax", parallaxX, parallaxY)
        shader.setFloatUniform("uStage", colorSat, breakup, corona, skyDepth)
        shader.setFloatUniform("uMilky", milky.red, milky.green, milky.blue)
        shader.setFloatUniform("uGreen", green.red, green.green, green.blue)
        shader.setFloatUniform("uCrimson", crimson.red, crimson.green, crimson.blue)
        shader.setFloatUniform("uViolet", violet.red, violet.green, violet.blue)
        shader.setFloatUniform("uSkyTop", skyTop.red, skyTop.green, skyTop.blue)
        shader.setFloatUniform("uSkyBottom", skyBottom.red, skyBottom.green, skyBottom.blue)
    }
}

@Composable
internal fun rememberAuroraShaderHolder(quality: EffectsQuality): AuroraShaderHolder? {
    return remember(quality) {
        if (quality == EffectsQuality.MINIMAL) return@remember null
        val (octaves, layers) = when (quality) {
            EffectsQuality.FULL -> 3 to 3
            EffectsQuality.REDUCED -> 2 to 2
            EffectsQuality.MINIMAL -> return@remember null
        }
        runCatching {
            AuroraShaderHolder(RuntimeShader(buildAuroraAgsl(octaves = octaves, layers = layers)))
        }.onFailure { error ->
            Log.w(TAG, "AGSL aurora shader unavailable; using minimal fallback rendering", error)
        }.getOrNull()
    }
}
