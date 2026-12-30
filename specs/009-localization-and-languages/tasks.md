# Tasks: Localization Hardening & Multi-Language Support (Feature 009)

- [x] T001 Create `specs/009-localization-and-languages/{spec.md,plan.md,tasks.md}` on branch `009-localization-and-languages`.
- [x] T002 Enable `generateLocaleConfig = true` and dynamic `localeFilters` + translation `lint` rules in `app/build.gradle.kts`, add `app/src/main/res/resources.properties`, remove `res/xml/locale_config.xml`, remove `android:localeConfig` from `AndroidManifest.xml`, and clean up debug `strings.xml`.
- [x] T003 Create `util/AppLocaleHelper.kt` and adopt it in `service/TimerNotificationFactory.kt` and `NightjarApp.kt` (with `onConfigurationChanged` channel refresh).
- [x] T004 Update `SettingsScreen.kt` (dynamic autonym label, subtle Discussion #82 poll row, `<plurals>` duration), `PresetChips.kt` (`Hours` + `<plurals>`), `EmergencyUnlockSlider.kt` (RTL drag/offset + auto-mirrored arrow icon), and `TimerText.kt` (`Locale.ROOT`).
- [x] T005 Update `res/values/strings.xml` and `res/values-sv/strings.xml` (`translatable="false"`, `<plurals>`, poll strings, translator comments, remove hardcoded arrow and obsolete language keys).
- [x] T006 Add 6 complete translations: `values-es`, `values-pt`, `values-fr`, `values-de`, `values-b+zh+Hans`, and `values-ru` (with full Russian `one`/`few`/`many`/`other` plurals, plus CLDR `many` forms for `es`/`fr`/`pt`).
- [x] T007 Add `AppLocaleHelperTest.kt` and `LocalizationIntegrityTest.kt`; update `PresetDurationFormatTest.kt`, `SettingsScreenTest.kt`, and `HomeScreenEmergencyUnlockTest.kt` (RTL test).
- [x] T008 Add `docs/localization.md` (contributor + Hosted Weblate setup guide) and update `README.md`.
- [x] T009 Verify `lintDebug`, `testDebugUnitTest`, `compileDebugAndroidTestKotlin`, generated `_generated_res_locale_config.xml`, `check-fdroid-hygiene.py`, `assembleRelease`, and zero overlap with PR #84.
- [x] T010 Add instrumented Compose UI tests in `app/src/androidTest/java/com/bl4ckswordsman/nightjar/LocalizationInstrumentedTest.kt` covering RTL `EmergencyUnlockSlider`/`HomeScreen` unlock and `SettingsScreen` language/language-request workflows, and verify compilation via `./gradlew compileDebugAndroidTestKotlin`.
- [ ] T011 Run `./gradlew connectedAndroidTest` on an Android 13+ (API 33+) device or emulator to execute `LocalizationInstrumentedTest` and update Constitution Principle IV in `plan.md` to `PASS` before merging.
