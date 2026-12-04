package com.bl4ckswordsman.nightjar.ui.feedback

import kotlin.math.floor

/**
 * Result of evaluating a pinch/stretch width change on [com.bl4ckswordsman.nightjar.ui.components.AnimatedAppTitle].
 */
internal data class TitleStretchHapticResult(
    val event: HapticEvent?,
    val hitLimit: Boolean,
)

/**
 * Computes the haptic cue for stretching or pinching the variable-font title width from
 * [prevWidth] to [nextWidth] within `[minWidth, maxWidth]`.
 *
 * Emits [HapticEvent.TitleStretchLimit] once when hitting either bound (re-armed after moving
 * [rearmBand] units back inside), and [HapticEvent.TitleStretchStep] when crossing [stepSize]
 * intervals.
 */
internal fun titleStretchHapticFor(
    prevWidth: Float,
    nextWidth: Float,
    minWidth: Float = 25f,
    maxWidth: Float = 150f,
    hitLimit: Boolean = false,
    stepSize: Float = 15f,
    rearmBand: Float = 8f,
): TitleStretchHapticResult {
    if (prevWidth == nextWidth) {
        return TitleStretchHapticResult(event = null, hitLimit = hitLimit)
    }

    val atMin = nextWidth <= minWidth
    val atMax = nextWidth >= maxWidth
    if (atMin || atMax) {
        val crossedFromInsideOrOpposite = if (atMin) {
            prevWidth >= minWidth + rearmBand
        } else {
            prevWidth <= maxWidth - rearmBand
        }
        return if (!hitLimit || crossedFromInsideOrOpposite) {
            TitleStretchHapticResult(event = HapticEvent.TitleStretchLimit, hitLimit = true)
        } else {
            TitleStretchHapticResult(event = null, hitLimit = true)
        }
    }

    val insideRearm = nextWidth >= minWidth + rearmBand && nextWidth <= maxWidth - rearmBand
    val nextHitLimit = if (insideRearm) false else hitLimit

    val prevStep = floor(((prevWidth - minWidth) / stepSize).toDouble()).toInt()
    val nextStep = floor(((nextWidth - minWidth) / stepSize).toDouble()).toInt()

    val event = if (prevStep != nextStep) HapticEvent.TitleStretchStep else null
    return TitleStretchHapticResult(event = event, hitLimit = nextHitLimit)
}
