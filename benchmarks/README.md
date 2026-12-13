# Measurements

Raw results behind the technical choices in [docs/architecture.md](../docs/architecture.md): speed, memory and answer
quality of the on-device models, taken with the debug-only `BenchmarkActivity` and `MemoryCheckActivity` on one phone
(Helio G99, 12 GB RAM, Android 16, December 2026).

The prompts and most answers are in Turkish, the language the models were compared in. The answers are unedited model
output, including wrong ones. **They are test data, not emergency advice.**

| Files | What |
|---|---|
| `input_en_tr.tsv`, `translation_*.tsv` | 20 English sentences translated into Turkish; sampling, context and thread settings |
| `chat_input.txt`, `chat_input_tr.txt` | questions used for the chat models |
| `chat_Q*.tsv`, `chat_S1.tsv`, `chat_G2*.tsv`, `chat_B2_memory.tsv` | chat models compared (Qwen3.5 2B, Gemma 4) and memory use |
| `chat_H_*.tsv` | threads for generation and for reading the prompt (`H_generation_prompt`) |
| `chat_W1_warmup.tsv` | first answer with the system instructions prepared in advance |
| `memory_two_models.tsv` | memory with both models loaded and with the one-model rule |
