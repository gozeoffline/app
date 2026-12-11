package core.goze;

import android.content.Context;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Model dosyasının başlığından okunan bilgiler. Model belleğe yüklenmez. */
final class ModelBilgisi {
    private static final Locale TR = new Locale("tr", "TR");
    // dosya başına önbellek: çeviri ve sohbet modeli sırayla okunuyor
    private static final Map<File, Long> damga = new HashMap<>();
    private static final Map<File, ModelBilgisi> onbellek = new HashMap<>();

    private final Map<String, String> alan = new HashMap<>();
    final long bayt;

    private ModelBilgisi(String ham, long bayt) {
        this.bayt = bayt;
        for (String satir : ham.split("\n")) {
            int e = satir.indexOf('=');
            if (e > 0) alan.put(satir.substring(0, e), satir.substring(e + 1));
        }
    }

    /** Başlık okunamazsa null. Sonuç dosya değişene kadar saklanır. */
    static synchronized ModelBilgisi oku(File dosya) {
        if (!dosya.exists()) return null;
        long d = dosya.lastModified() * 31 + dosya.length();
        Long eski = damga.get(dosya);
        if (eski != null && eski == d) return onbellek.get(dosya);
        String ham = LlamaMotor.baslikOku(dosya);
        ModelBilgisi b = ham.isEmpty() ? null : new ModelBilgisi(ham, dosya.length());
        damga.put(dosya, d);
        onbellek.put(dosya, b);
        return b;
    }

    String al(String anahtar) {
        String v = alan.get(anahtar);
        return v == null ? "" : v;
    }

    long sayi(String anahtar) {
        try {
            return Long.parseLong(al(anahtar));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** llama.cpp dosya türü numarasından nicemleme adı. */
    String nicemleme() {
        switch ((int) sayi("dosya_turu")) {
            case 0: return "F32";
            case 1: return "F16";
            case 2: return "Q4_0";
            case 3: return "Q4_1";
            case 7: return "Q8_0";
            case 8: return "Q5_0";
            case 9: return "Q5_1";
            case 10: return "Q2_K";
            case 11: return "Q3_K_S";
            case 12: return "Q3_K_M";
            case 13: return "Q3_K_L";
            case 14: return "Q4_K_S";
            case 15: return "Q4_K_M";
            case 16: return "Q5_K_S";
            case 17: return "Q5_K_M";
            case 18: return "Q6_K";
            case 30: return "IQ4_XS";
            case 32: return "BF16";
            default: return al("dosya_turu").isEmpty() ? "" : "type " + al("dosya_turu");
        }
    }

    /** Yayımlandığı adla dosya adı, ör. "Hy-MT3-1.8B-Q4_K_M.gguf". */
    String ozgunAd() {
        StringBuilder s;
        if (al("temel").isEmpty() && !al("ad").isEmpty()) {
            // ör. Gemma: temel ad yok, ad "gemma-4-E2B-it"; boyut etiketi (4.6B) yanıltıcı, eklenmez
            s = new StringBuilder(al("ad"));
        } else {
            s = new StringBuilder(al("temel").isEmpty() ? "model" : al("temel"));
            if (!al("boyut").isEmpty()) s.append('-').append(al("boyut"));
        }
        if (!nicemleme().isEmpty() && !nicemleme().startsWith("type ")) s.append('-').append(nicemleme());
        return s.append(".gguf").toString().replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /** Ekrandaki teknik bölüm. */
    String teknik(Context c, int baglam, int isParcacigi) {
        Locale l = Locale.getDefault();
        long parametre = sayi("parametre");
        StringBuilder s = new StringBuilder();
        s.append(c.getString(R.string.tk_dosya, ozgunAd(), String.format(l, "%,d", bayt / 1000000))).append('\n');
        s.append(c.getString(R.string.tk_model, al("ad")));
        if (!al("mimari").isEmpty()) s.append(" · ").append(c.getString(R.string.tk_mimari, al("mimari")));
        s.append('\n');
        if (parametre > 0) {
            s.append(c.getString(R.string.tk_parametre, String.format(l, "%.2f", parametre / 1e9), nicemleme(),
                    String.format(l, "%.1f", bayt * 8.0 / parametre))).append('\n');
        }
        s.append(c.getString(R.string.tk_katman, al("katman"), al("gomme"), al("baslik"), al("baslik_kv")))
                .append('\n');
        s.append(c.getString(R.string.tk_sozluk, String.format(l, "%,d", sayi("sozluk")))).append('\n');
        s.append(c.getString(R.string.tk_baglam, String.format(l, "%,d", baglam), String.format(l, "%,d",
                sayi("baglam")))).append('\n');
        s.append(c.getString(R.string.tk_motor, isParcacigi));
        return s.toString();
    }
}
