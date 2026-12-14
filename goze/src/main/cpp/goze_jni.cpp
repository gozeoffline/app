// Bridge to llama.cpp. Text is passed as byte arrays: Java joins incomplete UTF-8 characters.
#include <jni.h>

#include <dlfcn.h>
#include <sys/mman.h>

#include <cstdio>

#include <algorithm>
#include <cstring>
#include <string>
#include <vector>

#include "ggml-backend.h"
#include "ggml.h"
#include "gguf.h"
#include "llama.h"

namespace {

constexpr int BATCH = 512;
enum Code { OK = 0, TOO_LONG = 1, TEMPLATE = 2, ENGINE = 3 };

struct Engine {
    llama_model * model;
    llama_context * ctx;
    int context_size;
    // Chat: the tokens in memory and a snapshot of the state after the last prompt (without its last token).
    std::vector<llama_token> cache;
    std::vector<llama_token> snapshot_tokens;
    std::vector<uint8_t> snapshot;
    std::string first_message;  // first message kept when fitting into the context (so that the cut stays in the same place)
};

std::string to_text(JNIEnv * env, jbyteArray a) {
    const jsize n = env->GetArrayLength(a);
    std::string s(n, '\0');
    if (n > 0) env->GetByteArrayRegion(a, 0, n, reinterpret_cast<jbyte *>(&s[0]));
    return s;
}

bool tokenize(const llama_vocab * vocab, const std::string & s, bool add_special, bool parse_special,
                std::vector<llama_token> & out) {
    if (s.empty()) return true;
    const int len = static_cast<int>(s.size());
    const int n = -llama_tokenize(vocab, s.data(), len, nullptr, 0, add_special, parse_special);
    if (n <= 0) return false;
    std::vector<llama_token> t(n);
    const int m = llama_tokenize(vocab, s.data(), len, t.data(), n, add_special, parse_special);
    if (m < 0) return false;
    out.insert(out.end(), t.begin(), t.begin() + m);
    return true;
}

// Sends a part to Java; false: cancelled, or an error on the Java side.
bool send(JNIEnv * env, jobject output, jmethodID accept, const char * data, int n) {
    jbyteArray a = env->NewByteArray(n);
    if (a == nullptr) return false;
    if (n > 0) env->SetByteArrayRegion(a, 0, n, reinterpret_cast<const jbyte *>(data));
    const jboolean go_on = env->CallBooleanMethod(output, accept, a);
    env->DeleteLocalRef(a);
    return !env->ExceptionCheck() && go_on;
}

// The ggml-cpu variants are in the same folder as libgoze.so (useLegacyPackaging).
void load_backends() {
    static bool loaded = false;
    if (loaded) return;
    loaded = true;
    Dl_info info{};
    if (dladdr(reinterpret_cast<void *>(&load_backends), &info) == 0 || info.dli_fname == nullptr) return;
    std::string directory(info.dli_fname);
    const size_t end = directory.rfind('/');
    if (end == std::string::npos) return;
    directory.resize(end);
    ggml_backend_load_all_from_path(directory.c_str());
}

}  // namespace

