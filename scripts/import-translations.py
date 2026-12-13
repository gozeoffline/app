#!/usr/bin/env python3
"""Writes interface translations into the strings.xml files of a language.

    python scripts/import-translations.py TAG file.json

TAG: a language of AppLocale.ALL, or a new one ("nl", "sr-Latn"). file.json: {"key": "translated text", ...}  (plain
text; the Android escaping is done here)

Each key goes to the resource folder of its English text (goze/, ask/ or translate/). Existing translations stay and the
new ones replace them. Unknown keys are rejected, and so are texts whose placeholders (%1$s…) or HTML tags differ from
English. Then run scripts/verify-i18n.py. How to add a language: docs/localization.md.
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
    tag, new = argv[0], json.loads(Path(argv[1]).read_text(encoding="utf-8"))
    if not i18n.TAG.fullmatch(tag) or tag == "en":
        print(f"{tag}: not a BCP 47 tag of a translation (nl, pt-BR, sr-Latn)")
        return 1
    language = i18n.Locale(tag, "", "", "", "")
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
        path = ROOT / r / language.folder / "strings.xml"
        texts = {k: unescape(t) for k, t in i18n.strings(path).items()}
        texts.update({k: t for k, t in new.items() if english[k][0] == r})
        keys = [k for k in english if english[k][0] == r]
        missing += sum(1 for k in keys if k not in texts)
        lines = [entry(k, texts[k]) for k in keys if k in texts]
        if lines:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + "".join(lines) + "</resources>\n",
                            encoding="utf-8", newline="\n")
    print(f"{tag}: {len(new)} texts written, {missing} missing")
    if not missing and tag not in [x.tag for x in i18n.registry(ROOT)]:
        print("All texts are there. Next: the emergency phrases, the built-in package, AppLocale.ALL (docs/localization.md)")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
