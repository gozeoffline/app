#!/usr/bin/env python3
"""Checks the languages of Goze against INTERNATIONALIZATION_RULES.md.

    python scripts/verify-i18n.py              all checks that need no phone
    python scripts/verify-i18n.py --coverage   also the table: what each function covers in each language
    python scripts/verify-i18n.py --apk FILE   also: does this APK contain every language

scripts/verify-release.py and the Git hooks run the same checks. Each one ends as PASS, FAIL or NOT VERIFIED; exit
code 0 all passed, 1 something failed, 2 something could not be checked. What only a running phone can show is
recorded in docs/device-checks.md, and the last check reads that record.
"""
import json
import os
import re
import subprocess
import sys
import unicodedata
import xml.etree.ElementTree as ET  # only files of this repository. nosemgrep: python.lang.security.use-defused-xml.use-defused-xml
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ["goze/src/main/res", "ask/src/main/res", "translate/src/main/res"]
REGISTRY = "theme/java/core/goze/theme/AppLocale.java"
LOCALES_CONFIG = "goze/src/main/res/xml/locales_config.xml"
PHRASES = "translate/src/main/assets/phrases/emergency.json"
PACKAGE = "ask/src/main/assets/packages/emergency/manifest.json"
POLICY = "INTERNATIONALIZATION_RULES.md"
GUIDE = "docs/localization.md"
DEVICE = "docs/device-checks.md"
STORE = "fastlane/metadata/android"
PHRASE_NUMBERS = 65535  # a phrase number fits in two bytes; 0 stays free for "no phrase"

# Android looks for Indonesian, Hebrew and Yiddish under their old codes.
OLD_FOLDERS = {"id": "in", "he": "iw", "yi": "ji"}
TAG = re.compile(r"[a-z]{2,3}(-[A-Z][a-z]{3})?(-([A-Z]{2}|\d{3}))?")
PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]")
HTML = re.compile(r"<[^>]+>")
SAME_WORDS = {"web_font_credit"}  # only names, so some languages write it like English
SCRIPTS = {"Latn": "LATIN", "Cyrl": "CYRILLIC", "Arab": "ARABIC", "Ethi": "ETHIOPIC", "Deva": "DEVANAGARI",
           "Beng": "BENGALI", "Taml": "TAMIL", "Telu": "TELUGU", "Thai": "THAI", "Kore": "HANGUL", "Jpan": "CJK",
           "Hans": "CJK", "Hant": "CJK", "Hebr": "HEBREW", "Grek": "GREEK", "Geor": "GEORGIAN", "Armn": "ARMENIAN"}


# ---------------------------------------------------------------- reading

class Locale:
    def __init__(self, tag, script, autonym, english, prompt):
        self.tag, self.script, self.autonym, self.english, self.prompt = tag, script, autonym, english, prompt or english

    @property
    def folder(self):
        """Android resource folder of the language ("values-pt-rBR", "values-b+zh+Hans"); English is the default."""
        if self.tag == "en":
            return "values"
        parts = self.tag.split("-")
        parts[0] = OLD_FOLDERS.get(parts[0], parts[0])
        if any(len(p) == 4 for p in parts[1:]):
            return "values-b+" + "+".join(parts)
        return "values-" + "-r".join(parts)


def registry(root):
    java = (root / REGISTRY).read_text(encoding="utf-8")
    entry = re.compile(r'new AppLocale\("([^"]*)", "([^"]*)", "([^"]*)", "([^"]*)"(?:, "([^"]*)")?\)')
    return [Locale(*m) for m in entry.findall(java)]


def parse(path):
    # nosemgrep: python.lang.security.use-defused-xml-parse.use-defused-xml-parse
    return [e for e in ET.parse(path).getroot() if e.tag in ("string", "plurals", "string-array")]


def strings(path):
    """{key: text} of a strings.xml, in the order of the file."""
    return {e.get("name"): (e.text or "") for e in parse(path) if e.tag == "string"} if path.exists() else {}


def load(root, name):
    return json.loads((root / name).read_text(encoding="utf-8"))


