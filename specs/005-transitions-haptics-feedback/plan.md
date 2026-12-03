# Implementation Plan: Better Transitions, Animations, Feedback & Context Clues

**Branch**: `005-transitions-haptics-feedback` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/005-transitions-haptics-feedback/spec.md`

## Summary

Deliver smooth, context-aware dial start/exit transitions (`Idle` → `Filling` → `Waving`, and distinct `Stop` / `EmergencyUnlock` / `Finish` exits) paired with a semantic native haptic feedback layer (`NightjarHaptics`) across all interactive surfaces and the sunset overlay.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 17
**Primary Dependencies**: Jetpack Compose (BOM 2026.11.01), Material 3 (`1.5.0`, `CircularWavyProgressIndicator`, `MaterialTheme.motionScheme`), Hilt, Coroutines
**Storage**: N/A (no new persisted preferences; follows system Touch feedback setting)
**Testing**: JUnit 4, Robolectric 4.18.1, Compose UI Test (`createComposeRule`)
**Target Platform**: Android (`minSdk = 33`, `targetSdk = 36`, `compileSdk = 37.2`)
**Project Type**: Android mobile app
**Performance Goals**: 60/120 FPS; zero recomposition churn during wave amplitude animation
**Constraints**: No new permissions (`VIBRATE` not added), no new dependencies, respect `EffectsQuality`

## Constitution Check

- **I. Declarative UI & State Hoisting**: Compliant. `ZenTimerDial` receives hoisted `isFinishing`, `commitmentMode`, `effectsQuality`, `exitHint`. Haptics are invoked only inside event callbacks and `LaunchedEffect`, never during composition. Interactive previews added.
- **II. Unidirectional Data Flow & MVVM**: Compliant. No ViewModel/Repository/Service business logic changes required; `exitHint` is pure UI transition state in `HomeScreen`.
- **III. Dependency Injection via Hilt**: Compliant. No global singletons or service locators; `NightjarHaptics` is composition-scoped via `rememberNightjarHaptics()`.
- **IV. Test-Driven Verification**: Compliant. Pure logic (`NightjarHaptics`, `DialDetents`, `DialMotion`) tested via JVM unit tests; UI haptic wiring tested via Robolectric + `createComposeRule`.
- **V. Clean Service & Process Boundaries**: Compliant. Sunset overlay haptic runs inside `ComposeOverlayManager` on view attachment without altering service permissions or lifecycle.

## Project Structure

### Documentation (this feature)

```text
specs/005-transitions-haptics-feedback/
├── spec.md
├── plan.md
├── research.md
├── tasks.md
└── checklists/
    └── requirements.md
```

### Source Code (repository root)

```text
app/src/main/java/com/bl4ckswordsman/nightjar/
├── service/ComposeOverlayManager.kt          [MODIFY]
└── ui/
    ├── feedback/
    │   ├── NightjarHaptics.kt                [NEW]
    │   └── DialDetents.kt                    [NEW]
    ├── components/
    │   ├── DialMotion.kt                     [NEW]
    │   ├── WavyProgressRing.kt               [MODIFY]
    │   ├── ZenTimerDial.kt                   [MODIFY]
    │   ├── PresetChips.kt                    [MODIFY]
    │   ├── EmergencyUnlockSlider.kt          [MODIFY]
    │   └── DurationPickerSheet.kt            [MODIFY]
    └── screen/
        ├── HomeScreen.kt                     [MODIFY]
        ├── SettingsComponents.kt             [MODIFY]
        └── SettingsScreen.kt                 [MODIFY]

app/src/test/java/com/bl4ckswordsman/nightjar/ui/
├── feedback/
│   ├── NightjarHapticsTest.kt                [NEW]
│   └── DialDetentsTest.kt                    [NEW]
└── components/
    ├── DialMotionTest.kt                     [NEW]
    ├── WavyProgressRingTest.kt               [MODIFY]
    └── HapticsWiringTest.kt                  [NEW]
```
