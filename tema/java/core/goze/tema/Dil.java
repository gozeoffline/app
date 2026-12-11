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

    /** Seçilebilir diller (BCP 47) ve kendi dillerindeki adları. Yeni dil: values-xx + buraya + res/xml/diller.xml. */
    public static final String[] ETIKETLER = {"en", "tr"};
    public static final String[] ADLAR = {"English", "Türkçe"};

    private static final String TERCIH = "dil";
    private static final String ANAHTAR = "dil";

    private static SharedPreferences tercih(Context c) {
        return c.getSharedPreferences(TERCIH, Context.MODE_PRIVATE);
    }

    /** Seçili dil etiketi; "" = sistem dili. */
    public static String secili(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList l = c.getSystemService(LocaleManager.class).getApplicationLocales();
            return l.isEmpty() ? "" : l.get(0).getLanguage();
        }
        return tercih(c).getString(ANAHTAR, "");
    }

    /** Dili değiştirir; açık ekranlar yeni dille yeniden kurulur. */
    public static void sec(Activity a, String etiket) {
        if (Build.VERSION.SDK_INT >= 33) {
            a.getSystemService(LocaleManager.class).setApplicationLocales(
                    etiket.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(etiket));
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
        return e.isEmpty() ? Resources.getSystem().getConfiguration().getLocales().get(0) : Locale.forLanguageTag(e);
    }

    /** Metinlerin gösterildiği dil (ör. "tr"); çeviride ana dil, tarih biçimi için. */
    public static Locale etkin(Context c) {
        return c.getResources().getConfiguration().getLocales().get(0);
    }
}
