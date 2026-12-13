package core.goze.theme;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import core.goze.StoredNames;

import java.util.Locale;

/**
 * The language of the app. The default texts are English (values), translations are in values-xx. Without a choice the
 * system language applies. Android 13+: the system's per-app language setting (LocaleManager; the same as Settings →
 * Apps → Goze → Language, res/xml/locales_config.xml). Android 7–12: the choice is kept in a preference and applied to
 * the resources when a screen is opened ({@link Ui#activity}); services in separate processes call {@link #apply} when
 * they build a notification.
 */
public final class AppLanguage {
    private AppLanguage() {
    }

    /**
     * The languages of Goze: every function (interface, translation, Emergency talk phrases, Ask package, store text)
     * aims at these. Widely spoken languages + languages of regions with disasters or migration; Hy-MT3 (102 languages)
     * and Gemma 4 know all of them. The code and the English name used in the translation prompt (the model page asks
     * for the full English name). Coverage: scripts/verify-i18n.py.
     */
    public static final String[] CODES = {"en", "zh", "hi", "es", "ar", "fr", "bn", "pt", "ru", "id", "ur", "de", "ja",
            "tr", "vi", "ko", "fa", "it", "th", "tl", "sw", "uk", "pl", "mr", "te", "ta", "ku", "ps", "ne", "am"};
    public static final String[] ENGLISH = {"English", "Chinese", "Hindi", "Spanish", "Arabic", "French", "Bengali",
            "Portuguese", "Russian", "Indonesian", "Urdu", "German", "Japanese", "Turkish", "Vietnamese", "Korean",
            "Persian", "Italian", "Thai", "Filipino", "Swahili", "Ukrainian", "Polish", "Marathi", "Telugu", "Tamil",
            "Kurdish", "Pashto", "Nepali", "Amharic"};

    /**
     * Languages with an interface translation (values-xx; Indonesian values-in): a subset of CODES, shown in the
     * picker. A new translation is added here and to res/xml/locales_config.xml (checked by scripts/verify-i18n.py).
     */
    public static final String[] UI = {"en", "zh", "hi", "es", "ar", "fr", "bn", "pt", "ru", "id", "ur", "de", "ja",
            "tr", "vi", "ko", "fa", "it", "th", "tl", "sw", "uk", "pl", "mr", "te", "ta", "ku", "ps", "ne", "am"};

    /** Scripts with joined or combining letters: letter spacing breaks words apart (interface and WebTheme). */
    static final String[] JOINED = {"ar", "fa", "ur", "ps", "hi", "bn", "mr", "ne", "te", "ta", "th"};

    private static final String PREFS = StoredNames.LANGUAGE_PREFS;
    private static final String KEY = StoredNames.LANGUAGE;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The selected language tag; "" = system language. */
    public static String selected(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList l = c.getSystemService(LocaleManager.class).getApplicationLocales();
            return l.isEmpty() ? "" : code(l.get(0));
        }
        return prefs(c).getString(KEY, "");
    }

    /** Changes the language; open screens are rebuilt in the new language. */
    public static void select(Activity a, String label) {
        if (Build.VERSION.SDK_INT >= 33) {
            a.getSystemService(LocaleManager.class).setApplicationLocales(
                    label.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(label(label)));
            return; // the system rebuilds the activities itself
        }
        prefs(a).edit().putString(KEY, label).commit();
        apply(a.getApplicationContext());
        a.recreate();
    }

    /** Android 7–12: applies the selected language to the resources of this context (done by the system on 13+). */
    @SuppressWarnings("deprecation")
    public static void apply(Context c) {
        if (Build.VERSION.SDK_INT >= 33) return;
        Locale l = requested(c);
        Locale.setDefault(l); // number and date formats (set by the system itself on 13+)
        Resources r = c.getResources();
        if (l.equals(r.getConfiguration().getLocales().get(0))) return;
        Configuration k = new Configuration(r.getConfiguration());
        k.setLocale(l);
        r.updateConfiguration(k, r.getDisplayMetrics());
    }

    /**
     * Android 7–12: was the screen built in the old language (if it changed while the screen was in the background).
     */
    static boolean isOutdated(Activity a) {
        return Build.VERSION.SDK_INT < 33
                && !requested(a).equals(a.getResources().getConfiguration().getLocales().get(0));
    }

    private static Locale requested(Context c) {
        String e = prefs(c).getString(KEY, "");
        return e.isEmpty() ? Resources.getSystem().getConfiguration().getLocales().get(0)
                : Locale.forLanguageTag(label(e));
    }

    /**
     * The ISO 639-1 code of a language, in the form used in CODES. Android returns old codes (Indonesian "in", Hebrew
     * "iw"), and Filipino may be "fil"; comparisons must always go through this.
     */
    public static String code(Locale l) {
        String k = l.toLanguageTag();
        int dash = k.indexOf('-');
        if (dash > 0) k = k.substring(0, dash);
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
     * The language tag to give to Android. Filipino is "fil" on Android: with "tl" the system does not match values-tl
     * and falls back to the phone's language (seen on Android 16). res/xml/locales_config.xml uses this tag too.
     */
    public static String label(String code) {
        return code.equals("tl") ? "fil" : code;
    }

    /** Its position in CODES; -1 if missing. */
    public static int indexOf(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return i;
        return -1;
    }

    /** Name of the language in that language (for the picker: "Türkçe", "العربية"); its English name if unknown. */
    public static String name(String code) {
        Locale l = Locale.forLanguageTag(label(code));
        String a = l.getDisplayLanguage(l);
        if (a.isEmpty() || a.equalsIgnoreCase(code)) {
            int i = indexOf(code);
            return i >= 0 ? ENGLISH[i] : code;
        }
        return a.substring(0, 1).toUpperCase(l) + a.substring(1);
    }

    /** The language in which texts are shown (for example "tr"); the home language for translation and date formats. */
    public static Locale active(Context c) {
        return c.getResources().getConfiguration().getLocales().get(0);
    }

    /** Percentage as written in the language: "%42" (tr), "42%" (en), "42 %" (de, fr). */
    public static String percent(long received, long total) {
        return java.text.NumberFormat.getPercentInstance(Locale.getDefault())
                .format(received * 100 / Math.max(1, total) / 100.0);
    }
}
