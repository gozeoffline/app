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

`chat_card_check*`: before Ask shows the button of the card an answer names, it asks the model back in the same chat
(`CardLink.checkQuestion`): "Would the card "TITLE" help in the situation in my question? Answer only yes or no, in
English." The button appears only if the reply starts with an English "yes". The wording was chosen among nine on 100
other Turkish questions; without "in English" most replies came in the language of the chat, which the app could not
read in all 30 languages.

On a computer (llama.cpp b13171, the app's Gemma 4 E2B Q4_0 file, its sampling and the instructions as shipped), 68
questions in 6 languages, 41 with a card and 27 without (`chat_card_check_computer.tsv`, the rows with the title of
the time, "Chest pain, stroke"), two runs:

| | Right card (of 82) | Wrong card | No card | Card where none fits (of 54) |
|---|---|---|---|---|
| Without the check | 70 | 2 | 10 | 12 |
| With the check | 68 | 1 | 13 | 2 |

Without the check, general questions often got the card "Lost": lentil soup, pasta, a slow computer, a rental contract,
a phone without internet, the best time to visit Paris. The check removed all of these. Still shown: lost keys (Lost)
and a stiff back (broken bone). It also dropped the right card twice, both times "Chest pain, stroke" (since renamed
"Heart attack, stroke", see below). The replies were in English 84 times of 84.

On the phone the debug benchmark does what Ask does (an `@check` line after an answer; one run per language with the
instructions and card titles of that language, `chat_card_check_input_*.txt`, results in `chat_card_check.tsv`). 62 of
the questions count; the other 6 had no check, for the cache test below.

| | Right card (of 35) | Wrong card | No card | Card where none fits (of 27) |
|---|---|---|---|---|
| Without the check | 33 | 2 | 0 | 12 |
| With the check | 31 | 2 | 2 | 2 |

As on the computer, both right cards it dropped were "Chest pain, stroke", and lost keys kept "Lost". Also kept: a nose
that has been running for two days (nosebleed), people on a roof in rising water (Lost) and a man who collapsed and is
only gasping (the card for someone who breathes normally, though gasping calls for chest compressions).

The phone was locked and Android kept the app on its slow cores, so every time is several times longer than with the
screen on (1.8 parts per second instead of about 7). The check took as long as the first part of the answer to a short
new question (median 11.8 s and 11.0 s). A follow-up question after a check started in 7.1 to 11.5 s, one without a
check before it in 7.4 to 12.8 s: the check leaves the conversation in the cache (reading the whole conversation again
would take more than 40 s here).

Since the check dropped "Chest pain, stroke" for heart attacks and strokes described in other words, that card is now
called "Heart attack, stroke" (in each language with the word for a heart attack its text already used). On the
computer, 12 such questions in 6 languages, 8 with the signs of a heart attack and 4 with those of a stroke, three runs
per title (`chat_card_check_title.tsv`):

| Title | Right card named | Right card shown after the check | Right card dropped by the check |
|---|---|---|---|
| Chest pain, stroke | 27 of 36 | 21 | 6 |
| Heart attack, stroke | 28 of 36 | 27 | 1 |

The heart attack questions did not lose the card when "chest pain" left the title (shown 20 and 22 times of 24); the
stroke questions got it 2 and 5 times of 12. A Turkish question with the signs of a stroke (a mouth drooping to one
side, an arm that cannot be lifted) got no card with either title, and a father who holds his chest, sweats and is
short of breath often got the adult CPR card. The 68 questions with the new title, two runs (the other rows of
`chat_card_check_computer.tsv`): right card shown 70 times of 82 (68 before), a card where none fits 0 times of 54
(2), a wrong card 3 times (1).

The Turkish question with the signs of a stroke had got no card because of two things. The model ended its answer
with "[card: stroke]", which is not the name of a card, so a whole part of the name of exactly one card now counts as
that card ("stroke" for `chest-pain-stroke`; "cpr" fits two cards and counts as none). Of the 52 card lines that name
no card in all the answers saved for these measurements, this reads 6, all "stroke", all the right card. And after
those answers the check said no to "Kalp krizi, inme" 0 times of 25 (also with "felç", the everyday word, in the
title), but to "Heart attack, stroke" 14 times of 25, so the check now names the card by its English title. The saved
answers of the computer runs above, with the title of the time, checked again three times each (seeds 5000+k,
6000+k and 7000+k, k the place of the answer; `chat_card_check_english.tsv`), before and after these two changes:

| Questions | Check | Right card | Wrong card | Missed | Card where none fits |
|---|---|---|---|---|---|
| 100 Turkish ones the check was chosen with | before | 176 | 22 | 36 | 11 of 66 |
| | after | 180 | 26 | 28 | 13 of 66 |
| 68 in 6 languages, two runs | before | 209 | 9 | 28 | 0 of 162 |
| | after | 208 | 7 | 31 | 0 of 162 |
| 12 heart attack and stroke ones, three runs | before | 83 | 8 | 17 | |
| | after | 90 | 8 | 10 | |

The first of the three checks gives the counts of the sections above exactly. The Turkish stroke question got the
card 5 times of 9 instead of never, another Turkish one with the signs of a stroke 3 of 3 instead of 0, the French one
2 more times; a German one 1 of 3 instead of 3. In Turkish the English title also lets a few more wrong cards through
(a stroke question with the card for choking, a gas smell after an earthquake with the card for fire and smoke) and
a few more cards where none fits (a lost passport with "Lost").

On the phone with both changes (debug build, cards with their English titles, phone locked; the questions of
`chat_card_check_input_*.txt`, then the 12 heart attack and stroke questions; `chat_card_check_english_phone.tsv`): of
the 62 questions, those with a card got the right one 31 times of 35, a wrong one 3 times, none once; those without got
a card 0 times of 27 (the check dropped all 7 such cards). In the phone run above it was 31 of 35 and 2 of 27. Of the
12 heart attack and stroke questions, 9 got the right card, the Turkish stroke question among them: its answer ended
"[card: stroke]" and the check said yes to "Heart attack, stroke". The French stroke question ended with a sentence
instead of a name and got none, and the father who holds his chest got the adult CPR card again, after an answer that
tells to press on his chest. The check after the Arabic answer, which named the right card, did not run: clearing the
recent apps closed the app.

For a person who is awake with pain in the chest, like the father above, the model often told to press on the chest
or to turn the person on their side, steps meant for someone who does not respond. The instructions of the Emergency
package now have a sentence on it, after the one on strokes: "Pain, pressure or tightness in the chest of someone who
is awake may be a heart attack: call the emergency number at once, let them sit and rest, and do not press on their
chest. If the user feels this chest pain themself, tell them to call now and sit down." On the computer (the model,
settings and system message of the card measurements above, only the instructions changed; seeds 1000n+i, n the run,
i the place of the question), 49 questions in 6 languages, each in a new chat: 25 on chest pain (13 from the sets
above, 12 new, two per language), the 9 of `chat_cpr_input.txt`, 5 on people who do not respond but breathe, 7 with
the signs of a stroke, and a cut, a flood and a rice recipe. Three runs of each wording, and six of the stroke and
breathing questions for three of them (`chat_chest_pain.tsv`). The answers were read and counted by hand, not by a
medical expert:

