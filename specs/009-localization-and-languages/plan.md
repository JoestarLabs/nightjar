# Technical Plan: Localization Hardening & Multi-Language Support (Feature 009)

## Architecture

1. **Build & Automatic LocaleConfig (`app/build.gradle.kts`, `app/src/main/res/resources.properties`)**
   - Enable `androidResources.generateLocaleConfig = true` and compute `localeFilters` dynamically from `src/main/res/values-*/strings.xml` using Gradle's configuration-cache-safe `layout.projectDirectory.dir("src/main/res").asFileTree`, sorted deterministically.
   - Delete manual `res/xml/locale_config.xml` and remove `android:localeConfig` from `AndroidManifest.xml`.
   - Tune `lint` checks for translation safety (`ExtraTranslation`, `StringFormatInvalid`, `StringFormatMatches`, `ImpliedQuantity` as errors; `MissingTranslation` as warning).

2. **Centralized Locale Helper (`util/AppLocaleHelper.kt`)**
   - `getApplicationLocaleTags(context)`: reads `LocaleManager.applicationLocales.toLanguageTags()`.
   - `formatLanguageDisplayName(localeTags, systemDefaultLabel)`: resolves native autonym via `Locale.forLanguageTag(...)` + `getDisplayName(locale)` with locale-aware first-character title-casing and graceful fallback.
   - `createLocalizedContext(context)`: applies the full `LocaleList` via `Configuration.setLocales(...)` for multi-locale fallback chains.
   - Adopted by `SettingsScreen`, `TimerNotificationFactory`, and `NightjarApp` (including `onConfigurationChanged` channel refresh).

3. **UI, Plurals & RTL Hardening**
   - `SettingsScreen.kt`: dynamic autonym label, subtle GitHub poll `SettingsActionRow` linking to Discussion #82, and `pluralStringResource(R.plurals.settings_sunset_duration_seconds, ...)`.
   - `PresetChips.kt`: collapse `HourOne`/`HourMany` into `PresetDurationFormat.Hours(hours: Long)` backed by `pluralStringResource(R.plurals.preset_format_hours, ...)`.
   - `EmergencyUnlockSlider.kt`: RTL-aware horizontal drag delta, start-aligned progress fill, direction-aware `Modifier.offset`, and `Icons.AutoMirrored.Rounded.ArrowForward` inline instead of hardcoded `→`.
   - `TimerText.kt`: explicit `Locale.ROOT` formatting for tabular numerals.

4. **String Catalogs & Crowdsourcing Readiness**
   - Annotate `app/src/main/res/values/strings.xml` (`translatable="false"`, `<plurals>`, translator comments, no hardcoded `→`).
   - Sync `values-sv/strings.xml` and add `values-es`, `values-pt`, `values-fr`, `values-de`, `values-b+zh+Hans`, and `values-ru` (with `one`/`few`/`many`/`other` plural forms).
   - Document contributor & Hosted Weblate setup in `docs/localization.md` and update `README.md`.

5. **Verification**
   - `AppLocaleHelperTest` (autonyms, fallbacks, multi-tag lists, `createLocalizedContext`).
   - `LocalizationIntegrityTest` (key parity, no orphans, no `translatable="false"` leaks, placeholder parity, `<plurals>` validation).
   - Updated `PresetDurationFormatTest`, `SettingsScreenTest` (plurals + poll intent), and RTL drag + thumb movement test in `HomeScreenEmergencyUnlockTest` (Robolectric Compose UI tests).
   - Instrumented Compose UI tests in `app/src/androidTest/java/com/bl4ckswordsman/nightjar/LocalizationInstrumentedTest.kt` covering RTL `EmergencyUnlockSlider` / `HomeScreen` unlock and `SettingsScreen` language / language-request poll workflows. CI verifies compilation (`compileDebugAndroidTestKotlin`); device/emulator execution requires `./gradlew connectedAndroidTest`.
   - CI checks (`lintDebug testDebugUnitTest compileDebugAndroidTestKotlin`), generated `_generated_res_locale_config.xml` inspection, `check-fdroid-hygiene.py`, and `assembleRelease`.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / Gate | Pre-Research | Post-Design | Notes |
| --- | --- | --- | --- |
| I. Declarative UI & State Hoisting | PASS | PASS | All UI changes remain stateless Jetpack Compose / Material 3 components (`SettingsScreen`, `PresetChips`, `EmergencyUnlockSlider`, `TimerText`). No side effects added in composition. |
| II. Unidirectional Data Flow & MVVM | PASS | PASS | No ViewModel or Repository changes required; `AppLocaleHelper` is a pure utility reading platform `LocaleManager` only at UI/service boundaries. |
| III. Dependency Injection via Hilt | PASS | PASS | No new managed dependencies or global mutable singletons; `AppLocaleHelper` is stateless. |
| IV. Test-Driven Verification | PASS | PENDING | Unit and Robolectric Compose tests pass (`./gradlew testDebugUnitTest`: `AppLocaleHelperTest`, `LocalizationIntegrityTest`, `PresetDurationFormatTest`, `SettingsScreenTest`, `HomeScreenEmergencyUnlockTest`). Instrumented Compose UI tests (`LocalizationInstrumentedTest`) covering RTL unlock and Settings language/language-request workflows are added and compiled (`./gradlew compileDebugAndroidTestKotlin`). `./gradlew connectedAndroidTest` execution on an Android 13+ (API 33+) device/emulator is pending prior to merge. |
| V. Clean Service & Process Boundaries | PASS | PASS | `NightjarApp` refreshes notification channel metadata on `onConfigurationChanged` and `TimerNotificationFactory` preserves full `LocaleList` fallback chains without new permissions or services. |
| Technical Constraints (SDKs, R8, Catalog) | PASS | PASS | Targets unchanged (`minSdk = 33`, `targetSdk = 36`, `compileSdk = 37`, JDK 17). No new library dependencies. Dynamic `localeFilters` + `generateLocaleConfig = true` stay compatible with R8/resource shrinking and F-Droid reproducible builds. |
| Quality Gates (Lint, CI, Conventional Commits) | PASS | PASS | Passes `lintDebug`, `testDebugUnitTest`, `compileDebugAndroidTestKotlin`, `check-fdroid-hygiene.py`, and `assembleRelease`. Commits follow Conventional Commits. |

**Violations**: None. Principle IV's instrumented test execution (`./gradlew connectedAndroidTest` for `LocalizationInstrumentedTest`) is pending a physical Android 13+ device or emulator run before merge because CI and headless environments lack KVM/device access.