def tracked(root):
    """Files that are or will be published; every file if this is not a Git repository (tests)."""
    r = subprocess.run(["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"], cwd=root,
                       capture_output=True, check=False)
    if r.returncode == 0:
        return sorted({n for n in r.stdout.decode("utf-8").split("\0") if n and (root / n).is_file()})
    return sorted(p.relative_to(root).as_posix() for p in root.rglob("*") if p.is_file())


# ---------------------------------------------------------------- 1 languages

def check_registry(root):
    locales, found = registry(root), []
    if not locales or locales[0].tag != "en":
        return [f"{REGISTRY}: English must be the first language"]
    for field in ("tag", "autonym", "english"):
        for value, n in Counter(getattr(x, field) for x in locales).items():
            if n > 1 or not value:
                found.append(f"{REGISTRY}: {field} {value!r} is empty or not unique")
    for x in locales:
        if not TAG.fullmatch(x.tag):
            found.append(f"{x.tag}: not a canonical BCP 47 tag (en, pt-BR, zh-Hans)")
        letters = [c for c in x.autonym if c.isalpha()]
        script = SCRIPTS.get(x.script)
        if not script:
            found.append(f"{x.tag}: unknown script {x.script}")
        elif not all(unicodedata.name(c, "").startswith(script) for c in letters):
            found.append(f"{x.tag}: the native name {x.autonym!r} is not written in {x.script}")
        if any("\U0001F1E6" <= c <= "\U0001F1FF" for c in x.autonym):
            found.append(f"{x.tag}: a flag is not a language")
    listed = re.findall(r'<locale android:name="([^"]+)"', (root / LOCALES_CONFIG).read_text(encoding="utf-8"))
    if listed != [x.tag for x in locales]:
        found.append(f"{LOCALES_CONFIG}: must list the languages of AppLocale.ALL in the same order")
    folders = {x.folder for x in locales}
    for r in RES:
        here = {p.parent.name for p in (root / r).glob("values*/strings.xml")}
        found += [f"{r}/{f}/strings.xml is missing" for f in sorted(folders - here)]
        found += [f"{r}/{f}: language is not in AppLocale.ALL" for f in sorted(here - folders)]
    return found


# ---------------------------------------------------------------- 2 texts

def mismatch(english, text):
    """What differs between a translation and its English text, apart from the words."""
    found = []
    if Counter(PLACEHOLDER.findall(english)) != Counter(PLACEHOLDER.findall(text)):
        found.append(f"placeholders differ from English: {text!r}")
    if Counter(HTML.findall(english)) != Counter(HTML.findall(text)):
        found.append(f"HTML tags differ from English: {text!r}")
    return found


def escaping(raw):
    """Characters that Android would drop or misread."""
    bare = re.sub(r"\\.", "", raw)
    if "'" in bare or '"' in bare or raw[:1] in ("@", "?"):
        return ["unescaped quote, @ or ?"]
    return ["unfinished escape"] if bare.endswith("\\") else []


