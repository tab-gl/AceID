#!/usr/bin/env python3
"""Static checks that would otherwise need a compiler.

This sandbox (and a fast CI lane) has no JDK, so the checks below stand in for the
parts of `kotlinc` that catch the mistakes a large automated refactor actually makes:

1. **Structure** — braces and parentheses balance, honouring strings, character
   literals and both comment forms.
2. **Design-system imports** — every `import tab.aid.design.X` names something the
   module declares, and every design symbol a file uses is either imported or declared
   in that file. A rename that misses a call site is caught here.
3. **Named arguments** — for every `Ace…(` call, each named argument exists in the
   callee's parameter list. This is what catches a component whose signature changed
   while its callers did not.
4. **No fully-qualified design references** — `tab.aid.design.AceCard(...)` inline
   means an import was forgotten; imports are the house style.

It is not a type checker and does not pretend to be one. Exit code is non-zero on the
first category that finds anything, with every finding printed.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DESIGN = ROOT / "designsystem/src/main/kotlin/tab/aid/design"
SCAN_DIRS = ("app/src", "designsystem/src", "data/src", "domain/src")


# --- lexical helpers ---------------------------------------------------------------


def strip_comments(source: str) -> str:
    out = []
    i, n = 0, len(source)
    while i < n:
        if source.startswith("//", i):
            i = source.find("\n", i)
            if i < 0:
                break
            continue
        if source.startswith("/*", i):
            end = source.find("*/", i + 2)
            i = n if end < 0 else end + 2
            continue
        out.append(source[i])
        i += 1
    return "".join(out)


def balanced(source: str) -> str | None:
    """None when balanced, otherwise a description of the first problem."""
    i, n = 0, len(source)
    braces = parens = 0
    line = 1
    while i < n:
        c = source[i]
        if c == "\n":
            line += 1
        elif source.startswith("//", i):
            end = source.find("\n", i)
            i = n if end < 0 else end
            continue
        elif source.startswith("/*", i):
            end = source.find("*/", i + 2)
            segment = source[i : n if end < 0 else end]
            line += segment.count("\n")
            i = n if end < 0 else end + 2
            continue
        elif source.startswith('"""', i):
            end = source.find('"""', i + 3)
            segment = source[i : n if end < 0 else end]
            line += segment.count("\n")
            i = n if end < 0 else end + 3
            continue
        elif c in "\"'":
            quote = c
            i += 1
            while i < n:
                if source[i] == "\\":
                    i += 2
                    continue
                if source[i] == quote:
                    break
                i += 1
        elif c == "{":
            braces += 1
        elif c == "}":
            braces -= 1
            if braces < 0:
                return f"extra '}}' on line {line}"
        elif c == "(":
            parens += 1
        elif c == ")":
            parens -= 1
            if parens < 0:
                return f"extra ')' on line {line}"
        i += 1
    if braces:
        return f"{braces} unclosed '{{'"
    if parens:
        return f"{parens} unclosed '('"
    return None


def paren_end(source: str, open_index: int) -> int:
    """Index just past the ')' matching the '(' at `open_index`, or -1."""
    depth, k, n = 0, open_index, len(source)
    while k < n:
        c = source[k]
        if c == "\\":
            k += 2
            continue
        if c == '"':
            k += 1
            while k < n:
                if source[k] == "\\":
                    k += 2
                    continue
                if source[k] == '"':
                    k += 1
                    break
                k += 1
            continue
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return k + 1
        k += 1
    return -1


def split_top_level(body: str) -> list[str]:
    parts, current, depth, k = [], "", 0, 0
    while k < len(body):
        c = body[k]
        if c == '"':
            m = k + 1
            while m < len(body):
                if body[m] == "\\":
                    m += 2
                    continue
                if body[m] == '"':
                    m += 1
                    break
                m += 1
            current += body[k:m]
            k = m
            continue
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        if c == "," and depth == 0:
            parts.append(current)
            current = ""
            k += 1
            continue
        current += c
        k += 1
    parts.append(current)
    return [p.strip() for p in parts if p.strip()]


def parameter_names(source: str, signature_start: int) -> set[str]:
    open_index = source.index("(", signature_start)
    end = paren_end(source, open_index)
    if end < 0:
        return set()
    names = set()
    # A KDoc comment between parameters can contain a comma. split_top_level does not know
    # about comments, so it would split the comment itself — strip them from the whole
    # parameter region *before* splitting, or every name after the comment is lost.
    region = source[open_index + 1 : end - 1]
    region = re.sub(r"/\*[\s\S]*?\*/", " ", region)
    region = re.sub(r"//[^\n]*", " ", region)
    for part in split_top_level(region):
        part = re.sub(r"^(@\w+(\([^)]*\))?\s*)+", "", part).strip()
        if ":" in part:
            names.add(part.split(":", 1)[0].strip())
    return names


def kotlin_files() -> list[Path]:
    files: list[Path] = []
    for directory in SCAN_DIRS:
        files.extend(p for p in (ROOT / directory).rglob("*.kt"))
    return sorted(files)


# --- checks ------------------------------------------------------------------------


def check_structure(files: list[Path]) -> list[str]:
    return [f"{p.relative_to(ROOT)}: {problem}" for p in files if (problem := balanced(p.read_text()))]


def design_signatures() -> dict[str, set[str]]:
    signatures: dict[str, set[str]] = {}
    for path in DESIGN.glob("*.kt"):
        source = path.read_text()
        for match in re.finditer(r"\bfun (?:<[^>]+>\s*)?(\w+)\s*\(", source):
            signatures[match.group(1)] = parameter_names(source, match.start())
    return signatures


