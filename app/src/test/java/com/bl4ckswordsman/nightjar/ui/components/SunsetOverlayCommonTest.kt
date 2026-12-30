package com.bl4ckswordsman.nightjar.ui.components

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SunsetOverlayCommonTest {

    @Test
    fun `computeRelativeElapsedSeconds preserves sub-second precision for modern epoch timestamps`() {
        val anchor = 1_795_000_000_000L
        val t1 = computeRelativeElapsedSeconds(nowMs = anchor + 16L, anchorMs = anchor)
        val t2 = computeRelativeElapsedSeconds(nowMs = anchor + 33L, anchorMs = anchor)
        assertTrue("16ms and 33ms deltas must remain distinct in Float32", t2 > t1)
        assertEquals(0.016f, t1, 0.0001f)
        assertEquals(0.033f, t2, 0.0001f)
    }

    @Test
    fun `computeFallbackOverlayProgress handles normal and zero totals`() {
        assertEquals(0.5f, computeFallbackOverlayProgress(15L, 30L), 0.001f)
        assertEquals(1.0f, computeFallbackOverlayProgress(0L, 0L), 0.001f)
    }

    @Test
    fun `computeDisplayRemainingSeconds rounds up boundaries and clamps negatives`() {
        assertEquals(30L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = -500L))
        assertEquals(30L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = 0L))
        assertEquals(30L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = 1L))
        assertEquals(29L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = 1_000L))
        assertEquals(29L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = 1_001L))
        assertEquals(0L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = 30_000L))
        assertEquals(0L, computeDisplayRemainingSeconds(totalSeconds = 30L, elapsedMs = 45_000L))
    }

    @Test
    fun `computeCountdownSnapshot clamps progress and synchronizes remaining seconds`() {
        val start = 1_795_000_000_000L

        val atStart = computeCountdownSnapshot(nowMs = start, startedAtMillis = start, totalSeconds = 20L)
        assertEquals(0f, atStart.progress, 0.0001f)
        assertEquals(20L, atStart.displayRemaining)
        assertEquals(0f, atStart.elapsedSeconds, 0.0001f)

        val atMid = computeCountdownSnapshot(nowMs = start + 10_000L, startedAtMillis = start, totalSeconds = 20L)
        assertEquals(0.5f, atMid.progress, 0.0001f)
        assertEquals(10L, atMid.displayRemaining)
        assertEquals(10f, atMid.elapsedSeconds, 0.0001f)

        val afterEnd = computeCountdownSnapshot(nowMs = start + 25_000L, startedAtMillis = start, totalSeconds = 20L)
        assertEquals(1f, afterEnd.progress, 0.0001f)
        assertEquals(0L, afterEnd.displayRemaining)
        assertEquals(25f, afterEnd.elapsedSeconds, 0.0001f)

        val zeroTotal = computeCountdownSnapshot(nowMs = start, startedAtMillis = start, totalSeconds = 0L)
        assertEquals(1f, zeroTotal.progress, 0.0001f)
        assertEquals(0L, zeroTotal.displayRemaining)
    }

    @Test
    fun `applyServiceCountdownLimit preserves tighter service bound across frames`() {
        val wallSnapshot = SunsetCountdownSnapshot(
            progress = 0.50f,
            displayRemaining = 10L,
            elapsedSeconds = 10f,
        )

        // Unset limit leaves snapshot unchanged
        assertEquals(
            wallSnapshot,
            applyServiceCountdownLimit(wallSnapshot, serviceRemainingLimit = Long.MAX_VALUE, totalSeconds = 20L)
        )

        // Tighter service limit (e.g., after backward wall-clock jump) bounds both remaining and progress
        val bounded = applyServiceCountdownLimit(wallSnapshot, serviceRemainingLimit = 9L, totalSeconds = 20L)
        assertEquals(9L, bounded.displayRemaining)
        assertEquals(0.55f, bounded.progress, 0.0001f)
        assertEquals(10f, bounded.elapsedSeconds, 0.0001f)

        // Looser service limit never rolls back wall-clock progress
        val wallAhead = applyServiceCountdownLimit(wallSnapshot, serviceRemainingLimit = 12L, totalSeconds = 20L)
        assertEquals(10L, wallAhead.displayRemaining)
        assertEquals(0.50f, wallAhead.progress, 0.0001f)

        // Zero total returns snapshot unchanged
        assertEquals(
            wallSnapshot,
            applyServiceCountdownLimit(wallSnapshot, serviceRemainingLimit = 5L, totalSeconds = 0L)
        )
    }

    @Test
    fun `partial-second preview inputs with ceiling rounding preserve smooth progress and duration`() {
        val start = 1_795_000_000_000L
        val totalSeconds = 10L

        // At 50ms into a 10s preview, ceiling rounding supplies 10s (not 9s)
        val previewRemAt50ms = computeDisplayRemainingSeconds(totalSeconds = totalSeconds, elapsedMs = 50L)
        assertEquals(10L, previewRemAt50ms)
        val boundedAt50ms = applyServiceCountdownLimit(
            snapshot = computeCountdownSnapshot(nowMs = start + 50L, startedAtMillis = start, totalSeconds = totalSeconds),
            serviceRemainingLimit = previewRemAt50ms,
            totalSeconds = totalSeconds,
        )
        assertEquals(0.005f, boundedAt50ms.progress, 0.0001f)
        assertEquals(10L, boundedAt50ms.displayRemaining)

        // At 9050ms into a 10s preview, ceiling rounding supplies 1s (not 0s), so loop does not stop early
        val previewRemAt9050ms = computeDisplayRemainingSeconds(totalSeconds = totalSeconds, elapsedMs = 9_050L)
        assertEquals(1L, previewRemAt9050ms)
        val boundedAt9050ms = applyServiceCountdownLimit(
            snapshot = computeCountdownSnapshot(nowMs = start + 9_050L, startedAtMillis = start, totalSeconds = totalSeconds),
            serviceRemainingLimit = previewRemAt9050ms,
            totalSeconds = totalSeconds,
        )
        assertEquals(0.905f, boundedAt9050ms.progress, 0.0001f)
        assertEquals(1L, boundedAt9050ms.displayRemaining)
        assertTrue("Preview must stay active during its final partial second", boundedAt9050ms.progress < 1f)
    }

    @Test
    fun `applyMonotonicCountdownBounds keeps progress consistent with retained remaining seconds`() {
        val start = 1_795_000_000_000L
        val totalSeconds = 10L

        // Advance to 5001ms: progress = 0.5001, remaining = 5
        val first = applyMonotonicCountdownBounds(
            snapshot = computeCountdownSnapshot(nowMs = start + 5_001L, startedAtMillis = start, totalSeconds = totalSeconds),
            maxProgress = 0f,
            minRemaining = Long.MAX_VALUE,
        )
        assertEquals(0.5001f, first.progress, 0.0001f)
        assertEquals(5L, first.displayRemaining)

        // Backward wall-clock jump to 4001ms: progress must not fall back to 0.4001 while remaining stays 5
        val afterBackwardJump = applyMonotonicCountdownBounds(
            snapshot = computeCountdownSnapshot(nowMs = start + 4_001L, startedAtMillis = start, totalSeconds = totalSeconds),
            maxProgress = first.progress,
            minRemaining = first.displayRemaining,
        )
        assertEquals(0.5001f, afterBackwardJump.progress, 0.0001f)
        assertEquals(5L, afterBackwardJump.displayRemaining)

        // Forward progress resumes normally once wall clock surpasses previous high-water mark
        val resumed = applyMonotonicCountdownBounds(
            snapshot = computeCountdownSnapshot(nowMs = start + 6_200L, startedAtMillis = start, totalSeconds = totalSeconds),
            maxProgress = afterBackwardJump.progress,
            minRemaining = afterBackwardJump.displayRemaining,
        )
        assertEquals(0.62f, resumed.progress, 0.0001f)
        assertEquals(4L, resumed.displayRemaining)

        // Resetting bounds for a new countdown starts cleanly from 0f / totalSeconds
        val restarted = applyMonotonicCountdownBounds(
            snapshot = computeCountdownSnapshot(nowMs = start + 100L, startedAtMillis = start, totalSeconds = totalSeconds),
            maxProgress = 0f,
            minRemaining = Long.MAX_VALUE,
        )
        assertEquals(0.01f, restarted.progress, 0.0001f)
        assertEquals(10L, restarted.displayRemaining)
    }

    @Test
    fun `shouldUseFallbackFrame respects stall threshold`() {
        assertFalse(shouldUseFallbackFrame(nowMs = 1_249L, lastVsyncMs = 1_000L, stallThresholdMs = 250L))
        assertTrue(shouldUseFallbackFrame(nowMs = 1_250L, lastVsyncMs = 1_000L, stallThresholdMs = 250L))
        assertTrue(shouldUseFallbackFrame(nowMs = 2_000L, lastVsyncMs = 1_000L, stallThresholdMs = 250L))
    }

    @Test
    fun `runOverlayFrameLoop stays on VSync when frame clock is healthy`() = runTest {
        val healthyClock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                delay(16L)
                return onFrame(testScheduler.currentTime * 1_000_000L)
            }
        }

        var vsyncCount = 0
        var fallbackCount = 0
        withContext(healthyClock) {
            runOverlayFrameLoop(
                stallThresholdMs = 250L,
                fallbackIntervalMs = 33L,
                monotonicClockMs = { testScheduler.currentTime },
                nanoClock = { testScheduler.currentTime * 1_000_000L },
            ) { _, isFallback ->
                if (isFallback) fallbackCount++ else vsyncCount++
                vsyncCount < 30
            }
        }

        assertEquals(30, vsyncCount)
        assertEquals(0, fallbackCount)
    }

    @Test
    fun `runOverlayFrameLoop activates fallback cadence when VSync stalls`() = runTest {
        val stalledClock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                return onFrame(CompletableDeferred<Long>().await())
            }
        }

        val fallbackTimestamps = mutableListOf<Long>()
        val fallbackFrameNanos = mutableListOf<Long>()
        var vsyncCount = 0
        withContext(stalledClock) {
            runOverlayFrameLoop(
                stallThresholdMs = 250L,
                fallbackIntervalMs = 33L,
                monotonicClockMs = { testScheduler.currentTime },
                nanoClock = { testScheduler.currentTime * 1_000_000L },
            ) { frameNanos, isFallback ->
                if (isFallback) {
                    fallbackTimestamps.add(testScheduler.currentTime)
                    fallbackFrameNanos.add(frameNanos)
                } else {
                    vsyncCount++
                }
                fallbackTimestamps.size < 4
            }
        }

        assertEquals(0, vsyncCount)
        assertEquals(listOf(250L, 283L, 316L, 349L), fallbackTimestamps)
        assertEquals(listOf(250_000_000L, 283_000_000L, 316_000_000L, 349_000_000L), fallbackFrameNanos)
    }

    @Test
    fun `runOverlayFrameLoop stops fallback callbacks after VSync resumes`() = runTest {
        val resumeVsync = CompletableDeferred<Unit>()
        val recoverableClock = object : MonotonicFrameClock {
            private var resumed = false
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                if (!resumed) {
                    resumeVsync.await()
                    resumed = true
                }
                delay(16L)
                return onFrame(testScheduler.currentTime * 1_000_000L)
            }
        }

        var fallbackCountBeforeResume = 0
        var fallbackCountAfterResume = 0
        var vsyncCount = 0
        var resumedAtMs: Long? = null

        withContext(recoverableClock) {
            runOverlayFrameLoop(
                stallThresholdMs = 250L,
                fallbackIntervalMs = 33L,
                monotonicClockMs = { testScheduler.currentTime },
                nanoClock = { testScheduler.currentTime * 1_000_000L },
            ) { _, isFallback ->
                if (isFallback) {
                    if (resumedAtMs == null) {
                        fallbackCountBeforeResume++
                        if (fallbackCountBeforeResume == 3) {
                            resumedAtMs = testScheduler.currentTime
                            resumeVsync.complete(Unit)
                        }
                    } else {
                        fallbackCountAfterResume++
                    }
                    true
                } else {
                    vsyncCount++
                    val elapsedSinceResume = testScheduler.currentTime - (resumedAtMs ?: 0L)
                    elapsedSinceResume < 350L
                }
            }
        }

        assertEquals(3, fallbackCountBeforeResume)
        assertEquals(0, fallbackCountAfterResume)
        assertTrue("Expected healthy VSync frames to resume after stall", vsyncCount >= 20)
    }
}
