# Checks on a phone

What no script can judge is tried on a phone or an emulator before every version, with the package that is to be
published. `python scripts/verify-i18n.py` and the release gate read the table of the version in `goze/build.gradle`:
a missing row or any result other than `PASS` or `NOT APPLICABLE` blocks the release.

Write only what was really done. A check that was not done is `NOT VERIFIED`; one that failed is `FAIL` until the fault
is fixed and the check repeated. Do not copy the results of an earlier version.

## What to try

| Check | Expected |
|---|---|
| `first-run-supported` | The phone has a language of Goze: the app starts in it and asks nothing. |
| `first-run-unsupported` | It has none: the language screen opens, English is selected, "back" continues in English. |
| `first-run-no-language` | The phone names no language: the same. |
| `ordered-list` | The first language of the phone is missing in Goze, the second is there: the app starts in the second. |
| `explicit-choice` | A chosen language applies to every open screen and stays after a restart and a change of the phone's language. |
| `system-default` | Choosing "System default" follows the phone again; the question does not come back. |
| `region-and-script` | `es-MX` gives Spanish; Traditional Chinese does not give Simplified Chinese. Debug builds: `LanguageCheckActivity`. |
| `android-12-or-older` | The above on a phone where the app, not Android, keeps the choice (Android 7–12). |
| `offline` | All of this in airplane mode. |
| `upgrade` | Installed over the previous build: chats, settings, models, packages and language are still there. |
| `rtl` | A right-to-left language: layout, mixed texts, numbers; then back to a left-to-right one. |
| `font-scale` | Largest system font: nothing cut, every button reachable. |
| `native-names` | Names on the language screen are the same, in the same order, in several languages of the app. |
| `screen-reader` | TalkBack: order, names, selected state; the focus stays on the chosen language. |
| `formats` | Dates, numbers and percentages as written in the language, also in the PDF. |

## Version 0.6

Where: **A16** is an Android 16 emulator (API 36, 1080 × 2400, Google Play image, airplane mode), **A7** an Android 7.0
emulator (API 24, 720 × 1280, Google APIs image). The A7 image cannot run arm64 code, so its package was the same debug
build without the native libraries. No physical phone was used for this table.

Builds: every row was done on 2026-12-30 with the debug build of version 0.6 (version code 6); `upgrade` installed it over
the debug build of the tag `v0.5`. On A7 the phone's languages were changed in Android's own language settings.

| Check | What was done | Result | Where | Date |
|---|---|---|---|---|
| `first-run-supported` | Fresh installation with `es-MX`: Spanish, no question | PASS | A16 | 2026-12-30 |
| `first-run-unsupported` | Fresh installation with `fi-FI` and `zh-TW`: question, English selected; "back" gives English | PASS | A16, A7 | 2026-12-30 |
| `first-run-no-language` | Fresh installation with the locale list `und`: question, English selected; "back" gives English | PASS | A16 | 2026-12-30 |
| `ordered-list` | `fi-FI, de-DE`: German, no question | PASS | A16, A7 | 2026-12-30 |
| `explicit-choice` | A16: Arabic from the home screen, Japanese from the Ask settings; A7: Arabic from the Ask settings, then Turkish. Screens behind the language screen changed; kept after a restart and after a change of the phone's language (A16 to `en-US`, A7 to `de-DE`) | PASS | A16, A7 | 2026-12-30 |
| `system-default` | A16: French under `fr-FR`, then Urdu after changing the phone to `ur-PK`; A7: German under `de-DE`, then English after changing the phone to `fi-FI`. No new question | PASS | A16, A7 | 2026-12-30 |
| `region-and-script` | `LanguageCheckActivity`: 26 locales, none wrong; `zh-TW` asks instead of giving Simplified Chinese | PASS | A16, A7 | 2026-12-30 |
| `android-12-or-older` | The rows marked A7; an old saved `tl` opens in Filipino; the language screen keeps the chosen language (German) when the phone's list changes while it is open | PASS | A7 | 2026-12-30 |
| `offline` | Every check on A16 was made in airplane mode; Face to face between Arabic and Urdu without a model, both directions | PASS | A16 | 2026-12-30 |
| `upgrade` | Over the 0.5 debug build: chat, answer length, target language, model files, an added package, saved phrases and language (`pt-BR`) kept; 9 files with the same MD5 | PASS | A16 | 2026-12-30 |
| `rtl` | Urdu: home, Ask, cards, a card, Models and sharing; Urdu to Chinese six times; English to Arabic on the language screen; Face to face between Arabic and Urdu; Arabic PDF | PASS | A16 | 2026-12-30 |
| `font-scale` | 200 % in German: home, Translate, Emergency talk, Face to face, Ask, a card, language screen, Models and sharing. Left as in 0.5: "Notfall-Verständigung" breaks inside the word without a hyphen; the language list of Emergency talk is shortened with "…" | PASS | A16 | 2026-12-30 |
| `native-names` | Names on the language screen compared with the registry in English, Turkish, Japanese, Arabic, Kurdish and Chinese: 30 of 30, same order | PASS | A16 | 2026-12-30 |
| `screen-reader` | TalkBack on the normal and the first-run language screen: order (title or explanation, search, phone language, languages), names, selected state; after a choice with a double tap the focus stays on the chosen language | PASS | A16 | 2026-12-30 |
| `formats` | PDF in Portuguese (Brazil) and Arabic; sharing page for 12 `Accept-Language` headers (`zh-TW` and `fi-FI` give English, `pt-PT` gives Portuguese (Brazil)) | PASS | A16 | 2026-12-30 |

