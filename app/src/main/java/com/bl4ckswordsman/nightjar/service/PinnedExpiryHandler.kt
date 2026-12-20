package com.bl4ckswordsman.nightjar.service

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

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
    private val lockContext: CoroutineContext = EmptyCoroutineContext,
    private val lockScreen: () -> Boolean,
) {
    private sealed interface GuardedLockResult {
        data object Canceled : GuardedLockResult
        data class Attempted(
            val locked: Boolean,
            val keyguardLocked: Boolean,
            val appPinned: Boolean,
        ) : GuardedLockResult
    }

    /**
     * Runs the active-run check, pin/keyguard inspection, and optional [lockScreen] invocation
     * inside a single [lockContext] block so stale-run checks and locking are serialized on the
     * caller's run-lifecycle thread.
     */
    private suspend fun attemptGuardedLock(
        isStillActive: () -> Boolean,
        lockWhenPinned: Boolean = true,
        skipLockIfKeyguardLocked: Boolean = false,
    ): GuardedLockResult = withContext(lockContext) {
        currentCoroutineContext().ensureActive()
        if (!isStillActive()) return@withContext GuardedLockResult.Canceled
        val pinnedBefore = appPinningController.isAppPinned()
        if (pinnedBefore && !lockWhenPinned) {
            return@withContext GuardedLockResult.Attempted(
                locked = false,
                keyguardLocked = false,
                appPinned = true,
            )
        }
        if (skipLockIfKeyguardLocked && appPinningController.isKeyguardLocked()) {
            return@withContext GuardedLockResult.Attempted(
                locked = false,
                keyguardLocked = true,
                appPinned = false,
            )
        }
        val locked = lockScreen()
        GuardedLockResult.Attempted(
            locked = locked,
            keyguardLocked = appPinningController.isKeyguardLocked(),
            appPinned = pinnedBefore || appPinningController.isAppPinned(),
        )
    }

    /**
     * Evaluates pinned state on timer expiry:
     * - If the run is no longer active before unpinning or locking: return
     *   [ExpiryOutcome.CANCELED] without performing that action.
     * - If protection is disabled or no app is pinned: lock on [lockContext] ->
     *   [ExpiryOutcome.LOCKED_NORMALLY] (or [ExpiryOutcome.LOCK_FAILED] if locking fails while
     *   unlocked). If protection is enabled and an app becomes pinned before or during locking,
     *   return [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH] (or
     *   [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED]).
     * - If Shizuku unpin is allowed ([allowShizukuUnpin]) and succeeds with no pin active before
     *   or after locking on [lockContext]: return [ExpiryOutcome.UNPINNED_AND_LOCKED] (or
     *   [ExpiryOutcome.LOCK_FAILED] if locking fails while unlocked).
     * - Otherwise (Shizuku disallowed, unavailable, or failed to exit pinning): skip Shizuku if
     *   disallowed, attempt to turn the screen off now, and return
     *   [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH] (or
     *   [ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED] so the caller reports the lock
     *   failure while still attaching and retaining the shield).
     */
    suspend fun handleExpiry(
        pinnedProtectionEnabled: Boolean,
        allowShizukuUnpin: Boolean = pinnedProtectionEnabled,
        isStillActive: () -> Boolean = { true },
    ): ExpiryOutcome {
        if (!pinnedProtectionEnabled || !appPinningController.isAppPinned()) {
            return when (val result = attemptGuardedLock(isStillActive)) {
                GuardedLockResult.Canceled -> ExpiryOutcome.CANCELED
                is GuardedLockResult.Attempted -> {
                    val locked = result.locked || result.keyguardLocked
                    if (pinnedProtectionEnabled && result.appPinned) {
                        if (locked) {
                            ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH
                        } else {
                            ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED
                        }
                    } else if (locked) {
                        ExpiryOutcome.LOCKED_NORMALLY
                    } else {
                        ExpiryOutcome.LOCK_FAILED
                    }
                }
            }
        }

        val unpinned = if (allowShizukuUnpin) {
            val activeBeforeUnpin = withContext(lockContext) {
                currentCoroutineContext().ensureActive()
                isStillActive()
            }
            if (!activeBeforeUnpin) return ExpiryOutcome.CANCELED

            val result = appPinningController.tryUnpinViaShizuku()
            currentCoroutineContext().ensureActive()
            result
        } else {
            false
        }

        return when (val result = attemptGuardedLock(isStillActive)) {
            GuardedLockResult.Canceled -> ExpiryOutcome.CANCELED
            is GuardedLockResult.Attempted -> {
                val locked = result.locked || result.keyguardLocked
                if (unpinned && !result.appPinned) {
                    if (locked) ExpiryOutcome.UNPINNED_AND_LOCKED else ExpiryOutcome.LOCK_FAILED
                } else if (locked) {
                    ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH
                } else {
                    ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED
                }
            }
        }
    }

    /**
     * Monitors [AppPinningController.isAppPinned] until the app is unpinned, pausing polling
     * completely while [screenInteractive] is `false` to avoid waking the device when asleep.
     *
     * Once unpinned, waits [postUnpinSettleMs] for Android's own unpin keyguard transition and
     * runs the [isStillActive] check, keyguard check, and [lockScreen] call atomically on
     * [lockContext] if the keyguard is not yet locked and the run is still active.
     */
    suspend fun awaitUnpinAndLock(
        screenInteractive: StateFlow<Boolean>,
        pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
        postUnpinSettleMs: Long = DEFAULT_POST_UNPIN_SETTLE_MS,
        isStillActive: () -> Boolean = { true },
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

            when (
                val result = attemptGuardedLock(
                    isStillActive = isStillActive,
                    lockWhenPinned = false,
                    skipLockIfKeyguardLocked = true,
                )
            ) {
                GuardedLockResult.Canceled -> return UnpinWatchOutcome.CANCELED
                is GuardedLockResult.Attempted -> {
                    if (result.appPinned) {
                        continue
                    }
                    return if (result.locked || result.keyguardLocked) {
                        UnpinWatchOutcome.LOCKED
                    } else {
                        UnpinWatchOutcome.LOCK_FAILED
                    }
                }
            }
        }
        return UnpinWatchOutcome.CANCELED
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 250L
        const val DEFAULT_POST_UNPIN_SETTLE_MS = 150L
    }
}
