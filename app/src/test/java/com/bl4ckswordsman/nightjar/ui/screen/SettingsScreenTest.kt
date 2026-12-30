package com.bl4ckswordsman.nightjar.ui.screen

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.bl4ckswordsman.nightjar.R
import com.bl4ckswordsman.nightjar.data.TimerPreferences
import com.bl4ckswordsman.nightjar.data.TimerPreferencesDataSource
import com.bl4ckswordsman.nightjar.data.TimerRepository
import com.bl4ckswordsman.nightjar.data.TimerState
import com.bl4ckswordsman.nightjar.ui.theme.NightjarTheme
import com.bl4ckswordsman.nightjar.viewmodel.TimerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * Unit tests verifying UI state survival, dialog behaviors, and settings persistence in [SettingsScreen].
 */
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var mockDataSource: TimerPreferencesDataSource
    private lateinit var repository: TimerRepository
    private lateinit var viewModel: TimerViewModel
    private val preferencesFlow = MutableStateFlow(
        TimerPreferences(
            customPresets = listOf(300L, 900L, 1800L, 3600L) // 5, 15, 30, 60 minutes
        )
    )

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        mockDataSource = mock()
        whenever(mockDataSource.preferences).thenReturn(preferencesFlow)
        repository = TimerRepository(mockDataSource)
        viewModel = TimerViewModel(context, repository)
    }

    /**
     * Verifies that the preset dialog's editable text field state survives screen recreation
     * via rememberSaveable and can be persisted successfully.
     */
    @Test
    fun presetDialog_stateSurvivesRecreation_andSavesEditedPresets() = runTest {
        val restorationTester = StateRestorationTester(composeTestRule)

        restorationTester.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel
                )
            }
        }

        // Open the presets dialog
        val presetsTitle = context.getString(R.string.settings_custom_presets_title)
        composeTestRule.onNodeWithText(presetsTitle).performScrollTo().performClick()

        val dialogTitle = context.getString(R.string.dialog_presets_title)
        composeTestRule.onNodeWithText(dialogTitle).assertIsDisplayed()

        // Edit preset 1 (5 -> 10) and preset 2 (15 -> 20)
        composeTestRule.onNode(hasText("5") and hasSetTextAction()).performTextReplacement("10")
        composeTestRule.onNode(hasText("15") and hasSetTextAction()).performTextReplacement("20")

        // Emulate screen / activity recreation
        restorationTester.emulateSavedInstanceStateRestore()

        // Dialog should remain open after recreation
        composeTestRule.onNodeWithText(dialogTitle).assertIsDisplayed()

        // Verify edited values persisted across recreation rather than re-reading initial presets
        composeTestRule.onNode(hasText("10") and hasSetTextAction()).assertIsDisplayed()
        composeTestRule.onNode(hasText("20") and hasSetTextAction()).assertIsDisplayed()

        // Click Save button
        val saveButtonText = context.getString(R.string.dialog_btn_save)
        composeTestRule.onNodeWithText(saveButtonText).performClick()

        composeTestRule.waitForIdle()

        // Verify that updated presets (10, 20, 30, 60) were saved
        verify(mockDataSource).saveCustomPresets(eq(listOf(10L, 20L, 30L, 60L)))
    }

    @Test
    fun toggleRows_fullRowTap_persistsUpdatedPreferences() = runTest {
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel
                )
            }
        }

        // Commitment mode (default false -> true)
        composeTestRule.onNodeWithText(context.getString(R.string.settings_commitment_mode_title))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        verify(mockDataSource).saveCommitmentMode(true)

        // Sunset mode (default true -> false)
        composeTestRule.onNodeWithText(context.getString(R.string.settings_sunset_mode_title))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        verify(mockDataSource).saveSunsetMode(false)

        // Sunset audio alert (default true -> false)
        composeTestRule.onNodeWithText(context.getString(R.string.settings_sunset_audio_title))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        verify(mockDataSource).saveSunsetAudioEnabled(false)
    }

    @Test
    fun sunsetDurationDropdown_selectingOption_persistsDuration() = runTest {
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_sunset_duration_title))
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.settings_sunset_duration_seconds, 45, 45)
        )
            .performClick()
        composeTestRule.waitForIdle()

        verify(mockDataSource).saveSunsetDuration(45L)
    }

    @Test
    fun runningTimer_disablesToggleRows() = runTest {
        repository.updateState(
            TimerState.Running(
                totalSeconds = 300L,
                remainingSeconds = 250L,
                startedAtMillis = 1_000L
            )
        )

        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_commitment_mode_title))
            .performScrollTo()
            .assertIsNotEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        verify(mockDataSource, never()).saveCommitmentMode(any())
    }

    @Test
    fun presetDialog_invalidInput_showsErrorAndDoesNotSave() = runTest {
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_custom_presets_title))
            .performScrollTo()
            .performClick()

        composeTestRule.onNode(hasText("5") and hasSetTextAction()).performTextReplacement("999")
        composeTestRule.onNodeWithText(context.getString(R.string.dialog_btn_save)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.dialog_invalid_input)).assertExists()
        verify(mockDataSource, never()).saveCustomPresets(any())
    }

    @Test
    fun copyDebugInfo_copiesFormattedSnapshotToClipboard() = runTest {
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_about_debug_info))
            .performScrollTo()
            .performClick()

        composeTestRule.waitForIdle()

        val clipboard = context.getSystemService(ClipboardManager::class.java)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            clipboard?.primaryClip != null
        }
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assert(clipText.contains("App: Nightjar "))
        assert(clipText.contains("Android: "))
        assert(clipText.contains("Permissions: "))
        assert(clipText.contains("DeviceSecure="))
        assert(clipText.contains("Shizuku="))
    }

    @Test
    fun requirePinToStop_hiddenWhenCommitmentOff_shownWhenOn_andChecksDeviceLock() = runTest {
        val fakeAuth = object : com.bl4ckswordsman.nightjar.security.DeviceCredentialAuthenticator {
            var secure = false
            override fun isDeviceSecure(context: Context): Boolean = secure
            override fun authenticate(
                context: Context,
                title: String,
                subtitle: String,
                cancellationSignal: android.os.CancellationSignal,
                onResult: (com.bl4ckswordsman.nightjar.security.DeviceAuthOutcome, String?) -> Unit,
            ) = Unit
        }
        val fakePinning = fakeAppPinningController(com.bl4ckswordsman.nightjar.service.ShizukuStatus.NOT_INSTALLED)

        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel,
                    deviceAuthenticator = fakeAuth,
                    appPinningController = fakePinning,
                )
            }
        }

        val pinTitle = context.getString(R.string.settings_require_pin_title)
        composeTestRule.onNodeWithText(pinTitle).assertDoesNotExist()

        // Enable commitment mode in flow
        preferencesFlow.value = preferencesFlow.value.copy(commitmentMode = true)
        composeTestRule.waitForIdle()

        // Insecure device -> opens NoDeviceLockDialog and does NOT persist true
        composeTestRule.onNodeWithText(pinTitle).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.dialog_no_device_lock_title))
            .assertIsDisplayed()
        verify(mockDataSource, never()).saveRequirePinToStop(true)

        // Dismiss dialog, make device secure, toggle again -> persists true
        composeTestRule.onNodeWithText(context.getString(android.R.string.cancel)).performClick()
        fakeAuth.secure = true
        composeTestRule.onNodeWithText(pinTitle).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        verify(mockDataSource).saveRequirePinToStop(true)
    }

    @Test
    fun pinnedAppProtection_toggleOff_persistsPreference() = runTest {
        val fakePinning = fakeAppPinningController(com.bl4ckswordsman.nightjar.service.ShizukuStatus.AUTHORIZED)
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel,
                    appPinningController = fakePinning,
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_pinned_protection_title))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        verify(mockDataSource).savePinnedAppProtectionEnabled(false)
    }

    @Test
    fun pinnedAppProtection_toggleOnWithoutOverlayOrShizuku_showsOverlayDialog() = runTest {
        preferencesFlow.value = preferencesFlow.value.copy(pinnedAppProtectionEnabled = false)
        val fakePinning = fakeAppPinningController(com.bl4ckswordsman.nightjar.service.ShizukuStatus.NOT_INSTALLED)
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel,
                    appPinningController = fakePinning,
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_pinned_protection_title))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.dialog_overlay_title))
            .assertIsDisplayed()
        verify(mockDataSource, never()).savePinnedAppProtectionEnabled(true)
    }

    @Test
    fun pinnedAppProtection_toggleOnWithoutOverlayWithShizukuAuthorized_showsOverlayDialog() = runTest {
        preferencesFlow.value = preferencesFlow.value.copy(pinnedAppProtectionEnabled = false)
        val fakePinning = fakeAppPinningController(com.bl4ckswordsman.nightjar.service.ShizukuStatus.AUTHORIZED)
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel,
                    appPinningController = fakePinning,
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_pinned_protection_title))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.dialog_overlay_title))
            .assertIsDisplayed()
        verify(mockDataSource, never()).savePinnedAppProtectionEnabled(true)
    }

    @Test
    fun shizukuRow_displaysStatusLabelForEachState() = runTest {
        val expectedByStatus = mapOf(
            com.bl4ckswordsman.nightjar.service.ShizukuStatus.NOT_INSTALLED to R.string.settings_perm_shizuku_not_installed,
            com.bl4ckswordsman.nightjar.service.ShizukuStatus.NOT_RUNNING to R.string.settings_perm_shizuku_not_running,
            com.bl4ckswordsman.nightjar.service.ShizukuStatus.PERMISSION_REQUIRED to R.string.settings_perm_shizuku_permission_required,
            com.bl4ckswordsman.nightjar.service.ShizukuStatus.AUTHORIZED to R.string.settings_perm_shizuku_authorized,
        )

        var currentStatus = com.bl4ckswordsman.nightjar.service.ShizukuStatus.NOT_INSTALLED
        var triggerRefresh: (() -> Unit)? = null
        val fakePinning = object : com.bl4ckswordsman.nightjar.service.AppPinningController {
            override fun isAppPinned(): Boolean = false
            override fun isKeyguardLocked(): Boolean = false
            override fun isScreenInteractive(): Boolean = true
            override fun getShizukuStatus() = currentStatus
            override fun requestShizukuPermission(requestCode: Int) = Unit
            override suspend fun tryUnpinViaShizuku(): Boolean = false
            override fun registerShizukuListeners(
                onBinderChanged: () -> Unit,
                onPermissionResult: (Int, Int) -> Unit,
            ): () -> Unit {
                triggerRefresh = onBinderChanged
                return {}
            }
        }

        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel,
                    appPinningController = fakePinning,
                )
            }
        }

        for ((status, expectedRes) in expectedByStatus) {
            currentStatus = status
            triggerRefresh?.invoke()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(context.getString(expectedRes))
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    @Test
    fun languagePollRow_opensDiscussionUrlInBrowser() = runTest {
        composeTestRule.setContent {
            NightjarTheme {
                SettingsScreen(
                    onNavigateBack = {},
                    timerViewModel = viewModel,
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.settings_language_request_title))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        val startedIntent = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertNotNull(startedIntent)
        assertEquals(Intent.ACTION_VIEW, startedIntent.action)
        assertEquals("https://github.com/JoestarLabs/nightjar/discussions/82", startedIntent.dataString)
    }

    private fun fakeAppPinningController(
        status: com.bl4ckswordsman.nightjar.service.ShizukuStatus,
    ) = object : com.bl4ckswordsman.nightjar.service.AppPinningController {
        override fun isAppPinned(): Boolean = false
        override fun isKeyguardLocked(): Boolean = false
        override fun isScreenInteractive(): Boolean = true
        override fun getShizukuStatus() = status
        override fun requestShizukuPermission(requestCode: Int) = Unit
        override suspend fun tryUnpinViaShizuku(): Boolean = false
        override fun registerShizukuListeners(
            onBinderChanged: () -> Unit,
            onPermissionResult: (Int, Int) -> Unit,
        ): () -> Unit = {}
    }
}