def check_texts(root):
    """The English baseline is complete, and every translation has the same keys, placeholders and markup."""
    found, english, seen = [], {}, {}
    for r in RES:
        path = root / r / "values/strings.xml"
        for e in parse(path):
            key = e.get("name")
            if key in seen:
                found.append(f"{r}: {key} is defined twice (also in {seen[key]})")
            seen[key] = r
            if not re.fullmatch(r"[a-z][a-z0-9]*(_[a-z0-9]+)*", key):
                found.append(f"{r}: {key}: keys are lower-case English words joined with _")
            if e.tag != "string":
                continue
            text = e.text or ""
            if not text.strip():
                found.append(f"{r}: {key}: English text is empty")
            if len(PLACEHOLDER.findall(text)) > 1 and re.search(r"%[^\d%]", text):
                found.append(f"{r}: {key}: several placeholders need positions (%1$s %2$s)")
        english[r] = strings(path)
    for x in registry(root)[1:]:
        for r in RES:
            path = root / r / x.folder / "strings.xml"
            if not path.is_file():
                continue  # reported by check_registry
            elements = parse(path)
            names = [e.get("name") for e in elements]
            texts = strings(path)
            found += [f"{x.tag}: {k} is defined twice" for k, n in Counter(names).items() if n > 1]
            found += [f"{x.tag}: {k} is missing" for k in english[r] if not texts.get(k, "").strip()]
            found += [f"{x.tag}: {k} is obsolete (no English text)" for k in texts if k not in english[r]]
            for k in texts.keys() & english[r].keys():
                found += [f"{x.tag}: {k}: {p}" for p in mismatch(english[r][k], texts[k]) + escaping(texts[k])]
                if texts[k] == english[r][k] and k not in SAME_WORDS and len(re.findall(r"[A-Za-z]{3,}", HTML.sub("", texts[k]))) > 4:
                    found.append(f"{x.tag}: {k} is still in English")
            for e in elements:
                if e.tag == "plurals" and "other" not in [i.get("quantity") for i in e]:
                    found.append(f"{x.tag}: {e.get('name')}: plural form 'other' is missing")
    used = set()
    for n in tracked(root):
        if n.endswith((".java", ".xml")) and "/values" not in n:
            used |= set(re.findall(r"(?:R\.string\.|@string/)(\w+)", (root / n).read_text(encoding="utf-8")))
    for r in RES:
        # product_*: Theme.Product.name reads them by name
        found += [f"{r}: {k} is not used" for k in english[r] if k not in used and not k.startswith("product_")]
        used -= set(english[r])
    return found + [f"{k}: used in the app but has no English text" for k in sorted(used)]


def released_phrases(root):
    """(tag, phrases) of the newest release in the history of HEAD; None outside Git or before the first release."""
    if not (root / ".git").exists():
        return None
    tag = subprocess.run(["git", "describe", "--tags", "--abbrev=0", "--match", "v*", "HEAD"], cwd=root,
                         capture_output=True, text=True, check=False)
    if tag.returncode:
        return None
    shown = subprocess.run(["git", "show", f"{tag.stdout.strip()}:{PHRASES}"], cwd=root, capture_output=True,
                           check=False)
    return (tag.stdout.strip(), json.loads(shown.stdout)) if shown.returncode == 0 else None


def phrase_numbers(phrases):
    """[(number, phrase id)] of the phrases and of the numbers of removed phrases."""
    retired = phrases.get("retiredNumbers")
    retired = [r if isinstance(r, dict) else {} for r in retired] if isinstance(retired, list) else []
    return ([(p.get("number"), p["id"]) for c in phrases["categories"] for p in c["phrases"]]
            + [(r.get("number"), r.get("id")) for r in retired])


def check_numbers(root, phrases):
    """A phrase keeps its number for good, and no number is given twice: a message can name a phrase by it."""
    def whole(n, low, high):
        return isinstance(n, int) and not isinstance(n, bool) and low <= n <= high

    following = phrases.get("nextNumber")
    if not whole(following, 1, PHRASE_NUMBERS + 1) or not isinstance(phrases.get("retiredNumbers"), list):
        return [f"{PHRASES}: nextNumber (1 to {PHRASE_NUMBERS + 1}) and retiredNumbers (a list) are needed"]
    found, owner = [], {}
    for number, name in phrase_numbers(phrases):
        if not isinstance(name, str):
            found.append(f"{PHRASES}: retiredNumbers: {number} needs the id of its phrase")
        elif not whole(number, 1, following - 1):
            found.append(f"{PHRASES}: {name}: needs a number from 1 to {following - 1} (below nextNumber)")
        elif number in owner:
            found.append(f"{PHRASES}: {name}: number {number} is also the number of {owner[number]}")
        else:
            owner[number] = name
    found += [f"{PHRASES}: number {n} belongs to nothing: a removed phrase goes to retiredNumbers"
              for n in range(1, following) if n not in owner]
    released = released_phrases(root)
    if released and isinstance(released[1].get("nextNumber"), int):
        tag, old = released
        found += [f"{PHRASES}: number {n} was {name} in {tag}, now {owner[n]}"
                  for n, name in phrase_numbers(old) if n in owner and owner[n] != name]
        if following < old["nextNumber"]:
            found.append(f"{PHRASES}: nextNumber was {old['nextNumber']} in {tag}: numbers are not given again")
    return found


