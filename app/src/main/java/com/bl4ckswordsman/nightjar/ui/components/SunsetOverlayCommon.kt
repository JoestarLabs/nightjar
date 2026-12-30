package com.bl4ckswordsman.nightjar.ui.components

import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bl4ckswordsman.nightjar.BuildConfig
import com.bl4ckswordsman.nightjar.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val OVERLAY_VSYNC_STALL_THRESHOLD_MS = 250L
internal const val OVERLAY_FALLBACK_FRAME_INTERVAL_MS = 33L
internal const val OVERLAY_DEBUG_TAG = "NightjarOverlay"

/**
 * Snapshot of wall-clock sunset overlay progress, ceiling-rounded remaining seconds,
 * and relative elapsed seconds.
 */
internal data class SunsetCountdownSnapshot(
    val progress: Float,
    val displayRemaining: Long,
    val elapsedSeconds: Float,
)

/**
 * State holders for wall-clock sunset overlay progress and remaining seconds.
 * Reading [progress] and [elapsedSeconds] inside draw/graphicsLayer scopes avoids
 * recomposing the entire overlay tree at 60–120fps.
 */
@Stable
internal class SunsetCountdownState(
    val progress: FloatState,
    val displayRemaining: LongState,
    val elapsedSeconds: FloatState,
)

