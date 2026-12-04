package com.bl4ckswordsman.nightjar.ui.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Semantic haptic events emitted by Nightjar UI interactions.
 *
 * Mapped to native [HapticFeedbackType] constants so components describe
 * *what happened* rather than hardcoding platform vibration primitives.
 */
enum class HapticEvent {
    DialMinuteDetent,
    DialQuarterDetent,
    DialRelease,
    PresetSelected,
    TimerStart,
    TimerStartCommitted,
    WaveEngaged,
    WaveEngagedCommitted,
    TimerStop,
    LockedTapRejected,
    LockedHoldRevealed,
    SliderMilestone,
    SliderThresholdCrossed,
    SliderConfirmed,
    SliderSnapBack,
    StepperTick,
    QuickAdd,
    LimitReached,
    ValueConfirmed,
    ToggleOn,
    ToggleOff,
    OptionSelected,
    TitlePress,
    TitleHold,
    TitleRelease,
    TitleStretchStep,
    TitleStretchLimit,
}

/**
 * Pure mapping from semantic [HapticEvent] to Compose's native [HapticFeedbackType].
 * Uses platform constants that require no `VIBRATE` permission and honor the system
 * Touch feedback setting automatically.
 */
internal fun HapticEvent.toFeedbackType(): HapticFeedbackType = when (this) {
    HapticEvent.DialMinuteDetent,
    HapticEvent.StepperTick,
    HapticEvent.TitleStretchStep -> HapticFeedbackType.SegmentFrequentTick

    HapticEvent.DialQuarterDetent,
    HapticEvent.PresetSelected,
    HapticEvent.WaveEngaged,
    HapticEvent.SliderMilestone,
    HapticEvent.QuickAdd,
    HapticEvent.OptionSelected,
    HapticEvent.TitlePress -> HapticFeedbackType.SegmentTick

    HapticEvent.DialRelease,
    HapticEvent.SliderSnapBack,
    HapticEvent.TitleRelease -> HapticFeedbackType.GestureEnd

    HapticEvent.TimerStart,
    HapticEvent.SliderConfirmed,
    HapticEvent.ValueConfirmed -> HapticFeedbackType.Confirm

    HapticEvent.TimerStartCommitted,
    HapticEvent.LockedHoldRevealed,
    HapticEvent.TitleHold -> HapticFeedbackType.LongPress

    HapticEvent.WaveEngagedCommitted,
    HapticEvent.SliderThresholdCrossed -> HapticFeedbackType.GestureThresholdActivate

    HapticEvent.TimerStop,
    HapticEvent.ToggleOff -> HapticFeedbackType.ToggleOff

    HapticEvent.ToggleOn -> HapticFeedbackType.ToggleOn

    HapticEvent.LockedTapRejected,
    HapticEvent.LimitReached,
    HapticEvent.TitleStretchLimit -> HapticFeedbackType.Reject
}

/**
 * Thin, composition-scoped wrapper over [LocalHapticFeedback].
 * Call [perform] only from event handlers or Compose effects, never during composition.
 */
@Stable
class NightjarHaptics internal constructor(
    private val delegate: HapticFeedback,
) {
    fun perform(event: HapticEvent) {
        delegate.performHapticFeedback(event.toFeedbackType())
    }
}

/**
 * Returns a remembered [NightjarHaptics] backed by the current [LocalHapticFeedback].
 */
@Composable
fun rememberNightjarHaptics(): NightjarHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { NightjarHaptics(haptic) }
}
