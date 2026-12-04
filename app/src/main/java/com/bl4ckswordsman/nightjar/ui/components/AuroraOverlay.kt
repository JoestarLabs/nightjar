package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import com.bl4ckswordsman.nightjar.ui.components.aurora.AuroraDynamics
import com.bl4ckswordsman.nightjar.ui.components.aurora.auroraBreakup
import com.bl4ckswordsman.nightjar.ui.components.aurora.auroraColorSat
import com.bl4ckswordsman.nightjar.ui.components.aurora.auroraCorona
import com.bl4ckswordsman.nightjar.ui.components.aurora.auroraEdgeY
import com.bl4ckswordsman.nightjar.ui.components.aurora.auroraIntensity
import com.bl4ckswordsman.nightjar.ui.components.aurora.auroraSkyDepth
import com.bl4ckswordsman.nightjar.ui.components.aurora.rememberAuroraShaderHolder
import com.bl4ckswordsman.nightjar.ui.effects.EffectsQuality
import com.bl4ckswordsman.nightjar.ui.effects.EffectsQualityController
import com.bl4ckswordsman.nightjar.ui.effects.rememberEffectsQualityController
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import kotlin.math.roundToInt

private object AuroraTuning {
    const val SCALE_FULL = 0.50f
    const val SCALE_REDUCED = 0.33f
    const val REDUCED_FRAME_INTERVAL_NS = 16_000_000L // ~60 fps cap on 120 Hz displays

    const val WATCHDOG_FRAME_MS = 25f
    const val WATCHDOG_SUSTAINED_SEC = 1.5f

    // Natural aurora borealis palette
    val MILKY = Color(0xFFC2D6DB)
    val GREEN = Color(0xFF2EFF9E)
    val CRIMSON = Color(0xFFE03A6E)
    val VIOLET = Color(0xFFB35CFF)
    val SKY_TOP = Color(0xFF040918)
    val SKY_BOTTOM = Color(0xFF0B1733)
    val TEXT_OUTLINE = Color(0xFF061024).copy(alpha = 0.90f)
}

