package com.bl4ckswordsman.nightjar.service

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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
     * - If protection is disabled or no app is pinned: lock immediately -> [ExpiryOutcome.LOCKED_NORMALLY].
     * - If Shizuku unpin succeeds and exits pinning: lock immediately -> [ExpiryOutcome.UNPINNED_AND_LOCKED].
     * - Otherwise: turn screen off now and return [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH].
     */
    suspend fun handleExpiry(pinnedProtectionEnabled: Boolean): ExpiryOutcome {
        if (!pinnedProtectionEnabled || !appPinningController.isAppPinned()) {
            lockScreen()
            return ExpiryOutcome.LOCKED_NORMALLY
        }

        if (appPinningController.tryUnpinViaShizuku()) {
            lockScreen()
            return ExpiryOutcome.UNPINNED_AND_LOCKED
        }

        lockScreen()
        return ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH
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
    ) {
        while (currentCoroutineContext().isActive) {
            if (!appPinningController.isAppPinned()) break
            if (!screenInteractive.value) {
                screenInteractive.first { it }
            } else {
                delay(pollIntervalMs)
            }
        }

        if (!currentCoroutineContext().isActive || appPinningController.isAppPinned()) return

        if (postUnpinSettleMs > 0L) {
            delay(postUnpinSettleMs)
        }
        if (!appPinningController.isKeyguardLocked()) {
            lockScreen()
        }
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 250L
        const val DEFAULT_POST_UNPIN_SETTLE_MS = 150L
    }
}
