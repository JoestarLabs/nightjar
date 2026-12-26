# Feature Specification: Localization Hardening & Multi-Language Support

**Feature Directory**: `specs/009-localization-and-languages`  
**GitHub Issue**: https://github.com/JoestarLabs/nightjar/issues/80  
**Related Discussion**: https://github.com/JoestarLabs/nightjar/discussions/82  
**Status**: Implemented

## Summary

Expands Nightjar from 2 languages (English, Swedish) to **8 languages** and replaces hardcoded, brittle localization logic with a scalable, zero-hardcoding architecture that is ready for future community crowdsourcing (e.g., Hosted Weblate).

This feature is sequenced as **`009`** to reserve `008` for draft PR #84 (`008-sunset-overlay-reliability`) and has zero file overlap with PR #84.

## Goals & Requirements

### FR-1: Zero-Hardcoding Per-App Locale Registration & Display
- Enable AGP `androidResources.generateLocaleConfig = true` backed by `app/src/main/res/resources.properties` (`unqualifiedResLocale=en`) and delete the manual `res/xml/locale_config.xml` and manifest `android:localeConfig` attribute.
- Dynamically populate `androidResources.localeFilters` from `src/main/res/values-*/strings.xml` (sorted deterministically for F-Droid reproducible builds) so library AAR locales never leak into Android 13+'s per-app language picker and adding a new language requires zero Gradle or Kotlin edits.
- Replace hardcoded language label branching in `SettingsScreen` with a shared `AppLocaleHelper` that resolves native autonyms via `Locale.forLanguageTag(...)` and `getDisplayName(locale)` (title-cased in that locale), falling back to `settings_language_system` for empty or undetermined tags.
- Share `AppLocaleHelper.createLocalizedContext(context)` across `TimerNotificationFactory` and `NightjarApp`, preserving the full `LocaleList` fallback chain and refreshing notification channel names/descriptions on `onConfigurationChanged`.

### FR-2: Initial Expanded Language Set (8 Locales Total)
Ship complete, idiomatic translations alongside existing `en` (default) and `sv`:
- **Spanish** (`values-es`) — neutral Spanish *(Discussion #82 option)*
- **Portuguese** (`values-pt`) — broad Portuguese *(Discussion #82 option)*
- **French** (`values-fr`)
- **German** (`values-de`)
- **Simplified Chinese** (`values-b+zh+Hans`) — Android recommended script-qualified tag *(Discussion #82 option)*
- **Russian** (`values-ru`) — full `one` / `few` / `many` / `other` plural forms *(Discussion #82 option)*

### FR-3: Subtle In-App Language Poll Link
- Add a secondary `SettingsActionRow` inside the existing **Settings → Language** card (`"Missing your language?"` / `"Vote or request languages on GitHub"`) linking to `https://github.com/JoestarLabs/nightjar/discussions/82`.
- Keep the Home screen free of banners or prompts.

### FR-4: Pluralization, Numeral Formatting & RTL Hardening
- Migrate `preset_format_hour_one` / `preset_format_hour_many` to `<plurals name="preset_format_hours">` and `settings_sunset_duration_format` to `<plurals name="settings_sunset_duration_seconds">`, including `%1$d` in all plural forms (including `one`).
- Make `EmergencyUnlockSlider` drag gesture delta RTL-aware via `LocalLayoutDirection.current == LayoutDirection.Rtl` and rely on Compose's direction-aware `Modifier.offset` and `Alignment.CenterStart` for progress fill and thumb movement.
- Remove the hardcoded `→` arrow from `slider_slide_to_stop` and render `Icons.AutoMirrored.Rounded.ArrowForward` inline so RTL layouts mirror cleanly.
- Format `TimerText` countdown digits explicitly with `Locale.ROOT` so tabular numerals render consistently across all locales.

### FR-5: Crowdsourcing Readiness & Automated Integrity Guards
- Mark non-translatable resources (`app_name`, `settings_about_github`, debug `app_name`) with `translatable="false"` and delete the redundant `app/src/debug/res/values-sv/strings.xml`.
- Add concise XML translator comments above ambiguous strings and format specifiers in default `values/strings.xml`.
- Configure Android Lint translation checks (`error` on `ExtraTranslation`, `StringFormatInvalid`, `StringFormatMatches`, `ImpliedQuantity`; `warning` on `MissingTranslation` so completeness policy is governed in a single place by `LocalizationIntegrityTest`).
- Bundled catalogs must be 100% complete: add `LocalizationIntegrityTest` enforcing full key parity, zero orphan keys, zero duplicated `translatable="false"` keys, exact format-specifier parity, and valid `<plurals>` structure across all bundled locales in CI (`testDebugUnitTest`). (If partial crowdsourced drafts are ever allowed later, add an explicit exception list in `LocalizationIntegrityTest`.)
- Document architecture, PR contribution flow, and a ready-to-use **Hosted Weblate** setup guide in `docs/localization.md`.

## Non-Goals
- Expanding `fastlane/metadata/android/` store listings beyond `en-US` and `sv-SE` in this feature.
- Connecting a live external crowdsourcing platform (e.g., Weblate/Crowdin) in this PR.
- Modifying sunset or pinned-lock overlay rendering files owned by PR #84.
