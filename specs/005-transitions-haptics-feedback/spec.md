# Feature Specification: Better Transitions, Animations, Feedback & Context Clues

**Feature Branch**: `005-transitions-haptics-feedback`

**Created**: 2026-12-03

**Status**: Approved

**Input**: GitHub Issue #61 ("Better transitions, animations, feedback and context clues"):
- When pressing start timer, the slider/dial position should smoothly transition to full, and then smoothly become squiggly/wavy as the timer starts ticking.
- Native haptic feedback on appropriate events and actions.
- Consider slight variation of animations/transitions and/or feedback depending on the context.

## User Scenarios & Testing

### User Story 1 - Dial Start Fill & Wave-In Transition (Priority: P1)

When the user taps **Start timer**, the circular dial arc smoothly fills from the selected duration angle to the live remaining angle (~360°), morphing stroke width, handle size, and color into a flat ring, and then smoothly ramps its wave amplitude from flat (`0f`) to wavy (`1f`) as the countdown ticks.

**Why this priority**: Directly addresses the primary visual discontinuity reported in Issue #61 where the dial snapped in a single frame from idle arc to full wavy ring.

**Independent Test**: Start a timer from any idle duration and verify that the dial transitions through `Filling` → `Waving` while the center countdown ticks continuously without jumping.

**Acceptance Scenarios**:

1. **Given** the dial is idle at a selected duration (e.g., 5 minutes), **When** the user taps Start timer, **Then** the arc smoothly animates from the selected angle toward the live remaining angle while the handle shrinks away and the gradient blends into the active ring color.
2. **Given** the fill reaches the live remaining angle, **When** the ring hands off to the active indicator, **Then** the ring begins flat (`amplitude = 0f`) and smoothly ramps its wave amplitude to `1f`.
3. **Given** the timer is in `Filling` or `Waving`, **When** wall-clock time elapses, **Then** the center countdown and final ring position remain accurate without losing time during the transition.

---

### User Story 2 - Native Haptic Feedback Across Interactions (Priority: P1)

Every meaningful user interaction and key timer event emits a distinct, context-appropriate native haptic effect that respects the system **Touch feedback** setting and requires no extra permissions.

**Why this priority**: Provides tactile confirmation and physical detents across the app without custom vibration patterns or extra preferences.

**Independent Test**: Trigger each interactive surface (dial drag, preset selection, start/stop, locked button tap/hold, emergency unlock slider, duration picker, settings toggles/dropdowns, sunset overlay) with a recording haptic delegate and verify the expected `HapticFeedbackType` is emitted.

**Acceptance Scenarios**:

1. **Given** the user drags the idle dial, **When** crossing a whole minute or quarter mark (0/30/60/90 min), **Then** a subtle detent (`SegmentFrequentTick`) or firmer quarter detent (`SegmentTick`) fires, followed by `GestureEnd` on release.
2. **Given** the user interacts with presets, duration picker steppers/shortcuts/cap, settings toggles/dropdowns, or the emergency unlock slider, **When** a state change or threshold occurs, **Then** the corresponding semantic haptic event fires.
3. **Given** the sunset warning window begins, **When** the sunset overlay window attaches, **Then** a single subtle confirmation haptic fires on the overlay view.
4. **Given** the system Touch feedback setting is disabled, **When** any action occurs, **Then** no haptic feedback is produced.

---

### User Story 3 - Context-Aware Transitions & Feedback (Priority: P2)

Animations and haptics adapt slightly to the active mode, exit path, and device motion/effects budget:
- **Commitment mode start**: slower, critically damped fill (no bounce) with a heavier `LongPress` start haptic and `GestureThresholdActivate` wave-engage haptic.
- **Exit paths**: normal **Stop** flattens the wave then gently retracts from the current remaining angle to the selected duration; **Emergency unlock** flattens and retracts simultaneously and crisply; **Finish** drains to zero, flattens, and regrows from zero when returning to Idle.
- **Reduced motion / effects quality**: `MINIMAL` (or system animations disabled) snaps transitions immediately while preserving haptics; `REDUCED` uses faster, non-overshooting springs.

