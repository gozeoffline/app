// llama.cpp köprüsü. Metinler bayt dizisi olarak geçer: yarım UTF-8 karakterleri Java birleştirir.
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

constexpr int OBEK = 512;
enum Kod { TAMAM = 0, UZUN = 1, SABLON = 2, MOTOR = 3 };

struct Motor {
    llama_model * model;
    llama_context * ctx;
    int baglam;
    // Sohbet: bellekteki belirteçler ve son istemin (son belirteç hariç) durum görüntüsü.
    std::vector<llama_token> onbellek;
    std::vector<llama_token> goruntu_belirtec;
    std::vector<uint8_t> goruntu;
    std::string ilk_mesaj;  // bağlama sığdırırken korunan ilk mesaj (kırpma noktası sabit kalsın)
};

std::string metne(JNIEnv * env, jbyteArray a) {
    const jsize n = env->GetArrayLength(a);
    std::string s(n, '\0');
    if (n > 0) env->GetByteArrayRegion(a, 0, n, reinterpret_cast<jbyte *>(&s[0]));
    return s;
}

bool belirtecle(const llama_vocab * vocab, const std::string & s, bool ekle_ozel, bool ozel_coz,
                std::vector<llama_token> & cikis) {
    if (s.empty()) return true;
    const int len = static_cast<int>(s.size());
    const int n = -llama_tokenize(vocab, s.data(), len, nullptr, 0, ekle_ozel, ozel_coz);
    if (n <= 0) return false;
    std::vector<llama_token> t(n);
    const int m = llama_tokenize(vocab, s.data(), len, t.data(), n, ekle_ozel, ozel_coz);
    if (m < 0) return false;
    cikis.insert(cikis.end(), t.begin(), t.begin() + m);
    return true;
}

// Java'ya parça yollar; false: iptal edildi ya da Java tarafında hata var.
bool yolla(JNIEnv * env, jobject akis, jmethodID bayt, const char * veri, int n) {
    jbyteArray a = env->NewByteArray(n);
    if (a == nullptr) return false;
    if (n > 0) env->SetByteArrayRegion(a, 0, n, reinterpret_cast<const jbyte *>(veri));
    const jboolean surdur = env->CallBooleanMethod(akis, bayt, a);
    env->DeleteLocalRef(a);
    return !env->ExceptionCheck() && surdur;
}

// ggml-cpu sürümleri libgoze.so ile aynı klasörde durur (useLegacyPackaging).
void arkaUclariYukle() {
    static bool yuklendi = false;
    if (yuklendi) return;
    yuklendi = true;
    Dl_info bilgi{};
    if (dladdr(reinterpret_cast<void *>(&arkaUclariYukle), &bilgi) == 0 || bilgi.dli_fname == nullptr) return;
    std::string dizin(bilgi.dli_fname);
    const size_t son = dizin.rfind('/');
    if (son == std::string::npos) return;
    dizin.resize(son);
    ggml_backend_load_all_from_path(dizin.c_str());
}

}  // namespace

