# Tasks: Better Transitions, Animations, Feedback & Context Clues

**Input**: Design documents from `specs/005-transitions-haptics-feedback/`

## Phase 1: Spec Kit Artifacts
- [x] T001 Create `spec.md`, `plan.md`, `research.md`, `tasks.md`, and `checklists/requirements.md` in `specs/005-transitions-haptics-feedback/`.

## Phase 2: Haptics Foundation & Interaction Wiring
- [ ] T002 [P] Create `NightjarHaptics.kt` (`HapticEvent`, `toFeedbackType()`, `rememberNightjarHaptics()`) in `ui/feedback/`.
- [ ] T003 [P] Create `DialDetents.kt` (`detentCrossed()`, `sliderHapticFor()`) in `ui/feedback/`.
- [ ] T004 [P] Add unit tests `NightjarHapticsTest.kt` and `DialDetentsTest.kt` in `app/src/test/.../ui/feedback/`.
- [ ] T005 Wire `NightjarHaptics` into `PresetChips.kt`, `EmergencyUnlockSlider.kt`, `DurationPickerSheet.kt`, `SettingsComponents.kt`, and `SettingsScreen.kt`.
- [ ] T006 Add `HapticsWiringTest.kt` (Robolectric + `createComposeRule`) verifying component haptic emissions.

## Phase 3: Dial Start Fill, Wave-In & Context-Aware Exits
- [ ] T007 [P] Create `DialMotion.kt` (`DialExit`, `MotionTempo`, `DialMotionPlan`, `resolveStartMotion()`, `resolveExitMotion()`, `fillSweep()`) in `ui/components/`.
- [ ] T008 [P] Add `DialMotionTest.kt` and extend `WavyProgressRingTest.kt`.
- [ ] T009 Update `WavyProgressRing.kt` to accept `amplitude: () -> Float`.
- [ ] T010 Implement `DialPhase` state machine (`Idle`, `Filling`, `Waving`, `Calming`, `Drained`, `Regrowing`), drag detents, and wave-engaged haptics in `ZenTimerDial.kt`.
- [ ] T011 Wire `exitHint`, `isFinishing`, `commitmentMode`, `effectsQuality`, and button haptics in `HomeScreen.kt`.

## Phase 4: Sunset Overlay Haptic Cue & Final Verification
- [ ] T012 Emit `HapticFeedbackConstants.CONFIRM` on first attachment in `ComposeOverlayManager.kt`.
- [ ] T013 Run `./gradlew lint` and `./gradlew test` to verify all checks pass.
