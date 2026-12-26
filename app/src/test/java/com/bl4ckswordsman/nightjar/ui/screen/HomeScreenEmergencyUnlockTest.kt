package com.bl4ckswordsman.nightjar.ui.screen

import android.content.Context
import android.os.CancellationSignal
import android.os.PowerManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.data.TimerPreferences
import com.bl4ckswordsman.nightjar.data.TimerPreferencesDataSource
import com.bl4ckswordsman.nightjar.data.TimerRepository
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.security.DeviceAuthOutcome
import com.bl4ckswordsman.nightjar.security.DeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.service.LockTimerService
import com.bl4ckswordsman.nightjar.ui.components.EMERGENCY_SLIDER_THUMB_TAG
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPowerManager

@RunWith(RobolectricTestRunner::class)
@Config(
    qualifiers = "w411dp-h891dp-xxhdpi",
    shadows = [HomeScreenEmergencyUnlockTest.NoOpThermalPowerManagerShadow::class],
)
class HomeScreenEmergencyUnlockTest {

    @Implements(PowerManager::class)
    class NoOpThermalPowerManagerShadow : ShadowPowerManager() {
        @Implementation
        protected fun addThermalStatusListener(
            executor: Executor,
            listener: PowerManager.OnThermalStatusChangedListener,
        ) {
            // Robolectric's stubbed IThermalService throws RuntimeException here.
        }

        @Implementation
        protected fun removeThermalStatusListener(
            listener: PowerManager.OnThermalStatusChangedListener,
        ) {
            // No-op paired with addThermalStatusListener stub.
        }
    }

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeDeviceCredentialAuthenticator(
        var secure: Boolean = true,
    ) : DeviceCredentialAuthenticator {
        var authCalls = 0
        var lastCallback: ((DeviceAuthOutcome, String?) -> Unit)? = null

        override fun isDeviceSecure(context: Context): Boolean = secure

        override fun authenticate(
            context: Context,
            title: String,
            subtitle: String,
            cancellationSignal: CancellationSignal,
            onResult: (DeviceAuthOutcome, String?) -> Unit,
        ) {
            authCalls++
            lastCallback = onResult
        }
    }

    private lateinit var app: android.app.Application
    private lateinit var mockDataSource: TimerPreferencesDataSource
    private lateinit var repository: TimerRepository
    private lateinit var preferencesFlow: MutableStateFlow<TimerPreferences>

    @Before
    fun setup() {
        app = RuntimeEnvironment.getApplication()
        mockDataSource = mock()
        preferencesFlow = MutableStateFlow(
            TimerPreferences(
                commitmentMode = true,
                requirePinToStop = false,
            )
        )
        whenever(mockDataSource.preferences).thenReturn(preferencesFlow)
        repository = TimerRepository(mockDataSource)
        repository.updateState(
            TimerState.Running(
                totalSeconds = 300L,
                remainingSeconds = 250L,
                startedAtMillis = 1_000L,
            )
        )
    }

    private fun renderHomeScreen(vm: TimerViewModel, fakeAuth: FakeDeviceCredentialAuthenticator) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            NightjarTheme {
                HomeScreen(
                    viewModel = vm,
                    onNavigateToSettings = {},
                    deviceAuthenticator = fakeAuth,
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500L)
    }

    private fun openEmergencySheetAndSlide() {
        val lockedText = app.getString(R.string.btn_commitment_locked)
        val lockedNode = composeTestRule.onNodeWithText(lockedText, useUnmergedTree = true)
        lockedNode.performTouchInput { down(center) }
        composeTestRule.mainClock.advanceTimeBy(5_100L)
        lockedNode.performTouchInput { up() }
        composeTestRule.mainClock.advanceTimeBy(1_000L)

        composeTestRule.onNodeWithText(app.getString(R.string.sheet_emergency_unlock_title))
            .assertIsDisplayed()

        composeTestRule.onNodeWithText(app.getString(R.string.slider_slide_to_stop))
            .performTouchInput {
                swipeRight(startX = left, endX = left + 2_000f, durationMillis = 300L)
            }
        composeTestRule.mainClock.advanceTimeBy(1_500L)
    }

