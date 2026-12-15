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

| Files | What |
|---|---|
| `input_en_tr.tsv`, `translation_*.tsv` | 20 English sentences translated into Turkish; sampling, context and thread settings |
| `translation_prompt.tsv` | format of the prompt and source language, see above |
| `chat_input.txt`, `chat_input_tr.txt` | questions used for the chat models |
| `chat_Q*.tsv`, `chat_S1.tsv`, `chat_G2*.tsv`, `chat_B2_memory.tsv` | chat models compared (Qwen3.5 2B, Gemma 4) and memory use |
| `chat_H_*.tsv` | threads for generation and for reading the prompt (`H_generation_prompt`) |
| `chat_W1_warmup.tsv` | first answer with the system instructions prepared in advance |
| `chat_cpr_input.txt`, `chat_cpr_*.tsv` | instructions for people who do not respond and do not breathe, see above |
| `memory_two_models.tsv` | memory with both models loaded and with the one-model rule |
