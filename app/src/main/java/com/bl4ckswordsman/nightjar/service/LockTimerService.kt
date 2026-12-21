package com.bl4ckswordsman.nightjar.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.IBinder
import android.util.Log
import android.view.Display
import android.view.Surface
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.data.SunsetAnimation
import com.bl4ckswordsman.nightjar.data.TimerPreferencesDataSource
import com.bl4ckswordsman.nightjar.data.TimerRepository
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.receiver.LockDeviceAdminReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Foreground service that runs the countdown timer.
 *
 * Android 14+ foreground service type: [specialUse].
 * Declared use case: "Countdown timer that locks the device screen when it expires."
 *
 * The service uses a coroutine-based countdown loop (no AlarmManager / WorkManager),
 * which is precise for durations up to ~2 hours and survives Doze mode because
 * foreground services are exempt from Doze's idle maintenance windows.
 *
 * Communication back to the UI is via [TimerRepository.timerState] (StateFlow shared
 * with [com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel] through Hilt).
 */
@AndroidEntryPoint
class LockTimerService : Service() {

    @Inject
    lateinit var timerRepository: TimerRepository

    @Inject
    lateinit var sunsetAudioPlayer: SunsetAudioPlayer

    @Inject
    lateinit var appPinningController: AppPinningController