def design_declarations() -> dict[str, str]:
    """Public symbol -> the package it lives in, for the design module."""
    declared: dict[str, str] = {}
    package = "tab.aid.design"
    for path in DESIGN.glob("*.kt"):
        source = path.read_text()
        found = re.search(r"^package\s+([\w.]+)", source, re.M)
        if found:
            package = found.group(1)
        names = set(
            re.findall(
                r"^(?:@Composable\n)?(?:fun|(?:<[^>]+>\s*)?val|object|class|data class|enum class|interface)\s+(?:<[^>]+>\s*)?([A-Z]\w+)",
                source,
                re.M,
            )
        )
        names |= set(re.findall(r"^\s{4}([A-Z]\w*)[\(,]", source, re.M))  # enum entries
        # Lowercase top-level functions and extension functions are public API too: the
        # glass helpers are named by convention (rememberAceGlassBackdrop, aceGlassSource),
        # not by the Ace* prefix.
        names |= set(re.findall(r"^fun\s+(?:<[^>]+>\s*)?([a-z]\w+)\s*\(", source, re.M))
        names |= set(re.findall(r"^fun\s+[\w.<>]+\.(\w+)\s*\(", source, re.M))
        for name in names:
            declared.setdefault(name, package)
    return declared


def check_design_imports(files: list[Path], declared: dict[str, str]) -> list[str]:
    problems: list[str] = []
    for path in files:
        source = path.read_text()
        package_match = re.search(r"^package\s+([\w.]+)", source, re.M)
        package = package_match.group(1) if package_match else ""
        imported = set()
        for match in re.finditer(r"^import\s+([\w.]+)$", source, re.M):
            full = match.group(1)
            simple = full.rsplit(".", 1)[-1]
            imported.add(simple)
            if full.startswith("tab.aid.design.") and simple not in declared:
                problems.append(f"{path.relative_to(ROOT)}: import {full} does not exist")
        local = set(
            re.findall(
                r"^(?:@Composable\n)?(?:private |internal )?(?:fun|val|object|class|data class|enum class|interface)\s+([A-Z]\w+)",
                source,
                re.M,
            )
        )
        body = strip_comments(re.sub(r"^import .*$", "", source, flags=re.M))
        for used in sorted(set(re.findall(r"(?<![\w.])(Ace[A-Z]\w+)", body))):
            if used not in declared or used in imported or used in local:
                continue
            # Same package (or a child of it): no import needed in Kotlin.
            if package and declared[used] == package:
                continue
            problems.append(f"{path.relative_to(ROOT)}: uses {used} without importing it")
    return sorted(set(problems))


def app_signatures() -> dict[str, set[str]]:
    """Composable parameters declared in :app, keyed by function name.

    The design-module version of this check covers `Ace*` calls only. The screen
    composables are not in that namespace, so renaming a `UiState` field — or adding one —
    goes unchecked at every call site in the app, which is precisely the kind of edit that
    looks right and does not compile.
    """
    signatures: dict[str, set[str]] = {}
    for path in kotlin_files():
        if "/app/src/main/" not in path.as_posix() or path.name == "Previews.kt":
            continue
        source = path.read_text()
        for match in re.finditer(r"\bfun (?:<[^>]+>\s*)?(\w+)\s*\(", source):
            params = parameter_names(source, match.start())
            if params:
                signatures.setdefault(match.group(1), set()).update(params)
    return signatures


def check_named_arguments(
    files: list[Path],
    signatures: dict[str, set[str]],
    app: dict[str, set[str]] | None = None,
) -> list[str]:
    problems: list[str] = []
    for path in files:
        source = path.read_text()
        for match in re.finditer(r"(?<![\w.])(Ace[A-Z]\w*)\(", source):
            name = match.group(1)
            if name not in signatures:
                continue
            open_index = source.index("(", match.start())
            end = paren_end(source, open_index)
            if end < 0:
                continue
            supplied = set()
            for argument in split_top_level(source[open_index + 1 : end - 1]):
                named = re.match(r"^(\w+)\s*=", argument)
                if named:
                    supplied.add(named.group(1))
            unknown = supplied - signatures[name]
            if unknown:
                line = source.count("\n", 0, match.start()) + 1
                problems.append(
                    f"{path.relative_to(ROOT)}:{line}: {name} has no parameter {', '.join(sorted(unknown))}"
                )
    if app:
        problems += check_app_named_arguments(files, app)
    return problems


def check_app_named_arguments(files: list[Path], signatures: dict[str, set[str]]) -> list[str]:
    """Named arguments at :app composable call sites must be declared parameters.

    Only call sites in :app itself and only names that the file does not define locally are
    considered; `Path(...)`-style calls from other libraries share names with our composables
    and are not worth chasing.
    """
    problems: list[str] = []
    for path in files:
        if "/app/src/" not in path.as_posix():
            continue
        source = path.read_text()
        for match in re.finditer(r"(?<![\w.])([a-z]\w*)\(", source):
            name = match.group(1)
            if name not in signatures:
                continue
            open_index = source.index("(", match.start())
            end = paren_end(source, open_index)
            if end < 0:
                continue
            supplied = set()
            for argument in split_top_level(source[open_index + 1 : end - 1]):
                named = re.match(r"^(\w+)\s*=", argument)
                if named:
                    supplied.add(named.group(1))
            unknown = supplied - signatures[name]
            if unknown:
                line = source.count("\n", 0, match.start()) + 1
                problems.append(
                    f"{path.relative_to(ROOT)}:{line}: {name}() has no parameter "
                    f"{', '.join(sorted(unknown))}"
                )
    return problems


def strip_val(names: set[str]) -> set[str]:
    """`val issuer` -> `issuer`; a constructor property is spelled with `val`."""
    return {re.sub(r"^(?:private |internal |public )?val\s+", "", n) for n in names}


def state_properties(files: list[Path]) -> dict[str, set[str]]:
    """Property names of every `data class` in :app and :domain, by class name."""
    properties: dict[str, set[str]] = {}
    for path in files:
        source = path.read_text()
        for match in re.finditer(r"\bdata class (\w+)\s*\(", source):
            properties.setdefault(match.group(1), set()).update(
                strip_val(parameter_names(source, match.start()))
            )
    return properties


