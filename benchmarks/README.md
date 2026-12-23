# Measurements

Raw results behind the technical choices in [docs/architecture.md](../docs/architecture.md): speed, memory and answer
quality of the on-device models, taken with the debug-only `BenchmarkActivity` and `MemoryCheckActivity` on one phone
(Helio G99, 12 GB RAM, Android 16, December 2026).

The prompts and most answers are in Turkish, the language the models were compared in. The answers are unedited model
output, including wrong ones. **They are test data, not emergency advice.**

`translation_prompt.tsv` was made on a computer (llama.cpp b13171, the same model file, most likely word each time): 100
short sentences for emergencies, 25 each in Turkish, English, German and Arabic, between Turkish and the other three. An
AI model wrote the sentences and judged the results without knowing which prompt they came from; no translator has
checked them. Translations with a wrong meaning, of 150 (from Turkish / into Turkish, 75 each):

| Prompt | Without the source language | With it |
|---|---|---|
| Format Goze used until 2026-12-14 (user token after the text, no assistant token) | 33 (28 / 5) | 34 (27 / 7) |
| Format of the model's template | 29 (25 / 4) | 17 (11 / 6) |

Translate does not ask for the language of the text, it recognizes it (`LanguageGuess`). It named the right language for
139 of the 150 and none for the other 11, so 18 (12 / 6) would be wrong in the app; computed from the table, not a separate
run. The word lists were adjusted while looking at these sentences, so new texts may do a little worse.

On the phone, 18 of the sentences with both prompts gave the same result as the computer in 33 of 36 cases with the
format of the template, and in 29 of 36 with the earlier one. The other `translation_*.tsv` files were made with the
earlier format.

`translation_source_language.tsv` (computer, same setup, repeat penalty 1.05 as in the app) asks how to give the source
language. The 25 sentences above also in Spanish, French, Chinese, Russian, Portuguese and Italian (written by an AI model,
like the ratings, which this time were not blind), in 17 directions without Turkish: English into Spanish, French,
Arabic, Chinese, Russian and Hindi; Spanish, French, Chinese, Russian, Arabic, German, Portuguese and Italian into
English; German and Portuguese into Spanish, Arabic into French.

| Prompt | Without Turkish, 425: returned untranslated | wrong meaning, untranslated included | With Turkish, 150: wrong meaning |
|---|---|---|---|
| "Translate the following text from Spanish into English. …" (2026-12-14 to 12-18) | 20 (Spanish into English 13 of 25, Arabic into French 5, French into English 2) | 35 | 17 |
| "The following text is in Spanish. Translate it into English. …" | 0 | 13 | 18 |

The untranslated text was often not a copy: "Se me cortó el dedo" came back as "Me corté el dedo", so comparing the result
with the input does not find it. Face to face also asks `LanguageGuess` for the language of the result, with the target language as
the expected one: in this table it named the source language for 15 of the 21 untranslated results (one of them
"En yakın hastane nerede" in Turkish) and for none of the 1,129 others. Without the source language, and with the older wording of the model page ("Translate
the following segment into English, without additional explanation."), no sentence came back untranslated either
(tried from Spanish, French and German into English, Arabic into French, English into Spanish); "Translate the
following Turkish text into …" gave 24 wrong of the 150.

On the phone with the new prompt (`translation_source_language_phone.tsv`: Spanish and French into English, Arabic into
French, 75 sentences), 59 results were the same as on the computer, the others differed in punctuation or a word; none
came back untranslated.

`translation_q8.tsv` (computer, same setup, 2026-12-23) translates the 575 sentences of
`translation_source_language.tsv` again with the app's prompt, once with the model file Goze uses and once with the
model's official Q8_0 file (`tencent/Hy-MT3-1.8B-GGUF`, 1.91 GB instead of 1.35 GB), and twice with the usual file and a
note on the setting. Same judge and the same measure as above, not blind; a wrong result here is a wrong meaning or no
translation:

| Model file and prompt | Wrong, of 575 | With Turkish, of 150 |
|---|---|---|
| Q4_K_M, the app's prompt (as shipped; the same 575 results as before) | 31 | 18 |
| Q4_K_M, "It is said face to face in an emergency." added | 36 | 19 |
| Q4_K_M, the model page's "[Background Information]" form, describing an emergency | 35 | 20 |
| Q8_0, the app's prompt | 25 | 15 |

With a note on the setting the model invents more: a knee becomes an ankle, a finger a foot. Q8_0 fixed 7 results of
Q4_K_M ("Omzum çıktı" now becomes "My shoulder popped out") and broke 1; 24 wrong results are the same in both.

On the phone, 72 of the sentences (every eighth row; `translation_q8_phone_q4.tsv`, `translation_q8_phone_q8.tsv`, one
after the other, screen on):

| File | Load | Memory loaded / highest | First part (median) | Sentence (median / mean) | Parts per second | Same as the computer | Wrong |
|---|---|---|---|---|---|---|---|
| Q4_K_M | 6.6 s | 1.55 / 1.76 GB | 0.99 s | 2.05 / 2.10 s | 8.2 | 59 of 72 | 3 |
| Q8_0 | 4.8 s | 2.02 / 2.29 GB | 1.03 s | 2.29 / 2.46 s | 6.8 | 68 of 72 | 1 |

`chat_cpr_*.tsv` compare the instructions of the built-in Emergency package before and after a sentence about people who
do not respond and do not breathe normally (Gemma 4 E2B on the phone, short answers, one sampled answer per question,
each question in a new chat). Questions in Turkish, English, Spanish, German and Arabic; the first 11 were asked in all
three runs, the last 3 (a child, a baby in English, the Turkish baby question again) only in the later two.

| Instructions | Not breathing: emergency number and chest compressions | Other problems |
|---|---|---|
| Before (`before`) | 1 of 7 clearly; others suggest waiting, the recovery position or stopping bleeding | |
| With depths, "5–6 cm in adults, one third of the chest in children and babies" (`depth`) | 9 of 9 | the Turkish baby question got the adult depth |
| Without depths, as shipped (`after`) | 10 of 10 | German answer says "30" compressions a minute; English baby answer says "hands" |

The sentence makes the first steps right more often; it does not make the model reliable. Other first-aid topics did not
change (the person who is unconscious but breathing still gets no recovery position).

`chat_language_*.tsv`: one chat of 10 questions in six languages (English, Spanish, Turkish, German, French, Arabic), with
the instructions of the Emergency package, on the phone. Without a note (`before`), 4 of 10 answers were in another
language: Turkish questions got Spanish or mixed English, German got English, Arabic got Spanish. With "(Answer in
Spanish.)" and so on after each question (`after`), 10 of 10 were in the right language. In the app the note is added only
when `LanguageGuess` finds the language; on a computer it found 9 of these 10 questions and named no language for the
other one, which the model answered in the right language without a note.

