package com.bl4ckswordsman.nightjar.service

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import com.bl4ckswordsman.nightjar.data.TimerPreferenceKeys
import com.bl4ckswordsman.nightjar.data.TimerPreferencesDataSource
import com.bl4ckswordsman.nightjar.data.TimerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException

/**
 * Unit tests for [LockTimerService.startIntent] and [LockTimerService.stopIntent].
 *
 * These factory methods build the [Intent] objects that callers send to the foreground service.
 * Testing them in isolation ensures the correct action string, component class, and extras are
 * always set — catching any future refactors that silently break callers.
 */
@RunWith(RobolectricTestRunner::class)
class LockTimerServiceIntentTest {

    private val context get() = RuntimeEnvironment.getApplication()

    // ── startIntent ───────────────────────────────────────────────────────────

    @Test
    fun `startIntent sets ACTION_START as the intent action`() {
        val intent = LockTimerService.startIntent(context, durationSeconds = 60)
        assertEquals(LockTimerService.ACTION_START, intent.action)
    }

    @Test
    fun `startIntent targets LockTimerService component`() {
        val intent = LockTimerService.startIntent(context, durationSeconds = 60)
        assertEquals(LockTimerService::class.java.name, intent.component?.className)
    }

    @Test
    fun `startIntent stores the supplied durationSeconds extra`() {
        val expectedDuration = 3_600L
        val intent = LockTimerService.startIntent(context, durationSeconds = expectedDuration)
        assertEquals(
            expectedDuration,
            intent.getLongExtra(LockTimerService.EXTRA_DURATION_SECONDS, -1L)
        )
    }

    @Test
    fun `startIntent stores commitmentMode extra as false by default`() {
        val intent = LockTimerService.startIntent(context, durationSeconds = 120)
        assertFalse(intent.getBooleanExtra(LockTimerService.EXTRA_COMMITMENT_MODE, true))
    }

    @Test
    fun `startIntent stores commitmentMode extra as true when explicitly set`() {
        val intent = LockTimerService.startIntent(
            context,
            durationSeconds = 120,
            commitmentMode = true
        )
        assertTrue(intent.getBooleanExtra(LockTimerService.EXTRA_COMMITMENT_MODE, false))
    }

    // ── stopIntent ────────────────────────────────────────────────────────────

    @Test
    fun `stopIntent sets ACTION_STOP as the intent action`() {
        val intent = LockTimerService.stopIntent(context)
        assertEquals(LockTimerService.ACTION_STOP, intent.action)
    }

    @Test
    fun `stopIntent targets LockTimerService component`() {
        val intent = LockTimerService.stopIntent(context)
        assertEquals(LockTimerService::class.java.name, intent.component?.className)
    }

    @Test
    fun `stopIntent stores force extra as false by default`() {
        val intent = LockTimerService.stopIntent(context)
        assertFalse(intent.getBooleanExtra(LockTimerService.EXTRA_FORCE_STOP, true))
    }

    @Test
    fun `stopIntent stores force extra as true when explicitly set`() {
        val intent = LockTimerService.stopIntent(context, force = true)
        assertTrue(intent.getBooleanExtra(LockTimerService.EXTRA_FORCE_STOP, false))
    }

    @Test
    fun `stopIntent omits expectedStartedAtMillis by default and stores it when supplied`() {
        val defaultIntent = LockTimerService.stopIntent(context, force = true)
        assertFalse(defaultIntent.hasExtra(LockTimerService.EXTRA_EXPECTED_STARTED_AT_MILLIS))

        val scopedIntent = LockTimerService.stopIntent(
            context = context,
            force = true,
            expectedStartedAtMillis = 12_345L,
        )
        assertEquals(
            12_345L,
            scopedIntent.getLongExtra(LockTimerService.EXTRA_EXPECTED_STARTED_AT_MILLIS, -1L),
        )
    }

    // ── shouldHandleStopCommand ───────────────────────────────────────────────

