# Implementation Plan: Aurora Sunset Warning Animation

**Branch**: `006-aurora-sunset-animation` | **Date**: 2026-12-04 | **Spec**: [spec.md](file:///home/antigravity/JoestarLabs/nightjar/specs/006-aurora-sunset-animation/spec.md)

**Input**: Feature specification from `/specs/006-aurora-sunset-animation/spec.md`

## Summary

Add `SunsetAnimation.AURORA` ("Aurora" / "Norrsken") as a 6th sunset warning animation option. A single-pass AGSL `RuntimeShader` (`ShaderBrush`) renders a darkening night sky, twinkling stars, and multi-layered natural-color aurora curtains (oxygen green, crimson upper curtains, violet/pink lower fringe) at reduced offscreen resolution (`0.5×` on `FULL`, `0.33×` on `REDUCED`). A pure-Kotlin `AuroraDynamics` simulation drives underdamped spring parallax, gravity-aligned ray lean, and thresholded shake-triggered substorm flares from the existing `TiltGravityTracker` accelerometer feed without per-frame recompositions or haptic buzz.

## Technical Context

**Language/Version**: Kotlin 2.x (JVM 17)
**Primary Dependencies**: Jetpack Compose (BOM), Material 3 Expressive, AndroidX DataStore, Hilt (existing; zero new dependencies)
**Storage**: Jetpack DataStore Preferences (`SunsetAnimation.AURORA.id = "aurora"`)
**Testing**: JUnit 4 + Kotlin test (JVM `./gradlew test`), AndroidJUnit4 (`./gradlew connectedAndroidTest` for `RuntimeShader` compilation), `./gradlew lint`
**Target Platform**: Android 13+ (`minSdk = 33`, `targetSdk = 36`, `compileSdk = 37`)
**Project Type**: Single-module Android application (`app/`)
**Performance Goals**: 60/120 fps (`FULL`) and ~60 fps (`REDUCED`) with zero per-frame Compose recompositions, single shader pass, reduced-resolution offscreen layer, and frame-budget watchdog
**Constraints**: No new dependencies, negligible APK impact (<15 KB), `MINIMAL` static fallback for "Remove animations" / severe thermal / shader failure
**Scale/Scope**: 1 enum entry, 1 shared display-order list, 3 new aurora files (`AuroraDynamics.kt`, `AuroraShader.kt`, `AuroraOverlay.kt`), wiring in `ComposeOverlayManager` & `SunsetAnimationPreviewDialog`, unit + instrumented tests

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Declarative UI & State Hoisting**: Pass — `AuroraOverlay` is stateless, hoists sensor/countdown inputs via lambdas, uses `LaunchedEffect` for its single vsync loop, and includes a `@Preview`.
- **II. Unidirectional Data Flow & MVVM**: Pass — `SunsetAnimation.AURORA` flows through existing DataStore `TimerPreferences` and `TimerViewModel` `StateFlow`.
- **III. Dependency Injection via Hilt**: Pass — no new managed singletons; `ComposeOverlayManager` and `LockTimerService` wiring remain unchanged.
- **IV. Test-Driven Verification**: Pass — pure-Kotlin `AuroraDynamicsTest`, `TimerPreferencesTest`, `TimerPreferencesDataSourceTest`, `SettingsScreenTest`, and instrumented `AuroraShaderCompileTest`.
- **V. Clean Service & Process Boundaries**: Pass — reuses existing `LockTimerService` accelerometer listener and `ComposeOverlayManager` window lifecycle.
- **Technical Constraints & Quality Gates**: Pass — `minSdk = 33` (native AGSL `RuntimeShader`), zero new dependencies, `./gradlew lint` + `./gradlew test` gates.

## Project Structure

### Documentation (this feature)

```text
specs/006-aurora-sunset-animation/
├── spec.md              # Feature specification
├── research.md          # Phase 0 design decisions
├── data-model.md        # Entity & physics state model
├── quickstart.md        # Build, test & manual verification guide
├── checklists/
│   └── requirements.md  # Spec quality checklist
├── plan.md              # This file
└── tasks.md             # Phase 2 task breakdown
```

### Source Code (repository root)

```text
app/src/
├── main/
│   ├── java/com/bl4ckswordsman/nightjar/
│   │   ├── data/TimerPreferences.kt                          # [MODIFY] Add AURORA("aurora")
│   │   ├── service/ComposeOverlayManager.kt                  # [MODIFY] Wire AURORA branch
│   │   └── ui/
│   │       ├── components/
│   │       │   ├── SunsetAnimationExt.kt                     # [MODIFY] Label + SunsetAnimationDisplayOrder
│   │       │   ├── SunsetAnimationPreviewDialog.kt           # [MODIFY] Linear accel + AURORA branch
│   │       │   ├── AuroraOverlay.kt                          # [NEW] Composable overlay + MINIMAL fallback
│   │       │   └── aurora/
│   │       │       ├── AuroraDynamics.kt                     # [NEW] Pure-Kotlin spring/lean/substorm physics
│   │       │       └── AuroraShader.kt                       # [NEW] AGSL source + AuroraShaderHolder
│   │       └── screen/SettingsScreen.kt                      # [MODIFY] Use SunsetAnimationDisplayOrder
│   └── res/
│       ├── values/strings.xml                                # [MODIFY] "Aurora"
│       └── values-sv/strings.xml                             # [MODIFY] "Norrsken"
├── test/java/com/bl4ckswordsman/nightjar/
│   ├── data/TimerPreferencesTest.kt                          # [MODIFY] fromId("aurora")
│   ├── data/TimerPreferencesDataSourceTest.kt                # [MODIFY] Save/load AURORA
│   └── ui/components/aurora/AuroraDynamicsTest.kt            # [NEW] Physics unit tests
└── androidTest/java/com/bl4ckswordsman/nightjar/
    └── ui/components/aurora/AuroraShaderCompileTest.kt       # [NEW] AGSL compile test
```

**Structure Decision**: Mirrors the existing `ui/components/liquid/` + `FluidLiquidOverlay.kt` layout so shaders, pure-Kotlin simulation, and Compose rendering remain cleanly separated and independently testable.

## Complexity Tracking

No constitution violations.
