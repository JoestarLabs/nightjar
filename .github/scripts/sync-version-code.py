#!/usr/bin/env python3
"""Verify or synchronize static versionCode in app/build.gradle.kts from versionName.

Formula: major * 10000 + minor * 100 + patch (stripping any -prerelease suffix).
"""

from __future__ import annotations

import argparse
import pathlib
import re
import sys

VERSION_NAME_RE = re.compile(r'^([ \t]*versionName\s*=\s*")([^"]+)(".*)$', re.MULTILINE)
VERSION_CODE_RE = re.compile(r'^([ \t]*versionCode\s*=\s*)(\d+)([ \t]*(?://.*)?)$', re.MULTILINE)


def compute_version_code(version_name: str) -> int:
    clean = version_name.split("-", 1)[0].strip()
    parts = clean.split(".")
    if len(parts) != 3 or not all(p.isdigit() for p in parts):
        raise ValueError(f"Expected semantic version X.Y.Z, got {version_name!r}")
    major, minor, patch = (int(p) for p in parts)
    if minor >= 100 or patch >= 100:
        raise ValueError(
            f"minor ({minor}) and patch ({patch}) must be < 100 to avoid versionCode collisions"
        )
    return major * 10000 + minor * 100 + patch


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Check or sync static versionCode.")
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--check", action="store_true", help="Fail if versionCode != expected")
    mode.add_argument("--write", action="store_true", help="Update versionCode in-place if needed")
    parser.add_argument("gradle_file", type=pathlib.Path, help="Path to app/build.gradle.kts")
    args = parser.parse_args(argv)

    content = args.gradle_file.read_text(encoding="utf-8")

    name_matches = list(VERSION_NAME_RE.finditer(content))
    if len(name_matches) != 1:
        print(
            f"ERROR: Expected exactly 1 versionName assignment in {args.gradle_file}, found {len(name_matches)}",
            file=sys.stderr,
        )
        return 2

    code_matches = list(VERSION_CODE_RE.finditer(content))
    if len(code_matches) != 1:
        print(
            f"ERROR: Expected exactly 1 static integer versionCode assignment in {args.gradle_file}, found {len(code_matches)}",
            file=sys.stderr,
        )
        return 2

    version_name = name_matches[0].group(2)
    current_code = int(code_matches[0].group(2))
    expected_code = compute_version_code(version_name)

    if current_code == expected_code:
        print(f"OK: versionCode={current_code} matches versionName={version_name!r}")
        return 0

    if args.check:
        print(
            f"ERROR: versionCode={current_code} does not match versionName={version_name!r} "
            f"(expected {expected_code})",
            file=sys.stderr,
        )
        return 1

    match = code_matches[0]
    updated = (
        content[: match.start()]
        + f"{match.group(1)}{expected_code}{match.group(3)}"
        + content[match.end() :]
    )
    args.gradle_file.write_text(updated, encoding="utf-8", newline="\n")
    print(f"Updated versionCode: {current_code} -> {expected_code} (versionName={version_name!r})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