// Reads the GGUF header without loading the model; returns "key=value" lines, or empty text if it cannot be read.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_core_goze_LlamaEngine_modelInfo(JNIEnv * env, jclass, jbyteArray path) {
    ggml_context * meta = nullptr;
    gguf_init_params p{};
    p.no_alloc = true;
    p.ctx = &meta;
    gguf_context * g = gguf_init_from_file(to_text(env, path).c_str(), p);
    if (g == nullptr) return env->NewByteArray(0);

    std::string s;
    auto text = [&](const char * name, const std::string & key) {
        const int64_t i = gguf_find_key(g, key.c_str());
        if (i >= 0 && gguf_get_kv_type(g, i) == GGUF_TYPE_STRING) {
            s += name;
            s += '=';
            s += gguf_get_val_str(g, i);
            s += '\n';
        }
    };
    auto number = [&](const char * name, const std::string & key) {
        const int64_t i = gguf_find_key(g, key.c_str());
        if (i < 0) return;
        long long v;
        switch (gguf_get_kv_type(g, i)) {
            case GGUF_TYPE_UINT32: v = gguf_get_val_u32(g, i); break;
            case GGUF_TYPE_INT32: v = gguf_get_val_i32(g, i); break;
            case GGUF_TYPE_UINT64: v = static_cast<long long>(gguf_get_val_u64(g, i)); break;
            case GGUF_TYPE_UINT16: v = gguf_get_val_u16(g, i); break;
            default: return;
        }
        s += name;
        s += '=';
        s += std::to_string(v);
        s += '\n';
    };

    text("name", "general.name");
    text("base", "general.basename");
    text("size", "general.size_label");
    text("version", "general.version");
    text("license", "general.license");
    text("architecture", "general.architecture");
    number("file_type", "general.file_type");
    const int64_t ai = gguf_find_key(g, "general.architecture");
    // The type check is required: a field of the wrong type makes ggml abort the process through GGML_ASSERT (broken or
    // malicious file).
    const std::string architecture = ai >= 0 && gguf_get_kv_type(g, ai) == GGUF_TYPE_STRING ? gguf_get_val_str(g, ai) : "";
    number("layers", architecture + ".block_count");
    number("embedding", architecture + ".embedding_length");
    number("heads", architecture + ".attention.head_count");
    number("heads_kv", architecture + ".attention.head_count_kv");
    number("context", architecture + ".context_length");
    const int64_t ti = gguf_find_key(g, "tokenizer.ggml.tokens");
    if (ti >= 0 && gguf_get_kv_type(g, ti) == GGUF_TYPE_ARRAY) s += "vocabulary=" + std::to_string(gguf_get_arr_n(g, ti)) + "\n";

    long long parameters = 0;
    if (meta != nullptr) {
        for (ggml_tensor * t = ggml_get_first_tensor(meta); t != nullptr; t = ggml_get_next_tensor(meta, t)) {
            parameters += ggml_nelements(t);
        }
    }
    s += "parameters=" + std::to_string(parameters) + "\n";
    s += "tensors=" + std::to_string(gguf_get_n_tensors(g)) + "\n";

    gguf_free(g);
    if (meta != nullptr) ggml_free(meta);
    // As bytes: text in the file may not be valid UTF-8, which NewStringUTF does not tolerate.
    const jsize n = static_cast<jsize>(s.size());
    jbyteArray out = env->NewByteArray(n);
    if (out != nullptr) env->SetByteArrayRegion(out, 0, n, reinterpret_cast<const jbyte *>(s.data()));
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_core_goze_LlamaEngine_cpuVariant(JNIEnv * env, jclass) {
    load_backends();
    std::string s;
    for (size_t i = 0; i < ggml_backend_reg_count(); ++i) {
        if (!s.empty()) s += ", ";
        s += ggml_backend_reg_name(ggml_backend_reg_get(i));
    }
    ggml_backend_dev_t cpu = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU);
    if (cpu != nullptr) {
        s += " / ";
        s += ggml_backend_dev_description(cpu);
    }
    return env->NewStringUTF(s.c_str());
}

// The weights are rearranged for the CPU and copied to separate memory, while the file pages that were read stayed
// mapped and were counted a second time (PSS about 4 GB with Gemma; MIUI killed the service because of it). After
// loading, the pages of the mapping are released: tables read directly from the mapping (embeddings) come back with
// only the rows that are used.
void release_mapping(const std::string & path) {
    const size_t slash = path.find_last_of('/');
    const std::string name = slash == std::string::npos ? path : path.substr(slash);
    FILE * f = std::fopen("/proc/self/maps", "r");
    if (f == nullptr) return;
    char line[1024];
    while (std::fgets(line, sizeof(line), f) != nullptr) {
        std::string s(line);
        while (!s.empty() && (s.back() == '\n' || s.back() == ' ')) s.pop_back();
        if (s.size() < name.size() || s.compare(s.size() - name.size(), name.size(), name) != 0) continue;
        unsigned long start = 0, end = 0;
        if (std::sscanf(line, "%lx-%lx", &start, &end) == 2 && end > start) {
            madvise(reinterpret_cast<void *>(start), end - start, MADV_DONTNEED);
        }
    }
    std::fclose(f);
}