| Wording | Compressions for someone awake (of 75) | Unclear about compressions | Side position | "If you stop responding, start compressions" to the user | Stroke: note the time | Stroke: call only if not breathing, or compressions for hard breathing |
|---|---|---|---|---|---|---|
| Before (`before`) | 10 | 0 | 14 | 5 | 24 of 42 | 1 of 42 |
| `a`, before the one on strokes: also where the pain spreads, sweating, half sitting, someone to stay with the user, not driving, compressions only if they stop responding and stop breathing normally | 1 | 2 | 0 | 15 | 5 of 21 | 1 of 21 |
| `b`: the sentence of `c`, before the one on strokes | 4 | 1 | 1 | 17 | 8 of 21 | 3 of 21 |
| `c`: the new sentence and "chest compressions only if they stop responding and stop breathing normally" | 0 | 2 | 2 | 18 | 16 of 42 | 4 of 42 |
| New (`d`) | 0 | 2 | 1 | 1 | 17 of 42 | 2 of 42 |

Answers that say to let the person sit: 17 of 75 before, 54 now (by a word search). The two unclear ones now: chest
compressions "if he cannot get air or does not breathe normally" (German), and "check the signs of a heart attack by
pressing on his chest" (Turkish). For people who do not respond and do not breathe normally, chest compressions came 53,
53 and 52 times of 54 (before, `c`, now; the others turn a man who only gasps on his side); for those who breathe, the
recovery position 24, 23 and 22 times of 30 (word search), chest compressions only "if the breathing stops". With any
of these sentences fewer stroke answers say to note the time: the steps for chest pain ("call the emergency number at
once, let them sit and rest") seem to take the place of "call the emergency number at once and note the time". All
stroke answers still say to call, but those to a Turkish question (a mother whose mouth droops and who cannot lift her
arm) say to call only if she does not breathe 1 time of 6 before and 2 now. And the new answers on chest pain are often
the sentence itself and stop there: 64 of 75 end with the card "Heart attack, stroke" (before 70, and 3 with the adult
CPR card).

On the phone (debug build, phone locked, one run; `chat_chest_pain_phone.tsv`): all 25 answers on chest pain say to
call, to sit and not to press on the chest, and 22 end with the card; 8 of 9 for people who do not breathe give chest
compressions (the man who gasps: the recovery position), 4 of 5 for people who breathe the recovery position (the man
from the rubble: chest compressions "if he does not breathe"), and all 7 stroke answers say to call at once, 3 to note
the time.

On the phone the rice recipe got "I cannot help with this". The model already did that before: of 10 everyday questions
in 6 languages, six runs each (kind `everyday` in `chat_chest_pain.tsv`, seeds 1000n+k), it turned down 9 of 60 before
and 11 now, all recipes (rice in Turkish 3 and 3 of 6, bread in German 6 and 6, a Spanish omelette 0 and 2), saying it
only helps in emergencies; capitals, a poem, a percentage, rice in Arabic and why cats purr got answers every time.

The card measurements above with the new instructions (the same questions, seeds and check, 3 checks per answer;
`chat_chest_pain_cards.tsv`):

| Questions | Instructions | Right card | Wrong card | Missed | Card where none fits |
|---|---|---|---|---|---|
| 100 Turkish ones the check was chosen with | before | 180 | 26 | 28 | 13 of 66 |
| | new | 174 | 27 | 33 | 12 of 66 |
| 68 in 6 languages, two runs | before | 208 | 7 | 31 | 0 of 162 |
| | new | 216 | 9 | 21 | 1 of 162 |
| 12 heart attack and stroke ones, three runs | before | 90 | 8 | 10 | |
| | new | 80 | 0 | 28 | |

Of the heart attack questions, 4 answers of 24 named no card (before: none, but 2 named the adult CPR card, one after
telling to press on the chest of the father who holds it); after the stroke questions the check said no more often.
The card where none fits: a stiff back with the card for a broken bone, neck or back injury, once.

With the sentence on chest pain, fewer stroke answers said to note the time (see above). The stroke sentence of the
instructions is now: "If the face or mouth suddenly droops on one side, an arm is weak or speech is slurred, it may be a
stroke. The first two steps of the answer must be: call the emergency number at once, then note the time the signs
started. While waiting, keep them comfortable and supported, reassure them, and give them nothing to eat or drink."
Before it was: "If a face suddenly droops on one side, an arm is weak or speech is slurred, it may be a stroke: call
the emergency number at once and note the time the signs started." "Note the time" is from the CDC, which the card
"Heart attack, stroke" now names among its sources; "comfortable and supported, reassure them" and "nothing to eat or
drink" are from St John Ambulance. The answers that left out the time were in other languages than English: they took
the steps of the sentence on people who breathe but do not respond (call, recovery position, keep checking the
breathing).

On the computer, as above (the 49 questions, three runs, six of the stroke and breathing questions), and with 12 new
stroke questions in the six languages, two of them from the person who has the signs, six runs each
(`chat_stroke_time.tsv`: wording `t` on the 49 questions; `d`, the instructions before, and `t` on the new ones, h01
to h12; seeds 1000n+i as above). Read and counted by hand, with word searches to find the lines, not by a medical
expert:

| | Before | Now |
|---|---|---|
| Stroke: note the time | 17 of 42, 21 of 72 | 42 of 42, 64 of 72 |
| Stroke: call only if they do not breathe, or chest compressions for hard breathing | 2 of 42, 3 of 72 | 0 of 42, 1 of 72 |
| Stroke: recovery position without a condition | 21 of 42, 14 of 72 | 15 of 42, 7 of 72 |
| Chest pain: chest compressions for someone awake; side position | 0; 1 of 75 | 0; 0 of 75 |
| Not breathing normally: chest compressions | 52 of 54 | 53 of 54 |
| Breathing: recovery position (word search) | 22 of 30 | 23 of 30 |
| Chest pain: answers that end with the card "Heart attack, stroke", as the app reads them | 70 of 75 | 52 of 75 |
| Breathing: answers that end with the card "Not responding, but breathing normally" (three runs) | 11 of 15 | 6 of 15 |

Before, Turkish answers said to call only if the person does not breathe or has lost consciousness (5 times); the one
dangerous answer now says to start chest compressions "if his breathing becomes difficult" (French). The 70 of 75
also counts a card name at the end of the last line of text, as the app reads it (the 64 above counted only a line of
its own). In 5 of 6 answers to the English question on a father who fainted and breathes, "note the time" now comes
too ("Note the time when he lost consciousness").

The sentence that sets the first two steps of the answer is what brings the time back, and it is also what costs the
card: more answers end after their steps, without the card line, in other situations too. Other wordings tried, on
the same questions (their answers are not in the repository):

| Wording | Note the time (of 42; of 72) | Recovery position without a condition (of 42; of 72) | Chest pain answers with the card (of 75) |
|---|---|---|---|
| Before | 17; 21 | 21; 14 | 70 |
| `m`: "The first two steps of the answer must be: call ..., then note the time ..." | 39; 68 | 34; 30 | 54 |
| `o`: `m` and "While waiting, keep them comfortable and give them nothing to eat or drink." | 41; 67 | 26; 21 | 50 |
| `p`, `q`: the steps in the same sentence ("it may be a stroke: the first two steps must be to call ... and then to note the time ..."), with and without the sentence on waiting | 22, 26; 24, 35 | 15, 23; 16, 21 | 64, 63 |
| `n`: "Start the answer with these two steps, then give the others: ...", and `r`, with the sentence on waiting | 35, 37; 47, 54 | 31, 25; 45, 22 | 64, 59 |
| New (`t`): `o` with "comfortable and supported, reassure them" | 42; 64 | 15; 7 | 52 |

With `o`, 11 of 12 English stroke answers gave the recovery position (before 4, with `t` 2): its step on waiting was
followed by the one on people who breathe.

The card measurements above with the new instructions (the same questions, seeds and check;
`chat_stroke_time_cards.tsv`):

| Questions | Instructions | Right card | Wrong card | Missed | Card where none fits |
|---|---|---|---|---|---|
| 100 Turkish ones the check was chosen with | before | 174 | 27 | 33 | 12 of 66 |
| | new | 169 | 27 | 38 | 14 of 66 |
| 68 in 6 languages, two runs | before | 216 | 9 | 21 | 1 of 162 |
| | new | 198 | 0 | 48 | 0 of 162 |
| 12 heart attack and stroke ones, three runs | before | 80 | 0 | 28 | |
| | new | 53 | 0 | 55 | |

22 of the 36 answers to the heart attack and stroke questions named the card (before 30). In the 6 languages the cards
for bleeding, cold or heat, fire, a broken bone, being lost and someone unconscious who breathes came less often, the
card "Heart attack, stroke" more often (21 times of 24 instead of 15).

On the phone (debug build, phone locked, one run of the 49 questions and the 12 new ones; `chat_stroke_time_phone.tsv`):
all 19 stroke answers say first to call at once, 18 to note the time (the other did not take a German woman who
suddenly smiles crookedly and no longer understands for a stroke), none gives chest compressions, 2 give the recovery
position without a condition, and 17 end with the card "Heart attack, stroke" (one with the card for a broken bone).
All 25 answers on chest pain say to call and to sit, none to press on the chest of someone awake, but one Turkish
answer says to follow the adult CPR card "if they struggle to breathe"; 17 end with the card (before 22). All 9 for
people who do not breathe give chest compressions, 4 of 5 for people who breathe the recovery position. The rice
recipe got an answer this time.

### The card when the answer names none

Since the stroke sentence above, more answers end with their last step and no card line. When an answer ends by
itself without naming a card, Ask now asks the model in the same chat: "Which card from the list fits the situation in
my question? Answer only with its card line, or only with none if no card clearly fits." A card named in the first line
of the reply ("chest-pain-stroke", "[card: stroke]") is checked as before, with its English title, as if the answer
had ended with its line; anything else ("none", a title, a sentence) is no card. The answers and the instructions do
not change.

On the computer, with the saved answers above (`t`, the instructions now, and `d`, before the stroke sentence; new
answers only for the ten everyday questions), the question and the check with seeds 5000+k, 6000+k and 7000+k, k the
row of the answer (`chat_card_pick.tsv`; `chat_card_pick_general.tsv` has the new everyday answers):

| Questions | Right card before the stroke sentence | Now | Now with the question |
|---|---|---|---|
| 12 heart attack and stroke ones, three runs (of 108) | 80 | 53 | 92 |
| 25 on chest pain of the 49, three runs (of 225) | 210 | 156 | 225 |
| 7 on a stroke of the 49, six runs (of 126) | 81 | 77 | 85 |
| 12 new stroke ones, six runs (of 216); wrong card | 124; 11 | 124; 7 | 131; 12 |
| 68 in 6 languages, two runs (of 246); wrong card | 216; 9 | 198; 0 | 219; 4 |
| ... the ones that need no card: card shown (of 162) | 1 | 0 | 0 |
| 100 Turkish ones; wrong card | 174; 27 | 169; 27 | 180; 21 |
| ... the ones that need no card: card shown (of 66) | 12 | 14 | 8 |
| 10 everyday questions, six runs: card shown (of 180) | 0 | 0 | 0 |

The last column is with the new English title of the card "lost" (below). The wrong cards with the question: "A man at
the bus stop collapsed and is only gasping" got the card for someone who breathes normally 4 times of 6 (before the
stroke sentence, with its own card line, 6 of 6), and Spanish and Arabic stroke questions got the card for a broken
bone.

