package com.bl4ckswordsman.nightjar.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors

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
    fun `when lockScreen fails with unlocked keyguard returns LOCK_FAILED on all handleExpiry branches`() = runTest {
        // Normal / unpinned
        val unpinned = FakeAppPinningController(pinned = false, keyguardLocked = false)
        val unpinnedHandler = PinnedExpiryHandler(unpinned) { false }
        assertEquals(ExpiryOutcome.LOCK_FAILED, unpinnedHandler.handleExpiry(pinnedProtectionEnabled = true))

        // Shizuku unpin succeeded
        val shizukuUnpinned = FakeAppPinningController(
            pinned = true,
            keyguardLocked = false,
            currentShizukuStatus = ShizukuStatus.AUTHORIZED,
            unpinResult = true,
        )
        val shizukuHandler = PinnedExpiryHandler(shizukuUnpinned) { false }
        assertEquals(ExpiryOutcome.LOCK_FAILED, shizukuHandler.handleExpiry(pinnedProtectionEnabled = true))

        // Pinned fallback must retain the shield requirement even when lockScreen fails
        val pinnedFallback = FakeAppPinningController(
            pinned = true,
            keyguardLocked = false,
            currentShizukuStatus = ShizukuStatus.NOT_INSTALLED,
            unpinResult = false,
        )
        val fallbackHandler = PinnedExpiryHandler(pinnedFallback) { false }
        assertEquals(
            ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED,
            fallbackHandler.handleExpiry(pinnedProtectionEnabled = true),
        )
    }

    @Test
    fun `when run becomes inactive during Shizuku unpin returns CANCELED without locking`() = runTest {
        var stillActive = true
        val controller = object : AppPinningController {
            override fun isAppPinned(): Boolean = true
            override fun isKeyguardLocked(): Boolean = false
            override fun isScreenInteractive(): Boolean = true
            override fun getShizukuStatus(): ShizukuStatus = ShizukuStatus.AUTHORIZED
            override fun requestShizukuPermission(requestCode: Int) = Unit
            override suspend fun tryUnpinViaShizuku(): Boolean {
                stillActive = false
                return false
            }
            override fun registerShizukuListeners(
                onBinderChanged: () -> Unit,
                onPermissionResult: (Int, Int) -> Unit,
            ): () -> Unit = {}
        }
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(
            pinnedProtectionEnabled = true,
            isStillActive = { stillActive },
        )

        assertEquals(ExpiryOutcome.CANCELED, outcome)
        assertEquals(0, lockCount)
    }

    @Test
    fun `when keyguard is already locked handleExpiry still succeeds even if lockScreen returns false`() = runTest {
        val unpinned = FakeAppPinningController(pinned = false, keyguardLocked = true)
        val unpinnedHandler = PinnedExpiryHandler(unpinned) { false }
        assertEquals(ExpiryOutcome.LOCKED_NORMALLY, unpinnedHandler.handleExpiry(pinnedProtectionEnabled = true))

        val shizukuUnpinned = FakeAppPinningController(
            pinned = true,
            keyguardLocked = true,
            currentShizukuStatus = ShizukuStatus.AUTHORIZED,
            unpinResult = true,
        )
        val shizukuHandler = PinnedExpiryHandler(shizukuUnpinned) { false }
        assertEquals(ExpiryOutcome.UNPINNED_AND_LOCKED, shizukuHandler.handleExpiry(pinnedProtectionEnabled = true))
    }

    @Test
    fun `awaitUnpinAndLock pauses while screen off and locks when unpinned with keyguard unlocked`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = false)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }
        val screenInteractive = MutableStateFlow(false)
        var outcome: UnpinWatchOutcome? = null

        val job = launch {
            outcome = handler.awaitUnpinAndLock(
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
        assertEquals(UnpinWatchOutcome.LOCKED, outcome)
    }

    @Test
    fun `awaitUnpinAndLock does not double lock when Android already locked keyguard on unpin`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = true)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }
        val screenInteractive = MutableStateFlow(true)
        var outcome: UnpinWatchOutcome? = null

        val job = launch {
            outcome = handler.awaitUnpinAndLock(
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
        assertEquals(UnpinWatchOutcome.LOCKED, outcome)
    }

    @Test
    fun `awaitUnpinAndLock returns LOCK_FAILED when lockScreen fails after unpin with keyguard unlocked`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = false)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; false }
        val screenInteractive = MutableStateFlow(true)
        var outcome: UnpinWatchOutcome? = null

        val job = launch {
            outcome = handler.awaitUnpinAndLock(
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
        assertEquals(1, lockCount)
        assertEquals(UnpinWatchOutcome.LOCK_FAILED, outcome)
    }

    @Test
    fun `awaitUnpinAndLock stays active when re-pinned during settle delay and locks on later unpin`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = false)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }
        val screenInteractive = MutableStateFlow(true)
        var outcome: UnpinWatchOutcome? = null

        val job = launch {
            outcome = handler.awaitUnpinAndLock(
                screenInteractive = screenInteractive,
                pollIntervalMs = 250L,
                postUnpinSettleMs = 150L,
            )
        }

        // Initial unpin detected, enters settle delay
        runCurrent()
        controller.pinned = false
        advanceTimeBy(250L)
        runCurrent()

        // Device re-pins during the 150ms settle window
        controller.pinned = true
        advanceTimeBy(150L)
        runCurrent()
        assertTrue(job.isActive)
        assertEquals(0, lockCount)

        // Later manual unpin completes the watch and locks
        controller.pinned = false
        advanceTimeBy(250L)
        runCurrent()
        advanceTimeBy(150L)
        runCurrent()

        assertFalse(job.isActive)
        assertEquals(1, lockCount)
        assertEquals(UnpinWatchOutcome.LOCKED, outcome)
    }

    @Test
    fun `when successor pin appears after Shizuku unpin before lock requires shield and watch`() = runTest {
        val controller = object : AppPinningController {
            private var checkCount = 0
            override fun isAppPinned(): Boolean {
                checkCount++
                // Initial handleExpiry check: pinned; recheck before lock after unpin: re-pinned
                return checkCount >= 1
            }

            override fun isKeyguardLocked(): Boolean = false
            override fun isScreenInteractive(): Boolean = true
            override fun getShizukuStatus(): ShizukuStatus = ShizukuStatus.AUTHORIZED
            override fun requestShizukuPermission(requestCode: Int) = Unit
            override suspend fun tryUnpinViaShizuku(): Boolean = true
            override fun registerShizukuListeners(
                onBinderChanged: () -> Unit,
                onPermissionResult: (Int, Int) -> Unit,
            ): () -> Unit = {}
        }

        var lockCount = 0
        val lockedHandler = PinnedExpiryHandler(controller) { lockCount++; true }
        val lockedOutcome = lockedHandler.handleExpiry(pinnedProtectionEnabled = true)
        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH, lockedOutcome)
        assertEquals(1, lockCount)

        val failedHandler = PinnedExpiryHandler(controller) { false }
        val failedOutcome = failedHandler.handleExpiry(pinnedProtectionEnabled = true)
        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED, failedOutcome)
    }

    @Test
    fun `when successor pin appears during lock after Shizuku unpin requires shield and watch`() = runTest {
        val controller = FakeAppPinningController(
            pinned = true,
            keyguardLocked = false,
            currentShizukuStatus = ShizukuStatus.AUTHORIZED,
            unpinResult = true,
        )
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) {
            lockCount++
            // Simulate a successor pin taking effect while lockScreen executes
            controller.pinned = true
            true
        }

        val outcome = handler.handleExpiry(pinnedProtectionEnabled = true)

        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH, outcome)
        assertEquals(1, controller.unpinCalls)
        assertEquals(1, lockCount)
    }

    @Test
    fun `when app becomes pinned during normal lock with protection enabled requires shield and watch`() = runTest {
        val controller = FakeAppPinningController(pinned = false, keyguardLocked = false)
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) {
            lockCount++
            controller.pinned = true
            true
        }

        val outcome = handler.handleExpiry(pinnedProtectionEnabled = true)

        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH, outcome)
        assertEquals(0, controller.unpinCalls)
        assertEquals(1, lockCount)
    }

    @Test
    fun `when run is already inactive before Shizuku unpin returns CANCELED without unpin or lock`() = runTest {
        val controller = FakeAppPinningController(
            pinned = true,
            currentShizukuStatus = ShizukuStatus.AUTHORIZED,
            unpinResult = true,
        )
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(
            pinnedProtectionEnabled = true,
            isStillActive = { false },
        )

        assertEquals(ExpiryOutcome.CANCELED, outcome)
        assertEquals(0, controller.unpinCalls)
        assertEquals(0, lockCount)
    }

    @Test
    fun `handleExpiry and awaitUnpinAndLock run active checks and lockScreen on lockContext`() = runTest {
        val lockThreadName = "nightjar-lock-context-test"
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, lockThreadName)
        }
        val lockDispatcher = executor.asCoroutineDispatcher()
        try {
            val controller = FakeAppPinningController(
                pinned = true,
                keyguardLocked = false,
                currentShizukuStatus = ShizukuStatus.AUTHORIZED,
                unpinResult = true,
            )
            val observedThreads = mutableListOf<String>()
            val handler = PinnedExpiryHandler(
                appPinningController = controller,
                lockContext = lockDispatcher,
            ) {
                observedThreads += Thread.currentThread().name
                true
            }

            val expiryOutcome = handler.handleExpiry(
                pinnedProtectionEnabled = true,
                isStillActive = {
                    observedThreads += Thread.currentThread().name
                    true
                },
            )
            assertEquals(ExpiryOutcome.UNPINNED_AND_LOCKED, expiryOutcome)
            // Expected: before unpin, before lock, and inside lockScreen
            assertEquals(listOf(lockThreadName, lockThreadName, lockThreadName), observedThreads)

            observedThreads.clear()
            controller.pinned = false
            val watchOutcome = handler.awaitUnpinAndLock(
                screenInteractive = MutableStateFlow(true),
                pollIntervalMs = 0L,
                postUnpinSettleMs = 0L,
                isStillActive = {
                    observedThreads += Thread.currentThread().name
                    true
                },
            )
            assertEquals(UnpinWatchOutcome.LOCKED, watchOutcome)
            assertEquals(listOf(lockThreadName, lockThreadName), observedThreads)
        } finally {
            lockDispatcher.close()
        }
    }

    @Test
    fun `awaitUnpinAndLock returns CANCELED without locking when run becomes inactive after unpin`() = runTest {
        val controller = FakeAppPinningController(pinned = true, keyguardLocked = false)
        var stillActive = true
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }
        val screenInteractive = MutableStateFlow(true)
        var outcome: UnpinWatchOutcome? = null

        val job = launch {
            outcome = handler.awaitUnpinAndLock(
                screenInteractive = screenInteractive,
                pollIntervalMs = 250L,
                postUnpinSettleMs = 150L,
                isStillActive = { stillActive },
            )
        }

        runCurrent()
        controller.pinned = false
        advanceTimeBy(250L)
        runCurrent()
        stillActive = false
        advanceTimeBy(150L)
        runCurrent()

        assertFalse(job.isActive)
        assertEquals(0, lockCount)
        assertEquals(UnpinWatchOutcome.CANCELED, outcome)
    }

    @Test
    fun `when allowShizukuUnpin is false skips Shizuku and keeps shield and watch`() = runTest {
        val controller = FakeAppPinningController(
            pinned = true,
            keyguardLocked = false,
            currentShizukuStatus = ShizukuStatus.AUTHORIZED,
            unpinResult = true,
        )
        var lockCount = 0
        val handler = PinnedExpiryHandler(controller) { lockCount++; true }

        val outcome = handler.handleExpiry(
            pinnedProtectionEnabled = true,
            allowShizukuUnpin = false,
        )

        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH, outcome)
        assertEquals(0, controller.unpinCalls)
        assertEquals(1, lockCount)

        val failingHandler = PinnedExpiryHandler(controller) { false }
        val failedOutcome = failingHandler.handleExpiry(
            pinnedProtectionEnabled = true,
            allowShizukuUnpin = false,
        )
        assertEquals(ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED, failedOutcome)
        assertEquals(0, controller.unpinCalls)

        val canceledOutcome = handler.handleExpiry(
            pinnedProtectionEnabled = true,
            allowShizukuUnpin = false,
            isStillActive = { false },
        )
        assertEquals(ExpiryOutcome.CANCELED, canceledOutcome)
        assertEquals(0, controller.unpinCalls)
        assertEquals(1, lockCount)
    }
}
