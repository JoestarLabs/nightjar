
# ![Nightjar Banner](.github/assets/banner.png)

Nightjar is a Material 3 Expressive lock timer application for Android designed for flexible, standalone screen-time limits—whether for personal focus, temporary device sharing, or quick boundaries for kids when setups like Family Link aren't practical.

## Features
- **Expressive Zen Timer Dial**: A clean, interactive circular dial with a Material 3 Expressive wavy progress ring to adjust and track active countdowns.
- **Duration Picker Sheet**: A playful, Material 3 bottom sheet for precise hour, minute, and second configurations.
- **Sunset Warning Suite**: Fullscreen warning overlays (Fluid Liquid, Aurora, Material Shapes, Snowflakes, and Classic Wave) with live preview and an optional gentle audio chime to alert users before the screen locks.
- **Commitment Mode & Emergency Unlock**: Prevent canceling active timers prematurely, with a 5-second hold and slide-to-unlock emergency override.
- **Live Update Notifications**: Ongoing countdown notification with Android 16+ Live Update status-bar chip and 1-minute urgency visual cue.
- **Collapsing Settings App Bar**: Collapses dynamically on scroll with per-app language selection (English, Svenska, Español, Português, Français, Deutsch, 简体中文, Русский — see [docs/localization.md](docs/localization.md) or vote in [Discussion #82](https://github.com/JoestarLabs/nightjar/discussions/82)).
- **Open Source License Tracking**: Built-in dependencies and license viewer powered by AboutLibraries.

## Download

<p>
  <a href="https://f-droid.org/packages/com.bl4ckswordsman.nightjar"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80" /></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/JoestarLabs/nightjar/releases"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80" /></a>
</p>

Or download directly from [GitHub Releases](https://github.com/JoestarLabs/nightjar/releases/latest) — all three sources serve the same [reproducible](https://f-droid.org/docs/Reproducible_Builds/), VirusTotal-scanned APK.

[![GitHub release](https://img.shields.io/github/v/release/JoestarLabs/nightjar)](https://github.com/JoestarLabs/nightjar/releases/latest)
[![F-Droid](https://img.shields.io/f-droid/v/com.bl4ckswordsman.nightjar)](https://f-droid.org/packages/com.bl4ckswordsman.nightjar)
[![CI](https://github.com/JoestarLabs/nightjar/actions/workflows/ci.yml/badge.svg)](https://github.com/JoestarLabs/nightjar/actions/workflows/ci.yml)

<details>
<summary>Verify APK signature &amp; provenance</summary>

- **Package ID:** `com.bl4ckswordsman.nightjar`
- **Signing Certificate (SHA-256):**
  ```text
  FB:F9:A1:61:44:0B:57:20:29:59:BB:46:50:9B:DA:9E:97:E9:6E:D5:6D:25:03:2D:01:6B:8E:A4:12:9F:80:A0
  ```
  Verifiable with [AppVerifier](https://github.com/soupslurpr/AppVerifier), Obtainium, or `apksigner verify --print-certs` (identical across F-Droid, Obtainium, and GitHub Releases).
- **Build Provenance:** Signed [GitHub Artifact Attestations](https://github.com/JoestarLabs/nightjar/attestations) are published for releases and can be verified with:
  ```bash
  gh attestation verify nightjar-*.apk --repo JoestarLabs/nightjar
  ```

</details>

## Building from Source
### Build Requirements
- Android SDK (API level 33+)
- JDK 17+
- Gradle 9+

### Build release APK
To compile an unsigned release version of the application:
```bash
./gradlew assembleRelease
```

### Run checks
To run unit tests and Android Lint locally:
```bash
./gradlew lint test
```