**Why this priority**: Prevents visual jumps on stop (fixing the existing stale-360° retraction bug) and makes commitment mode, emergency unlock, and accessibility/power-saving states feel intentional.

**Independent Test**: Unit test the pure motion policy resolver across normal/commitment starts, Stop/EmergencyUnlock/Finish exits, and `FULL`/`REDUCED`/`MINIMAL` tiers.

**Acceptance Scenarios**:

1. **Given** commitment mode is enabled, **When** the user starts the timer, **Then** the fill uses a slower, non-overshooting spring and heavier haptics than normal mode.
2. **Given** a running timer at e.g. 40% remaining, **When** the user taps Stop, **Then** the wave flattens first and then retracts from 40% (never jumping to 100% first) back to the selected duration.
3. **Given** the user completes the emergency unlock slider, **When** the timer stops, **Then** the ring flattens and retracts simultaneously using a fast spring.
4. **Given** `EffectsQuality.MINIMAL` or system animations disabled, **When** starting or stopping, **Then** the dial snaps cleanly without multi-step animations while haptics still fire.

---

### Edge Cases

- Rapid start → stop before `Filling` finishes cancels the fill coroutine cleanly and retracts from the current angle.
- Very short timers (e.g., 5 seconds) interpolate toward the live remaining angle so the hand-off to `Waving` matches real elapsed time.
- Re-tapping an already-selected preset chip emits no haptic.
- Crossing the 12 o'clock boundary during dial drag detects minute/quarter detents in both directions without false bursts.
- Configuration changes on the sunset overlay (`updateViewLayout`) do not re-trigger the overlay-appear haptic.

## Requirements

### Functional Requirements

- **FR-001**: `ZenTimerDial` MUST transition smoothly from `Idle` → `Filling` → `Waving` on timer start, interpolating toward the live remaining angle before ramping `WavyProgressRing` amplitude from `0f` to `1f`.
- **FR-002**: `ZenTimerDial` MUST support distinct exit animations for `Stop` (sequential flatten then retract from live angle), `EmergencyUnlock` (simultaneous fast flatten + retract), and `Finish` (drain to zero, stay empty while finishing, regrow on `Idle`).
- **FR-003**: `ZenTimerDial` MUST adapt start/exit motion to `commitmentMode` and `EffectsQuality` (`FULL`, `REDUCED`, `MINIMAL`).
- **FR-004**: Application MUST provide a semantic native haptic layer (`NightjarHaptics`) built on `LocalHapticFeedback` / `HapticFeedbackType` without requiring `VIBRATE` permission or adding a new preference.
- **FR-005**: Dial drag, preset chips, lock/stop/locked button, emergency unlock slider, duration picker sheet, settings toggles, and settings dropdowns MUST emit semantic haptic events on meaningful state changes.
- **FR-006**: `ComposeOverlayManager` MUST emit a single `HapticFeedbackConstants.CONFIRM` haptic when the sunset overlay window first attaches for a countdown.

### Non-Functional Requirements

- **NFR-001**: Zero new permissions, zero new third-party dependencies, and zero new background work while idle.
- **NFR-002**: All transitions run on Compose `Animatable` / `MaterialTheme.motionScheme` springs at 60/120 FPS without per-frame allocations in `WavyProgressRing`.
- **NFR-003**: All pure logic (detents, slider milestones, haptic mapping, motion policy) MUST be covered by JVM unit tests, and UI wiring by Compose/Robolectric tests.

## Success Criteria

### Measurable Outcomes

- **SC-001**: `./gradlew lint` passes with zero errors.
- **SC-002**: `./gradlew test` passes all existing and new unit/Robolectric tests.
- **SC-003**: No visual discontinuity (0-frame snap or stale-angle jump) on dial start or stop.

## Assumptions

- "Slider" in Issue #61 refers to `ZenTimerDial`'s arc/thumb position.
- System **Touch feedback** is the sole user toggle for haptics.
- Sunset overlay haptics via `View.performHapticFeedback` work on target devices; if an OEM suppresses unfocused overlay haptics, a `Vibrator` fallback would require a separate decision.
