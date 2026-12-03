package com.bl4ckswordsman.nightjar.ui.components

import com.bl4ckswordsman.nightjar.ui.effects.EffectsQuality

/**
 * Identifies how an active timer ended so [ZenTimerDial] can tailor its exit transition.
 */
enum class DialExit {
    Stop,
    EmergencyUnlock,
    Finish,
}

/**
 * Motion tempo mapped onto [androidx.compose.material3.MaterialTheme.motionScheme].
 */
internal enum class MotionTempo {
    Fast,
    Default,
    Slow,
}

/**
 * Pure policy describing how a dial transition should animate.
 */
internal data class DialMotionPlan(
    val snap: Boolean,
    val spatialTempo: MotionTempo,
    val effectsTempo: MotionTempo,
    val allowOvershoot: Boolean,
    val sequential: Boolean,
)

/**
 * Resolves the start-transition motion plan for [commitment] mode and [quality] tier.
 */
internal fun resolveStartMotion(
    commitment: Boolean,
    quality: EffectsQuality,
): DialMotionPlan = when (quality) {
    EffectsQuality.MINIMAL -> DialMotionPlan(
        snap = true,
        spatialTempo = MotionTempo.Fast,
        effectsTempo = MotionTempo.Fast,
        allowOvershoot = false,
        sequential = true,
    )

    EffectsQuality.REDUCED -> DialMotionPlan(
        snap = false,
        spatialTempo = MotionTempo.Fast,
        effectsTempo = MotionTempo.Fast,
        allowOvershoot = false,
        sequential = true,
    )

    EffectsQuality.FULL -> if (commitment) {
        DialMotionPlan(
            snap = false,
            spatialTempo = MotionTempo.Slow,
            effectsTempo = MotionTempo.Slow,
            allowOvershoot = false,
            sequential = true,
        )
    } else {
        DialMotionPlan(
            snap = false,
            spatialTempo = MotionTempo.Default,
            effectsTempo = MotionTempo.Default,
            allowOvershoot = true,
            sequential = true,
        )
    }
}

/**
 * Resolves the exit-transition motion plan for [exit] path and [quality] tier.
 */
internal fun resolveExitMotion(
    exit: DialExit,
    quality: EffectsQuality,
): DialMotionPlan = when (quality) {
    EffectsQuality.MINIMAL -> DialMotionPlan(
        snap = true,
        spatialTempo = MotionTempo.Fast,
        effectsTempo = MotionTempo.Fast,
        allowOvershoot = false,
        sequential = false,
    )

    EffectsQuality.REDUCED -> DialMotionPlan(
        snap = false,
        spatialTempo = MotionTempo.Fast,
        effectsTempo = MotionTempo.Fast,
        allowOvershoot = false,
        sequential = exit == DialExit.Stop,
    )

    EffectsQuality.FULL -> when (exit) {
        DialExit.Stop -> DialMotionPlan(
            snap = false,
            spatialTempo = MotionTempo.Default,
            effectsTempo = MotionTempo.Default,
            allowOvershoot = true,
            sequential = true,
        )

        DialExit.EmergencyUnlock -> DialMotionPlan(
            snap = false,
            spatialTempo = MotionTempo.Fast,
            effectsTempo = MotionTempo.Fast,
            allowOvershoot = false,
            sequential = false,
        )

        DialExit.Finish -> DialMotionPlan(
            snap = false,
            spatialTempo = MotionTempo.Slow,
            effectsTempo = MotionTempo.Fast,
            allowOvershoot = false,
            sequential = true,
        )
    }
}

/**
 * Linearly interpolates the filling arc sweep from [startAngle] toward [liveRemainingAngle]
 * for [fraction] clamped to `[0f, 1f]`.
 */
internal fun fillSweep(startAngle: Float, liveRemainingAngle: Float, fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    return startAngle + (liveRemainingAngle - startAngle) * t
}