extern "C" JNIEXPORT jlong JNICALL
Java_core_goze_LlamaEngine_load(JNIEnv * env, jclass, jbyteArray path, jint threads, jint batch_threads,
                                   jint context_size) {
    load_backends();
    llama_backend_init();
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    const std::string file = to_text(env, path);
    llama_model * model = llama_model_load_from_file(file.c_str(), mp);
    if (model == nullptr) return 0;
    release_mapping(file);
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = context_size;
    cp.n_batch = BATCH;
    cp.n_threads = threads;
    cp.n_threads_batch = batch_threads; // prompt processing is limited by arithmetic: use more cores
    llama_context * ctx = llama_init_from_model(model, cp);
    if (ctx == nullptr) {
        llama_model_free(model);
        return 0;
    }
    Engine * m = new Engine();
    m->model = model;
    m->ctx = ctx;
    m->context_size = context_size;
    return reinterpret_cast<jlong>(m);
}

// What the model's template puts before and after a single message of the user.
static bool around_message(const char * chat_template, std::string & before, std::string & after) {
    if (std::strstr(chat_template, "<｜hy_User｜>{{") != nullptr) {
        // Hy-MT3. This llama.cpp version takes its template for the one of HunyuanVL, which puts the user token after
        // the message and has no assistant token. The model then often returned the text untranslated.
        before = "<｜hy_begin▁of▁sentence｜><｜hy_User｜>";
        after = "<｜hy_Assistant｜>";
        return true;
    }
    // Render the template with a marker and split it in two.
    const char * marker = "@@GOZE@@";
    const llama_chat_message message = {"user", marker};
    std::vector<char> buffer(8192);
    const int n = llama_chat_apply_template(chat_template, &message, 1, true, buffer.data(),
                                            static_cast<int>(buffer.size()));
    if (n < 0 || n > static_cast<int>(buffer.size())) return false;
    const std::string rendered(buffer.data(), n);
    const size_t p = rendered.find(marker);
    if (p == std::string::npos) return false;
    before = rendered.substr(0, p);
    after = rendered.substr(p + std::strlen(marker));
    return true;
}