def local_types(source: str, properties: dict[str, set[str]]) -> dict[str, str]:
    """Variable and parameter names this file gives a state class, by declaration."""
    types: dict[str, str] = {}
    for match in re.finditer(
        r"\b(?:val|var)\s+(\w+)\s*(?::\s*[\w.]+)?\s*=\s*(?:[\w.]+\.)?(\w+)\s*\(",
        source,
    ):
        if match.group(2) in properties:
            types[match.group(1)] = match.group(2)
    for match in re.finditer(r"\b(\w+)\s*:\s*(?:[\w.]+\.)?(\w+)\s*[,)=]", source):
        if match.group(2) in properties:
            types.setdefault(match.group(1), match.group(2))
    return types


# Receivers that hold a state without declaring which one: `viewModel.state.value`,
# `_state`, a `state` parameter. Checked against the union of all state properties.
STATE_RECEIVER = re.compile(r"(?:^|\.)(state|_state|value|\w*State)$")


def check_state_construction(files: list[Path], properties: dict[str, set[str]]) -> list[str]:
    """`UiState(...)` and `.copy(...)` may only set properties the class declares.

    This is the check the rename needed. Renaming a `UiState` field is a compile error at
    every `copy()` site in the app and its previews, and nothing else looked: the
    design-module check sees only `Ace*` composables, and the app-composable check sees only
    direct named arguments. `state = loaded.copy(serviceError = …)` is neither.

    A `.copy(` receiver that cannot be tied to one of our classes is skipped, not guessed at:
    `TextStyle.copy(fontSize = …)` is a copy of something that is not state, and treating it
    as one would produce a check nobody could keep green.
    """
    problems: list[str] = []
    known = set().union(*properties.values()) if properties else set()
    for path in files:
        # Tests are included deliberately: a state rename breaks `HomeViewModel.UiState(…)`
        # and `viewModel.state.value.copy(…)` in the test suite first, and a stale field there
        # is a compile error the static gates would otherwise call green.
        if "/app/src/" not in path.as_posix():
            continue
        source = path.read_text()
        types = local_types(source, properties)

        # `UiState(` and `HomeViewModel.UiState(` are both constructions; only a qualified
        # name is common in tests and previews, which is where a stale field usually shows up.
        for match in re.finditer(r"(?<![\w.])(?:[A-Z]\w*\.)*([A-Z]\w*)\(", source):
            name = match.group(1)
            if name not in properties:
                continue
            open_index = source.index("(", match.start())
            end = paren_end(source, open_index)
            if end < 0:
                continue
            for argument in split_top_level(source[open_index + 1 : end - 1]):
                named = re.match(r"^(\w+)\s*=", argument)
                if named and named.group(1) not in properties[name]:
                    line = source.count("\n", 0, match.start()) + 1
                    problems.append(
                        f"{path.relative_to(ROOT)}:{line}: {name}(…) sets "
                        f"\"{named.group(1)}\", which {name} does not declare"
                    )

        # `fun UiState.afterFailure(…) = copy(…)` — a bare copy inside an extension on the
        # state is a copy of that state, and this is where the view models actually do their
        # field mapping.
        extensions = [
            (m.start(), m.group(1))
            for m in re.finditer(r"\bfun\s+([A-Z]\w*)\s*\.\s*\w+\s*\(", source)
        ]

        for match in re.finditer(r"([\w.]+)\.copy\(|(?<![\w.])(copy)\(", source):
            receiver = match.group(1) or "this"
            if not match.group(1):
                owner = [t for at, t in extensions if at < match.start()]
                if not owner or owner[-1] not in properties:
                    continue
                allowed = properties[owner[-1]]
            else:
                last = receiver.rsplit(".", 1)[-1]
                if last in types:
                    allowed = properties[types[last]]
                elif STATE_RECEIVER.search(last):
                    allowed = known
                else:
                    continue
            open_index = source.index("(", match.start())
            end = paren_end(source, open_index)
            if end < 0:
                continue
            for argument in split_top_level(source[open_index + 1 : end - 1]):
                named = re.match(r"^(\w+)\s*=", argument)
                if named and named.group(1) not in allowed:
                    line = source.count("\n", 0, match.start()) + 1
                    problems.append(
                        f"{path.relative_to(ROOT)}:{line}: {receiver}.copy(…) sets "
                        f"\"{named.group(1)}\", which no state class declares"
                    )
    return problems


TEST_LIFECYCLE = ("@Test", "@Before", "@After", "@Ignore", "@BeforeClass", "@AfterClass")


def check_test_annotations(files: list[Path]) -> list[str]:
    """Every test body must be reachable: a helper `fun` at class level with no
    annotation silently never runs, and JUnit reports the suite as green."""
    problems: list[str] = []
    for path in files:
        if "/test/" not in path.as_posix():
            continue
        lines = path.read_text().splitlines()
        for index, line in enumerate(lines):
            match = re.match(r"^ {4}(?:private )?fun (\w+)\(", line)
            if not match:
                continue
            above = [l.strip() for l in lines[max(0, index - 3) : index] if l.strip()]
            if any(a.startswith(TEST_LIFECYCLE) for a in above):
                continue
            if re.match(r"^ {4}private fun", line):
                continue  # a private helper is fine
            problems.append(
                f"{path.relative_to(ROOT)}:{index + 1}: test body {match.group(1)} has no @Test"
            )
    return problems