    @Test
    fun slider_stopsDirectly_whenRequirePinDisabled() {
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()

        assertEquals(0, fakeAuth.authCalls)
        val startedService = shadowOf(app).nextStartedService
        assertNotNull(startedService)
        assertEquals(LockTimerService.ACTION_STOP, startedService.action)
    }

    @Test
    fun slider_requiresDeviceCredential_whenEnabledAndSecure() {
        preferencesFlow.value = TimerPreferences(commitmentMode = true, requirePinToStop = true)
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()

        // Prompt invoked, timer NOT stopped yet
        assertEquals(1, fakeAuth.authCalls)
        assertNull(shadowOf(app).nextStartedService)

        // Canceling keeps timer running
        fakeAuth.lastCallback?.invoke(DeviceAuthOutcome.CANCELED, null)
        composeTestRule.mainClock.advanceTimeBy(500L)
        assertNull(shadowOf(app).nextStartedService)

        // Retry and authenticate -> timer stops with force = true
        openEmergencySheetAndSlide()
        assertEquals(2, fakeAuth.authCalls)
        fakeAuth.lastCallback?.invoke(DeviceAuthOutcome.AUTHENTICATED, null)
        composeTestRule.mainClock.advanceTimeBy(500L)

        val startedService = shadowOf(app).nextStartedService
        assertNotNull(startedService)
        assertEquals(LockTimerService.ACTION_STOP, startedService.action)
        assertEquals(true, startedService.getBooleanExtra(LockTimerService.EXTRA_FORCE_STOP, false))
        assertEquals(true, startedService.getBooleanExtra(LockTimerService.EXTRA_CREDENTIAL_VERIFIED, false))
        assertEquals(
            1_000L,
            startedService.getLongExtra(
                LockTimerService.EXTRA_EXPECTED_STARTED_AT_MILLIS,
                LockTimerService.NO_EXPECTED_STARTED_AT,
            ),
        )
    }

    @Test
    fun slider_errorOutcome_keepsTimerRunning() {
        preferencesFlow.value = TimerPreferences(commitmentMode = true, requirePinToStop = true)
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()
        fakeAuth.lastCallback?.invoke(DeviceAuthOutcome.ERROR, "Auth failed")
        composeTestRule.mainClock.advanceTimeBy(500L)

        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun slider_failsSafe_whenDeviceLockRemovedAfterEnablingSetting() {
        preferencesFlow.value = TimerPreferences(commitmentMode = true, requirePinToStop = true)
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = false)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()

        assertEquals(0, fakeAuth.authCalls)
        val startedService = shadowOf(app).nextStartedService
        assertNotNull(startedService)
        assertEquals(LockTimerService.ACTION_STOP, startedService.action)
    }

