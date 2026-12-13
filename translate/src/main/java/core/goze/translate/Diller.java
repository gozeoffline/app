package core.goze.translate;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.LocaleList;

import java.util.Locale;

import core.goze.tema.Dil;

/**
 * Çeviri dilleri ve yön. Diller ortak listeden (Dil.KODLAR): her işlev aynı dilleri hedefler. Ana dil = uygulamanın
 * dili (listede yoksa İngilizce); öteki dil = son seçilen, ana dilden farklı hedef. Paylaşılan ya da seçilen metin
 * ana dildeyse öteki dile, değilse ana dile çevrilir.
 */
public final class Diller {
    private Diller() {
    }

    /** ISO 639-1 kodu (ekrandaki ad, sesli okuma) ve model istemindeki İngilizce ad; aynı sırada. */
    public static final String[] YEREL = Dil.KODLAR;
    public static final String[] KODLAR = Dil.INGILIZCE;

    private static final String TERCIH = "ceviri";
    private static final String OTEKI = "oteki";

    /** Dilin adı, uygulamanın dilinde ("İngilizce" / "English"); sistem bilmiyorsa İngilizce ad. */
    public static String ad(int i) {
        Locale l = Locale.getDefault();
        String a = Locale.forLanguageTag(Dil.etiket(YEREL[i])).getDisplayLanguage(l);
        if (a.isEmpty() || a.equalsIgnoreCase(YEREL[i])) return KODLAR[i];
        return a.substring(0, 1).toUpperCase(l) + a.substring(1);
    }

    public static String[] adlar() {
        String[] a = new String[YEREL.length];
        for (int i = 0; i < a.length; i++) a[i] = ad(i);
        return a;
    }

    /** Uygulamanın dili (listede yoksa İngilizce). */
    public static int ana(Context c) {
        int i = Dil.sira(Dil.kod(c.getResources().getConfiguration().getLocales().get(0)));
        return i < 0 ? 0 : i;
    }

