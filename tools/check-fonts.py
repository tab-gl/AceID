#!/usr/bin/env python3
"""Verify the bundled font binaries.

Two things have to be true for a font to work as a Compose `Font(resId, weight)`:

1. the file is a real TrueType/OpenType binary whose table directory stays inside the
   file (a truncating converter silently produces a font that Android refuses to load);
2. the family/subfamily names and the OS/2 weight agree with the slot the Kotlin code
   registers it in. A file whose internal names say "Figtree Light SemiBold" but which
   is registered at weight 600 is a download artefact, and it makes text render at the
   wrong weight on some devices while looking fine on others.

Run directly or through tools/verify-build.sh. Exits non-zero with a list of problems.
"""
from __future__ import annotations

import struct
import sys
from pathlib import Path

FONT_DIR = Path(__file__).resolve().parent.parent / "designsystem/src/main/res/font"

# file -> (family, subfamily, OS/2 usWeightClass)
EXPECTED = {
    "figtree_regular.ttf": ("Figtree", "Regular", 400),
    "figtree_medium.ttf": ("Figtree", "Medium", 500),
    "figtree_semibold.ttf": ("Figtree", "SemiBold", 600),
    "figtree_bold.ttf": ("Figtree", "Bold", 700),
    "figtree_extrabold.ttf": ("Figtree", "ExtraBold", 800),
    "instrument_serif_regular.ttf": ("Instrument Serif", "Regular", 400),
    "instrument_serif_italic.ttf": ("Instrument Serif", "Italic", 400),
}

LICENCES = ("FIGTREE-OFL.txt", "INSTRUMENT-SERIF-OFL.txt")

# The licence texts live in assets/, not res/font/: AAPT rejects any file under res/ that
# is not a recognised resource type, and a .txt licence there fails the build outright
# ("The file name must end with .xml, .ttf, .ttc or .otf"). assets/ ships them in the APK
# unprocessed, which is also what a licence notice needs.
LICENCE_DIR = Path(__file__).resolve().parent.parent / "designsystem/src/main/assets/font-licences"


def table_dir(data: bytes) -> dict[str, tuple[int, int]]:
    if data[:4] not in (b"\x00\x01\x00\x00", b"OTTO", b"true", b"ttcf"):
        raise ValueError(f"not a TrueType/OpenType file (magic {data[:4]!r})")
    count = struct.unpack(">H", data[4:6])[0]
    tables: dict[str, tuple[int, int]] = {}
    for i in range(count):
        base = 12 + i * 16
        tag = data[base : base + 4].decode("latin1")
        _, offset, length = struct.unpack(">III", data[base + 4 : base + 16])
        tables[tag] = (offset, length)
    return tables


def names(data: bytes, tables: dict[str, tuple[int, int]]) -> dict[int, str]:
    if "name" not in tables:
        return {}
    offset, _ = tables["name"]
    count, string_offset = struct.unpack(">HH", data[offset + 2 : offset + 6])
    found: dict[int, str] = {}
    for i in range(count):
        record = offset + 6 + i * 12
        platform, _, language, name_id, length, string_off = struct.unpack(
            ">HHHHHH", data[record : record + 12]
        )
        if language not in (0, 0x409) or name_id in found:
            continue
        raw = data[offset + string_offset + string_off : offset + string_offset + string_off + length]
        try:
            found[name_id] = raw.decode("utf-16-be") if platform == 3 else raw.decode("latin1")
        except UnicodeDecodeError:
            continue
    return found


def weight(data: bytes, tables: dict[str, tuple[int, int]]) -> int | None:
    if "OS/2" not in tables:
        return None
    offset, _ = tables["OS/2"]
    return struct.unpack(">H", data[offset + 4 : offset + 6])[0]


def check_file(path: Path, family: str, subfamily: str, expected_weight: int) -> list[str]:
    problems: list[str] = []
    data = path.read_bytes()
    try:
        tables = table_dir(data)
    except ValueError as error:
        return [f"{path.name}: {error}"]

    for tag, (offset, length) in tables.items():
        if offset + length > len(data):
            problems.append(f"{path.name}: table {tag!r} runs past the end of the file")

    found = names(data, tables)
    if found.get(1) != family:
        problems.append(f"{path.name}: family is {found.get(1)!r}, expected {family!r}")
    if found.get(2) != subfamily:
        problems.append(f"{path.name}: subfamily is {found.get(2)!r}, expected {subfamily!r}")

    actual = weight(data, tables)
    if actual is None:
        problems.append(f"{path.name}: missing OS/2 table, so the weight is undefined")
    elif actual != expected_weight:
        problems.append(f"{path.name}: OS/2 weight is {actual}, expected {expected_weight}")

    for required in ("head", "hhea", "maxp", "cmap", "glyf", "name", "OS/2"):
        if required not in tables:
            problems.append(f"{path.name}: missing required table {required!r}")
    return problems


def main() -> int:
    problems: list[str] = []
    if not FONT_DIR.is_dir():
        print(f"font directory not found: {FONT_DIR}", file=sys.stderr)
        return 1

    for name, (family, subfamily, expected_weight) in EXPECTED.items():
        path = FONT_DIR / name
        if not path.is_file():
            problems.append(f"{name}: missing")
            continue
        problems.extend(check_file(path, family, subfamily, expected_weight))

    for licence in LICENCES:
        if not (LICENCE_DIR / licence).is_file():
            problems.append(f"{licence}: licence text missing; the fonts are OFL 1.1")

    for path in FONT_DIR.iterdir():
        if path.is_file() and path.suffix.lower() not in (".ttf", ".otf", ".ttc", ".xml"):
            problems.append(
                f"{path.name}: res/font/ may only contain fonts and font XML; "
                "AAPT fails the build on any other file type"
            )

    if problems:
        print("Font check failed:", file=sys.stderr)
        for line in problems:
            print(f"  - {line}", file=sys.stderr)
        return 1

    print(f"Fonts verified: {len(EXPECTED)} binaries, {len(LICENCES)} licences")
    return 0


if __name__ == "__main__":
    sys.exit(main())
