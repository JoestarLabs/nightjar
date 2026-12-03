# Research: Better Transitions, Animations, Feedback & Context Clues

**Feature**: `005-transitions-haptics-feedback` | **Date**: 2026-12-03

## 1. Native Haptic Feedback Strategy

- **Decision**: Use Compose `LocalHapticFeedback` + `HapticFeedbackType` (`SegmentFrequentTick`, `SegmentTick`, `GestureEnd`, `Confirm`, `LongPress`, `GestureThresholdActivate`, `ToggleOn`, `ToggleOff`, `Reject`) for all in-app Compose surfaces, and `View.performHapticFeedback(HapticFeedbackConstants.CONFIRM)` on the attached `ComposeView` in `ComposeOverlayManager` for the sunset warning cue.
- **Rationale**:
  - `View.performHapticFeedback` / `LocalHapticFeedback` requires **no `VIBRATE` permission**, automatically respects Android's system **Touch feedback** setting, and maps semantically to each device's actuator with platform fallbacks.
  - `compose-ui` in BOM `2026.11.01` exposes all expressive `HapticFeedbackType` constants natively.
- **Alternatives considered**:
  - `Vibrator` + `VibrationEffect.Composition`: requires `android.permission.VIBRATE` in `AndroidManifest.xml` and manual system-setting checks. Rejected for general UI; remains a documented fallback only if unfocused overlay windows suppress `View.performHapticFeedback` on specific OEMs.

## 2. Dial Fill-to-Wave Transition

- **Decision**: Introduce an explicit `DialPhase` state machine (`Idle`, `Filling`, `Waving`, `Calming`, `Drained`, `Regrowing`) in `ZenTimerDial`, with `WavyProgressRing` accepting `amplitude: () -> Float` so amplitude animates from `0f` to `1f` without recomposition.
- **Rationale**:
  - `calculateDialRingSize(adaptedSize, 16.dp)` places the `WavyProgressRing` center stroke on the exact same radius (`size/2 - 20.dp`) as `ZenTimerDial`'s `Canvas` track.
  - Blending the `Canvas` stroke width (`20.dp` → `16.dp`), handle radius (`12.dp` → `0.dp`), and gradient brush → solid `primary` during `Filling` makes the hand-off to `WavyProgressRing` at `amplitude = 0f` visually identical.
  - Interpolating `fillSweep(startAngle, liveRemainingAngle, fraction)` keeps the countdown wall-clock accurate during the fill.
  - Snapping `sweepAnim` to `continuousSweep.floatValue` before `Calming` fixes the existing stale-360° jump on Stop.
- **Alternatives considered**:
  - Drawing a custom wavy path on `Canvas`: duplicates Material 3 Expressive's `CircularWavyProgressIndicator` math unnecessarily.

## 3. Context-Aware Motion Policy

- **Decision**: Extract pure resolvers `resolveStartMotion(commitment, quality)` and `resolveExitMotion(exit, quality)` into `DialMotion.kt`, mapping `MotionTempo` (`Fast`, `Default`, `Slow`) onto `MaterialTheme.motionScheme` (`fastSpatialSpec`, `defaultSpatialSpec`, `slowSpatialSpec`, and `*EffectsSpec`).
- **Rationale**:
  - Reuses the project's existing `MaterialTheme.motionScheme` pattern (already used in `FluidLiquidOverlay` and `MaterialShapesOverlay`).
  - Pure policy functions are 100% JVM unit-testable without Compose UI tests.
  - Respects `EffectsQuality` (`FULL`, `REDUCED`, `MINIMAL`), snapping when `MINIMAL` (or system animations off) while preserving haptics.
