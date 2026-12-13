# Measurements

Raw results behind the technical choices in [docs/architecture.md](../docs/architecture.md): speed, memory and answer
quality of the on-device models, taken with the debug-only `OlcumActivity` and `BellekSinamaActivity` on one phone
(Helio G99, 12 GB RAM, Android 16, December 2026). Column names and prompts are Turkish.

The answers are unedited model output, including wrong ones. **They are test data, not emergency advice.**

| Files | What |
|---|---|
| `girdi_en_tr.tsv`, `sonuc_*.tsv` | 20 English sentences translated into Turkish; sampling, context and thread settings |
| `sohbet_girdi.txt`, `sohbet_tr10.txt` | questions used for the chat models |
| `sohbet_Q*.tsv`, `sohbet_S1.tsv`, `sohbet_G2*.tsv`, `sohbet_B2_bellek.tsv` | chat models compared (Qwen3.5, Gemma 4) and memory use |
| `sohbet_H_*.tsv` | threads for generation and for reading the prompt (`H_generation_prompt`) |
| `sohbet_W1_isinma.tsv` | first answer with the system instructions prepared in advance |
| `bellek_iki_model.tsv` | memory with both models loaded and with the one-model rule |