def check_qualified_design_calls(files: list[Path]) -> list[str]:
    """Inline `tab.aid.design.X` in code (not in `import` lines) means a missing import."""
    problems: list[str] = []
    for path in files:
        source = path.read_text()
        code = re.sub(r"^import .*$", "", source, flags=re.M)
        for match in re.finditer(r"tab\.aid\.design\.Ace[A-Z]\w*", strip_comments(code)):
            line = source.count("\n", 0, match.start()) + 1
            problems.append(f"{path.relative_to(ROOT)}:{line}: qualified design reference {match.group(0)}")
    return problems


# Screens that still carry their own copy. Every entry would be debt with a reason; the
# list only shrinks, and an entry that no longer matches is removed rather than left to
# rot. It is empty: every screen's copy now lives in res/values/strings.xml. Adding an
# entry is therefore a decision to regress, not a footnote.
NOT_YET_EXTRACTED: set[str] = set()

# Files that are correct with inline copy: preview fixtures (sample data, never shown in
# the app), and the view models, whose message strings are asserted by tests as values.
EXEMPT_FROM_STRINGS = {"Previews.kt"}

INLINE_TEXT = re.compile(
    r"(?:\btext|\btitle|\bbody|\bsupporting|\bplaceholder|\beyebrow)\s*=\s*\"[^\"]{4,}\""
)


TEMPLATE = re.compile(r"\$\{[^}]*\}|\$\w+")


def _is_translatable(literal: str) -> bool:
    """True when the literal contains words a translator would translate.

    `text = "+${application.scopes.size - 3}"` is a numeral badge and
    `text = "@${account.username}"` is a handle prefix: both are formatting, not copy,
    and extracting them would ask a translator to translate an arithmetic expression.
    A template is translatable only when prose surrounds it.
    """
    content = literal.split("=", 1)[1].strip().strip('"')
    without_templates = TEMPLATE.sub("", content)
    return bool(re.search(r"[A-Za-z]{2,}", without_templates))


# Domain value classes whose members are referenced from the UI. Their declared
# properties, read from the source, are the only ones a `.` access may name.
DOMAIN_MODELS = ROOT / "domain/src/main/kotlin/tab/aid/core"


def model_members() -> dict[str, set[str]]:
    """Declared property names per `data class` in the domain module.

    A model gains members from two places, and both are read here: constructor
    parameters (`val name: String`) and computed properties (`val displayName: String
    get() = ...`). The class body is bounded at the next class declaration in the same
    file, because several models share a file and an unbounded scan would credit one
    class with its neighbour's fields — which would make the check below pass on a
    member that does not exist.

    Deliberately narrow: only `data class`, only the domain module, only properties. A
    wider net would start guessing at types, and a checker that guesses is worse than one
    that abstains.
    """
    models: dict[str, set[str]] = {}
    for path in sorted(DOMAIN_MODELS.rglob("*.kt")):
        text = path.read_text()
        starts = [m for m in re.finditer(r"^(?:data )?class (\w+)", text, flags=re.M)]
        for position, match in enumerate(starts):
            name = match.group(1)
            end_index = starts[position + 1].start() if position + 1 < len(starts) else len(text)
            body = text[match.end():end_index]
            members = set(re.findall(r"^ {4}(?:override )?(?:val|var) (\w+)", body, flags=re.M))
            # Constructor parameters carry no indentation of four spaces in this codebase,
            # so they are matched against the primary constructor parentheses instead.
            constructor = re.match(r"[^)]*?\(", body, flags=re.S)
            if constructor:
                depth, cursor = 1, constructor.end()
                while depth > 0 and cursor < len(body):
                    depth += {"(": 1, ")": -1}.get(body[cursor], 0)
                    cursor += 1
                parameters = body[constructor.end():cursor]
                members.update(re.findall(r"\b(?:val|var) (\w+)", parameters))
            if members:
                models[name] = members
    return models


# Collections whose element model is known from the name alone. Deliberately short: a
# longer list would be guessing, and a wrong mapping invents failures.
COLLECTION_ELEMENTS = {
    "applications": "ConnectedApp",
    "app": "ConnectedApp",
    "devices": "AccountDevice",
    "device": "AccountDevice",
    "grants": "ConnectedApp",
    "grant": "ConnectedApp",
    "entries": "ActivityEntry",
    "entry": "ActivityEntry",
}


def check_model_members(files: list[Path]) -> list[str]:
    """A receiver bound to a domain model may only name members that model declares.

    Scoped to what can be resolved without a type checker: a lambda parameter bound from a
    collection named in COLLECTION_ELEMENTS, checked for the extent of that lambda. That
    covers the shape the bug had — `applications.take(3).forEachIndexed { _, app -> … }`
    reading `app.description` after `ConnectedApp` replaced a class that had one — and
    stays silent wherever the receiver's type cannot be established, because a checker
    that guesses invents failures and gets switched off.
    """
    models = model_members()
    if not models:
        return []
    problems: list[str] = []
    binder = re.compile(
        r"(\w+)[\w.()\s]*\.forEach(?:Indexed)?\s*\{\s*([\w, ]+?)\s*->"
    )
    # The other common binding: a composable's parameter typed as the model, whose body is
    # checked for the extent of its own braces.
    typed_parameter = re.compile(r"^private fun \w+\(\s*(\w+)\s*:\s*(ConnectedApp|AccountDevice|ActivityEntry)\b")
    for path in files:
        if "/app/src/main/" not in path.as_posix():
            continue
        lines = path.read_text().splitlines()
        for index, line in enumerate(lines):
            typed = typed_parameter.search(line)
            if typed:
                parameter, model = typed.group(1), typed.group(2)
                if model not in models:
                    continue
                declared = models[model]
                depth, body, cursor = 1, [], index + 1
                while depth > 0 and cursor < len(lines):
                    body.append(lines[cursor])
                    depth += lines[cursor].count("{") - lines[cursor].count("}")
                    cursor += 1
                for offset, text in enumerate(body):
                    for member in re.findall(r"\b" + re.escape(parameter) + r"\.(\w+)", text):
                        if member in {"size", "isEmpty", "isNotEmpty", "toInt"}:
                            continue
                        if member not in declared:
                            problems.append(
                                f"{path.name}:{index + offset + 2}: {model} has no member "
                                f"'{member}' (declared: {', '.join(sorted(declared))})"
                            )
            bind = binder.search(line)
            if not bind:
                continue
            model = COLLECTION_ELEMENTS.get(bind.group(1))
            if model is None or model not in models:
                continue
            declared = models[model]
            parameters = [p.strip() for p in bind.group(2).split(",")]
            # Walk the lambda: from the binding line until its closing brace, counting
            # braces so a nested call or a string literal cannot end it early.
            depth = line.count("{") - line.count("}")
            body = [line]
            cursor = index + 1
            while depth > 0 and cursor < len(lines):
                body.append(lines[cursor])
                depth += lines[cursor].count("{") - lines[cursor].count("}")
                cursor += 1
            for offset, text in enumerate(body):
                for parameter in parameters:
                    for member in re.findall(r"\b" + re.escape(parameter) + r"\.(\w+)", text):
                        if member in {"size", "isEmpty", "isNotEmpty", "map", "filter", "take", "first", "toInt"}:
                            continue
                        if member not in declared:
                            problems.append(
                                f"{path.name}:{index + offset + 1}: {model} has no member "
                                f"'{member}' (declared: {', '.join(sorted(declared))})"
                            )
    return problems