    private val pinnedExpiryHandler by lazy {
        PinnedExpiryHandler(
            appPinningController = appPinningController,
            lockContext = Dispatchers.Main,
        ) {
            LockDeviceAdminReceiver.requestLock(this)
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var timerJob: Job? = null
    private var expiryJob: Job? = null
    private var pinnedWatchJob: Job? = null
    @Volatile
    private var activeRunId = 0L
    private var activeStartedAtMillis = 0L
    private var activeRunStopGate = AtomicBoolean(false)
    private val nm by lazy { getSystemService<NotificationManager>()!! }

    /** Whether cancellation is locked for the current timer run. Set from the start intent. */
    private var commitmentMode = false

    /** Whether stopping a committed run requires device credential verification. */
    private var requirePinToStop = false

    private var overlayManager: ComposeOverlayManager? = null
    private var pinnedShieldManager: PinnedLockShieldManager? = null
    private var screenStateReceiver: BroadcastReceiver? = null
    private val screenInteractiveFlow = MutableStateFlow(true)
    private val notificationFactory by lazy { TimerNotificationFactory(this) }


    // Sensor-based tilt detection
    private val sensorManager by lazy { getSystemService(SENSOR_SERVICE) as SensorManager }
    private val displayManager by lazy { getSystemService(DisplayManager::class.java) }
    private var accelerometer: Sensor? = null
    private val tiltTracker = TiltGravityTracker(seedOnFirstSample = true)

    private fun currentDisplayRotation(): Int =
        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
            tiltTracker.update(event.values[0], event.values[1], currentDisplayRotation())
            if (overlayManager?.isShowing == true) {
                overlayManager?.updateSensors(
                    tilt = tiltTracker.tilt,
                    gravityAngleRad = tiltTracker.gravityAngleRad,
                    linearAccelX = tiltTracker.linearAccelX,
                    linearAccelY = tiltTracker.linearAccelY,
                    rawAccelX = tiltTracker.rawAccelX,
                    rawAccelY = tiltTracker.rawAccelY,
                )
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /** Registers the accelerometer sensor listener for tilt tracking. */
    private fun registerSensor() {
        tiltTracker.reset()
        accelerometer?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    /** Unregisters the accelerometer sensor listener. */
    private fun unregisterSensor() {
        sensorManager.unregisterListener(sensorListener)
    }

    /** Returns whether the application has granted SYSTEM_ALERT_WINDOW permission. */
    private fun hasOverlayPermission(): Boolean {
        return android.provider.Settings.canDrawOverlays(this)
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        overlayManager = ComposeOverlayManager(this)
        pinnedShieldManager = PinnedLockShieldManager(this)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val durationSeconds = intent.getLongExtra(EXTRA_DURATION_SECONDS, 0L)
                commitmentMode = intent.getBooleanExtra(EXTRA_COMMITMENT_MODE, false)
                requirePinToStop = commitmentMode &&
                    intent.getBooleanExtra(EXTRA_REQUIRE_PIN_TO_STOP, false)
                if (durationSeconds > 0) {
                    startTimer(durationSeconds)
                } else {
                    startForeground(NOTIFICATION_ID, notificationFactory.buildFinishedNotification())
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }

            ACTION_STOP -> {
                val force = intent.getBooleanExtra(EXTRA_FORCE_STOP, false)
                val credentialVerified = intent.getBooleanExtra(EXTRA_CREDENTIAL_VERIFIED, false)
                val deviceSecure = getSystemService<KeyguardManager>()?.isDeviceSecure == true
                val expectedStartedAt = intent.getLongExtra(
                    EXTRA_EXPECTED_STARTED_AT_MILLIS,
                    NO_EXPECTED_STARTED_AT,
                )
                val isLiveCountdown = activeRunStopGate.get()
                if (shouldHandleStopCommand(
                        countdownActive = isLiveCountdown,
                        activeRunId = activeRunId,
                        activeStartedAtMillis = activeStartedAtMillis,
                        commitmentMode = commitmentMode,
                        force = force,
                        expectedStartedAtMillis = expectedStartedAt,
                        repositoryState = timerRepository.currentState,
                        requirePinToStop = requirePinToStop,
                        deviceSecure = deviceSecure,
                        credentialVerified = credentialVerified,
                    )
                ) {
                    if (!isLiveCountdown || activeRunStopGate.compareAndSet(true, false)) {
                        stopTimer()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayManager?.onConfigurationChanged()
        pinnedShieldManager?.onConfigurationChanged()
    }

    override fun onDestroy() {
        activeRunStopGate.set(false)
        timerJob?.cancel()
        expiryJob?.cancel()
        expiryJob = null
        cleanupPinnedShield()
        stopSunsetChime()
        unregisterSensor()
        overlayManager?.dismiss()
        overlayManager = null
        pinnedShieldManager = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopSunsetChime() {
        if (::sunsetAudioPlayer.isInitialized) {
            sunsetAudioPlayer.stop()
        }
    }

    // ── Timer logic ───────────────────────────────────────────────────────────

    /** Starts the timer countdown for [durationSeconds] and posts the foreground notification. */
    private fun startTimer(durationSeconds: Long) {
        timerJob?.cancel()
        expiryJob?.cancel()
        expiryJob = null
        cleanupPinnedShield()
        clearFailureNotifications()
        stopSunsetChime()
        unregisterSensor()
        overlayManager?.dismiss()
        val startedAt = System.currentTimeMillis()
        val runId = ++activeRunId
        val runStopGate = AtomicBoolean(true)
        val runCommitmentMode = commitmentMode
        val runRequirePinToStop = requirePinToStop
        activeStartedAtMillis = startedAt
        activeRunStopGate = runStopGate

        persistTimerStart(durationSeconds, startedAt, runCommitmentMode, runRequirePinToStop)

        timerRepository.updateState(
            TimerState.Running(
                totalSeconds = durationSeconds,
                remainingSeconds = durationSeconds,
                startedAtMillis = startedAt,
                commitmentMode = runCommitmentMode,
                requirePinToStop = runRequirePinToStop,
            )
        )

        // Post initial foreground notification so the service is promoted immediately
        startForeground(
            NOTIFICATION_ID,
            buildNotification(durationSeconds, startedAt + durationSeconds * 1_000, durationSeconds)
        )

        timerJob = serviceScope.launch {
            runCountdown(
                runId = runId,
                runStopGate = runStopGate,
                durationSeconds = durationSeconds,
                startedAt = startedAt,
                runCommitmentMode = runCommitmentMode,
                runRequirePinToStop = runRequirePinToStop,
            )
        }
    }

    /** Persists timer start parameters and latched stop policy to DataStore for reboot recovery. */
    private fun persistTimerStart(
        durationSeconds: Long,
        startedAt: Long,
        commitmentMode: Boolean,
        requirePinToStop: Boolean,
    ) {
        // Persist so BootReceiver can resume if the device restarts
        serviceScope.launch {
            timerRepository.preferencesDataSource.saveTimerStarted(
                durationSeconds = durationSeconds,
                startedAtMillis = startedAt,
                commitmentMode = commitmentMode,
                requirePinToStop = requirePinToStop,
            )
        }
    }

    /** Executes the coroutine countdown loop and updates notification/overlay state. */
    private suspend fun CoroutineScope.runCountdown(
        runId: Long,
        runStopGate: AtomicBoolean,
        durationSeconds: Long,
        startedAt: Long,
        runCommitmentMode: Boolean,
        runRequirePinToStop: Boolean,
    ) {
        val prefs = timerRepository.preferencesDataSource.preferences.first()
        val sunsetAnimation = prefs.sunsetAnimation
        val sunsetEnabled = prefs.sunsetModeEnabled && sunsetAnimation != SunsetAnimation.OFF
        val sunsetDuration = prefs.sunsetDurationSeconds
        val sunsetAudioEnabled = prefs.sunsetAudioEnabled

        // Wall-clock end time — the single source of truth for all remaining-time calculations.
        val endTimeMs = startedAt + durationSeconds * 1_000L

        var remaining = computeCeilingRemainingSeconds(endTimeMs, System.currentTimeMillis())
        var alertFired = false
        var sunsetChimePlayed = false
        var lastNotifiedRemaining = remaining
        var lastNotifiedUrgent = isUrgent(remaining)

        withContext(Dispatchers.Main) {
            if (isActive && activeRunId == runId && runStopGate.get()) {
                timerRepository.updateState(
                    TimerState.Running(
                        totalSeconds = durationSeconds,
                        remainingSeconds = remaining,
                        startedAtMillis = startedAt,
                        commitmentMode = runCommitmentMode,
                        requirePinToStop = runRequirePinToStop,
                    )
                )
            }
        }

        // Trigger overlay immediately if within warning window at start
        if (sunsetEnabled && remaining <= sunsetDuration) {
            if (sunsetAudioEnabled && !sunsetChimePlayed) {
                sunsetChimePlayed = true
                sunsetAudioPlayer.playChime()
            }
            if (hasOverlayPermission()) {
                launch(Dispatchers.Main) {
                    registerSensor()
                    // sunsetWindowStartMs: the wall-clock moment when progress = 0 for the overlay
                    // (i.e. when remaining == sunsetDuration). Using this keeps the wave filling
                    // correctly from 0→1 over exactly sunsetDuration seconds.
                    val sunsetWindowStartMs = endTimeMs - sunsetDuration * 1_000L
                    overlayManager?.show(
                        remainingSeconds = remaining,
                        totalSeconds = sunsetDuration,
                        tilt = tiltTracker.tilt,
                        gravityAngleRad = tiltTracker.gravityAngleRad,
                        animation = sunsetAnimation,
                        startedAtMillis = sunsetWindowStartMs
                    )
                }
            }
        }

        while (remaining > 0 && isActive) {
            // Sleep until the exact wall-clock second boundary for (remaining - 1).
            val sleepMs = computeNextTickDelayMs(endTimeMs, remaining, System.currentTimeMillis())
            delay(sleepMs)

            remaining--
            val wallRem = computeCeilingRemainingSeconds(endTimeMs, System.currentTimeMillis())
            if (wallRem < remaining - 1) remaining = wallRem  // drift guard: >1 s behind

            withContext(Dispatchers.Main) {
                if (isActive && activeRunId == runId && runStopGate.get()) {
                    timerRepository.updateState(
                        TimerState.Running(
                            totalSeconds = durationSeconds,
                            remainingSeconds = remaining,
                            startedAtMillis = startedAt,
                            commitmentMode = runCommitmentMode,
                            requirePinToStop = runRequirePinToStop,
                        )
                    )
                }
            }

            if (sunsetEnabled && remaining <= sunsetDuration) {
                if (sunsetAudioEnabled && !sunsetChimePlayed) {
                    sunsetChimePlayed = true
                    sunsetAudioPlayer.playChime()
                }
                if (hasOverlayPermission()) {
                    launch(Dispatchers.Main) {
                        if (overlayManager?.isShowing == true) {
                            overlayManager?.updateRemainingTime(remaining)
                        } else {
                            registerSensor()
                            val sunsetWindowStartMs = endTimeMs - sunsetDuration * 1_000L
                            overlayManager?.show(
                                remainingSeconds = remaining,
                                totalSeconds = sunsetDuration,
                                tilt = tiltTracker.tilt,
                                gravityAngleRad = tiltTracker.gravityAngleRad,
                                animation = sunsetAnimation,
                                startedAtMillis = sunsetWindowStartMs
                            )
                        }
                    }
                }
            }

            // ── 1-minute remaining alert (fires exactly once) ──────────
            // Use <= instead of == so the alert is never skipped if a tick lands
            // slightly past the 60-second boundary (e.g. remaining jumps 62→59).
            val isAlertTick = remaining <= ONE_MINUTE_SECONDS &&
                !alertFired &&
                durationSeconds > ONE_MINUTE_SECONDS
            if (isAlertTick) {
                alertFired = true
                postOneMinuteAlert()
            }

            val isUrgentNow = isAlertTick || isUrgent(remaining)
            if (shouldUpdateNotification(
                    durationSeconds = durationSeconds,
                    remainingSeconds = remaining,
                    lastNotifiedRemaining = lastNotifiedRemaining,
                    isUrgent = isUrgentNow,
                    lastNotifiedUrgent = lastNotifiedUrgent,
                    isAlertTick = isAlertTick,
                )
            ) {
                lastNotifiedRemaining = remaining
                lastNotifiedUrgent = isUrgentNow
                nm.notify(
                    NOTIFICATION_ID,
                    buildNotification(
                        durationSeconds = durationSeconds,
                        countdownEndEpochMs = endTimeMs,
                        remainingSeconds = remaining,
                        alertOnce = !isAlertTick,
                        isUrgent = isUrgentNow
                    )
                )
            }
        }
        if (isActive && runStopGate.compareAndSet(true, false)) {
            withContext(Dispatchers.Main) {
                if (activeRunId == runId) {
                    onTimerExpired()
                }
            }
        }
    }

    /** Stops the active countdown, cleans up overlay windows, and terminates the service. */
    private fun stopTimer() {
        val runId = activeRunId
        val startedAt = if (activeStartedAtMillis > 0L) {
            activeStartedAtMillis
        } else {
            (timerRepository.currentState as? TimerState.Running)?.startedAtMillis ?: 0L
        }
        activeRunStopGate.set(false)
        timerJob?.cancel()
        timerJob = null
        expiryJob?.cancel()
        expiryJob = null
        cleanupPinnedShield()
        stopSunsetChime()
        unregisterSensor()
        overlayManager?.dismiss()
        clearFailureNotifications()
        nm.cancel(NOTIFICATION_ALERT_ID)
        timerRepository.updateState(TimerState.Idle)
        serviceScope.launch {
            withContext(NonCancellable) {
                try {
                    if (startedAt > 0L) {
                        timerRepository.preferencesDataSource.clearActiveTimerIfMatches(startedAt)
                    } else {
                        timerRepository.preferencesDataSource.clearActiveTimer()
                    }
                } catch (e: IOException) {
                    Log.w(TAG, "Failed to clear active timer on stop", e)
                }
            }
            withContext(Dispatchers.Main) {
                if (activeRunId != runId) return@withContext
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** Invoked upon countdown expiry to lock device screen and protect against pinned-app bypass. */
    private fun onTimerExpired() {
        activeRunStopGate.set(false)
        val runId = activeRunId
        val startedAt = activeStartedAtMillis
        timerRepository.updateState(TimerState.Finished)
        // Update notification to "Locking screen now" briefly
        nm.notify(NOTIFICATION_ID, notificationFactory.buildFinishedNotification())

        expiryJob?.cancel()
        expiryJob = serviceScope.launch {
            withContext(Dispatchers.Main) {
                if (activeRunId != runId) return@withContext
                clearFailureNotifications()
                nm.cancel(NOTIFICATION_ALERT_ID)
                stopSunsetChime()
                unregisterSensor()
                overlayManager?.dismiss()
            }

            withContext(NonCancellable) {
                try {
                    if (startedAt > 0L) {
                        timerRepository.preferencesDataSource.clearActiveTimerIfMatches(startedAt)
                    } else {
                        timerRepository.preferencesDataSource.clearActiveTimer()
                    }
                } catch (e: IOException) {
                    Log.w(TAG, "Failed to clear active timer on expiry", e)
                }
            }
            if (!isActive || activeRunId != runId) return@launch

            val pinnedPolicy = resolvePinnedExpiryPolicy(
                timerRepository.preferencesDataSource
            )
            if (!isActive || activeRunId != runId) return@launch

            val outcome = pinnedExpiryHandler.handleExpiry(
                pinnedProtectionEnabled = pinnedPolicy.shieldAndWatchEnabled,
                allowShizukuUnpin = pinnedPolicy.allowShizukuUnpin,
                isStillActive = { activeRunId == runId },
            )
            if (!isActive || activeRunId != runId) return@launch

            when (outcome) {
                ExpiryOutcome.CANCELED -> return@launch

                ExpiryOutcome.LOCKED_NORMALLY,
                ExpiryOutcome.UNPINNED_AND_LOCKED -> {
                    // Small grace period to ensure lock action is dispatched
                    delay(800)
                    withContext(Dispatchers.Main) {
                        if (activeRunId != runId) return@withContext
                        if (pinnedPolicy.shieldAndWatchEnabled && appPinningController.isAppPinned()) {
                            startPinnedShieldProtection(runId = runId, lockFailed = false)
                            return@withContext
                        }
                        expiryJob = null
                        timerRepository.updateState(TimerState.Idle)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }

                ExpiryOutcome.LOCK_FAILED -> {
                    withContext(Dispatchers.Main) {
                        if (activeRunId != runId) return@withContext
                        Log.w(TAG, "Failed to lock screen on timer expiry")
                        nm.notify(NOTIFICATION_LOCK_FAILED_ID, notificationFactory.buildLockFailedNotification())
                        expiryJob = null
                        timerRepository.updateState(TimerState.Idle)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }

                ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH,
                ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED -> {
                    val lockFailed = outcome == ExpiryOutcome.REQUIRES_SHIELD_AND_WATCH_LOCK_FAILED
                    withContext(Dispatchers.Main) {
                        if (activeRunId != runId) return@withContext
                        startPinnedShieldProtection(runId = runId, lockFailed = lockFailed)
                    }
                }
            }
        }
    }

    private fun startPinnedShieldProtection(runId: Long, lockFailed: Boolean) {
        if (lockFailed) {
            Log.w(TAG, "Failed to lock screen on pinned expiry; retaining shield protection")
            nm.notify(
                NOTIFICATION_LOCK_FAILED_ID,
                notificationFactory.buildLockFailedNotification(),
            )
        }

        val shieldAttached = if (!hasOverlayPermission()) {
            Log.w(TAG, "Cannot attach pinned lock shield: overlay permission missing")
            false
        } else {
            val shown = pinnedShieldManager?.show {
                LockDeviceAdminReceiver.requestLock(this@LockTimerService)
            } == true
            if (!shown) {
                Log.w(TAG, "Failed to attach pinned lock shield overlay")
            }
            shown
        }

        if (!shieldAttached) {
            nm.notify(
                NOTIFICATION_SHIELD_UNAVAILABLE_ID,
                notificationFactory.buildShieldUnavailableNotification(),
            )
        }

        // Always keep PinnedShield state and unpin watcher active so the pinned app
        // remains monitored and guarantees a lock once unpinned, even if the overlay
        // cannot attach right now (it will be retried on wake).
        timerRepository.updateState(TimerState.PinnedShield)
        nm.notify(NOTIFICATION_ID, notificationFactory.buildPinnedShieldNotification())

        registerScreenStateReceiver(runId)

        pinnedWatchJob?.cancel()
        pinnedWatchJob = serviceScope.launch {
            val watchOutcome = pinnedExpiryHandler.awaitUnpinAndLock(
                screenInteractive = screenInteractiveFlow,
                isStillActive = { activeRunId == runId },
            )
            if (watchOutcome == UnpinWatchOutcome.CANCELED) return@launch
            withContext(Dispatchers.Main) {
                if (activeRunId != runId) return@withContext
                when (watchOutcome) {
                    UnpinWatchOutcome.LOCK_FAILED -> {
                        Log.w(TAG, "Failed to lock screen after app was unpinned")
                        nm.cancel(NOTIFICATION_SHIELD_UNAVAILABLE_ID)
                        nm.notify(
                            NOTIFICATION_LOCK_FAILED_ID,
                            notificationFactory.buildLockFailedNotification(),
                        )
                    }

                    UnpinWatchOutcome.LOCKED -> {
                        clearFailureNotifications()
                    }

                    UnpinWatchOutcome.CANCELED -> return@withContext
                }
                pinnedWatchJob = null
                expiryJob = null
                cleanupPinnedShield()
                timerRepository.updateState(TimerState.Idle)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun registerScreenStateReceiver(runId: Long) {
        unregisterScreenStateReceiver()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_SCREEN_OFF -> {
                        val interactive = appPinningController.isScreenInteractive()
                        screenInteractiveFlow.value = interactive
                        if (interactive &&
                            activeRunId == runId &&
                            pinnedShieldManager?.isShowing == false &&
                            appPinningController.isAppPinned() &&
                            hasOverlayPermission()
                        ) {
                            val attached = pinnedShieldManager?.show {
                                LockDeviceAdminReceiver.requestLock(this@LockTimerService)
                            } == true
                            if (attached) {
                                nm.cancel(NOTIFICATION_SHIELD_UNAVAILABLE_ID)
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenStateReceiver = receiver
            // Sample current state only after registering so a transition in between is never missed.
            screenInteractiveFlow.value = appPinningController.isScreenInteractive()
        }.onFailure { e ->
            Log.w(TAG, "Failed to register screen state receiver", e)
            // Avoid stalling awaitUnpinAndLock when screen-state broadcasts cannot be observed.
            screenInteractiveFlow.value = true
        }
    }

    private fun unregisterScreenStateReceiver() {
        val receiver = screenStateReceiver ?: return
        screenStateReceiver = null
        runCatching { unregisterReceiver(receiver) }
    }

    private fun cleanupPinnedShield() {
        pinnedWatchJob?.cancel()
        pinnedWatchJob = null
        unregisterScreenStateReceiver()
        pinnedShieldManager?.dismiss()
    }

    private fun clearFailureNotifications() {
        nm.cancel(NOTIFICATION_LOCK_FAILED_ID)
        nm.cancel(NOTIFICATION_SHIELD_UNAVAILABLE_ID)
    }

    // ── 1-minute alert ────────────────────────────────────────────────────────

    /**
     * Fires the 1-minute remaining alert:
     *
     * - On **all API levels**: posts a short-lived heads-up notification on the high-importance
     *   alert channel (`CHANNEL_ALERT_ID`). This is the most reliable way to visually alert
     *   the user regardless of OS version.
     *
     * - On **Android 16+ (API 36)** additionally: updates the existing Live Update chip with
     *   an amber segment colour as an in-chip visual cue. The chip's expand/pulse animation
     *   itself is entirely system-controlled and cannot be triggered programmatically.
     */
    private fun postOneMinuteAlert() {
        // ── Heads-up alert (all API levels) ───────────────────────────────────
        nm.notify(NOTIFICATION_ALERT_ID, notificationFactory.buildOneMinuteAlertNotification())

        // Auto-cancel after 5 s so the alert doesn't linger
        serviceScope.launch {
            delay(5_000)
            nm.cancel(NOTIFICATION_ALERT_ID)
        }
    }

    /** Constructs the ongoing countdown foreground notification with Live Update chip styling. */
    internal fun buildNotification(
        durationSeconds: Long,
        countdownEndEpochMs: Long,
        remainingSeconds: Long,
        alertOnce: Boolean = true,
        isUrgent: Boolean = isUrgent(remainingSeconds),
    ): Notification = notificationFactory.buildCountdownNotification(
        durationSeconds = durationSeconds,
        countdownEndEpochMs = countdownEndEpochMs,
        remainingSeconds = remainingSeconds,
        commitmentMode = commitmentMode,
        alertOnce = alertOnce,
        isUrgent = isUrgent,
    )

    // ── Static helpers ────────────────────────────────────────────────────────

    companion object {
        private const val TAG = "LockTimerService"
        const val ACTION_START = "com.bl4ckswordsman.nightjar.action.START_TIMER"
        const val ACTION_STOP = "com.bl4ckswordsman.nightjar.action.STOP_TIMER"
        const val EXTRA_DURATION_SECONDS = "extra_duration_seconds"
        const val EXTRA_COMMITMENT_MODE = "extra_commitment_mode"
        const val EXTRA_REQUIRE_PIN_TO_STOP = "extra_require_pin_to_stop"
        const val EXTRA_FORCE_STOP = "extra_force_stop"
        const val EXTRA_CREDENTIAL_VERIFIED = "extra_credential_verified"
        const val EXTRA_EXPECTED_STARTED_AT_MILLIS = "extra_expected_started_at_millis"
        const val NO_EXPECTED_STARTED_AT = -1L
        private const val NOTIFICATION_ID = 1001
        private const val NOTIFICATION_ALERT_ID = 1002
        private const val NOTIFICATION_LOCK_FAILED_ID = 1003
        private const val NOTIFICATION_SHIELD_UNAVAILABLE_ID = 1004
        private const val ONE_MINUTE_SECONDS = 60L
        private const val NOTIFICATION_UPDATE_MIN_INTERVAL_SECONDS = 2L
        private const val NOTIFICATION_PROGRESS_STEPS = 20L

        /**
         * Resolves the small icon resource ID for the notification and Live Update chip.
         * Returns [R.drawable.outline_error_24] when [isUrgent] is true,
         * or [R.drawable.ic_lock_notification] when false.
         */
        @DrawableRes
        fun resolveSmallIconRes(isUrgent: Boolean): Int =
            if (isUrgent) R.drawable.outline_error_24 else R.drawable.ic_lock_notification

        /**
         * Resolves the segment color resource ID for the Live Update chip.
         * Returns [R.color.notification_alert_color] when [isUrgent] is true,
         * or [R.color.bamboo_green_40] when false.
         */
        @ColorRes
        fun resolveSegmentColorRes(isUrgent: Boolean): Int =
            if (isUrgent) R.color.notification_alert_color else R.color.bamboo_green_40

        /**
         * Returns true if the countdown has entered the 1-minute alert window (remaining <= 60s).
         */
        fun isUrgent(remainingSeconds: Long): Boolean =
            remainingSeconds <= ONE_MINUTE_SECONDS

        /**
         * Determines whether the ongoing foreground notification should be re-posted on this tick.
         *
         * Because the notification uses a native countdown chronometer, re-posting every second
         * causes excessive SystemUI / One UI drawer re-inflation. Updates are throttled to coarse
         * progress intervals (`>= 2s` or 5% steps) while still firing immediately on urgency
         * transitions and the 1-minute alert tick.
         */
        internal fun shouldUpdateNotification(
            durationSeconds: Long,
            remainingSeconds: Long,
            lastNotifiedRemaining: Long,
            isUrgent: Boolean,
            lastNotifiedUrgent: Boolean,
            isAlertTick: Boolean,
        ): Boolean {
            if (isAlertTick || isUrgent != lastNotifiedUrgent) return true
            val minInterval = maxOf(
                NOTIFICATION_UPDATE_MIN_INTERVAL_SECONDS,
                durationSeconds / NOTIFICATION_PROGRESS_STEPS
            )
            return (lastNotifiedRemaining - remainingSeconds) >= minInterval
        }

        /**
         * Returns ceiling-rounded remaining seconds until [endTimeMs], so `t = 0..999ms` after
         * start still reports `duration` and ticks align with 1-second wall-clock boundaries.
         */
        internal fun computeCeilingRemainingSeconds(endTimeMs: Long, nowMs: Long): Long =
            ((endTimeMs - nowMs + 999L).coerceAtLeast(0L)) / 1_000L

        /**
         * Computes the delay in ms until the next 1-second boundary (`endTimeMs - (remaining - 1) * 1000`).
         */
        internal fun computeNextTickDelayMs(
            endTimeMs: Long,
            currentRemainingSeconds: Long,
            nowMs: Long
        ): Long {
            val nextTickMs = endTimeMs - (currentRemainingSeconds - 1L).coerceAtLeast(0L) * 1_000L
            return (nextTickMs - nowMs).coerceAtLeast(0L)
        }

        /** Creates an [Intent] to start the timer countdown service. */
        fun startIntent(
            context: Context,
            durationSeconds: Long,
            commitmentMode: Boolean = false,
            requirePinToStop: Boolean = false,
        ): Intent =
            Intent(context, LockTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
                putExtra(EXTRA_COMMITMENT_MODE, commitmentMode)
                putExtra(EXTRA_REQUIRE_PIN_TO_STOP, commitmentMode && requirePinToStop)
            }

        /**
         * Returns true when an incoming [ACTION_STOP] command should stop the active countdown or
         * clear an orphaned timer restored after process death. Rejects stops once expiry has
         * started for a live run, enforces commitment and credential rules for both live runs and
         * restored orphaned runs (failing closed on unknown PIN policy for committed orphans), and
         * rejects intents scoped to a different run.
         */
        internal fun shouldHandleStopCommand(
            countdownActive: Boolean,
            activeRunId: Long,
            activeStartedAtMillis: Long,
            commitmentMode: Boolean,
            force: Boolean,
            expectedStartedAtMillis: Long,
            repositoryState: TimerState,
            requirePinToStop: Boolean = false,
            deviceSecure: Boolean = false,
            credentialVerified: Boolean = false,
        ): Boolean {
            if (countdownActive) {
                if (commitmentMode && !force) return false
                if (commitmentMode && requirePinToStop && deviceSecure && !credentialVerified) {
                    return false
                }
                return expectedStartedAtMillis == NO_EXPECTED_STARTED_AT ||
                    activeStartedAtMillis == expectedStartedAtMillis
            }
            if (activeRunId == 0L && repositoryState is TimerState.Running) {
                val restoredCommitment = repositoryState.commitmentMode ?: false
                val restoredRequirePin =
                    restoredCommitment && (repositoryState.requirePinToStop != false)
                if (restoredCommitment && !force) return false
                if (restoredRequirePin && deviceSecure && !credentialVerified) return false
                return expectedStartedAtMillis == NO_EXPECTED_STARTED_AT ||
                    repositoryState.startedAtMillis == expectedStartedAtMillis
            }
            return false
        }

        /**
         * Expiry-time pinned-app policy separating local shield/watcher protection from the
         * privileged Shizuku auto-unpin action.
         */
        internal data class PinnedExpiryPolicy(
            val shieldAndWatchEnabled: Boolean,
            val allowShizukuUnpin: Boolean,
        )

        /**
         * Resolves pinned-app expiry behavior:
         * - Explicit `true` (or unset default): enables both local shield/watcher and Shizuku unpin.
         * - Explicit `false`: respects the user opt-out and disables both.
         * - Read error (`null` or non-cancellation exception): keeps the local shield/watcher
         *   active while withholding privileged Shizuku unpin so an unknown opt-out is never
         *   overridden.
         */
        internal suspend fun resolvePinnedExpiryPolicy(
            preferencesDataSource: TimerPreferencesDataSource,
        ): PinnedExpiryPolicy {
            val enabled = try {
                preferencesDataSource.readPinnedAppProtectionEnabledOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                runCatching {
                    Log.w(
                        TAG,
                        "Failed to read pinnedAppProtectionEnabled on expiry; keeping shield without Shizuku",
                        e,
                    )
                }
                null
            }
            return when (enabled) {
                true -> PinnedExpiryPolicy(shieldAndWatchEnabled = true, allowShizukuUnpin = true)
                false -> PinnedExpiryPolicy(shieldAndWatchEnabled = false, allowShizukuUnpin = false)
                null -> PinnedExpiryPolicy(shieldAndWatchEnabled = true, allowShizukuUnpin = false)
            }
        }

        /** Creates an [Intent] to stop the active timer countdown service. */
        fun stopIntent(
            context: Context,
            force: Boolean = false,
            expectedStartedAtMillis: Long = NO_EXPECTED_STARTED_AT,
            credentialVerified: Boolean = false,
        ): Intent =
            Intent(context, LockTimerService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_FORCE_STOP, force)
                putExtra(EXTRA_CREDENTIAL_VERIFIED, credentialVerified)
                if (expectedStartedAtMillis != NO_EXPECTED_STARTED_AT) {
                    putExtra(EXTRA_EXPECTED_STARTED_AT_MILLIS, expectedStartedAtMillis)
                }
            }
    }
}