// Modeli yüklemeden GGUF başlığını okur; "anahtar=değer" satırları döndürür, okunamazsa boş metin.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_core_goze_LlamaMotor_modelBilgisi(JNIEnv * env, jclass, jbyteArray yol) {
    ggml_context * meta = nullptr;
    gguf_init_params p{};
    p.no_alloc = true;
    p.ctx = &meta;
    gguf_context * g = gguf_init_from_file(metne(env, yol).c_str(), p);
    if (g == nullptr) return env->NewByteArray(0);

    std::string s;
    auto metin = [&](const char * ad, const std::string & anahtar) {
        const int64_t i = gguf_find_key(g, anahtar.c_str());
        if (i >= 0 && gguf_get_kv_type(g, i) == GGUF_TYPE_STRING) {
            s += ad;
            s += '=';
            s += gguf_get_val_str(g, i);
            s += '\n';
        }
    };
    auto sayi = [&](const char * ad, const std::string & anahtar) {
        const int64_t i = gguf_find_key(g, anahtar.c_str());
        if (i < 0) return;
        long long v;
        switch (gguf_get_kv_type(g, i)) {
            case GGUF_TYPE_UINT32: v = gguf_get_val_u32(g, i); break;
            case GGUF_TYPE_INT32: v = gguf_get_val_i32(g, i); break;
            case GGUF_TYPE_UINT64: v = static_cast<long long>(gguf_get_val_u64(g, i)); break;
            case GGUF_TYPE_UINT16: v = gguf_get_val_u16(g, i); break;
            default: return;
        }
        s += ad;
        s += '=';
        s += std::to_string(v);
        s += '\n';
    };

    metin("ad", "general.name");
    metin("temel", "general.basename");
    metin("boyut", "general.size_label");
    metin("surum", "general.version");
    metin("lisans", "general.license");
    metin("mimari", "general.architecture");
    sayi("dosya_turu", "general.file_type");
    const int64_t mi = gguf_find_key(g, "general.architecture");
    // Tür denetimi şart: yanlış türde alan ggml'de GGML_ASSERT ile süreci düşürür (bozuk ya da kötü niyetli dosya).
    const std::string mimari = mi >= 0 && gguf_get_kv_type(g, mi) == GGUF_TYPE_STRING ? gguf_get_val_str(g, mi) : "";
    sayi("katman", mimari + ".block_count");
    sayi("gomme", mimari + ".embedding_length");
    sayi("baslik", mimari + ".attention.head_count");
    sayi("baslik_kv", mimari + ".attention.head_count_kv");
    sayi("baglam", mimari + ".context_length");
    const int64_t ti = gguf_find_key(g, "tokenizer.ggml.tokens");
    if (ti >= 0 && gguf_get_kv_type(g, ti) == GGUF_TYPE_ARRAY) s += "sozluk=" + std::to_string(gguf_get_arr_n(g, ti)) + "\n";

    long long parametre = 0;
    if (meta != nullptr) {
        for (ggml_tensor * t = ggml_get_first_tensor(meta); t != nullptr; t = ggml_get_next_tensor(meta, t)) {
            parametre += ggml_nelements(t);
        }
    }
    s += "parametre=" + std::to_string(parametre) + "\n";
    s += "tensor=" + std::to_string(gguf_get_n_tensors(g)) + "\n";

    gguf_free(g);
    if (meta != nullptr) ggml_free(meta);
    // Bayt olarak: dosyadaki metin geçerli UTF-8 olmayabilir, NewStringUTF bunu kaldırmaz.
    const jsize n = static_cast<jsize>(s.size());
    jbyteArray cikis = env->NewByteArray(n);
    if (cikis != nullptr) env->SetByteArrayRegion(cikis, 0, n, reinterpret_cast<const jbyte *>(s.data()));
    return cikis;
}

