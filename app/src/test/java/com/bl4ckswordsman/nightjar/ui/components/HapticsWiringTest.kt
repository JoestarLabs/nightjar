package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.bl4ckswordsman.nightjar.ui.screen.SettingsToggleRow
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HapticsWiringTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun recordingHapticFeedback(recorded: MutableList<HapticFeedbackType>): HapticFeedback =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                recorded.add(hapticFeedbackType)
            }
        }

    @Test
    fun presetChips_emitsSegmentTickOnlyWhenSelectingDifferentPreset() {
        val recorded = mutableListOf<HapticFeedbackType>()
        val fakeHaptic = recordingHapticFeedback(recorded)
        var selected by mutableStateOf(300L)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fakeHaptic) {
                NightjarTheme {
                    PresetChips(
                        selectedSeconds = selected,
                        onPresetSelected = { selected = it },
                        presets = listOf(300L, 900L),
                    )
                }
            }
        }

        // Re-clicking already selected preset (5 min) should not emit haptic
        composeTestRule.onNodeWithText("5 min").performClick()
        assertEquals(emptyList<HapticFeedbackType>(), recorded)

        // Clicking a different preset (15 min) emits SegmentTick
        composeTestRule.onNodeWithText("15 min").performClick()
        assertEquals(listOf(HapticFeedbackType.SegmentTick), recorded)
    }

    @Test
    fun settingsToggleRow_emitsToggleOnAndToggleOff() {
        val recorded = mutableListOf<HapticFeedbackType>()
        val fakeHaptic = recordingHapticFeedback(recorded)
        var checked by mutableStateOf(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fakeHaptic) {
                NightjarTheme {
                    SettingsToggleRow(
                        title = "Test Toggle",
                        description = "Toggle description",
                        icon = Icons.Rounded.Lock,
                        checked = checked,
                        enabled = true,
                        onCheckedChange = { checked = it },
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Test Toggle").performClick()
        composeTestRule.onNodeWithText("Test Toggle").performClick()

        assertEquals(
            listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff),
            recorded,
        )
    }

    @Test
    fun durationPicker_incrementMinutesAtMaxEmitsReject_belowMaxEmitsStepperTick() {
        val recorded = mutableListOf<HapticFeedbackType>()
        val fakeHaptic = recordingHapticFeedback(recorded)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fakeHaptic) {
                NightjarTheme {
                    DurationPickerSheet(
                        initialSeconds = 7200L,
                        onDismissRequest = {},
                        onConfirm = {},
                    )
                }
            }
        }

        // At 2:00:00, incrementing Minutes hits the 2-hour cap and must emit Reject
        composeTestRule.onNodeWithContentDescription("Increment Minutes").performClick()
        assertEquals(listOf(HapticFeedbackType.Reject), recorded)
    }

    @Test
    fun durationPicker_incrementMinutesBelowLimitEmitsStepperTick() {
        val recorded = mutableListOf<HapticFeedbackType>()
        val fakeHaptic = recordingHapticFeedback(recorded)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fakeHaptic) {
                NightjarTheme {
                    DurationPickerSheet(
                        initialSeconds = 300L,
                        onDismissRequest = {},
                        onConfirm = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithContentDescription("Increment Minutes").performClick()
        assertEquals(listOf(HapticFeedbackType.SegmentFrequentTick), recorded)
    }

    @Test
    fun animatedAppTitle_pressAndHoldEmitsPressHoldRelease() {
        val recorded = mutableListOf<HapticFeedbackType>()
        val fakeHaptic = recordingHapticFeedback(recorded)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fakeHaptic) {
                NightjarTheme {
                    AnimatedAppTitle(modifier = androidx.compose.ui.Modifier.testTag("app_title"))
                }
            }
        }

        composeTestRule.onNodeWithTag("app_title").performTouchInput {
            down(center)
            advanceEventTime(450)
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                HapticFeedbackType.SegmentTick,
                HapticFeedbackType.LongPress,
                HapticFeedbackType.GestureEnd,
            ),
            recorded,
        )
    }
}
