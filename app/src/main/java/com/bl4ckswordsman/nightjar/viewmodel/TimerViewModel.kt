package com.bl4ckswordsman.nightjar.viewmodel

import android.content.Context
import androidx.compose.runtime.mutableLongStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bl4ckswordsman.nightjar.data.SunsetAnimation
import com.bl4ckswordsman.nightjar.data.TimerRepository
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.service.LockTimerService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for the timer UI.
 *
 * Exposes [timerState] from [TimerRepository] and provides start/stop commands
 * that delegate to [LockTimerService] via explicit intents.
 *
 * The ViewModel does NOT hold timer logic itself — it is owned by the Service.
 * This ensures the timer survives configuration changes and activity destruction.
 */
@HiltViewModel
class TimerViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: TimerRepository,
) : ViewModel() {

    /** Live timer state — collect in composables with [androidx.lifecycle.compose.collectAsStateWithLifecycle]. */
    val timerState: StateFlow<TimerState> = repository.timerState

    private val _selectedSeconds = mutableLongStateOf(300L)
    val selectedSeconds: Long get() = _selectedSeconds.longValue

    private val _commitmentMode = MutableStateFlow(false)

    /** Whether commitment mode (no-cancel) is currently enabled. */
    val commitmentMode: StateFlow<Boolean> = _commitmentMode.asStateFlow()

    private val _presets = MutableStateFlow<List<Long>>(listOf(300L, 900L, 1800L, 3600L))

    /** List of custom presets (in seconds). */
    val presets: StateFlow<List<Long>> = _presets.asStateFlow()

    private val _sunsetModeEnabled = MutableStateFlow(true)

    /** Whether sunset mode (overlay warning) is enabled. */
    val sunsetModeEnabled: StateFlow<Boolean> = _sunsetModeEnabled.asStateFlow()

    private val _sunsetAnimation = MutableStateFlow(SunsetAnimation.FLUID_LIQUID)

    /** Sunset warning animation style. */
    val sunsetAnimation: StateFlow<SunsetAnimation> = _sunsetAnimation.asStateFlow()

    private val _sunsetDurationSeconds = MutableStateFlow(30L)

    /** Duration in seconds of the sunset warning overlay. */
    val sunsetDurationSeconds: StateFlow<Long> = _sunsetDurationSeconds.asStateFlow()

    private val _sunsetAudioEnabled = MutableStateFlow(true)

    /** Whether sunset audio alert (chime) is enabled. */
    val sunsetAudioEnabled: StateFlow<Boolean> = _sunsetAudioEnabled.asStateFlow()

    private val _requirePinToStop = MutableStateFlow(false)

    private var lastKnownCommitmentMode: Boolean? = null
    private var lastKnownRequirePinToStop: Boolean? = null

    /** Whether stopping a committed timer requires device credential verification. */
    val requirePinToStop: StateFlow<Boolean> = _requirePinToStop.asStateFlow()

    private val _requirePinToStopPolicy = MutableStateFlow<Boolean?>(null)

    /**
     * Resolved PIN-to-stop policy: `null` while preferences are loading or after a DataStore
     * read error so emergency unlock fails closed instead of bypassing device credential.
     */
    val requirePinToStopPolicy: StateFlow<Boolean?> = _requirePinToStopPolicy.asStateFlow()

    private val _pinnedAppProtectionEnabled = MutableStateFlow(true)

    /** Whether pinned-app protection (auto-unpin / overlay shield) is enabled on timer expiry. */
    val pinnedAppProtectionEnabled: StateFlow<Boolean> = _pinnedAppProtectionEnabled.asStateFlow()

    /** Sets the idle dial duration in seconds, clamped between minimum and maximum bounds. */
    fun setSelectedSeconds(seconds: Long) {
        _selectedSeconds.longValue = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)
    }

    /** Enables or disables commitment mode preventing timer cancellation. */
    fun setCommitmentMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveCommitmentMode(enabled)
        }
    }

    /** Persists updated custom duration presets (in minutes). */
    fun saveCustomPresets(presetsMinutes: List<Long>) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveCustomPresets(presetsMinutes)
        }
    }

    /** Enables or disables the sunset mode warning. */
    fun setSunsetModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveSunsetMode(enabled)
        }
    }

    /** Persists the chosen sunset warning visual animation style. */
    fun setSunsetAnimation(animation: SunsetAnimation) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveSunsetAnimation(animation)
        }
    }

    /** Sets the warning duration (in seconds) for the sunset overlay animation. */
    fun setSunsetDurationSeconds(seconds: Long) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveSunsetDuration(seconds)
        }
    }

    /** Enables or disables the gentle audio chime when sunset warning begins. */
    fun setSunsetAudioEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveSunsetAudioEnabled(enabled)
        }
    }

    /** Enables or disables requiring the device PIN/pattern/password to stop a committed timer. */
    fun setRequirePinToStop(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesDataSource.saveRequirePinToStop(enabled)
        }
    }

    /** Enables or disables pinned-app protection (Shizuku auto-unpin / overlay shield) on expiry. */
    fun setPinnedAppProtectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesDataSource.savePinnedAppProtectionEnabled(enabled)
        }
    }

    // ── Commands ──────────────────────────────────────────────────────────────

    /** Starts the countdown timer service with the currently selected duration. */
    fun startTimer() {
        val duration = selectedSeconds
        if (duration <= 0) return
        viewModelScope.launch {
            val currentPrefs = repository.preferencesDataSource.preferences.first()
            if (!currentPrefs.fromReadError) {
                lastKnownCommitmentMode = currentPrefs.commitmentMode
                lastKnownRequirePinToStop = currentPrefs.requirePinToStop
            }
            val currentCommitment = if (currentPrefs.fromReadError) {
                lastKnownCommitmentMode ?: true
            } else {
                currentPrefs.commitmentMode
            }
            val currentRequirePin = currentCommitment && if (currentPrefs.fromReadError) {
                lastKnownRequirePinToStop ?: true
            } else {
                currentPrefs.requirePinToStop
            }
            ContextCompat.startForegroundService(
                context,
                LockTimerService.startIntent(
                    context = context,
                    durationSeconds = duration,
                    commitmentMode = currentCommitment,
                    requirePinToStop = currentRequirePin,
                )
            )
            repository.preferencesDataSource.saveLastDuration(duration)
        }
    }

    /** Stops the active running countdown timer service. Requires [force] if commitment mode is active. */
    fun stopTimer(
        force: Boolean = false,
        expectedStartedAtMillis: Long = LockTimerService.NO_EXPECTED_STARTED_AT,
        credentialVerified: Boolean = false,
    ) {
        val current = repository.currentState as? TimerState.Running ?: return
        val effectiveCommitment = current.commitmentMode ?: _commitmentMode.value
        if (!force && effectiveCommitment) return
        val targetStartedAt = if (expectedStartedAtMillis != LockTimerService.NO_EXPECTED_STARTED_AT) {
            if (current.startedAtMillis != expectedStartedAtMillis) return
            expectedStartedAtMillis
        } else {
            current.startedAtMillis
        }
        context.startService(
            LockTimerService.stopIntent(
                context = context,
                force = force,
                expectedStartedAtMillis = targetStartedAt,
                credentialVerified = credentialVerified,
            )
        )
    }

    /** Toggles the timer between running and stopped states. */
    fun toggleTimer() {
        when (repository.currentState) {
            is TimerState.Running -> stopTimer()
            is TimerState.Idle -> startTimer()
            is TimerState.Finished,
            is TimerState.PinnedShield -> Unit
        }
    }

    // ── Init: restore last-used duration and commitment mode ──────────────────

    init {
        viewModelScope.launch {
            repository.preferencesDataSource.preferences.collect { prefs ->
                if (!prefs.fromReadError) {
                    lastKnownCommitmentMode = prefs.commitmentMode
                    lastKnownRequirePinToStop = prefs.requirePinToStop
                }
                // Restore commitment mode from DataStore (preserving last known value across transient read errors)
                _commitmentMode.value = if (prefs.fromReadError) {
                    lastKnownCommitmentMode ?: prefs.commitmentMode
                } else {
                    prefs.commitmentMode
                }
                // Restore custom presets
                _presets.value = prefs.customPresets
                // Restore sunset settings
                _sunsetModeEnabled.value = prefs.sunsetModeEnabled
                _sunsetAnimation.value = prefs.sunsetAnimation
                _sunsetDurationSeconds.value = prefs.sunsetDurationSeconds
                _sunsetAudioEnabled.value = prefs.sunsetAudioEnabled
                // Restore kid-proofing settings
                _requirePinToStop.value = if (prefs.fromReadError) {
                    lastKnownRequirePinToStop ?: prefs.requirePinToStop
                } else {
                    prefs.requirePinToStop
                }
                _requirePinToStopPolicy.value =
                    if (prefs.fromReadError) null else prefs.requirePinToStop
                _pinnedAppProtectionEnabled.value = prefs.pinnedAppProtectionEnabled
                // Only update selected seconds if timer is not running
                if (repository.currentState is TimerState.Idle) {
                    setSelectedSeconds(prefs.lastDurationSeconds)
                }
            }
        }
    }

    companion object {
        const val MIN_SECONDS = 5L          // 5 seconds minimum
        const val MAX_SECONDS = 7_200L      // 2 hours maximum
    }
}
