# Implementation Plan: Sunset Overlay Reliability & One UI 9.0 Diagnostics

**Branch**: `008-sunset-overlay-reliability` | **Date**: 2026-12-24 | **Spec**: [spec.md](./spec.md)

## Architecture & Changes

### 1. `ComposeOverlayManager.kt`
- Upgrade `ServiceLifecycleOwner` to full `INITIALIZED -> CREATED -> STARTED -> RESUMED -> DESTROYED` transitions using `handleLifecycleEvent`, calling `controller.performAttach()` before `controller.performRestore(null)`, with idempotent `create()`, `resume()`, and `stop()`.
- Extract `internal fun resolveOverlayWindowContext(context: Context): Context`.
- Remove lazy `windowContext`/`windowManager` caching; resolve fresh per `show()`, store `activeWindowManager`, clear in `dismiss()`.
- Synchronize `owner.resume()` with `View.OnAttachStateChangeListener.onViewAttachedToWindow` (+ immediate `if (view.isAttachedToWindow) owner.resume()` guard).
- On API 35+, set `requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH`.
- Make `internal fun createLayoutParams()`: add `FLAG_HARDWARE_ACCELERATED`, remove deprecated `FLAG_TRANSLUCENT_STATUS` / `FLAG_TRANSLUCENT_NAVIGATION`, set `title = "NightjarSunsetOverlay"`.
- Add `composeView?.invalidate()` in `updateRemainingTime()` and `view.requestLayout(); view.invalidate()` in `onConfigurationChanged()`.
- Gate diagnostic `Log.d("NightjarOverlay", ...)` calls behind `BuildConfig.DEBUG`.

### 2. `PinnedLockShieldManager.kt`
- Reuse `resolveOverlayWindowContext(context)`, fresh `activeWindowManager` per `show()`, and attach-synchronized `owner.create()` / `owner.resume()`.
- Make `internal fun createLayoutParams()`: add `FLAG_HARDWARE_ACCELERATED`, set `title = "NightjarPinnedLockShield"`, strictly preserving `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN`, `PixelFormat.OPAQUE`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`, and omitting `FLAG_NOT_TOUCHABLE` / `FLAG_LAYOUT_NO_LIMITS`.
- Call `view.requestLayout()` / `view.invalidate()` in `onConfigurationChanged()`.

### 3. `SunsetOverlayCommon.kt`, `FluidLiquidOverlay.kt`, `AuroraOverlay.kt`
- Add pure helpers: `SunsetCountdownSnapshot`, `computeCountdownSnapshot(...)`, `shouldUseFallbackFrame(...)`.
- Add `runOverlayFrameLoop(...)` with sibling VSync and watchdog coroutines (cancelling sibling `Job` rather than parent scope when `onFrame` returns `false`).
- Update `rememberSunsetCountdownState(...)` to use `runOverlayFrameLoop`, enforce `remainingSeconds` as a monotonic floor when `startedAtMillis != null`, and emit a ~1 Hz `BuildConfig.DEBUG` heartbeat log.
- Update `FluidLiquidOverlay.kt` and `AuroraOverlay.kt` to use `runOverlayFrameLoop` and guard their quality downgrade watchdog with `isFull && !isFallback`.

### 4. Unit Tests
- New `ComposeOverlayManagerTest.kt` (Robolectric): `ServiceLifecycleOwner` state machine & cleanup, `ComposeOverlayManager.createLayoutParams()`, `PinnedLockShieldManager.createLayoutParams()`.
- Extended `SunsetOverlayCommonTest.kt`: `computeDisplayRemainingSeconds`, `computeCountdownSnapshot`, `shouldUseFallbackFrame`, and `runOverlayFrameLoop` coroutine tests (healthy vs stalled `MonotonicFrameClock`).

## Verification

- `./gradlew lint` (0 errors)
- `./gradlew test` (all tests pass)
- Manual One UI 9.0 device debugging on branch `008-sunset-overlay-reliability` via `./gradlew installDebug` and `adb logcat -v time -s NightjarOverlay ComposeOverlayManager LockTimerService`.

## Constitution Compliance

- **Declarative UI & State Hoisting**: Preserved; all overlay effects remain inside `LaunchedEffect`.
- **Test-Driven Verification**: All new state-machine, param-builder, countdown, and stall-recovery logic is unit-tested.
- **Clean Service & Process Boundaries**: Lifecycle owners stay scoped strictly to each overlay attachment; no new background services or permissions.
- **Platform Boundaries**: API 35+ frame-rate API guarded with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM` (`minSdk = 33`, `targetSdk = 36`, `compileSdk = 37`).