STRINGS_XML = ROOT / "app/src/main/res/values/strings.xml"


# Copy that reaches the user from outside a composable. View models cannot call
# `stringResource`, so their only options are a literal (untranslated) or a FailureKind the
# screen resolves. Every one of these used to be a literal, and the extraction check above
# never saw them because it only reads `text = "…"` arguments.
USER_FACING_EVENT = re.compile(
    r"(?:tryEmit|notify)\(\s*\"|=\s*\"[A-Z][^\"]{9,}\"\s*$"
)

# A view model may emit text that is not copy when it is forwarding someone else's words:
# a server message, a configuration instruction, or a value another layer already decided.
EVENT_FILE_EXEMPT_MARKER = "// failure-ok:"


def check_event_copy(files: list[Path]) -> list[str]:
    """A view model must not put English copy into an event stream.

    The screen resolves `FailureKind` into strings; a view model that emits a sentence has
    no resource context and no language, so its text is English forever. This is the gap
    the screen-level check left open: it reads `Text(...)` arguments, and these strings
    never pass through a `Text`.
    """
    problems: list[str] = []
    for path in files:
        if "/app/src/main/" not in path.as_posix():
            continue
        lines = path.read_text().splitlines()
        for index, line in enumerate(lines, start=1):
            stripped = line.strip()
            if stripped.startswith(("*", "//", "/*")):
                continue
            if EVENT_FILE_EXEMPT_MARKER in line:
                continue
            match = USER_FACING_EVENT.search(line)
            if not match:
                continue
            problems.append(
                f"{path.name}:{index}: user-facing text built outside a composable "
                f"({stripped[:60]}…) — emit a FailureKind and let the screen resolve it"
            )
    return problems


# A view-model state field that carries a failure must carry a kind, not the failure's
# English message. The screen words it; see app/ui/FailureCopy.kt.
# `error = x.message`, `detail = ...?.message`, `error = it.message ?: ""` — the assignment
# of a `.message` to a name that suggests it is shown. Deliberately broad, because the
# narrow form missed the case that motivated it.
STATE_MESSAGE = re.compile(
    r"\b(?:\w*[Ee]rror\w*|\w*[Dd]etail\w*|\w*[Mm]essage\w*)\s*=\s*[^=\n]*\.message\b"
)


def check_state_copy(files: list[Path]) -> list[str]:
    """A state must not hold a failure's message string.

    This is the third way copy reached a user from outside a composable, after screen
    arguments and event streams: `error = failure.message` in a `UiState`, rendered by a
    screen. It looks like plumbing and behaves like translator debt — the string is fixed at
    construction, in English, in a module with no resources.
    """
    problems: list[str] = []
    for path in files:
        if "/app/src/main/" not in path.as_posix() or "ViewModel" not in path.name:
            continue
        for index, line in enumerate(path.read_text().splitlines(), start=1):
            if line.strip().startswith(("*", "//")):
                continue
            if STATE_MESSAGE.search(line):
                problems.append(
                    f"{path.name}:{index}: state carries a failure message "
                    f"({line.strip()[:60]}…) — carry FailureKind and let the screen word it"
                )
    return problems


# A literal that reads like a sentence: starts with a capital and is long enough not to be a
# token like "Bearer" or a name like "Ace ID". The floor is deliberately low — at {10,} this
# check passed on "Active now", the literal it was written to catch, which is exactly the kind
# of false green a backstop must not produce.
SENTENCE_LITERAL = re.compile(r'"([A-Z][a-z][^"]{6,})"')


def check_sentence_literals(files: list[Path]) -> list[str]:
    """No user-facing sentence is written as a Kotlin literal in :app's composables.

    This is the backstop under the three targeted checks (screen arguments, event copy,
    state copy). Those know where copy usually hides; a sentence literal does not have to
    hide anywhere in particular. `// failure-ok:` is accepted only for the one sentinel that
    mirrors a :domain default.
    """
    problems: list[str] = []
    for path in files:
        if "/app/src/main/" not in path.as_posix() or path.name == "Previews.kt":
            continue
        for index, line in enumerate(path.read_text().splitlines(), start=1):
            stripped = line.strip()
            if stripped.startswith(("*", "//", "/*", "@", "import", "package")):
                continue
            if "failure-ok:" in line:  # the sentinel mirroring :domain's default, see FailureCopy
                continue
            # Keyword arguments are the other place copy sits: `label = "Search"` is too
            # short for the sentence pattern but is just as untranslatable.
            for literal in re.findall(
                r"\b(?:contentDescription|label|placeholder|title|text|description)\s*=\s*"
                r"\"([^\"$]{3,})\"",
                line,
            ):
                problems.append(
                    f"{path.name}:{index}: copy in an argument \"{literal[:50]}\" — "
                    "use stringResource(R.string.…)"
                )
            for literal in SENTENCE_LITERAL.findall(line):
                problems.append(
                    f"{path.name}:{index}: sentence literal \"{literal[:50]}\" — "
                    "move it to res/values/strings.xml"
                )
    return problems


