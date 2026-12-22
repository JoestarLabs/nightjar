package com.bl4ckswordsman.nightjar

import android.content.Context
import com.bl4ckswordsman.nightjar.data.TimerPreferences
import com.bl4ckswordsman.nightjar.data.TimerPreferencesDataSource
import com.bl4ckswordsman.nightjar.data.TimerRepository
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var mockContext: Context
    private lateinit var mockDataSource: TimerPreferencesDataSource
    private lateinit var repository: TimerRepository
    private lateinit var viewModel: TimerViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockContext = mock()
        mockDataSource = mock()

        // Stub the preferences flow to return a default TimerPreferences
        val prefsFlow = MutableStateFlow(TimerPreferences(lastDurationSeconds = 300L))
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)

        repository = TimerRepository(mockDataSource)
        viewModel = TimerViewModel(mockContext, repository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is Idle`() = runTest {
        assertTrue(repository.currentState is TimerState.Idle)
    }

    @Test
    fun `selectedSeconds default is 300`() = runTest {
        advanceTimeBy(100)  // allow init coroutine to run
        assertEquals(300L, viewModel.selectedSeconds)
    }

    @Test
    fun `setSelectedSeconds clamps to min`() {
        viewModel.setSelectedSeconds(0L)
        assertEquals(TimerViewModel.MIN_SECONDS, viewModel.selectedSeconds)
    }

    @Test
    fun `setSelectedSeconds clamps to max`() {
        viewModel.setSelectedSeconds(99_999L)
        assertEquals(TimerViewModel.MAX_SECONDS, viewModel.selectedSeconds)
    }

    @Test
    fun `setSelectedSeconds stores valid value`() {
        viewModel.setSelectedSeconds(900L)
        assertEquals(900L, viewModel.selectedSeconds)
    }

    @Test
    fun `toggleTimer when idle starts foreground service with selected duration and commitment`() = runTest {
        viewModel.setSelectedSeconds(60L)
        viewModel.toggleTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockContext).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                getLongExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_DURATION_SECONDS, -1L) == 60L &&
                !getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, true)
        })
    }

    @Test
    fun `startTimer uses persisted commitmentMode even before collector updates`() = runTest {
        val prefsFlow = MutableStateFlow(TimerPreferences(lastDurationSeconds = 120L, commitmentMode = true))
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val freshRepo = TimerRepository(mockDataSource)
        val freshVm = TimerViewModel(mockContext, freshRepo)

        freshVm.setSelectedSeconds(120L)
        freshVm.toggleTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockContext).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                getLongExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_DURATION_SECONDS, -1L) == 120L &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, false)
        })
    }

    @Test
    fun `stopTimer respects commitmentMode unless force is true`() = runTest {
        val prefsFlow = MutableStateFlow(TimerPreferences(lastDurationSeconds = 300L, commitmentMode = true))
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val committedRepo = TimerRepository(mockDataSource)
        val committedVm = TimerViewModel(mockContext, committedRepo)
        advanceTimeBy(100)

        val startedAt = System.currentTimeMillis()
        committedRepo.updateState(
            TimerState.Running(
                totalSeconds = 60L,
                remainingSeconds = 30L,
                startedAtMillis = startedAt,
            )
        )

        // Non-forced stop should be blocked when commitmentMode is true
        committedVm.stopTimer(force = false)
        org.mockito.kotlin.verify(mockContext, org.mockito.kotlin.never()).startService(org.mockito.kotlin.any())

        // Forced stop should dispatch ACTION_STOP scoped to the running timer's startedAtMillis
        committedVm.stopTimer(force = true)
        org.mockito.kotlin.verify(mockContext).startService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_STOP &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_FORCE_STOP, false) &&
                getLongExtra(
                    com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_EXPECTED_STARTED_AT_MILLIS,
                    com.bl4ckswordsman.nightjar.service.LockTimerService.NO_EXPECTED_STARTED_AT,
                ) == startedAt
        })
    }

    @Test
    fun `stopTimer ignores forced stop during Finished or PinnedShield`() = runTest {
        val prefsFlow = MutableStateFlow(TimerPreferences(lastDurationSeconds = 300L, commitmentMode = true))
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val repo = TimerRepository(mockDataSource)
        val vm = TimerViewModel(mockContext, repo)
        advanceTimeBy(100)

        repo.updateState(TimerState.Finished)
        vm.stopTimer(force = true)

        repo.updateState(TimerState.PinnedShield)
        vm.stopTimer(force = true)

        org.mockito.kotlin.verify(mockContext, org.mockito.kotlin.never()).startService(org.mockito.kotlin.any())
    }

    @Test
    fun `setSunsetAudioEnabled updates preference`() = runTest {
        viewModel.setSunsetAudioEnabled(false)
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.kotlin.verify(mockDataSource).saveSunsetAudioEnabled(false)
    }

    @Test
    fun `setSunsetAnimation updates preference`() = runTest {
        viewModel.setSunsetAnimation(com.bl4ckswordsman.nightjar.data.SunsetAnimation.MATERIAL_SHAPES)
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.kotlin.verify(mockDataSource).saveSunsetAnimation(com.bl4ckswordsman.nightjar.data.SunsetAnimation.MATERIAL_SHAPES)
    }

    @Test
    fun `setRequirePinToStop updates preference`() = runTest {
        viewModel.setRequirePinToStop(true)
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.kotlin.verify(mockDataSource).saveRequirePinToStop(true)
    }

    @Test
    fun `setPinnedAppProtectionEnabled updates preference`() = runTest {
        viewModel.setPinnedAppProtectionEnabled(false)
        testDispatcher.scheduler.advanceUntilIdle()
        org.mockito.kotlin.verify(mockDataSource).savePinnedAppProtectionEnabled(false)
    }

    @Test
    fun `kid-proofing preference flows reflect repository updates`() = runTest {
        val prefsFlow = MutableStateFlow(
            TimerPreferences(
                requirePinToStop = true,
                pinnedAppProtectionEnabled = false,
            )
        )
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val freshVm = TimerViewModel(mockContext, TimerRepository(mockDataSource))
        advanceTimeBy(100)

        assertTrue(freshVm.requirePinToStop.value)
        assertFalse(freshVm.pinnedAppProtectionEnabled.value)
    }

    @Test
    fun `requirePinToStopPolicy stays null while unresolved or on read error and resolves on normal reads`() = runTest {
        val prefsFlow = MutableSharedFlow<TimerPreferences>(replay = 0)
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val freshVm = TimerViewModel(mockContext, TimerRepository(mockDataSource))

        testDispatcher.scheduler.runCurrent()
        assertNull(freshVm.requirePinToStopPolicy.value)

        prefsFlow.emit(TimerPreferences(requirePinToStop = false, fromReadError = true))
        testDispatcher.scheduler.runCurrent()
        assertNull(freshVm.requirePinToStopPolicy.value)

        prefsFlow.emit(TimerPreferences(requirePinToStop = false, fromReadError = false))
        testDispatcher.scheduler.runCurrent()
        assertEquals(false, freshVm.requirePinToStopPolicy.value)

        prefsFlow.emit(TimerPreferences(requirePinToStop = true, fromReadError = false))
        testDispatcher.scheduler.runCurrent()
        assertEquals(true, freshVm.requirePinToStopPolicy.value)
    }

    @Test
    fun `startTimer forwards requirePinToStop when commitmentMode and requirePinToStop are enabled`() = runTest {
        val prefsFlow = MutableStateFlow(
            TimerPreferences(
                lastDurationSeconds = 120L,
                commitmentMode = true,
                requirePinToStop = true,
            )
        )
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val freshVm = TimerViewModel(mockContext, TimerRepository(mockDataSource))

        freshVm.setSelectedSeconds(120L)
        freshVm.startTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockContext).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, false) &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, false)
        })
    }

    @Test
    fun `stopTimer respects latched commitmentMode on Running state even when preference is false`() = runTest {
        val prefsFlow = MutableStateFlow(
            TimerPreferences(
                lastDurationSeconds = 300L,
                commitmentMode = false,
                requirePinToStop = false,
            )
        )
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val repo = TimerRepository(mockDataSource)
        val vm = TimerViewModel(mockContext, repo)
        advanceTimeBy(100)

        repo.updateState(
            TimerState.Running(
                totalSeconds = 300L,
                remainingSeconds = 250L,
                startedAtMillis = 1_234L,
                commitmentMode = true,
                requirePinToStop = true,
            )
        )

        vm.stopTimer(force = false)
        org.mockito.kotlin.verify(mockContext, org.mockito.kotlin.never()).startService(org.mockito.kotlin.any())

        vm.stopTimer(force = true, credentialVerified = true)
        org.mockito.kotlin.verify(mockContext).startService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_STOP &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_FORCE_STOP, false) &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_CREDENTIAL_VERIFIED, false)
        })
    }

    @Test
    fun `startTimer fails closed to committed and PIN-protected when preference read fails with no prior load`() = runTest {
        val prefsFlow = MutableStateFlow(
            TimerPreferences(
                commitmentMode = false,
                requirePinToStop = false,
                fromReadError = true,
            )
        )
        whenever(mockDataSource.preferences).thenReturn(prefsFlow)
        val freshVm = TimerViewModel(mockContext, TimerRepository(mockDataSource))

        freshVm.setSelectedSeconds(120L)
        freshVm.startTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(mockContext).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, false) &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, false)
        })
    }

    @Test
    fun `startTimer preserves last known policy across transient read error`() = runTest {
        // Case 1: healthy false policy preserved across transient read error
        val falseCtx = mock<Context>()
        val falseDataSource = mock<TimerPreferencesDataSource>()
        val falseFlow = MutableStateFlow(
            TimerPreferences(
                commitmentMode = false,
                requirePinToStop = false,
                fromReadError = false,
            )
        )
        whenever(falseDataSource.preferences).thenReturn(falseFlow)
        val falseVm = TimerViewModel(falseCtx, TimerRepository(falseDataSource))
        testDispatcher.scheduler.runCurrent()

        falseFlow.value = TimerPreferences(
            commitmentMode = false,
            requirePinToStop = false,
            fromReadError = true,
        )
        testDispatcher.scheduler.runCurrent()

        falseVm.setSelectedSeconds(120L)
        falseVm.startTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(falseCtx).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                !getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, true) &&
                !getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, true)
        })

        // Case 2: healthy true policy preserved across transient read error
        val trueCtx = mock<Context>()
        val trueDataSource = mock<TimerPreferencesDataSource>()
        val trueFlow = MutableStateFlow(
            TimerPreferences(
                commitmentMode = true,
                requirePinToStop = true,
                fromReadError = false,
            )
        )
        whenever(trueDataSource.preferences).thenReturn(trueFlow)
        val trueVm = TimerViewModel(trueCtx, TimerRepository(trueDataSource))
        testDispatcher.scheduler.runCurrent()

        trueFlow.value = TimerPreferences(
            commitmentMode = false,
            requirePinToStop = false,
            fromReadError = true,
        )
        testDispatcher.scheduler.runCurrent()
        assertTrue(trueVm.commitmentMode.value)

        trueVm.setSelectedSeconds(120L)
        trueVm.startTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(trueCtx).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, false) &&
                getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, false)
        })
    }

    @Test
    fun `startTimer refreshes cached fallback policy from each successful read`() = runTest {
        val ctx = mock<Context>()
        val dataSource = mock<TimerPreferencesDataSource>()
        var currentPrefs = TimerPreferences(
            commitmentMode = false,
            requirePinToStop = false,
            fromReadError = true,
        )
        whenever(dataSource.preferences).thenAnswer {
            kotlinx.coroutines.flow.flowOf(currentPrefs)
        }
        val vm = TimerViewModel(ctx, TimerRepository(dataSource))
        testDispatcher.scheduler.runCurrent()

        // First startTimer() gets a healthy false/false read -> must refresh cache
        currentPrefs = TimerPreferences(
            commitmentMode = false,
            requirePinToStop = false,
            fromReadError = false,
        )
        vm.setSelectedSeconds(120L)
        vm.startTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        // Second startTimer() hits a read error -> must use refreshed false/false cache
        currentPrefs = TimerPreferences(
            commitmentMode = false,
            requirePinToStop = false,
            fromReadError = true,
        )
        vm.startTimer()
        testDispatcher.scheduler.advanceUntilIdle()

        org.mockito.kotlin.verify(
            ctx,
            org.mockito.kotlin.times(2),
        ).startForegroundService(org.mockito.kotlin.argThat {
            action == com.bl4ckswordsman.nightjar.service.LockTimerService.ACTION_START &&
                !getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_COMMITMENT_MODE, true) &&
                !getBooleanExtra(com.bl4ckswordsman.nightjar.service.LockTimerService.EXTRA_REQUIRE_PIN_TO_STOP, true)
        })
    }

    @Test
    fun `ViewModel resumes observing preferences after transient IOException`() = runTest {
        val ctx = mock<Context>()
        val shouldFail = java.util.concurrent.atomic.AtomicBoolean(true)
        val recoveredFlow = MutableStateFlow(
            androidx.datastore.preferences.core.preferencesOf(
                com.bl4ckswordsman.nightjar.data.TimerPreferenceKeys.COMMITMENT_MODE to true,
                com.bl4ckswordsman.nightjar.data.TimerPreferenceKeys.REQUIRE_PIN_TO_STOP to true,
            )
        )
        val flakyDataStore = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flow {
                if (shouldFail.get()) {
                    throw java.io.IOException("transient read error")
                }
                recoveredFlow.collect { emit(it) }
            }

            override suspend fun updateData(
                transform: suspend (t: androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences
            ) = throw UnsupportedOperationException()
        }
        val dataSource = TimerPreferencesDataSource(flakyDataStore)
        val vm = TimerViewModel(ctx, TimerRepository(dataSource))

        testDispatcher.scheduler.runCurrent()
        assertNull(vm.requirePinToStopPolicy.value)

        // Storage recovers; advance past retry backoff so the ViewModel resubscribes and recovers
        shouldFail.set(false)
        testDispatcher.scheduler.advanceTimeBy(1_500L)
        testDispatcher.scheduler.runCurrent()

        assertEquals(true, vm.requirePinToStopPolicy.value)
        assertTrue(vm.commitmentMode.value)
        assertTrue(vm.requirePinToStop.value)
    }

    @Test
    fun `read error fallback retries preserve user-edited selectedSeconds while Idle`() = runTest {
        val ctx = mock<Context>()
        val dataSource = mock<TimerPreferencesDataSource>()
        val prefsFlow = kotlinx.coroutines.flow.MutableSharedFlow<TimerPreferences>(replay = 0)
        whenever(dataSource.preferences).thenReturn(prefsFlow)
        val vm = TimerViewModel(ctx, TimerRepository(dataSource))
        testDispatcher.scheduler.runCurrent()

        // Initial read error emits default 300s
        prefsFlow.emit(TimerPreferences(lastDurationSeconds = 300L, fromReadError = true))
        testDispatcher.scheduler.runCurrent()
        assertEquals(300L, vm.selectedSeconds)

        // User selects 900s while Idle
        vm.setSelectedSeconds(900L)
        assertEquals(900L, vm.selectedSeconds)

        // Repeated read error retry must NOT reset selectedSeconds back to 300s
        prefsFlow.emit(TimerPreferences(lastDurationSeconds = 300L, fromReadError = true))
        testDispatcher.scheduler.runCurrent()
        assertEquals(900L, vm.selectedSeconds)
        assertNull(vm.requirePinToStopPolicy.value)
    }
}