def check_content(root):
    """Emergency phrases and the built-in package have every language, each phrase keeps its number, and nothing
    claims a review it did not get."""
    found = []
    tags = [x.tag for x in registry(root)]
    phrases = load(root, PHRASES)
    for c in phrases["categories"]:
        for name, text in [("title of " + c["id"], c["title"])] + [(p["id"], p["text"]) for p in c["phrases"]]:
            found += [f"{PHRASES}: {name}: {t} is missing" for t in tags if not text.get(t, "").strip()]
            found += [f"{PHRASES}: {name}: {t} is not a language of Goze" for t in text if t not in tags]
    found += check_numbers(root, phrases)
    package = load(root, PACKAGE)
    translations = package.get("translations", {})
    found += [f"{PACKAGE}: {t} is not a language of Goze" for t in translations if t not in tags]
    for t in tags[1:]:
        b = translations.get(t, {})
        complete = (b.get("name") and b.get("description") and set(b.get("welcome", {})) == set(package["welcome"])
                    and len(b.get("suggestions", [])) == len(package["suggestions"])
                    and len(b.get("cards", [])) == len(package.get("cards", [])))
        if not complete:
            found.append(f"{PACKAGE}: {t} is incomplete")
    found += check_cards(root, package)
    guide = (root / GUIDE).read_text(encoding="utf-8")
    for t in phrases.get("reviewed", []):
        if t != "en" and not re.search(rf"(?m)^\| *`?{re.escape(t)}`? *\| *emergency phrases *\| *[^|\s][^|]*\| *\d{{4}}-\d\d-\d\d",
                                       guide):
            found.append(f"{PHRASES}: {t} is marked as reviewed, but {GUIDE} has no record of the review")
    if (root / STORE).is_dir():
        languages = {t.split("-")[0] for t in tags}
        found += [f"{STORE}/{d.name}: not a language of Goze" for d in (root / STORE).iterdir()
                  if d.is_dir() and d.name.split("-")[0] not in languages]
    return found


def card_numbers(text):
    """The numbers of a card in any script: a translation must keep every dose, count and depth of the English one."""
    text = "".join(str(unicodedata.decimal(ch)) if unicodedata.decimal(ch, None) is not None else ch for ch in text)
    return sorted(int(n) for n in re.findall(r"\d+", text))


def java_length(text):
    """String.length() in Java: UTF-16 code units, after trim()."""
    return len(text.strip().encode("utf-16-le")) // 2


def check_limits(package):
    """The limits of AskPackage for each language of the built-in package. A text over a limit made Ask unusable in that
    language (0.4: a card title in Tamil, Telugu, Bengali, Vietnamese, Filipino and Pashto)."""
    found = []
    blocks = [("en", package)] + list(package.get("translations", {}).items())
    for t, b in blocks:
        texts = [("name", b.get("name"), 40), ("description", b.get("description"), 300)]
        welcome = b.get("welcome") or {}
        texts += [("welcome.title", welcome.get("title"), 80), ("welcome.text", welcome.get("text"), 500)]
        suggestions = b.get("suggestions") or []
        if len(suggestions) > 8:
            found.append(f"{PACKAGE}: {t}: more than 8 suggestions")
        texts += [(f"suggestion {i + 1}", x, 200) for i, x in enumerate(suggestions)]
        cards = b.get("cards") or []
        if len(cards) > 30:
            found.append(f"{PACKAGE}: {t}: more than 30 cards")
        texts += [(f"title of {c.get('file')}", c.get("title"), 60) for c in cards]
        for field, text, limit in texts:
            if text is not None and java_length(text) > limit:
                found.append(f"{PACKAGE}: {t}: {field} has {java_length(text)} characters, at most {limit}")
    return found


