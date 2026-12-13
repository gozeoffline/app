package core.goze.theme;

import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.Locale;

/** Text operations that work in every script. */
public final class Texts {
    private Texts() {
    }

    /**
     * The start of a text, at most max UTF-16 units long, without cutting a character that consists of several units
     * (emoji, letters with combining marks, Indic syllables).
     */
    public static String start(String s, int max) {
        if (s.length() <= max) return s;
        BreakIterator b = BreakIterator.getCharacterInstance(Locale.ROOT);
        b.setText(s);
        int end = b.isBoundary(max) ? max : b.preceding(max);
        if (end <= 0) end = Character.isHighSurrogate(s.charAt(max - 1)) ? max - 1 : max; // one endless character
        return s.substring(0, end);
    }

    /**
     * A form for searching: without case and accents, the same on every phone language. Upper case first, then lower
     * case: this way all four Turkish forms of the letter i ("İ", "I", "ı", "i") are found by "i".
     */
    public static String searchKey(String s) {
        String k = Normalizer.normalize(s.trim(), Normalizer.Form.NFKD).toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT);
        // Latin, Greek and Cyrillic accents and Arabic vowel signs; vowel signs of other scripts are letters
        k = Normalizer.normalize(k, Normalizer.Form.NFKD).replaceAll("[\\u0300-\\u036f\\u064b-\\u0655]", "");
        // Arabic and Persian keyboards have different letters for the same sound
        return k.replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک');
    }
}
