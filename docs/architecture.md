# Architecture

How Goze is put together and why.

## One app, three processes

Goze is one APK and one Gradle module, `:goze`. The folders `ask/`, `translate/` and `theme/` are source folders of that
module, not modules of their own.

| Process | Contents |
|---|---|
| main | all screens, the Wi-Fi sharing server, chat history (SQLite) |
| `:translation` | `TranslationService`: translation service with its model |
| `:chat` | `ChatService`: chat service with its model |

Each model runs in its own process: a crash in native code does not take the screens down, and the system accounts for
the memory of each model separately. The screens use the services through the same AIDL contract as any other app
(`contract/core/goze/api`). New methods are only added at the end, so old clients keep working. Each service has one
worker thread; requests wait in a short queue and are identified by the caller's uid plus a request id, so apps cannot
touch each other's requests.

## Memory

Both models loaded take about 3.4 GB. On phones with less than 7 GiB of RAM, or marked as low-RAM by Android,
`MemoryPolicy` allows one loaded model: before a service loads its model it tells the other one, over a broadcast only
Goze can send, to release its own. Loading again takes 4-5 seconds.

After loading, the pages of the model file are dropped from the process (`release_mapping`): the weights have already been
rearranged into their own memory for the CPU, and keeping both made some phones kill the process.

## Engine

- llama.cpp at a fixed commit, called through `goze/src/main/cpp/goze_jni.cpp`. The commit and the SHA-256 of its source
  archive are in `CMakeLists.txt`.
- ggml is built for every ARM CPU level and the best one is picked on the phone. A fixed `-march` would crash phones
  without dot-product instructions.
- Text generation uses the fast cores, at most four; reading the prompt uses all cores. Generation is limited by memory
  speed, prompt reading by arithmetic (`benchmarks/chat_H_*.tsv`).
- Hy-MT3's chat template is written out in `goze_jni.cpp`, because the pinned llama.cpp takes it for the one of another
  model. After a change of llama.cpp or of the model, compare translations on the phone with `llama-server --jinja`
  (`benchmarks/translation_prompt.tsv`): a wrong format gives plausible but worse translations, not an error.
- Translation picks the most likely word each time, so the same text gives the same translation. "Alternative
  translation" samples instead.
- The chat service keeps the state of the last prompt in memory, so the next question in a chat does not process the
  history again. Ask prepares the system instructions as soon as it opens (`benchmarks/chat_W1_warmup.tsv`).
- While an answer is being written the service runs in the foreground with a notification. Some phones freeze background
  processes after a few seconds.

## Face to face

`FaceToFaceActivity` shows two `PersonPanel`s, the upper one rotated by 180°. `Conversation` holds the state without
any Android code, so its rules have unit tests (`ConversationTest`):

- One message at a time. It changes only when the next one is complete; until then, and after an error, the last one
  stays.
- One microphone. The side that opened it is the sender, whatever language is recognized.
- Every piece of work has a ticket. A new one, a cancellation, a changed language or leaving the screen makes older
  tickets invalid, so a late result is dropped.
- A sentence the model returns unchanged counts as an error, not as a translation.
- The model is told the language of the sentence (`translateFrom`): it then confuses fewer words
  ([measurement](../benchmarks/README.md)).
- A ready phrase is kept by its id and looked up in the language of each side. Free text is always translated from what
  was said, never from a translation.

`SpeechInput` uses only `createOnDeviceSpeechRecognizer`. If the system offers a missing language package, the half of
that person shows a Download button. Nothing is downloaded without a touch on it; the download itself is done by the
system, which asks for consent again. `TranslationClient` is an ordinary client of the translation
service. Debug builds contain `FaceToFaceCheckActivity`, which replaces both by stand-ins with a delay or an error, and
`VoiceCheckActivity`, which lists what a phone can recognize and read aloud offline.

## Privacy

- `INTERNET` is declared only for Wi-Fi sharing. Ask, Translate and Emergency talk contain no network code.
- Voice input and reading aloud use only on-device recognition and voices that are installed and work offline.
- What is said in Face to face is neither stored nor logged. It is in the memory of the screen, and in the state
  Android keeps while it rebuilds the screen.
- Chats live in the app's private database. Deleting overwrites the data (`secure_delete`, then `VACUUM`). Backup and
  device transfer are off.

## Phone-to-phone sharing

`LocalServer` is a small HTTP server on port 8765 that runs until sharing is stopped or its screen is closed. It answers only requests
from the local network with the 6-digit code in the path.

| Path | Answer |
|---|---|
| `/CODE/` | setup page in the language of the receiving browser |
| `/CODE/files` | offered files, JSON |
| `/CODE/status` | progress of this receiver's downloads, JSON |
| `/CODE/<file>` | APK or model, resumable (`Range`) |

The browser only downloads the APK. Models are fetched by Goze itself (`ReceiveActivity`, opened by a link on the page or by
typing the code), because a browser cannot check them: Goze compares the SHA-256 with the official files it knows
(`ModelStore.KNOWN`) and deletes anything else. `ReceiveActivity` accepts only private IPv4 addresses.

## Ask packages

What Ask focuses on comes from a package: JSON and Markdown, no code. The format is in
[packages/README.md](../packages/README.md). Importing checks names, sizes and paths; the prefix `core.goze.` is reserved
for built-in packages, and a package can only be updated by the same publisher name. Packages are not signed yet, so
Ask labels added ones as independent.

## Languages

`AppLocale.ALL` is the single list of languages, `AppLanguage` decides which one is used, `LanguageActivity` lets the user
choose. English is the source and the last fallback. Text whose language can differ from the interface (chat,
translations, phrases, addresses) gets its own text direction. Details: [localization.md](localization.md).

## Appearance

All colors, text styles, spacing and corners come from `Theme`, all views from `Ui`; `WebTheme` gives the sharing
page the same look. Screens contain no colors or sizes of their own. Both light and dark themes follow the phone.

## No external libraries

The app has no Java or Kotlin dependency, not even AndroidX. That keeps the APK at about 7 MB, small enough to pass from
phone to phone, and leaves little to audit or update.