    @Test
    fun pinnedShield_disablesStartButton_andDoesNotStartTimer() {
        repository.updateState(TimerState.PinnedShield)
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        val startText = app.getString(R.string.btn_start_timer)
        composeTestRule.onNode(hasText(startText), useUnmergedTree = true)
            .assert(hasAnyAncestor(isNotEnabled()))
            .performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)

        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun slider_ignoresLateAuthSuccess_afterTimerExpiresToPinnedShield() {
        preferencesFlow.value = TimerPreferences(commitmentMode = true, requirePinToStop = true)
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()
        assertEquals(1, fakeAuth.authCalls)

        // Timer expires into PinnedShield while credential prompt is open, canceling the signal
        repository.updateState(TimerState.PinnedShield)
        composeTestRule.mainClock.advanceTimeBy(300L)

        // Late AUTHENTICATED callback must be ignored and must not stop/clear PinnedShield
        fakeAuth.lastCallback?.invoke(DeviceAuthOutcome.AUTHENTICATED, null)
        composeTestRule.mainClock.advanceTimeBy(300L)

        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun slider_ignoresLateAuthSuccess_whenTimerRunWasReplaced() {
        preferencesFlow.value = TimerPreferences(commitmentMode = true, requirePinToStop = true)
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()
        assertEquals(1, fakeAuth.authCalls)

        // Replacement run starts with a different startedAtMillis (without canceling the signal)
        repository.updateState(
            TimerState.Running(
                totalSeconds = 600L,
                remainingSeconds = 599L,
                startedAtMillis = 9_999L,
            )
        )
        composeTestRule.mainClock.advanceTimeBy(300L)

        // Late AUTHENTICATED callback from the previous run must not stop the replacement run
        fakeAuth.lastCallback?.invoke(DeviceAuthOutcome.AUTHENTICATED, null)
        composeTestRule.mainClock.advanceTimeBy(300L)

        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun slider_requiresDeviceCredential_whenReadErrorOccurs() {
        preferencesFlow.value = TimerPreferences(
            commitmentMode = true,
            requirePinToStop = false,
            fromReadError = true,
        )
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()

        // Policy is unresolved (null) after a read error -> must prompt for credential on secure device
        assertEquals(1, fakeAuth.authCalls)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun slider_usesLatchedRunningPolicy_whenSettingToggledOffAfterStart() {
        preferencesFlow.value = TimerPreferences(
            commitmentMode = false,
            requirePinToStop = false,
        )
        repository.updateState(
            TimerState.Running(
                totalSeconds = 300L,
                remainingSeconds = 250L,
                startedAtMillis = 1_000L,
                commitmentMode = true,
                requirePinToStop = true,
            )
        )
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        renderHomeScreen(vm, fakeAuth)

        openEmergencySheetAndSlide()

        // Must honor latched true policy from Running state, not the later off-toggle
        assertEquals(1, fakeAuth.authCalls)
        assertNull(shadowOf(app).nextStartedService)

        fakeAuth.lastCallback?.invoke(DeviceAuthOutcome.AUTHENTICATED, null)
        composeTestRule.mainClock.advanceTimeBy(500L)

        val startedService = shadowOf(app).nextStartedService
        assertNotNull(startedService)
        assertEquals(LockTimerService.ACTION_STOP, startedService.action)
        assertEquals(true, startedService.getBooleanExtra(LockTimerService.EXTRA_FORCE_STOP, false))
        assertEquals(true, startedService.getBooleanExtra(LockTimerService.EXTRA_CREDENTIAL_VERIFIED, false))
    }

    @Test
    fun slider_rtlLayout_swipingLeftTriggersUnlockStop() {
        val fakeAuth = FakeDeviceCredentialAuthenticator(secure = true)
        val vm = TimerViewModel(app, repository)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NightjarTheme {
                    HomeScreen(
                        viewModel = vm,
                        onNavigateToSettings = {},
                        deviceAuthenticator = fakeAuth,
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500L)

        val lockedText = app.getString(R.string.btn_commitment_locked)
        val lockedNode = composeTestRule.onNodeWithText(lockedText, useUnmergedTree = true)
        lockedNode.performTouchInput { down(center) }
        composeTestRule.mainClock.advanceTimeBy(5_100L)
        lockedNode.performTouchInput { up() }
        composeTestRule.mainClock.advanceTimeBy(1_000L)

        composeTestRule.onNodeWithText(app.getString(R.string.sheet_emergency_unlock_title))
            .assertIsDisplayed()

        val thumbNode = composeTestRule.onNodeWithTag(EMERGENCY_SLIDER_THUMB_TAG)
        val initialThumbLeft = thumbNode
            .fetchSemanticsNode()
            .boundsInRoot
            .left

        thumbNode.performTouchInput {
            down(center)
            moveBy(Offset(-150f, 0f))
        }
        composeTestRule.mainClock.advanceTimeBy(100L)

        val midThumbLeft = thumbNode
            .fetchSemanticsNode()
            .boundsInRoot
            .left
        assertTrue(
            "Expected RTL thumb to move left with leftward drag ($midThumbLeft < $initialThumbLeft)",
            midThumbLeft < initialThumbLeft,
        )

        thumbNode.performTouchInput {
            moveBy(Offset(-1_850f, 0f))
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(1_500L)

        val startedService = shadowOf(app).nextStartedService
        assertNotNull(startedService)
        assertEquals(LockTimerService.ACTION_STOP, startedService.action)
    }
}
