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
   - `EmergencyUnlockSlider.kt`: RTL-aware horizontal drag delta, start-aligned progress fill, mirrored thumb `IntOffset`, and `Icons.AutoMirrored.Rounded.ArrowForward` inline instead of hardcoded `→`.
   - `TimerText.kt`: explicit `Locale.ROOT` formatting for tabular numerals.

4. **String Catalogs & Crowdsourcing Readiness**
   - Annotate `app/src/main/res/values/strings.xml` (`translatable="false"`, `<plurals>`, translator comments, no hardcoded `→`).
   - Sync `values-sv/strings.xml` and add `values-es`, `values-pt`, `values-fr`, `values-de`, `values-b+zh+Hans`, and `values-ru` (with `one`/`few`/`many`/`other` plural forms).
   - Document contributor & Hosted Weblate setup in `docs/localization.md` and update `README.md`.

5. **Verification**
   - `AppLocaleHelperTest` (autonyms, fallbacks, multi-tag lists, `createLocalizedContext`).
   - `LocalizationIntegrityTest` (key parity, no orphans, no `translatable="false"` leaks, placeholder parity, `<plurals>` validation).
   - Updated `PresetDurationFormatTest`, `SettingsScreenTest` (plurals + poll intent), and RTL drag test in `HomeScreenEmergencyUnlockTest`.
   - CI checks (`lintDebug testDebugUnitTest compileDebugAndroidTestKotlin`), generated `_generated_res_locale_config.xml` inspection, `check-fdroid-hygiene.py`, and `assembleRelease`.
