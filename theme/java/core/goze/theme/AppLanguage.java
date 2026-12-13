package core.goze.theme;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.icu.util.ULocale;
import android.os.Build;
import android.os.LocaleList;

import core.goze.StoredNames;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The language of the interface. In this order: the language the user chose for Goze, the first language of the phone's
 * list that Goze has ({@link AppLocale}), English.
 *
 * The choice is kept in one place. Android 13+: the per-app language of the system (LocaleManager; the same as Settings
 * → Apps → Goze → Language). Android 7–12: a preference that is applied to the resources when a screen is opened
 * ({@link Ui#activity}); services in separate processes call {@link #apply} when they build a notification. A choice
 * made before an update to Android 13 is moved to the system.
 */
public final class AppLanguage {
    private static final boolean SYSTEM_KEEPS_CHOICE = Build.VERSION.SDK_INT >= 33;

    /** CLDR data of the phone: the script of a locale that does not name one ("zh-TW" → "Hant"). */
    private static final AppLocale.Scripts SCRIPTS = l -> ULocale.addLikelySubtags(ULocale.forLocale(l)).getScript();

    private AppLanguage() {
    }

    // another process may have changed it; the flag is deprecated but makes Android read the file again
    @SuppressWarnings("deprecation")
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(StoredNames.LANGUAGE_PREFS, Context.MODE_MULTI_PROCESS);
    }

    private static List<Locale> list(LocaleList l) {
        List<Locale> locales = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) locales.add(l.get(i));
        return locales;
    }

    /** The languages of the phone in the user's order, without the choice made for Goze. */
    public static List<Locale> systemLocales(Context c) {
        return list(SYSTEM_KEEPS_CHOICE ? c.getSystemService(LocaleManager.class).getSystemLocales()
                : Resources.getSystem().getConfiguration().getLocales());
    }

    /** The last answer of {@link #match}: every label asks for the same locale. */
    private static volatile Object[] lastMatch = {null, null};

    /** The language of Goze for this locale; null if Goze does not have it. */
    public static AppLocale match(Locale l) {
        Object[] last = lastMatch;
        if (l.equals(last[0])) return (AppLocale) last[1];
        AppLocale found = AppLocale.match(l, SCRIPTS);
        lastMatch = new Object[]{l, found};
        return found;
    }

    private static Locale firstKnown(List<Locale> locales) {
        for (Locale l : locales) if (match(l) != null) return l;
        return null;
    }

    /** The language the user chose for Goze; null = follow the phone. */
    public static AppLocale chosen(Context c) {
        if (!SYSTEM_KEEPS_CHOICE) return AppLocale.byTag(prefs(c).getString(StoredNames.LANGUAGE, ""));
        Locale l = firstKnown(list(c.getSystemService(LocaleManager.class).getApplicationLocales()));
        return l == null ? null : match(l);
    }

    /** What following the phone gives; null if Goze has none of the phone's languages (texts are English then). */
    public static AppLocale systemMatch(Context c) {
        Locale l = firstKnown(systemLocales(c));
        return l == null ? null : match(l);
    }

    /** The language of the texts on the screen. */
    public static AppLocale active(Context c) {
        AppLocale l = match(c.getResources().getConfiguration().getLocales().get(0));
        return l == null ? AppLocale.ENGLISH : l;
    }

    /**
     * Changes the language (null = follow the phone). Open screens are rebuilt in the new language: by the system on
     * Android 13+, otherwise when they come to the front ({@link #isOutdated}). The languages for translation that the
     * user picked elsewhere stay.
     */
    public static void choose(Context a, AppLocale l) {
        prefs(a).edit().putBoolean(StoredNames.LANGUAGE_ASKED, true)
                .putString(StoredNames.LANGUAGE, SYSTEM_KEEPS_CHOICE || l == null ? "" : l.tag).commit();
        if (SYSTEM_KEEPS_CHOICE) {
            a.getSystemService(LocaleManager.class).setApplicationLocales(
                    l == null ? LocaleList.getEmptyLocaleList() : new LocaleList(l.locale()));
        } else {
            apply(a.getApplicationContext());
        }
    }

    /**
     * Should the language screen be shown by itself: once, if Goze has none of the phone's languages (or the phone
     * names none) and the user has not chosen one.
     */
    public static boolean mustAsk(Context c) {
        return !prefs(c).getBoolean(StoredNames.LANGUAGE_ASKED, false) && chosen(c) == null && systemMatch(c) == null;
    }

    /** A choice saved on Android 7–12 moves to the system after the phone was updated to Android 13 or later. */
    static void moveOldChoice(Context c) {
        if (!SYSTEM_KEEPS_CHOICE) return;
        AppLocale old = AppLocale.byTag(prefs(c).getString(StoredNames.LANGUAGE, ""));
        if (old == null) return;
        prefs(c).edit().putString(StoredNames.LANGUAGE, "").commit();
        LocaleManager m = c.getSystemService(LocaleManager.class);
        if (m.getApplicationLocales().isEmpty()) m.setApplicationLocales(new LocaleList(old.locale()));
    }

    /** Applies the language to the resources of this context, where the system does not do it by itself. */
    @SuppressWarnings("deprecation")
    public static void apply(Context c) {
        Resources r = c.getResources();
        Locale l = needed(c);
        if (l == null) { // the system does it, but after a change sometimes later than the first screen
            Locale now = r.getConfiguration().getLocales().get(0);
            if (!now.equals(Locale.getDefault())) Locale.setDefault(now);
            return;
        }
        if (c instanceof Activity) BUILT_IN.put((Activity) c, l);
        Locale.setDefault(l); // number and date formats
        if (l.equals(r.getConfiguration().getLocales().get(0))) return;
        Configuration k = new Configuration(r.getConfiguration());
        k.setLocale(l);
        r.updateConfiguration(k, r.getDisplayMetrics());
    }

    /**
     * Android 7–12: the locale every open screen was built in. Its resources do not tell: they are shared with the
     * rest of the app and already have the new language.
     */
    private static final Map<Activity, Locale> BUILT_IN = new WeakHashMap<>();

    /** Android 7–12: was the screen built in another language (if it changed while the screen was not in front). */
    static boolean isOutdated(Activity a) {
        return !SYSTEM_KEEPS_CHOICE && BUILT_IN.containsKey(a) && !needed(a).equals(BUILT_IN.get(a));
    }

    /** The locale the app has to set itself; null if the system already does it. */
    private static Locale needed(Context c) {
        List<Locale> system = systemLocales(c);
        AppLocale chosen = chosen(c);
        if (SYSTEM_KEEPS_CHOICE) {
            if (chosen != null || firstKnown(system) != null) return null;
        } else if (chosen != null) {
            // with the region of the phone if it has the same language ("de-AT"): number and date formats
            for (Locale l : system) if (match(l) == chosen) return l;
            return chosen.locale();
        } else if (firstKnown(system) != null) {
            return firstKnown(system);
        }
        // English texts need English direction and plurals too; the formats are still those of the user's region
        for (Locale l : system) {
            if (!l.getCountry().isEmpty()) return new Locale("en", l.getCountry());
        }
        return Locale.ENGLISH;
    }

    /** Name of an interface language in another language: "Portuguese (Brazil)", "Çince (Basitleştirilmiş)". */
    public static String name(AppLocale l, Locale in) {
        return capitalized(l.locale().getDisplayName(in), l, l.english, in);
    }

    /** Name of a language as content (translation, voices), without region or script: "Portuguese". */
    public static String contentName(AppLocale l, Locale in) {
        return capitalized(l.locale().getDisplayLanguage(in), l, l.prompt, in);
    }

    /** The same inside a sentence, where many languages write it in lower case: "em alemão", "en allemand". */
    public static String nameInSentence(AppLocale l, Locale in) {
        String a = l.locale().getDisplayLanguage(in);
        return isOnlyTheCode(a, l) ? l.prompt : a;
    }

    /** A phone that has no name for the language returns its code. */
    private static boolean isOnlyTheCode(String a, AppLocale l) {
        String k = a.toLowerCase(Locale.ROOT);
        return k.isEmpty() || k.equals(l.language()) || k.startsWith(l.language() + " (");
    }

    private static String capitalized(String a, AppLocale l, String english, Locale in) {
        if (isOnlyTheCode(a, l)) return english;
        int first = a.offsetByCodePoints(0, 1);
        return a.substring(0, first).toUpperCase(in) + a.substring(first);
    }

    /** Percentage as written in the language: "%42" (tr), "42%" (en), "42 %" (de, fr). */
    public static String percent(long received, long total) {
        return java.text.NumberFormat.getPercentInstance(Locale.getDefault())
                .format(received * 100 / Math.max(1, total) / 100.0);
    }
}