    /** Öteki dil: son seçilen; yoksa telefonun dil listesinde ana dilden sonraki, o da yoksa en/tr. */
    public static int oteki(Context c) {
        int ana = ana(c);
        int i = Dil.sira(tercih(c).getString(OTEKI, ""));
        if (i >= 0 && i != ana) return i;
        LocaleList sistem = LocaleList.getDefault();
        for (int k = 0; k < sistem.size(); k++) {
            int s = Dil.sira(Dil.kod(sistem.get(k)));
            if (s >= 0 && s != ana) return s;
        }
        return ana == 0 ? Dil.sira("tr") : 0;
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
     * Kaba tahmin (dil tanıma modeli yok). Kendi yazısı olan dillerde harflerin yarısı o yazıdaysa ana dil sayılır
     * (aynı yazıyı paylaşanlar ayrılmaz: ar/fa/ur/ps, hi/mr/ne). Latin yazılılarda o dile özgü harfler, onlar da
     * yoksa sık sözcükler İngilizceninkilerle karşılaştırılır. Yanlışsa kullanıcı hedefi değiştirir.
     */
    static boolean anaDilde(String metin, String ana) {
        switch (ana) {
            case "zh": return oran(metin, Character.UnicodeScript.HAN) >= 0.5;
            case "ja": return oran(metin, Character.UnicodeScript.HIRAGANA)
                    + oran(metin, Character.UnicodeScript.KATAKANA) > 0.1;
            case "ko": return oran(metin, Character.UnicodeScript.HANGUL) >= 0.5;
            case "hi": case "mr": case "ne": return oran(metin, Character.UnicodeScript.DEVANAGARI) >= 0.5;
            case "bn": return oran(metin, Character.UnicodeScript.BENGALI) >= 0.5;
            case "ta": return oran(metin, Character.UnicodeScript.TAMIL) >= 0.5;
            case "te": return oran(metin, Character.UnicodeScript.TELUGU) >= 0.5;
            case "th": return oran(metin, Character.UnicodeScript.THAI) >= 0.5;
            case "am": return oran(metin, Character.UnicodeScript.ETHIOPIC) >= 0.5;
            case "ar": case "fa": case "ur": case "ps": return oran(metin, Character.UnicodeScript.ARABIC) >= 0.5;
            case "uk": return oran(metin, Character.UnicodeScript.CYRILLIC) >= 0.5 && icerir(metin, "іїєґІЇЄҐ");
            case "ru": return oran(metin, Character.UnicodeScript.CYRILLIC) >= 0.5 && !icerir(metin, "іїєґІЇЄҐ");
            case "tr": return icerir(metin, "ğĞıİşŞ");
            case "de": return icerir(metin, "äöüßÄÖÜ");
            case "es": return icerir(metin, "ñÑ¿¡");
            case "pt": return icerir(metin, "ãõÃÕ");
            case "fr": return icerir(metin, "àâçèêëîïôùûœÀÂÇÈÊËÎÏÔÙÛŒ");
            case "it": return icerir(metin, "àèìòùÀÈÌÒÙ");
            case "pl": return icerir(metin, "ąćęłńśźżĄĆĘŁŃŚŹŻ");
            case "vi": return icerir(metin, "ăđơưĂĐƠƯ") || oranAralik(metin, 0x1E00, 0x1EFF) > 0;
            case "ku": return icerir(metin, "êîûÊÎÛ");
            case "id": return sozcuk(metin, "yang dan di ini itu tidak saya untuk dengan ada") > sozcuk(metin, INGILIZCE_SIK);
            case "sw": return sozcuk(metin, "na ya wa kwa ni katika la za hii sana") > sozcuk(metin, INGILIZCE_SIK);
            case "tl": return sozcuk(metin, "ang ng sa mga ay hindi ako ito na po") > sozcuk(metin, INGILIZCE_SIK);
            case "en": return asciiLatin(metin);
            default: return false;
        }
    }

    private static final String INGILIZCE_SIK = "the and is of to in you it that for are with this not";

    /** Harflerin ne kadarı bu yazıda (0–1). */
    private static double oran(String metin, Character.UnicodeScript yazi) {
        int harf = 0;
        int uyan = 0;
        for (int i = 0; i < metin.length(); ) {
            int k = metin.codePointAt(i);
            i += Character.charCount(k);
            if (!Character.isLetter(k)) continue;
            harf++;
            if (Character.UnicodeScript.of(k) == yazi) uyan++;
        }
        return harf == 0 ? 0 : (double) uyan / harf;
    }

    private static int oranAralik(String metin, int bas, int son) {
        int n = 0;
        for (int i = 0; i < metin.length(); i++) if (metin.charAt(i) >= bas && metin.charAt(i) <= son) n++;
        return n;
    }

    private static boolean icerir(String metin, String harfler) {
        for (int i = 0; i < metin.length(); i++) if (harfler.indexOf(metin.charAt(i)) >= 0) return true;
        return false;
    }

    private static boolean asciiLatin(String metin) {
        boolean harf = false;
        for (int i = 0; i < metin.length(); i++) {
            char ch = metin.charAt(i);
            if (!Character.isLetter(ch)) continue;
            if (ch > 0x7F) return false;
            harf = true;
        }
        return harf;
    }

    /** Metinde bu sık sözcüklerden kaç tane geçiyor (küçük harf, sözcük sınırıyla). */
    private static int sozcuk(String metin, String liste) {
        String[] parcalar = metin.toLowerCase(Locale.ROOT).split("[^\\p{L}]+");
        String aranan = " " + liste + " ";
        int n = 0;
        for (String p : parcalar) if (!p.isEmpty() && aranan.contains(" " + p + " ")) n++;
        return n;
    }

    private static SharedPreferences tercih(Context c) {
        return c.getSharedPreferences(TERCIH, Context.MODE_PRIVATE);
    }
}
