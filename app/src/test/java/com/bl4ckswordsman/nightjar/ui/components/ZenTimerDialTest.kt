package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.bl4ckswordsman.nightjar.service.LockTimerService
import com.bl4ckswordsman.nightjar.ui.feedback.NightjarHaptics
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests verifying touch interaction, layout constraints, gesture behavior, and
 * [ZenTimerDial] lifecycle transitions (`Idle` -> `Filling` -> `Waving` -> `Calming`/`Drained` -> `Regrowing` -> `Idle`).
 */
@RunWith(RobolectricTestRunner::class)
class ZenTimerDialTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun recordingHaptics(recorded: MutableList<HapticFeedbackType>): NightjarHaptics =
        NightjarHaptics(
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    recorded.add(hapticFeedbackType)
                }
            }
        )

    /**
     * Verifies that dragging an idle dial constrained below its requested size calculates
     * angles using the constrained center rather than the unconstrained adapted size.
     */
    @Test
    fun idleDial_whenConstrainedBelowRequestedSize_calculatesDurationFromConstrainedCenter() {
        var recordedSeconds: Long? = null

        composeTestRule.setContent {
            // Constrain dial parent to 160.dp x 160.dp while requested size is 300.dp
            Box(modifier = Modifier.size(160.dp)) {
                ZenTimerDial(
                    selectedSeconds = 0L,
                    runningSeconds = null,
                    maxSeconds = 3600L,
                    size = 300.dp,
                    onSecondsChanged = { recordedSeconds = it },
                    modifier = Modifier.testTag("zen_dial")
                )
            }
        }

        // Drag from center to the right edge (3 o'clock / 90 degrees -> 900 seconds)
        composeTestRule.onNodeWithTag("zen_dial").performTouchInput {
            swipe(
                start = center,
                end = Offset(width.toFloat() - 1f, center.y),
                durationMillis = 200
            )
        }

        composeTestRule.waitForIdle()

        // At 3 o'clock (90 degrees), 90 / 360 * 3600 = 900 seconds.
        // If center had been derived from unconstrained 300.dp, the resulting angle would differ significantly.
        val result = recordedSeconds
        assertTrue("Expected recordedSeconds to be non-null after drag", result != null)
        assertEquals(900L, result)
    }

    /**
     * Verifies that updating the [ZenTimerDial] onSecondsChanged callback lambda during an active
     * drag does not cancel or reset the gesture coroutine and delivers subsequent drag events to the
     * replacement callback without requiring a new pointer-down event.
     */
    @Test
    fun idleDial_whenCallbackChanges_invokesUpdatedCallback() {
        var callback1Value: Long? = null
        var callback2Value: Long? = null

        var callback: (Long) -> Unit by mutableStateOf({ callback1Value = it })

        composeTestRule.setContent {
            Box(modifier = Modifier.size(200.dp)) {
                ZenTimerDial(
                    selectedSeconds = 0L,
                    runningSeconds = null,
                    maxSeconds = 3600L,
                    size = 200.dp,
                    onSecondsChanged = callback,
                    modifier = Modifier.testTag("zen_dial_callback")
                )
            }
        }

        composeTestRule.onNodeWithTag("zen_dial_callback").performTouchInput {
            down(center)
            moveTo(Offset(width.toFloat() - 1f, center.y))
        }

        // Update the callback instance
        callback = { callback2Value = it }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("zen_dial_callback").performTouchInput {
            moveTo(Offset(center.x, height.toFloat() - 1f))
            up()
        }

        composeTestRule.waitForIdle()

        assertEquals(900L, callback1Value)
        assertEquals(1800L, callback2Value)
    }

    @Test
    fun dialLifecycle_normalStartEmitsWaveEngaged() {
        val normalHaptics = mutableListOf<HapticFeedbackType>()
        var runningSeconds by mutableStateOf<Long?>(null)

        composeTestRule.setContent {
            NightjarTheme {
                ZenTimerDial(
                    selectedSeconds = 1800L,
                    runningSeconds = runningSeconds,
                    runningTotalSeconds = 1800L,
                    commitmentMode = false,
                    haptics = recordingHaptics(normalHaptics),
                    onSecondsChanged = {},
                )
            }
        }

        runningSeconds = 1800L
        composeTestRule.waitForIdle()
        assertEquals(listOf(HapticFeedbackType.SegmentTick), normalHaptics)
    }

    @Test
    fun dialLifecycle_commitmentStartEmitsWaveEngagedCommitted() {
        val committedHaptics = mutableListOf<HapticFeedbackType>()
        var committedRunning by mutableStateOf<Long?>(null)

        composeTestRule.setContent {
            NightjarTheme {
                ZenTimerDial(
                    selectedSeconds = 1800L,
                    runningSeconds = committedRunning,
                    runningTotalSeconds = 1800L,
                    commitmentMode = true,
                    haptics = recordingHaptics(committedHaptics),
                    onSecondsChanged = {},
                )
            }
        }

        committedRunning = 1800L
        composeTestRule.waitForIdle()
        assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate), committedHaptics)
    }

    @Test
    fun dialLifecycle_enteringCompositionAlreadyRunning_doesNotReplayStartOrHaptic() {
        val recorded = mutableListOf<HapticFeedbackType>()

        composeTestRule.setContent {
            NightjarTheme {
                ZenTimerDial(
                    selectedSeconds = 1800L,
                    runningSeconds = 1200L,
                    runningTotalSeconds = 1800L,
                    haptics = recordingHaptics(recorded),
                    onSecondsChanged = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(emptyList<HapticFeedbackType>(), recorded)
    }

    @Test
    fun dialLifecycle_interruptedFill_returnsToIdleWithoutWaveEngaged() {
        val recorded = mutableListOf<HapticFeedbackType>()
        var runningSeconds by mutableStateOf<Long?>(null)
        var draggedSeconds: Long? = null

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            NightjarTheme {
                Box(modifier = Modifier.size(200.dp)) {
                    ZenTimerDial(
                        selectedSeconds = 0L,
                        runningSeconds = runningSeconds,
                        runningTotalSeconds = 1800L,
                        maxSeconds = 3600L,
                        size = 200.dp,
                        haptics = recordingHaptics(recorded),
                        onSecondsChanged = { draggedSeconds = it },
                        modifier = Modifier.testTag("zen_dial_interrupt"),
                    )
                }
            }
        }

        // Start filling, advance briefly (mid-fill), then stop before Waving engages
        runningSeconds = 1800L
        composeTestRule.mainClock.advanceTimeBy(32)
        runningSeconds = null
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertTrue(
            "Interrupted fill must not emit WaveEngaged",
            !recorded.contains(HapticFeedbackType.SegmentTick),
        )

        // Dial has returned to Idle and accepts drag input again
        composeTestRule.onNodeWithTag("zen_dial_interrupt").performTouchInput {
            swipe(start = center, end = Offset(width.toFloat() - 1f, center.y), durationMillis = 150)
        }
        composeTestRule.waitForIdle()
        assertEquals(900L, draggedSeconds)
    }

    @Test
    fun dialLifecycle_stopEmergencyUnlockAndFinish_returnToIdle() {
        var runningSeconds by mutableStateOf<Long?>(null)
        var isFinishing by mutableStateOf(false)
        var exitHint by mutableStateOf(DialExit.Stop)
        var draggedSeconds: Long? = null

        composeTestRule.setContent {
            NightjarTheme {
                Box(modifier = Modifier.size(200.dp)) {
                    ZenTimerDial(
                        selectedSeconds = 900L,
                        runningSeconds = runningSeconds,
                        runningTotalSeconds = 1800L,
                        isFinishing = isFinishing,
                        exitHint = exitHint,
                        maxSeconds = 3600L,
                        size = 200.dp,
                        onSecondsChanged = { draggedSeconds = it },
                        modifier = Modifier.testTag("zen_dial_exits"),
                    )
                }
            }
        }

        // 1. Normal Stop
        runningSeconds = 1200L
        composeTestRule.waitForIdle()
        exitHint = DialExit.Stop
        runningSeconds = null
        composeTestRule.waitForIdle()

        // 2. Emergency Unlock
        runningSeconds = 1200L
        composeTestRule.waitForIdle()
        exitHint = DialExit.EmergencyUnlock
        runningSeconds = null
        composeTestRule.waitForIdle()

        // 3. Finish -> Drained -> Regrowing -> Idle
        runningSeconds = 1200L
        composeTestRule.waitForIdle()
        runningSeconds = null
        isFinishing = true
        composeTestRule.waitForIdle()
        isFinishing = false
        composeTestRule.waitForIdle()

        // Back in Idle: drag input works
        composeTestRule.onNodeWithTag("zen_dial_exits").performTouchInput {
            swipe(start = center, end = Offset(width.toFloat() - 1f, center.y), durationMillis = 150)
        }
        composeTestRule.waitForIdle()
        assertEquals(900L, draggedSeconds)
    }

    /**
     * Regression test: verifies that [computeDisplayRemainingSeconds] matches
     * [LockTimerService.computeCeilingRemainingSeconds] across sub-second and expiry boundaries
     * so the in-app dial, sunset overlay, and screen lock stay in exact lockstep.
     */
    @Test
    fun computeDisplayRemainingSeconds_matchesServiceCeilingAcrossAllBoundaries() {
        val totalSeconds = 10L
        val startedAt = 1_000_000L
        val endTimeMs = startedAt + totalSeconds * 1_000L

        val samples = listOf(
            0L to 10L,
            1L to 10L,
            500L to 10L,
            999L to 10L,
            1_000L to 9L,
            1_001L to 9L,
            9_000L to 1L,
            9_999L to 1L,
            10_000L to 0L,
            10_500L to 0L,
        )

        for ((elapsedMs, expected) in samples) {
            val dialAndOverlay = computeDisplayRemainingSeconds(totalSeconds, elapsedMs)
            val service = LockTimerService.computeCeilingRemainingSeconds(endTimeMs, startedAt + elapsedMs)
            assertEquals("Mismatch at elapsedMs=$elapsedMs", expected, dialAndOverlay)
            assertEquals("Dial/overlay desynced from service at elapsedMs=$elapsedMs", service, dialAndOverlay)
        }
    }

    /**
     * Regression test: verifies that immediately after starting a 10-second timer, [ZenTimerDial]
     * displays `00:10` rather than dropping instantly to `00:09`.
     */
    @Test
    fun runningDial_justStarted_displaysFullDurationWithoutImmediateMinusOneSecondDrop() {
        composeTestRule.mainClock.autoAdvance = false
        val nowMs = 1_000_000L
        val startedAt = nowMs - 50L
        composeTestRule.setContent {
            NightjarTheme {
                Box(modifier = Modifier.size(200.dp)) {
                    ZenTimerDial(
                        selectedSeconds = 10L,
                        runningSeconds = 10L,
                        runningTotalSeconds = 10L,
                        startedAtMillis = startedAt,
                        maxSeconds = 3600L,
                        size = 200.dp,
                        onSecondsChanged = {},
                        currentTimeMillis = { nowMs },
                    )
                }
            }
        }

        // Advance frames so the LaunchedEffect withFrameMillis loop runs and updates displaySecondsState
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithText("00:10").assertIsDisplayed()
    }
}