def check_cards(root, package):
    """Every card file of the built-in package is there, and each translated card has the numbers of the English one."""
    found = check_limits(package)
    folder = (root / PACKAGE).parent
    english = package.get("cards", [])
    lists = [("en", english)] + [(t, b.get("cards", [])) for t, b in package.get("translations", {}).items()]
    for t, cards in lists:
        for i, c in enumerate(cards):
            path = folder / c.get("file", "")
            if not path.is_file():
                found.append(f"{PACKAGE}: {t}: card file {c.get('file')} is missing")
            elif t != "en" and i < len(english) and (folder / english[i]["file"]).is_file():
                original = (folder / english[i]["file"]).read_text(encoding="utf-8")
                if card_numbers(path.read_text(encoding="utf-8")) != card_numbers(original):
                    found.append(f"{PACKAGE}: {t}: {c['file']} does not have the numbers of {english[i]['file']}")
    return found


# ---------------------------------------------------------------- 3 code

# Calls that put text on the screen. Literals in their arguments have to come from the string resources.
SHOWS = re.compile(r"\b(setText|setHint|setTitle|setMessage|setPositiveButton|setNegativeButton|setNeutralButton|"
                   r"setContentDescription|setTooltipText|setSubtitle|setError|makeText|setContentTitle|setContentText|"
                   r"label|button|hint|choiceName|input|statusChip|action|iconAction|iconButton|TopBar|text|button)\(")
NOT_TRANSLATED = re.compile(r"(Goze|GÖZE|QR|PDF|SHA-256|Wi-Fi|GGUF|MB|GB)[\s:·]*")
EXCUSE = "i18n-ok:"  # with a reason, on the same line or the line above
UNSAFE = [
    (re.compile(r"\.to(?:Lower|Upper)Case\(\)"), "case conversion without a locale (Locale.ROOT for technical text)"),
    (re.compile(r"\bString\.format\(\s*\""), "String.format without a locale"),
    (re.compile(r"new SimpleDateFormat\(\s*\"[^\"]*\"\s*\)"), "date format without a locale"),
    (re.compile(r"\bTEXT_DIRECTION_LOCALE\b"), "the locale of the process can be out of date: use AppLanguage.active"),
    (re.compile(r"\bGravity\.(?:LEFT|RIGHT)\b|\b(?:left|right)Margin\b|\bALIGN_(?:PARENT_)?(?:LEFT|RIGHT)\b|"
                r"\bsetCompoundDrawables(?:WithIntrinsicBounds)?\("), "left/right instead of start/end"),
]


def arguments(source, start):
    """The text of a call's arguments: from the opening parenthesis to the matching one."""
    depth, i, quoted = 0, start, False
    while i < len(source):
        c = source[i]
        if quoted:
            i += c == "\\"
            quoted = c != '"' if c != "\\" else True
        elif c == '"':
            quoted = True
        elif c in "({":
            depth += 1
            if c == "{":
                break  # an anonymous class: its body is searched on its own
        elif c == ")":
            depth -= 1
            if not depth:
                break
        i += 1
    return source[start:i]


def without_comments(java):
    """Comments replaced with spaces; strings and line numbers stay."""
    token = re.compile(r'"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\'|//[^\n]*|/\*.*?\*/', re.S)
    return token.sub(lambda m: m[0] if m[0][0] in "\"'" else re.sub(r"[^\n]", " ", m[0]), java)


def code_findings(name, java):
    found, lines, plain = [], java.split("\n"), without_comments(java)

    def add(position, what):
        n = plain.count("\n", 0, position)
        if not any(EXCUSE in s for s in lines[max(0, n - 1):n + 1]):
            found.append(f"{name}:{n + 1}: {what}")

    for pattern, what in UNSAFE:
        for m in pattern.finditer(plain):
            add(m.start(), what)
    for m in SHOWS.finditer(plain):
        shown = re.sub(r"\.(?:endsWith|startsWith|equals|contains|replace|replaceAll|split|indexOf)\([^()]*\)", "",
                       arguments(plain, m.end() - 1))
        for s in re.finditer(r'"((?:\\.|[^"\\])*)"', shown):
            text = NOT_TRANSLATED.sub("", re.sub(r"\\u[0-9a-fA-F]{4}|\\.", "", s[1]))
            # a lower-case word alone is the name of an icon or a technical id
            if re.search(r"[^\W\d_]{2,}", text) and not re.fullmatch(r"[a-z0-9_]+", text):
                add(m.start(), f"text in the code instead of the string resources: {s[1]!r}")
    return sorted(set(found))


