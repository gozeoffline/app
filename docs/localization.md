# Localization

How Goze handles languages, and how to add or correct a translation. The requirements are in
[INTERNATIONALIZATION_RULES.md](../INTERNATIONALIZATION_RULES.md); this page describes how the app meets them.

## Languages

`AppLocale.ALL` in [theme/java/core/goze/theme/AppLocale.java](../theme/java/core/goze/theme/AppLocale.java) is the
only list. Each entry has a BCP 47 tag, the script, the native name, the English name and the name used in the
translation prompt. The language screen, the resource folders, `res/xml/locales_config.xml`, the emergency phrases and
the built-in Ask package must match it; `python scripts/verify-i18n.py` checks that, `--coverage` prints a table.

A language is listed only when the whole interface is translated. The threshold is therefore 100 % of the texts: there
are no accepted gaps.

## Which language the app uses

1. The language chosen for Goze, in the app or in the system settings of Android 13 and later.
2. Otherwise the first language of the phone's ordered list that Goze has. The region may differ (`es-MX` gets
   Spanish, `pt-PT` gets Brazilian Portuguese), the script may not (`zh-TW` does not get simplified Chinese). The
   script of a locale comes from the CLDR data of the phone.
3. Otherwise English. On the first start the language screen opens, with English selected; going back continues in
   English. It is shown by itself only once.

The choice is stored in one place: `LocaleManager` on Android 13 and later, a preference before that. A choice made on
an older Android moves to the system after the phone is updated. Nothing is sent anywhere to find the language.

The languages for translation and for voices are separate from this. Translate and Emergency talk offer the same
languages, because the translation model knows all of them. Translate remembers its target; Emergency talk starts with
"I don't know their language" and keeps the chosen one only while its screens are open. The text language of a chat is
whatever the user writes in.

In Face to face each half of the screen is in the language of the person it faces, independent of the language of the
app (`Ui.inLanguage`). Phrases, translation, speech recognition and reading aloud are looked up separately for each
language: what the phone cannot do for a language is not offered there, the phrases always are.

## The language screen

It opens with the globe button on the home screen and from the settings of Ask. Every language is shown under its own
name in its own script, whatever the interface language is; the localized name stands below it. No flags.

Order: the phone's language (system default), English, then the native names in the root collation of Unicode (CLDR).
The order is written down in `AppLocale.ALL` instead of sorted on the phone, so it is the same everywhere. To check it:
`new Intl.Collator("und")` in a browser console sorts the same way. The search finds native, English and localized
names and codes, and ignores case and accents.

## Where the texts are

| Text | Place |
|---|---|
| Interface | `values*/strings.xml` in `goze/`, `ask/` and `translate/` (`src/main/res`) |
| Emergency phrases | `translate/src/main/assets/phrases/emergency.json` |
| Built-in Ask package | `ask/src/main/assets/packages/emergency/manifest.json` |
| Store listing | `fastlane/metadata/android/` |

English (`values/`) is the source. Folders are named after the tag: `values-de`, `values-pt-rBR`, `values-b+zh+Hans`.
Indonesian is `values-in`, because Android looks for its old code.

## Correcting or adding texts

1. Write a JSON file with key → text, as plain text: `{"action_copy": "Kopieren"}`.
2. Run `python scripts/import-translations.py de file.json`. It escapes the texts, checks placeholders and HTML tags
   and writes them to the right folder.
3. Run `python scripts/verify-i18n.py`, look at the screens, and open a pull request. Say whether you are a native
   speaker and which texts you checked.

When an English text changes its meaning, change all its translations in the same pull request. The checks cannot
notice this.

Each emergency phrase has a `number` that stays with it for good, so that a phrase can be named by its number in any
language. A new phrase takes `nextNumber`, and `nextNumber` goes up by one. A removed phrase goes to `retiredNumbers`
with its number and id, and its number is never given again. When the meaning of a phrase changes, it takes a new
number and the old one is retired; a better wording of the same meaning keeps its number. The checks refuse a missing
or repeated number, a number that belongs to nothing, and a number that the latest release gave to another phrase.

For a new language translate all texts, the emergency phrases and the built-in package, then add the language to
`AppLocale.ALL` and `locales_config.xml` at its place in the order. If it has the script of none of the existing
languages, check on a phone that the letters are drawn.

### Writing texts

