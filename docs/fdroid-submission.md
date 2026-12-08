# Submitting Nightjar to F-Droid

This guide walks through submitting **Nightjar** (`com.bl4ckswordsman.nightjar`) to the official **F-Droid** repository (`fdroid/fdroiddata`) with **Reproducible Builds** enabled—meaning F-Droid builds Nightjar from source, verifies it is byte-identical to your GitHub-signed release APK, and distributes your own signature.

---

## 1. Prerequisites (Before Opening the GitLab MR)

1. **Merge this branch (`feat/fdroid-eligibility`) into `master`.**
2. **Wait for Release Please** to open/update the release PR (e.g., `nightjar-v0.0.8`), verify the automated `chore(release): sync versionCode to ...` commit was pushed to that PR branch, and **wait for the triggered `CI` workflow run (`ci.yml`) on the sync commit to pass** before merging.
3. **Merge the Release Please PR.**
   * [`.github/workflows/release-please.yml`](../.github/workflows/release-please.yml) will tag the release, build an unsigned release APK, sign it with your release keystore, and upload `nightjar-<VERSION>.apk` to the GitHub Release.
   * *(Why a new release is required: `nightjar-v0.0.7` was built before `dependenciesInfo` and `vcsInfo` were disabled in `app/build.gradle.kts`.)*

---

## 2. Gather the Commit Hash & Signing Key Fingerprint

Download `nightjar-<VERSION>.apk` from your new GitHub Release and set `VERSION` in your shell to the actual released version (for example, `0.0.8`):

```bash
VERSION="0.0.8" # Replace with the actual version from your GitHub Release
```

### A. Verify the APK is F-Droid Clean
Confirm neither `version-control-info.textproto` nor any `DependencyInfo` artifact is embedded:

```bash
unzip -l "nightjar-${VERSION}.apk" | grep -E "version-control-info|DependencyInfo"
# Expected: no output (exit code 1)
```

### B. Get the Full 40-Character Commit Hash
F-Droid requires the full commit SHA (not a tag name or short hash):

```bash
git fetch --tags
git rev-parse "nightjar-v${VERSION}^{commit}"
```

### C. Get Your Release Signing Key SHA-256 Fingerprint
Using `apksigner` from Android SDK `build-tools`:

```bash
apksigner verify --print-certs "nightjar-${VERSION}.apk"
```

Copy the **`Signer #1 certificate SHA-256 digest`** (64 lowercase hex characters, no colons).

> [!CAUTION]
> Treat your release keystore as irreplaceable. Once `AllowedAPKSigningKeys` is merged into `fdroiddata`, F-Droid will reject any future APK signed with a different key.

---

## 3. Fork `fdroiddata` and Add the Metadata File

1. Create or sign in to a **GitLab** account at <https://gitlab.com>.
2. Fork <https://gitlab.com/fdroid/fdroiddata>.
3. Clone your fork and create a branch named after the application ID:

   ```bash
   git clone git@gitlab.com:<YOUR_GITLAB_USERNAME>/fdroiddata.git
   cd fdroiddata
   git checkout -b com.bl4ckswordsman.nightjar
   ```

4. Create `metadata/com.bl4ckswordsman.nightjar.yml` with **LF line endings** (replace `<VERSION>`, `<VERCODE>`, `<FULL_COMMIT_SHA>`, and `<SHA256_SIGNING_KEY>`):

   ```yaml
   Categories:
     - Digital Wellbeing
     - Timer
   License: Apache-2.0
   AuthorName: bl4ckswordsman
   SourceCode: https://github.com/JoestarLabs/nightjar
   IssueTracker: https://github.com/JoestarLabs/nightjar/issues
   Changelog: https://github.com/JoestarLabs/nightjar/blob/master/app/CHANGELOG.md

   AutoName: Nightjar

   RepoType: git
   Repo: https://github.com/JoestarLabs/nightjar.git
   Binaries: 
     https://github.com/JoestarLabs/nightjar/releases/download/nightjar-v%v/nightjar-%v.apk

   Builds:
     - versionName: <VERSION>
       versionCode: <VERCODE>
       commit: <FULL_COMMIT_SHA>
       subdir: app
       sudo:
         - apt-get update
         - apt-get install -y openjdk-21-jdk-headless
         - update-alternatives --auto java
       gradle:
         - yes
       srclibs:
         - reproducible-apk-tools@v0.3.0
       rm:
         - gradle/gradle-daemon-jvm.properties
       postbuild:
         - mv $$OUT$$ unaligned.apk
         - $$reproducible-apk-tools$$/zipalign.py --page-size 16 --pad-like-apksigner
           --replace unaligned.apk $$OUT$$

   AllowedAPKSigningKeys: <SHA256_SIGNING_KEY>

   AutoUpdateMode: Version
   UpdateCheckMode: Tags ^nightjar-v[0-9]+\.[0-9]+\.[0-9]+$
   CurrentVersion: <VERSION>
   CurrentVersionCode: <VERCODE>
   ```