def check_code(root):
    found = []
    for n in tracked(root):
        if n.endswith(".java") and "/src/debug/" not in n and "/src/test/" not in n:
            found += code_findings(n, (root / n).read_text(encoding="utf-8"))
    return found


# ---------------------------------------------------------------- 4 English as the project language

# Frequent words of earlier, Turkish names. None of them is an English word. Letters are compared without accents.
TURKISH = set("""
acik aciklama adlandir agirlik aktarim alinan amblem anahtar ara arama arayuz aralik ayar ayarlar ayrinti bagimsiz
baglam baglan baglanti bagli basla baslat baslik bastan bayt bekle bekleyen belge belirtec bellek bicim bildirim bilgi
bilinen birak bitir bitti bolum bosluk boyut bozuk bulunamadi butce buyuk calis cekirdek cerceve cevap cevir ceviri
cevrimdisi cikar cikis cikti cizgi cubuk cumle damga deger degil deneme denetle depo derece desen devam dil diller
dinle disari dizgi dizi dizin dogrula doldur dosya dosyalar dugme durdur durum dusunme ekle eklenen ekran eksik esleme
etiket etkin etkinlik eylem gecersiz gecici gecmis genislik gerek getir girdi giris gizle gonder gorunum goster govde
guncelle harf hata hazir hazirla hedef hiz hizli icerik icin ifade ifadeler ilerleme indir indirme iptal istek istem
izin kaldir kanal kapat karakter karanlik kart kartlar kaydet kayit kaynak kelime kimlik kirp kisa kisayol klasor kodla
komut konum konusma kopru kopyala kucuk kurallari kurulu kutu lisans lisanslar liste madde mesaj metin metinler
modeller nokta olcek olcum olustur oneri onbellek orta oteki ozellik ozet paketler parca parcala pencere renk renkler
sablon sahte satir sayfa sayi sec secenek secili secim sekil serbest servis ses sesli sifir silme simge sinama
sira sohbet sohbetler sonraki sonuc sorgu soru sozcuk sozlesme sunucu surum talimat tamam tanitim tarih temizle toplam
turkuaz tutun uret urun ustu uyari uygula uygulama uygun uzunluk varsayilan vazgec veri yardim yazi yazici yazilan
yerel yeni yenile yerlesim yetenek yetki yon yukle yukleme yukseklik yuzde zaman zemin
""".split()) - {"ara", "sec", "ses"}  # also part of English names and abbreviations
# Short Turkish words that are also English words or keywords: wrong only as the name of a variable.
SHORT_NAME = re.compile(r"\b(?:boolean|int|long|float|double|auto|[A-Z]\w*)(?:<[^<>]*>)?(?:\[\])? "
                        r"(ad|ek|ev|ic|is|iz|kod|kol|ne|son|ust|var|ye|yer|yol)\b ?[=,;):]")
# The one place that may hold old names: on phones, in old packages and in the old sharing list.
OLD_NAMES = {
    "goze/src/main/java/core/goze/StoredNames.java": TURKISH,
    "goze/src/main/res/xml/shortcuts.xml": {"cevir"},
    "goze/src/main/AndroidManifest.xml": {"ekran"},
    "goze/src/test/java/core/goze/LocalServerTest.java": {"boyut", "ceviri"},
    "CHANGELOG.md": {"liste"},
    "docs/localization.md": TURKISH,
    "docs/architecture.md": {"liste"},
    "INTERNATIONALIZATION_RULES.md": set(),
    "scripts/verify-i18n.py": TURKISH,
    "scripts/tests/test_verify_i18n.py": TURKISH,
}


