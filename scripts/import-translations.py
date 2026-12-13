#!/usr/bin/env python3
"""Writes interface translations into the values-xx/strings.xml files.

    python scripts/import-translations.py CODE file.json

file.json: {"key": "translated text", ...}  (plain text; the Android escaping is done here)

Each key goes to the resource folder of its English text (goze/, ask/ or translate/). Existing translations stay and the
new ones replace them. Unknown keys are rejected, and so are texts whose placeholders (%1$s…) or HTML tags differ from
English. When a language is complete it is added to AppLanguage.UI and to res/xml/locales_config.xml, so that it shows
up in the language picker. Coverage: scripts/verify-i18n.py. How to contribute: docs/localization.md.
"""
import importlib.util
import json
import re
import sys
from pathlib import Path

spec = importlib.util.spec_from_file_location("verify_i18n", Path(__file__).resolve().parent / "verify-i18n.py")
i18n = importlib.util.module_from_spec(spec)
spec.loader.exec_module(i18n)
ROOT, RES = i18n.ROOT, i18n.RES


def unescape(raw):
    """Plain text of an Android string as read from XML."""
    return re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), raw)


def escape(s):
    s = s.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    return "\\" + s if s[:1] in ("@", "?") else s


def entry(key, text):
    plain = ' formatted="false"' if "%" in text and not re.search(r"%\d+\$", text) else ""
    return f'    <string name="{key}"{plain}>{escape(text)}</string>\n'


def main(argv):
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if len(argv) != 2:
        print(__doc__)
        return 2
    code, new = argv[0], json.loads(Path(argv[1]).read_text(encoding="utf-8"))
    english = {}  # key -> (resource folder, text)
    for r in RES:
        for key, text in i18n.strings(ROOT / r / "values/strings.xml").items():
            english[key] = (r, text)

    problems = []
    for key, text in new.items():
        if key not in english:
            problems.append(f"unknown key: {key}")
        elif not text.strip():
            problems.append(f"{key}: empty")
        else:
            problems += [f"{key}: {p}" for p in i18n.mismatch(unescape(english[key][1]), text)]
    if problems:
        print("\n".join(problems))
        return 1

    missing = 0
    for r in RES:
        path = ROOT / r / i18n.folder(code) / "strings.xml"
        texts = {k: unescape(t) for k, t in i18n.strings(path).items()}
        texts.update({k: t for k, t in new.items() if english[k][0] == r})
        keys = [k for k in english if english[k][0] == r]
        missing += sum(1 for k in keys if k not in texts)
        lines = [entry(k, texts[k]) for k in keys if k in texts]
        if lines:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + "".join(lines) + "</resources>\n",
                            encoding="utf-8", newline="\n")
    print(f"{code}: {len(new)} texts written, {missing} missing")
    if not missing:
        enable(code)
    return 0


def enable(code):
    """Adds the language to the picker (AppLanguage.UI, in the order of CODES) and to locales_config.xml."""
    source = ROOT / i18n.REGISTRY
    java = source.read_text(encoding="utf-8")
    ui = i18n.array(java, "UI")
    if code in ui:
        return
    ui = [c for c in i18n.array(java, "CODES") if c in ui or c == code]
    m = re.search(r"(\bUI\s*=\s*\{)([^}]*)(\})", java)
    source.write_text(java[:m.start(2)] + ", ".join(f'"{c}"' for c in ui) + java[m.end(2):], encoding="utf-8", newline="\n")
    config = ROOT / i18n.LOCALES_CONFIG
    x = config.read_text(encoding="utf-8")
    x = x[:x.index("<locale ")] + "\n    ".join(f'<locale android:name="{i18n.TAGS.get(c, c)}" />' for c in ui) + "\n" \
        + x[x.index("</locale-config>"):]
    config.write_text(x, encoding="utf-8", newline="\n")
    print(f"{code}: added to the picker ({len(ui)} languages)")


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
