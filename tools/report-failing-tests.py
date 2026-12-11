#!/usr/bin/env python3
"""Print the message for every failing JUnit case, for CI logs.

Gradle's console output for a failed test is one line — `AssertionError at
File.kt:263` — and that line number is the declaration of the test function
(`fun foo() = runTest {`), not the assertion that failed. The actual message
lives in the JUnit XML, which by default is only visible inside the uploaded
artifact zip. Neither is readable from a CI log, so a red run cannot be
diagnosed without downloading a zip.

This prints the XML that matters. It never fails the build: it is a reporter for
an already-failing run.
"""

from __future__ import annotations

import glob
import sys
import xml.etree.ElementTree as ET

BODY_LINES = 15


def main() -> int:
    total = 0
    for path in sorted(glob.glob("**/build/test-results/**/TEST-*.xml", recursive=True)):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as error:
            print(f"could not parse {path}: {error}")
            continue
        for case in root.iter("testcase"):
            problems = list(case.findall("failure")) + list(case.findall("error"))
            for bad in problems:
                total += 1
                print(f"\n=== {case.get('classname')} > {case.get('name')}")
                message = (bad.get("message") or "").strip()
                if message:
                    print(message)
                body = (bad.text or "").strip().splitlines()
                if body:
                    for line in body[:BODY_LINES]:
                        print(f"    {line.strip()}")
                    if len(body) > BODY_LINES:
                        print(f"    … {len(body) - BODY_LINES} more line(s)")
    print(f"\n{total} failing test(s) reported")
    return 0


if __name__ == "__main__":
    sys.exit(main())
