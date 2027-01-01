# Changelog

Notable changes for users and for developers who use the services. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added

- Ask: official Goze packages can be added from a file like any other package. They carry a signature that Goze checks
  against the keys built into the app, and they are shown as Goze packages instead of "Independent". A package whose
  signature does not match its files, or that is signed with a key this version does not know, is refused. Packages
  without a signature work as before. This version has no key yet, so no package is official until a version with the
  key comes out.

## [0.6] - 2026-12-30

### Changed

- Translate uses a larger file of the same translation model, Hy-MT3 1.8B Q8_0 (1.91 GB instead of 1.35 GB): in 575 test
  sentences for emergencies 25 translations had a wrong meaning instead of 31. It needs about 0.5 GB more memory and is
  about a tenth slower on a phone. Download offers it, and Goze no longer knows the Q4_K_M file: import or receiving it
  from another phone shows it as unknown.
- Ask: before it shows the button of a card under an answer, Goze asks the model whether that card would help in the
  situation, and shows the button only if it says yes. In tests with 68 questions in 6 languages, questions that need
  no card got one 2 times in 54 instead of 12 (a recipe, a slow computer or a rental contract often got "Lost"); the
  right card came for 68 of 82 emergencies instead of 70. The button appears a moment after the answer.
- Ask: the first-aid card "Chest pain, stroke" is now called "Heart attack, stroke", in all 30 languages; its text has
  not changed.
- Ask: the model is told what to do when someone who is awake has pain, pressure or tightness in the chest: call the
  emergency number, let them sit and rest, and do not press on their chest. Before, it sometimes told to start chest
  compressions on a person who was awake, or to turn them on their side. In a test of 25 such questions in six
  languages, three answers each, chest compressions for a person who was awake went from 10 answers of 75 to none, and
  the side position from 14 to one. Answers about a stroke say to note the time a little less often (17 of 42 instead
  of 24), and the button for the card "Heart attack, stroke" comes a little less often (64 of 75 answers name it
  instead of 70).
- Ask: for the signs of a stroke, the model is told that the first two steps of the answer must be to call the
  emergency number at once and to note the time the signs started, and that while waiting the person should be kept
  comfortable and supported, reassured and given nothing to eat or drink. Before, answers in other languages than
  English often left out the time, and some Turkish answers said to call only if the person did not breathe. In a test
  of 19 stroke questions in six languages, six answers each, 106 answers of 114 said to note the time instead of 38,
  and none made the call wait instead of 5. The cost: in other situations too, more answers end without naming a card,
  so the button of a card comes less often. For 12 questions on a heart attack or a stroke it came 53 times of 108
  instead of 80; for 68 questions in 6 languages the right card came 198 times of 246 instead of 216, and a wrong one
  never instead of 9 times. The card "Heart attack, stroke" now also names the CDC among its sources.
- Ask: when an answer ends without naming a card, Goze asks the model which card fits, and shows that card's button
  only if the model also says yes to the usual check. This brings back most of the buttons lost with the stroke
  instructions above. In tests on a computer, three runs each: for 12 questions on a heart attack or a stroke the right
  card came 92 times of 108 instead of 53, for 25 questions on chest pain every time (225 of 225, before 156), for 68
  questions in 6 languages 219 times of 246 instead of 198. A wrong card came 4 times instead of never: a man who
  collapsed and only gasps got the card for someone who breathes normally, as before the stroke instructions. On a
  phone, in one run, the right card came for 31 of 35 questions instead of 27. When an answer names no card, the
  button comes only after one or two short questions to the model (on a locked test phone about 12 seconds each); the
  answer can be read meanwhile.
- Ask: the English title of the card "Lost" is now "Lost your way". Questions about a lost thing often got this card,
  also after the check, which names the card by its English title. In a test with 12 questions about lost keys, a
  wallet, a phone or a passport in 6 languages, the card came 5 times of 72 instead of 47 (24 of these without the
  question above); for a person who has lost their way it still came every time. On a phone, in one run, none of the 12
  got the card, and 6 questions on a person who has lost their way got it every time.
- Ask: the first-aid card "Not responding, but breathing normally" now starts with the warning of the card for an
  adult who is not breathing normally: slow, noisy gasps are not normal breathing, and if you are not sure, act as if
  the heart has stopped. The model sometimes takes gasps for normal breathing. In a test on a computer with 26
  questions in six languages about a person who collapsed and only gasps, snores or takes a breath every few seconds,
  six answers each, 42 answers of 156 said to turn the person on their side and did not say to start chest
  compressions, and more than half of the time they came with the button of this card. Changes to the model's
  instructions and to the cards' titles did not fix this in every language. The answers have not changed.