    @Test
    fun `shouldHandleStopCommand rejects forced stop when live run is Finished or PinnedShield`() {
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = TimerState.Finished,
            )
        )
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = TimerState.PinnedShield,
            )
        )
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = TimerState.Running(
                    totalSeconds = 60L,
                    remainingSeconds = 30L,
                    startedAtMillis = 1_000L,
                ),
            )
        )
    }

    @Test
    fun `shouldHandleStopCommand allows stopping orphaned restored Running timer matching timestamp`() {
        val restored = TimerState.Running(
            totalSeconds = 300L,
            remainingSeconds = 200L,
            startedAtMillis = 1_000L,
        )
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = false,
                expectedStartedAtMillis = 1_000L,
                repositoryState = restored,
            )
        )
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = false,
                expectedStartedAtMillis = LockTimerService.NO_EXPECTED_STARTED_AT,
                repositoryState = restored,
            )
        )
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = false,
                expectedStartedAtMillis = 2_000L,
                repositoryState = restored,
            )
        )
    }

    @Test
    fun `shouldHandleStopCommand rejects forced stop when expectedStartedAtMillis does not match`() {
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 2_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = TimerState.Running(
                    totalSeconds = 60L,
                    remainingSeconds = 30L,
                    startedAtMillis = 2_000L,
                ),
            )
        )
    }

    @Test
    fun `shouldHandleStopCommand accepts forced stop for matching active run and enforces commitment mode`() {
        val running = TimerState.Running(
            totalSeconds = 60L,
            remainingSeconds = 30L,
            startedAtMillis = 1_000L,
        )
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = running,
            )
        )
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = false,
                expectedStartedAtMillis = 1_000L,
                repositoryState = running,
            )
        )
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = false,
                force = false,
                expectedStartedAtMillis = LockTimerService.NO_EXPECTED_STARTED_AT,
                repositoryState = running,
            )
        )
    }

    // ── resolvePinnedProtectionEnabledForExpiry ───────────────────────────────

    private fun fakeDataSource(flow: Flow<Preferences>): TimerPreferencesDataSource =
        TimerPreferencesDataSource(
            object : DataStore<Preferences> {
                override val data: Flow<Preferences> = flow
                override suspend fun updateData(
                    transform: suspend (t: Preferences) -> Preferences
                ): Preferences = throw UnsupportedOperationException()
            }
        )

    @Test
    fun `resolvePinnedProtectionEnabledForExpiry returns true when key is unset`() = runTest {
        val dataSource = fakeDataSource(flowOf(preferencesOf()))
        assertTrue(LockTimerService.resolvePinnedProtectionEnabledForExpiry(dataSource))
    }

    @Test
    fun `resolvePinnedProtectionEnabledForExpiry respects explicit opt-out`() = runTest {
        val dataSource = fakeDataSource(
            flowOf(preferencesOf(TimerPreferenceKeys.PINNED_APP_PROTECTION_ENABLED to false))
        )
        assertFalse(LockTimerService.resolvePinnedProtectionEnabledForExpiry(dataSource))
    }

    @Test
    fun `resolvePinnedProtectionEnabledForExpiry fails closed on IOException`() = runTest {
        val dataSource = fakeDataSource(flow { throw IOException("corrupt datastore") })
        assertFalse(LockTimerService.resolvePinnedProtectionEnabledForExpiry(dataSource))
    }

    @Test
    fun `resolvePinnedProtectionEnabledForExpiry fails closed on unexpected exception`() = runTest {
        val dataSource = fakeDataSource(flow { throw IllegalStateException("unexpected error") })
        assertFalse(LockTimerService.resolvePinnedProtectionEnabledForExpiry(dataSource))
    }

    @Test(expected = CancellationException::class)
    fun `resolvePinnedProtectionEnabledForExpiry rethrows CancellationException`() = runTest {
        val dataSource = fakeDataSource(flow { throw CancellationException("canceled") })
        LockTimerService.resolvePinnedProtectionEnabledForExpiry(dataSource)
    }
}