# Compose's physical-direction modifiers. With `supportsRtl="true"` these mirror wrongly: a
# card padded 16dp on the left keeps that padding on the left when the layout flips, so the
# text and the padding end up on opposite sides. Compose has no `.paddingLeft`; the hazards are
# these three and absolute alignment.
PHYSICAL_DIRECTION = re.compile(
    r"\b(?:padding|offset|absoluteOffset|absolutePadding)?\(?\s*(?:left|right)\s*="
    r"|\b(?:padding|offset)(?:Left|Right)\b"
    r"|Alignment\.(?:TopLeft|TopRight|BottomLeft|BottomRight|CenterLeft|CenterRight)"
    r"|\bAbsoluteAlignment\b"
    r"|\bTextAlign\.(?:Left|Right)\b"
)


def check_rtl_safety(files: list[Path]) -> list[str]:
    """Layouts must use start/end, not left/right, because `supportsRtl` is true.

    The manifest declares RTL support, so a physical-direction modifier is a layout that will
    be mirrored incorrectly the first time an RTL locale ships. No RTL locale ships yet, which
    is exactly why this is cheap to enforce now and expensive to find later.
    """
    problems: list[str] = []
    for path in files:
        if "/app/src/main/" not in path.as_posix() and "/designsystem/src/main/" not in path.as_posix():
            continue
        for index, line in enumerate(path.read_text().splitlines(), start=1):
            stripped = line.strip()
            if stripped.startswith(("*", "//", "/*")):
                continue
            match = PHYSICAL_DIRECTION.search(line)
            if match:
                problems.append(
                    f"{path.name}:{index}: physical direction '{match.group(0)}' — use "
                    "start/end so the layout mirrors under RTL"
                )
    return problems


def check_dead_flows(files: list[Path]) -> list[str]:
    """A published Flow that nothing collects is dead code, and this one carried copy.

    `sessionNotices` was declared, emitted into from three places and collected nowhere: the
    user was never told that a callback had been rejected or a restore had failed. A dead
    flow is invisible to review because it looks like plumbing, so it is checked structurally.
    Applies to public `Flow`-typed properties in :data and :domain.
    """
    sources = {p: p.read_text() for p in files if "/app/src/main/" in p.as_posix()}
    app_text = "\n".join(sources.values())
    problems: list[str] = []
    for path in files:
        if "/data/src/main/" not in path.as_posix() and "/domain/src/main/" not in path.as_posix():
            continue
        for index, line in enumerate(path.read_text().splitlines(), start=1):
            match = re.search(r"^\s*(?:override\s+)?val (\w+)\s*:\s*Flow<", line)
            if not match:
                continue
            name = match.group(1)
            if name not in app_text:
                problems.append(
                    f"{path.name}:{index}: Flow \"{name}\" is never collected by the app — "
                    "either collect it or delete it"
                )
    return problems


# Compose members that are extension properties, so a use without its import is a
# compile error phrased as something else entirely. `letterSpacing = (-0.02).em` without
# `import androidx.compose.ui.unit.em` reports "Function invocation 'em()' expected";
# `role = Role.Button` inside semantics without `androidx.compose.ui.semantics.role`
# reports "Unresolved reference 'role'". Neither message mentions the import.
UNIT_MEMBERS = {
    "em": "androidx.compose.ui.unit.em",
    "sp": "androidx.compose.ui.unit.sp",
    "dp": "androidx.compose.ui.unit.dp",
    "rem": "androidx.compose.ui.unit.em",
}
SEMANTICS_MEMBERS = {
    "role": "androidx.compose.ui.semantics.role",
    "heading": "androidx.compose.ui.semantics.heading",
    "testTag": "androidx.compose.ui.platform.testTag",
    "disabled": "androidx.compose.ui.semantics.disabled",
    "liveRegion": "androidx.compose.ui.semantics.liveRegion",
    "traversalIndex": "androidx.compose.ui.semantics.traversalIndex",
}

# kotlinx.serialization's JSON accessors are extension properties too. Without the import
# the compiler complains about the *receiver* being wrong ("None of the following
# candidates is applicable because of a receiver type mismatch") or about a type
# parameter it cannot infer — never about a missing import.
JSON_MEMBERS = {
    "jsonPrimitive": "kotlinx.serialization.json.jsonPrimitive",
    "booleanOrNull": "kotlinx.serialization.json.booleanOrNull",
    "contentOrNull": "kotlinx.serialization.json.contentOrNull",
    "intOrNull": "kotlinx.serialization.json.intOrNull",
    "longOrNull": "kotlinx.serialization.json.longOrNull",
    "doubleOrNull": "kotlinx.serialization.json.doubleOrNull",
    "jsonObject": "kotlinx.serialization.json.jsonObject",
    "jsonArray": "kotlinx.serialization.json.jsonArray",
}

# DpRect's components are extension properties on the ui.unit package. `getUnclippedBoundsInRoot`
# and friends return a DpRect, so `.height` on the result needs `androidx.compose.ui.unit.height`.
# Only checked in a file that actually uses those assertions: a bare `.height` could equally be
# a local variable, and a check that guesses would be switched off after its first false alarm.
DPRECT_MEMBERS = ("height", "width", "left", "top", "right", "bottom")
DPRECT_RECEIVERS = ("getUnclippedBoundsInRoot", "getBoundsInRoot", "getUnclippedBoundsInWindow")