internal fun computeFallbackOverlayProgress(remainingSeconds: Long, totalSeconds: Long): Float =
    if (totalSeconds > 0L) ((totalSeconds - remainingSeconds).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    else 1f

/**
 * Computes relative elapsed seconds from [anchorMs] without losing Float32 precision on epoch timestamps.
 */
internal fun computeRelativeElapsedSeconds(nowMs: Long, anchorMs: Long): Float =
    (nowMs - anchorMs).coerceAtLeast(0L) / 1_000f

/**
 * Computes ceiling-rounded remaining seconds from [totalSeconds] and [elapsedMs] so the
 * in-app dial, sunset overlay, and service expiry tick in unison (`1..1000ms -> 1s`, `0ms -> 0s`).
 */
internal fun computeDisplayRemainingSeconds(totalSeconds: Long, elapsedMs: Long): Long {
    val remainingMs = (totalSeconds * 1_000L - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    return if (remainingMs == 0L) 0L else (remainingMs + 999L) / 1_000L
}

/**
 * Computes a synchronized [SunsetCountdownSnapshot] for [nowMs] given [startedAtMillis] and [totalSeconds].
 */
internal fun computeCountdownSnapshot(
    nowMs: Long,
    startedAtMillis: Long,
    totalSeconds: Long,
): SunsetCountdownSnapshot {
    val elapsedMs = (nowMs - startedAtMillis).coerceAtLeast(0L)
    val progress = if (totalSeconds > 0L) {
        (elapsedMs.toFloat() / (totalSeconds * 1_000f)).coerceIn(0f, 1f)
    } else {
        1f
    }
    return SunsetCountdownSnapshot(
        progress = progress,
        displayRemaining = computeDisplayRemainingSeconds(totalSeconds, elapsedMs),
        elapsedSeconds = elapsedMs / 1_000f,
    )
}

/**
 * Applies the latest service-reported remaining-seconds limit to [snapshot] so wall-clock
 * adjustments cannot make the countdown move backward or disagree with `LockTimerService`.
 */
internal fun applyServiceCountdownLimit(
    snapshot: SunsetCountdownSnapshot,
    serviceRemainingLimit: Long,
    totalSeconds: Long,
): SunsetCountdownSnapshot {
    if (serviceRemainingLimit == Long.MAX_VALUE || totalSeconds <= 0L) return snapshot
    val clampedRemaining = serviceRemainingLimit.coerceAtLeast(0L)
    val floorProgress = computeFallbackOverlayProgress(clampedRemaining, totalSeconds)
    return snapshot.copy(
        progress = maxOf(snapshot.progress, floorProgress),
        displayRemaining = minOf(snapshot.displayRemaining, clampedRemaining),
    )
}

/**
 * Clamps [snapshot] against the highest progress and lowest remaining seconds already shown
 * for the current countdown so backward wall-clock adjustments cannot regress either value
 * or make progress disagree with the retained remaining seconds.
 */
internal fun applyMonotonicCountdownBounds(
    snapshot: SunsetCountdownSnapshot,
    maxProgress: Float,
    minRemaining: Long,
): SunsetCountdownSnapshot = snapshot.copy(
    progress = maxOf(snapshot.progress, maxProgress),
    displayRemaining = minOf(snapshot.displayRemaining, minRemaining),
)

/**
 * Returns true when no VSync frame has arrived for at least [stallThresholdMs]
 * on a monotonic clock.
 */
internal fun shouldUseFallbackFrame(
    nowMs: Long,
    lastVsyncMs: Long,
    stallThresholdMs: Long = OVERLAY_VSYNC_STALL_THRESHOLD_MS,
): Boolean = (nowMs - lastVsyncMs) >= stallThresholdMs

/**
 * Drives overlay frames from Compose's VSync clock (`withFrameNanos`) while running a sibling
 * watchdog that switches to monotonic-clock fallback ticks (~30 fps) if VSync stalls for at least
 * [stallThresholdMs]. Automatically hands control back to VSync if frames resume.
 *
 * Returning `false` from [onFrame] stops both sibling coroutines cleanly without cancelling the caller.
 */
internal suspend fun runOverlayFrameLoop(
    stallThresholdMs: Long = OVERLAY_VSYNC_STALL_THRESHOLD_MS,
    fallbackIntervalMs: Long = OVERLAY_FALLBACK_FRAME_INTERVAL_MS,
    monotonicClockMs: () -> Long = { SystemClock.elapsedRealtime() },
    nanoClock: () -> Long = { System.nanoTime() },
    onFrame: (frameNanos: Long, isFallback: Boolean) -> Boolean,
) = coroutineScope {
    var lastVsyncMs = monotonicClockMs()
    var active = true
    var vsyncJob: Job? = null
    var watchdogJob: Job? = null

    vsyncJob = launch {
        while (active && isActive) {
            withFrameNanos { frameNanos ->
                lastVsyncMs = monotonicClockMs()
                if (active) {
                    active = onFrame(frameNanos, false)
                    if (!active) {
                        watchdogJob?.cancel()
                    }
                }
            }
        }
        watchdogJob?.cancel()
    }

    watchdogJob = launch {
        var inFallback = false
        while (active && isActive) {
            delay(if (inFallback) fallbackIntervalMs else stallThresholdMs)
            if (!active) break
            if (shouldUseFallbackFrame(monotonicClockMs(), lastVsyncMs, stallThresholdMs)) {
                inFallback = true
                active = onFrame(nanoClock(), true)
                if (!active) {
                    vsyncJob.cancel()
                }
            } else {
                inFallback = false
            }
        }
        vsyncJob.cancel()
    }
}

/**
 * Tracks wall-clock progress and remaining seconds at vsync rate when [startedAtMillis] is provided,
 * recovers via monotonic-clock fallback ticks if VSync stalls, and keeps [remainingSeconds] updates
 * from `LockTimerService` as a monotonic bound across every frame until [startedAtMillis] changes.
 */
@Composable
internal fun rememberSunsetCountdownState(
    remainingSeconds: Long,
    totalSeconds: Long,
    startedAtMillis: Long?,
): SunsetCountdownState {
    val fallbackAnchorMs = remember { System.currentTimeMillis() }
    val anchorMs = startedAtMillis ?: fallbackAnchorMs

    val serviceRemainingLimit = remember(startedAtMillis, totalSeconds) {
        mutableLongStateOf(Long.MAX_VALUE)
    }
    val maxProgress = remember(startedAtMillis, totalSeconds) {
        mutableFloatStateOf(0f)
    }
    val minRemaining = remember(startedAtMillis, totalSeconds) {
        mutableLongStateOf(Long.MAX_VALUE)
    }

    val continuousProgress = remember {
        mutableFloatStateOf(
            if (totalSeconds > 0L && startedAtMillis != null) {
                computeCountdownSnapshot(System.currentTimeMillis(), startedAtMillis, totalSeconds).progress
            } else {
                computeFallbackOverlayProgress(remainingSeconds, totalSeconds)
            }
        )
    }
    val displayRemaining = remember { mutableLongStateOf(remainingSeconds) }
    val elapsedSeconds = remember {
        mutableFloatStateOf(computeRelativeElapsedSeconds(System.currentTimeMillis(), anchorMs))
    }

    LaunchedEffect(startedAtMillis, totalSeconds, remainingSeconds) {
        val clampedRemaining = remainingSeconds.coerceAtLeast(0L)
        if (startedAtMillis == null || totalSeconds <= 0L) {
            continuousProgress.floatValue = computeFallbackOverlayProgress(remainingSeconds, totalSeconds)
            displayRemaining.longValue = clampedRemaining
            elapsedSeconds.floatValue = computeRelativeElapsedSeconds(System.currentTimeMillis(), anchorMs)
        } else {
            val updatedLimit = minOf(serviceRemainingLimit.longValue, clampedRemaining)
            serviceRemainingLimit.longValue = updatedLimit
            val bounded = applyServiceCountdownLimit(
                snapshot = computeCountdownSnapshot(System.currentTimeMillis(), startedAtMillis, totalSeconds),
                serviceRemainingLimit = updatedLimit,
                totalSeconds = totalSeconds,
            )
            val monotonic = applyMonotonicCountdownBounds(
                snapshot = bounded,
                maxProgress = maxProgress.floatValue,
                minRemaining = minRemaining.longValue,
            )
            maxProgress.floatValue = monotonic.progress
            minRemaining.longValue = monotonic.displayRemaining
            elapsedSeconds.floatValue = monotonic.elapsedSeconds
            continuousProgress.floatValue = monotonic.progress
            displayRemaining.longValue = monotonic.displayRemaining
        }
    }

    LaunchedEffect(startedAtMillis, totalSeconds) {
        var vsyncFrames = 0
        var fallbackFrames = 0
        var lastHeartbeatMs = SystemClock.elapsedRealtime()

        fun recordDebugHeartbeat(isFallback: Boolean) {
            if (!BuildConfig.DEBUG) return
            val nowMs = SystemClock.elapsedRealtime()
            if (isFallback) fallbackFrames++ else vsyncFrames++
            if (nowMs - lastHeartbeatMs >= 1_000L) {
                Log.d(
                    OVERLAY_DEBUG_TAG,
                    "heartbeat: vsync=$vsyncFrames fallback=$fallbackFrames " +
                        "progress=${"%.3f".format(continuousProgress.floatValue)} " +
                        "remaining=${displayRemaining.longValue}"
                )
                vsyncFrames = 0
                fallbackFrames = 0
                lastHeartbeatMs = nowMs
            }
        }

        if (startedAtMillis == null || totalSeconds <= 0L) {
            runOverlayFrameLoop { _, isFallback ->
                val now = System.currentTimeMillis()
                elapsedSeconds.floatValue = computeRelativeElapsedSeconds(now, fallbackAnchorMs)
                recordDebugHeartbeat(isFallback)
                true
            }
        } else {
            runOverlayFrameLoop { _, isFallback ->
                val now = System.currentTimeMillis()
                val bounded = applyServiceCountdownLimit(
                    snapshot = computeCountdownSnapshot(now, startedAtMillis, totalSeconds),
                    serviceRemainingLimit = serviceRemainingLimit.longValue,
                    totalSeconds = totalSeconds,
                )
                val monotonic = applyMonotonicCountdownBounds(
                    snapshot = bounded,
                    maxProgress = maxProgress.floatValue,
                    minRemaining = minRemaining.longValue,
                )
                maxProgress.floatValue = monotonic.progress
                minRemaining.longValue = monotonic.displayRemaining
                elapsedSeconds.floatValue = monotonic.elapsedSeconds
                continuousProgress.floatValue = monotonic.progress
                displayRemaining.longValue = monotonic.displayRemaining
                recordDebugHeartbeat(isFallback)
                monotonic.progress < 1f
            }
        }
    }

    return remember {
        SunsetCountdownState(
            progress = continuousProgress,
            displayRemaining = displayRemaining,
            elapsedSeconds = elapsedSeconds,
        )
    }
}

/**
 * Centered countdown number and warning label shared across all sunset warning overlays.
 */
@Composable
internal fun SunsetCountdownOverlayText(
    shownRemaining: Long,
    outlineColor: Color,
    modifier: Modifier = Modifier,
    rotationDegrees: (() -> Float)? = null,
    expandSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessHigh
    ),
    settleSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    ),
) {
    val textScale = remember { Animatable(1f) }
    LaunchedEffect(shownRemaining) {
        textScale.animateTo(targetValue = 1.2f, animationSpec = expandSpec)
        textScale.animateTo(targetValue = 1.0f, animationSpec = settleSpec)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = if (rotationDegrees != null) {
                Modifier.graphicsLayer { rotationZ = rotationDegrees() }
            } else {
                Modifier
            }
        ) {
            OutlinedText(
                text = shownRemaining.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 120.sp,
                    lineHeight = 120.sp
                ),
                outlineColor = outlineColor,
                fillColor = Color.White,
                outlineWidth = 14f,
                modifier = Modifier.graphicsLayer {
                    scaleX = textScale.value
                    scaleY = textScale.value
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedText(
                text = stringResource(R.string.sunset_warning_text),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                outlineColor = outlineColor,
                fillColor = Color.White,
                outlineWidth = 8f
            )
        }
    }
}

