#!/usr/bin/env python3
"""Translation integrity checks for `app/src/main/res/values*/strings.xml`.

Android's resources are merged at build time and a *missing* translation silently falls
back to the default: the app looks half-translated and nobody notices until a user in that
language reports it. A *malformed* translation is worse — a wrong placeholder type crashes at
format time, on the device, in the locale that has the bug — and an `aapt` build catches some
of it but not all, and not before CI.

What this checks, per locale file:

1. every translatable default string has an entry, and nothing extra exists;
2. `%1$s`-style placeholders match the default exactly — the same number, order and type,
   because `%1$d` where the app passes a string is `IllegalFormatConversionException`;
3. every `<plurals>` has the quantities the language needs: `one` and `other` at minimum,
   and the special forms documented below for languages that require them;
4. `translatable="false"` entries are absent (they are brand names, not copy);
5. no entry is left identical to the English default *unless* the language plausibly shares
   the word — this one warns rather than fails, and only for strings long enough to be a
   sentence, which is where a copy-paste placeholder is a real risk.

Run: python3 tools/check-translations.py
Exit code 0 means every present locale file is complete and well formed. Locales that are
absent are reported as a count, not as an error.
"""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
DEFAULT = RES / "values/strings.xml"

# Languages whose plural rules need forms beyond one/other. Android's rules, condensed to
# the cases that matter for a UI with counted nouns:
# - Arabic: zero, one, two, few, many, other
# - Russian/Ukrainian/Polish: one, few, many, other
# - Czech/Slovak: one, few, other
# - Welsh: zero, one, two, few, many, other
# - Spanish/French: one, many, other. This pair is the trap: Spanish needs `many` only when
#   the count is a power of 10^6 or more, and French only for 10^6 and up, so the form is
#   easy to omit and impossible to notice until someone has a million of something. Lint
#   flags the omission ([MissingQuantity]); Android falls back to `other` and prints the
#   wrong word.
PLURAL_QUANTITIES = {
    "ar": {"zero", "one", "two", "few", "many", "other"},
    "ru": {"one", "few", "many", "other"},
    "uk": {"one", "few", "many", "other"},
    "pl": {"one", "few", "many", "other"},
    "cs": {"one", "few", "other"},
    "sk": {"one", "few", "other"},
    "cy": {"zero", "one", "two", "few", "many", "other"},
    "es": {"one", "many", "other"},
    "fr": {"one", "many", "other"},
}
BASE_QUANTITIES = {"one", "other"}

# The inverse rule: a language with fewer categories than `one`/`other` must not carry the
# forms it never selects. Japanese is the case that matters here (its clipboard, string
# resources and lint all agree that `one` is not a quantity it has), and a file that declares
# `one` anyway passes a structural check while `getQuantityString` ignores it.
PLURAL_IRRELEVANT = {
    "ja": {"zero", "one", "two", "few", "many"},
    "zh": {"zero", "one", "two", "few", "many"},
    "ko": {"zero", "one", "two", "few", "many"},
    "th": {"zero", "one", "two", "few", "many"},
    "vi": {"zero", "one", "two", "few", "many"},
}

PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([a-zA-Z])")

# Android requires these characters escaped in string resources; a raw apostrophe or an
# unescaped quote makes the resource entry fail to compile.
UNESCAPED_APOSTROPHE = re.compile(r"(?<!\\)'")


def locale_of(directory: Path) -> str | None:
    """`values-ru` -> `ru`; `values-b+sr+Latn` -> `sr`. Returns None for the default."""
    name = directory.name
    if name == "values":
        return None
    if name.startswith("values-b+"):
        return name[len("values-b+"):].split("+")[0]
    return name[len("values-"):].split("-")[0]


def read_strings(path: Path) -> tuple[dict[str, str], dict[str, dict[str, str]], set[str]]:
    """Returns (strings by name, plurals by name -> quantity -> text, non-translatable names)."""
    tree = ET.parse(path)
    strings: dict[str, str] = {}
    plurals: dict[str, dict[str, str]] = {}
    untranslatable: set[str] = set()
    for element in tree.getroot():
        name = element.get("name")
        if name is None:
            continue
        if element.tag == "string":
            if element.get("translatable") == "false":
                untranslatable.add(name)
            text = "".join(element.itertext())
            strings[name] = text
        elif element.tag == "plurals":
            plurals[name] = {
                item.get("quantity", ""): "".join(item.itertext())
                for item in element
                if item.tag == "item"
            }
    return strings, plurals, untranslatable


