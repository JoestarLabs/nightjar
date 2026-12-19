# Technical Plan: Kid-Proofing (Feature 007)

## Architecture

1. **Device Credential Auth (`security/DeviceCredentialAuthenticator.kt`)**
   - Hilt-bound `@Singleton` interface using Android framework `android.hardware.biometrics.BiometricPrompt` (`DEVICE_CREDENTIAL` only, zero added dependencies, works directly with `ComponentActivity`).
   - Injected into `MainActivity` / `SettingsActivity` and passed to `HomeScreen` / `SettingsScreen` so `TimerViewModel` never holds an `Activity` reference.

2. **App Pinning Controller (`service/AppPinningController.kt` + `shizuku/ShizukuUnpinUserService.kt`)**
   - Hilt-bound `@Singleton` interface encapsulating `ActivityManager.lockTaskModeState`, `KeyguardManager.isKeyguardLocked`, `PowerManager.isInteractive`, and optional Shizuku API 13+ binder/permission/UserService management.
   - `IShizukuUnpinService.aidl` + `ShizukuUnpinUserService` execute `cmd activity task lock stop` (fallback `am task lock stop`) under Shizuku's `uid=2000` (shell) context.
   - All static `Shizuku.*` calls are guarded via `runCatching` for safe execution in non-Shizuku and Robolectric environments.

3. **Expiry Coordinator (`service/PinnedExpiryHandler.kt`)**
   - Pure Kotlin coroutine coordinator tested in isolation.
   - Evaluates `pinnedProtectionEnabled`, `isAppPinned()`, `tryUnpinViaShizuku()`, and handles battery-friendly screen-aware `awaitUnpinAndLock()` polling (zero wakeups while screen is off).

4. **Opaque Lock Shield (`ui/components/PinnedLockShieldOverlay.kt` + `service/PinnedLockShieldManager.kt`)**
   - `TYPE_APPLICATION_OVERLAY` window with `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN` and `PixelFormat.OPAQUE`.
   - Intentionally omits `FLAG_NOT_TOUCHABLE` (blocks all touches to pinned app) and `FLAG_LAYOUT_NO_LIMITS` (preserves system Back/Recents and swipe-up-and-hold unpin gestures).

5. **Preferences & State (`data/TimerPreferences.kt`, `data/TimerState.kt`, `viewmodel/TimerViewModel.kt`)**
   - DataStore keys: `require_pin_to_stop` (default `false`), `pinned_app_protection_enabled` (default `true`).
   - New `TimerState.PinnedShield` state for UI & notification representation.
