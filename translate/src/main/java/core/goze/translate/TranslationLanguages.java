package core.goze.translate;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

import core.goze.StoredNames;
import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;

/**
 * Languages and direction of translation. The languages are those of the registry ({@link AppLocale}). Home language =
 * the language of the app; other language = the last selected target that differs from the home language. Shared or
 * selected text in the home language is translated to the other language, anything else to the home language.
 */
public final class TranslationLanguages {
    private TranslationLanguages() {
    }

    private static final String PREFS = StoredNames.TRANSLATION_PREFS;
    private static final String OTHER = StoredNames.OTHER_LANGUAGE;

    /** Name of the language in the language of the app ("Turkish" / "Türkçe"). */
    public static String name(AppLocale l) {
        return AppLanguage.contentName(l, Locale.getDefault());
    }

    /** The same inside a sentence. */
    public static String nameInSentence(AppLocale l) {
        return AppLanguage.nameInSentence(l, Locale.getDefault());
    }

    /** The language of the app. */
    public static AppLocale main(Context c) {
        return AppLanguage.active(c);
    }

    /**
     * The other language: the last selected one; otherwise the next one after the home language in the phone's language
     * list; otherwise English, or Spanish if the home language is English.
     */
    public static AppLocale other(Context c) {
        AppLocale main = main(c);
        AppLocale saved = AppLocale.byTag(prefs(c).getString(OTHER, ""));
        if (saved != null && saved != main) return saved;
        for (Locale l : AppLanguage.systemLocales(c)) {
            AppLocale s = AppLanguage.match(l);
            if (s != null && s != main) return s;
        }
        return main == AppLocale.ENGLISH ? AppLocale.byTag("es") : AppLocale.ENGLISH;
    }

    /** When the user picks a target: it becomes the other language if it differs from the home language. */
    public static void selected(Context c, AppLocale l) {
        if (l != main(c)) prefs(c).edit().putString(OTHER, l.tag).apply();
    }

    /**
     * Target for text from outside: the other language if the text is in the home language, otherwise the home
     * language.
     */
    public static AppLocale target(Context c, String text) {
        AppLocale main = main(c);
        return isHome(text, main) ? other(c) : main;
    }

    static boolean isHome(String text, AppLocale main) {
        String found = LanguageGuess.of(text, main.tag);
        return found != null ? found.equals(main.tag) : isInHomeLanguage(text, main.language());
    }

    /**
     * The language of a text that is to be translated into this target, for ITranslationService.translateFrom: the
     * model makes fewer mistakes in short sentences if it is told. Null if it is not clear.
     */
    public static AppLocale source(Context c, String text, AppLocale target) {
        AppLocale main = main(c);
        return source(text, target, target == main ? other(c) : main);
    }

    /** The language of a text if it is clear, for other parts of the app (Ask); null otherwise. */
    public static AppLocale languageOf(String text, AppLocale expected) {
        return AppLocale.byTag(LanguageGuess.of(text, expected.tag));
    }

    static AppLocale source(String text, AppLocale target, AppLocale expected) {
        AppLocale found = AppLocale.byTag(LanguageGuess.of(text, expected.tag));
        return found == target ? null : found;
    }

