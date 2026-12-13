#!/usr/bin/env python3
"""Checks the languages of Goze: what each function covers, and whether the translations fit the English texts.

    python scripts/verify-i18n.py

Functions: interface (values-xx/strings.xml in three resource folders), Emergency talk phrases
(phrases/emergency.json), the built-in Ask package (manifest.json) and the store listing (fastlane).
Exit code 1: a language of AppLanguage.UI has missing strings, AppLanguage.UI and res/xml/locales_config.xml differ, or
the placeholders (%1$s…) or HTML tags of a translation differ from English.
"""
import json
import re
import sys
import xml.etree.ElementTree as ET  # only files of this repository. nosemgrep: python.lang.security.use-defused-xml.use-defused-xml
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ["goze/src/main/res", "ask/src/main/res", "translate/src/main/res"]
REGISTRY = "theme/java/core/goze/theme/AppLanguage.java"
LOCALES_CONFIG = "goze/src/main/res/xml/locales_config.xml"
FOLDERS = {"id": "in", "he": "iw", "yi": "ji"}  # Android resource folders use the old codes
TAGS = {"tl": "fil"}  # as in AppLanguage.label
PLACEHOLDER = re.compile(r"%(?:\d+\$)?(?:[,.]?\d*)?[sdf]")
TAG = re.compile(r"<[^>]+>")


def array(java, name):
    m = re.search(r"\b" + name + r"\s*=\s*\{([^}]*)\}", java)
    return re.findall(r'"([^"]+)"', m.group(1)) if m else []


def folder(code):
    return "values-" + FOLDERS.get(code, code)


def strings(path):
    """{key: text} of a strings.xml, in the order of the file."""
    if not path.exists():
        return {}
    # nosemgrep: python.lang.security.use-defused-xml-parse.use-defused-xml-parse
    return {e.get("name"): (e.text or "") for e in ET.parse(path).getroot() if e.tag == "string"}


def mismatch(english, text):
    """What differs between a translation and its English text, apart from the words."""
    found = []
    if sorted(PLACEHOLDER.findall(english)) != sorted(PLACEHOLDER.findall(text)):
        found.append(f"placeholders differ from English: {text!r}")
    if sorted(TAG.findall(english)) != sorted(TAG.findall(text)):
        found.append(f"HTML tags differ from English: {text!r}")
    return found


def package_state(package, t):
    """Translation of the built-in Ask package: "full", "partial" or "-"."""
    if not t:
        return "-"
    full = (t.get("name") and t.get("description")
            and set(t.get("welcome", {})) >= set(package["welcome"])
            and len(t.get("suggestions", [])) == len(package["suggestions"])
            and len(t.get("cards", [])) == len(package.get("cards", [])))
    return "full" if full else "partial"


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    java = (ROOT / REGISTRY).read_text(encoding="utf-8")
    codes, names, ui = array(java, "CODES"), array(java, "ENGLISH"), array(java, "UI")
    problems = []
    english = {}
    for r in RES:
        english.update(strings(ROOT / r / "values/strings.xml"))
    phrases = json.loads((ROOT / "translate/src/main/assets/phrases/emergency.json").read_text(encoding="utf-8"))
    all_phrases = [p for c in phrases["categories"] for p in c["phrases"]]
    package = json.loads((ROOT / "ask/src/main/assets/packages/emergency/manifest.json").read_text(encoding="utf-8"))
    store = [d.name for d in (ROOT / "fastlane/metadata/android").iterdir() if d.is_dir()]

    listed = re.findall(r'android:name="([^"]+)"', (ROOT / LOCALES_CONFIG).read_text(encoding="utf-8"))
    if sorted(listed) != sorted(TAGS.get(c, c) for c in ui):
        problems.append(f"{LOCALES_CONFIG} {listed} and AppLanguage.UI {ui} differ")

    print(f"{'code':<5}{'language':<12}{'interface':>10}{'phrases':>9}{'package':>9}{'store':>7}")
    full = dict.fromkeys(("interface", "phrases", "package", "store"), 0)
    for code, name in zip(codes, names):
        texts = {}
        for r in RES:
            texts.update(strings(ROOT / r / folder(code) / "strings.xml"))
        if code == "en":
            texts = english
        present = [k for k in english if k in texts]
        for k in present:
            problems += [f"{code}: {k}: {p}" for p in mismatch(english[k], texts[k])]
        if code in ui and len(present) < len(english):
            problems.append(f"{code} is in AppLanguage.UI but {len(english) - len(present)} strings are missing")
        count = sum(1 for p in all_phrases if p["text"].get(code))
        problems += [f"{code}: section title missing: {c['id']}" for c in phrases["categories"]
                     if count and not c["title"].get(code)]
        pack = "full" if code == "en" else package_state(package, package.get("translations", {}).get(code))
        shop = any(d == code or d.startswith(code + "-") for d in store)
        full["interface"] += len(present) == len(english)
        full["phrases"] += count == len(all_phrases)
        full["package"] += pack == "full"
        full["store"] += shop
        print(f"{code:<5}{name:<12}{f'{len(present)}/{len(english)}':>10}{f'{count}/{len(all_phrases)}':>9}"
              f"{pack:>9}{'yes' if shop else '-':>7}")
    print("\nComplete: " + ", ".join(f"{k} {v}/{len(codes)}" for k, v in full.items())
          + f". Phrases reviewed by a person: {', '.join(phrases.get('reviewed', []))}")
    for p in problems:
        print("PROBLEM:", p)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
