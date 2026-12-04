package com.bl4ckswordsman.nightjar.ui.components.aurora

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure-Kotlin, allocation-free physics state for the Aurora sunset warning overlay.
 *
 * Drives underdamped spring parallax, gravity-aligned ray lean, shake-triggered substorm
 * flares, and a progress-modulated animation clock from accelerometer samples.
 */
internal class AuroraDynamics {
    var parallaxX: Float = 0f
        private set
    var parallaxY: Float = 0f
        private set
    var lean: Float = 0f
        private set
    var substorm: Float = 0f
        private set
    var windDrift: Float = 0f
        private set
    var time: Float = 0f
        private set

    private var vx: Float = 0f
    private var vy: Float = 0f
    private var smoothedGravityRad: Float = 0f
    private var cooldownRemaining: Float = 0f

    /**
     * Advances simulation state by [dtSec] (clamped to `[0.001f, 0.05f]`) using the latest
     * countdown [progress] and accelerometer readings in the active display's frame.
     */
    fun step(
        dtSec: Float,
        progress: Float,
        rawAx: Float,
        rawAy: Float,
        gravityAngleRad: Float,
        linAx: Float,
        linAy: Float,
    ) {
        val dt = dtSec.coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        val p = progress.coerceIn(0f, 1f)

        // 1. Underdamped spring parallax (zeta ~ 0.75, omega ~ 7.5 rad/s)
        val targetX = (rawAx / GRAVITY_MPS2).coerceIn(-1f, 1f)
        val targetY = ((rawAy - GRAVITY_MPS2) / GRAVITY_MPS2).coerceIn(-1f, 1f)

        val axSpring = SPRING_K * (targetX - parallaxX) - SPRING_C * vx
        val aySpring = SPRING_K * (targetY - parallaxY) - SPRING_C * vy
        vx += axSpring * dt
        vy += aySpring * dt
        parallaxX += vx * dt
        parallaxY += vy * dt

        // Damped lateral wind-gust billow driven by tilt velocity
        windDrift = (windDrift * exp(-dt * WIND_DRIFT_DECAY) + vx * dt * WIND_DRIFT_GAIN)
            .coerceIn(-MAX_WIND_DRIFT, MAX_WIND_DRIFT)

        // 2. Wrap-safe gravity-aligned ray lean, bounded to +-MAX_LEAN_RAD
        var angleDiff = (gravityAngleRad - smoothedGravityRad) % TWO_PI
        if (angleDiff > PI_F) angleDiff -= TWO_PI
        if (angleDiff < -PI_F) angleDiff += TWO_PI
        val leanAlpha = 1f - exp(-dt * LEAN_SMOOTH_RATE)
        smoothedGravityRad += angleDiff * leanAlpha
        lean = (sin(smoothedGravityRad) * MAX_LEAN_RAD).coerceIn(-MAX_LEAN_RAD, MAX_LEAN_RAD)

        // 3. Shake-triggered substorm energy with threshold, hysteresis cooldown, and exp decay
        cooldownRemaining = (cooldownRemaining - dt).coerceAtLeast(0f)
        substorm *= exp(-dt * SUBSTORM_DECAY_RATE)
        if (substorm < 0.0005f) substorm = 0f

        val linMag = hypot(linAx, linAy)
        if (linMag > SHAKE_THRESHOLD_MPS2 && cooldownRemaining <= 0f) {
            val impulse = ((linMag - SHAKE_THRESHOLD_MPS2) / SHAKE_SCALE_MPS2).coerceIn(0.35f, 1f)
            substorm = (substorm + impulse).coerceAtMost(1f)
            cooldownRemaining = SUBSTORM_COOLDOWN_SEC
        }

        // 4. Progress & substorm modulated animation clock
        time += dt * (1f + 1.5f * p * p + 2f * substorm)
    }

    /** Resets all dynamic state to neutral upright defaults. */
    fun reset() {
        parallaxX = 0f
        parallaxY = 0f
        vx = 0f
        vy = 0f
        smoothedGravityRad = 0f
        lean = 0f
        substorm = 0f
        windDrift = 0f
        cooldownRemaining = 0f
        time = 0f
    }

    companion object {
        const val MIN_DT_SEC = 0.001f
        const val MAX_DT_SEC = 0.05f
        const val GRAVITY_MPS2 = 9.8f
        const val SPRING_OMEGA = 7.5f
        const val SPRING_ZETA = 0.75f
        const val SPRING_K = SPRING_OMEGA * SPRING_OMEGA
        const val SPRING_C = 2f * SPRING_ZETA * SPRING_OMEGA
        const val WIND_DRIFT_DECAY = 2.4f
        const val WIND_DRIFT_GAIN = 0.45f
        const val MAX_WIND_DRIFT = 0.65f
        const val LEAN_SMOOTH_RATE = 8f
        const val MAX_LEAN_RAD = 0.35f
        const val SHAKE_THRESHOLD_MPS2 = 6.0f
        const val SHAKE_SCALE_MPS2 = 8.0f
        const val SUBSTORM_COOLDOWN_SEC = 0.40f
        const val SUBSTORM_DECAY_RATE = 2.2f
        private const val PI_F = PI.toFloat()
        private const val TWO_PI = 2f * PI_F
    }
}

private fun smoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Computes overall aurora brightness intensity from normalized countdown [progress] and [substorm] flare.
 */
internal fun auroraIntensity(progress: Float, substorm: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    val smooth = p * p * (3f - 2f * p)
    val climax = ((p - 0.7f) / 0.3f).coerceIn(0f, 1f)
    return (0.15f + 0.85f * smooth + 0.25f * climax + 0.45f * substorm.coerceIn(0f, 1f))
}

/**
 * Computes the normalized vertical position (`[0.15, 0.60]`) of the aurora curtains' lower edge.
 */
internal fun auroraEdgeY(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    val smooth = p * p * (3f - 2f * p)
    return 0.15f + 0.45f * smooth
}

/** Color saturation from milky-gray horizon arc (`0f`) to vivid green/pink/crimson (`1f`). */
internal fun auroraColorSat(progress: Float): Float =
    smoothstep01(0.10f, 0.42f, progress.coerceIn(0f, 1f))

/** Curtain breakup from quiet smooth arc (`0f`) to lively vertical rays and rippling folds (`1f`). */
internal fun auroraBreakup(progress: Float): Float =
    smoothstep01(0.16f, 0.62f, progress.coerceIn(0f, 1f))

/** Overhead swirling corona weight (`[0f, 1f]`) blooming in the final climax. */
internal fun auroraCorona(progress: Float, substorm: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    val base = smoothstep01(0.74f, 0.98f, p)
    val flareBoost = substorm.coerceIn(0f, 1f) * 0.25f * smoothstep01(0.45f, 0.75f, p)
    return (base + flareBoost).coerceIn(0f, 1f)
}

/** Night-sky darkening ramp (`[0f, 1f]`). */
internal fun auroraSkyDepth(progress: Float): Float =
    smoothstep01(0.0f, 0.72f, progress.coerceIn(0f, 1f))