    /**
     * A rough guess for texts in which {@link LanguageGuess} finds no clear language. For languages with a script of their own, the text counts
     * as the home language if half of the letters are in that script (languages that share a script are not told apart:
     * ar/fa/ur/ps, hi/mr/ne). For Latin scripts, letters typical of the language decide and, if there are none, common
     * words are compared with those of English. If the guess is wrong, the user changes the target.
     */
    static boolean isInHomeLanguage(String text, String main) {
        switch (main) {
            case "zh": return share(text, Character.UnicodeScript.HAN) >= 0.5;
            case "ja": return share(text, Character.UnicodeScript.HIRAGANA)
                    + share(text, Character.UnicodeScript.KATAKANA) > 0.1;
            case "ko": return share(text, Character.UnicodeScript.HANGUL) >= 0.5;
            case "hi": case "mr": case "ne": return share(text, Character.UnicodeScript.DEVANAGARI) >= 0.5;
            case "bn": return share(text, Character.UnicodeScript.BENGALI) >= 0.5;
            case "ta": return share(text, Character.UnicodeScript.TAMIL) >= 0.5;
            case "te": return share(text, Character.UnicodeScript.TELUGU) >= 0.5;
            case "th": return share(text, Character.UnicodeScript.THAI) >= 0.5;
            case "am": return share(text, Character.UnicodeScript.ETHIOPIC) >= 0.5;
            case "ar": case "fa": case "ur": case "ps": return share(text, Character.UnicodeScript.ARABIC) >= 0.5;
            case "uk": return share(text, Character.UnicodeScript.CYRILLIC) >= 0.5 && containsAny(text, "іїєґІЇЄҐ");
            case "ru": return share(text, Character.UnicodeScript.CYRILLIC) >= 0.5 && !containsAny(text, "іїєґІЇЄҐ");
            case "tr": return containsAny(text, "ğĞıİşŞ");
            case "de": return containsAny(text, "äöüßÄÖÜ");
            case "es": return containsAny(text, "ñÑ¿¡");
            case "pt": return containsAny(text, "ãõÃÕ");
            case "fr": return containsAny(text, "àâçèêëîïôùûœÀÂÇÈÊËÎÏÔÙÛŒ");
            case "it": return containsAny(text, "àèìòùÀÈÌÒÙ");
            case "pl": return containsAny(text, "ąćęłńśźżĄĆĘŁŃŚŹŻ");
            case "vi": return containsAny(text, "ăđơưĂĐƠƯ") || countInRange(text, 0x1E00, 0x1EFF) > 0;
            case "ku": return containsAny(text, "êîûÊÎÛ");
            case "id": return countWords(text, "yang dan di ini itu tidak saya untuk dengan ada") > countWords(text,
                    COMMON_ENGLISH);
            case "sw": return countWords(text, "na ya wa kwa ni katika la za hii sana") > countWords(text,
                    COMMON_ENGLISH);
            case "fil": return countWords(text, "ang ng sa mga ay hindi ako ito na po") > countWords(text, COMMON_ENGLISH);
            case "en": return asciiLatin(text);
            default: return false;
        }
    }

    private static final String COMMON_ENGLISH = "the and is of to in you it that for are with this not";

    /** What share of the letters is in this script (0–1). */
    private static double share(String text, Character.UnicodeScript script) {
        int letter = 0;
        int matching = 0;
        for (int i = 0; i < text.length(); ) {
            int k = text.codePointAt(i);
            i += Character.charCount(k);
            if (!Character.isLetter(k)) continue;
            letter++;
            if (Character.UnicodeScript.of(k) == script) matching++;
        }
        return letter == 0 ? 0 : (double) matching / letter;
    }

    private static int countInRange(String text, int start, int last) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) >= start && text.charAt(i) <= last) n++;
        return n;
    }

    private static boolean containsAny(String text, String letters) {
        for (int i = 0; i < text.length(); i++) if (letters.indexOf(text.charAt(i)) >= 0) return true;
        return false;
    }

    private static boolean asciiLatin(String text) {
        boolean letter = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (!Character.isLetter(ch)) continue;
            if (ch > 0x7F) return false;
            letter = true;
        }
        return letter;
    }

    /** How many of these common words occur in the text (lower case, whole words). */
    private static int countWords(String text, String list) {
        String[] parts = text.toLowerCase(Locale.ROOT).split("[^\\p{L}]+");
        String wanted = " " + list + " ";
        int n = 0;
        for (String p : parts) if (!p.isEmpty() && wanted.contains(" " + p + " ")) n++;
        return n;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