- English texts are short and plain. One text is one complete sentence or label; never join translated pieces.
- Several placeholders are numbered (`%1$s of %2$s`), so that a translation can change the order.
- No text in the code. If a literal is right, say why on the line above: `// i18n-ok: reason`.
- Keys are English and say where the text is used: `share_wifi_title`.
- Numbers, dates and percentages are formatted with the locale (`AppLanguage.percent`, `NumberFormat`, `DateFormat`);
  technical text uses `Locale.ROOT`.
- Use `start` and `end`, not left and right. File names, sizes and addresses inside a sentence go through `Ui.isolate`.
- Text that may be in another language than the interface gets `Ui.useContentDirection`.

### Glossary

| Term | Meaning | In translations |
|---|---|---|
| Goze | name of the app | never translated, always in Latin letters |
| Ask | the chat assistant | a short imperative: "ask" (`product_ask`) |
| Translate | the translator | a short imperative (`product_translate`) |
| Emergency talk | phrases to show to rescuers or to somebody you help | communication in an emergency, not a phone call |
| Face to face | two people talk over one phone | in person, not a video call |
| package | file that sets what Ask is for | the word for a parcel or bundle, not "app" |
| card | a page of information in a package | like an index card, not a bank card |
| model | the AI file that answers or translates | the usual technical word |
| share / get | give files to, or receive them from, a nearby phone | not "upload" or "download from the internet" |
| read aloud | the phone speaks the text | |
| voice typing | the phone writes what is said | not a voice message |
| offline | without internet | "without internet" if the language has no common word |
| machine translation | nobody has checked this translation | must stay recognizable as a warning |

Address the reader politely but simply. Technical names (Wi-Fi, SHA-256, GGUF, Quick Share, file names) stay. Texts say
"local emergency number" and name none: it differs between countries.

## Reviews

All translations, Turkish included, were drafted by a large AI model. Languages that most need a native speaker:
Amharic, Pashto, Kurdish, Nepali, Marathi, Telugu, Tamil, Swahili.

Emergency phrases can affect somebody's safety. The app marks them as machine translation until a person who speaks the
language natively, and can judge medical wording, has compared every phrase with the English text. That person is added
to this table in the same pull request that adds the language to `reviewed` in `emergency.json`; the checks refuse one
without the other.

Questions for an injured person can be answered with Yes or No, by pointing or with the fingers, so that no answer depends
on the translation model. Neither the speaker nor the other person is given a gender where the language allows it. First
aid instructions ("do not move", "press here") are not among the phrases: they need a medical source first.

| Language | Content | Reviewer | Date |
|---|---|---|---|

## Names that stay

The first versions were written in Turkish. Names that installed copies use cannot change without losing data, so they
are kept in one place each:

| What | Where | If it changed |
|---|---|---|
| files, preferences, chat database (`sohbet.gguf`, `paketler/`, `ayarlar` …) | `StoredNames.java` | chats, models and settings would be lost |
| launcher entry `AnaEkranActivity` | alias in `AndroidManifest.xml` | icons on home screens would disappear |
| shortcut ids `sor`, `cevir` | `res/xml/shortcuts.xml` | pinned shortcuts would stop working |
| sharing list `/CODE/liste` | `LocalServer`, `ReceiveActivity` | older versions could not receive from newer ones |
| language keys `tl`, `zh`, `pt` in saved files and packages | `AppLocale.byTag` | phrases prepared on the phone would be lost; older packages would show English |

New names are English. Do not add to this list.

## Known limits

- The store listing exists in English and Turkish only.
- The translation model makes serious mistakes in short sentences about injuries. Face to face tells it the language of
  the sentence, which helps: of 150 translations between Turkish and English, German or Arabic, 17 still had a wrong
  meaning, 29 without it (Hy-MT3 1.8B Q4_K_M, 2026-12-14, judged by an AI model; `benchmarks/README.md`). Other language
  pairs were not measured. The ready phrases do not go through the model.
- Reading aloud in Ask uses a voice for the interface language, also if the answer is in another language.
- Reading aloud and voice typing work only in languages for which the phone has offline voices and recognition. When a
  voice is missing, Ask and Translate offer the screen where the phone's voice engine downloads voices. Google's engine
  offered offline voices for 26 of the 30 languages, not for Kurdish, Persian, Pashto and Amharic (Android 16 emulator,
  2026-12-18). Another engine, for example eSpeak NG from F-Droid, may add some of them; Goze uses any installed voice
  that needs no internet. Goze has no voice of its own: the common open voices (Piper) need eSpeak NG, which is
  GPL-3.0.
