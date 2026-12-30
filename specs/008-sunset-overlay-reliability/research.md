# Research: Sunset Overlay Freeze on One UI 9.0 / Android 17 (Issue #78)

## Failure Signature

From [Issue #78](https://github.com/JoestarLabs/nightjar/issues/78):
- Device: Samsung Galaxy Z Fold 6, Android 17, One UI 9.0, Nightjar v0.0.9.
- Overlay attaches and renders **frame 0** (initial `remainingSeconds` + `"Time is almost up!"`).
- Neither the countdown number nor the animation advances before the device locks on time.
- In-app preview (`SunsetAnimationPreviewDialog`) works for all styles.
- Turning screen off/on sometimes unstuck the animation; Caffeinate prevented that recovery.

## Why Frame 0 Looks Empty

At `progress == 0f`, all five sunset overlays (`FluidLiquidOverlay`, `AuroraOverlay`, `RisingWaveOverlay`, `MaterialShapesOverlay`, `SnowflakesOverlay`) draw minimal or invisible background layers. Thus a freeze right after frame 0 presents visually as "no animation and no countdown."

## Two Candidate Failure Layers

### Layer 1: Compose / `Choreographer` / `WindowRecomposer`
1. `ServiceLifecycleOwner` previously jumped directly to `Lifecycle.State.STARTED` *before* `windowManager.addView(view, params)` and never reached `RESUMED`.
2. `WindowRecomposer` wraps `AndroidUiFrameClock` in a `PausableMonotonicFrameClock` that resumes on `ON_START`. Calling `handleLifecycleEvent` through `CREATED` (before `addView`) and `ON_START -> ON_RESUME` (inside `onViewAttachedToWindow`) guarantees lifecycle observers see the proper transitions.
3. All five overlays ignored `remainingSeconds` updates whenever `startedAtMillis != null`, relying solely on `withFrameMillis` inside `rememberSunsetCountdownState`. A stalled frame clock froze both animation progress and displayed countdown text.
4. `FluidLiquidOverlay` and `AuroraOverlay` ran raw `while (true) { withFrameNanos { ... } }` loops with a frame-budget watchdog that would misinterpret ~33ms fallback cadence as sustained jank unless gated on `!isFallback`.

### Layer 2: One UI 9.0 SurfaceFlinger / LTPO / Foldable Display Context
1. `ComposeOverlayManager` and `PinnedLockShieldManager` both cached `windowContext` and `windowManager` via `by lazy` on `Display.DEFAULT_DISPLAY`. On foldables (Galaxy Z Fold 6), cover/main display switches between timer runs can leave a stale window context.
2. `createLayoutParams()` omitted `FLAG_HARDWARE_ACCELERATED` and retained deprecated `FLAG_TRANSLUCENT_STATUS` / `FLAG_TRANSLUCENT_NAVIGATION` flags (unnecessary at `minSdk = 33`).
3. On API 35+, LTPO/VRR compositors can drop `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE` overlay windows to static/1 Hz unless `View.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH` is hinted while active.
4. Adding a lightweight `view.invalidate()` nudge in `updateRemainingTime()` and `view.requestLayout(); view.invalidate()` in `onConfigurationChanged()` ensures `ViewRootImpl` traversal is requested on ticks and display changes.

## PR #79 Impact Check (2026-12-23)

PR #79 (`feat/kid-proofing-pin-and-app-pinning`) merged after the initial analysis:
- Consumed spec number `007` (`specs/007-kid-proofing-pin-and-app-pinning/`), so this work uses `008-sunset-overlay-reliability`.
- Added `PinnedLockShieldManager.kt`, which reuses `ServiceLifecycleOwner` and duplicates the lazy `windowContext` / `windowManager` pattern. Updating it alongside `ComposeOverlayManager.kt` keeps `ServiceLifecycleOwner` callers consistent while preserving the shield's intentional opaque, touch-blocking window flags.
- `ComposeOverlayManager.kt`, `SunsetOverlayCommon.kt`, and all five sunset overlay composables were unchanged by PR #79.

## Diagnostic Strategy

Because physical verification requires a One UI 9.0 device, `BuildConfig.DEBUG`-only logs under tag `NightjarOverlay` record:
- `show`: remaining/total/animation, display ID, display state, refresh rate.
- `attached` / `detached`: `isHardwareAccelerated`, `windowVisibility`, view bounds, lifecycle state.
- `updateRemainingTime`: remaining seconds sent by `LockTimerService`.
- `heartbeat` (~1 Hz): `vsyncFrames`, `fallbackFrames`, `progress`, `remaining`.
- `dismiss`: cleanup marker.
