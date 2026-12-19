# Tasks: Kid-Proofing (Feature 007)

- [x] T001 Update `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, and `app/proguard-rules.pro` for AIDL, `USE_BIOMETRIC`, Shizuku `<queries>`, and `dev.rikka.shizuku:{api,provider}:13.1.5`.
- [x] T002 Add `requirePinToStop` and `pinnedAppProtectionEnabled` to `TimerPreferences.kt` and `TimerState.PinnedShield` to `TimerState.kt`.
- [x] T003 Create `security/DeviceCredentialAuthenticator.kt` using framework `BiometricPrompt` (`DEVICE_CREDENTIAL` only).
- [x] T004 Create `IShizukuUnpinService.aidl` and `shizuku/ShizukuUnpinUserService.kt`.
- [x] T005 Create `service/AppPinningController.kt`, `service/PinnedExpiryHandler.kt`, `ui/components/PinnedLockShieldOverlay.kt`, and `service/PinnedLockShieldManager.kt`.
- [x] T006 Update `service/TimerNotificationFactory.kt`, `service/LockTimerService.kt`, and `di/AppModule.kt`.
- [x] T007 Update `TimerViewModel.kt`, `StatusChip.kt`, `MainActivity.kt`, `HomeScreen.kt`, `SettingsActivity.kt`, `SettingsScreen.kt`, `SettingsComponents.kt`, `DebugInfoFormatter.kt`, `values/strings.xml`, and `values-sv/strings.xml`.
- [x] T008 Add and update unit/Robolectric Compose tests (`TimerPreferencesTest`, `TimerPreferencesDataSourceTest`, `TimerViewModelTest`, `PinnedExpiryHandlerTest`, `HomeScreenEmergencyUnlockTest`, `SettingsScreenTest`, `DebugInfoFormatterTest`).
- [x] T009 Verify F-Droid hygiene, version sync, `lintDebug`, `testDebugUnitTest`, `compileDebugAndroidTestKotlin`, and `assembleRelease`.
