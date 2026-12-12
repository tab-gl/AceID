#!/usr/bin/env python3
"""Check that every Android resource XML file is well formed and unambiguous.

The compiler catches these eventually, but only after Gradle has downloaded the
SDK, compiled Kotlin and started merging resources: a broken tag in a theme file
surfaces five minutes into CI as

    ResourceException: values/themes.xml:27:3: Error: The element type "style"
    must be terminated by the matching end-tag "</style>"

blaming the *last* line of the file rather than the edit that broke it. Two checks
run here instead, in milliseconds:

1. XML well-formedness. Every file under */src/*/res (and aapt2 doesn't care which
   module) must parse. Nested duplicate element names are the usual cause — an edit
   that inserts a block without closing the previous one.

2. Duplicate sibling declarations inside one file. Re-declaring a <style> or <string>
   in the same resource file does not merge: aapt2 keeps the last one and drops the
   first silently, so the surviving style can lose `windowBackground` while the build
   stays green. That failure mode is invisible in code review.

Run directly or through tools/verify-build.sh.
"""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES_DIRS = sorted(p for p in ROOT.glob("*/src/*/res") if p.is_dir())

# <item> legitimately repeats inside a style, and <enum>/<flag> inside an attr.
REPEATABLE = {"item", "enum", "flag", "string-array", "integer-array", "array"}


def res_files() -> list[Path]:
    files: list[Path] = []
    for res in RES_DIRS:
        files.extend(sorted(res.rglob("*.xml")))
    return files


def check_file(path: Path) -> list[str]:
    rel = path.relative_to(ROOT)
    try:
        text = path.read_text(encoding="utf-8")
    except UnicodeDecodeError as exc:
        return [f"{rel}: not valid UTF-8 ({exc})"]
    try:
        root = ET.fromstring(text)
    except ET.ParseError as exc:
        line, col = exc.position
        return [
            f"{rel}:{line}:{col}: XML is not well formed: {exc.msg}\n"
            "    (aapt2 reports this much later, usually against the wrong line)"
        ]

    problems: list[str] = []
    # Duplicate declaration names among siblings. Android treats a repeated
    # <style>/<string>/<color>/<dimen> name as an override, not an addition.
    for parent in root.iter():
        seen: dict[str, int] = {}
        for child in list(parent):
            name = child.get("name")
            if name is None or child.tag in REPEATABLE:
                continue
            key = f"{child.tag}/{name}"
            if key in seen:
                problems.append(
                    f"{rel}: duplicate <{child.tag} name=\"{name}\"> in the same file "
                    f"({seen[key]} declaration(s) before it); only the last one survives"
                )
            seen[key] = seen.get(key, 0) + 1
    return problems


def main() -> int:
    files = res_files()
    if not files:
        print("check-resources: no resource XML found (wrong working directory?)")
        return 1
    problems: list[str] = []
    for path in files:
        problems.extend(check_file(path))
    if problems:
        print("Resource XML problems:\n")
        for problem in problems:
            print(f"  {problem}")
        print(f"\n{len(problems)} problem(s) across {len(files)} resource XML files.")
        return 1
    print(f"check-resources: {len(files)} resource XML files parse and declare uniquely.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
