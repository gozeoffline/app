"""Tests of the language checks: the project passes, and each kind of mistake is found in a copy of it."""
import importlib.util
import json
import shutil
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
spec = importlib.util.spec_from_file_location("verify_i18n", ROOT / "scripts/verify-i18n.py")
vi = importlib.util.module_from_spec(spec)
spec.loader.exec_module(vi)

FOLDERS = [*vi.RES, "theme/java", "ask/src/main/java", "goze/src/main/java", "translate/src/main/java", "theme/res",
           "translate/src/main/assets", "ask/src/main/assets", "docs"]
FILES = [vi.POLICY, "PUBLISHING_RULES.md", "CONTRIBUTING.md", "goze/build.gradle", "goze/src/main/AndroidManifest.xml"]


class Project(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.addCleanup(self.folder.cleanup)
        self.root = Path(self.folder.name)
        for f in FOLDERS:
            shutil.copytree(ROOT / f, self.root / f, dirs_exist_ok=True)
        for f in FILES:
            (self.root / f).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / f, self.root / f)
        version = vi.re.search(r"versionName '([^']+)'", (ROOT / "goze/build.gradle").read_text(encoding="utf-8"))[1]
        rows = "".join(f"| `{c}` | what | PASS | where | day |\n" for c in vi.DEVICE_CHECKS)
        (self.root / vi.DEVICE).write_text(f"## Version {version}\n\n{rows}", encoding="utf-8")

    def change(self, name, old, new):
        path = self.root / name
        text = path.read_text(encoding="utf-8")
        self.assertIn(old, text)
        path.write_text(text.replace(old, new, 1), encoding="utf-8")

    def finds(self, check, text):
        found = check(self.root)
        self.assertTrue(any(text in f for f in found), f"{text!r} not in {found}")

    def test_the_project_passes(self):
        for name, check in vi.CHECKS:
            self.assertEqual([], check(self.root), name)

    # languages

    def test_bad_language_tags(self):
        self.change(vi.REGISTRY, '"pt-BR"', '"pt_br"')
        self.finds(vi.check_registry, "pt_br: not a canonical BCP 47 tag")

    def test_english_comes_first(self):
        self.change(vi.REGISTRY, 'new AppLocale("en", "Latn", "English", "English"),', "")
        self.finds(vi.check_registry, "English must be the first language")

    def test_names_in_another_language(self):
        self.change(vi.REGISTRY, '"العربية"', '"Arabic"')
        self.finds(vi.check_registry, "not written in Arab")

    def test_picker_and_system_settings_differ(self):
        self.change(vi.LOCALES_CONFIG, '    <locale android:name="de" />\n', "")
        self.finds(vi.check_registry, "must list the languages of AppLocale.ALL")

    def test_language_without_texts_and_texts_without_language(self):
        (self.root / vi.RES[0] / "values-de").rename(self.root / vi.RES[0] / "values-nl")
        self.finds(vi.check_registry, "values-de/strings.xml is missing")
        self.finds(vi.check_registry, "values-nl: language is not in AppLocale.ALL")

    # texts

    def test_missing_and_obsolete_texts(self):
        self.change(vi.RES[0] + "/values-tr/strings.xml", 'name="action_cancel"', 'name="action_old"')
        self.finds(vi.check_texts, "tr: action_cancel is missing")
        self.finds(vi.check_texts, "tr: action_old is obsolete")

    def test_text_that_only_turkish_has(self):
        self.change(vi.RES[0] + "/values/strings.xml", '<string name="action_cancel">Cancel</string>', "")
        self.finds(vi.check_texts, "tr: action_cancel is obsolete")
        self.finds(vi.check_texts, "action_cancel: used in the app but has no English text")

    def test_text_defined_twice(self):
        self.change(vi.RES[1] + "/values/strings.xml", "</resources>", '<string name="action_cancel">Cancel</string></resources>')
        self.finds(vi.check_texts, "action_cancel is defined twice")

    def test_placeholders_tags_and_quotes(self):
        english = "Copied %1$d of %2$s: <b>done</b>"
        for text in ("%1$d / %2$d <b>x</b>", "%1$d <b>x</b>", "%1$d %2$s <i>x</i>", "%1$d %2$s"):
            self.assertTrue(vi.mismatch(english, text), text)
        self.assertEqual([], vi.mismatch(english, "<b>fertig</b> %2$s, %1$d"))
        self.assertTrue(vi.escaping("l'heure"))
        self.assertTrue(vi.escaping("@name"))
        self.assertEqual([], vi.escaping("l\\'heure \\\"x\\\""))

    def test_unnumbered_placeholders(self):
        self.change(vi.RES[0] + "/values/strings.xml", ">Cancel<", ">%s of %s<")
        self.finds(vi.check_texts, "several placeholders need positions")

    # emergency content

    def test_missing_phrase(self):
        data = json.loads((self.root / vi.PHRASES).read_text(encoding="utf-8"))
        del data["categories"][0]["phrases"][0]["text"]["fr"]
        (self.root / vi.PHRASES).write_text(json.dumps(data), encoding="utf-8")
        self.finds(vi.check_content, "fr is missing")

    def test_review_without_a_record(self):
        data = json.loads((self.root / vi.PHRASES).read_text(encoding="utf-8"))
        data["reviewed"].append("de")
        (self.root / vi.PHRASES).write_text(json.dumps(data), encoding="utf-8")
        self.finds(vi.check_content, "de is marked as reviewed")
        self.change(vi.GUIDE, "|---|---|---|---|\n", "|---|---|---|---|\n| de | emergency phrases | A. Person, nurse | 2026-12-14 |\n")
        self.assertEqual([], vi.check_content(self.root))

    def test_card_with_other_numbers_or_missing(self):
        cards = (self.root / vi.PACKAGE).parent / "cards"
        card = cards / "de_cpr-adult.md"
        card.write_text(card.read_text(encoding="utf-8").replace("100", "10", 1), encoding="utf-8")
        self.finds(vi.check_content, "de: cards/de_cpr-adult.md does not have the numbers")
        self.assertEqual(vi.card_numbers("٣٠ و2"), [2, 30])
        (cards / "fr_burns.md").unlink()
        self.finds(vi.check_content, "fr: card file cards/fr_burns.md is missing")

    # code

    def test_fixed_texts_in_the_code(self):
        for code in ('p.text("SORU", 8);', 'v.setText("Save the file");', 'Ui.hint(v, ok ? getString(R.string.a) : "Not saved");',
                     'b.setContentDescription("Kapalı");'):
            self.assertTrue(vi.code_findings("A.java", code), code)
        for code in ("v.setText(getString(R.string.a));", 'Ui.iconButton(this, "stop", getString(R.string.a));',
                     'v.setText("Goze");', '// v.setText("Save the file");', 'v.setText(a + " · " + b);',
                     '// i18n-ok: a file name\nv.setText("Read me");'):
            self.assertEqual([], vi.code_findings("A.java", code), code)

    def test_formats_and_directions(self):
        for code in ("s.toLowerCase()", 'String.format("%d", 1)', 'new SimpleDateFormat("d MMM")', "g = Gravity.LEFT;",
                     "p.leftMargin = 3;", "v.setTextDirection(View.TEXT_DIRECTION_LOCALE);"):
            self.assertTrue(vi.code_findings("A.java", code), code)
        for code in ("s.toLowerCase(Locale.ROOT)", 'String.format(Locale.ROOT, "%d", 1)', "g = Gravity.START;"):
            self.assertEqual([], vi.code_findings("A.java", code), code)

    # English as the project language

    def test_turkish_names(self):
        for name, text in (("goze/src/main/java/core/goze/AyarlarActivity.java", ""), ("docs/kurulum_dosya.md", ""),
                           ("a/B.java", "int sayfa = 1;"), ("a/B.java", "// geçici dosya"), ("docs/ö.md", ""), (".gitignore", "modeller/"),
                           ("docs/plan.md", "Bunu sonra yapacağız.")):
            self.assertTrue(vi.english_findings(name, text), name)
        self.assertTrue(vi.english_findings("a/B.java", "    boolean var = f.exists();"))
        self.assertTrue(vi.english_findings("a/B.java", "    int measure(File f, int is) {"))

    def test_translations_and_quotes_are_allowed(self):
        self.assertEqual([], vi.english_findings("goze/src/main/res/values-tr/strings.xml", "Ayarlar dosya"))
        self.assertEqual([], vi.english_findings("README.tr.md", "Uygulama ve ayarlar"))
        self.assertEqual([], vi.english_findings("ask/src/main/assets/packages/emergency/cards/tr_burns.md", "Yardım için"))
        self.assertNotEqual([], vi.english_findings("ask/src/main/assets/packages/emergency/cards/burns.md", "Yardım için"))
        self.assertEqual([], vi.english_findings("a/B.java", 'String s = "Sayfa yok"; // "Ayarlar"'))
        self.assertEqual([], vi.english_findings("a/B.java", "public final class ModelStore {}"))

    # policy and record of manual checks

    def test_damaged_files_are_findings(self):
        for _, check in vi.CHECKS[:3]:
            (self.root / vi.PHRASES).write_text("{", encoding="utf-8")
            (self.root / "goze/src/main/res/values/strings.xml").write_text("<resources>", encoding="utf-8")
            (self.root / vi.REGISTRY).unlink(missing_ok=True)
            self.assertIn("cannot be checked", vi.findings(check, self.root)[0])

    def test_policy_must_be_linked(self):
        self.change("CONTRIBUTING.md", f"({vi.POLICY})", "(x)")
        self.finds(vi.check_policy, "CONTRIBUTING.md does not link")
        (self.root / vi.POLICY).unlink()
        self.finds(vi.check_policy, "is missing")

    def test_new_version_needs_new_device_checks(self):
        self.assertEqual(([], []), vi.check_device(self.root))
        self.change(vi.DEVICE, "| `offline` |", "| `x` |")
        self.assertEqual(([], ["offline: no result"]), vi.check_device(self.root))
        self.change("goze/build.gradle", "versionName '", "versionName '9")
        self.assertTrue(vi.check_device(self.root)[1])

    def test_failed_device_check(self):
        text = (self.root / vi.DEVICE).read_text(encoding="utf-8")
        line = next(s for s in text.splitlines() if s.startswith("| `rtl` |"))
        self.change(vi.DEVICE, line, line.replace("| PASS |", "| FAIL |"))
        self.assertEqual(["rtl: FAIL"], vi.check_device(self.root)[0])

    def test_text_over_a_package_limit(self):
        package = json.loads((ROOT / vi.PACKAGE).read_text(encoding="utf-8"))
        self.assertEqual([], vi.check_limits(package))
        # the Tamil title of 0.4, 69 characters: Ask could not open in Tamil
        package["translations"]["ta"]["cards"][1]["title"] = "\u0baa" * 69
        package["translations"]["de"]["suggestions"] = ["x"] * 9
        found = vi.check_limits(package)
        self.assertEqual(2, len(found))
        self.assertIn("ta: title of cards/ta_cpr-child.md has 69 characters, at most 60", found[1])
        self.assertIn("de: more than 8 suggestions", found[0])
        # Java counts UTF-16 units: a character outside the BMP counts twice
        self.assertEqual(2, vi.java_length("\U0001F600"))


if __name__ == "__main__":
    unittest.main()
