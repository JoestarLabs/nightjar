package com.bl4ckswordsman.nightjar.ui.feedback

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test

class NightjarHapticsTest {

    @Test
    fun `every HapticEvent maps to expected native HapticFeedbackType`() {
        val expected = mapOf(
            HapticEvent.DialMinuteDetent to HapticFeedbackType.SegmentFrequentTick,
            HapticEvent.StepperTick to HapticFeedbackType.SegmentFrequentTick,
            HapticEvent.TitleStretchStep to HapticFeedbackType.SegmentFrequentTick,
            HapticEvent.DialQuarterDetent to HapticFeedbackType.SegmentTick,
            HapticEvent.PresetSelected to HapticFeedbackType.SegmentTick,
            HapticEvent.WaveEngaged to HapticFeedbackType.SegmentTick,
            HapticEvent.SliderMilestone to HapticFeedbackType.SegmentTick,
            HapticEvent.QuickAdd to HapticFeedbackType.SegmentTick,
            HapticEvent.OptionSelected to HapticFeedbackType.SegmentTick,
            HapticEvent.TitlePress to HapticFeedbackType.SegmentTick,
            HapticEvent.DialRelease to HapticFeedbackType.GestureEnd,
            HapticEvent.SliderSnapBack to HapticFeedbackType.GestureEnd,
            HapticEvent.TitleRelease to HapticFeedbackType.GestureEnd,
            HapticEvent.TimerStart to HapticFeedbackType.Confirm,
            HapticEvent.SliderConfirmed to HapticFeedbackType.Confirm,
            HapticEvent.ValueConfirmed to HapticFeedbackType.Confirm,
            HapticEvent.TimerStartCommitted to HapticFeedbackType.LongPress,
            HapticEvent.LockedHoldRevealed to HapticFeedbackType.LongPress,
            HapticEvent.TitleHold to HapticFeedbackType.LongPress,
            HapticEvent.WaveEngagedCommitted to HapticFeedbackType.GestureThresholdActivate,
            HapticEvent.SliderThresholdCrossed to HapticFeedbackType.GestureThresholdActivate,
            HapticEvent.TimerStop to HapticFeedbackType.ToggleOff,
            HapticEvent.ToggleOff to HapticFeedbackType.ToggleOff,
            HapticEvent.ToggleOn to HapticFeedbackType.ToggleOn,
            HapticEvent.LockedTapRejected to HapticFeedbackType.Reject,
            HapticEvent.LimitReached to HapticFeedbackType.Reject,
            HapticEvent.TitleStretchLimit to HapticFeedbackType.Reject,
        )

        assertEquals(HapticEvent.entries.toSet(), expected.keys)
        HapticEvent.entries.forEach { event ->
            assertEquals("Mismatch for $event", expected[event], event.toFeedbackType())
        }
    }

    @Test
    fun `NightjarHaptics delegates mapped feedback type`() {
        val recorded = mutableListOf<HapticFeedbackType>()
        val haptics = NightjarHaptics(
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    recorded.add(hapticFeedbackType)
                }
            }
        )

        haptics.perform(HapticEvent.TimerStart)
        haptics.perform(HapticEvent.TimerStartCommitted)
        haptics.perform(HapticEvent.LockedTapRejected)

        assertEquals(
            listOf(
                HapticFeedbackType.Confirm,
                HapticFeedbackType.LongPress,
                HapticFeedbackType.Reject,
            ),
            recorded,
        )
    }
}
