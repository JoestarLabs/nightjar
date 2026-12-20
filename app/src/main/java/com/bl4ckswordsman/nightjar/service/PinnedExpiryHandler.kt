package com.bl4ckswordsman.nightjar.service

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

/**
 * Result of executing timer-expiry handling with pinned-app protection.
 */
enum class ExpiryOutcome {
    LOCKED_NORMALLY,
    UNPINNED_AND_LOCKED,
    REQUIRES_SHIELD_AND_WATCH,
    REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED,
    LOCK_FAILED,
    CANCELED,
}

/**
 * Result of monitoring a pinned app until unpin and ensuring the screen locks.
 */
enum class UnpinWatchOutcome {
    LOCKED,
    LOCK_FAILED,
    CANCELED,
}

/**
 * Pure, unit-testable coordinator deciding how timer expiry behaves when an app may be pinned.
 */
class PinnedExpiryHandler(
    private val appPinningController: AppPinningController,
    private val lockScreen: () -> Boolean,
) {
    /**
     * Evaluates pinned state on timer expiry:
     * - If the run is no longer active before locking: return [ExpiryOutcome.CANCELED] without locking.
     * - If protection is disabled or no app is pinned: lock immediately -> [ExpiryOutcome.LOCKED_NORMALLY]
     *   (or [ExpiryOutcome.LOCK_FAILED] if locking fails while unlocked).
     * - If Shizuku unpin succeeds and exits pinning: lock immediately -> [ExpiryOutcome.UNPINNED_AND_LOCKED]
     *   (or [ExpiryOutcome.LOCK_FAILED] if locking fails while unlocked).
     * - Otherwise: attempt to turn the screen off now and return [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH]
     *   (or [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED] so the caller reports the lock failure
     *   while still attaching and retaining the shield).
     */
    suspend fun handleExpiry(
        pinnedProtectionEnabled: Boolean,
        isStillActive: () -> Boolean = { true },
    ): ExpiryOutcome {
        if (!pinnedProtectionEnabled || !appPinningController.isAppPinned()) {
            currentCoroutineContext().ensureActive()
            if (!isStillActive()) return ExpiryOutcome.CANCELED
            return if (lockScreen() || appPinningController.isKeyguardLocked()) {
                ExpiryOutcome.LOCKED_NORMALLY
            } else {
                ExpiryOutcome.LOCK_FAILED
            }
        }

        val unpinned = appPinningController.tryUnpinViaShizuku()
        currentCoroutineContext().ensureActive()
        if (!isStillActive()) return ExpiryOutcome.CANCELED

        if (unpinned) {
            return if (lockScreen() || appPinningController.isKeyguardLocked()) {
                ExpiryOutcome.UNPINNED_AND_LOCKED
            } else {
                ExpiryOutcome.LOCK_FAILED
            }
        }

        return if (lockScreen() || appPinningController.isKeyguardLocked()) {
            ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH
        } else {
            ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED
        }
    }

    /**
     * Monitors [AppPinningController.isAppPinned] until the app is unpinned, pausing polling
     * completely while [screenInteractive] is `false` to avoid waking the device when asleep.
     *
     * Once unpinned, waits [postUnpinSettleMs] for Android's own unpin keyguard transition and
     * calls [lockScreen] if the keyguard is not yet locked.
     */
    suspend fun awaitUnpinAndLock(
        screenInteractive: StateFlow<Boolean>,
        pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
        postUnpinSettleMs: Long = DEFAULT_POST_UNPIN_SETTLE_MS,
    ): UnpinWatchOutcome {
        while (currentCoroutineContext().isActive) {
            if (appPinningController.isAppPinned()) {
                if (!screenInteractive.value) {
                    screenInteractive.first { it }
                } else {
                    delay(pollIntervalMs)
                }
                continue
            }

            if (postUnpinSettleMs > 0L) {
                delay(postUnpinSettleMs)
            }
            if (!currentCoroutineContext().isActive) return UnpinWatchOutcome.CANCELED
            if (appPinningController.isAppPinned()) {
                continue
            }

            if (appPinningController.isKeyguardLocked()) {
                return UnpinWatchOutcome.LOCKED
            }
            val locked = lockScreen()
            if (appPinningController.isAppPinned()) {
                continue
            }
            return if (locked || appPinningController.isKeyguardLocked()) {
                UnpinWatchOutcome.LOCKED
            } else {
                UnpinWatchOutcome.LOCK_FAILED
            }
        }
        return UnpinWatchOutcome.CANCELED
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 250L
        const val DEFAULT_POST_UNPIN_SETTLE_MS = 150L
    }
}
