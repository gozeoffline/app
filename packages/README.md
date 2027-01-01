# Goze Ask packages (schema 1)

A package sets what Goze Ask is for: the welcome text, suggested questions, extra instructions for the model, and
information cards that open without the model. **A package contains no code**, only text. It does not depend on Goze
or on the internet: you write it yourself and share it any way you like (website, GitHub, Quick Share, USB). No
approval, account or registration from Goze is needed.

A user adds a package by:

- tapping the zip in a file manager (or a file received over Quick Share) → **Add as Goze package**, or
  **Share → Add as Goze package**;
- or Goze → Ask → gear (Settings) → **Add package from file** → picking the zip.

Goze checks the package and shows what it contains; it is used only after the user agrees. The file must end in `.zip`.

## Layout

One zip file:

```
manifest.json
cards/
  first-card.md
  second_card.md
```

- Only `manifest.json`, `cards/*.md` and, in an official package, `signature.txt` are accepted. A package with any
  other file (images, code…) is rejected.
- Everything may sit inside one top-level folder (this is what Windows "Compressed folder" produces).
- Card file names: letters, digits, `-`, `_`; at most 64 characters; extension `.md`.
- Unpacked size at most 2 MB and 64 files; each card at most 64 KB.
- All text is UTF-8.

## manifest.json

```json
{
  "schema": 1,
  "id": "org.example.study",
  "name": "Study helper",
  "description": "Topic explanations and self-check questions.",
  "publisher": "Example School",
  "version": "1",
  "license": "CC BY 4.0",
  "capabilities": ["chat"],
  "welcome": { "title": "What are we studying today?", "text": "Name a topic; I'll explain it step by step." },
  "instructions": "Act as a patient teacher. Explain step by step and ask one short question at the end.",
  "suggestions": ["Explain fractions", "Ask me 3 questions"],
  "cards": [{ "title": "Study tips", "file": "cards/tips.md" }]
}
```

| Field | Required | Limit | Meaning |
|---|---|---|---|
| `schema` | yes | `1` | Format version. Goze rejects a schema it does not know and suggests updating. |
| `id` | yes | 64 | Lower case, dot-separated (`org.example.study`). The `core.goze.` prefix is reserved for official Goze packages. |
| `name` | yes | 40 | Name shown in the list. |
| `publisher` | yes | 60 | Who made the package. A package with the same `id` can only be updated by the same publisher. |
| `version` | yes | 20 | Free text (`1`, `2026.12`). |
| `description` | no | 300 | Shown in Settings. |
| `license` | no | 60 | Shown with the cards. **CC BY 4.0** is recommended for content. |
| `capabilities` | no | | In this version only `"chat"`. A package asking for an unknown capability is rejected. |
| `welcome` | no | 80 / 500 | Title and text of an empty chat. |
| `instructions` | no | 3000 | Added to the model's instructions (English works best). Goze's own rules (language, PDF, honesty, answer length) still apply. |
| `suggestions` | no | 8 × 200 | Questions sent as soon as they are tapped. |
| `cards` | no | 30 | `{ "title", "file" }`. A card opens without the model and without internet. The model is told the title and the file name of each card (without `cards/`, `.md` and a leading `tr_`-style language prefix); when it names one under an answer, the app shows a button that opens it. Give files short English names that say what the card is about (`choking.md`). |
| `translations` | no | | Per-language overrides, keyed by BCP 47 tag (`"tr"`, `"pt-BR"`, `"zh-Hans"`…). See below. |

### Translations

Write the top-level fields in English (the default). For other app languages add a block with any of `name`,
`description`, `welcome`, `suggestions` and `cards`; the same limits apply. When the app language matches a key, those
fields replace the top-level ones; missing fields fall back to English. `instructions` is not translated: the model
reads it in English and answers in the user's language anyway.

```json
"translations": {
  "tr": {
    "name": "Ders arkadaşı",
    "welcome": { "title": "Merhaba", "text": "Bir konu sor." },
    "suggestions": ["Kesirleri anlat"]
  }
}
```

## Cards

Simple Markdown: `#` headings, `-` bullets, `**bold**`, `` `code` `` and ``` code blocks; numbered lines such as `1.`
are shown as written. Cards are never sent to the model; they are shown as they are. If you write vital information
(first aid, disasters), base it on a trusted source and name the source in the card.

## Trust

Packages added from outside are labelled "Independent · not reviewed by Goze". Official Goze packages are signed: Goze
shows a package as a Goze package only if its signature matches its files and one of the keys built into the app, and it
refuses a package whose signature does not match. An id that starts with `core.goze.` needs such a signature. The
package built into the app is official too, and its id cannot be used by another package. A package cannot run code,
read files or reach the internet (Goze Ask has no network access).

## Official packages

An official package has `signature.txt` beside `manifest.json`:

```
Goze package signature 1
key 0123456789abcdef
signature 3045…
```

`key` is the first 16 hex digits of the SHA-256 of the public key that signed (its X.509 SubjectPublicKeyInfo).
`signature` is an ECDSA signature (P-256 curve, SHA-256, DER, in hex) of this text:

```
Goze package signature 1
<SHA-256 of the file, in hex>  <path of the file in the package>
```

with one such line for each file other than `signature.txt`, in the order of their paths (`cards/…` before
`manifest.json`), each line ending with a line feed. A file that is changed, added, removed or renamed after signing
breaks the signature.

Signing needs a JDK (17 or later) and the key in a PKCS12 keystore. The password is asked for in the terminal:

```sh
keytool -genkeypair -keyalg EC -groupname secp256r1 -storetype PKCS12 -keystore goze-packages.p12 -alias packages \
  -dname "CN=Goze packages" -validity 36500
java ask/src/main/java/core/goze/ask/PackageSignature.java key --keystore goze-packages.p12 --alias packages
java ask/src/main/java/core/goze/ask/PackageSignature.java sign FOLDER PACKAGE.zip \
  --keystore goze-packages.p12 --alias packages
```

The key of official Goze packages has the id `2398ef8c32a38b31`. `key` shows the id and the public key of a keystore;
a new version of the app lists the public keys it trusts in `OFFICIAL_KEYS` in `PackageSignature.java`. `sign`
writes a zip with the files of the folder and `signature.txt`; the folder must hold only `manifest.json` and
`cards/*.md`. Official packages use ids that start with `core.goze.`. Anyone can check a package, with the keys of the
app or with a public key given in hex:

```sh
java ask/src/main/java/core/goze/ask/PackageSignature.java verify PACKAGE.zip [--key HEX]
```

Example: [example/](example/). To make the zip, compress the folder's **contents** (or the folder itself).

## License

Goze's code is Apache-2.0. We suggest CC BY 4.0 for package content so others can translate and improve it with
attribution.
