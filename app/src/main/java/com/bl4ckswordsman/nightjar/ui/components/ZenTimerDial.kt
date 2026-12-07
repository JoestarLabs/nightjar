package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import com.bl4ckswordsman.nightjar.ui.effects.EffectsQuality
import com.bl4ckswordsman.nightjar.ui.feedback.DialDetent
import com.bl4ckswordsman.nightjar.ui.feedback.HapticEvent
import com.bl4ckswordsman.nightjar.ui.feedback.NightjarHaptics
import com.bl4ckswordsman.nightjar.ui.feedback.detentCrossed
import com.bl4ckswordsman.nightjar.ui.feedback.rememberNightjarHaptics
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val TICK_ANGLES = listOf(0f, 90f, 180f, 270f)
private val TICK_RADIANS = TICK_ANGLES.map { Math.toRadians((it - 90.0)) }

private enum class DialPhase {
    Idle,
    Filling,
    Waving,
    Calming,
    Drained,
    Regrowing,
}

/**
 * Circular timer dial with spring-physics drag interaction, smooth fill-to-wave start
 * transition, and context-aware exit animations.
 *
 * The dial maps a full 360° rotation to [maxSeconds] of duration.
 * Dragging the handle emits tactile minute/quarter detents and snaps on release.
 *
 * @param selectedSeconds Duration in seconds selected while idle.
 * @param runningSeconds Remaining duration in seconds while timer is active, or null when idle.
 * @param onSecondsChanged Invoked when the user drags the dial handle to select duration.
 * @param maxSeconds Maximum duration represented by a full 360° rotation (defaults to 7200s / 2 hours).
 * @param runningTotalSeconds Total duration in seconds of the running timer.
 * @param startedAtMillis Epoch-ms when the active timer started, enabling smooth continuous sweep.
 * @param onDialClicked Invoked when tapping the dial face while idle.
 * @param size Desired diameter of the dial before accessibility scaling.
 * @param contentDesc Accessibility description for the dial.
 * @param isFinishing True when the countdown reached zero and the lock action is triggering.
 * @param commitmentMode True when commitment mode is enabled (heavier, non-overshooting start).
 * @param effectsQuality Adaptive effects quality tier governing reduced-motion behavior.
 * @param exitHint How the most recent active timer ended ([DialExit.Stop], [DialExit.EmergencyUnlock], [DialExit.Finish]).
 * @param haptics Semantic haptic emitter for drag detents and wave engagement.
 * @param modifier Modifier applied to the dial container.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZenTimerDial(
    selectedSeconds: Long,
    runningSeconds: Long?,
    onSecondsChanged: (Long) -> Unit,
    modifier: Modifier = Modifier,
    maxSeconds: Long = 7_200L,
    runningTotalSeconds: Long? = null,
    startedAtMillis: Long? = null,
    onDialClicked: (() -> Unit)? = null,
    size: Dp = 280.dp,
    contentDesc: String = "",
    isFinishing: Boolean = false,
    commitmentMode: Boolean = false,
    effectsQuality: EffectsQuality = EffectsQuality.FULL,
    exitHint: DialExit = DialExit.Stop,
    haptics: NightjarHaptics = rememberNightjarHaptics(),
    currentTimeMillis: () -> Long = { System.currentTimeMillis() },
) {
    val scope = rememberCoroutineScope()
    val currentOnSecondsChanged by rememberUpdatedState(onSecondsChanged)
    val currentSelectedSeconds by rememberUpdatedState(selectedSeconds)
    val currentCommitmentMode by rememberUpdatedState(commitmentMode)
    val currentEffectsQuality by rememberUpdatedState(effectsQuality)
    val currentExitHint by rememberUpdatedState(exitHint)

    // Wall-clock remaining seconds for the centre text — uses the same ceiling rounding
    // as LockTimerService and SunsetOverlayCommon so all displays tick in unison.
    val displaySecondsState = remember { mutableLongStateOf(runningSeconds ?: selectedSeconds) }

    val total = runningTotalSeconds ?: selectedSeconds.takeIf { it > 0L } ?: maxSeconds
    val displaySeconds = if (runningSeconds != null && startedAtMillis != null) {
        displaySecondsState.longValue
    } else {
        runningSeconds ?: selectedSeconds
    }

    val idleTargetAngle = (selectedSeconds.toFloat() / maxSeconds.toFloat()) * 360f
    val targetAngle = if (runningSeconds != null) {
        if (total == 0L) 0f
        else (runningSeconds.toFloat() / total.toFloat()) * 360f
    } else {
        idleTargetAngle
    }

    val isRunning = runningSeconds != null

    val sweepAnim = remember { Animatable(targetAngle) }
    val continuousSweep = remember { mutableFloatStateOf(targetAngle) }

    var phase by remember {
        mutableStateOf(
            when {
                isFinishing -> DialPhase.Drained
                isRunning -> DialPhase.Waving
                else -> DialPhase.Idle
            }
        )
    }
    val fillFraction = remember { Animatable(if (isRunning) 1f else 0f) }
    val waveAmplitude = remember { Animatable(if (isRunning) 1f else 0f) }
    var fillStartAngle by remember { mutableFloatStateOf(idleTargetAngle) }

    val motionScheme = MaterialTheme.motionScheme
    fun spatialSpec(plan: DialMotionPlan): FiniteAnimationSpec<Float> {
        val base = when (plan.spatialTempo) {
            MotionTempo.Fast -> motionScheme.fastSpatialSpec<Float>()
            MotionTempo.Default -> motionScheme.defaultSpatialSpec<Float>()
            MotionTempo.Slow -> motionScheme.slowSpatialSpec<Float>()
        }
        if (plan.allowOvershoot) return base
        val stiffness = when (plan.spatialTempo) {
            MotionTempo.Fast -> Spring.StiffnessHigh
            MotionTempo.Default -> Spring.StiffnessMedium
            MotionTempo.Slow -> Spring.StiffnessLow
        }
        return spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = stiffness)
    }

    fun effectsSpec(plan: DialMotionPlan): FiniteAnimationSpec<Float> = when (plan.effectsTempo) {
        MotionTempo.Fast -> motionScheme.fastEffectsSpec()
        MotionTempo.Default -> motionScheme.defaultEffectsSpec()
        MotionTempo.Slow -> motionScheme.slowEffectsSpec()
    }

    // Wall-clock-accurate sweep: updated every vsync frame while the timer runs.
    LaunchedEffect(startedAtMillis, total, isRunning) {
        if (isRunning) {
            continuousSweep.floatValue = targetAngle
        }
        if (startedAtMillis == null || !isRunning || total <= 0L) return@LaunchedEffect
        while (true) {
            withFrameMillis {
                val elapsed = (currentTimeMillis() - startedAtMillis).coerceAtLeast(0L)
                val fraction = (elapsed.toFloat() / (total * 1_000f)).coerceIn(0f, 1f)
                val remaining = 1f - fraction
                continuousSweep.floatValue = remaining * 360f
                displaySecondsState.longValue = computeDisplayRemainingSeconds(total, elapsed)
            }
            if (continuousSweep.floatValue <= 0f) break
        }
    }

    // Idle preset / duration-picker transitions (only when Idle so it never fights active transitions).
    LaunchedEffect(idleTargetAngle, isRunning, isFinishing, phase) {
        if (!isRunning && !isFinishing && phase == DialPhase.Idle) {
            sweepAnim.animateTo(
                targetValue = idleTargetAngle,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                )
            )
        }
    }

    // Lifecycle transition state machine: Idle -> Filling -> Waving -> Calming/Drained -> Regrowing -> Idle.
    LaunchedEffect(isRunning, isFinishing) {
        when {
            isRunning -> {
                if (phase == DialPhase.Waving || phase == DialPhase.Filling) {
                    return@LaunchedEffect
                }
                val plan = resolveStartMotion(
                    commitment = currentCommitmentMode,
                    quality = currentEffectsQuality,
                )
                if (plan.snap) {
                    fillFraction.snapTo(1f)
                    waveAmplitude.snapTo(1f)
                    phase = DialPhase.Waving
                } else {
                    fillStartAngle = sweepAnim.value
                    fillFraction.snapTo(0f)
                    waveAmplitude.snapTo(0f)
                    phase = DialPhase.Filling
                    fillFraction.animateTo(1f, animationSpec = spatialSpec(plan))
                    phase = DialPhase.Waving
                    haptics.perform(
                        if (currentCommitmentMode) HapticEvent.WaveEngagedCommitted
                        else HapticEvent.WaveEngaged
                    )
                    waveAmplitude.animateTo(1f, animationSpec = effectsSpec(plan))
                }
            }

            isFinishing -> {
                phase = DialPhase.Drained
                waveAmplitude.snapTo(0f)
                fillFraction.snapTo(0f)
                sweepAnim.snapTo(0f)
            }

            else -> {
                val returnAngle = (currentSelectedSeconds.toFloat() / maxSeconds.toFloat()) * 360f
                when (phase) {
                    DialPhase.Idle -> Unit

                    DialPhase.Drained -> {
                        val plan = resolveExitMotion(DialExit.Finish, currentEffectsQuality)
                        sweepAnim.snapTo(0f)
                        fillFraction.snapTo(0f)
                        waveAmplitude.snapTo(0f)
                        if (plan.snap) {
                            sweepAnim.snapTo(returnAngle)
                            phase = DialPhase.Idle
                        } else {
                            phase = DialPhase.Regrowing
                            sweepAnim.animateTo(returnAngle, animationSpec = spatialSpec(plan))
                            phase = DialPhase.Idle
                        }
                    }

                    DialPhase.Filling -> {
                        val currentAngle = fillSweep(
                            fillStartAngle,
                            continuousSweep.floatValue,
                            fillFraction.value,
                        )
                        val plan = resolveExitMotion(currentExitHint, currentEffectsQuality)
                        sweepAnim.snapTo(currentAngle)
                        waveAmplitude.snapTo(0f)
                        if (plan.snap) {
                            fillFraction.snapTo(0f)
                            sweepAnim.snapTo(returnAngle)
                            phase = DialPhase.Idle
                        } else {
                            phase = DialPhase.Regrowing
                            coroutineScope {
                                launch { fillFraction.animateTo(0f, spatialSpec(plan)) }
                                launch { sweepAnim.animateTo(returnAngle, spatialSpec(plan)) }
                            }
                            phase = DialPhase.Idle
                        }
                    }

                    DialPhase.Waving -> {
                        val liveAngle = continuousSweep.floatValue.coerceIn(0f, 360f)
                        val plan = resolveExitMotion(currentExitHint, currentEffectsQuality)
                        sweepAnim.snapTo(liveAngle)
                        if (plan.snap) {
                            waveAmplitude.snapTo(0f)
                            fillFraction.snapTo(0f)
                            sweepAnim.snapTo(returnAngle)
                            phase = DialPhase.Idle
                        } else if (plan.sequential) {
                            phase = DialPhase.Calming
                            waveAmplitude.animateTo(0f, animationSpec = effectsSpec(plan))
                            fillFraction.snapTo(1f)
                            phase = DialPhase.Regrowing
                            coroutineScope {
                                launch { fillFraction.animateTo(0f, spatialSpec(plan)) }
                                launch { sweepAnim.animateTo(returnAngle, spatialSpec(plan)) }
                            }
                            phase = DialPhase.Idle
                        } else {
                            phase = DialPhase.Calming
                            coroutineScope {
                                launch { waveAmplitude.animateTo(0f, effectsSpec(plan)) }
                                launch { sweepAnim.animateTo(returnAngle, spatialSpec(plan)) }
                            }
                            fillFraction.snapTo(1f)
                            phase = DialPhase.Regrowing
                            fillFraction.animateTo(0f, spatialSpec(plan))
                            phase = DialPhase.Idle
                        }
                    }

                    DialPhase.Calming, DialPhase.Regrowing -> {
                        sweepAnim.snapTo(returnAngle)
                        fillFraction.snapTo(0f)
                        waveAmplitude.snapTo(0f)
                        phase = DialPhase.Idle
                    }
                }
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val dialArcBrush = remember(primary, secondary) {
        Brush.sweepGradient(
            0f to secondary.copy(alpha = 0.6f),
            0.5f to primary,
            1f to primary,
        )
    }

    var dragCenter by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    val strokeWidth by animateDpAsState(
        targetValue = if (isDragging) 26.dp else 20.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "dial_stroke_width"
    )

    val handleRadius by animateDpAsState(
        targetValue = if (isDragging) 18.dp else 12.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "handle_radius"
    )

    val density = LocalDensity.current
    val fontScale = density.fontScale
    val adaptedSize = (size * fontScale.coerceIn(1f, 1.12f)).coerceAtMost(320.dp)

    val wavyStrokeWidth = 16.dp
    val dialRingSize = calculateDialRingSize(adaptedSize, wavyStrokeWidth)

    val remainingFraction: () -> Float = {
        when (phase) {
            DialPhase.Calming -> (sweepAnim.value / 360f).coerceIn(0f, 1f)
            DialPhase.Drained -> 0f
            else -> if (startedAtMillis != null) {
                (continuousSweep.floatValue / 360f).coerceIn(0f, 1f)
            } else {
                calculateRemainingFraction(
                    remainingSeconds = runningSeconds ?: 0L,
                    totalSeconds = total,
                )
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(adaptedSize)
            .semantics { contentDescription = contentDesc }
    ) {
        if (phase == DialPhase.Waving || phase == DialPhase.Calming || phase == DialPhase.Drained) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTickMarks(onSurface)
            }
            WavyProgressRing(
                progress = remainingFraction,
                modifier = Modifier.size(dialRingSize),
                strokeWidth = wavyStrokeWidth,
                wavelength = 32.dp,
                amplitude = { waveAmplitude.value },
                color = primary,
                trackColor = surfaceVariant.copy(alpha = 0.35f),
            )
        } else {
            val dragModifier = if (phase == DialPhase.Idle) {
                Modifier.pointerInput(maxSeconds) {
                    var lastDraggedSeconds = currentSelectedSeconds
                    detectDragGestures(
                        onDragStart = { _ ->
                            dragCenter = Offset(
                                x = this.size.width / 2f,
                                y = this.size.height / 2f
                            )
                            lastDraggedSeconds = currentSelectedSeconds
                            isDragging = true
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val dx = change.position.x - dragCenter.x
                            val dy = change.position.y - dragCenter.y
                            var angle =
                                (atan2(dy, dx) * (180f / Math.PI.toFloat())) + 90f
                            if (angle < 0f) angle += 360f

                            val newSeconds = ((angle / 360f) * maxSeconds).toLong()
                                .coerceIn(0L, maxSeconds)

                            when (detentCrossed(lastDraggedSeconds, newSeconds, maxSeconds)) {
                                DialDetent.Quarter -> haptics.perform(HapticEvent.DialQuarterDetent)
                                DialDetent.Minute -> haptics.perform(HapticEvent.DialMinuteDetent)
                                DialDetent.None -> Unit
                            }
                            lastDraggedSeconds = newSeconds

                            scope.launch {
                                sweepAnim.snapTo(angle)
                            }
                            currentOnSecondsChanged(newSeconds)
                        },
                        onDragEnd = {
                            isDragging = false
                            haptics.perform(HapticEvent.DialRelease)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
            } else {
                Modifier
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(dragModifier)
            ) {
                val t = fillFraction.value.coerceIn(0f, 1f)
                val activeStrokePx = lerpDp(strokeWidth, wavyStrokeWidth, t).toPx()
                val activeHandlePx = handleRadius.toPx() * (1f - t)
                val activeSweep = if (phase == DialPhase.Filling) {
                    fillSweep(fillStartAngle, continuousSweep.floatValue, t)
                } else {
                    sweepAnim.value
                }
                val activeBrush = if (t <= 0.001f) {
                    dialArcBrush
                } else {
                    Brush.sweepGradient(
                        0f to lerpColor(secondary.copy(alpha = 0.6f), primary, t),
                        0.5f to primary,
                        1f to primary,
                    )
                }

                drawDialTrack(surfaceVariant, activeStrokePx)
                drawDialArc(activeSweep, activeBrush, activeStrokePx)
                drawTickMarks(onSurface)
                if (activeHandlePx > 0.5f) {
                    drawDragHandle(activeSweep, primary, onSurface, activeHandlePx)
                }
            }
        }

        val dialClickableModifier = if (!isRunning && !isFinishing && phase == DialPhase.Idle && onDialClicked != null) {
            Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onDialClicked()
            }
        } else Modifier

        // Centre text: HH:MM:SS
        TimerText(
            seconds = displaySeconds,
            isRunning = isRunning,
            modifier = dialClickableModifier.padding(horizontal = 8.dp),
        )
    }
}

// ── Draw helpers ──────────────────────────────────────────────────────────────

/** Draws the inactive circular background track of the dial. */
private fun DrawScope.drawDialTrack(color: Color, strokeWidthPx: Float) {
    drawArc(
        color = color.copy(alpha = 0.35f),
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
        topLeft = Offset(20.dp.toPx(), 20.dp.toPx()),
        size = Size(size.width - 40.dp.toPx(), size.height - 40.dp.toPx()),
    )
}