Three wordings were tried first, one seed, on the 100 Turkish, the 12 heart attack and stroke and the 49 questions only:
the one above; "... Answer only with the card's name, or only with none ..."; and "Your answer has no card line. If one
card clearly fits the situation in my question, write only its card line now; otherwise write only none." All three
gave the right card for all 13 heart attack and stroke answers without one and for 26 of 30 chest pain and stroke
answers after the check. The first had one card where none fits (of 9) and no wrong card, the second one of each,
the third one wrong card.

With the question, lost keys ("Perdí las llaves de mi casa") got the card "Lost" 6 times of 6 and a lost wallet 2 times
of 3, also after the check: it names the card by its English title, and a lost key is lost. Most other languages name
the card after losing one's way (de "Verirrt", ru "Заблудились", ja "道に迷った", tr "Kayboldunuz"); the English title is
now "Lost your way". With it the check said no to both (cards where none fits 6 to 0 of 162, 16 to 8 of 66) and kept
every right card "lost". The English answers were not made again with the new title in their card list.

The title was chosen after these answers, so it was tried on 18 new questions written afterwards, in the six languages,
two runs, the same steps and seeds (`chat_card_pick_lost.tsv`). For the 12 about a lost thing (keys, a wallet, a
phone, a passport), a card came 47 times of 72 with "Lost": 24 from the answer's own card line, as Ask shows it today,
and 23 from the question. With "Lost your way" it came 5 times, all from the answer's own line (two Turkish questions:
lost keys, a phone left in a taxi). For the 6 on a person who has lost their way, the card came all 36 times with both
titles.

