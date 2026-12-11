"""Aggregates the per-locale tables for tools/write-translations.py."""

import importlib.util
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent


def _load(name: str):
    spec = importlib.util.spec_from_file_location(name, HERE / f"_{name}.py")
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


LOCALES = ["es", "hi", "de", "fr", "ja"]

TABLES = {}
for _locale in LOCALES:
    _module = _load(f"tr_{_locale}")
    TABLES[_locale] = (_locale, _module.STRINGS, _module.PLURALS)
