package core.goze.ask;

import android.content.Context;
import android.content.SharedPreferences;

/** Ask ayarları (yalnız bu telefonda; yedeğe gitmez). */
final class Ayarlar {
    static final String KISA = "kisa", ORTA = "orta", UZUN = "uzun";

    private Ayarlar() {
    }

    private static SharedPreferences tercih(Context c) {
        return c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE);
    }

    /** Cevap uzunluğu; varsayılan kısa: acil durumda en önemli adımlar en çabuk gelsin. */
    static String uzunluk(Context c) {
        return tercih(c).getString("uzunluk", KISA);
    }

    static void uzunluk(Context c, String deger) {
        tercih(c).edit().putString("uzunluk", deger).apply();
    }

    /**
     * Sistem talimatına eklenen uzunluk cümlesi. Üretim hızı donanımla sınırlı (~6–7 parça/sn); toplam süreyi en çok
     * kısaltan şey daha kısa cevap.
     */
    static String uzunlukTalimati(Context c) {
        switch (uzunluk(c)) {
            case ORTA:
                return " Answer length: medium; be clear and concise, add brief explanations only where they help.";
            case UZUN:
                return " Answer length: detailed; give thorough answers with explanations and examples when helpful.";
            default:
                return " Answer length: short; at most about 5 short sentences or 5 numbered steps, with no"
                        + " introduction or closing summary, unless the user explicitly asks for more detail.";
        }
    }
}
