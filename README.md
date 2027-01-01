# Goze

*Offline AI for Everyone.*

**Offline translation and emergency assistant for Android.** Free, no ads, no account. Everything runs on the phone:
what you type never leaves it, and it keeps working without internet or mobile network.

*Göze* is Turkish for a spring, the place where water comes out of the ground: the source.

> Status: early (0.6). Tested on one phone so far (Helio G99, 12 GB RAM, Android 16). Expect rough edges.

## What it does

One app; its parts share the same on-device models:

- **Ask**: a chat assistant built first for emergencies and disasters (earthquake, fire, flood, accident, getting
  lost). It puts safety first, answers in short numbered steps and tells you to call emergency services; it is told
  never to invent phone numbers or addresses. Chats stay on the phone and can be searched, renamed and deleted.
  Answers can be saved as PDF or read aloud. Voice input uses only on-device speech recognition (Android 12+).
  What Ask focuses on comes from a **package** (see below); the built-in one is *Emergency*.
- **Translate**: 30 languages (Amharic, Arabic, Bengali, Chinese, English, Filipino, French, German, Hindi,
  Indonesian, Italian, Japanese, Korean, Kurdish, Marathi, Nepali, Pashto, Persian, Polish, Portuguese, Russian,
  Spanish, Swahili, Tamil, Telugu, Thai, Turkish, Ukrainian, Urdu, Vietnamese). Works from the share menu and from the text selection menu of other apps.
  "Alternative translation" gives a different wording on request. Read aloud uses only installed offline voices.
- **Emergency talk**: ready-made phrases (medical, helping, search and rescue, needs, people and places) to talk to rescue
  and medical teams, or to somebody you help, in their language. A phrase opens *Face to face*: the phone lies between two people and each half of the
  screen faces one of them, in their own language. Both can answer with a phrase, with Yes / No, or by speaking. The
  phrases are built in for all 30 languages and need neither a model nor the microphone; speaking needs the translation
  model and on-device recognition for the language (Android 12+). No translation has been reviewed by a qualified person
  yet, so all are marked as machine translation.
