# Third-party notices

Goze's own code is [Apache-2.0](LICENSE). This page lists everything in the repository or in the app that comes from
someone else. The short legal notice that ships inside the app is [NOTICE](NOTICE); the app shows it, with the full
license texts, under *Models and sharing → Licenses*.

## In the app

| Component | Where | License | Copyright | Text |
|---|---|---|---|---|
| [llama.cpp and ggml](https://github.com/ggml-org/llama.cpp) | native libraries, built from the commit pinned in [CMakeLists.txt](goze/src/main/cpp/CMakeLists.txt) | MIT | 2023-2026 The ggml authors | [licenses/llama.cpp-MIT.txt](licenses/llama.cpp-MIT.txt) |
| [llamafile](https://github.com/Mozilla-Ocho/llamafile) matrix kernels | part of ggml | MIT | 2024 Mozilla Foundation | [licenses/llamafile-MIT.txt](licenses/llamafile-MIT.txt) |
| [YaRN](https://github.com/jquesnelle/yarn) | part of ggml | MIT | 2023 Jeffrey Quesnelle and Bowen Peng | [licenses/yarn-MIT.txt](licenses/yarn-MIT.txt) |
| LLVM libc++ (Android NDK) | linked into the native libraries | Apache-2.0 WITH LLVM-exception | LLVM Project contributors | the exception needs no notice in binaries |
| [Inter](https://github.com/rsms/inter) typeface | `theme/assets/fonts/` | OFL-1.1 | 2016 The Inter Project Authors | [INTER_LICENSE.txt](theme/assets/fonts/INTER_LICENSE.txt) |
| [Material Icons](https://github.com/google/material-design-icons) | most `theme/res/drawable/icon_*.xml` | Apache-2.0 | Google LLC | [LICENSE](LICENSE) |

The app has no Java or Kotlin library dependency.

## Only for building and testing

| Component | License |
|---|---|
| [Gradle wrapper](https://github.com/gradle/gradle) (`gradle/wrapper/gradle-wrapper.jar`, `gradlew`) | Apache-2.0 |
| [Android Gradle plugin](https://developer.android.com/build) and its dependencies ([buildscript-gradle.lockfile](buildscript-gradle.lockfile)) | Apache-2.0 and others; not distributed |
| [JUnit 4](https://github.com/junit-team/junit4) | EPL-1.0; not distributed |

## Models

The repository and the APK contain no model weights. Users import the files themselves or get them from another phone.
Goze recognizes these official files by SHA-256:

| Model | License |
|---|---|
| [Tencent Hy-MT3 1.8B](https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF) (translation) | Apache-2.0 |
| [Google Gemma 4 E2B-it](https://huggingface.co/google/gemma-4-E2B-it), [GGUF by ggml-org](https://huggingface.co/ggml-org/gemma-4-E2B-it-GGUF) (chat) | Apache-2.0 |
| [Qwen3.5 2B](https://huggingface.co/unsloth/Qwen3.5-2B-GGUF) (chat, earlier option) | Apache-2.0 |
