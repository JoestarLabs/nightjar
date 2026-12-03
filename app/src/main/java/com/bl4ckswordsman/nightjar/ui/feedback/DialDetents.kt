package com.bl4ckswordsman.nightjar.ui.feedback

import kotlin.math.abs

/**
 * Tactile detent crossed while dragging [com.bl4ckswordsman.nightjar.ui.components.ZenTimerDial].
 */
internal enum class DialDetent {
    None,
    Minute,
    Quarter,
}

/**
 * Computes the highest-priority [DialDetent] crossed when moving from [prev] to [next] seconds
 * on a dial whose full rotation represents [maxSeconds].
 *
 * Handles wrap-around across the 12 o'clock boundary (`0` <-> `maxSeconds`) as a [DialDetent.Quarter].
 */
internal fun detentCrossed(prev: Long, next: Long, maxSeconds: Long): DialDetent {
    if (prev == next || maxSeconds <= 0L) return DialDetent.None

    // Wrapping across 12 o'clock (0 / maxSeconds)
    if (abs(next - prev) > maxSeconds / 2L) {
        return DialDetent.Quarter
    }

    val quarterMarks = longArrayOf(
        0L,
        maxSeconds / 4L,
        maxSeconds / 2L,
        (3L * maxSeconds) / 4L,
        maxSeconds,
    )

    val crossedQuarter = quarterMarks.any { q ->
        if (next > prev) {
            prev < q && q <= next
        } else {
            next <= q && q < prev
        }
    }
    if (crossedQuarter) return DialDetent.Quarter

    val prevMin = prev / 60L
    val nextMin = next / 60L
    val effectivePrevMin = if (prev % 60L == 0L && prev in quarterMarks && next < prev) {
        prevMin - 1L
    } else {
        prevMin
    }

    return if (effectivePrevMin != nextMin) {
        DialDetent.Minute
    } else {
        DialDetent.None
    }
}

/**
 * Computes the next haptic event and updated milestone index for [com.bl4ckswordsman.nightjar.ui.components.EmergencyUnlockSlider].
 *
 * Milestones:
 * - `>= 0.25f` (1): [HapticEvent.SliderMilestone]
 * - `>= 0.50f` (2): [HapticEvent.SliderMilestone]
 * - `>= 0.85f` (3): [HapticEvent.SliderThresholdCrossed]
 * - `< 0.85f` when at 3: re-arms to 2 so re-crossing 85% fires again
 * - `< 0.20f`: resets to 0
 */
internal fun sliderHapticFor(
    nextFraction: Float,
    lastMilestone: Int,
): Pair<HapticEvent?, Int> {
    return when {
        nextFraction >= 0.85f && lastMilestone < 3 ->
            HapticEvent.SliderThresholdCrossed to 3

        nextFraction >= 0.50f && lastMilestone < 2 ->
            HapticEvent.SliderMilestone to 2

        nextFraction >= 0.25f && lastMilestone < 1 ->
            HapticEvent.SliderMilestone to 1

        nextFraction < 0.20f ->
            null to 0

        nextFraction < 0.85f && lastMilestone == 3 ->
            null to 2

        else ->
            null to lastMilestone
    }
}