- **Models and sharing**: download the models, import them from a file, check them, and pass the app and its models to a nearby phone
  without internet (see [Phone to phone](#phone-to-phone)).

**Ask can be wrong.** In a life-threatening situation, call your local emergency number.

## Privacy

- Ask and Translate contain no network code. The `INTERNET` permission is used by the local Wi-Fi sharing server
  and by **Download** on a model card, which fetches that model file from Hugging Face over HTTPS (a fixed revision;
  only Hugging Face addresses are followed) and sends nothing else. On a connection that may be charged by data,
  Goze asks first.
- No analytics, no crash reporting, no account.
- Cloud backup and device-to-device transfer of app data are turned off. Deleted chats are overwritten in the
  database (`secure_delete` + `VACUUM`). The keyboard is asked not to learn from what you type in Ask, and the app is
  hidden in the recent-apps screenshot (Android 13+).
- Other apps can use the models through Goze's services (see [For app developers](#for-app-developers)); the
  services keep no history.

## Requirements

- Android 7.0 (API 24) or newer, 64-bit ARM (`arm64-v8a`).
- Storage: about 2 GB for the translation model, 2.9 GB for the chat model.
- Memory: both models loaded take about 4 GB. On phones with less than 7 GB of RAM Goze keeps only one model
  loaded at a time and swaps when you switch between Ask and Translate.

## Install

Download `goze-X.Y.apk` from [Releases](https://github.com/gozeoffline/app/releases) and open it on the phone; Android
asks you to allow installing apps from the app you opened it with. Then get the models: see [Models](#models).

Releases are signed with the certificate whose SHA-256 is
`a6a9f4be51e0d418b36e46f76bf63d3bf4894a4c2d32e291309210677233a304`.
[Checking a release](docs/releasing.md#checking-a-release) shows how to check that an APK is the one GitHub Actions
built from its tag.

## Models

The models are not inside the APK. Goze uses [llama.cpp](https://github.com/ggml-org/llama.cpp) with GGUF files:

| Used by | File | Source | Size | License |
|---|---|---|---|---|
| Translate | `Hy-MT3-1.8B-Q8_0.gguf` | [tencent/Hy-MT3-1.8B-GGUF](https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF) | 1.91 GB | Apache-2.0 |
| Ask | `gemma-4-E2B-it-Q4_0.gguf` | [ggml-org/gemma-4-E2B-it-GGUF](https://huggingface.co/ggml-org/gemma-4-E2B-it-GGUF) | 2.84 GB | Apache-2.0 |

To install: in Goze open **Models and sharing → Download** on the model's card. The download resumes after a dropped
connection, and the file is kept only if its SHA-256 is that of the official file. Or download the file yourself and
use **Import** on the card (Goze compares its SHA-256 with the official files it knows and shows the result), or get
both from a phone that already has them.

## Phone to phone

Built for places where there is no internet: one phone with Goze can give the app and the models to others.

- **Wi-Fi**: in *Models and sharing*, tap *Share over Wi-Fi*. The screen shows an address, a QR code and a 6-digit code.
  The other phone joins the same Wi-Fi or the first phone's hotspot (no internet needed), opens the address in a
  browser, installs the APK, then taps *Load the models into Goze*. If that link doesn't open Goze, use
  **Get from a nearby phone** and type the code. Downloads resume after a dropped connection, and Goze checks every
  model's SHA-256 before using it; a file that doesn't match a known official model is deleted.
- **Quick Share / Bluetooth**: sends the APK or a model through the system share sheet. Bluetooth is very slow for
  models.

The sharing page is plain HTTP on the local network: a browser cannot trust a certificate for a local IP address,
and a self-signed one shows a full-page warning. Integrity comes from the SHA-256 check inside Goze, not from the
connection. The page is only reachable with the 6-digit code; share only on networks you trust.

## Ask packages

A package changes what Ask is for: its welcome text, suggested questions, extra instructions for the model and
information cards that open without the model. Packages contain no code, only JSON and Markdown, and can be
translated. Format and limits: [packages/README.md](packages/README.md), example in
[packages/example](packages/example).

## For app developers

Goze exposes its models as bound services, so your app can translate or chat on-device without shipping a model.
The contract is in [contract/core/goze/api](contract/core/goze/api) (AIDL). New methods are only ever added at the
end.

| Action | Interface | Callbacks |
|---|---|---|
| `core.goze.TRANSLATE` | `ITranslationService`: `translate`, `translateWithOption` (API 2), `translateFrom` (API 3), `cancel`, `isModelReady`, `apiVersion` | `ITranslationCallback`: `onPartial`, `onDone`, `onError` |
| `core.goze.CHAT` | `IChatService`: `chat(requestId, roles[], contents[], cb)`, `cancel`, `isModelReady`, `apiVersion` | `IChatCallback` |

Copy the `.aidl` files into your project under the same package, declare
`<queries><package android:name="core.goze" /></queries>` in your manifest and bind with
`new Intent("core.goze.TRANSLATE").setPackage("core.goze")`. `targetLanguage` is an English language name
(`"Turkish"`). If you know the language of the text, use `translateFrom`: the model then makes fewer mistakes in short
sentences. Text arrives in pieces through `onPartial`. Request ids must be unique per app while a request is running. One
request runs at a time; others wait in line. Goze's own Translate screen is a working client: [translate/src/main/java/core/goze/translate/TranslateActivity.java](translate/src/main/java/core/goze/translate/TranslateActivity.java).

## Building

Needs JDK 17 or newer, Android SDK 35, the NDK and CMake 3.22.1 (Android Studio's SDK Manager installs them).
Release APKs are built on Linux with JDK 21, as on F-Droid's build server: the NDK on another system and another JDK
give different bytes.

```sh
./gradlew :goze:assembleDebug        # goze/build/outputs/apk/debug/goze-debug.apk
./gradlew :goze:assembleRelease      # unsigned release APK
```

llama.cpp is pinned to one commit (`LLAMA_COMMIT` in [goze/src/main/cpp/CMakeLists.txt](goze/src/main/cpp/CMakeLists.txt)).
The same commit is the git submodule `third_party/llama.cpp`. To build without network, check it out once; CMake then
uses it:

```sh
git submodule update --init third_party/llama.cpp
```

If the submodule is not checked out, CMake downloads that commit's source and checks its SHA-256. Another local copy
of the same commit can be given with `-Pgoze.llamaSrc=/path/to/llama.cpp`.

ggml is built for every ARM CPU level and the best one is picked at runtime, so the same APK runs on old phones
without dot-product instructions and uses them where they exist. Don't add a fixed `-march`.

### Layout

| Folder | What |
|---|---|
| `goze/` | The Gradle module: home screen, model services, engine (JNI), sharing |
| `ask/`, `translate/` | Ask and Translate screens (source folders of `:goze`, not separate modules) |
| `theme/` | All visual styling: colors, type, spacing, emblems, the web page theme |
| `contract/` | AIDL contract for other apps |
| `packages/` | Ask package format and example |
| `docs/` | [Architecture](docs/architecture.md) and the reasons behind it, [localization](docs/localization.md), [checks on a phone](docs/device-checks.md), [releasing](docs/releasing.md) |
| `benchmarks/` | Raw speed, memory and quality measurements |
| `scripts/`, `.githooks/` | Release gate, the check of a signed APK, translation tools and Git hooks |

## Languages

English is the source language. The interface, Translate, the Emergency talk phrases and the built-in Ask package are
complete in 30 languages; the store listing exists in English and Turkish. All translations were drafted by machine and
still need native speakers, above all Amharic, Pashto, Kurdish, Nepali, Marathi, Telugu, Tamil and Swahili.

Goze follows the languages of the phone, in the user's order. If it has none of them it asks once, on the first start.
The globe button on the home screen changes the language at any time, and so do the per-app language settings of
Android 13 and later. Languages are listed under their own names. The Wi-Fi sharing page uses the language of the
receiving browser.

How this works, and how to correct or add a language: [docs/localization.md](docs/localization.md).

## Contributing

[CONTRIBUTING.md](CONTRIBUTING.md) explains setup, checks and translations. Report security problems privately, as
described in [SECURITY.md](SECURITY.md). What may be published here is set out in
[PUBLISHING_RULES.md](PUBLISHING_RULES.md), the language rules in
[INTERNATIONALIZATION_RULES.md](INTERNATIONALIZATION_RULES.md).

## License

Code: [Apache-2.0](LICENSE). Third-party components: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The model weights are not part of this repository and come with their own licenses. For Ask package
content, CC BY 4.0 is recommended.
