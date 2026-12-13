# Contributing to Goze

Thank you for helping. Bug reports, translations, emergency phrases and code are all welcome.

Every change follows the [publishing rules](PUBLISHING_RULES.md). Security problems go through the private channel in
[SECURITY.md](SECURITY.md), not through issues.

## Principles

- **Offline and private.** Nothing the user types leaves the phone. The only network code is phone-to-phone sharing on
  the local network; Ask and Translate contain none. No analytics, accounts or ads.
- **No external libraries in the app.** Plain Java, C++ and llama.cpp. This keeps the app small and auditable.
- **30 languages.** Every function is meant to work in every language of `AppLanguage.CODES`.
- **Emergency first.** Text that people read in an emergency is short, plain and checked.

[docs/architecture.md](docs/architecture.md) explains how the parts fit together and why.

## Set up

Build requirements are in the [README](README.md#building). Then, once per clone:

```sh
python scripts/install-tools.py   # scanners, into .tools/ (checked by SHA-256)
sh scripts/install-hooks.sh       # turns on .githooks/
```

You need Python 3.9 or newer. On Windows run the second line in Git Bash.

Use your GitHub noreply address for commits; it keeps your own address out of the public history
(GitHub → Settings → Emails). If you want to publish another address, set `git config goze.allowPublicEmail true`.

## Checks

| Command | What it does |
|---|---|
| `./gradlew :goze:testDebugUnitTest` | unit tests, no phone needed |
| `python scripts/verify-i18n.py` | languages: missing strings, broken placeholders |
| `python scripts/verify-release.py` | the full release gate; the first run compiles llama.cpp and takes a while |

The hooks run the relevant part on every commit and push. If a check reports a false positive, excuse that one place
with the reason next to it (`// nosemgrep: rule-name`, or a narrow allowlist in `.gitleaks.toml`). Do not turn a rule
off.

To let the hooks look for your own private words (your name, a device serial number), write one regular expression per
line into a file **outside** the repository and run `git config goze.privatePatterns /path/to/file`. Matches are
reported by line number, never by value.

The hooks run scripts from the branch you have checked out. Read a stranger's changes to `.githooks/`, `scripts/` and
the Gradle files before you commit or build on their branch.

## Pull requests

- One subject per pull request. Say what changed, why, and on which phone and Android version you tried it.
- Add a line to [CHANGELOG.md](CHANGELOG.md) for anything a user would notice.
- Credit people who helped with `Co-authored-by`. Switch off automatic signatures of your development tools.
- Names, comments and documentation are in English. Names that installed copies already use on disk are kept in
  `StoredNames` and do not change.
- New methods in the AIDL contract go at the end; existing ones do not change.
- All colors, sizes and fonts come from `theme/`.

## Translations

- **Interface**: write a JSON file (key → text) and run `python scripts/import-translations.py CODE file.json`. It checks
  placeholders and HTML tags and writes the Android resource files.
- **Emergency phrases**: `translate/src/main/assets/phrases/emergency.json`. All languages except English and Turkish
  were translated by machine and are marked so in the app. If you are a native speaker and have checked a whole
  language, say so in the pull request; it then moves to the `reviewed` list.
- Keep "Goze" in Latin letters.

## License

Contributions are accepted under [Apache-2.0](LICENSE). If you add something made by others, its license has to be
compatible and it has to be listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