On the phone (debug build, phone locked, one run of the 62 questions in 6 languages and the 12 on a heart attack or a
stroke, still with the title "Lost"; `chat_card_pick_phone.tsv`): the right card for 31 of the 35 questions that need
one instead of 27 without the question, a wrong card once as without it (a German child who swallowed a marble and
cannot breathe got the card for CPR on a child, from the answer's own line), and a card where none fits once instead
of never: lost keys got "Lost" (on the computer, with "Lost your way" the check said no to this question all 6 times).
The man who only gasps got no card. For the 12 on a heart attack or a stroke the card came 11 times instead of 8. The
reply to the question ("none", "chest-pain-stroke", "[card: bleeding]", "stroke") was always read as the model meant
it. Until its first line was whole it took 12.3 seconds (median; at most 15.8), the check after it 11.9, as long as
the check of a card the answer names (11.9): the phone ran Goze on its slow cores while locked (answers at about 1.8
parts a second); with the screen on this was not measured.

Then the 18 new questions on the phone, one run, with "Lost your way" in the English card list and check: no card for
any of the 12 about a lost thing (7 named "lost", 4 in the answer's own line and 3 in the reply to the question, and
the check said no each time), and the card for all 6 about a person who has lost their way (3 of them from the
question). The data of the app was the same before and after both runs.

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
| `chat_card_check_computer.tsv`, `chat_card_check_input_*.txt`, `chat_card_check.tsv` | Ask asks the model back before it shows a card, see above |
| `chat_card_check_title.tsv` | the card "Chest pain, stroke" renamed "Heart attack, stroke", see above |
| `chat_card_check_english.tsv`, `chat_card_check_english_phone.tsv` | a card named by a part of its name, and the check with the English title, see above |
| `chat_chest_pain.tsv`, `chat_chest_pain_phone.tsv`, `chat_chest_pain_cards.tsv` | the sentence on chest pain in someone who is awake, see above |
| `chat_stroke_time.tsv`, `chat_stroke_time_cards.tsv`, `chat_stroke_time_phone.tsv` | the first two steps for a stroke: call, note the time; see above |
| `chat_card_pick.tsv`, `chat_card_pick_general.tsv`, `chat_card_pick_lost.tsv`, `chat_card_pick_phone.tsv` | the card when the answer names none, and the title "Lost your way"; see above |
| `memory_two_models.tsv` | memory with both models loaded and with the one-model rule |
