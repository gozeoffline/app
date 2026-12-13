# Security policy

## Reporting a vulnerability

**Please do not open a public issue.** Use GitHub's private reporting: on the
[Security tab](https://github.com/gozeoffline/app/security) choose **Report a vulnerability**. Only the maintainers see
the report.

Useful to include: the version or commit, the phone and Android version, what an attacker needs (another app, the same
Wi-Fi, a file the user opens), and the steps. Please remove chats, names and other personal data from logs and
screenshots.

This is a small volunteer project. We try to answer within a week and will tell you whether we can confirm the problem
and when a fix is planned. Please give us time to release the fix before publishing details. You are credited in the
release notes unless you prefer not to be.

## Supported versions

Only the latest version gets fixes. There is no automatic update mechanism inside the app.

## What matters most

- Text, chats or audio leaving the phone, or becoming readable to another app.
- Code execution or a crash from a file or data that comes from someone else: model files (GGUF), Ask packages (zip),
  the Wi-Fi sharing page, shared text, calls to the services.
- A model or app file being accepted although it was changed on the way.

## Known limits, by design

- **Wi-Fi sharing is plain HTTP.** No trusted certificate exists for a local IP address. The server runs from
  *Share over Wi-Fi* until sharing is stopped or the screen is closed, accepts only connections from the local network, offers only the app and the model files, and
  needs a 6-digit code. Goze checks every received model against known SHA-256 values and deletes anything else. The
  APK itself is downloaded by the browser; Android checks its signature when it updates an installed copy, but a first
  installation can only be trusted as far as the phone it comes from.
- **Other apps can use the models.** The services (`core.goze.TRANSLATE`, `core.goze.CHAT`) are open to every app on
  the phone on purpose. They keep no history and cannot read Goze's chats.
- **Imported model files are not all verified.** Importing from a file shows whether the file is a known official one
  but does not refuse others. Model files are parsed by native code: import only files you trust. Each model runs in
  its own process.
- **Answers can be wrong.** That is a property of language models, not a vulnerability, but reports of dangerous
  emergency advice are welcome as normal issues.
