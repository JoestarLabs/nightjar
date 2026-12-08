#!/usr/bin/env python3
"""Check repository and optional release APK for F-Droid eligibility regressions."""

from __future__ import annotations

import argparse
import pathlib
import re
import sys
import zipfile

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]

FASTLANE_LIMITS = {
    "title.txt": 50,
    "short_description.txt": 80,
    "full_description.txt": 4000,
}


def check_fastlane(errors: list[str]) -> None:
    meta_root = REPO_ROOT / "fastlane/metadata/android"
    if not (meta_root / "en-US").is_dir():
        errors.append("fastlane/metadata/android/en-US directory is missing")
        return

    for locale_dir in sorted(p for p in meta_root.iterdir() if p.is_dir()):
        for filename, max_len in FASTLANE_LIMITS.items():
            path = locale_dir / filename
            if not path.is_file():
                errors.append(f"Missing Fastlane file: {path.relative_to(REPO_ROOT)}")
                continue
            raw = path.read_bytes()
            if b"\r\n" in raw:
                errors.append(f"CRLF line endings found in {path.relative_to(REPO_ROOT)}")
            text = raw.decode("utf-8").strip()
            if not text or len(text) > max_len:
                errors.append(
                    f"{path.relative_to(REPO_ROOT)} length {len(text)} must be 1..{max_len}"
                )

        changelogs_dir = locale_dir / "changelogs"
        if changelogs_dir.is_dir():
            for cl in sorted(changelogs_dir.glob("*.txt")):
                raw = cl.read_bytes()
                if b"\r\n" in raw:
                    errors.append(f"CRLF line endings found in {cl.relative_to(REPO_ROOT)}")
                text = raw.decode("utf-8").strip()
                if not text or len(text) > 500:
                    errors.append(
                        f"{cl.relative_to(REPO_ROOT)} length {len(text)} must be 1..500"
                    )


def check_gradle_and_manifest(errors: list[str]) -> None:
    settings = (REPO_ROOT / "settings.gradle.kts").read_text(encoding="utf-8")
    if "foojay" in settings:
        errors.append("settings.gradle.kts must not apply the foojay toolchain resolver plugin")

    app_gradle = (REPO_ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    for required in ("includeInApk = false", "includeInBundle = false", "vcsInfo.include = false"):
        if required not in app_gradle:
            errors.append(f"app/build.gradle.kts is missing {required!r} (required by F-Droid)")
    if re.search(r"signingConfigs\.getByName\s*\(", app_gradle):
        errors.append(
            "app/build.gradle.kts must use signingConfigs.findByName(...) guarded by SIGNING_KEYSTORE_PATH"
        )

    daemon_props = (REPO_ROOT / "gradle/gradle-daemon-jvm.properties").read_text(encoding="utf-8")
    if "toolchainVersion=21" not in daemon_props:
        errors.append(
            "gradle/gradle-daemon-jvm.properties toolchainVersion changed from 21; "
            "update fdroiddata sudo JDK to match before bumping"
        )

    manifest = (REPO_ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    if "android.permission.INTERNET" in manifest:
        errors.append("AndroidManifest.xml declares android.permission.INTERNET (breaks offline guarantee)")


def check_apk(apk_path: pathlib.Path, errors: list[str]) -> None:
    if not apk_path.is_file():
        errors.append(f"APK not found: {apk_path}")
        return
    with zipfile.ZipFile(apk_path, "r") as zf:
        for name in zf.namelist():
            if "version-control-info" in name or "DependencyInfo" in name:
                errors.append(f"Forbidden F-Droid metadata entry in APK: {name}")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Check F-Droid eligibility hygiene.")
    parser.add_argument("--apk", type=pathlib.Path, help="Optional unsigned release APK to inspect")
    args = parser.parse_args(argv)

    errors: list[str] = []
    check_fastlane(errors)
    check_gradle_and_manifest(errors)
    if args.apk is not None:
        check_apk(args.apk, errors)

    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        return 1

    print("OK: F-Droid hygiene checks passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