### Fixed

- Translate without a model now points to Download as well as Import, as Ask already did.
- Ask showed no card when the model shortened the name of a card (it wrote "stroke" for "Heart attack, stroke"): a
  whole part of the name of one card now counts. The question Goze asks the model before it shows a card now names the
  card by its English title, which the model understood better than some translations. In tests, a Turkish question
  with the signs of a stroke got the card 5 times in 9 instead of never; in Turkish a few more wrong cards and cards
  where none fits came through (13 times in 66 instead of 11), in 6 languages as rarely as before.
- Ask: a first-aid card that was open while the app's language changed then said "Card not found; the package may
  have been removed." It now shows the same card in the new language.

## [0.5] - 2026-12-21

### Added

- **Ask**: when a question is about the situation of a card (not breathing, bleeding, choking, earthquake…), a button
  under the answer opens that card. The model chooses the card; on a phone it chose the right one for 11 of 12 such
  questions, and sometimes adds one that does not fit, whose title shows it.
- Ask and Translate: when there is no offline voice for a language, "Download a voice" opens the voice download screen
  of the phone's voice engine.
- Ask: four more first-aid cards in 30 languages: chest pain and stroke, severe allergic reaction, seizure and
  nosebleed. Like the others they have not been checked by a first-aid expert, and the card screen says so.
- Models and sharing: **Download** on a missing model's card downloads the recommended model from Hugging Face. It
  asks first on a connection that may be charged by data, resumes after a dropped connection, and keeps the file only
  if its SHA-256 is that of the official file. Without internet (for example on the hotspot of an offline phone) it
  offers to get the model from a nearby phone instead. This is the only connection Goze makes outside the local
  network, and only when you tap Download.

### Fixed

- Language: with TalkBack, after a tap on a language its focus jumped to the search field; it now stays on the chosen
  language.
- Ask cards: with the largest font a long card title was cut off in the bar at the top; it now continues on more lines.
- Ask: in a package whose files end their lines the Windows way (CR LF), list items and headings of cards and answers
  were shown as plain text with "-" and "#". Builds made on Windows had this in the four newest cards too; the app's
  text files are now packed with the same line ends on every computer.
- Models and sharing: with the largest font the last button of a model card (Details) was squeezed into a column of
  single letters. The buttons now continue on a second line.
- Ask did not open in Bengali, Filipino, Pashto, Tamil, Telugu and Vietnamese: a card title in those languages was
  longer than a package allows. The titles are shorter now, a translation of a package that breaks a limit falls back to
  the package's own texts instead of stopping Ask, and the release check measures every text of the built-in package.
- Get from a nearby phone: after a model was installed its Get button stayed active, and tapping it got the same model
  again. The button now goes away.
- Get from a nearby phone: the code of a sharing link that opened Goze is already written in the code field (it can be
  changed). When the address of the link cannot be reached, the same code can be used to search for the sharing phone.
- Translate, Face to face and the text selection menu: Spanish, French or Arabic text was often returned untranslated
  (on a computer 13 of 25 short Spanish sentences into English). The translation model is now told the language of the
  text in a separate sentence; in a measurement of 17 language pairs no sentence came back untranslated, and the
  translations between Turkish and English, German and Arabic stayed as good.
- Face to face: a result in the language of the original sentence is now treated as not translated also when the model
  wrote the sentence again in other words; before, only an exact copy was.
- First-aid cards: a number and the word after it ("5–6 cm", "30 pushes") no longer break across two lines.
- Ask: for a person who does not respond but breathes, answers often began chest compressions. The Emergency package now
  tells the model to turn them on their side and keep checking their breathing, and to treat a drooping face, a weak arm
  or slurred speech as a possible stroke (call at once, note the time). On a phone: 4 of 4 and 3 of 3 such questions
  answered so, from 1 of 4 and 0 of 1. Not checked by a first-aid expert.

## [0.4] - 2026-12-17

First public version.

### Added

- **Ask**: offline chat assistant, built first for emergencies. Packages set its focus; answers can be saved as PDF or
  read aloud; voice input uses only on-device recognition.
