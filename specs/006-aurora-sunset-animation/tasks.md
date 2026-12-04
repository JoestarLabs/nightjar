# Tasks: Aurora Sunset Warning Animation

**Input**: Design documents from `/specs/006-aurora-sunset-animation/`
**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `quickstart.md`

**Tests**: Included per Nightjar Constitution Principle IV (Test-Driven Verification).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

---

## Phase 1: Foundational (Data Model & Strings)

**Purpose**: Core enum, display-order shared list, and localized strings required by all user stories.

- [x] T001 Add `AURORA("aurora")` entry to `SunsetAnimation` enum in `app/src/main/java/com/bl4ckswordsman/nightjar/data/TimerPreferences.kt`
- [x] T002 [P] Add `settings_sunset_animation_aurora` ("Aurora" / "Norrsken") in `app/src/main/res/values/strings.xml` and `app/src/main/res/values-sv/strings.xml`
- [x] T003 [P] Add `SunsetAnimation.AURORA -> R.string.settings_sunset_animation_aurora` and `SunsetAnimationDisplayOrder` in `app/src/main/java/com/bl4ckswordsman/nightjar/ui/components/SunsetAnimationExt.kt`
- [x] T004 [P] Add `fromId("aurora")` and DataStore save/load tests in `app/src/test/java/com/bl4ckswordsman/nightjar/data/TimerPreferencesTest.kt` and `app/src/test/java/com/bl4ckswordsman/nightjar/data/TimerPreferencesDataSourceTest.kt`

**Checkpoint**: `SunsetAnimation.AURORA` persists cleanly and has localized labels.

---

## Phase 2: User Story 1 & 2 — Aurora Shader, Physics & Overlay (Priority: P1) 🎯 MVP

**Goal**: Render the single-pass AGSL Aurora Borealis overlay with natural colors, countdown progression, spring parallax, gravity-aligned ray lean, shake-triggered substorm flares (no haptic), adaptive quality, and `MINIMAL` fallback.

**Independent Test**: `AuroraDynamicsTest` passes all physics invariants on JVM; `AuroraShaderCompileTest` compiles both `FULL` and `REDUCED` AGSL variants; `AuroraOverlay` renders in `@Preview` and `SunsetAnimationPreviewDialog`.

### Tests for User Stories 1 & 2

- [x] T005 [P] [US2] Create `AuroraDynamicsTest` covering spring settling/overshoot, `dt` clamping, `reset()`, `±π` wrap-safe ray lean clamping, substorm threshold/cooldown/decay/cap, and monotonic `auroraIntensity`/`auroraEdgeY` in `app/src/test/java/com/bl4ckswordsman/nightjar/ui/components/aurora/AuroraDynamicsTest.kt`
- [x] T006 [P] [US1] Create instrumented `AuroraShaderCompileTest` verifying `buildAuroraAgsl` compiles with `RuntimeShader` for both `FULL` and `REDUCED` tiers in `app/src/androidTest/java/com/bl4ckswordsman/nightjar/ui/components/aurora/AuroraShaderCompileTest.kt`

### Implementation for User Stories 1 & 2

- [x] T007 [P] [US2] Implement pure-Kotlin `AuroraDynamics`, `auroraIntensity`, and `auroraEdgeY` in `app/src/main/java/com/bl4ckswordsman/nightjar/ui/components/aurora/AuroraDynamics.kt`
- [x] T008 [P] [US1] Implement `buildAuroraAgsl(octaves, layers)`, `AuroraShaderHolder`, and `rememberAuroraShaderHolder(quality)` in `app/src/main/java/com/bl4ckswordsman/nightjar/ui/components/aurora/AuroraShader.kt`
- [x] T009 [US1] Implement `AuroraOverlay` with single `withFrameNanos` loop, 60 fps `REDUCED` cap, frame-budget watchdog, reduced-resolution offscreen layer (`0.5×`/`0.33×`), `MINIMAL`/fallback static gradient bands, `SunsetCountdownOverlayText`, and `@Preview` in `app/src/main/java/com/bl4ckswordsman/nightjar/ui/components/AuroraOverlay.kt` (depends on T007, T008)
- [x] T010 [US1] Wire `SunsetAnimation.AURORA -> AuroraOverlay(...)` in `app/src/main/java/com/bl4ckswordsman/nightjar/service/ComposeOverlayManager.kt`

**Checkpoint**: Aurora renders in live service overlay and passes physics + shader compile tests.

---

## Phase 3: User Story 3 — Settings & Interactive Preview Wiring (Priority: P2)

**Goal**: Expose Aurora in Settings and the interactive Preview dialog with full accelerometer linear acceleration forwarding for substorm testing.

**Independent Test**: Open Settings → Sunset warning animation → Aurora appears in dropdown and Preview chips; tilting and shaking in Preview drive parallax, lean, and substorm.

- [x] T011 [P] [US3] Replace inline animation list with `SunsetAnimationDisplayOrder` in `app/src/main/java/com/bl4ckswordsman/nightjar/ui/screen/SettingsScreen.kt`
- [x] T012 [US3] Track `linearAccelX`/`linearAccelY` from `TiltGravityTracker`, add `SunsetAnimation.AURORA` branch, and use `SunsetAnimationDisplayOrder + SunsetAnimation.OFF` in `app/src/main/java/com/bl4ckswordsman/nightjar/ui/components/SunsetAnimationPreviewDialog.kt`
- [x] T013 [P] [US3] Verify/update `SettingsScreenTest` if needed to assert Aurora option availability in `app/src/test/java/com/bl4ckswordsman/nightjar/ui/screen/SettingsScreenTest.kt`

**Checkpoint**: Aurora is selectable, previewable with full sensor interaction, and persisted across restarts.

---

## Phase 4: Polish & Verification

**Purpose**: Final quality gates, documentation check, and Spec Kit convergence.

- [x] T014 Check `README.md` for sunset animation list and update if applicable
- [ ] T015 Run `./gradlew lint` and `./gradlew test` and verify zero errors *(blocked in VM: `gradlePluginPortal` / `foojay-resolver-convention` cannot be fetched in sandbox)*
- [x] T016 Run `speckit-converge` check against `specs/006-aurora-sunset-animation/spec.md` and `plan.md`

---

## Dependencies & Execution Order

- **Phase 1 (Foundational)**: T001–T004 can run immediately; T002–T004 are parallel after/with T001.
- **Phase 2 (US1 & US2 MVP)**: T005, T006, T007, T008 are parallel; T009 depends on T007 & T008; T010 depends on T009.
- **Phase 3 (US3)**: T011 depends on T003; T012 depends on T003 & T009; T013 depends on T011.
- **Phase 4 (Polish)**: Depends on Phases 1–3.
