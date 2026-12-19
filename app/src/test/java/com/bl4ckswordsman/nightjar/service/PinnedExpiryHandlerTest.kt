package com.bl4ckswordsman.nightjar.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PinnedExpiryHandlerTest {

    private class FakeAppPinningController(
        var pinned: Boolean = false,
        var keyguardLocked: Boolean = false,
        var screenInteractive: Boolean = true,
        var currentShizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
        var unpinResult: Boolean = false,
    ) : AppPinningController {
        var unpinCalls = 0
        var pinnedChecks = 0

        override fun isAppPinned(): Boolean {
            pinnedChecks++
            return pinned
        }

        override fun isKeyguardLocked(): Boolean = keyguardLocked
        override fun isScreenInteractive(): Boolean = screenInteractive
        override fun getShizukuStatus(): ShizukuStatus = currentShizukuStatus
        override fun requestShizukuPermission(requestCode: Int) = Unit

        override suspend fun tryUnpinViaShizuku(): Boolean {
            unpinCalls++
            if (unpinResult) {
                pinned = false
            }
            return unpinResult
        }

        override fun registerShizukuListeners(
            onBinderChanged: () -> Unit,
            onPermissionResult: (requestCode: Int, grantResult: Int) -> Unit,
        ): () -> Unit = {}
    }

    @Test
    fun `when app is not pinned locks normally without calling Shizuku`() = runTest {
        val controller = FakeAppPinningController(pinned = false, unpinResult = true)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(pinnedProtectionEnabled = true)

        assertEquals(ExpiryOutcome.LOCKED_NORMALLY, outcome)
        assertEquals(0, controller.unpinCalls)
        assertEquals(1, lockCount)
    }

    @Test
    fun `when protection disabled locks normally even if app is pinned`() = runTest {
        val controller = FakeAppPinningController(pinned = true, unpinResult = true)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(pinnedProtectionEnabled = false)

        assertEquals(ExpiryOutcome.LOCKED_NORMALLY, outcome)
        assertEquals(0, controller.unpinCalls)
        assertEquals(1, lockCount)
    }

    @Test
    fun `when pinned and Shizuku unpin succeeds returns UNPINNED_AND_LOCKED and locks once`() = runTest {
        val controller = FakeAppPinningController(
            pinned = true,
            currentShizukuStatus = ShizukuStatus.AUTHORIZED,
            unpinResult = true,
        )
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(pinnedProtectionEnabled = true)

        assertEquals(ExpiryOutcome.UNPINNED_AND_LOCKED, outcome)
        assertEquals(1, controller.unpinCalls)
        assertEquals(1, lockCount)
    }

    @Test
    fun `when pinned and Shizuku fails turns screen off and requires shield`() = runTest {
        val controller = FakeAppPinningController(
            pinned = true,
            currentShizukuStatus = ShizukuStatus.NOT_INSTALLED,
            unpinResult = false,
        )
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(pinnedProtectionEnabled = true)

        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH, outcome)
        assertEquals(1, controller.unpinCalls)
        assertEquals(1, lockCount)
    }

    @Test
    fun `awaitUnpinAndLock pauses while screen off and locks when unpinned with keyguard unlocked`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = false)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }
        val screenInteractive = MutableStateFlow(false)

        val job = launch {
            handler.awaitUnpinAndLock(
                screenInteractive = screenInteractive,
                pollIntervalMs = 250L,
                postUnpinSettleMs = 150L,
            )
        }

        // Screen off: must do only the initial check and never poll in a loop
        runCurrent()
        val checksWhileOff = controller.pinnedChecks
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(checksWhileOff, controller.pinnedChecks)
        assertTrue(job.isActive)
        assertEquals(0, lockCount)

        // Screen turns on, user unpins
        screenInteractive.value = true
        runCurrent()
        controller.pinned = false
        advanceTimeBy(250L)
        runCurrent()
        advanceTimeBy(150L)
        runCurrent()

        assertFalse(job.isActive)
        assertEquals(1, lockCount)
    }

    @Test
    fun `awaitUnpinAndLock does not double lock when Android already locked keyguard on unpin`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = true)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }
        val screenInteractive = MutableStateFlow(true)

        val job = launch {
            handler.awaitUnpinAndLock(
                screenInteractive = screenInteractive,
                pollIntervalMs = 250L,
                postUnpinSettleMs = 150L,
            )
        }

        runCurrent()
        controller.pinned = false
        advanceTimeBy(450L)
        runCurrent()

        assertFalse(job.isActive)
        assertEquals(0, lockCount)
    }
}
