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
    # `--require-no-skips` makes an assumption failure an error. Used by the live-issuer
    # job, where every test is gated on ACE_ID_LIVE_TESTS and a missing flag turns a green
    # run into a report that proves nothing: JUnit records the assumption failure as a
    # *skipped* case, Gradle exits 0, and the job goes green without touching the network.
    require_no_skips = "--require-no-skips" in sys.argv[1:]
    total = 0
    cases = 0
    skipped: list[str] = []
    for path in sorted(glob.glob("**/build/test-results/**/TEST-*.xml", recursive=True)):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as error:
            print(f"could not parse {path}: {error}")
            continue
        for case in root.iter("testcase"):
            cases += 1
            if case.find("skipped") is not None:
                skipped.append(f"{case.get('classname')} > {case.get('name')}")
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
    if require_no_skips:
        if skipped:
            print(f"\n{len(skipped)} skipped test(s); this job requires every test to run:")
            for name in skipped:
                print(f"  - {name}")
            print("\nA skip here means the live checks did not run (ACE_ID_LIVE_TESTS is not 1, "
                  "or the assumption inside the test failed).")
            return 1
        if cases == 0:
            # No failures and no skips is only convincing if something actually ran: an empty
            # report means the --tests filter matched nothing (a renamed class, for one), and
            # Gradle treats "no tests matched" as success.
            print("\nno test cases were reported for this filter; nothing was verified")
            return 1
        print(f"\n{cases} test case(s) ran, none skipped")
    return 0


if __name__ == "__main__":
    sys.exit(main())
