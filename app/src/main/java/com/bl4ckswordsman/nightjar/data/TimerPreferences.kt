package com.bl4ckswordsman.nightjar.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.takeWhile
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

// ── DataStore singleton extension ─────────────────────────────────────────────
private val Context.dataStore: DataStore<Preferences>
        by preferencesDataStore(name = "nightjar_timer_prefs")

// ── Keys ──────────────────────────────────────────────────────────────────────
object TimerPreferenceKeys {
    val LAST_DURATION_SECONDS = longPreferencesKey("last_duration_seconds")
    val STARTED_AT_MILLIS = longPreferencesKey("started_at_millis")
    val COMMITMENT_MODE = booleanPreferencesKey("commitment_mode")
    val CUSTOM_PRESETS = stringPreferencesKey("custom_presets_string")
    val SUNSET_MODE_ENABLED = booleanPreferencesKey("sunset_mode_enabled")
    val SUNSET_DURATION_SECONDS = longPreferencesKey("sunset_duration_seconds")
    val SUNSET_AUDIO_ENABLED = booleanPreferencesKey("sunset_audio_enabled")
    val SUNSET_ANIMATION = stringPreferencesKey("sunset_animation")
    val REQUIRE_PIN_TO_STOP = booleanPreferencesKey("require_pin_to_stop")
    val PINNED_APP_PROTECTION_ENABLED = booleanPreferencesKey("pinned_app_protection_enabled")
    val ACTIVE_POLICY_STARTED_AT_MILLIS = longPreferencesKey("active_policy_started_at_millis")
    val ACTIVE_COMMITMENT_MODE = booleanPreferencesKey("active_commitment_mode")
    val ACTIVE_REQUIRE_PIN_TO_STOP = booleanPreferencesKey("active_require_pin_to_stop")
}

/**
 * Supported sunset warning animation types.
 */
enum class SunsetAnimation(val id: String) {
    OFF("off"),
    FLUID_LIQUID("fluid_liquid"),
    CLASSIC_WAVE("classic_wave"),
    MATERIAL_SHAPES("material_shapes"),
    SNOWFLAKES("snowflakes"),
    AURORA("aurora");

    companion object {
        /** Resolves a [SunsetAnimation] matching [id] case-insensitively, defaulting to [FLUID_LIQUID]. */
        fun fromId(id: String?): SunsetAnimation {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: FLUID_LIQUID
        }
    }
}

/**
 * Immutable snapshot of persisted timer preferences stored in DataStore.
 */
data class TimerPreferences(
    val lastDurationSeconds: Long = 300L,  // default: 5 minutes
    val startedAtMillis: Long = 0L,        // 0 means no active timer was persisted
    val commitmentMode: Boolean = false,   // when true, timer cannot be cancelled once started
    val customPresets: List<Long> = listOf(300L, 900L, 1800L, 3600L), // custom presets (in seconds)
    val sunsetModeEnabled: Boolean = true,  // default: enabled
    val sunsetDurationSeconds: Long = 30L,  // default: 30 seconds
    val sunsetAudioEnabled: Boolean = true, // default: enabled
    val sunsetAnimation: SunsetAnimation = SunsetAnimation.FLUID_LIQUID,
    val requirePinToStop: Boolean = false,  // when true, stopping committed timer requires device credential
    val pinnedAppProtectionEnabled: Boolean = true, // when true, pinned apps are unpinned/shielded on expiry
    val activeCommitmentMode: Boolean? = null, // latched commitment policy for persisted active timer
    val activeRequirePinToStop: Boolean? = null, // latched PIN policy for persisted active timer
    val fromReadError: Boolean = false,     // true when mapped from emptyPreferences() after an IOException
)