/**
 * Appends smooth cubic Bézier segments along [xStart]..[xEnd] sampling [waveY],
 * optionally mirroring the same curve onto [secondaryPath] (e.g. a crest highlight).
 */
internal inline fun buildCubicWaveCurve(
    path: Path,
    xStart: Float,
    xEnd: Float,
    step: Float,
    secondaryPath: Path? = null,
    waveY: (Float) -> Float,
) {
    var currentX = xStart
    while (currentX < xEnd) {
        val nextX = (currentX + step).coerceAtMost(xEnd)
        val midX = (currentX + nextX) / 2f

        val yCurrent = waveY(currentX)
        val yNext = waveY(nextX)
        val yMid = waveY(midX)

        val ctrl1Y = yCurrent + (4f / 3f) * (yMid - (yCurrent + yNext) / 2f)
        val ctrl2Y = yNext + (4f / 3f) * (yMid - (yCurrent + yNext) / 2f)

        val ctrl1X = currentX + (nextX - currentX) / 3f
        val ctrl2X = currentX + 2f * (nextX - currentX) / 3f

        path.cubicTo(ctrl1X, ctrl1Y, ctrl2X, ctrl2Y, nextX, yNext)
        secondaryPath?.cubicTo(ctrl1X, ctrl1Y, ctrl2X, ctrl2Y, nextX, yNext)
        currentX = nextX
    }
}
