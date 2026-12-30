# Tasks: Sunset Overlay Reliability & One UI 9.0 Diagnostics

**Feature**: `008-sunset-overlay-reliability` | **Plan**: [plan.md](./plan.md)

- [x] T001 Sync `master` (including PR #75 and PR #79) and create Spec Kit feature branch `008-sunset-overlay-reliability`
- [x] T002 Author `spec.md`, `research.md`, `plan.md`, and `tasks.md` under `specs/008-sunset-overlay-reliability/`
- [x] T003 Upgrade `ServiceLifecycleOwner` and `ComposeOverlayManager` in `app/src/main/java/com/bl4ckswordsman/nightjar/service/ComposeOverlayManager.kt`
- [x] T004 Update `PinnedLockShieldManager` in `app/src/main/java/com/bl4ckswordsman/nightjar/service/PinnedLockShieldManager.kt` to match updated `ServiceLifecycleOwner` and display-context helpers
- [x] T005 Add `SunsetCountdownSnapshot`, `computeCountdownSnapshot`, `shouldUseFallbackFrame`, and `runOverlayFrameLoop` to `SunsetOverlayCommon.kt`, and update `rememberSunsetCountdownState`
- [x] T006 Update `FluidLiquidOverlay.kt` and `AuroraOverlay.kt` to use `runOverlayFrameLoop` and guard quality downgrade watchdog with `!isFallback`
- [x] T007 Create `app/src/test/java/com/bl4ckswordsman/nightjar/service/ComposeOverlayManagerTest.kt`
- [x] T008 Extend `app/src/test/java/com/bl4ckswordsman/nightjar/ui/components/SunsetOverlayCommonTest.kt`
- [x] T009 Run `./gradlew lint` and `./gradlew test` and verify both pass
- [ ] T010 Manually verify on a One UI 9.0 / Android 17 device using the 4-case test matrix and record diagnostic evidence from logcat tag `NightjarOverlay` (and `dumpsys` output if still frozen)
