package com.bl4ckswordsman.nightjar

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bl4ckswordsman.nightjar.data.TimerPreferenceKeys
import com.bl4ckswordsman.nightjar.data.TimerPreferencesDataSource
import com.bl4ckswordsman.nightjar.data.TimerRepository
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.security.DeviceAuthOutcome
import com.bl4ckswordsman.nightjar.security.DeviceCredentialAuthenticator
import com.bl4ckswordsman.nightjar.service.AppPinningController
import com.bl4ckswordsman.nightjar.service.LockTimerService
import com.bl4ckswordsman.nightjar.service.ShizukuStatus
import com.bl4ckswordsman.nightjar.ui.components.EMERGENCY_SLIDER_THUMB_TAG
import com.bl4ckswordsman.nightjar.ui.components.EmergencyUnlockSlider
import com.bl4ckswordsman.nightjar.ui.screen.HomeScreen
import com.bl4ckswordsman.nightjar.ui.screen.LANGUAGE_POLL_URL
import com.bl4ckswordsman.nightjar.ui.screen.SettingsScreen
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Compose UI tests covering RTL emergency unlock and Settings language workflows.
 *
 * Run on a connected Android 13+ (API 33+) device or emulator via `./gradlew connectedAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class LocalizationInstrumentedTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun emergencyUnlockSlider_rtlLayout_movesThumbLeftAndConfirmsUnlock() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        var confirmed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NightjarTheme {
                    EmergencyUnlockSlider(
                        onConfirmUnlock = { confirmed = true },
                        onCancel = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithText(targetContext.getString(R.string.slider_slide_to_stop))
            .assertIsDisplayed()

        val thumbNode = composeTestRule.onNodeWithTag(EMERGENCY_SLIDER_THUMB_TAG)
        val initialThumbLeft = thumbNode.fetchSemanticsNode().boundsInRoot.left

        thumbNode.performTouchInput {
            down(center)
            moveBy(Offset(-150f, 0f))
        }
        composeTestRule.waitForIdle()

        val midThumbLeft = thumbNode.fetchSemanticsNode().boundsInRoot.left
        assertTrue(
            "Expected RTL thumb to move left with leftward drag ($midThumbLeft < $initialThumbLeft)",
            midThumbLeft < initialThumbLeft,
        )

        thumbNode.performTouchInput {
            moveBy(Offset(-(initialThumbLeft.coerceAtLeast(1_000f)), 0f))
            up()
        }

        composeTestRule.waitUntil(timeoutMillis = 3_000L) { confirmed }
        assertTrue(confirmed)
    }

    @Test
    fun emergencyUnlockSlider_rtlLayout_draggingRightDoesNotConfirmUnlock() {
        var confirmed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NightjarTheme {
                    EmergencyUnlockSlider(
                        onConfirmUnlock = { confirmed = true },
                        onCancel = {},
                    )
                }
            }
        }

        val thumbNode = composeTestRule.onNodeWithTag(EMERGENCY_SLIDER_THUMB_TAG)
        thumbNode.performTouchInput {
            down(center)
            moveBy(Offset(1_000f, 0f))
            up()
        }
        composeTestRule.waitForIdle()

        assertFalse(confirmed)
    }

    @Test
    fun homeScreen_rtlLayout_holdLockedButtonAndSlideLeftDispatchesForceStop() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val capturingContext = IntentCapturingContext(targetContext)
        val dataStore = InMemoryPreferencesDataStore(
            preferencesOf(
                TimerPreferenceKeys.COMMITMENT_MODE to true,
                TimerPreferenceKeys.REQUIRE_PIN_TO_STOP to false,
            )
        )
        val repository = TimerRepository(TimerPreferencesDataSource(dataStore)).apply {
            updateState(
                TimerState.Running(
                    totalSeconds = 300L,
                    remainingSeconds = 250L,
                    startedAtMillis = 1_000L,
                    commitmentMode = true,
                    requirePinToStop = false,
                )
            )
        }
        val viewModel = TimerViewModel(capturingContext, repository)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NightjarTheme {
                    HomeScreen(
                        viewModel = viewModel,
                        onNavigateToSettings = {},
                        deviceAuthenticator = FakeDeviceCredentialAuthenticator(secure = false),
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500L)

        val lockedNode = composeTestRule.onNodeWithText(
            targetContext.getString(R.string.btn_commitment_locked),
            useUnmergedTree = true,
        )
        lockedNode.performTouchInput { down(center) }
        composeTestRule.mainClock.advanceTimeBy(5_100L)
        lockedNode.performTouchInput { up() }
        composeTestRule.mainClock.advanceTimeBy(1_000L)

        composeTestRule.onNodeWithText(targetContext.getString(R.string.sheet_emergency_unlock_title))
            .assertIsDisplayed()

        val thumbNode = composeTestRule.onNodeWithTag(EMERGENCY_SLIDER_THUMB_TAG)
        val initialThumbLeft = thumbNode.fetchSemanticsNode().boundsInRoot.left

        thumbNode.performTouchInput {
            down(center)
            moveBy(Offset(-150f, 0f))
        }
        composeTestRule.mainClock.advanceTimeBy(100L)

        val midThumbLeft = thumbNode.fetchSemanticsNode().boundsInRoot.left
        assertTrue(
            "Expected RTL thumb to move left with leftward drag ($midThumbLeft < $initialThumbLeft)",
            midThumbLeft < initialThumbLeft,
        )

        thumbNode.performTouchInput {
            moveBy(Offset(-2_000f, 0f))
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(1_500L)

        val stopIntent = capturingContext.startedServices.lastOrNull()
        assertNotNull(stopIntent)
        assertEquals(LockTimerService.ACTION_STOP, stopIntent?.action)
        assertEquals(true, stopIntent?.getBooleanExtra(LockTimerService.EXTRA_FORCE_STOP, false))
    }

    @Test
    fun settingsScreen_languageSection_launchesAppLocaleSettingsAndPollUrl() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val capturingContext = IntentCapturingContext(targetContext)
        val dataStore = InMemoryPreferencesDataStore(preferencesOf())
        val repository = TimerRepository(TimerPreferencesDataSource(dataStore))
        val viewModel = TimerViewModel(capturingContext, repository)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides capturingContext) {
                NightjarTheme {
                    SettingsScreen(
                        onNavigateBack = {},
                        timerViewModel = viewModel,
                        deviceAuthenticator = FakeDeviceCredentialAuthenticator(),
                        appPinningController = FakeAppPinningController(),
                    )
                }
            }
        }

        val languageLabel = targetContext.getString(R.string.settings_section_language)
        composeTestRule.onNode(hasText(languageLabel) and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        val expectedPackageUri = Uri.fromParts("package", targetContext.packageName, null)
        val localeSettingsIntent = capturingContext.startedActivities.firstOrNull {
            it.action == Settings.ACTION_APP_LOCALE_SETTINGS
        }
        assertNotNull(localeSettingsIntent)
        assertEquals(expectedPackageUri, localeSettingsIntent?.data)

        composeTestRule.onNodeWithText(targetContext.getString(R.string.settings_language_request_desc))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(targetContext.getString(R.string.settings_language_request_title))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        val pollIntent = capturingContext.startedActivities.firstOrNull {
            it.action == Intent.ACTION_VIEW
        }
        assertNotNull(pollIntent)
        assertEquals(LANGUAGE_POLL_URL, pollIntent?.dataString)
    }

    private class InMemoryPreferencesDataStore(
        initial: Preferences,
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = state.updateAndGet { transform(it) }
    }

    private class IntentCapturingContext(base: Context) : ContextWrapper(base) {
        val startedActivities = mutableListOf<Intent>()
        val startedServices = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            startedActivities += intent
        }

        override fun startActivity(intent: Intent, options: Bundle?) {
            startedActivities += intent
        }

        override fun startService(service: Intent): ComponentName? {
            startedServices += service
            return service.component ?: ComponentName(packageName, LockTimerService::class.java.name)
        }
    }

    private class FakeDeviceCredentialAuthenticator(
        private val secure: Boolean = false,
    ) : DeviceCredentialAuthenticator {
        override fun isDeviceSecure(context: Context): Boolean = secure

        override fun authenticate(
            context: Context,
            title: String,
            subtitle: String,
            cancellationSignal: CancellationSignal,
            onResult: (DeviceAuthOutcome, String?) -> Unit,
        ) {
            onResult(DeviceAuthOutcome.NO_CREDENTIAL_ENROLLED, null)
        }
    }

    private class FakeAppPinningController : AppPinningController {
        override fun isAppPinned(): Boolean = false
        override fun isKeyguardLocked(): Boolean = false
        override fun isScreenInteractive(): Boolean = true
        override fun getShizukuStatus(): ShizukuStatus = ShizukuStatus.NOT_INSTALLED
        override fun requestShizukuPermission(requestCode: Int) = Unit
        override suspend fun tryUnpinViaShizuku(): Boolean = false
        override fun registerShizukuListeners(
            onBinderChanged: () -> Unit,
            onPermissionResult: (Int, Int) -> Unit,
        ): () -> Unit = {}
    }
}
