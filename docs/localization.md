# Localization Guide

Nightjar uses a zero-hardcoding Android localization setup built on Android 13+ per-app language preferences and AGP automatic `LocaleConfig` generation.

## Supported Languages

Currently bundled (8 locales):
- **English** (`values/`, default)
- **Swedish** (`values-sv/`)
- **Spanish** (`values-es/`)
- **Portuguese** (`values-pt/`)
- **French** (`values-fr/`)
- **German** (`values-de/`)
- **Simplified Chinese** (`values-b+zh+Hans/`)
- **Russian** (`values-ru/`)

Users can vote for or request additional languages in [GitHub Discussion #82](https://github.com/JoestarLabs/nightjar/discussions/82).

## Architecture Overview

- **Automatic `LocaleConfig` & `localeFilters` (`app/build.gradle.kts`)**:
  - `androidResources.generateLocaleConfig = true` backed by `app/src/main/res/resources.properties` (`unqualifiedResLocale=en`).
  - `localeFilters` is derived dynamically and deterministically from `app/src/main/res/values-*/strings.xml` so third-party library locales never leak into Android's per-app language picker and release builds remain reproducible for F-Droid.
  - Adding a new language requires **only** creating `app/src/main/res/values-<qualifier>/strings.xml` — no manifest, Gradle, or Kotlin changes.
- **Shared Locale Resolution (`AppLocaleHelper.kt`)**:
  - `SettingsScreen` formats the selected language using its native, locale-capitalized autonym (`Locale.forLanguageTag` + `getDisplayName(locale)`).
  - `NightjarApp` and `TimerNotificationFactory` share `AppLocaleHelper.createLocalizedContext(context)` to preserve full `LocaleList` fallback chains and keep notification channels updated when the app or system language changes.
- **Plurals & RTL Safety**:
  - Duration labels use Android `<plurals>` (`preset_format_hours`, `settings_sunset_duration_seconds`) with `%1$d` in every quantity form so languages with >2 plural categories (Russian, Arabic, Polish, etc.) work correctly.
  - `EmergencyUnlockSlider` handles RTL drag direction via `LocalLayoutDirection` and relies on Compose's direction-aware `Modifier.offset`, `Alignment.CenterStart`, and `Icons.AutoMirrored.Rounded.ArrowForward`.
  - `TimerText` formats tabular countdown digits explicitly with `Locale.ROOT`.
- **Non-translatable Keys & Translator Notes**:
  - Brand/proper-name strings use `translatable="false"` in `values/strings.xml`.
  - Ambiguous UI strings and placeholders include concise XML comments directly above them (automatically surfaced by tools like Weblate).
- **Automated Guards**:
  - Android Lint enforces `ExtraTranslation`, `StringFormatInvalid`, `StringFormatMatches`, and `ImpliedQuantity` as errors, and keeps `MissingTranslation` as a warning so completeness policy lives in one place.
  - Bundled catalogs must be **100% complete** — `LocalizationIntegrityTest` enforces full key parity, zero orphan keys, zero duplicated `translatable="false"` entries, exact placeholder parity, and valid `<plurals>` structure across every bundled locale in CI (`testDebugUnitTest`). (If partial crowdsourced drafts are ever allowed later, add an explicit exception list in `LocalizationIntegrityTest`.)

## Contributing a Translation via Pull Request

1. Copy `app/src/main/res/values/strings.xml` to `app/src/main/res/values-<qualifier>/strings.xml`.
   - Use standard Android qualifiers (e.g., `values-it`, `values-ja`, `values-pl`, or BCP-47 script tags like `values-b+zh+Hant`).
2. Translate every entry **except** strings marked `translatable="false"` (delete those entries from your translation file).
3. Escape apostrophes as `\'` and keep XML entities (`&amp;`), `\n` escapes, and placeholders (`%1$s`, `%1$d`, `%2$d`) intact.
4. Provide all CLDR plural quantities needed for your language (always including `other`).
5. Run verification locally:
   ```bash
   ./gradlew lintDebug testDebugUnitTest
   ```
   (Specifically, `LocalizationIntegrityTest` will catch any missing key or placeholder mismatch.)

## Future Crowdsourcing Setup (Hosted Weblate)

Nightjar's resource layout is ready for **Hosted Weblate** (free Libre tier for open-source/F-Droid projects) with zero code changes:

1. Apply for the free **Libre** plan on [weblate.org](https://weblate.org/hosting/) pointing to `https://github.com/JoestarLabs/nightjar`.
2. Create an **Android App Strings** component:
   - **File format**: `Android String Resource`
   - **Repository branch**: `master`
   - **File mask**: `app/src/main/res/values-*/strings.xml`
   - **Monolingual base language file**: `app/src/main/res/values/strings.xml`
   - **Language code style**: Android resource qualifiers (with BCP-47 for script tags such as `b+zh+Hans`)
3. Enable Weblate's **GitHub pull request** integration (rebase/squash workflow) so translations arrive as regular PRs checked by CI (`lintDebug`, `testDebugUnitTest`, and `LocalizationIntegrityTest`).
4. *(Optional)* Add one Weblate component per store-listing file (Weblate allows only a single `*` language wildcard per file mask), using **File format**: `Plain text` and **Monolingual base**: `en-US`:
   - **Title**: `fastlane/metadata/android/*/title.txt` (base: `fastlane/metadata/android/en-US/title.txt`, max length 50)
   - **Short description**: `fastlane/metadata/android/*/short_description.txt` (base: `fastlane/metadata/android/en-US/short_description.txt`, max length 80)
   - **Full description**: `fastlane/metadata/android/*/full_description.txt` (base: `fastlane/metadata/android/en-US/full_description.txt`, max length 4000)
   These length limits match `.github/scripts/check-fdroid-hygiene.py`.
5. Once Weblate is live, either remove `LANGUAGE_POLL_URL` / the request row in `SettingsScreen.kt` or repoint it to the Weblate project URL.