def is_translation(name):
    """Content in other languages, kept apart from the technical text."""
    return bool(re.search(r"/values-(?!night|v\d)|(^|/)licenses/|\.[a-z]{2,3}(-\w+)?\.md$|^docs/[a-z]{2}(-\w+)?/|"
                          r"^benchmarks/.*\.(txt|tsv)$|^fastlane/metadata/android/(?!en)|^scripts/.*-requirements\.txt$", name)) \
        or name in (PHRASES, PACKAGE) or bool(re.search(r"/packages/[^/]+/cards/[a-z]{2,3}(-\w+)?_[^/]+\.md$", name))


def words(text):
    for t in re.findall(r"[A-ZÇĞİÖŞÜ]+(?![a-zçğıöşü])|[A-ZÇĞİÖŞÜ]?[a-zçğıöşü]+", text):
        t = t.replace("İ", "i").replace("ı", "i").lower()
        yield "".join(c for c in unicodedata.normalize("NFD", t) if not unicodedata.combining(c))


def english_findings(name, text):
    found = []
    if not name.isascii():
        found.append(f"{name}: file names use ASCII letters")
    if is_translation(name):
        text = ""
    allowed = OLD_NAMES.get(name, set())
    hits = {w for w in words(name) if w in TURKISH}
    if hits:
        found.append(f"{name}: Turkish word in the file name: {', '.join(sorted(hits))}")
    for n, line in enumerate(text.split("\n"), 1):
        # quoted text in tests and examples may be in any language; identifiers, comments and prose may not
        plain = re.sub(r'"[^"\n]*"|“[^”]*”|\'[^\'\n]*\'', '""', line) if name.endswith((".java", ".md", ".py")) else line
        hits = {w for w in words(plain) if w in TURKISH} - allowed
        if hits:
            found.append(f"{name}:{n}: Turkish word: {', '.join(sorted(hits))}")
        elif name.endswith((".java", ".cpp", ".h", ".aidl")) and (m := SHORT_NAME.search(plain)):
            found.append(f"{name}:{n}: Turkish word: {m[1]}")
        elif allowed is not TURKISH and re.search("[ğĞıİşŞ]", plain):
            found.append(f"{name}:{n}: Turkish text outside quotes")
    return found


def check_english(root):
    found = []
    for n in tracked(root):
        data = (root / n).read_bytes()
        found += english_findings(n, "" if b"\0" in data else data.decode("utf-8", "replace"))  # not in binary files
    return found


# ---------------------------------------------------------------- 5 policy, 6 package, 7 phone

def check_policy(root):
    found = [] if (root / POLICY).is_file() else [f"{POLICY} is missing"]
    for n in ("PUBLISHING_RULES.md", "CONTRIBUTING.md"):
        text = (root / n).read_text(encoding="utf-8") if (root / n).is_file() else ""
        if f"({POLICY})" not in text:
            found.append(f"{n} does not link to {POLICY}")
    if not (root / GUIDE).is_file():
        found.append(f"{GUIDE} is missing")
    return found


def aapt2():
    """aapt2 of the newest installed Android build tools; None if there is none."""
    places = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    local = ROOT / "local.properties"
    if local.is_file():
        m = re.search(r"(?m)^sdk\.dir=(.+)$", local.read_text(encoding="utf-8"))
        places.append(m[1].strip().replace("\\:", ":").replace("\\\\", "\\") if m else None)
    for p in filter(None, places):
        tools = sorted(Path(p).glob("build-tools/*/aapt2*"), key=lambda t: [int(x) for x in re.findall(r"\d+", t.parent.name)])
        if tools:
            return tools[-1]
    return None


def check_apk(root, apk):
    """(findings, error): the built package contains the texts of every language."""
    tool = aapt2()
    if not tool:
        return [], "aapt2 of the Android build tools not found"
    r = subprocess.run([str(tool), "dump", "configurations", str(apk)], capture_output=True, text=True, check=False)
    if r.returncode:
        return [], "aapt2 could not read the package"
    inside = {c.strip() for c in r.stdout.split("\n")}
    return [f"{apk.name}: no texts for {x.tag}" for x in registry(root)[1:]
            if x.folder.replace("values-", "", 1) not in inside], None