extern "C" JNIEXPORT jstring JNICALL
Java_core_goze_LlamaMotor_cpuSurumu(JNIEnv * env, jclass) {
    arkaUclariYukle();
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

// Ağırlıklar CPU için yeniden düzenlenip ayrı belleğe kopyalanıyor; okunan dosya sayfaları ise eşlemede kalıp
// ikinci kez sayılıyordu (Gemma'da PSS ~4 GB; MIUI bu yüzden Core'u öldürdü). Yüklemeden sonra eşlemenin sayfaları
// süreçten bırakılır: doğrudan eşlemeden okunan tablolar (gömmeler) yalnız kullanılan satırlarıyla geri gelir.
void eslemeyiBirak(const std::string & yol) {
    const size_t bolu = yol.find_last_of('/');
    const std::string ad = bolu == std::string::npos ? yol : yol.substr(bolu);
    FILE * f = std::fopen("/proc/self/maps", "r");
    if (f == nullptr) return;
    char satir[1024];
    while (std::fgets(satir, sizeof(satir), f) != nullptr) {
        std::string s(satir);
        while (!s.empty() && (s.back() == '\n' || s.back() == ' ')) s.pop_back();
        if (s.size() < ad.size() || s.compare(s.size() - ad.size(), ad.size(), ad) != 0) continue;
        unsigned long bas = 0, son = 0;
        if (std::sscanf(satir, "%lx-%lx", &bas, &son) == 2 && son > bas) {
            madvise(reinterpret_cast<void *>(bas), son - bas, MADV_DONTNEED);
        }
    }
    std::fclose(f);
}

extern "C" JNIEXPORT jlong JNICALL
Java_core_goze_LlamaMotor_yukle(JNIEnv * env, jclass, jbyteArray yol, jint is_parcacigi, jint is_toplu,
                                   jint baglam) {
    arkaUclariYukle();
    llama_backend_init();
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    const std::string dosya = metne(env, yol);
    llama_model * model = llama_model_load_from_file(dosya.c_str(), mp);
    if (model == nullptr) return 0;
    eslemeyiBirak(dosya);
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = baglam;
    cp.n_batch = OBEK;
    cp.n_threads = is_parcacigi;
    cp.n_threads_batch = is_toplu; // istem işleme hesap ağırlıklı: daha çok çekirdek
    llama_context * ctx = llama_init_from_model(model, cp);
    if (ctx == nullptr) {
        llama_model_free(model);
        return 0;
    }
    Motor * m = new Motor();
    m->model = model;
    m->ctx = ctx;
    m->baglam = baglam;
    return reinterpret_cast<jlong>(m);
}

extern "C" JNIEXPORT jint JNICALL
Java_core_goze_LlamaMotor_uret(JNIEnv * env, jclass, jlong tutamac, jbyteArray istem, jobject akis,
                                  jboolean alternatif) {
    Motor * m = reinterpret_cast<Motor *>(tutamac);
    const llama_vocab * vocab = llama_model_get_vocab(m->model);
    const jmethodID bayt = env->GetMethodID(env->GetObjectClass(akis), "bayt", "([B)Z");
    if (bayt == nullptr) return MOTOR;

    // Şablonu bir işaretle üretip ikiye böl: kullanıcı metni özel belirteç olarak çözülmesin.
    const char * sablon_adi = llama_model_chat_template(m->model, nullptr);
    if (sablon_adi == nullptr) return SABLON;
    const char * isaret = "@@GOZE@@";
    const llama_chat_message mesaj = {"user", isaret};
    std::vector<char> tampon(8192);
    const int n = llama_chat_apply_template(sablon_adi, &mesaj, 1, true, tampon.data(),
                                            static_cast<int>(tampon.size()));
    if (n < 0 || n > static_cast<int>(tampon.size())) return SABLON;
    const std::string sablon(tampon.data(), n);
    const size_t p = sablon.find(isaret);
    if (p == std::string::npos) return SABLON;

    std::vector<llama_token> belirtecler;
    if (!belirtecle(vocab, sablon.substr(0, p), true, true, belirtecler) ||
        !belirtecle(vocab, metne(env, istem), false, false, belirtecler) ||
        !belirtecle(vocab, sablon.substr(p + std::strlen(isaret)), false, true, belirtecler)) {
        return MOTOR;
    }
    const int giris = static_cast<int>(belirtecler.size());
    if (giris > m->baglam / 2) return UZUN;  // çeviri için de yer kalmalı

    llama_memory_clear(llama_get_memory(m->ctx), true);
    m->onbellek.clear();
    for (int i = 0; i < giris; i += OBEK) {
        if (!yolla(env, akis, bayt, nullptr, 0)) return TAMAM;  // iptal denetimi
        const int boy = std::min(OBEK, giris - i);
        if (llama_decode(m->ctx, llama_batch_get_one(belirtecler.data() + i, boy)) != 0) return MOTOR;
    }

    // Varsayılan: en olası belirteç (aynı metin, aynı çeviri). Alternatif: model sayfasındaki ayarlar.
    llama_sampler * s = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(s, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.05f, 0.0f, 0.0f));
    if (!alternatif) {
        llama_sampler_chain_add(s, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(s, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(s, llama_sampler_init_top_p(0.6f, 1));
        llama_sampler_chain_add(s, llama_sampler_init_temp(0.7f));
        llama_sampler_chain_add(s, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    int kod = UZUN;  // döngü bağlam dolarak biterse çeviri yarımdır
    for (int uretilen = 0; giris + uretilen < m->baglam - 1; ++uretilen) {
        llama_token t = llama_sampler_sample(s, m->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) {
            kod = TAMAM;
            break;
        }
        char parca[256];
        const int boy = llama_token_to_piece(vocab, t, parca, sizeof(parca), 0, false);
        if (!yolla(env, akis, bayt, parca, std::max(boy, 0))) {
            kod = TAMAM;
            break;
        }
        if (llama_decode(m->ctx, llama_batch_get_one(&t, 1)) != 0) {
            kod = MOTOR;
            break;
        }
    }
    llama_sampler_free(s);
    return kod;
}

// ---------------------------------------------------------------- Sohbet (Goze Sor)
namespace {

constexpr int KESIK = 4;  // cevap üst sınıra ulaştı
const char * const DUSUNME_YOK = "<think>\n\n</think>\n\n";

// Mesajları modelin şablonuyla belirteçlere çevirir: [0, sabit) ve [bas, n) aralığındaki mesajlar.
// Mesaj metinleri özel belirteç olarak çözülmez (kullanıcı "<|im_end|>" yazsa da metin kalır).
int sohbetBelirtecle(const Motor * m, const char * sablon_adi, bool dusunme, const std::vector<std::string> & rol,
                     const std::vector<std::string> & icerik, int sabit, int bas, std::vector<llama_token> & cikis) {
    const llama_vocab * vocab = llama_model_get_vocab(m->model);
    std::vector<int> secilen;
    for (int i = 0; i < sabit; ++i) secilen.push_back(i);
    for (int i = bas; i < static_cast<int>(rol.size()); ++i) secilen.push_back(i);
    std::vector<std::string> isaret(secilen.size());
    std::vector<llama_chat_message> msj(secilen.size());
    for (size_t k = 0; k < secilen.size(); ++k) isaret[k] = "@@GOZE" + std::to_string(k) + "@@";
    for (size_t k = 0; k < secilen.size(); ++k) msj[k] = {rol[secilen[k]].c_str(), isaret[k].c_str()};

    std::string sablon;
    if (std::strstr(sablon_adi, "<|turn>") != nullptr) {
        // Gemma 4: bu llama.cpp sürümünün şablon listesinde yok. Düşünme kapalı biçim (model şablonundan).
        for (size_t k = 0; k < secilen.size(); ++k) {
            const std::string & r = rol[secilen[k]];
            sablon += "<|turn>" + (r == "assistant" ? std::string("model") : r) + "\n" + isaret[k] + "<turn|>\n";
        }
        sablon += "<|turn>model\n";
    } else {
        std::vector<char> tampon(8192);
        int n = llama_chat_apply_template(sablon_adi, msj.data(), msj.size(), true, tampon.data(),
                                          static_cast<int>(tampon.size()));
        if (n > static_cast<int>(tampon.size())) {
            tampon.resize(n);
            n = llama_chat_apply_template(sablon_adi, msj.data(), msj.size(), true, tampon.data(), n);
        }
        if (n < 0) return SABLON;
        sablon.assign(tampon.data(), n);
    }

    size_t konum = 0;
    for (size_t k = 0; k < secilen.size(); ++k) {
        const size_t p = sablon.find(isaret[k], konum);
        if (p == std::string::npos) return SABLON;
        if (!belirtecle(vocab, sablon.substr(konum, p - konum), konum == 0, true, cikis)) return MOTOR;
        // Düşünmeli şablonlarda (Qwen) düşünme kapalı: boş düşünme bloğu. Geçmiş cevaplara da eklenir ki
        // bellekteki belirteçlerle birebir aynı kalsın ve yeniden hesaplanmasın.
        if (dusunme && rol[secilen[k]] == "assistant" && !belirtecle(vocab, DUSUNME_YOK, false, true, cikis)) {
            return MOTOR;
        }
        if (!belirtecle(vocab, icerik[secilen[k]], false, false, cikis)) return MOTOR;
        konum = p + isaret[k].size();
    }
    if (!belirtecle(vocab, sablon.substr(konum), false, true, cikis)) return MOTOR;
    if (dusunme && !belirtecle(vocab, DUSUNME_YOK, false, true, cikis)) return MOTOR;
    return TAMAM;
}

void bellegiTemizle(Motor * m) {
    llama_memory_clear(llama_get_memory(m->ctx), true);
    m->onbellek.clear();
}

// t[bas, son) aralığını çözer ve belleğe ekler. false: hata ya da (iptal = true) iptal.
bool coz(JNIEnv * env, jobject akis, jmethodID bayt, Motor * m, std::vector<llama_token> & t, size_t bas,
         size_t son, bool & iptal) {
    for (size_t i = bas; i < son; i += OBEK) {
        if (!yolla(env, akis, bayt, nullptr, 0)) {
            iptal = true;
            return false;
        }
        const int boy = static_cast<int>(std::min<size_t>(OBEK, son - i));
        if (llama_decode(m->ctx, llama_batch_get_one(t.data() + i, boy)) != 0) return false;
        m->onbellek.insert(m->onbellek.end(), t.begin() + i, t.begin() + i + boy);
    }
    return true;
}

}  // namespace

// roller/icerikler: UTF-8 bayt dizileri. Dönüş: TAMAM, UZUN, SABLON, MOTOR ya da KESIK.
extern "C" JNIEXPORT jint JNICALL
Java_core_goze_LlamaMotor_sohbetUret(JNIEnv * env, jclass, jlong tutamac, jobjectArray roller,
                                        jobjectArray icerikler, jint azami_cevap, jobject akis) {
    Motor * m = reinterpret_cast<Motor *>(tutamac);
    const llama_vocab * vocab = llama_model_get_vocab(m->model);
    const jmethodID bayt = env->GetMethodID(env->GetObjectClass(akis), "bayt", "([B)Z");
    if (bayt == nullptr) return MOTOR;
    const char * sablon_adi = llama_model_chat_template(m->model, nullptr);
    if (sablon_adi == nullptr) return SABLON;
    const bool dusunme = std::strstr(sablon_adi, "<think>") != nullptr;

    const int n = env->GetArrayLength(roller);
    if (n == 0 || env->GetArrayLength(icerikler) != n) return MOTOR;
    std::vector<std::string> rol(n), icerik(n);
    for (int i = 0; i < n; ++i) {
        auto r = static_cast<jbyteArray>(env->GetObjectArrayElement(roller, i));
        auto c = static_cast<jbyteArray>(env->GetObjectArrayElement(icerikler, i));
        rol[i] = metne(env, r);
        icerik[i] = metne(env, c);
        env->DeleteLocalRef(r);
        env->DeleteLocalRef(c);
    }

    // Bağlama sığdırma: sistem mesajı kalır, en eski mesajlar düşer. Kırpma noktası her turda kaymasın
    // (yoksa her soruda tüm geçmiş yeniden hesaplanır): önceki ilk mesajdan başla, sığmazsa bütçenin
    // %60'ına kadar kırp.
    const int sabit = rol[0] == "system" ? 1 : 0;
    const int butce = m->baglam - azami_cevap;
    int bas = sabit;
    for (int i = sabit; i < n; ++i) {
        if (rol[i] + '\n' + icerik[i] == m->ilk_mesaj) {
            bas = i;
            break;
        }
    }
    std::vector<llama_token> belirtecler;
    int kod = sohbetBelirtecle(m, sablon_adi, dusunme, rol, icerik, sabit, bas, belirtecler);
    if (kod != TAMAM) return kod;
    if (static_cast<int>(belirtecler.size()) > butce) {
        const int hedef = butce * 6 / 10;
        bool sigdi = false;
        while (++bas < n) {
            if (rol[bas] != "user") continue;
            belirtecler.clear();
            kod = sohbetBelirtecle(m, sablon_adi, dusunme, rol, icerik, sabit, bas, belirtecler);
            if (kod != TAMAM) return kod;
            const int boy = static_cast<int>(belirtecler.size());
            if (boy <= hedef || (boy <= butce && bas == n - 1)) {
                sigdi = true;
                break;
            }
        }
        if (!sigdi) return UZUN;
    }
    if (belirtecler.empty()) return SABLON;
    m->ilk_mesaj = bas < n ? rol[bas] + '\n' + icerik[bas] : "";

    // Bellekte zaten olan ortak öneki yeniden hesaplama. Son belirteç ayrı çözülür: ondan önce durum
    // görüntüsü alınır (aynı soruyu yeniden üretmek ve sondan silinemeyen hibrit modeller için).
    llama_memory_t bellek = llama_get_memory(m->ctx);
    const size_t son = belirtecler.size() - 1;
    size_t ortak = 0;
    while (ortak < m->onbellek.size() && ortak < son && m->onbellek[ortak] == belirtecler[ortak]) ++ortak;
    if (ortak < m->onbellek.size()) {
        if (ortak > 0 && llama_memory_seq_rm(bellek, 0, static_cast<llama_pos>(ortak), -1)) {
            m->onbellek.resize(ortak);
        } else {
            bellegiTemizle(m);
            ortak = 0;
            const std::vector<llama_token> & g = m->goruntu_belirtec;
            if (!m->goruntu.empty() && g.size() <= son && std::equal(g.begin(), g.end(), belirtecler.begin())) {
                if (llama_state_seq_set_data(m->ctx, m->goruntu.data(), m->goruntu.size(), 0) > 0) {
                    m->onbellek = g;
                    ortak = g.size();
                } else {
                    bellegiTemizle(m);
                }
            }
        }
    }

    bool iptal = false;
    if (!coz(env, akis, bayt, m, belirtecler, ortak, son, iptal)) {
        if (iptal) return TAMAM;
        bellegiTemizle(m);
        return MOTOR;
    }
    const bool ayni = m->goruntu_belirtec.size() == son &&
                      std::equal(m->goruntu_belirtec.begin(), m->goruntu_belirtec.end(), belirtecler.begin());
    if (!ayni) {
        const size_t boyut = llama_state_seq_get_size(m->ctx, 0);
        m->goruntu.resize(boyut);
        if (boyut > 0 && llama_state_seq_get_data(m->ctx, m->goruntu.data(), boyut, 0) == boyut) {
            m->goruntu_belirtec.assign(belirtecler.begin(), belirtecler.begin() + son);
        } else {
            m->goruntu.clear();
            m->goruntu_belirtec.clear();
        }
    }
    if (!coz(env, akis, bayt, m, belirtecler, son, son + 1, iptal)) {
        if (iptal) return TAMAM;
        bellegiTemizle(m);
        return MOTOR;
    }

    // Qwen3.5 model sayfası (düşünmesiz): temperature 0.7, top_p 0.8, top_k 20. Tekrar cezası çeviriyle aynı.
    llama_sampler * s = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(s, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.05f, 0.0f, 0.0f));
    llama_sampler_chain_add(s, llama_sampler_init_top_k(20));
    llama_sampler_chain_add(s, llama_sampler_init_top_p(0.8f, 1));
    llama_sampler_chain_add(s, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(s, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    kod = TAMAM;
    for (int uretilen = 0;; ++uretilen) {
        if (uretilen >= azami_cevap || static_cast<int>(m->onbellek.size()) >= m->baglam - 1) {
            kod = KESIK;
            break;
        }
        llama_token t = llama_sampler_sample(s, m->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) break;
        char parca[256];
        const int boy = llama_token_to_piece(vocab, t, parca, sizeof(parca), 0, false);
        if (!yolla(env, akis, bayt, parca, std::max(boy, 0))) break;
        if (llama_decode(m->ctx, llama_batch_get_one(&t, 1)) != 0) {
            bellegiTemizle(m);
            kod = MOTOR;
            break;
        }
        m->onbellek.push_back(t);
    }
    llama_sampler_free(s);
    return kod;
}

extern "C" JNIEXPORT void JNICALL
Java_core_goze_LlamaMotor_birak(JNIEnv *, jclass, jlong tutamac) {
    Motor * m = reinterpret_cast<Motor *>(tutamac);
    llama_free(m->ctx);
    llama_model_free(m->model);
    delete m;
}
