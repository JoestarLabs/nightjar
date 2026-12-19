# Feature Specification: Kid-Proofing (App Pinning Protection & PIN-Protected Commitment Mode)

**Feature Directory**: `specs/007-kid-proofing-pin-and-app-pinning`  
**GitHub Issue**: https://github.com/JoestarLabs/nightjar/issues/77  
**Status**: Implemented

## Summary

Closes two kid-proofing loopholes reported in issue #77:

1. **App Pinning Loophole**: On Android, entering Screen Pinning (`ActivityManager.LOCK_TASK_MODE_PINNED`) causes AOSP's `LockTaskController.setKeyguardState()` to disable the keyguard (`mWindowManager.disableKeyguard`). As a result, `DevicePolicyManager.lockNow()` turns off the screen, but waking the device returns directly to the pinned app without requiring the device PIN.
2. **Commitment Mode Stop Bypass**: Holding the locked timer button for 5 seconds and dragging the emergency unlock slider stops a committed timer without verifying the parent's/owner's device credential.

## Requirements

### FR-1: Layered App Pinning Protection
- When `pinnedAppProtectionEnabled` is `true` (default) and the timer expires while `ActivityManager.lockTaskModeState != LOCK_TASK_MODE_NONE`:
  - **Path A (Optional Shizuku Auto-Unpin)**: If Shizuku is installed, running, and authorized, invoke a transient AIDL `UserService` to execute `/system/bin/cmd activity task lock stop` (fallback `/system/bin/am task lock stop`), wait up to 1s for `LOCK_TASK_MODE_NONE` (confirming AOSP has re-enabled the keyguard), and call `DevicePolicyManager.lockNow()`.
  - **Path B (Default Zero-Setup Overlay Lock Shield)**: When Shizuku is unavailable, unauthorized, or fails to exit pinning, call `lockNow()` immediately to turn off the screen, transition to `TimerState.PinnedShield`, display an opaque touch-blocking Material 3 **"Time's up"** overlay (`TYPE_APPLICATION_OVERLAY`, keeping system navigation/unpin gestures usable), and monitor `lockTaskModeState` (pausing polling whenever the screen is off). Once unpinned, wait briefly for Android's keyguard transition and call `lockNow()` if `!isKeyguardLocked`, then dismiss the shield and stop the foreground service.

### FR-2: Device PIN / Pattern / Password Verification for Commitment Mode
- Add an optional sub-toggle **"Require device PIN to stop"** under **Commitment mode** in Settings (default `false`; visible when Commitment mode is enabled; disabled while the timer is running or shielded).
- Enabling it without a configured screen lock opens a `NoDeviceLockDialog` linking to `Settings.ACTION_SECURITY_SETTINGS` and does not persist `true`.
- When enabled and `KeyguardManager.isDeviceSecure == true`, completing the 5-second hold + emergency unlock slider prompts Android's framework `android.hardware.biometrics.BiometricPrompt` restricted strictly to `BiometricManager.Authenticators.DEVICE_CREDENTIAL` (PIN, pattern, or password — no biometrics).
- Only `AUTHENTICATED` (or fail-safe `NO_CREDENTIAL_ENROLLED` if the screen lock was removed after enabling the setting) triggers `stopTimer(force = true)`. `CANCELED` and `ERROR` keep the timer running.
- Any in-flight auth prompt is cancelled if the timer expires or the screen is disposed.

### FR-3: Optional Shizuku Settings UX & F-Droid Hygiene
- Show an optional **Shizuku** permission row in Settings with neutral styling when inactive (never alarmed as a missing required permission).
- Maintain strict F-Droid / FOSS compliance: pure Maven Central `dev.rikka.shizuku:{api,provider}:13.1.5`, no Google Play Services, no `android.permission.INTERNET`, and explicit R8 keep rules.

### FR-4: Localization & Diagnostics
- Provide full English (`values/strings.xml`) and Swedish (`values-sv/strings.xml`) strings.
- Include `DeviceSecure` and `Shizuku` status in `DebugInfoFormatter`.