extern "C" JNIEXPORT jint JNICALL
Java_core_goze_LlamaEngine_generate(JNIEnv * env, jclass, jlong handle, jbyteArray prompt, jobject output,
                                  jboolean alternative) {
    Engine * m = reinterpret_cast<Engine *>(handle);
    const llama_vocab * vocab = llama_model_get_vocab(m->model);
    const jmethodID accept = env->GetMethodID(env->GetObjectClass(output), "accept", "([B)Z");
    if (accept == nullptr) return ENGINE;

    const char * chat_template = llama_model_chat_template(m->model, nullptr);
    std::string before, after;
    if (chat_template == nullptr || !around_message(chat_template, before, after)) return TEMPLATE;

    // The template and the user's text are decoded separately: the text never becomes special tokens.
    std::vector<llama_token> tokens;
    if (!tokenize(vocab, before, true, true, tokens) ||
        !tokenize(vocab, to_text(env, prompt), false, false, tokens) ||
        !tokenize(vocab, after, false, true, tokens)) {
        return ENGINE;
    }
    const int input_size = static_cast<int>(tokens.size());
    if (input_size > m->context_size / 2) return TOO_LONG;  // there must be room left for the translation

    llama_memory_clear(llama_get_memory(m->ctx), true);
    m->cache.clear();
    for (int i = 0; i < input_size; i += BATCH) {
        if (!send(env, output, accept, nullptr, 0)) return OK;  // check for cancellation
        const int size = std::min(BATCH, input_size - i);
        if (llama_decode(m->ctx, llama_batch_get_one(tokens.data() + i, size)) != 0) return ENGINE;
    }

    // Default: the most likely token (same text, same translation). Alternative: the settings from the model page.
    llama_sampler * s = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(s, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.05f, 0.0f, 0.0f));
    if (!alternative) {
        llama_sampler_chain_add(s, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(s, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(s, llama_sampler_init_top_p(0.6f, 1));
        llama_sampler_chain_add(s, llama_sampler_init_temp(0.7f));
        llama_sampler_chain_add(s, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    int code = TOO_LONG;  // if the loop ends because the context is full, the translation is incomplete
    for (int generated = 0; input_size + generated < m->context_size - 1; ++generated) {
        llama_token t = llama_sampler_sample(s, m->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) {
            code = OK;
            break;
        }
        char piece[256];
        const int size = llama_token_to_piece(vocab, t, piece, sizeof(piece), 0, false);
        if (!send(env, output, accept, piece, std::max(size, 0))) {
            code = OK;
            break;
        }
        if (llama_decode(m->ctx, llama_batch_get_one(&t, 1)) != 0) {
            code = ENGINE;
            break;
        }
    }
    llama_sampler_free(s);
    return code;
}

// ---------------------------------------------------------------- Chat (Goze Ask)
namespace {

constexpr int TRUNCATED = 4;  // the answer reached the limit
const char * const NO_THINKING = "<think>\n\n</think>\n\n";

// Turns the messages into tokens with the model's template: those in [0, fixed) and [start, n). Message texts are not
// decoded as special tokens (if a user types "<|im_end|>" it stays text).
int tokenize_chat(const Engine * m, const char * chat_template, bool thinking, const std::vector<std::string> & role,
                     const std::vector<std::string> & content, int fixed, int start, std::vector<llama_token> & out) {
    const llama_vocab * vocab = llama_model_get_vocab(m->model);
    std::vector<int> selected;
    for (int i = 0; i < fixed; ++i) selected.push_back(i);
    for (int i = start; i < static_cast<int>(role.size()); ++i) selected.push_back(i);
    std::vector<std::string> marker(selected.size());
    std::vector<llama_chat_message> messages(selected.size());
    for (size_t k = 0; k < selected.size(); ++k) marker[k] = "@@GOZE" + std::to_string(k) + "@@";
    for (size_t k = 0; k < selected.size(); ++k) messages[k] = {role[selected[k]].c_str(), marker[k].c_str()};

    std::string rendered;
    if (std::strstr(chat_template, "<|turn>") != nullptr) {
        // Gemma 4: not in the template list of this llama.cpp version. The format without thinking (from the model's
        // template).
        for (size_t k = 0; k < selected.size(); ++k) {
            const std::string & r = role[selected[k]];
            rendered += "<|turn>" + (r == "assistant" ? std::string("model") : r) + "\n" + marker[k] + "<turn|>\n";
        }
        rendered += "<|turn>model\n";
    } else {
        std::vector<char> buffer(8192);
        int n = llama_chat_apply_template(chat_template, messages.data(), messages.size(), true, buffer.data(),
                                          static_cast<int>(buffer.size()));
        if (n > static_cast<int>(buffer.size())) {
            buffer.resize(n);
            n = llama_chat_apply_template(chat_template, messages.data(), messages.size(), true, buffer.data(), n);
        }
        if (n < 0) return TEMPLATE;
        rendered.assign(buffer.data(), n);
    }

    size_t position = 0;
    for (size_t k = 0; k < selected.size(); ++k) {
        const size_t p = rendered.find(marker[k], position);
        if (p == std::string::npos) return TEMPLATE;
        if (!tokenize(vocab, rendered.substr(position, p - position), position == 0, true, out)) return ENGINE;
        // In templates with thinking (Qwen) thinking is off: an empty thinking block. It is added to earlier answers
        // too, so that they match the tokens in memory and are not computed again.
        if (thinking && role[selected[k]] == "assistant" && !tokenize(vocab, NO_THINKING, false, true, out)) {
            return ENGINE;
        }
        if (!tokenize(vocab, content[selected[k]], false, false, out)) return ENGINE;
        position = p + marker[k].size();
    }
    if (!tokenize(vocab, rendered.substr(position), false, true, out)) return ENGINE;
    if (thinking && !tokenize(vocab, NO_THINKING, false, true, out)) return ENGINE;
    return OK;
}

void clear_memory(Engine * m) {
    llama_memory_clear(llama_get_memory(m->ctx), true);
    m->cache.clear();
}

// Decodes the range t[start, end) and appends it to the memory. false: error, or cancelled (cancelled = true).
bool decode(JNIEnv * env, jobject output, jmethodID accept, Engine * m, std::vector<llama_token> & t, size_t start,
         size_t end, bool & cancelled) {
    for (size_t i = start; i < end; i += BATCH) {
        if (!send(env, output, accept, nullptr, 0)) {
            cancelled = true;
            return false;
        }
        const int size = static_cast<int>(std::min<size_t>(BATCH, end - i));
        if (llama_decode(m->ctx, llama_batch_get_one(t.data() + i, size)) != 0) return false;
        m->cache.insert(m->cache.end(), t.begin() + i, t.begin() + i + size);
    }
    return true;
}

}  // namespace

// roles/contents: UTF-8 byte arrays. Returns OK, TOO_LONG, TEMPLATE, ENGINE or TRUNCATED.
extern "C" JNIEXPORT jint JNICALL
Java_core_goze_LlamaEngine_generateChat(JNIEnv * env, jclass, jlong handle, jobjectArray roles,
                                        jobjectArray contents, jint max_answer, jobject output) {
    Engine * m = reinterpret_cast<Engine *>(handle);
    const llama_vocab * vocab = llama_model_get_vocab(m->model);
    const jmethodID accept = env->GetMethodID(env->GetObjectClass(output), "accept", "([B)Z");
    if (accept == nullptr) return ENGINE;
    const char * chat_template = llama_model_chat_template(m->model, nullptr);
    if (chat_template == nullptr) return TEMPLATE;
    const bool thinking = std::strstr(chat_template, "<think>") != nullptr;

    const int n = env->GetArrayLength(roles);
    if (n == 0 || env->GetArrayLength(contents) != n) return ENGINE;
    std::vector<std::string> role(n), content(n);
    for (int i = 0; i < n; ++i) {
        auto r = static_cast<jbyteArray>(env->GetObjectArrayElement(roles, i));
        auto c = static_cast<jbyteArray>(env->GetObjectArrayElement(contents, i));
        role[i] = to_text(env, r);
        content[i] = to_text(env, c);
        env->DeleteLocalRef(r);
        env->DeleteLocalRef(c);
    }

    // Fit into the context: the system message stays and the oldest messages are dropped. The cut must not move on
    // every turn (otherwise the whole history is computed again for each question): start from the previous first
    // message and, if that does not fit, cut down to 60% of the budget.
    const int fixed = role[0] == "system" ? 1 : 0;
    const int budget = m->context_size - max_answer;
    int start = fixed;
    for (int i = fixed; i < n; ++i) {
        if (role[i] + '\n' + content[i] == m->first_message) {
            start = i;
            break;
        }
    }
    std::vector<llama_token> tokens;
    int code = tokenize_chat(m, chat_template, thinking, role, content, fixed, start, tokens);
    if (code != OK) return code;
    if (static_cast<int>(tokens.size()) > budget) {
        const int target = budget * 6 / 10;
        bool fits = false;
        while (++start < n) {
            if (role[start] != "user") continue;
            tokens.clear();
            code = tokenize_chat(m, chat_template, thinking, role, content, fixed, start, tokens);
            if (code != OK) return code;
            const int size = static_cast<int>(tokens.size());
            if (size <= target || (size <= budget && start == n - 1)) {
                fits = true;
                break;
            }
        }
        if (!fits) return TOO_LONG;
    }
    if (tokens.empty()) return TEMPLATE;
    m->first_message = start < n ? role[start] + '\n' + content[start] : "";

    // Do not recompute the common prefix already in memory. The last token is decoded separately: a snapshot of the
    // state is taken before it (to regenerate the same question, and for hybrid models that cannot remove tokens from
    // the end).
    llama_memory_t memory = llama_get_memory(m->ctx);
    const size_t end = tokens.size() - 1;
    size_t common = 0;
    while (common < m->cache.size() && common < end && m->cache[common] == tokens[common]) ++common;
    if (common < m->cache.size()) {
        if (common > 0 && llama_memory_seq_rm(memory, 0, static_cast<llama_pos>(common), -1)) {
            m->cache.resize(common);
        } else {
            clear_memory(m);
            common = 0;
            const std::vector<llama_token> & g = m->snapshot_tokens;
            if (!m->snapshot.empty() && g.size() <= end && std::equal(g.begin(), g.end(), tokens.begin())) {
                if (llama_state_seq_set_data(m->ctx, m->snapshot.data(), m->snapshot.size(), 0) > 0) {
                    m->cache = g;
                    common = g.size();
                } else {
                    clear_memory(m);
                }
            }
        }
    }

    bool cancelled = false;
    if (!decode(env, output, accept, m, tokens, common, end, cancelled)) {
        if (cancelled) return OK;
        clear_memory(m);
        return ENGINE;
    }
    const bool same = m->snapshot_tokens.size() == end &&
                      std::equal(m->snapshot_tokens.begin(), m->snapshot_tokens.end(), tokens.begin());
    if (!same) {
        const size_t state_size = llama_state_seq_get_size(m->ctx, 0);
        m->snapshot.resize(state_size);
        if (state_size > 0 && llama_state_seq_get_data(m->ctx, m->snapshot.data(), state_size, 0) == state_size) {
            m->snapshot_tokens.assign(tokens.begin(), tokens.begin() + end);
        } else {
            m->snapshot.clear();
            m->snapshot_tokens.clear();
        }
    }
    if (!decode(env, output, accept, m, tokens, end, end + 1, cancelled)) {
        if (cancelled) return OK;
        clear_memory(m);
        return ENGINE;
    }

    // Model page of Qwen3.5 (without thinking): temperature 0.7, top_p 0.8, top_k 20. Same repetition penalty as
    // translation.
    llama_sampler * s = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(s, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.05f, 0.0f, 0.0f));
    llama_sampler_chain_add(s, llama_sampler_init_top_k(20));
    llama_sampler_chain_add(s, llama_sampler_init_top_p(0.8f, 1));
    llama_sampler_chain_add(s, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(s, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    code = OK;
    for (int generated = 0;; ++generated) {
        if (generated >= max_answer || static_cast<int>(m->cache.size()) >= m->context_size - 1) {
            code = TRUNCATED;
            break;
        }
        llama_token t = llama_sampler_sample(s, m->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) break;
        char piece[256];
        const int size = llama_token_to_piece(vocab, t, piece, sizeof(piece), 0, false);
        if (!send(env, output, accept, piece, std::max(size, 0))) break;
        if (llama_decode(m->ctx, llama_batch_get_one(&t, 1)) != 0) {
            clear_memory(m);
            code = ENGINE;
            break;
        }
        m->cache.push_back(t);
    }
    llama_sampler_free(s);
    return code;
}

extern "C" JNIEXPORT void JNICALL
Java_core_goze_LlamaEngine_release(JNIEnv *, jclass, jlong handle) {
    Engine * m = reinterpret_cast<Engine *>(handle);
    llama_free(m->ctx);
    llama_model_free(m->model);
    delete m;
}
