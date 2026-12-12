#!/usr/bin/env python3
"""Release-configuration and wire-contract checks that need no JVM.

Minification is the one part of the app that behaves differently in release than in every
build anyone tests by hand, and it is invisible until an R8-stripped serializer throws on a
real device. These checks pin the parts of that configuration that can be read as text.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# (rules file, a class prefix that must be protected in it, why it matters)
REQUIRED_RULES = [
    (
        "data/consumer-rules.pro",
        "tab.aid.data.api.**",
        "the account API DTOs are declared in :data, so their serializers must be kept by "
        ":data's own consumer rules rather than by the app module",
    ),
    (
        "app/proguard-rules.pro",
        "android.util.Log",
        "release builds must not emit logs; the Log no-op rules are what enforce it",
    ),
]


def problem_list() -> list[str]:
    problems: list[str] = []

    for relative, needle, why in REQUIRED_RULES:
        path = ROOT / relative
        if not path.exists():
            problems.append(f"{relative} is missing — {why}")
            continue
        text = path.read_text()
        if needle not in text:
            problems.append(f"{relative} does not mention {needle} — {why}")
        # A rules file that is only comments protects nothing. Count the rule lines.
        rules = [
            line for line in text.splitlines()
            if line.strip() and not line.lstrip().startswith("#")
        ]
        if not rules:
            problems.append(f"{relative} contains no rules, only comments — {why}")

    # The release build type must actually run R8, or the rules above are decoration.
    build = (ROOT / "app/build.gradle.kts").read_text()
    if "isMinifyEnabled = true" not in build:
        problems.append("app release does not enable minification, so the kept-rules are unused")
    if "proguardFiles(" not in build:
        problems.append("app release does not reference a proguard rules file")

    # And the debug-only logging dependency must not be an `implementation` of a release
    # surface: it is used behind BuildConfig.VERBOSE_HTTP_LOGS, which is a constant in
    # release, so R8 can drop it — but only if the level is never set unconditionally.
    factory = (ROOT / "data/src/main/kotlin/tab/aid/data/api/ApiFactory.kt")
    if factory.exists():
        text = factory.read_text()
        if re.search(r"HttpLoggingInterceptor\(\)", text) and "if (debug)" not in text:
            problems.append(
                "ApiFactory installs a logging interceptor unconditionally; it must stay "
                "behind the debug flag"
            )
        if "Level.BASIC" in text and "Level.BODY" in text:
            problems.append("ApiFactory logs bodies; account responses are private data")

    return problems


# Parameters the native contract documents for the activity log. Missing one does not fail
# loudly: the request still succeeds, it just pages differently than the server intends,
# which is why this is pinned as text rather than trusted to review.
ACTIVITY_QUERY = ("limit", "page", "cursor")


def pagination_problems() -> list[str]:
    api = ROOT / "data/src/main/kotlin/tab/aid/data/api/AceIdApi.kt"
    if not api.exists():
        return [f"{api.relative_to(ROOT)} is missing"]
    text = api.read_text()
    # Only the activity method's block matters; another call may legitimately use `limit`.
    start = text.find("suspend fun activity(")
    if start == -1:
        return ["AceIdApi has no activity() method"]
    block = text[start:text.find("): Response", start)]
    missing = [name for name in ACTIVITY_QUERY if f'@Query("{name}")' not in block]
    if missing:
        return [
            "AceIdApi.activity() is missing query parameter(s): "
            + ", ".join(missing)
            + " — the contract documents all three (docs/backend-integration.md)"
        ]
    return []


def pagination_progress_problems() -> list[str]:
    """The page counter must advance, and the screen must stop at the depth cap.

    `@Query("page")` being present proves the *request* is well formed, not that the sequence
    it describes moves. Resetting the counter to a constant after every page asks the server
    for page 1 forever: two pages look correct, and only a third reveals it. That is a bug
    this repository shipped, so it is pinned here rather than left to review.
    """
    view_model = ROOT / "app/src/main/kotlin/tab/aid/app/ui/activity/ActivityViewModel.kt"
    if not view_model.exists():
        return [f"{view_model.relative_to(ROOT)} is missing"]
    text = view_model.read_text()

    problems: list[str] = []

    # The successful-page branch of loadMore is the one that decides the next page number.
    load_more = text.find("fun loadMore(")
    if load_more == -1:
        return ["ActivityViewModel has no loadMore()"]
    refresh = text.find("fun refresh(", load_more)
    block = text[load_more : refresh if refresh != -1 else len(text)]
    if not re.search(r"nextPage\s*=\s*\w+\s*\+\s*1", block):
        problems.append(
            "loadMore() does not advance nextPage (expected `nextPage = <requested> + 1`); "
            "a counter reset to a constant re-requests the same page forever"
        )

    # hasMore must respect the cap, or the footer offers pages the app will refuse to ask for.
    has_more = re.search(r"val hasMore[^\n]*\n(?:[^\n]*\n){0,3}", text)
    if not has_more or "MAX_ACTIVITY_PAGE_DEPTH" not in has_more.group(0):
        problems.append(
            "UiState.hasMore does not test MAX_ACTIVITY_PAGE_DEPTH; the screen would offer "
            "pages the app refuses to request"
        )
    return problems


def redirect_rule_agreement_problems() -> list[str]:
    """The Gradle release guard and `AceIdConfig.isUsableRedirect` must accept the same shape.

    They exist in two languages because a Gradle script cannot call Kotlin in `:domain`, and
    two copies of a security-shaped rule drift. This does not re-derive the rule; it asserts
    that both sides still express the same prohibitions, and that the release redirect the
    Gradle guard pins is the one the app is compiled with.
    """
    problems: list[str] = []
    gradle = ROOT / "app/build.gradle.kts"
    kotlin = ROOT / "domain/src/main/kotlin/tab/aid/core/SessionRepository.kt"
    if not gradle.exists() or not kotlin.exists():
        return ["app/build.gradle.kts or SessionRepository.kt is missing"]

    g = gradle.read_text()
    k = kotlin.read_text()

    # Both must reject an https/http scheme and an authority form.
    for label, text in (("app/build.gradle.kts", g), ("AceIdConfig.isUsableRedirect", k)):
        lowered = text.lower()
        if '"https"' not in lowered and "https" not in lowered:
            problems.append(f"{label} does not reject an https redirect")
        if '"//"' not in text:
            problems.append(f"{label} does not reject an authority form (`//`)")

    # The guard must actually run for release, or it is documentation.
    if "preReleaseBuild" not in g:
        problems.append("app/build.gradle.kts registers a release check that no release task depends on")

    # And the redirect it pins must match the one compiled into the manifest.
    pinned = re.search(r'val releaseRedirectUri\s*=\s*"([^"]+)"', g)
    manifest = re.search(r'"ACE_ID_REDIRECT_URI",\s*"\\"([^"\\]+)\\""', g)
    if not pinned:
        problems.append("the release guard does not pin a redirect URI")
    elif manifest and pinned.group(1) != manifest.group(1):
        problems.append(
            f"the release guard checks {pinned.group(1)!r} but the app is compiled with "
            f"{manifest.group(1)!r}"
        )
    return problems


def gradle_script_problems() -> list[str]:
    """Gradle-script mistakes that only a real build would otherwise find.

    The first real CI run failed to configure at all: `settings.gradle.kts` called
    `rootProject.layout`, and in a settings script `rootProject` is the `Settings` object,
    which has no `layout`. Nothing static checked `.gradle.kts` before, so a typo in a build
    script could sit there indefinitely — the static lane parses Kotlin sources, not scripts.
    """
    problems: list[str] = []
    settings = ROOT / "settings.gradle.kts"
    if not settings.exists():
        return ["settings.gradle.kts is missing"]
    text = settings.read_text()
    if re.search(r"rootProject\s*\.\s*layout", text):
        problems.append(
            "settings.gradle.kts uses rootProject.layout, but rootProject there is Settings, "
            "which has no layout — use rootDir or settingsDir"
        )
    # TOML catalog aliases that set `name` alone are rejected outright by Gradle.
    catalog = ROOT / "gradle/libs.versions.toml"
    if catalog.exists():
        for number, line in enumerate(catalog.read_text().splitlines(), start=1):
            if not re.match(r"^[\w-]+\s*=\s*\{", line):
                continue
            if '"module"' in line:
                continue
            has_name = re.search(r'\bname\s*=', line)
            has_group = re.search(r'\bgroup\s*=', line)
            has_version = re.search(r'\bversion\s*[,}]', line) or re.search(r'\bversion\s*=\s*"', line)
            if has_name and not (has_group and has_version):
                alias = line.split("=")[0].strip()
                problems.append(
                    f"gradle/libs.versions.toml:{number}: alias '{alias}' sets name but not "
                    "group+version — Gradle rejects it and the build cannot configure"
                )

    # okhttp and mockwebserver share a group and a binary contract: MockWebServer from one
    # line against OkHttp from another fails at *test runtime* with NoClassDefFoundError,
    # after everything has compiled and the test has started. That is a slow, misleading
    # failure, so the two versions are required to match here.
    if catalog.exists():
        versions = dict(re.findall(r'^(\w+)\s*=\s*"([^"]+)"', catalog.read_text(), re.MULTILINE))
        if versions.get("okhttp") and versions.get("mockwebserver") \
                and versions["okhttp"] != versions["mockwebserver"]:
            problems.append(
                f"gradle/libs.versions.toml: okhttp ({versions['okhttp']}) and mockwebserver "
                f"({versions['mockwebserver']}) must be the same version — a mismatch fails at "
                "test runtime with NoClassDefFoundError, not at compile time"
            )

    # The SDK is an AAR resolved from a flatDir repository; a bare coordinate asks for a
    # .jar that does not exist, and the failure names the coordinate rather than the type.
    for build in ROOT.glob("*/build.gradle.kts"):
        text = build.read_text()
        for match in re.finditer(r"\b(?:api|implementation|compileOnly|runtimeOnly)\(\s*libs\.ace\.id\.sdk\s*\)", text):
            line = text.count("\n", 0, match.start()) + 1
            problems.append(
                f"{build.relative_to(ROOT)}:{line}: libs.ace.id.sdk needs an explicit '@aar' "
                "artifact type; a flatDir AAR is not resolved from a bare coordinate"
            )

    # A task action must not call anything declared in the script that registered it.
    # `doLast { someScriptFunction() }` reads fine and passes on a cold configuration, then
    # fails when the configuration cache entry is replayed: the action is serialised and the
    # script object it closed over is not, so the call arrives at a null receiver
    # ("Cannot invoke Build_gradle.foo because <local5> is null"). The fix is always to
    # resolve the value at configuration time and capture it - which is also what makes the
    # cache entry honest - so this check insists on that shape.
    for script in sorted(ROOT.glob("*/build.gradle.kts")):
        text = script.read_text()
        declared = set(
            re.findall(r"^(?:fun|val|var)\s+(\w+)", text, re.MULTILINE)
        )
        # Task actions are the `doLast { ... }` / `doFirst { ... }` blocks. Scanning to the
        # first closing brace would stop at the first nested lambda, so the body is taken by
        # brace depth instead.
        for marker in re.finditer(r"do(?:Last|First)\s*\{", text):
            depth, index = 1, marker.end()
            while index < len(text) and depth:
                if text[index] == "{":
                    depth += 1
                elif text[index] == "}":
                    depth -= 1
                index += 1
            body = text[marker.end():index]
            for name in declared:
                if re.search(rf"(?<![\w.]){name}\s*(?:\(|\.)", body):
                    problems.append(
                        f"{script.relative_to(ROOT)}: a task action calls the script-level "
                        f"'{name}', which the configuration cache cannot replay (it fails "
                        f"with a null receiver on the second run) — resolve it above the "
                        f"action and capture the value"
                    )

    # A settings script configures projects; it cannot read a project's build directory.
    if re.search(r"rootProject\s*\.\s*(buildDir|tasks|plugins)\b", text):
        problems.append("settings.gradle.kts touches a project-only property on rootProject")
    return problems


def lint_coverage_problems() -> list[str]:
    """Every Gradle module must be named in the CI lint step.

    The first green run still printed "Lint will treat :domain as an external dependency
    and not analyze it": `:domain` is a plain JVM module, and `./gradlew lintDebug` only
    reaches Android modules. A module that is compiled but never analyzed is the quiet
    version of no analysis at all, so the workflow has to name each one - and this check
    keeps the list honest as modules are added.
    """
    problems: list[str] = []
    settings = ROOT / "settings.gradle.kts"
    workflow = ROOT / ".github/workflows/android.yml"
    if not settings.exists() or not workflow.exists():
        return ["settings.gradle.kts or the CI workflow is missing"]
    included = set(re.findall(r'include\(([^)]*)\)', settings.read_text()))
    modules: set[str] = set()
    for group in included:
        modules.update(re.findall(r'":(\w+)"', group))
    if not modules:
        return ["settings.gradle.kts declares no modules"]
    text = workflow.read_text()
    for module in sorted(modules):
        if f":{module}:lint" not in text and f":{module}:lintDebug" not in text:
            problems.append(
                f".github/workflows/android.yml never lints :{module} — add :{module}:lint "
                f"(JVM module) or :{module}:lintDebug (Android module) to the lint step"
            )
    return problems


def main() -> int:
    problems = (
        problem_list()
        + pagination_problems()
        + pagination_progress_problems()
        + redirect_rule_agreement_problems()
        + gradle_script_problems()
        + lint_coverage_problems()
    )
    if problems:
        print("release configuration: %d problem(s)" % len(problems))
        for line in problems:
            print(f"  - {line}")
        return 1
    print("release configuration and activity paging               ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