- **Translate**: 30 languages, from the share menu and the text selection menu of other apps too.
- **Emergency talk**: 65 phrases in 6 groups, for people who need help and for those who give it ("Where does it hurt?
  Please point."); the group names above the list jump to their group. A tapped phrase opens **Face to face**: two people use one phone that lies
  between them, the upper half of the screen turned towards the other person. Each reads and answers in their own
  language, with ready phrases and Yes / No / I don't understand (no model or microphone needed) or by speaking
  (on-device recognition, Android 12+, and the translation model). The other person can choose their language, also if
  you do not know it. "Show" fills the screen with the message. Phrases are ready in 30 languages; machine translations
  are marked. If the speech package of a language is missing, the screen says so and the system can download it. What
  is said is never saved.
- **First-aid and disaster cards** in Ask: 12 cards (not breathing, bleeding, choking, burns, earthquake, fire, flood,
  being lost and more) that open without the model and without internet, each with its sources. They have not been
  checked by a first-aid expert yet, and the screen says so above every card; translations are marked as machine
  translations. Sources and open questions: [docs/first-aid-cards.md](docs/first-aid-cards.md).
- Interface and built-in emergency package in 30 languages, including right-to-left layouts.
- Language screen with search: English first, then every language under its own name and in its own script, whatever
  the language of the app. It opens by itself on the first start if Goze has none of the phone's languages, with English
  selected. "System default" follows the phone's whole language list. It works without internet.
- Phone-to-phone sharing of the app and the models over Wi-Fi, without internet, with SHA-256 checks.
- `core.goze.TRANSLATE` and `core.goze.CHAT` services for other apps. `translateFrom` (API 3) takes the language of the
  text too; Face to face uses it, because the model then confuses fewer words in short sentences.

### Changed

- Source code, comments, resource names and files are in English. Saved data keeps its names, so an update from an
  earlier build keeps chats, settings, packages, phrases and models (`StoredNames.java`).
- The address list of a Wi-Fi share is `/CODE/files` and the progress `/CODE/status`. The old list `/CODE/liste` still
  answers, so earlier builds can receive from this one, and this one from them.
- English is the language of the project and the fallback of the app; Turkish is one of the 30 languages. With an English
  interface, Translate now suggests Spanish as the other language instead of Turkish.
- Languages have BCP 47 tags with script or region where it matters: `zh-Hans`, `pt-BR`, `fil`. A phone in Traditional
  Chinese gets English instead of Simplified Chinese. Saved choices, packages and prepared phrases with the old tags
  (`zh`, `pt`, `tl`) are still read.
- Turkish emergency phrases are marked as machine translations like the others, because no review by a qualified person
  is on record. See [docs/localization.md](docs/localization.md#reviews).

### Fixed

- Ask: in a chat with several languages, answers were sometimes in the language of earlier messages. When the
  language of a question is clear, the model is now told to answer in it ([measurement](benchmarks/README.md)).
- Ask: when a person does not respond and does not breathe normally, the first steps are now to call the emergency number
  and to start chest compressions. Before, the chat model often left this out ([measurement](benchmarks/README.md)). It can
  still be wrong: check its answers against a first-aid course.
- Texts told everybody to call 112. They now say "your local emergency number", and Ask names 112 only for Turkey and the
  European Union.
- Translate and the text selection menu tell the model the language of the text when it is clear. Short sentences are
  translated with fewer mistakes ([measurement](benchmarks/README.md)), and text in another language with plain letters is
  no longer taken for English.
- A translation model can no longer be imported as the chat model, or the other way round.
- Models and sharing: the progress of an import and the result of a check appeared below the visible part of the screen.
  They are now in the card of the model.
- Translation: the model got its instructions in the format of another model. With the right one it makes fewer mistakes
  ([measurement](benchmarks/README.md)); some translations differ from those of earlier builds.
- PDF: the headings above the question and the answer were always Turkish; date, page number and direction follow the
  language of the app; a long footer is no longer cut.
- With a large system font, language lists and screen titles are no longer cut.
- After changing from a right-to-left language, texts could stay aligned to the right until the next restart.
- Android 7–12: a newly chosen language now applies to the screens behind the language screen too, not only to new ones.
- Android 7–8.0, light theme: the navigation buttons were white on white.
- Chat list: long titles end with "…", and a preview in another script no longer mixes up the line.
- Names of languages inside a sentence are written as the language requires ("em alemão", not "em Alemão").
- A shortened title or preview no longer cuts an emoji or a combined letter in half.
- Screen reader: after a language is chosen, the focus stays on it instead of jumping to the top.

### Security

- Wi-Fi sharing accepts connections from the local network only and limits open connections and request size.
- A damaged or malicious model file can no longer crash the models screen through fields of the wrong type.
- A chat answer or a package card with broken HTML or thousands of styled words can no longer freeze the screen.
  Cards are limited to 64 KB.
- The app no longer contains folder names of the computer it was built on.
