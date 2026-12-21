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

    // ── resolvePinnedExpiryPolicy ─────────────────────────────────────────────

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
    fun `resolvePinnedExpiryPolicy enables shield and Shizuku when key is unset`() = runTest {
        val dataSource = fakeDataSource(flowOf(preferencesOf()))
        assertEquals(
            LockTimerService.Companion.PinnedExpiryPolicy(
                shieldAndWatchEnabled = true,
                allowShizukuUnpin = true,
            ),
            LockTimerService.resolvePinnedExpiryPolicy(dataSource),
        )
    }

    @Test
    fun `resolvePinnedExpiryPolicy respects explicit opt-out`() = runTest {
        val dataSource = fakeDataSource(
            flowOf(preferencesOf(TimerPreferenceKeys.PINNED_APP_PROTECTION_ENABLED to false))
        )
        assertEquals(
            LockTimerService.Companion.PinnedExpiryPolicy(
                shieldAndWatchEnabled = false,
                allowShizukuUnpin = false,
            ),
            LockTimerService.resolvePinnedExpiryPolicy(dataSource),
        )
    }

    @Test
    fun `resolvePinnedExpiryPolicy keeps shield without Shizuku on IOException`() = runTest {
        val dataSource = fakeDataSource(flow { throw IOException("corrupt datastore") })
        assertEquals(
            LockTimerService.Companion.PinnedExpiryPolicy(
                shieldAndWatchEnabled = true,
                allowShizukuUnpin = false,
            ),
            LockTimerService.resolvePinnedExpiryPolicy(dataSource),
        )
    }

    @Test
    fun `resolvePinnedExpiryPolicy keeps shield without Shizuku on unexpected exception`() = runTest {
        val dataSource = fakeDataSource(flow { throw IllegalStateException("unexpected error") })
        assertEquals(
            LockTimerService.Companion.PinnedExpiryPolicy(
                shieldAndWatchEnabled = true,
                allowShizukuUnpin = false,
            ),
            LockTimerService.resolvePinnedExpiryPolicy(dataSource),
        )
    }

    @Test(expected = CancellationException::class)
    fun `resolvePinnedExpiryPolicy rethrows CancellationException`() = runTest {
        val dataSource = fakeDataSource(flow { throw CancellationException("canceled") })
        LockTimerService.resolvePinnedExpiryPolicy(dataSource)
    }

    // ── PIN / credential verification extras and guards ───────────────────────

    @Test
    fun `startIntent stores requirePinToStop only when commitmentMode is enabled`() {
        val committedWithPin = LockTimerService.startIntent(
            context = context,
            durationSeconds = 120L,
            commitmentMode = true,
            requirePinToStop = true,
        )
        assertTrue(committedWithPin.getBooleanExtra(LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, false))

        val uncommittedWithPin = LockTimerService.startIntent(
            context = context,
            durationSeconds = 120L,
            commitmentMode = false,
            requirePinToStop = true,
        )
        assertFalse(uncommittedWithPin.getBooleanExtra(LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, true))
    }

    @Test
    fun `stopIntent stores credentialVerified extra`() {
        val defaultStop = LockTimerService.stopIntent(context, force = true)
        assertFalse(defaultStop.getBooleanExtra(LockTimerService.EXTRA_CREDENTIAL_VERIFIED, true))

        val verifiedStop = LockTimerService.stopIntent(
            context = context,
            force = true,
            credentialVerified = true,
        )
        assertTrue(verifiedStop.getBooleanExtra(LockTimerService.EXTRA_CREDENTIAL_VERIFIED, false))
    }

    @Test
    fun `shouldHandleStopCommand enforces credentialVerified for committed PIN runs on secure devices`() {
        val running = TimerState.Running(
            totalSeconds = 60L,
            remainingSeconds = 30L,
            startedAtMillis = 1_000L,
        )

        // Secure device with PIN required rejects unverified forced stop
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = running,
                requirePinToStop = true,
                deviceSecure = true,
                credentialVerified = false,
            )
        )

        // Verified forced stop succeeds
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = running,
                requirePinToStop = true,
                deviceSecure = true,
                credentialVerified = true,
            )
        )

        // Unsecured device fail-safe allows forced stop even without credentialVerified
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = true,
                activeRunId = 1L,
                activeStartedAtMillis = 1_000L,
                commitmentMode = true,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = running,
                requirePinToStop = true,
                deviceSecure = false,
                credentialVerified = false,
            )
        )
    }

    @Test
    fun `shouldHandleStopCommand enforces restored commitment and PIN policy on orphaned Running state`() {
        val committedPinOrphan = TimerState.Running(
            totalSeconds = 300L,
            remainingSeconds = 200L,
            startedAtMillis = 1_000L,
            commitmentMode = true,
            requirePinToStop = true,
        )
        val committedUnknownPinOrphan = TimerState.Running(
            totalSeconds = 300L,
            remainingSeconds = 200L,
            startedAtMillis = 1_000L,
            commitmentMode = true,
            requirePinToStop = null,
        )

        // Unforced notification cancel must be rejected
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = false,
                expectedStartedAtMillis = LockTimerService.NO_EXPECTED_STARTED_AT,
                repositoryState = committedPinOrphan,
                deviceSecure = true,
                credentialVerified = false,
            )
        )

        // Unverified forced stop on secure device must be rejected (explicit true and unknown null)
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = committedPinOrphan,
                deviceSecure = true,
                credentialVerified = false,
            )
        )
        assertFalse(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = committedUnknownPinOrphan,
                deviceSecure = true,
                credentialVerified = false,
            )
        )

        // Verified forced stop succeeds for matching timestamp
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = committedPinOrphan,
                deviceSecure = true,
                credentialVerified = true,
            )
        )

        // Unsecured device fail-safe allows forced stop without credentialVerified
        assertTrue(
            LockTimerService.shouldHandleStopCommand(
                countdownActive = false,
                activeRunId = 0L,
                activeStartedAtMillis = 0L,
                commitmentMode = false,
                force = true,
                expectedStartedAtMillis = 1_000L,
                repositoryState = committedPinOrphan,
                deviceSecure = false,
                credentialVerified = false,
            )
        )
    }
}