The release build of version 0.6 (`assembleRelease` on Windows, signed with a test key) was also tried on A16 in airplane
mode: first-run language screen, home, Ask, a card, Ask settings, Translate with the test engine, Emergency talk and
Face to face, Models and sharing, Arabic and Turkish. No crash. The APK that is published, the one of the release gate
on GitHub signed afterwards, was installed on A16 in airplane mode on 2027-01-01, after the copy signed with a test key
was removed: first-run language screen (the emulator's language, Finnish, is not one of Goze's), notification
permission, home, Ask, a card, Ask settings, Translate, text shared to Translate, the text selection menu with the test
engine, Emergency talk, Face to face, Models and sharing, and home in Arabic. No crash, no ANR; the package is not
debuggable.

Not covered: TalkBack on Android 7–12, Android 8–15 in this version, real models (A16 is x86_64 and runs none; the
changes to the prompt and the cards were measured on a computer and on a phone), and two real phones sharing models.

## Version 0.5

Where: **A16** is an Android 16 emulator (API 36, 1080 × 2400, Google Play image, airplane mode), **A7** an Android 7.0
emulator (API 24, 720 × 1280, Google APIs image). The A7 image cannot run arm64 code, so its package was the same debug
build without the native libraries. No physical phone was used for this table.

Builds: most A16 rows were done with debug builds of the 0.5 candidate on 2026-12-21, before the fixes for Ask in six
languages (#36), the model card buttons (#37), long card titles (#38) and the TalkBack focus (#39). The rows those fixes
touch were repeated after them: `font-scale` after #37 and #38; Ask opened in all 30 languages after #36; the language
screen (`screen-reader`, `explicit-choice`, `rtl`, `first-run-unsupported`) and every A7 row with the build of #39 and
version 0.5.

| Check | What was done | Result | Where | Date |
|---|---|---|---|---|
| `first-run-supported` | Fresh installation with `es-MX`: Spanish, no question | PASS | A16 | 2026-12-21 |
| `first-run-unsupported` | Fresh installation with `fi-FI` and `zh-TW`: question, English selected; "back" gives English | PASS | A16, A7 | 2026-12-21 |
| `first-run-no-language` | Fresh installation with the locale list `und`: question, English selected | PASS | A16 | 2026-12-21 |
| `ordered-list` | `fi-FI, de-DE`: German, no question | PASS | A16, A7 | 2026-12-21 |
| `explicit-choice` | A16: Arabic from the Ask settings, Japanese from the home screen, then Hindi, Chinese, Turkish; A7: Arabic. Screens behind the language screen changed; kept after a restart and after a change of the phone's language | PASS | A16, A7 | 2026-12-21 |
| `system-default` | A16: French under `fr-FR`, then Urdu after changing the phone to `ur-PK`; A7: German under `fi-FI, de-DE`, English after German was removed. No new question | PASS | A16, A7 | 2026-12-21 |
| `region-and-script` | `LanguageCheckActivity`: 26 locales, none wrong; `zh-TW` asks instead of giving Simplified Chinese | PASS | A16, A7 | 2026-12-21 |
| `android-12-or-older` | The rows marked A7; an old saved `tl` opens in Filipino; the language screen keeps the chosen language when the phone's list changes while it is open | PASS | A7 | 2026-12-21 |
| `offline` | Every check on A16 was made in airplane mode; Face to face between Arabic and Urdu without a model, both directions | PASS | A16 | 2026-12-21 |
| `upgrade` | Over the 0.4 debug build: chat, answer length, target language, model files, package, saved phrases and language (`pt-BR`) kept; 9 files with the same MD5 | PASS | A16 | 2026-12-21 |
| `rtl` | Urdu: home, Ask, cards, a card, Models and sharing; Urdu to Chinese six times; English to Arabic on the language screen; Face to face between Arabic and Urdu; Arabic PDF | PASS | A16 | 2026-12-21 |
| `font-scale` | 200 % in German: home, Translate, Emergency talk, Face to face, Ask, a card, language screen, Models and sharing. Found and fixed: Details squeezed into single letters (#37), card title cut off (#38). Left: "Notfall-Verständigung" breaks inside the word without a hyphen; the language list of Emergency talk is shortened with "…" | PASS | A16 | 2026-12-21 |
| `native-names` | Names on the language screen compared with the registry in English, Turkish, Japanese, Arabic, Kurdish and Chinese: 30 of 30, same order | PASS | A16 | 2026-12-21 |
| `screen-reader` | TalkBack on the normal and the first-run language screen: order, names, selected state. Found and fixed: after a choice the focus went to the search field (#39); it now stays on the chosen language | PASS | A16 | 2026-12-21 |
| `formats` | PDF in Portuguese (Brazil) and Arabic; sharing page for 11 `Accept-Language` headers (`zh-TW` alone gives English, `pt-PT` gives Portuguese (Brazil)) | PASS | A16 | 2026-12-21 |

Not covered: the release build (only debug builds were tried), TalkBack on Android 7–12, Android 8–15, a Tamil PDF,
real models (A16 is x86_64 and runs none; the changes to the prompt and the cards were measured on a phone), and two real
phones sharing models.

## Version 0.4

Where: **A16** is an Android 16 emulator (API 36, 720 × 1600, Google image), **A7** an Android 7.0 emulator (API 24). The
A7 image cannot run arm64 code, so its package was the same build without the native libraries. No physical phone was
used for this table.

| Check | What was done | Result | Where | Date |
|---|---|---|---|---|
| `first-run-supported` | Fresh installation with `es-MX`: Spanish, no question | PASS | A16 | 2026-12-14 |
| `first-run-unsupported` | Fresh installation with `fi-FI` and `zh-TW`: question, English selected; "back" gives English | PASS | A16, A7 | 2026-12-14 |
| `first-run-no-language` | Fresh installation with the locale list `und`: question, English selected | PASS | A16 | 2026-12-14 |
| `ordered-list` | `fi-FI, de-DE`: German, no question | PASS | A16, A7 | 2026-12-14 |
| `explicit-choice` | Arabic, German, Korean, Japanese chosen; kept after a restart; screens behind the language screen changed too | PASS | A16, A7 | 2026-12-14 |
| `system-default` | With `fi-FI`: English, no new question; after changing the phone to `ur-PK`: Urdu | PASS | A16, A7 | 2026-12-14 |
| `region-and-script` | `LanguageCheckActivity`: 26 locales, none wrong | PASS | A16, A7 | 2026-12-14 |
| `android-12-or-older` | The rows marked A7; an old saved `tl` opens in Filipino | PASS | A7 | 2026-12-14 |
| `offline` | Every check on A16 was made in airplane mode; Face to face: phrases and answers in both directions without a model | PASS | A16 | 2026-12-14 |
| `upgrade` | Over the build before the English names: chat, answer length, target language (`tl`), model files, language (`pt`, `tr`) kept; a choice saved by Android 12 moves to the system | PASS | A16 | 2026-12-14 |
| `rtl` | Arabic and Urdu: home, Ask, chats, Emergency talk, language screen; Persian and Arabic PDF; Urdu to Chinese six times; Face to face between Arabic and Urdu | PASS | A16 | 2026-12-14 |
| `font-scale` | 200 % in German: home, Translate, Emergency talk, Models and sharing, language screen; in Urdu: language screen, Ask; Face to face in German on 360 × 640 dp, and at 130 % in all 30 languages | PASS | A16 | 2026-12-14 |
| `native-names` | Accessibility tree compared with the registry in English, Turkish, Japanese, Arabic, Kurdish and Chinese | PASS | A16 | 2026-12-14 |
| `screen-reader` | TalkBack gestures on the first-run and the normal language screen, and on the turned half of Face to face | PASS | A16 | 2026-12-14 |
| `formats` | PDF in German, Arabic, Persian, Tamil and French; sharing page for 11 `Accept-Language` headers | PASS | A16 | 2026-12-14 |

The release build (`assembleRelease`, signed with a test key, 1080 × 2160) was also tried on A16 in airplane mode on
2026-12-14: every main screen in English and Turkish, the translation model imported through the system's file picker and
verified, progress and result shown in the card of the model, four real translations. No crash. One translation from
Turkish left a word untranslated ("Yol kapalı" → "Yol está cerrado"). The chat model was not tried in this build.

A later debug build (language of the text recognized, kind of a model checked) was tried on A16 in airplane mode on
2026-12-14: the translation model refused as chat model and imported in its own place; "Yol kapalı" now gives
"El camino está cerrado"; a German text goes to Turkish. The model still makes mistakes in short sentences about the body:
"Kolum ağrıyor" (my arm hurts) gave "Me duele el muslo" (my thigh hurts).

Not covered: Android 8–12 other than by the A7 rows, languages read aloud by an offline voice, and answers of the models
in every language. In Face to face the speech recognition of A16 was real for English (package missing, refused, installed;
a spoken sentence in airplane mode); other languages were tried with a stand-in. The translation in it was real on an
Android 16 phone, one message in each direction between Turkish and German.
Whether a translation is right is not judged here; see
[localization.md](localization.md#reviews).

## Android 8–15 (2026-12-23, 15 on 2026-12-24)

Not part of a version table: a smoke test of `main` at e0ad09e (debug build) on Google APIs x86_64 emulators,
1080×2400, English, on-screen navigation bar. Images without ARM translation (8.0, 9, 13) got the APK without native
libraries; with no model installed the app uses the echo engine there and everywhere else, so no translation or chat
model ran.

| Android | Result |
|---|---|
| 8.0 (API 26) | PASS |
| 9 (API 28) | PASS |
| 11 (API 30) | PASS, with native libraries |
| 12 (API 31) | PASS, with native libraries |
| 13 (API 33) | PASS |
| 14 (API 34) | PASS, with native libraries |
| 15 (API 35) | PASS, with native libraries; `main` at 1af0086 plus the change of this row |

On each: home, Models and sharing, language screen, licenses, receive, download, Ask (chat, history, settings),
Translate and Emergency talk opened without a crash; text shared to Translate landed in its input; the text selection
menu translated; Face to face with stand-in speech and translator showed the German side turned 180°; the Wi-Fi sharing
page answered with the right code and gave 404 for a wrong one; `LanguageCheckActivity` had 0 of 26 wrong; the
navigation bar keys were visible; no crash, ANR, foreground service or security error in the logs. On 13 and 14 the
home screen asked for the notification permission. On 15 (apps targeting API 35 are drawn edge to edge) no content
was under the status or navigation bar, and Translate without a model read the same in English, Turkish and Arabic.

Not covered: real models, speech, TalkBack, right-to-left, large fonts and language changes on these versions (done on
Android 7.0 and 16, see the version tables above), and phones from other makers.
