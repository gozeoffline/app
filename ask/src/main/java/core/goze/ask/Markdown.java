package core.goze.ask;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * The most common parts of the model's Markdown output: headings, list items, **bold**, `code` and ``` blocks. Colors
 * come from the theme.
 */
final class Markdown {
    // The spaces that follow are skipped by trimStart, not by the pattern: "\s+(.*)" slows down quadratically on long
    // runs of spaces.
    private static final Pattern TITLE = Pattern.compile("^#{1,6}\\s(.*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^(\\s*)[-*+]\\s(.*)$");
    private static final String BUTTON_END = "</button>";
    private static final Set<String> HTML = new HashSet<>(Arrays.asList("a", "b", "i", "u", "em", "strong", "span",
            "div", "p", "br", "font", "center", "form", "button"));

    private Markdown() {
    }

    /**
     * Android lays out text in time that grows with the square of the number of styles (10,000 styles take 11 s on a
     * Helio G99). An ordinary text stays far below the limit; beyond it the rest is shown as plain text.
     */
    private static final class StyledText extends SpannableStringBuilder {
        private static final int MAX = 1000;
        private int number;

        void format(Object b, int start, int last) {
            if (number++ < MAX) setSpan(b, start, last, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    static CharSequence format(Context c, CharSequence text) {
        return format(c, text, Ui.t());
    }

    /** With a given theme (for example the light theme for PDF). */
    static CharSequence format(Context c, CharSequence text, Theme tm) {
        StyledText s = new StyledText();
        // a package written on Windows ends its lines with \r\n: "- item\r" would not be a list item
        String[] lines = text.toString().replace("\r\n", "\n").split("\n", -1);
        boolean code = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith("```")) {
                code = !code;
                continue;
            }
            int start = s.length();
            if (code) {
                s.append(line);
                codeFormat(tm, s, start);
            } else {
                // The model sometimes writes HTML (for example "<button>Create PDF</button>"): button and input
                // elements are removed completely, other common tags only as tags. A line made only of HTML is not
                // shown.
                String clean = withoutHtml(line);
                if (!line.trim().isEmpty() && clean.trim().isEmpty()) continue;
                line = clean;
                Matcher b = TITLE.matcher(line);
                Matcher m = LIST_ITEM.matcher(line);
                if (b.matches()) {
                    inline(c, tm, s, trimStart(b.group(1)));
                    bold(c, s, start);
                    s.format(new RelativeSizeSpan(1.15f), start, s.length());
                    s.format(new ForegroundColorSpan(tm.textStrong), start, s.length());
                } else if (m.matches()) {
                    s.append(m.group(1)).append("•  ");
                    s.format(new ForegroundColorSpan(tm.textMuted), s.length() - 3, s.length() - 2);
                    inline(c, tm, s, trimStart(m.group(2)));
                } else {
                    inline(c, tm, s, line);
                }
            }
            if (i < lines.length - 1) s.append('\n');
        }
        return s;
    }

    /**
     * Removes button and input elements and common HTML tags. The text can also come from a package added from outside,
     * so this works in a single pass without regular expressions: thousands of unclosed tags do not freeze the screen.
     */
    static String withoutHtml(String s) {
        int i = s.indexOf('<');
        if (i < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        int written = 0;
        int close = -1;
        int buttonEnd = -1;
        while (i >= 0) {
            if (close < i) close = s.indexOf('>', i);
            if (close < 0) break;
            boolean last = s.startsWith("/", i + 1);
            int a = last ? i + 2 : i + 1;
            int z = a;
            while (z < close && z - a <= 6 && (Character.isLetterOrDigit(s.charAt(z)) || s.charAt(z) == '_')) z++;
            String name = s.substring(a, z).toLowerCase(Locale.ROOT);
            int end = -1;
            if (HTML.contains(name) || !last && (name.equals("input") || name.equals("img"))) end = close + 1;
            if (!last && name.equals("button")) {
                if (buttonEnd <= close && buttonEnd != s.length()) buttonEnd = buttonEnd(s, close + 1);
                if (buttonEnd < s.length()) end = buttonEnd + BUTTON_END.length();
            }
            if (end > 0) {
                b.append(s, written, i);
                written = end;
            }
            i = s.indexOf('<', end > 0 ? end : i + 1);
        }
        return b.append(s, written, s.length()).toString();
    }

    /** The next {@code </button>}, or the length of the text if there is none. */
    private static int buttonEnd(String s, int start) {
        for (int i = s.indexOf('<', start); i >= 0; i = s.indexOf('<', i + 1)) {
            if (s.regionMatches(true, i, BUTTON_END, 0, BUTTON_END.length())) return i;
        }
        return s.length();
    }

    private static String trimStart(String s) {
        int i = 0;
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return s.substring(i);
    }

    private static void bold(Context c, StyledText s, int start) {
        if (Build.VERSION.SDK_INT >= 28) {
            s.format(new TypefaceSpan(Ui.typeface(c, 600, false)), start, s.length());
        } else {
            s.format(new StyleSpan(Typeface.BOLD), start, s.length());
        }
    }

    private static void codeFormat(Theme t, StyledText s, int start) {
        s.format(new TypefaceSpan(t.codeFamily), start, s.length());
        s.format(new BackgroundColorSpan(t.backgroundSoft), start, s.length());
        s.format(new ForegroundColorSpan(t.codeText), start, s.length());
        s.format(new RelativeSizeSpan(13f / 16f), start, s.length());
    }

    private static void inline(Context c, Theme tm, StyledText s, String t) {
        int plain = 0; // start of the plain part not added yet; adding character by character was slow on long texts
        int i = 0;
        while (i < t.length()) {
            boolean bold = t.startsWith("**", i);
            if (bold || t.charAt(i) == '`') {
                int size = bold ? 2 : 1;
                int j = t.indexOf(bold ? "**" : "`", i + size);
                if (j > i + size) {
                    s.append(t, plain, i);
                    int start = s.length();
                    s.append(t, i + size, j);
                    if (bold) {
                        bold(c, s, start);
                        s.format(new ForegroundColorSpan(tm.textStrong), start, s.length());
                    } else {
                        codeFormat(tm, s, start);
                    }
                    i = j + size;
                    plain = i;
                    continue;
                }
            }
            i++;
        }
        s.append(t, plain, t.length());
    }
}
