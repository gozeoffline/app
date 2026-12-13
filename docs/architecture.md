# Architecture

How Goze is put together and why. Code names are Turkish; the [README](../README.md#layout) has a short glossary.

## One app, three processes

Goze is one APK and one Gradle module, `:goze`. The folders `ask/`, `translate/` and `tema/` are source folders of that
module, not modules of their own.

| Process | Contents |
|---|---|
| main | all screens, the Wi-Fi sharing server, chat history (SQLite) |
| `:ceviri` | `CeviriServisi`: translation service with its model |
| `:sohbet` | `SohbetServisi`: chat service with its model |

Each model runs in its own process: a crash in native code does not take the screens down, and the system accounts for
the memory of each model separately. The screens use the services through the same AIDL contract as any other app
(`sozlesme/core/goze/api`). New methods are only added at the end, so old clients keep working. Each service has one
worker thread; requests wait in a short queue and are identified by the caller's uid plus a request id, so apps cannot
touch each other's requests.

## Memory

Both models loaded take about 3.4 GB. On phones with less than 7 GiB of RAM, or marked as low-RAM by Android,
`BellekPlani` allows one loaded model: before a service loads its model it tells the other one, over a broadcast only
Goze can send, to release its own. Loading again takes 4-5 seconds.

After loading, the pages of the model file are dropped from the process (`eslemeyiBirak`): the weights have already been
rearranged into their own memory for the CPU, and keeping both made some phones kill the process.

## Engine

- llama.cpp at a fixed commit, called through `goze/src/main/cpp/goze_jni.cpp`. The commit and the SHA-256 of its source
  archive are in `CMakeLists.txt`.
- ggml is built for every ARM CPU level and the best one is picked on the phone. A fixed `-march` would crash phones
  without dot-product instructions.
- Text generation uses the fast cores, at most four; reading the prompt uses all cores. Generation is limited by memory
  speed, prompt reading by arithmetic (`olcum/sohbet_H_*.tsv`).
- Translation picks the most likely word each time, so the same text gives the same translation. "Alternative
  translation" samples instead.
- The chat service keeps the state of the last prompt in memory, so the next question in a chat does not process the
  history again. Ask prepares the system instructions as soon as it opens (`olcum/sohbet_W1_isinma.tsv`).
- While an answer is being written the service runs in the foreground with a notification. Some phones freeze background
  processes after a few seconds.

## Privacy

- `INTERNET` is declared only for Wi-Fi sharing. Ask, Translate and Emergency talk contain no network code.
- Voice input and reading aloud use only on-device recognition and voices that are installed and work offline.
- Chats live in the app's private database. Deleting overwrites the data (`secure_delete`, then `VACUUM`). Backup and
  device transfer are off.

## Phone-to-phone sharing

`YerelSunucu` is a small HTTP server on port 8765 that runs until sharing is stopped or its screen is closed. It answers only requests
from the local network with the 6-digit code in the path.

| Path | Answer |
|---|---|
| `/CODE/` | setup page in the language of the receiving browser |
| `/CODE/liste` | offered files, JSON |
| `/CODE/durum` | progress of this receiver's downloads, JSON |
| `/CODE/<file>` | APK or model, resumable (`Range`) |

The browser only downloads the APK. Models are fetched by Goze itself (`AlActivity`, opened by a link on the page or by
typing the code), because a browser cannot check them: Goze compares the SHA-256 with the official files it knows
(`ModelDeposu.BILINEN`) and deletes anything else. `AlActivity` accepts only private IPv4 addresses.

## Ask packages

What Ask focuses on comes from a package: JSON and Markdown, no code. The format is in
[packages/README.md](../packages/README.md). Importing checks names, sizes and paths; the prefix `core.goze.` is reserved
for built-in packages, and a package can only be updated by the same publisher name. Packages are not signed yet, so
Ask labels added ones as independent.

## Languages

`Dil.KODLAR` is the single list of the 30 languages. English is the default resource language. Text whose language can
differ from the interface (chat, translations, phrases, addresses) gets its own text direction.
`araclar/dil_kapsami.py` reports what each function covers and fails on missing strings or broken placeholders.

## Appearance

All colors, text styles, spacing and corners come from `Tema`, all views from `Gorunum`; `WebTema` gives the sharing
page the same look. Screens contain no colors or sizes of their own. Both light and dark themes follow the phone.

## No external libraries

The app has no Java or Kotlin dependency, not even AndroidX. That keeps the APK at about 7 MB, small enough to pass from
phone to phone, and leaves little to audit or update.
