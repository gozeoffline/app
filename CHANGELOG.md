# Changelog

Notable changes for users and for developers who use the services. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [0.4] - unreleased

First public version.

### Added

- **Ask**: offline chat assistant, built first for emergencies. Packages set its focus; answers can be saved as PDF or
  read aloud; voice input uses only on-device recognition.
- **Translate**: 30 languages, from the share menu and the text selection menu of other apps too.
- **Emergency talk**: 37 phrases in 5 groups to show or play to rescuers and medical staff. Ready in 30 languages;
  machine translations are marked.
- Interface and built-in emergency package in 30 languages, including right-to-left layouts.
- Phone-to-phone sharing of the app and the models over Wi-Fi, without internet, with SHA-256 checks.
- `core.goze.TRANSLATE` and `core.goze.CHAT` services for other apps.

### Changed

- Source code, comments, resource names and files are in English. Saved data keeps its names, so an update from an
  earlier build keeps chats, settings, packages, phrases and models (`StoredNames.java`).
- The address list of a Wi-Fi share is `/CODE/files` and the progress `/CODE/status`. The old list `/CODE/liste` still
  answers, so earlier builds can receive from this one, and this one from them.

### Security

- Wi-Fi sharing accepts connections from the local network only and limits open connections and request size.
- A damaged or malicious model file can no longer crash the models screen through fields of the wrong type.
- A chat answer or a package card with broken HTML or thousands of styled words can no longer freeze the screen.
  Cards are limited to 64 KB.
- The app no longer contains folder names of the computer it was built on.
