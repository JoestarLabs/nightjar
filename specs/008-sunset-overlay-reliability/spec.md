# Feature Specification: Sunset Overlay Reliability & One UI 9.0 Diagnostics

**Feature Branch**: `008-sunset-overlay-reliability`
**Created**: 2026-12-24
**Status**: In Progress
**Tracking Issue**: [JoestarLabs/nightjar#78](https://github.com/JoestarLabs/nightjar/issues/78)

## Problem Statement

On a **Samsung Galaxy Z Fold 6 (Android 17, One UI 9.0)** running Nightjar v0.0.9, the sunset pre-lock overlay attaches and renders **frame 0** (initial countdown seconds + warning label) and then remains frozen until the device locks. The in-app preview (`SunsetAnimationPreviewDialog`) animates normally across all styles. Toggling the screen off/on during a preset timer occasionally unstuck the animation and countdown, while keeping the screen awake with Caffeinate prevented it from animating.

Because even the countdown number freezes while `LockTimerService` still locks the device on schedule, the failure is in **post-attach frame advancement or presentation** inside the `Service`-owned `TYPE_APPLICATION_OVERLAY` window, rather than in any individual shader or Canvas renderer.

## Requirements

### Functional Requirements

- **FR-001 (Full Lifecycle Contract)**: `ServiceLifecycleOwner` MUST follow the complete Android lifecycle state machine (`INITIALIZED -> CREATED -> STARTED -> RESUMED -> STARTED -> CREATED -> DESTROYED`) using `handleLifecycleEvent`, attach its `SavedStateRegistryController` before restoring, and clear its `ViewModelStore` on `stop()`.
- **FR-002 (Attach-Synchronized Resume)**: Both `ComposeOverlayManager` and `PinnedLockShieldManager` MUST call `owner.create()` before `WindowManager.addView(...)` and `owner.resume()` only when attached (`OnAttachStateChangeListener.onViewAttachedToWindow` or synchronous `view.isAttachedToWindow` check), so `WindowRecomposer`'s `PausableMonotonicFrameClock` always receives `ON_START` after registering its observer.
- **FR-003 (Fresh Display Context per Presentation)**: Both `ComposeOverlayManager` and `PinnedLockShieldManager` MUST resolve a fresh `TYPE_APPLICATION_OVERLAY` window context for `Display.DEFAULT_DISPLAY` and its `WindowManager` on each `show()`, clearing the reference in `dismiss()`, to avoid stale display/configuration bindings after foldable cover/main screen transitions.
- **FR-004 (Hardened Overlay Window Parameters)**:
  - `ComposeOverlayManager.createLayoutParams()` MUST include `FLAG_HARDWARE_ACCELERATED`, remove deprecated `FLAG_TRANSLUCENT_STATUS` / `FLAG_TRANSLUCENT_NAVIGATION` (`minSdk = 33`), retain `FLAG_NOT_FOCUSABLE`, `FLAG_NOT_TOUCHABLE`, `FLAG_LAYOUT_IN_SCREEN`, `FLAG_LAYOUT_NO_LIMITS`, `PixelFormat.TRANSLUCENT`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`, and set window title `"NightjarSunsetOverlay"`.
  - `PinnedLockShieldManager.createLayoutParams()` MUST include `FLAG_HARDWARE_ACCELERATED` and set window title `"NightjarPinnedLockShield"`, while strictly preserving `FLAG_NOT_FOCUSABLE`, `FLAG_LAYOUT_IN_SCREEN`, `PixelFormat.OPAQUE`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`, and omitting `FLAG_NOT_TOUCHABLE` and `FLAG_LAYOUT_NO_LIMITS`.
  - On API 35+ (`VANILLA_ICE_CREAM`), `ComposeOverlayManager` MUST set `ComposeView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH` so LTPO/VRR compositors do not throttle the overlay to static/1 Hz.
- **FR-005 (Redraw Nudges)**: `ComposeOverlayManager.updateRemainingTime()` MUST call `composeView?.invalidate()`, and `onConfigurationChanged()` in both overlay managers MUST call `view.requestLayout()` and `view.invalidate()` after `updateViewLayout`.
- **FR-006 (VSync Stall-Recovery Frame Loop)**: `SunsetOverlayCommon.kt` MUST provide a shared `runOverlayFrameLoop(...)` that runs normal `withFrameNanos` VSync ticks alongside a watchdog that takes over at ~30 fps (`33ms`) if VSync stalls for `>= 250ms`, and hands control back automatically when VSync resumes.
  - `rememberSunsetCountdownState` MUST drive wall-clock progress via `runOverlayFrameLoop` and apply `remainingSeconds` updates from `LockTimerService` as a monotonic floor when `startedAtMillis != null`.
  - `FluidLiquidOverlay` and `AuroraOverlay` MUST use `runOverlayFrameLoop` and suppress false-positive `WATCHDOG_FRAME_MS` quality downgrades during fallback ticks.
- **FR-007 (Debug-Only Telemetry)**: Diagnostic logs under tag `NightjarOverlay` MUST be strictly gated behind `if (BuildConfig.DEBUG)` so release and F-Droid builds emit zero diagnostic log spam.

### Non-Functional Requirements

- **NFR-001 (Zero Overhead on Healthy Devices)**: When VSync delivers frames normally, the stall-recovery watchdog performs no state writes and triggers no extra recompositions.
- **NFR-002 (F-Droid & Release Hygiene)**: No new dependencies, permissions, or ProGuard rules required.
- **NFR-003 (Automated Test Coverage)**: Unit tests MUST cover `ServiceLifecycleOwner` transitions, `ComposeOverlayManager.createLayoutParams()`, `PinnedLockShieldManager.createLayoutParams()`, countdown snapshot/stall helpers, and `runOverlayFrameLoop` under both healthy and stalled `MonotonicFrameClock` conditions.

## Success Criteria

- `./gradlew lint` exits with 0 errors.
- `./gradlew test` passes all existing and newly added unit tests.
- On a One UI 9.0 / Android 17 device running the debug build from `008-sunset-overlay-reliability`, logcat tag `NightjarOverlay` clearly distinguishes between healthy VSync, fallback-rescued VSync stall, `WindowRecomposer` pause, or SurfaceFlinger compositor issues.