@Singleton
class TimerPreferencesDataSource(
    private val dataStore: DataStore<Preferences>
) {
    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(context.dataStore)

    val preferences: Flow<TimerPreferences> = dataStore.data
        .map { prefs -> mapPreferences(prefs, fromReadError = false) }
        .retryWhen { exception, attempt ->
            if (exception is IOException) {
                runCatching {
                    Log.w(TAG, "Error reading DataStore preferences; falling back to defaults", exception)
                }
                emit(mapPreferences(emptyPreferences(), fromReadError = true))
                val backoffMs = (attempt.coerceAtMost(4L) + 1L) * READ_RETRY_BASE_DELAY_MS
                delay(backoffMs.coerceAtMost(READ_RETRY_MAX_DELAY_MS))
                true
            } else {
                false
            }
        }

    private fun mapPreferences(
        prefs: Preferences,
        fromReadError: Boolean,
    ): TimerPreferences {
        val presetsStr = prefs[TimerPreferenceKeys.CUSTOM_PRESETS] ?: "5,15,30,60"
        val parts = presetsStr.split(",")
        val parsedMinutes = parts.mapNotNull { it.trim().toLongOrNull() }
        val presetsList = if (parsedMinutes.isNotEmpty() &&
            parsedMinutes.size == parts.size &&
            parsedMinutes.all { it in 1L..120L }
        ) {
            parsedMinutes.map { it * 60L }
        } else {
            DEFAULT_PRESETS_SECONDS
        }
        val sunsetEnabled = prefs[TimerPreferenceKeys.SUNSET_MODE_ENABLED] ?: true
        val animStr = prefs[TimerPreferenceKeys.SUNSET_ANIMATION]
        val animation = when {
            animStr != null -> SunsetAnimation.fromId(animStr)
            !sunsetEnabled -> SunsetAnimation.OFF
            else -> SunsetAnimation.FLUID_LIQUID
        }
        val startedAtMillis = prefs[TimerPreferenceKeys.STARTED_AT_MILLIS] ?: 0L
        val policyMatchesActiveTimer = startedAtMillis > 0L &&
            prefs[TimerPreferenceKeys.ACTIVE_POLICY_STARTED_AT_MILLIS] == startedAtMillis
        return TimerPreferences(
            lastDurationSeconds = prefs[TimerPreferenceKeys.LAST_DURATION_SECONDS] ?: 300L,
            startedAtMillis = startedAtMillis,
            commitmentMode = prefs[TimerPreferenceKeys.COMMITMENT_MODE] ?: false,
            customPresets = presetsList,
            sunsetModeEnabled = sunsetEnabled && animation != SunsetAnimation.OFF,
            sunsetDurationSeconds = prefs[TimerPreferenceKeys.SUNSET_DURATION_SECONDS] ?: 30L,
            sunsetAudioEnabled = prefs[TimerPreferenceKeys.SUNSET_AUDIO_ENABLED] ?: true,
            sunsetAnimation = animation,
            requirePinToStop = prefs[TimerPreferenceKeys.REQUIRE_PIN_TO_STOP] ?: false,
            pinnedAppProtectionEnabled = prefs[TimerPreferenceKeys.PINNED_APP_PROTECTION_ENABLED] ?: true,
            activeCommitmentMode = if (policyMatchesActiveTimer) {
                prefs[TimerPreferenceKeys.ACTIVE_COMMITMENT_MODE]
            } else {
                null
            },
            activeRequirePinToStop = if (policyMatchesActiveTimer) {
                prefs[TimerPreferenceKeys.ACTIVE_REQUIRE_PIN_TO_STOP]
            } else {
                null
            },
            fromReadError = fromReadError,
        )
    }

    /** Persist the most recently selected timer duration in seconds. */
    suspend fun saveLastDuration(durationSeconds: Long) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.LAST_DURATION_SECONDS] = durationSeconds
        }
    }

    /** Persist that a timer started at [startedAtMillis] with [durationSeconds] and latched stop policy. */
    suspend fun saveTimerStarted(
        durationSeconds: Long,
        startedAtMillis: Long,
        commitmentMode: Boolean? = null,
        requirePinToStop: Boolean? = null,
    ) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.LAST_DURATION_SECONDS] = durationSeconds
            prefs[TimerPreferenceKeys.STARTED_AT_MILLIS] = startedAtMillis
            if (commitmentMode != null || requirePinToStop != null) {
                prefs[TimerPreferenceKeys.ACTIVE_POLICY_STARTED_AT_MILLIS] = startedAtMillis
            } else {
                prefs.remove(TimerPreferenceKeys.ACTIVE_POLICY_STARTED_AT_MILLIS)
            }
            if (commitmentMode != null) {
                prefs[TimerPreferenceKeys.ACTIVE_COMMITMENT_MODE] = commitmentMode
            } else {
                prefs.remove(TimerPreferenceKeys.ACTIVE_COMMITMENT_MODE)
            }
            if (requirePinToStop != null) {
                prefs[TimerPreferenceKeys.ACTIVE_REQUIRE_PIN_TO_STOP] =
                    (commitmentMode != false) && requirePinToStop
            } else {
                prefs.remove(TimerPreferenceKeys.ACTIVE_REQUIRE_PIN_TO_STOP)
            }
        }
    }

    /** Clear the persisted active timer (called when timer finishes or is cancelled). */
    suspend fun clearActiveTimer() {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.STARTED_AT_MILLIS] = 0L
            prefs.remove(TimerPreferenceKeys.ACTIVE_POLICY_STARTED_AT_MILLIS)
            prefs.remove(TimerPreferenceKeys.ACTIVE_COMMITMENT_MODE)
            prefs.remove(TimerPreferenceKeys.ACTIVE_REQUIRE_PIN_TO_STOP)
        }
    }

    /**
     * Clears the persisted active timer only if its stored start timestamp still equals
     * [expectedStartedAtMillis], preventing stale cleanup from overwriting a newly started timer.
     */
    suspend fun clearActiveTimerIfMatches(expectedStartedAtMillis: Long) {
        dataStore.edit { prefs ->
            if (prefs[TimerPreferenceKeys.STARTED_AT_MILLIS] == expectedStartedAtMillis) {
                prefs[TimerPreferenceKeys.STARTED_AT_MILLIS] = 0L
                prefs.remove(TimerPreferenceKeys.ACTIVE_POLICY_STARTED_AT_MILLIS)
                prefs.remove(TimerPreferenceKeys.ACTIVE_COMMITMENT_MODE)
                prefs.remove(TimerPreferenceKeys.ACTIVE_REQUIRE_PIN_TO_STOP)
            }
        }
    }

    /** Persist the commitment mode setting. */
    suspend fun saveCommitmentMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.COMMITMENT_MODE] = enabled
        }
    }

    /** Persist custom preset durations (in minutes). */
    suspend fun saveCustomPresets(presetsMinutes: List<Long>) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.CUSTOM_PRESETS] = presetsMinutes.joinToString(",")
        }
    }

    /**
     * Persist the sunset mode enabled setting.
     *
     * Disabling preserves the stored [SunsetAnimation] so it is automatically restored
     * on re-enable instead of resetting to the default.
     */
    suspend fun saveSunsetMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.SUNSET_MODE_ENABLED] = enabled
            if (enabled && prefs[TimerPreferenceKeys.SUNSET_ANIMATION] == SunsetAnimation.OFF.id) {
                prefs[TimerPreferenceKeys.SUNSET_ANIMATION] = SunsetAnimation.FLUID_LIQUID.id
            }
        }
    }

    /** Persist the sunset animation style. */
    suspend fun saveSunsetAnimation(animation: SunsetAnimation) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.SUNSET_ANIMATION] = animation.id
            prefs[TimerPreferenceKeys.SUNSET_MODE_ENABLED] = (animation != SunsetAnimation.OFF)
        }
    }

    /** Persist the sunset mode warning duration. */
    suspend fun saveSunsetDuration(seconds: Long) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.SUNSET_DURATION_SECONDS] = seconds
        }
    }

    /** Persist the sunset audio alert enabled setting. */
    suspend fun saveSunsetAudioEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.SUNSET_AUDIO_ENABLED] = enabled
        }
    }

    /** Persist whether stopping a committed timer requires device credential verification. */
    suspend fun saveRequirePinToStop(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.REQUIRE_PIN_TO_STOP] = enabled
        }
    }

    /** Persist whether pinned-app protection (auto-unpin / overlay shield) is enabled on expiry. */
    suspend fun savePinnedAppProtectionEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.PINNED_APP_PROTECTION_ENABLED] = enabled
        }
    }

    /**
     * Reads whether pinned-app protection is enabled directly from DataStore without
     * substituting empty defaults on I/O failure. Returns `null` when DataStore cannot be read
     * so security-sensitive expiry paths fail closed instead of overriding an explicit opt-out.
     */
    suspend fun readPinnedAppProtectionEnabledOrNull(): Boolean? = try {
        val prefs = dataStore.data.first()
        prefs[TimerPreferenceKeys.PINNED_APP_PROTECTION_ENABLED] ?: true
    } catch (e: IOException) {
        runCatching {
            Log.w(TAG, "Error reading pinnedAppProtectionEnabled; failing closed", e)
        }
        null
    }

    private companion object {
        const val TAG = "TimerPreferences"
        const val READ_RETRY_BASE_DELAY_MS = 1_000L
        const val READ_RETRY_MAX_DELAY_MS = 5_000L
        val DEFAULT_PRESETS_SECONDS = listOf(300L, 900L, 1800L, 3600L)
    }
}

internal const val RESTORE_MAX_ERROR_EMISSIONS = 3

/**
 * Collects until the first non-error [TimerPreferences] emission is received, allowing up to
 * [maxErrorEmissions] error fallbacks so one-shot restore callers wait through transient
 * DataStore read retries without hanging forever on persistent storage corruption.
 */
internal suspend fun Flow<TimerPreferences>.firstHealthyOrNull(
    maxErrorEmissions: Int = RESTORE_MAX_ERROR_EMISSIONS,
): TimerPreferences? {
    var errors = 0
    var healthy: TimerPreferences? = null
    takeWhile { prefs ->
        if (!prefs.fromReadError) {
            healthy = prefs
            false
        } else {
            errors++
            errors < maxErrorEmissions
        }
    }.collect {}
    return healthy
}
