# Quickstart & Validation Guide: Aurora Sunset Warning Animation

## Prerequisites
- Android SDK with `compileSdk = 37`, `minSdk = 33`, JDK 17.
- Physical Android device (API 33+) with accelerometer for sensor & shader visual verification.

## Automated Verification

```bash
# Static analysis & Android lint
./gradlew lint

# JVM unit tests (includes AuroraDynamicsTest, TimerPreferencesTest, TimerPreferencesDataSourceTest, SettingsScreenTest)
./gradlew test

# Instrumented tests on connected device/emulator (includes AuroraShaderCompileTest)
./gradlew connectedAndroidTest
```

## Manual Validation Scenarios

1. **Settings & Persistence**
   - Open Nightjar → Settings → enable Sunset warning → select **Aurora** from the animation dropdown.
   - Force-close and relaunch the app; confirm **Aurora** remains selected.

2. **Interactive Preview & Countdown Progression**
   - Tap the Preview icon next to the animation selector and choose **Aurora** (if not already active).
   - Observe the 10-second loop: screen starts clear with a faint top glow, night sky and twinkling stars fade in (`0 → 0.7`), curtains descend and intensify, and crimson/violet hues swell toward `0`.

3. **Accelerometer Response**
   - Tilt the device left/right and forward/back: stars and curtain layers shift with distinct parallax depths and subtle spring overshoot; vertical rays lean toward physical down.
   - Shake the device firmly: a substorm flare sweeps across the curtains and fades over ~1.5s without triggering haptic vibration.

4. **Quality Tiers & Accessibility**
   - Enable Battery Saver and reopen Preview: confirm smooth reduced-tier rendering.
   - Enable Developer options / Accessibility → *Remove animations* (`animator_duration_scale = 0`): confirm static progress-only gradient bands with no time-based motion.
   - Start a real timer with a short sunset warning window (e.g. 15–30s) and verify the overlay renders cleanly over other apps with legible countdown text.
