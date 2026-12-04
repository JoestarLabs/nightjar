# Feature Specification: Aurora Sunset Warning Animation

**Feature Branch**: `006-aurora-sunset-animation`

**Created**: 2026-12-04

**Status**: Draft

**Input**: User description: "Add another Sunset warning animation option: a bespoke, advanced and pleasant aurora borealis (northern lights) animation that is highly efficient and optimized, with smooth modern animations and accelerometer-driven motion that feels natural and satisfactory. Natural colors, no shake haptic, named 'Aurora'."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Aurora Sunset Warning Overlay (Priority: P1)

During the sunset warning countdown before the device locks, users who select **Aurora** see a calm, atmospheric northern lights sky build over their screen inspired by a real aurora borealis:
1. It begins as a faint, milky-gray curved arc near the upper horizon while the screen underneath remains clear.
2. As the countdown progresses, night falls (a dark navy gradient and twinkling stars fade in) and the quiet arc ignites into vivid oxygen green with a crisp violet/pink lower border, breaking into vertical rays.
3. Active multi-layered curtains ripple and pulse overhead with subtle upward perspective.
4. In the final climax, a swirling overhead corona blooms above the countdown and stays vivid right until lock.

**Why this priority**: The visual countdown overlay is the core user-facing feature and must deliver a pleasant, unmistakable warning progression on its own.

**Independent Test**: Select **Aurora** in Settings or the Preview dialog and observe a 10-second countdown loop; verify the milky horizon arc, green/pink ignition, rippling curtains, swirling corona climax, and legible countdown text throughout.

**Acceptance Scenarios**:

1. **Given** Aurora is selected as the sunset warning animation, **When** the sunset warning window begins (`progress ≈ 0`), **Then** the overlay starts nearly transparent with a faint milky-gray curved arc near the top so underlying content remains visible.
2. **Given** the sunset warning countdown is progressing (`0.2 → 0.8`), **When** time advances, **Then** a dark night sky gradient and twinkling stars fade in while the arc ignites into vivid green/pink/crimson curtains with rippling vertical rays.
3. **Given** the countdown approaches lock (`0.8 → 1.0`), **When** the final seconds elapse, **Then** a swirling overhead corona blooms and stays luminous right through lock.

---

### User Story 2 - Natural Accelerometer Responsiveness (Priority: P1)

While viewing the Aurora warning (in either the live overlay or the interactive preview), moving or tilting the device gives the aurora a tactile sense of physical depth and atmosphere:
- Tilting the device shifts stars and curtain layers at different depths with subtle spring overshoot.
- Vertical light rays lean gently toward physical "down" like hanging fabric.
- Giving the device a deliberate shake triggers a brief "substorm" brightness flare that sweeps sideways across the curtains and fades smoothly, without vibrating the device.

**Why this priority**: Physical sensor responsiveness is an explicit requirement and distinguishes Aurora from static or non-reactive overlays.

**Independent Test**: Open the Preview dialog with Aurora selected on a device with an accelerometer; tilt the device along both axes to observe layered parallax and leaning rays, then shake firmly to trigger a substorm flare without haptic buzz.

**Acceptance Scenarios**:

1. **Given** the Aurora overlay or preview is active and the device is tilted, **When** tilt changes, **Then** background stars, far curtains, and near curtains shift at distinct depth ratios with smooth spring settling.
2. **Given** the device is rotated or tilted sideways, **When** the gravity vector changes, **Then** aurora rays lean smoothly toward physical downward gravity within a bounded angle.
3. **Given** the Aurora overlay or preview is active, **When** the user shakes the device above the impulse threshold, **Then** a substorm flare travels across the curtains and decays smoothly over ~1.5 seconds without triggering vibration, while normal hand jitter is ignored.

---

### User Story 3 - Settings Selection, Persistence & Interactive Preview (Priority: P2)

Users can discover, preview, and persist **Aurora** alongside the existing sunset warning animations in Settings and the full-screen preview dialog.

**Why this priority**: Users need a discoverable way to choose, compare, and save the new animation style.

**Independent Test**: Open Settings → Sunset warning animation, verify **Aurora** appears in the dropdown and in the Preview dialog's style chips, apply it, kill and relaunch the app, and confirm **Aurora** remains selected.

**Acceptance Scenarios**:

1. **Given** sunset mode is enabled in Settings, **When** the user opens the animation selector or preview dialog, **Then** **Aurora** (localized as *Aurora* in English and *Norrsken* in Swedish) is selectable.
2. **Given** the user selects and applies **Aurora**, **When** preferences are persisted and reloaded, **Then** the saved animation resolves to Aurora across app restarts.