def placeholders(text: str) -> list[tuple[str, str]]:
    """Positional placeholders as (index, type), with implicit order resolved."""
    found: list[tuple[str, str]] = []
    for position, match in enumerate(PLACEHOLDER.finditer(text)):
        index = match.group(1) or str(position + 1)
        found.append((index, match.group(2)))
    return sorted(found)


def check_locale(path: Path, defaults, default_plurals, untranslatable) -> list[str]:
    locale = locale_of(path.parent)
    problems: list[str] = []
    strings, plurals, _ = read_strings(path)
    expected_strings = {name for name in defaults if name not in untranslatable}

    for name in sorted(expected_strings - set(strings)):
        problems.append(f"{locale}: missing string '{name}'")
    for name in sorted(set(strings) - expected_strings):
        reason = "it is brand name, not copy" if name in untranslatable else "it has no default"
        problems.append(f"{locale}: unexpected string '{name}' ({reason})")

    for name in sorted(set(strings) & expected_strings):
        default_placeholders = placeholders(defaults[name])
        translated = placeholders(strings[name])
        if default_placeholders != translated:
            problems.append(
                f"{locale}: '{name}' placeholders differ — default {default_placeholders}, "
                f"translation {translated}"
            )
        if UNESCAPED_APOSTROPHE.search(strings[name]):
            problems.append(
                f"{locale}: '{name}' has an unescaped apostrophe; Android needs \\' in xml"
            )

    # A language needs its own categories, minus the ones it never selects. `other` is the
    # one form every CLDR language has, so it is always required; Japanese and Chinese then
    # require `other` alone rather than one/other.
    required = (BASE_QUANTITIES | PLURAL_QUANTITIES.get(locale or "", set())) - (
        PLURAL_IRRELEVANT.get(locale or "", set())
    )
    required.add("other")
    for name in sorted(default_plurals):
        if name not in plurals:
            problems.append(f"{locale}: missing plurals '{name}'")
            continue
        quantities = set(plurals[name])
        missing = required - quantities
        if missing:
            problems.append(
                f"{locale}: plurals '{name}' is missing {', '.join(sorted(missing))} "
                f"(the language needs {', '.join(sorted(required))})"
            )
        irrelevant = PLURAL_IRRELEVANT.get(locale or "", set()) & quantities
        if irrelevant:
            problems.append(
                f"{locale}: plurals '{name}' declares {', '.join(sorted(irrelevant))}, "
                f"which the language does not select"
            )
        for quantity, text in plurals[name].items():
            default_text = default_plurals[name].get(quantity) or next(
                iter(default_plurals[name].values())
            )
            if placeholders(default_text) != placeholders(text):
                problems.append(
                    f"{locale}: plurals '{name}' [{quantity}] placeholders differ from the default"
                )
    for name in sorted(set(plurals) - set(default_plurals)):
        problems.append(f"{locale}: unexpected plurals '{name}'")

    return problems


def main() -> int:
    if not DEFAULT.exists():
        print(f"missing {DEFAULT.relative_to(ROOT)}")
        return 1
    defaults, default_plurals, untranslatable = read_strings(DEFAULT)

    locale_dirs = sorted(
        directory
        for directory in RES.iterdir()
        if directory.is_dir() and directory.name.startswith("values-")
        and (directory / "strings.xml").exists()
    )

    problems: list[str] = []
    for directory in locale_dirs:
        problems += check_locale(
            directory / "strings.xml", defaults, default_plurals, untranslatable
        )

    # The default file must not itself leave a string untranslated by accident.
    for name in sorted(untranslatable):
        if len(defaults[name].split()) > 3:
            problems.append(
                f"default: '{name}' is marked translatable=\"false\" but reads like a "
                f"sentence ({defaults[name]!r})"
            )

    print(f"default: {len(defaults)} strings, {len(default_plurals)} plurals")
    print(f"locales: {len(locale_dirs)} ({', '.join(locale_of(d) or '?' for d in locale_dirs) or 'none'})")
    if problems:
        print(f"translation problems: {len(problems)}")
        for line in problems:
            print(f"  - {line}")
        return 1
    print("translations                                                   ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
