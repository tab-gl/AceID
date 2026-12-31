#!/usr/bin/env python3
"""Reports version-catalog entries that nothing references.

Performance checklist 08 ("remove unused code and dependencies") asks for an automated
unused-dependency check rather than a promise. The catalog is the one place a dependency
can be declared, so a library alias that no module's `libs.<alias>` call names is dead
weight — and a `[versions]` entry that no used library points at is dead too.

This is static and conservative: it only says "nothing references this alias". An alias
used from a bundle counts as used. Exit code 1 when something is unreferenced.

Run: python3 tools/check-unused-dependencies.py
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT / "gradle/libs.versions.toml"
BUILD_FILES = sorted(ROOT.glob("*/build.gradle.kts")) + [ROOT / "build.gradle.kts"]


def parse_catalog() -> tuple[dict[str, dict], dict[str, str], dict[str, list[str]], dict[str, str]]:
    section = None
    libraries: dict[str, dict] = {}
    versions: dict[str, str] = {}
    bundles: dict[str, list[str]] = {}
    plugins: dict[str, str] = {}
    for raw in CATALOG.read_text().splitlines():
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        if line.startswith("["):
            section = line.strip("[]")
            continue
        if "=" not in line:
            continue
        name, value = (part.strip() for part in line.split("=", 1))
        if section == "versions":
            versions[name] = value.strip('"')
        elif section == "libraries":
            libraries[name] = {"raw": value}
        elif section == "bundles":
            bundles[name] = re.findall(r'"([^"]+)"', value)
        elif section == "plugins":
            plugins[name] = value
    return libraries, versions, bundles, plugins


def used_aliases() -> set[str]:
    used: set[str] = set()
    for path in BUILD_FILES:
        if not path.exists():
            continue
        text = path.read_text()
        for match in re.finditer(r"libs\.([A-Za-z0-9_.]+)", text):
            # libs.androidx.core.ktx -> androidx-core-ktx
            used.add(match.group(1).replace(".", "-"))
    return used


def main() -> int:
    libraries, versions, bundles, plugins = parse_catalog()
    used = used_aliases()

    # A bundle reference keeps every member alive.
    for bundle_name, members in bundles.items():
        if bundle_name.replace("-", "-") in used or f"bundles-{bundle_name}" in used:
            used.update(members)

    unused_libraries = sorted(name for name in libraries if name not in used)

    referenced_versions: set[str] = set()
    for name, entry in libraries.items():
        if name in unused_libraries:
            continue
        referenced_versions.update(re.findall(r'version\.ref\s*=\s*"([^"]+)"', entry["raw"]))
    # Plugin aliases reference versions too (alias(libs.plugins.x) -> [plugins] x).
    for name, entry in plugins.items():
        referenced_versions.update(re.findall(r'version\.ref\s*=\s*"([^"]+)"', entry))
    unused_versions = sorted(name for name in versions if name not in referenced_versions)

    if not unused_libraries and not unused_versions:
        print(f"catalog: {len(libraries)} libraries, {len(versions)} versions, all referenced")
        return 0

    for name in unused_libraries:
        print(f"unused library alias: {name}")
    for name in unused_versions:
        print(f"unused version entry: {name}")
    return 1


if __name__ == "__main__":
    sys.exit(main())
