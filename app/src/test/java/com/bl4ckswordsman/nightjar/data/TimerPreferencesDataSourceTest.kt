package com.bl4ckswordsman.nightjar.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class TimerPreferencesDataSourceTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private lateinit var dataSource: TimerPreferencesDataSource

    @Before
    fun setup() {
        dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(testDispatcher + kotlinx.coroutines.Job()),
            produceFile = { temporaryFolder.newFile("test_${System.nanoTime()}.preferences_pb") }
        )
        dataSource = TimerPreferencesDataSource(dataStore)
    }

    @Test
    fun testInitialDefaultPreferences() = runTest(testDispatcher) {
        val prefs = dataSource.preferences.first()
        assertEquals(300L, prefs.lastDurationSeconds)
        assertEquals(0L, prefs.startedAtMillis)
        assertFalse(prefs.commitmentMode)
        assertEquals(listOf(300L, 900L, 1800L, 3600L), prefs.customPresets)
        assertTrue(prefs.sunsetModeEnabled)
        assertEquals(30L, prefs.sunsetDurationSeconds)
        assertTrue(prefs.sunsetAudioEnabled)
        assertEquals(SunsetAnimation.FLUID_LIQUID, prefs.sunsetAnimation)
        assertFalse(prefs.requirePinToStop)
        assertTrue(prefs.pinnedAppProtectionEnabled)
    }

    @Test
    fun testSaveRequirePinToStop() = runTest(testDispatcher) {
        dataSource.saveRequirePinToStop(true)
        assertTrue(dataSource.preferences.first().requirePinToStop)

        dataSource.saveRequirePinToStop(false)
        assertFalse(dataSource.preferences.first().requirePinToStop)
    }

    @Test
    fun testSavePinnedAppProtectionEnabled() = runTest(testDispatcher) {
        dataSource.savePinnedAppProtectionEnabled(false)
        assertFalse(dataSource.preferences.first().pinnedAppProtectionEnabled)

        dataSource.savePinnedAppProtectionEnabled(true)
        assertTrue(dataSource.preferences.first().pinnedAppProtectionEnabled)
    }

    @Test
    fun testSaveLastDuration() = runTest(testDispatcher) {
        dataSource.saveLastDuration(600L)
        val prefs = dataSource.preferences.first()
        assertEquals(600L, prefs.lastDurationSeconds)
    }

    @Test
    fun testSaveTimerStarted() = runTest(testDispatcher) {
        dataSource.saveTimerStarted(1200L, 987654321L)
        val prefs = dataSource.preferences.first()
        assertEquals(1200L, prefs.lastDurationSeconds)
        assertEquals(987654321L, prefs.startedAtMillis)
    }

    @Test
    fun testClearActiveTimer() = runTest(testDispatcher) {
        dataSource.saveTimerStarted(1200L, 987654321L)
        dataSource.clearActiveTimer()
        val prefs = dataSource.preferences.first()
        assertEquals(0L, prefs.startedAtMillis)
    }

    @Test
    fun testClearActiveTimerIfMatches() = runTest(testDispatcher) {
        dataSource.saveTimerStarted(1200L, 111111L)
        // Mismatched timestamp must NOT clear the newer timer
        dataSource.clearActiveTimerIfMatches(999999L)
        assertEquals(111111L, dataSource.preferences.first().startedAtMillis)

        // Matching timestamp clears the active timer
        dataSource.clearActiveTimerIfMatches(111111L)
        assertEquals(0L, dataSource.preferences.first().startedAtMillis)
    }

    @Test
    fun testSaveCommitmentMode() = runTest(testDispatcher) {
        dataSource.saveCommitmentMode(true)
        var prefs = dataSource.preferences.first()
        assertTrue(prefs.commitmentMode)

        dataSource.saveCommitmentMode(false)
        prefs = dataSource.preferences.first()
        assertFalse(prefs.commitmentMode)
    }

    @Test
    fun testSaveCustomPresets() = runTest(testDispatcher) {
        dataSource.saveCustomPresets(listOf(10L, 20L, 45L, 90L))
        val prefs = dataSource.preferences.first()
        // Save format maps minutes list to comma-separated string,
        // which the flow parses by multiplying minutes by 60 to get seconds:
        assertEquals(listOf(600L, 1200L, 2700L, 5400L), prefs.customPresets)
    }

    @Test
    fun testSaveSunsetMode() = runTest(testDispatcher) {
        dataSource.saveSunsetAnimation(SunsetAnimation.CLASSIC_WAVE)
        var prefs = dataSource.preferences.first()
        assertEquals(SunsetAnimation.CLASSIC_WAVE, prefs.sunsetAnimation)
        assertTrue(prefs.sunsetModeEnabled)

        // Disabling sunset mode preserves the chosen animation style
        dataSource.saveSunsetMode(false)
        prefs = dataSource.preferences.first()
        assertFalse(prefs.sunsetModeEnabled)
        assertEquals(SunsetAnimation.CLASSIC_WAVE, prefs.sunsetAnimation)

        // Re-enabling sunset mode restores the chosen animation style
        dataSource.saveSunsetMode(true)
        prefs = dataSource.preferences.first()
        assertTrue(prefs.sunsetModeEnabled)
        assertEquals(SunsetAnimation.CLASSIC_WAVE, prefs.sunsetAnimation)
    }

    @Test
    fun testSaveSunsetDuration() = runTest(testDispatcher) {
        dataSource.saveSunsetDuration(45L)
        val prefs = dataSource.preferences.first()
        assertEquals(45L, prefs.sunsetDurationSeconds)
    }

    @Test
    fun testSaveSunsetAudioEnabled() = runTest(testDispatcher) {
        dataSource.saveSunsetAudioEnabled(false)
        var prefs = dataSource.preferences.first()
        assertFalse(prefs.sunsetAudioEnabled)

        dataSource.saveSunsetAudioEnabled(true)
        prefs = dataSource.preferences.first()
        assertTrue(prefs.sunsetAudioEnabled)
    }

    @Test
    fun testSaveSunsetAnimation() = runTest(testDispatcher) {
        dataSource.saveSunsetAnimation(SunsetAnimation.MATERIAL_SHAPES)
        var prefs = dataSource.preferences.first()
        assertEquals(SunsetAnimation.MATERIAL_SHAPES, prefs.sunsetAnimation)
        assertTrue(prefs.sunsetModeEnabled)

        dataSource.saveSunsetAnimation(SunsetAnimation.OFF)
        prefs = dataSource.preferences.first()
        assertEquals(SunsetAnimation.OFF, prefs.sunsetAnimation)
        assertFalse(prefs.sunsetModeEnabled)

        dataSource.saveSunsetAnimation(SunsetAnimation.SNOWFLAKES)
        prefs = dataSource.preferences.first()
        assertEquals(SunsetAnimation.SNOWFLAKES, prefs.sunsetAnimation)
        assertTrue(prefs.sunsetModeEnabled)

        dataSource.saveSunsetAnimation(SunsetAnimation.AURORA)
        prefs = dataSource.preferences.first()
        assertEquals(SunsetAnimation.AURORA, prefs.sunsetAnimation)
        assertTrue(prefs.sunsetModeEnabled)
    }

    @Test
    fun testMalformedCustomPresetsFallback() = runTest(testDispatcher) {
        // Manually write a malformed custom presets string directly to the DataStore
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.CUSTOM_PRESETS] = "invalid,presets,values"
        }
        val prefs = dataSource.preferences.first()
        // Should fallback to default custom presets: listOf(300L, 900L, 1800L, 3600L)
        assertEquals(listOf(300L, 900L, 1800L, 3600L), prefs.customPresets)
    }

    @Test
    fun testOutOfRangeCustomPresetsFallback() = runTest(testDispatcher) {
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.CUSTOM_PRESETS] = "0,-5,200,10"
        }
        val prefs = dataSource.preferences.first()
        assertEquals(listOf(300L, 900L, 1800L, 3600L), prefs.customPresets)
    }

    @Test
    fun testReadPinnedAppProtectionEnabledOrNull() = runTest(testDispatcher) {
        assertEquals(true, dataSource.readPinnedAppProtectionEnabledOrNull())

        dataSource.savePinnedAppProtectionEnabled(false)
        assertEquals(false, dataSource.readPinnedAppProtectionEnabledOrNull())

        dataSource.savePinnedAppProtectionEnabled(true)
        assertEquals(true, dataSource.readPinnedAppProtectionEnabledOrNull())
    }

    @Test
    fun testReadPinnedAppProtectionEnabledOrNullReturnsNullOnIOException() = runTest(testDispatcher) {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk read error") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk write error")
        }
        val failingDataSource = TimerPreferencesDataSource(failingDataStore)

        assertNull(failingDataSource.readPinnedAppProtectionEnabledOrNull())
    }

    @Test
    fun testPreferencesFromReadErrorFlag() = runTest(testDispatcher) {
        assertFalse(dataSource.preferences.first().fromReadError)

        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk read error") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk write error")
        }
        val failingDataSource = TimerPreferencesDataSource(failingDataStore)

        val fallback = failingDataSource.preferences.first()
        assertTrue(fallback.fromReadError)
        assertTrue(fallback.pinnedAppProtectionEnabled)
        assertFalse(fallback.requirePinToStop)
    }

    @Test
    fun testSaveAndClearActiveTimerStopPolicy() = runTest(testDispatcher) {
        dataSource.saveTimerStarted(
            durationSeconds = 900L,
            startedAtMillis = 42_000L,
            commitmentMode = true,
            requirePinToStop = true,
        )
        var prefs = dataSource.preferences.first()
        assertEquals(true, prefs.activeCommitmentMode)
        assertEquals(true, prefs.activeRequirePinToStop)

        // Mismatched timestamp must leave active policy untouched
        dataSource.clearActiveTimerIfMatches(99_999L)
        prefs = dataSource.preferences.first()
        assertEquals(true, prefs.activeCommitmentMode)
        assertEquals(true, prefs.activeRequirePinToStop)

        // Matching timestamp clears both active policy keys
        dataSource.clearActiveTimerIfMatches(42_000L)
        prefs = dataSource.preferences.first()
        assertNull(prefs.activeCommitmentMode)
        assertNull(prefs.activeRequirePinToStop)

        // clearActiveTimer also clears active policy keys
        dataSource.saveTimerStarted(
            durationSeconds = 600L,
            startedAtMillis = 55_000L,
            commitmentMode = true,
            requirePinToStop = false,
        )
        assertEquals(true, dataSource.preferences.first().activeCommitmentMode)
        assertEquals(false, dataSource.preferences.first().activeRequirePinToStop)

        dataSource.clearActiveTimer()
        prefs = dataSource.preferences.first()
        assertNull(prefs.activeCommitmentMode)
        assertNull(prefs.activeRequirePinToStop)
    }

    @Test
    fun testStaleActivePolicyFromDifferentTimestampIsIgnored() = runTest(testDispatcher) {
        dataSource.saveTimerStarted(
            durationSeconds = 900L,
            startedAtMillis = 10_000L,
            commitmentMode = false,
            requirePinToStop = false,
        )
        // Simulate a rollback/base write updating STARTED_AT_MILLIS without clearing active policy keys
        dataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.STARTED_AT_MILLIS] = 20_000L
        }

        val prefs = dataSource.preferences.first()
        assertEquals(20_000L, prefs.startedAtMillis)
        assertNull(prefs.activeCommitmentMode)
        assertNull(prefs.activeRequirePinToStop)
    }

    @Test
    fun testPreferencesRetriesAndRecoversAfterTransientIOException() = runTest {
        var attempts = 0
        val flakyDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow {
                attempts++
                if (attempts == 1) {
                    throw IOException("transient read failure")
                }
                emit(
                    androidx.datastore.preferences.core.preferencesOf(
                        TimerPreferenceKeys.REQUIRE_PIN_TO_STOP to true,
                        TimerPreferenceKeys.COMMITMENT_MODE to true,
                    )
                )
            }

            override suspend fun updateData(
                transform: suspend (t: Preferences) -> Preferences
            ): Preferences = throw UnsupportedOperationException()
        }
        val flakySource = TimerPreferencesDataSource(flakyDataStore)

        val emissions = mutableListOf<TimerPreferences>()
        flakySource.preferences.collect { prefs ->
            emissions += prefs
        }

        assertEquals(2, attempts)
        assertEquals(2, emissions.size)
        assertTrue(emissions[0].fromReadError)
        assertFalse(emissions[1].fromReadError)
        assertTrue(emissions[1].commitmentMode)
        assertTrue(emissions[1].requirePinToStop)
    }

    @Test
    fun testFirstHealthyOrNullRetriesTransientErrorAndStopsAfterLimit() = runTest {
        val recoveringFlow = kotlinx.coroutines.flow.flowOf(
            TimerPreferences(fromReadError = true),
            TimerPreferences(lastDurationSeconds = 600L, startedAtMillis = 12_345L, fromReadError = false),
        )
        val recovered = recoveringFlow.firstHealthyOrNull(maxErrorEmissions = 3)
        assertEquals(12_345L, recovered?.startedAtMillis)
        assertEquals(600L, recovered?.lastDurationSeconds)

        var emittedErrors = 0
        val alwaysFailingFlow = flow {
            while (true) {
                emittedErrors++
                emit(TimerPreferences(fromReadError = true))
            }
        }
        val result = alwaysFailingFlow.firstHealthyOrNull(maxErrorEmissions = 3)
        assertNull(result)
        assertEquals(3, emittedErrors)
    }
}