/**
 * Fullscreen, accelerometer-reactive Aurora Borealis sunset warning animation overlay.
 *
 * Renders a darkening night sky, twinkling stars, and layered natural-color aurora curtains
 * in a single reduced-resolution AGSL shader pass, with spring depth parallax, gravity-aligned
 * ray lean, shake-triggered substorm flares, and adaptive [effectsController] quality tiering.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AuroraOverlay(
    remainingSeconds: Long,
    totalSeconds: Long,
    gravityAngleRad: () -> Float,
    modifier: Modifier = Modifier,
    rawAccelX: () -> Float = { 0f },
    rawAccelY: () -> Float = { 9.8f },
    linearAccelX: () -> Float = { 0f },
    linearAccelY: () -> Float = { 0f },
    startedAtMillis: Long? = null,
    effectsController: EffectsQualityController = rememberEffectsQualityController(),
) {
    val quality = effectsController.quality
    val isMinimal = quality == EffectsQuality.MINIMAL
    val isFull = quality == EffectsQuality.FULL

    val countdown = rememberSunsetCountdownState(remainingSeconds, totalSeconds, startedAtMillis)
    val shownRemaining = if (startedAtMillis != null) countdown.displayRemaining.longValue else remainingSeconds

    val dynamics = remember { AuroraDynamics() }
    val shaderHolder = rememberAuroraShaderHolder(quality = quality)
    val frameTick = remember { mutableLongStateOf(0L) }

    LaunchedEffect(quality, dynamics) {
        if (isMinimal) {
            dynamics.reset()
            return@LaunchedEffect
        }
        var lastNanos = 0L
        var lastDrawNanos = 0L
        var lastProgress = countdown.progress.floatValue
        var emaFrameMs = 16.6f
        var overrunSec = 0f

        while (true) {
            withFrameNanos { frameNanos ->
                val rawDtSec = if (lastNanos == 0L) {
                    1f / 60f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceAtLeast(0.001f)
                }
                lastNanos = frameNanos

                val progress = countdown.progress.floatValue
                if (progress + 0.1f < lastProgress) {
                    // Preview loop restarted from 1 -> 0
                    dynamics.reset()
                }
                lastProgress = progress

                dynamics.step(
                    dtSec = rawDtSec,
                    progress = progress,
                    rawAx = rawAccelX(),
                    rawAy = rawAccelY(),
                    gravityAngleRad = gravityAngleRad(),
                    linAx = linearAccelX(),
                    linAy = linearAccelY(),
                )

                if (isFull) {
                    val dtMs = rawDtSec * 1000f
                    emaFrameMs = emaFrameMs * 0.9f + dtMs * 0.1f
                    if (emaFrameMs > AuroraTuning.WATCHDOG_FRAME_MS) {
                        overrunSec += rawDtSec
                        if (overrunSec >= AuroraTuning.WATCHDOG_SUSTAINED_SEC) {
                            effectsController.reportFrameBudgetExceeded()
                        }
                    } else {
                        overrunSec = 0f
                    }
                    frameTick.longValue++
                } else {
                    // REDUCED tier: cap redraws to ~60 fps on high-refresh displays
                    if (lastDrawNanos == 0L || frameNanos - lastDrawNanos >= AuroraTuning.REDUCED_FRAME_INTERVAL_NS) {
                        lastDrawNanos = frameNanos
                        frameTick.longValue++
                    }
                }
            }
        }
    }

    val motionScheme = MaterialTheme.motionScheme
    val textFastSpatial = motionScheme.fastSpatialSpec<Float>()
    val textDefaultSpatial = motionScheme.defaultSpatialSpec<Float>()

    Box(modifier = modifier.fillMaxSize()) {
        if (!isMinimal && shaderHolder != null) {
            val renderScale = if (isFull) AuroraTuning.SCALE_FULL else AuroraTuning.SCALE_REDUCED
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .layout { measurable, constraints ->
                        val w = constraints.maxWidth
                        val h = constraints.maxHeight
                        if (w <= 0 || h <= 0) {
                            val placeable = measurable.measure(constraints)
                            return@layout layout(placeable.width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                        val scaledW = (w * renderScale).roundToInt().coerceAtLeast(1)
                        val scaledH = (h * renderScale).roundToInt().coerceAtLeast(1)
                        val placeable = measurable.measure(Constraints.fixed(scaledW, scaledH))
                        layout(w, h) {
                            placeable.placeWithLayer(0, 0) {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = w.toFloat() / scaledW.toFloat()
                                scaleY = h.toFloat() / scaledH.toFloat()
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                        }
                    }
                    .drawBehind {
                        frameTick.longValue
                        val progress = countdown.progress.floatValue
                        shaderHolder.applyUniforms(
                            widthPx = size.width,
                            heightPx = size.height,
                            time = dynamics.time,
                            progress = progress,
                            intensity = auroraIntensity(progress, dynamics.substorm),
                            substorm = dynamics.substorm,
                            lean = dynamics.lean,
                            edgeY = auroraEdgeY(progress),
                            windDrift = dynamics.windDrift,
                            parallaxX = dynamics.parallaxX,
                            parallaxY = dynamics.parallaxY,
                            colorSat = auroraColorSat(progress),
                            breakup = auroraBreakup(progress),
                            corona = auroraCorona(progress, dynamics.substorm),
                            skyDepth = auroraSkyDepth(progress),
                            milky = AuroraTuning.MILKY,
                            green = AuroraTuning.GREEN,
                            crimson = AuroraTuning.CRIMSON,
                            violet = AuroraTuning.VIOLET,
                            skyTop = AuroraTuning.SKY_TOP,
                            skyBottom = AuroraTuning.SKY_BOTTOM,
                        )
                        drawRect(brush = shaderHolder.brush)
                    },
            )
        } else {
            // MINIMAL accessibility/thermal fallback or shader-unavailable fallback:
            // static progress-driven gradient bands with zero time-based motion.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val progress = countdown.progress.floatValue
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AuroraTuning.SKY_TOP.copy(alpha = 0.85f * progress),
                            AuroraTuning.SKY_BOTTOM.copy(alpha = 0.45f * progress),
                        ),
                    ),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to AuroraTuning.CRIMSON.copy(alpha = 0.30f * progress),
                            0.35f to AuroraTuning.GREEN.copy(alpha = 0.55f * progress),
                            0.65f to AuroraTuning.VIOLET.copy(alpha = 0.25f * progress),
                            1.0f to Color.Transparent,
                        ),
                    ),
                )
            }
        }

        SunsetCountdownOverlayText(
            shownRemaining = shownRemaining,
            outlineColor = AuroraTuning.TEXT_OUTLINE,
            expandSpec = textFastSpatial,
            settleSpec = textDefaultSpatial,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun AuroraOverlayPreview() {
    NightjarTheme {
        AuroraOverlay(
            remainingSeconds = 12L,
            totalSeconds = 30L,
            gravityAngleRad = { 0f },
        )
    }
}