---

### User Story 4 - Adaptive Performance & Accessibility Fallback (Priority: P2)

Aurora adapts gracefully to device capability, battery saver, thermal throttling, and accessibility settings so it never degrades responsiveness or drains battery unnecessarily.

**Why this priority**: Nightjar's core promise is a lightweight, reliable utility; heavy visuals must degrade cleanly when system resources or user preferences require it.

**Independent Test**: Enable Battery Saver or "Remove animations" in system accessibility settings and open the Aurora preview; verify reduced quality under Battery Saver and static non-time-animated bands when animations are disabled.

**Acceptance Scenarios**:

1. **Given** system "Remove animations" is enabled or thermal status is severe, **When** Aurora renders, **Then** it displays static progress-driven gradient bands with no time-based motion.
2. **Given** Battery Saver is active, low-RAM is detected, or sustained frame-budget overruns occur, **When** Aurora renders, **Then** quality steps down automatically to maintain smooth frame pacing.

---

### Edge Cases

- What happens if a device's graphics driver fails to compile the custom visual effect? The overlay falls back seamlessly to the lightweight static gradient bands without crashing or blocking the countdown text.
- What happens if a device lacks an accelerometer? The aurora continues to animate smoothly using default upright/neutral sensor values (`tilt = 0`, upright gravity, no substorm).
- What happens when the preview's 10-second loop resets from 100% back to 0%? Sensor dynamics and time progression reset cleanly without visual pops.
- What happens when the countdown text is displayed over bright aurora curtains? High-contrast white text with a dark navy outline keeps the remaining seconds clearly legible.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST support `AURORA` as a sunset warning animation option persisted with stable identifier `"aurora"`.
- **FR-002**: System MUST render natural aurora borealis colors (oxygen green primary, crimson upper curtains, violet/pink lower fringe) over a darkening night sky with twinkling stars that intensify with countdown progress.
- **FR-003**: System MUST use accelerometer input to drive depth-layered spring parallax, bounded gravity-aligned ray lean, and thresholded shake-triggered substorm flares.
- **FR-004**: Shake-triggered substorm flares MUST NOT trigger haptic vibration.
- **FR-005**: System MUST expose **Aurora** (English: `"Aurora"`, Swedish: `"Norrsken"`) in both the Settings animation selector and the interactive Preview dialog.
- **FR-006**: System MUST adapt rendering complexity to the active quality tier (full, reduced, minimal) and fall back to static progress-only gradient bands when animations are disabled, thermal throttling is severe, or shader compilation fails.
- **FR-007**: System MUST keep countdown numbers and warning label clearly legible above the aurora animation.

### Key Entities

- **Sunset Animation Preference**: Persisted user selection of the sunset warning visual style, extended with an `Aurora` option (`"aurora"`).
- **Aurora Motion State**: Dynamic simulation state holding smoothed parallax offsets, bounded ray lean angle, substorm flare energy, and modulated animation clock.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On Android 13+ devices under normal thermal/power conditions (`FULL` quality), average frame time stays within the display refresh budget (`<= 16.6 ms` at 60 Hz, `<= 8.3 ms` at 120 Hz) with zero per-frame layout/view-tree rebuilds; under `REDUCED` quality, redraws cap at ~60 fps (`>= 16 ms` interval) to preserve frame pacing.
- **SC-002**: Device tilt and shake produce bounded visual response within `< 50 ms` (3 sensor/display frames at game rate) in both the live overlay and preview dialog, with `< 0.5°` ray-lean jitter at rest and substorm flares settling below 2% peak energy within `2.0 s`.
- **SC-003**: Automated tests verify 100% of aurora motion invariants (spring settling, angle wrap-around safety, substorm threshold/cooldown/decay, monotonic progress curves) and preference persistence round-trips.
- **SC-004**: Project passes static linting and automated test suites with zero errors and no new third-party dependencies.

## Assumptions

- Minimum supported platform remains Android 13 (API 33), which provides native hardware-accelerated custom shader rendering.
- Existing background timer accelerometer tracking (`GAME` sampling rate) and gravity/linear-acceleration filtering are sufficient without adding new sensor listeners or permissions.
- Existing adaptive visual-effects quality signals (Battery Saver, thermal status, system animation scale, low-RAM status, and frame-budget watchdog) govern quality tiering consistently with other overlays.
