package core.goze.translate;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.LocaleList;

import java.util.Locale;

/**
 * Çeviri dilleri ve yön. Ana dil = uygulamanın dili (listede yoksa İngilizce); öteki dil = son seçilen, ana dilden
 * farklı hedef. Paylaşılan ya da seçilen metin ana dildeyse öteki dile, değilse ana dile çevrilir.
 */
public final class Diller {
    private Diller() {
    }

    /** BCP 47 (ekrandaki ad, sesli okuma) ve model istemindeki İngilizce ad; aynı sırada. */
    public static final String[] YEREL = {"en", "tr", "ar", "de", "fr", "es", "ru", "uk", "fa", "ku", "ja", "ko",
            "zh"};
    public static final String[] KODLAR = {"English", "Turkish", "Arabic", "German", "French", "Spanish", "Russian",
            "Ukrainian", "Persian", "Kurdish", "Japanese", "Korean", "Chinese"};

    private static final String TERCIH = "ceviri";
    private static final String OTEKI = "oteki";

    /** Dilin adı, uygulamanın dilinde ("İngilizce" / "English"); sistem bilmiyorsa İngilizce ad. */
    public static String ad(int i) {
        Locale l = Locale.getDefault();
        String a = Locale.forLanguageTag(YEREL[i]).getDisplayLanguage(l);
        if (a.isEmpty() || a.equals(YEREL[i])) return KODLAR[i];
        return a.substring(0, 1).toUpperCase(l) + a.substring(1);
    }

    public static String[] adlar() {
        String[] a = new String[YEREL.length];
        for (int i = 0; i < a.length; i++) a[i] = ad(i);
        return a;
    }

    private static int sira(String dil) {
        for (int i = 0; i < YEREL.length; i++) if (YEREL[i].equals(dil)) return i;
        return -1;
    }

    /** Uygulamanın dili (listede yoksa İngilizce). */
    public static int ana(Context c) {
        int i = sira(c.getResources().getConfiguration().getLocales().get(0).getLanguage());
        return i < 0 ? 0 : i;
    }

    /** Öteki dil: son seçilen; yoksa telefonun dil listesinde ana dilden sonraki, o da yoksa en/tr. */
    public static int oteki(Context c) {
        int ana = ana(c);
        int i = sira(tercih(c).getString(OTEKI, ""));
        if (i >= 0 && i != ana) return i;
        LocaleList sistem = LocaleList.getDefault();
        for (int k = 0; k < sistem.size(); k++) {
            int s = sira(sistem.get(k).getLanguage());
            if (s >= 0 && s != ana) return s;
        }
        return ana == 0 ? 1 : 0;
    }

    /** Kullanıcı hedef seçince: ana dilden farklıysa öteki dil olur. */
    public static void secildi(Context c, int i) {
        if (i >= 0 && i != ana(c)) tercih(c).edit().putString(OTEKI, YEREL[i]).apply();
    }

    /** Dışarıdan gelen metnin hedefi: ana dildeyse öteki, değilse ana dil. */
    public static int hedef(Context c, String metin) {
        int ana = ana(c);
        return anaDilde(metin, YEREL[ana]) ? oteki(c) : ana;
    }

    /**
     * Kaba tahmin (dil modeli yok): Türkçe için yalnız Türkçede olan harfler (ğ, ı, İ, ş); İngilizce için bütün
     * harflerin Latin ASCII olması. Başka arayüz dili eklenince buraya kuralı eklenmeli; kuralı olmayan dilde
     * metin hep ana dile çevrilir.
     */
    static boolean anaDilde(String metin, String ana) {
        switch (ana) {
            case "tr":
                for (char ch : metin.toCharArray()) if ("ğĞıİşŞ".indexOf(ch) >= 0) return true;
                return false;
            case "en":
                boolean harf = false;
                for (char ch : metin.toCharArray()) {
                    if (!Character.isLetter(ch)) continue;
                    if (ch > 0x7F) return false;
                    harf = true;
                }
                return harf;
            default:
                return false;
        }
    }

    private static SharedPreferences tercih(Context c) {
        return c.getSharedPreferences(TERCIH, Context.MODE_PRIVATE);
    }
}