# Annotations live in the kotlin package, so these need no import.
AUTO_IMPORTED_ANNOTATIONS = {
    "Deprecated", "Suppress", "SuppressWarnings", "Override", "JvmStatic", "JvmField",
    "JvmName", "JvmOverloads", "JvmInline", "Volatile", "Synchronized", "Throws",
    "DslMarker", "OptIn", "RequiresOptIn", "Target", "Retention", "Repeatable",
    "MustBeDocumented", "PublishedApi", "UnsafeVariance", "ExtensionFunctionType",
    "ParameterName", "ReplaceWith", "ExperimentalStdlibApi", "OptIn",
}


def check_annotation_imports(files: list[Path]) -> list[str]:
    """A used annotation needs its import; without one Kotlin may bind an internal symbol.

    `@Serializable` with no import is the case that happened: an internal typealias of
    the same name exists in kotlinx.serialization, so the compiler says
    "Cannot access 'typealias Serializable = Serializable': it is internal in file"
    instead of "unresolved reference", which sends you looking for the wrong problem.
    """
    problems: list[str] = []
    for path in files:
        source = strip_comments(path.read_text())
        imports = set(re.findall(r"^import\s+([\w.]+)", source, re.MULTILINE))
        imported_names = {name.rsplit(".", 1)[-1] for name in imports}
        declared = set(re.findall(r"(?:annotation\s+class|class|object|interface)\s+(\w+)", source))
        seen: set[str] = set()
        # `@get:Rule` names a use-site target, not an annotation; `@retrofit2.http.Header`
        # is already fully qualified. Both are correct without an import, so the pattern
        # only matches a bare name with no label colon and no dots.
        for match in re.finditer(r"^\s*@(\w+)(?![\w.:])", source, re.MULTILINE):
            name = match.group(1)
            if name in seen or name in imported_names or name in declared:
                continue
            if name in AUTO_IMPORTED_ANNOTATIONS or name.startswith("Jvm"):
                continue
            seen.add(name)
            line = source.count("\n", 0, match.start()) + 1
            problems.append(
                f"{path.relative_to(ROOT)}:{line}: uses @{name} but does not import it; "
                "an unimported annotation can bind a same-named internal symbol"
            )
    return problems


def check_extension_imports(files: list[Path]) -> list[str]:
    """Unit suffixes and semantics setters are extensions; using one needs its import."""
    problems: list[str] = []
    for path in files:
        source = strip_comments(path.read_text())
        imports = set(re.findall(r"^import\s+([\w.]+)", source, re.MULTILINE))
        # member -> (line, required import). The import is carried with the finding
        # rather than looked back up from the name: a second lookup map that does not
        # contain the member raises KeyError, which crashes the check instead of
        # reporting it.
        first_line: dict[str, tuple[int, str]] = {}

        def note(member: str, index: int, required: str) -> None:
            line = source.count("\n", 0, index) + 1
            first_line.setdefault(member, (line, required))

        # A numeric literal or closed group followed by `.em` / `.sp` can only be the
        # TextUnit extension: `(-0.035).em`, `44.sp`. A receiver like `text.em` is not
        # matched, so an unrelated property of that name cannot trip this.
        for match in re.finditer(r"[\d)]\s*\.(em|sp|dp|rem)\b(?!\s*\()", source):
            member = match.group(1)
            note(member, match.start(), UNIT_MEMBERS[member])

        for match in re.finditer(r"\.(jsonPrimitive|booleanOrNull|contentOrNull|intOrNull|"
                                 r"longOrNull|doubleOrNull|jsonObject|jsonArray)\b", source):
            member = match.group(1)
            note(member, match.start(), JSON_MEMBERS[member])

        # Only inside a semantics block: the `role =` parameter of clickable() needs no
        # import, so a file that only passes it as a named argument must not be flagged.
        for block in re.finditer(r"\.semantics\([^)]*\)\s*\{", source):
            body = source[block.end():]
            end = body.find("}")
            for match in re.finditer(r"\b(role|heading|testTag|disabled|liveRegion|traversalIndex)\s*=",
                                     body[: end if end != -1 else len(body)]):
                member = match.group(1)
                note(member, block.end() + match.start(), SEMANTICS_MEMBERS[member])

        if any(receiver in source for receiver in DPRECT_RECEIVERS):
            if "androidx.compose.ui.unit" in " ".join(imports):
                for member in DPRECT_MEMBERS:
                    match = re.search(r"\.\s*" + member + r"\b(?!\s*\()", source)
                    if match and f"androidx.compose.ui.unit.{member}" not in imports:
                        note(member, match.start(), f"androidx.compose.ui.unit.{member}")

        for member, (line, required) in sorted(first_line.items(), key=lambda item: item[1][0]):
            if required not in imports:
                problems.append(
                    f"{path.relative_to(ROOT)}:{line}: uses the extension '{member}' but does not "
                    f"import {required}"
                )
    return problems


def check_string_resources(files: list[Path]) -> list[str]:
    """Every `R.string.X` / `R.plurals.X` used must be declared, and every declared one used.

    A missing resource is a compile error that this lane would otherwise only discover in
    CI, and an unused one is copy nobody maintains. This check is what caught a reference
    left behind when two singular strings were replaced by a plural resource.
    """
    if not STRINGS_XML.exists():
        return [f"{STRINGS_XML.name} is missing"]
    source = STRINGS_XML.read_text()
    declared = set(re.findall(r'<(?:string|plurals) name="([\w.]+)"', source))

    used: dict[str, str] = {}
    for path in files:
        for index, line in enumerate(path.read_text().splitlines(), start=1):
            for kind, name in re.findall(r"R\.(string|plurals)\.(\w+)", line):
                used.setdefault(name, f"{path.name}:{index}")

    problems = [f"R.string.{n} is used at {where} but not declared" for n, where in used.items() if n not in declared]
    # app_name is referenced from the manifest and the launch theme.
    manifest_owned = {"app_name"}
    problems += [f"declared but unused: {n}" for n in sorted(declared - set(used) - manifest_owned)]
    return problems