# What has to be tried on a running phone or emulator for every version.
DEVICE_CHECKS = ["first-run-supported", "first-run-unsupported", "first-run-no-language", "ordered-list", "explicit-choice",
                 "system-default", "region-and-script", "android-12-or-older", "offline", "upgrade", "rtl", "font-scale",
                 "native-names", "screen-reader", "formats"]


def check_device(root):
    """(failed, missing) of the record of manual checks for the version in goze/build.gradle."""
    version = re.search(r"versionName '([^']+)'", (root / "goze/build.gradle").read_text(encoding="utf-8")).group(1)
    path = root / DEVICE
    text = path.read_text(encoding="utf-8") if path.is_file() else ""
    if f"Version {version}\n" not in text:
        return [], [f"{DEVICE} has no results for version {version}"]
    section = text.split(f"Version {version}\n", 1)[1].split("\n## ", 1)[0]
    rows = dict(re.findall(r"(?m)^\| `([\w-]+)` \|[^|]*\| ([A-Z ]+?) \|", section))
    failed = [f"{c}: FAIL" for c in DEVICE_CHECKS if rows.get(c) == "FAIL"]
    missing = [f"{c}: {rows.get(c, 'no result')}" for c in DEVICE_CHECKS
               if rows.get(c) not in ("PASS", "FAIL", "NOT APPLICABLE")]
    return failed, missing


# ---------------------------------------------------------------- report

def findings(check, root):
    """Findings of a check; a file that is missing or cannot be read is one, too."""
    try:
        return check(root)
    except (OSError, ValueError, KeyError, ET.ParseError) as e:
        return [f"cannot be checked: {type(e).__name__}: {e}"]


CHECKS = [("Languages: registry, picker, resources", check_registry), ("Languages: texts and placeholders", check_texts),
          ("Languages: emergency content and reviews", check_content), ("Languages: no fixed texts or formats", check_code),
          ("Languages: English names and documents", check_english), ("Languages: policy", check_policy)]


def coverage(root):
    locales, phrases, package = registry(root), load(root, PHRASES), load(root, PACKAGE)
    english = {r: strings(root / r / "values/strings.xml") for r in RES}
    everything = [p["text"] for c in phrases["categories"] for p in c["phrases"]]
    store = [d.name for d in (root / STORE).iterdir() if d.is_dir()]
    total = sum(map(len, english.values()))
    print(f"{'tag':<9}{'language':<23}{'interface':>10}{'phrases':>9}{'package':>9}{'store':>7}")
    for x in locales:
        texts = sum(len(strings(root / r / x.folder / "strings.xml").keys() & english[r].keys()) for r in RES)
        done = sum(1 for t in everything if t.get(x.tag))
        pack = x.tag == "en" or x.tag in package.get("translations", {})
        shop = any(d.split("-")[0] == x.tag.split("-")[0] for d in store)
        print(f"{x.tag:<9}{x.english:<23}{f'{texts}/{total}':>10}{f'{done}/{len(everything)}':>9}"
              f"{'yes' if pack else '-':>9}{'yes' if shop else '-':>7}")
    print(f"\n{len(locales)} languages. Emergency phrases checked by a person: {', '.join(phrases.get('reviewed', []))}\n")


def main(argv):
    for s in (sys.stdout, sys.stderr):
        if hasattr(s, "reconfigure"):
            s.reconfigure(encoding="utf-8")
    if "--coverage" in argv:
        coverage(ROOT)
    code = 0

    def show(name, found, unknown=()):
        nonlocal code
        state = "FAIL" if found else "NOT VERIFIED" if unknown else "PASS"
        code = 1 if found else max(code, 2) if unknown and code != 1 else code
        print(f"[{state}] {name}")
        for f in [*found, *unknown]:
            print("    " + f)

    for name, check in CHECKS:
        show(name, findings(check, ROOT))
    if "--apk" in argv:
        found, error = check_apk(ROOT, Path(argv[argv.index("--apk") + 1]))
        show("Languages: package", found, [error] if error else ())
    show("Languages: checked on a phone", *check_device(ROOT))
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