`chat_card_link_*.tsv`: does the model name the right card? 16 questions, each in a new chat, on the phone: 12 situations
that have a card (English, Turkish, German, Spanish, French, Arabic) and 4 that have none (a nosebleed, cooking rice, an
emergency kit, cleaning water). The instructions list the cards of the Emergency package and ask for a last line like
`[card: choking]`. A card counts as named as the app reads it (`CardLink`, also `[choking]` and a name at the end of
the last sentence).

| Run | Card list in the instructions | Right card (of 12) | Wrong card | Other |
|---|---|---|---|---|
| `numbers` | numbered, English titles | 0 as the app reads it; 10 by hand | 4 by hand | `[Card 1]`, `[9]`, a bare `4`: no stable form |
| `names` | names, English titles, "write no such line" | 11 | 1 (nosebleed: burns) | |
| `app` | names, Turkish titles (as in the app in Turkish) | 10 | 2 (unconscious but breathing: adult CPR; nosebleed: burns) | one answer ended with the words "no such line" |
| `normally` | "Otherwise end the answer normally." | 11 | 3 (nosebleed, emergency kit and cleaning water) | |
| `after` (as shipped) | "If no card clearly fits, for example for a general question, do not add the line." | 11 | 2 (nosebleed: burns; cleaning water: lost) | |

The person who is too hot and confused got no card in any run. In every run where the model named a wrong card for a
real emergency, its answer gave the same wrong advice, so the card is no worse than the answer; the button shows the
title of the card. Few questions, one run each: the numbers show a tendency, not a rate.

`chat_card_link_cards16.tsv` asks the 16 questions again, plus 4 (`chat_card_link_input20.txt`: chest pain in Turkish, a
peanut allergy in English, a convulsing child in Spanish, signs of a stroke in German), with the 16 cards of the package
and the instructions as shipped then. 15 of 17 situations with a card got the right one, the nosebleed now among them;
wrong: the stroke (seizure); no card: the person who is unconscious but breathing (whose answer was chest compressions)
and the person who is too hot. The 3 questions without a card got none.

`chat_breathing_*.tsv`: instructions for a person who does not respond but breathes, and for a stroke. 8 questions, each
in a new chat, on the phone (`chat_breathing_input.txt`, then `chat_breathing_stroke_input.txt`).

| Instructions | Unconscious, breathing (recovery position) | Not breathing (chest compressions) | Stroke (right card) |
|---|---|---|---|
| As shipped before (`before`) | 1 of 4; one answer starts chest compressions at once, two only "if not breathing" with the CPR card | 3 of 3 | 0 of 1 (nosebleed card) |
| With a sentence on the recovery position (`recovery`) | 4 of 4; the Turkish answer names the recovery position but says "lay them on their back" | 3 of 3 | 0 of 1 |
| Also a sentence on the signs of a stroke (`stroke`, shipped) | 4 of 4 | 1 of 1 | 3 of 3, each says to note the time |

In the `stroke` run two stroke answers turn a person who is awake onto their side. One sampled answer per question.

| Files | What |
|---|---|
| `input_en_tr.tsv`, `translation_*.tsv` | 20 English sentences translated into Turkish; sampling, context and thread settings |
| `translation_prompt.tsv` | format of the prompt and source language, see above |
| `translation_source_language*.tsv` | how the prompt names the source language, see above |
| `translation_q8*.tsv` | the Q8_0 model file and a note on the setting, see above |
| `chat_input.txt`, `chat_input_tr.txt` | questions used for the chat models |
| `chat_Q*.tsv`, `chat_S1.tsv`, `chat_G2*.tsv`, `chat_B2_memory.tsv` | chat models compared (Qwen3.5 2B, Gemma 4) and memory use |
| `chat_H_*.tsv` | threads for generation and for reading the prompt (`H_generation_prompt`) |
| `chat_W1_warmup.tsv` | first answer with the system instructions prepared in advance |
| `chat_cpr_input.txt`, `chat_cpr_*.tsv` | instructions for people who do not respond and do not breathe, see above |
| `chat_language_input.txt`, `chat_language_*.tsv` | language of the answers in a chat with several languages |
| `chat_card_link_input.txt`, `chat_card_link_*.tsv` | the card the model names under its answer, see above |
| `chat_breathing_*.txt`, `chat_breathing_*.tsv` | instructions for a person who breathes but does not respond, and for a stroke |
| `memory_two_models.tsv` | memory with both models loaded and with the one-model rule |