RES_DIR = ROOT / "app/src/main/res"
DS_RES_DIR = ROOT / "designsystem/src/main/res"

# Resource kinds whose declarations are cheap to cross-reference against Kotlin + XML.
# Layouts and menus are absent on purpose: this app has no XML layouts.
RESOURCE_KINDS = {
    "color": ("colors.xml", (RES_DIR / "values", RES_DIR / "values-night")),
    "drawable": ("", (DS_RES_DIR / "drawable", ROOT / "app/src/main/res/drawable")),
    "mipmap": ("", (ROOT / "app/src/main/res",)),
}
# Declared somewhere other than a file this lane scans, or reached only through a framework
# attribute: the launcher icons come from the manifest, and the adaptive-icon background is
# named by the icon rather than by Kotlin.
FRAMEWORK_OWNED = {
    "drawable": {"ic_launcher_foreground"},
    "mipmap": {"ic_launcher", "ic_launcher_round"},
    "color": {"ic_launcher_background", "ace_bg"},
}


def check_other_resources(files: list[Path]) -> list[str]:
    """Every drawable/colour/mipmap declared must be reachable from Kotlin or an XML file.

    An unused resource is not merely untidy - it is a 4 KB vector that ships in every APK and
    a file nobody dares delete. Lint reports it (UnusedResources) but only after resource
    merging; this runs in the pre-flight. Files under the design system are checked against
    the same reference pool, because that is where the brand drawables live.
    """
    problems: list[str] = []
    xml_text = "\n".join(path.read_text() for path in files) + "\n"
    xml_files = "\n".join(
        p.read_text()
        for res_dir in (RES_DIR, DS_RES_DIR)
        if res_dir.exists()
        for p in res_dir.rglob("*.xml")
    )
    pool = xml_text + "\n" + xml_files

    for kind, (_unused, dirs) in RESOURCE_KINDS.items():
        names: dict[str, Path] = {}
        for directory in dirs:
            if not directory.exists():
                continue
            if kind == "color":
                # A colour is declared inside a values file, not by the file's own name:
                # read the <color> elements rather than guessing from `colors.xml`.
                for values in directory.glob("*.xml"):
                    for name in re.findall(
                        r'<color name="([\w.]+)"', values.read_text()
                    ):
                        names.setdefault(name, values)
                continue
            for path in directory.rglob("*"):
                if path.suffix not in (".xml", ".png", ".webp"):
                    continue
                if kind == "mipmap" and "mipmap" not in str(path):
                    continue
                names.setdefault(path.stem, path)
        for name, path in sorted(names.items()):
            if name in FRAMEWORK_OWNED.get(kind, set()):
                continue
            pattern = rf"R\.{kind}\.{name}\b|@{kind}/{name}\b"
            if not re.search(pattern, pool):
                problems.append(
                    f"{path.relative_to(ROOT)}: {kind} '{name}' is declared but nothing "
                    f"references it (delete it, or wire it up)"
                )
    return problems


def check_string_extraction(files: list[Path]) -> list[str]:
    """A screen that has moved its copy into strings.xml must stay moved.

    This is a one-way ratchet, not a style preference: once a screen is translated, a new
    inline literal is silently untranslated text — and on a non-English device it is the
    only English line on the screen, which is exactly the bug the extraction removed.
    Screens that have not been extracted yet are listed in NOT_YET_EXTRACTED.
    """
    problems: list[str] = []
    for path in files:
        relative = path.as_posix().split("app/src/main/kotlin/app/tab/aid/", 1)
        if len(relative) != 2:
            continue
        short = relative[1]
        if short in NOT_YET_EXTRACTED or path.name in EXEMPT_FROM_STRINGS:
            continue
        source = path.read_text()
        for index, line in enumerate(source.splitlines(), start=1):
            if line.lstrip().startswith(("*", "//", "/*")):
                continue
            match = INLINE_TEXT.search(line)
            if match and not _is_translatable(match.group(0)):
                continue
            if match:
                problems.append(
                    f"{short}:{index}: inline user-facing string {match.group(0)} "
                    f"— use stringResource(R.string.…)"
                )
    return problems


def main() -> int:
    files = kotlin_files()
    if not files:
        print("no Kotlin sources found", file=sys.stderr)
        return 1

    signatures = design_signatures()
    declared = design_declarations()

    sections = [
        ("structure", check_structure(files)),
        ("design imports", check_design_imports(files, declared)),
        ("named arguments", check_named_arguments(files, signatures, app_signatures())),
        ("state construction", check_state_construction(files, state_properties(files))),
        ("test annotations", check_test_annotations(files)),
        ("qualified design references", check_qualified_design_calls(files)),
        ("string extraction", check_string_extraction(files)),
        ("string resources", check_string_resources(files)),
        ("resource references", check_other_resources(files)),
        ("extension imports", check_extension_imports(files)),
        ("annotation imports", check_annotation_imports(files)),
        ("event copy", check_event_copy(files)),
        ("state copy", check_state_copy(files)),
        ("sentence literals", check_sentence_literals(files)),
        ("dead flows", check_dead_flows(files)),
        ("RTL safety", check_rtl_safety(files)),
        ("domain members", check_model_members(files)),
    ]

    failed = False
    for label, problems in sections:
        if problems:
            failed = True
            print(f"\n{label}: {len(problems)} problem(s)")
            for line in problems:
                print(f"  - {line}")
        else:
            print(f"{label:32s} ok")

    print(f"\nchecked {len(files)} Kotlin files against {len(signatures)} design-system signatures")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