> [!NOTE]
> * Do **not** add `Summary`, `Description`, screenshots, or changelogs inside `fdroiddata`—F-Droid pulls those automatically from your repo's `fastlane/metadata/android/` directory at the tagged commit.
> * `Builds:` installs `openjdk-21-jdk-headless` and removes `gradle/gradle-daemon-jvm.properties` because [`gradle/gradle-daemon-jvm.properties`](../gradle/gradle-daemon-jvm.properties) sets `toolchainVersion=21`: Gradle's **daemon JDK 21** is what actually compiles the APK in GitHub Actions, while `setup-java` (JDK 25) in `.github/workflows/release-please.yml` only acts as the Gradle launcher.

---

## 4. Optional Local Verification (Docker)

If you have Docker installed, you can run F-Droid's exact checks before pushing:

```bash
docker run --rm -v "$(pwd)":/repo -w /repo registry.gitlab.com/fdroid/fdroidserver:latest \
  bash -c "fdroid lint com.bl4ckswordsman.nightjar && fdroid rewritemeta com.bl4ckswordsman.nightjar"
```

---

## 5. Push & Open the GitLab Merge Request

1. Commit and push your branch to your GitLab fork:

   ```bash
   git add metadata/com.bl4ckswordsman.nightjar.yml
   git commit -m "New app: com.bl4ckswordsman.nightjar"
   git push -u origin com.bl4ckswordsman.nightjar
   ```

2. Open a **Merge Request** targeting `fdroid/fdroiddata` (`master`).
3. Wait for the GitLab CI pipeline to finish.
   * **`fdroid rewritemeta` failure:** F-Droid enforces strict YAML key ordering and whitespace. If that job fails, download the auto-formatted `metadata/com.bl4ckswordsman.nightjar.yml` from the job's artifacts, overwrite your file, and push an amendment.
   * **`fdroid build` / `check apk`:** Verifies that building from `<FULL_COMMIT_SHA>` produces an unsigned APK that matches your GitHub Release APK after signature copying.

### Pre-Filled GitLab MR Description

Copy and adjust the following into the GitLab MR description:

```markdown
### App Information
* **App:** Nightjar (`com.bl4ckswordsman.nightjar`)
* **Upstream:** https://github.com/JoestarLabs/nightjar
* **License:** Apache-2.0 (bundled font `google_sans_flex.ttf` is SIL OFL 1.1)
* **Submission type:** Upstream maintainer (`bl4ckswordsman`) submitting directly. No existing RFP or duplicate MR.

### Checklist
* [x] The app complies with the [inclusion criteria](https://f-droid.org/docs/Inclusion_Policy/)
* [x] The original app author has been notified (I am the upstream author)
* [x] All related fdroiddata and RFP issues have been referenced in this merge request (none)
* [x] Builds with `fdroid build` and all pipelines pass

### Permissions Justification
Nightjar is a 100% offline screen-time lock timer with **no `INTERNET` permission**, no analytics, and no proprietary libraries:
* `BIND_DEVICE_ADMIN`: Locks the device screen when the user-configured timer expires.
* `SYSTEM_ALERT_WINDOW`: Displays optional fullscreen sunset warning overlays before the screen locks.
* `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE`: Keeps the user-initiated countdown timer reliable in the background.
* `POST_NOTIFICATIONS` / `POST_PROMOTED_NOTIFICATIONS`: Shows the ongoing countdown notification and Android 16+ Live Update status-bar chip.
* `RECEIVE_BOOT_COMPLETED`: Restores an active timer after a device reboot.

### Reproducible Builds
* `dependenciesInfo` and `vcsInfo` are disabled in `app/build.gradle.kts`.
* `Binaries:` + `AllowedAPKSigningKeys` are configured and match the GitHub Release APK compiled by the Gradle daemon on JDK 21 (`gradle/gradle-daemon-jvm.properties`, launched via JDK 25 in GitHub Actions and built with `openjdk-21-jdk-headless` on F-Droid).
* Fastlane metadata (`en-US`, `sv-SE`) and fallback changelogs live in `fastlane/metadata/android/` at the tagged commit.
```

---

## 6. Ongoing Release Maintenance

Once merged, **F-Droid auto-updates Nightjar** on every new `nightjar-vX.Y.Z` tag:

1. **Never force-push or move a `nightjar-vX.Y.Z` tag** after Release Please creates it.
2. *(Optional)* Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (and `sv-SE`) before merging a Release Please PR if you want version-specific release notes shown in F-Droid (must be ≤ 500 characters). Otherwise `default.txt` is used.
3. Keep the compiling JDK (`toolchainVersion=21` in `gradle/gradle-daemon-jvm.properties`) aligned with the `sudo:` JDK in `fdroiddata`. Changing `setup-java`'s version in `.github/workflows/release-please.yml` only changes the Gradle launcher and does **not** alter the compile JDK while `toolchainVersion` remains `21`.