/** Draws the active swept gradient arc showing selected or running timer duration. */
private fun DrawScope.drawDialArc(
    sweep: Float,
    brush: Brush,
    strokeWidthPx: Float
) {
    if (sweep <= 0f) return
    drawArc(
        brush = brush,
        startAngle = -90f,
        sweepAngle = sweep.coerceIn(0f, 360f),
        useCenter = false,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
        topLeft = Offset(20.dp.toPx(), 20.dp.toPx()),
        size = Size(size.width - 40.dp.toPx(), size.height - 40.dp.toPx()),
    )
}

/** Draws the four cardinal tick marks (12, 3, 6, 9 o'clock) around the dial track. */
private fun DrawScope.drawTickMarks(color: Color) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val radius = size.width / 2f - 20.dp.toPx()

    TICK_RADIANS.forEach { rad ->
        val cosRad = cos(rad).toFloat()
        val sinRad = sin(rad).toFloat()
        val outerX = cx + radius * cosRad
        val outerY = cy + radius * sinRad
        val innerX = cx + (radius - 12.dp.toPx()) * cosRad
        val innerY = cy + (radius - 12.dp.toPx()) * sinRad
        drawLine(
            color = color.copy(alpha = 0.25f),
            start = Offset(innerX, innerY),
            end = Offset(outerX, outerY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Draws the circular draggable thumb handle at the end of the dial arc. */
private fun DrawScope.drawDragHandle(
    sweep: Float,
    primary: Color,
    onSurface: Color,
    handleRadiusPx: Float
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val radius = size.width / 2f - 20.dp.toPx()
    val rad = ((sweep - 90.0) * (Math.PI / 180.0)).toFloat()
    val hx = cx + radius * cos(rad)
    val hy = cy + radius * sin(rad)

    // Shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.15f),
        radius = handleRadiusPx,
        center = Offset(hx + 1.dp.toPx(), hy + 2.dp.toPx()),
    )
    // Handle
    drawCircle(
        color = primary,
        radius = handleRadiusPx,
        center = Offset(hx, hy),
    )
    // Inner dot
    drawCircle(
        color = onSurface.copy(alpha = 0.15f),
        radius = (handleRadiusPx / 3f).coerceAtLeast(2.dp.toPx()),
        center = Offset(hx, hy),
    )
}

/** Preview of [ZenTimerDial] in the idle state with interactive drag. */
@Preview(showBackground = true)
@Composable
private fun ZenTimerDialPreview() {
    NightjarTheme {
        ZenTimerDial(
            selectedSeconds = 1800L,
            runningSeconds = null,
            onSecondsChanged = {},
        )
    }
}

/** Preview of [ZenTimerDial] in the active running state with wavy progress. */
@Preview(showBackground = true)
@Composable
private fun ZenTimerDialRunningPreview() {
    NightjarTheme {
        ZenTimerDial(
            selectedSeconds = 1800L,
            runningSeconds = 1200L,
            runningTotalSeconds = 1800L,
            onSecondsChanged = {},
        )
    }
}

/** Preview of [ZenTimerDial] in commitment mode while running. */
@Preview(showBackground = true)
@Composable
private fun ZenTimerDialCommitmentPreview() {
    NightjarTheme {
        ZenTimerDial(
            selectedSeconds = 1800L,
            runningSeconds = 1500L,
            runningTotalSeconds = 1800L,
            commitmentMode = true,
            onSecondsChanged = {},
        )
    }
}
