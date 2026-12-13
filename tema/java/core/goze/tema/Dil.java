package core.goze.tema;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import java.util.Locale;

/**
 * Uygulama dili. Varsayılan metinler İngilizce (values), çeviriler values-xx. Seçim yoksa sistem dili geçerli.
 * Android 13+: sistemin uygulama başına dil ayarı (LocaleManager; Ayarlar → Uygulamalar → Goze → Dil ile aynı,
 * res/xml/diller.xml). Android 7–12: seçim tercihte durur, her ekran açılırken kaynaklara uygulanır
 * ({@link Gorunum#etkinlik}); ayrı süreçteki servisler bildirim kurarken {@link #uygula} çağırır.
 */
public final class Dil {
    private Dil() {
    }

    /**
     * Goze'nin dilleri: her işlev (arayüz, çeviri, Köprü ifadeleri, Sor paketi, mağaza metni) bunları hedefler.
     * Çok konuşulanlar + afet/göç bölgelerinin dilleri; hepsi Hy-MT3 (102 dil) ve Gemma 4'te var. ISO 639-1 kodu ve
     * çeviri isteminde geçen İngilizce adı (model sayfası tam İngilizce ad istiyor). Kapsam: araclar/dil_kapsami.py.
     */
    public static final String[] KODLAR = {"en", "zh", "hi", "es", "ar", "fr", "bn", "pt", "ru", "id", "ur", "de", "ja",
            "tr", "vi", "ko", "fa", "it", "th", "tl", "sw", "uk", "pl", "mr", "te", "ta", "ku", "ps", "ne", "am"};
    public static final String[] INGILIZCE = {"English", "Chinese", "Hindi", "Spanish", "Arabic", "French", "Bengali",
            "Portuguese", "Russian", "Indonesian", "Urdu", "German", "Japanese", "Turkish", "Vietnamese", "Korean",
            "Persian", "Italian", "Thai", "Filipino", "Swahili", "Ukrainian", "Polish", "Marathi", "Telugu", "Tamil",
            "Kurdish", "Pashto", "Nepali", "Amharic"};

    /**
     * Arayüz çevirisi olan diller (values-xx; Endonezce values-in): KODLAR'ın alt kümesi, seçicide bunlar görünür.
     * Yeni çeviri gelince buraya ve res/xml/diller.xml'e eklenir (araclar/dil_kapsami.py denetler).
     */
    public static final String[] ARAYUZ = {"en", "zh", "hi", "es", "ar", "fr", "bn", "pt", "ru", "id", "ur", "de", "ja", "tr", "vi", "ko", "fa", "it", "th", "tl", "sw", "uk", "pl", "mr", "te", "ta", "ku", "ps", "ne", "am"};

    /** Harfleri bitişen ya da birleşen yazılar: harf aralığı sözcüğü dağıtır (arayüz ve WebTema). */
    static final String[] BITISIK = {"ar", "fa", "ur", "ps", "hi", "bn", "mr", "ne", "te", "ta", "th"};

    private static final String TERCIH = "dil";
    private static final String ANAHTAR = "dil";

    private static SharedPreferences tercih(Context c) {
        return c.getSharedPreferences(TERCIH, Context.MODE_PRIVATE);
    }

    /** Seçili dil etiketi; "" = sistem dili. */
    public static String secili(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList l = c.getSystemService(LocaleManager.class).getApplicationLocales();
            return l.isEmpty() ? "" : kod(l.get(0));
        }
        return tercih(c).getString(ANAHTAR, "");
    }

    /** Dili değiştirir; açık ekranlar yeni dille yeniden kurulur. */
    public static void sec(Activity a, String etiket) {
        if (Build.VERSION.SDK_INT >= 33) {
            a.getSystemService(LocaleManager.class).setApplicationLocales(
                    etiket.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(etiket(etiket)));
            return; // sistem etkinlikleri kendisi yeniden kurar
        }
        tercih(a).edit().putString(ANAHTAR, etiket).commit();
        uygula(a.getApplicationContext());
        a.recreate();
    }

    /** Android 7–12: seçili dili bu bağlamın kaynaklarına uygular (13+'ta sistem yapar). */
    @SuppressWarnings("deprecation")
    public static void uygula(Context c) {
        if (Build.VERSION.SDK_INT >= 33) return;
        Locale l = istenen(c);
        Locale.setDefault(l); // sayı ve tarih biçimi (13+'ta sistem kendisi ayarlar)
        Resources r = c.getResources();
        if (l.equals(r.getConfiguration().getLocales().get(0))) return;
        Configuration k = new Configuration(r.getConfiguration());
        k.setLocale(l);
        r.updateConfiguration(k, r.getDisplayMetrics());
    }

    /** Android 7–12: ekran eski dille mi kurulmuş (dil, ekran arka plandayken değiştiyse). */
    static boolean eskiMi(Activity a) {
        return Build.VERSION.SDK_INT < 33 && !istenen(a).equals(a.getResources().getConfiguration().getLocales().get(0));
    }

    private static Locale istenen(Context c) {
        String e = tercih(c).getString(ANAHTAR, "");
        return e.isEmpty() ? Resources.getSystem().getConfiguration().getLocales().get(0) : Locale.forLanguageTag(etiket(e));
    }

    /**
     * Dilin ISO 639-1 kodu, KODLAR'daki biçimde. Android eski kodları verir (Endonezce "in", İbranice "iw"),
     * Filipince "fil" olabilir; karşılaştırmalar hep bundan geçmeli.
     */
    public static String kod(Locale l) {
        String k = l.toLanguageTag();
        int tire = k.indexOf('-');
        if (tire > 0) k = k.substring(0, tire);
        switch (k) {
            case "in": return "id";
            case "iw": return "he";
            case "ji": return "yi";
            case "fil": return "tl";
            case "kmr": return "ku";
            default: return k;
        }
    }

    /**
     * Android'e verilecek dil etiketi. Filipince Android'de "fil": "tl" verilirse sistem values-tl'yi eşleştirmez,
     * telefonun diline düşer (13 Aralık, Android 16'da görüldü). res/xml/diller.xml de bu etiketi kullanır.
     */
    public static String etiket(String kod) {
        return kod.equals("tl") ? "fil" : kod;
    }

    /** KODLAR'daki yeri; yoksa -1. */
    public static int sira(String kod) {
        for (int i = 0; i < KODLAR.length; i++) if (KODLAR[i].equals(kod)) return i;
        return -1;
    }

    /** Dilin kendi dilindeki adı (seçici için: "Türkçe", "العربية"); bilinmiyorsa İngilizce adı. */
    public static String ad(String kod) {
        Locale l = Locale.forLanguageTag(etiket(kod));
        String a = l.getDisplayLanguage(l);
        if (a.isEmpty() || a.equalsIgnoreCase(kod)) {
            int i = sira(kod);
            return i >= 0 ? INGILIZCE[i] : kod;
        }
        return a.substring(0, 1).toUpperCase(l) + a.substring(1);
    }

    /** Metinlerin gösterildiği dil (ör. "tr"); çeviride ana dil, tarih biçimi için. */
    public static Locale etkin(Context c) {
        return c.getResources().getConfiguration().getLocales().get(0);
    }

    /** Yüzde, dilin yazımıyla: "%42" (tr), "42%" (en), "42 %" (de, fr). */
    public static String yuzde(long alinan, long toplam) {
        return java.text.NumberFormat.getPercentInstance(Locale.getDefault())
                .format(alinan * 100 / Math.max(1, toplam) / 100.0);
    }
}
