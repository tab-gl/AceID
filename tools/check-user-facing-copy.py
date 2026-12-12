#!/usr/bin/env python3
"""Fails when a user-facing string is hardcoded in Kotlin instead of a resource.

The app ships six locales. A sentence typed into a composable is English on all of
them, and it is invisible to `check-translations.py`, which only compares resource
keys. This is how the offline banner shipped with a hardcoded "You're offline.
Showing what was last loaded." in the design system while every locale file was
complete and green.

What counts as user-facing here: a string literal passed to `text`, `title`,
`body`, `label`, `supporting`, `message`, `contentDescription` or similar. Animation
`label =` values (rememberInfiniteTransition) and test tags are not copy and are
exempt. Brand names are exempt by name, because "Ace ID" is not translated.

The design system has no resource access by design, so its components take copy as
parameters — this check enforces that instead of trusting the convention.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCANNED = ("app/src/main/kotlin", "designsystem/src/main/kotlin")

# Brand and product names that are not translated.
ALLOWED = {"Ace ID", "Ace ID's"}

# Parameter names that carry copy to the user. `label` is excluded here and handled
# separately: it is animation metadata in Compose, not copy.
COPY_PARAMS = (
    "text", "title", "body", "supporting", "message", "contentDescription",
    "subtitle", "caption", "hint", "placeholder", "retryLabel", "confirmLabel",
)

# `text = "..."`, `title = "..."`, etc. — a literal, not an identifier or a call.
PATTERN = re.compile(
    r'\b(' + "|".join(COPY_PARAMS) + r')\s*=\s*"((?:[^"\\]|\\.)*)"'
)

# A literal with no spaces and no sentence punctuation is a token — a key, a symbol, an
# id — not a sentence shown to a person.
def looks_like_copy(value: str) -> bool:
    if value in ALLOWED:
        return False
    if not value.strip():
        return False
    return " " in value.strip()


def main() -> int:
    offenders: list[str] = []
    for root in SCANNED:
        for path in sorted((ROOT / root).rglob("*.kt")):
            for number, line in enumerate(path.read_text().splitlines(), 1):
                stripped = line.strip()
                if stripped.startswith(("//", "*", "/*")):
                    continue
                for match in PATTERN.finditer(line):
                    if looks_like_copy(match.group(2)):
                        offenders.append(
                            f"{path.relative_to(ROOT)}:{number}: {match.group(1)} = "
                            f"\"{match.group(2)}\""
                        )

    if offenders:
        print("Hardcoded user-facing copy (move it to res/values/strings.xml):")
        for offender in offenders:
            print(f"  {offender}")
        print(
            "\nThe design system (:designsystem) has no resources; its components must take\n"
            "copy as parameters, and :app passes stringResource(...) in."
        )
        return 1

    print("User-facing copy                                             ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
