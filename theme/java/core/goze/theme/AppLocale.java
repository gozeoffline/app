package core.goze.theme;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The languages of Goze: the single registry. The language screen, the resource folders, res/xml/locales_config.xml,
 * the emergency phrases and the built-in Ask package must all agree with it; scripts/verify-i18n.py checks that.
 *
 * A language is listed only when the whole interface is translated. The same list is used for translation and Emergency
 * talk, because the translation model knows all of these languages. No Android classes here, so that the unit tests can
 * run it; {@link AppLanguage} connects it to the phone. How to add a language: docs/localization.md.
 */
public final class AppLocale {

    /** BCP 47 tag: the key of the language everywhere (resources, phrases, packages, preferences). */
    public final String tag;
    /** ISO 15924 script of the translation. Text in another script of the same language does not match. */
    public final String script;
    /** Name of the language in that language. Fixed here, so that it never changes with the interface language. */
    public final String autonym;
    public final String english;
    /** English name in the translation prompt: the model page asks for names without region or script. */
    public final String prompt;

    private AppLocale(String tag, String script, String autonym, String english) {
        this(tag, script, autonym, english, english);
    }

    private AppLocale(String tag, String script, String autonym, String english, String prompt) {
        this.tag = tag;
        this.script = script;
        this.autonym = autonym;
        this.english = english;
        this.prompt = prompt;
    }

    /**
     * In the order of the language screen: English first, then by native name in the root collation of Unicode (CLDR):
     * Latin, Cyrillic, Arabic, Ethiopic, Indic scripts, Thai, Korean, Chinese characters. Written down instead of
     * sorted on the phone, so that it is the same on every Android version.
     */
    public static final List<AppLocale> ALL = Collections.unmodifiableList(Arrays.asList(
            new AppLocale("en", "Latn", "English", "English"),
            new AppLocale("id", "Latn", "Bahasa Indonesia", "Indonesian"),
            new AppLocale("de", "Latn", "Deutsch", "German"),
            new AppLocale("es", "Latn", "Español", "Spanish"),
            new AppLocale("fil", "Latn", "Filipino", "Filipino"),
            new AppLocale("fr", "Latn", "Français", "French"),
            new AppLocale("it", "Latn", "Italiano", "Italian"),
            new AppLocale("sw", "Latn", "Kiswahili", "Swahili"),
            new AppLocale("ku", "Latn", "Kurdî (Kurmancî)", "Kurdish (Kurmanji)", "Kurdish"),
            new AppLocale("pl", "Latn", "Polski", "Polish"),
            new AppLocale("pt-BR", "Latn", "Português (Brasil)", "Portuguese (Brazil)", "Portuguese"),
            new AppLocale("vi", "Latn", "Tiếng Việt", "Vietnamese"),
            new AppLocale("tr", "Latn", "Türkçe", "Turkish"),
            new AppLocale("ru", "Cyrl", "Русский", "Russian"),
            new AppLocale("uk", "Cyrl", "Українська", "Ukrainian"),
            new AppLocale("ur", "Arab", "اردو", "Urdu"),
            new AppLocale("ar", "Arab", "العربية", "Arabic"),
            new AppLocale("ps", "Arab", "پښتو", "Pashto"),
            new AppLocale("fa", "Arab", "فارسی", "Persian"),
            new AppLocale("am", "Ethi", "አማርኛ", "Amharic"),
            new AppLocale("ne", "Deva", "नेपाली", "Nepali"),
            new AppLocale("mr", "Deva", "मराठी", "Marathi"),
            new AppLocale("hi", "Deva", "हिन्दी", "Hindi"),
            new AppLocale("bn", "Beng", "বাংলা", "Bengali"),
            new AppLocale("ta", "Taml", "தமிழ்", "Tamil"),
            new AppLocale("te", "Telu", "తెలుగు", "Telugu"),
            new AppLocale("th", "Thai", "ไทย", "Thai"),
            new AppLocale("ko", "Kore", "한국어", "Korean"),
            new AppLocale("ja", "Jpan", "日本語", "Japanese"),
            new AppLocale("zh-Hans", "Hans", "简体中文", "Chinese (Simplified)", "Chinese")));

    /** The source language of all texts and the last fallback. */
    public static final AppLocale ENGLISH = ALL.get(0);

    /** Scripts with joined or combining letters: letter spacing breaks words apart. */
    private static final List<String> JOINED = Arrays.asList("Arab", "Deva", "Beng", "Telu", "Taml", "Thai");

    /**
     * Other codes for a language of the list: old ISO 639 codes that Android still returns, more specific codes of the
     * same language, and the keys that Goze used before it had regions and scripts.
     */
    private static final String[][] ALIASES = {{"in", "id"}, {"tl", "fil"}, {"kmr", "ku"}, {"cmn", "zh"}};
    private static final String[][] OLD_TAGS = {{"zh", "zh-Hans"}, {"pt", "pt-BR"}};

    /** The script a locale is written in ("zh-TW" → "Hant"); CLDR data of the phone, see AppLanguage. */
    interface Scripts {
        String of(Locale l);
    }

    public Locale locale() {
        return Locale.forLanguageTag(tag);
    }

    /** Language part of the tag ("pt" for "pt-BR"). */
    public String language() {
        int dash = tag.indexOf('-');
        return dash < 0 ? tag : tag.substring(0, dash);
    }

    boolean isJoined() {
        return JOINED.contains(script);
    }

    public boolean isRightToLeft() {
        return script.equals("Arab");
    }

    /** The language with this tag or with an old key of it ("tl", "zh", "pt"); null if there is none. */
    public static AppLocale byTag(String tag) {
        if (tag == null) return null;
        String wanted = tag;
        for (String[] a : ALIASES) if (a[0].equalsIgnoreCase(wanted)) wanted = a[1];
        for (String[] a : OLD_TAGS) if (a[0].equalsIgnoreCase(wanted)) wanted = a[1];
        for (AppLocale l : ALL) if (l.tag.equalsIgnoreCase(wanted)) return l;
        return null;
    }

    /** The old key of this language in saved files and older packages; null if it never had another one. */
    public String oldTag() {
        for (String[] a : OLD_TAGS) if (a[1].equals(tag)) return a[0];
        return tag.equals("fil") ? "tl" : null;
    }

    /** ISO 639 code of a locale in the form used here: Android may return "in" for Indonesian, "tl" for Filipino. */
    public static String language(Locale l) {
        String k = l.getLanguage();
        for (String[] a : ALIASES) if (a[0].equals(k)) return a[1];
        return k;
    }

    /**
     * The language of the list that a reader of this locale can read: same language and same script, any region
     * ("es-MX" → Spanish, "pt-PT" → Portuguese (Brazil), "zh-TW" → none). Null if there is none.
     */
    static AppLocale match(Locale wanted, Scripts scripts) {
        String language = language(wanted);
        for (AppLocale l : ALL) {
            if (!l.language().equals(language)) continue;
            String script = wanted.getScript().isEmpty() ? scripts.of(wanted) : wanted.getScript();
            return script.isEmpty() || script.equalsIgnoreCase(l.script) ? l : null;
        }
        return null;
    }

    /** Can the user find this language with this text: native, English or localized name, or the code. */
    public boolean isFoundBy(String search, String localizedName) {
        String wanted = Texts.searchKey(search);
        if (wanted.isEmpty()) return true;
        for (String s : new String[]{autonym, english, localizedName, tag}) {
            if (Texts.searchKey(s).contains(wanted)) return true;
        }
        return false;
    }
}
