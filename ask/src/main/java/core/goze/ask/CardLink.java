package core.goze.ask;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A card named by the model under its answer. The system prompt lists the cards of the package by name; when the
 * user's situation is that of a card, the model ends its answer with a line like "[card: choking]". The app hides that
 * line and shows a button that opens the card, so the sourced text is one tap away even if the answer is wrong.
 * Measured on a phone with Gemma 4 E2B (benchmarks/chat_card_link_*.tsv): the right card for 10 to 11 of 12 emergencies.
 * The model also names cards that do not fit (a lost wallet: "lost"), so the app asks it back before showing the
 * button ({@link #checkQuestion}). It sometimes shortens a name ("stroke" for chest-pain-stroke): a whole part of the
 * name of one card counts as that card. Of 52 card lines naming no card in the measurements, that reads 6, all "stroke",
 * all the right card. When the instructions set the steps of an answer (a stroke), the model often ends with the last
 * step and no card line: then the app asks it which card fits ({@link #pickQuestion}) and checks that card too.
 * The answer comes from the model, so it is read from the end in one pass, without regular expressions.
 */
final class CardLink {
    /** Longest text between the brackets that is still read as a card line. */
    private static final int MAX = 60;

    private CardLink() {
    }

    /** The name the model sees for a card: its file name, without the folder, ".md" and the language ("tr_"). */
    static String name(AskPackage.Card card, String languageTag) {
        return name(card.file, languageTag);
    }

    static String name(String file, String languageTag) {
        String n = file.startsWith("cards/") ? file.substring(6) : file;
        if (n.endsWith(".md")) n = n.substring(0, n.length() - 3);
        String prefix = languageTag + "_";
        return n.startsWith(prefix) && n.length() > prefix.length() ? n.substring(prefix.length()) : n;
    }

    /** The sentence of the system prompt that lists the cards; empty if the package has none. */
    static String instructions(List<AskPackage.Card> cards, String languageTag) {
        if (cards.isEmpty()) return "";
        StringBuilder s = new StringBuilder(" The app has ready information cards that the user can open without you: ");
        for (int i = 0; i < cards.size(); i++) {
            AskPackage.Card c = cards.get(i);
            s.append(i == 0 ? "" : "; ").append(name(c, languageTag)).append(" (").append(c.title).append(')');
        }
        return s.append(". Only if the user's situation is clearly the situation of one card, end the answer with a last")
                .append(" line exactly like [card: ").append(name(cards.get(cards.size() / 2), languageTag))
                .append("], with the name of that card. If no card clearly fits, for example for a general question,")
                .append(" do not add the line.").toString();
    }

    /**
     * The question asked in the same chat after an answer that named a card: the model checks its own choice, and the
     * button is shown only if it says yes. Asked in English; any reply but an English "yes" drops the card, so a reply
     * that is not understood costs a card and never shows a wrong one. On a computer, 68 questions in 6 languages, two
     * runs (benchmarks/chat_card_check_computer.tsv): a card where none fits 2 times of 54 instead of 12, the right
     * card 68 times of 82 instead of 70. The card is named by its English title, which the model understands better
     * than some translations: after a Turkish question with the signs of a stroke it said yes to "Kalp krizi, inme"
     * 0 times of 25 and to "Heart attack, stroke" 14 times (benchmarks/chat_card_check_english.tsv).
     */
    static String checkQuestion(AskPackage.Card card) {
        return "Would the card \"" + card.englishTitle + "\" help in the situation in my question?"
                + " Answer only yes or no, in English.";
    }

    /**
     * The question asked in the same chat after an answer that named no card: the model often ends a list of steps
     * without the card line. A card it names in the reply ({@link #picked}) is then checked ({@link #checkQuestion}).
     * On a computer, with saved answers (benchmarks/chat_card_pick.tsv, three seeds): the right card for 12 heart attack
     * and stroke questions 92 times of 108 instead of 53, for 68 questions in 6 languages 219 times of 246 instead of
     * 198, with a wrong card 4 times instead of never and none where no card fits (0 of 162).
     */
    static String pickQuestion() {
        return "Which card from the list fits the situation in my question? Answer only with its card line, or only"
                + " with none if no card clearly fits.";
    }

    /**
     * The cards, each with the title of the top-level card of the same name as its English title ({@link
     * AskPackage.Card#englishTitle}); a card without such a top-level card keeps its own title.
     */
    /**
     * The card a card screen shows: the one with this file, or else the one with this name ({@link #name}). The name
     * keeps the card when the app's language changes while the screen is open: the files of a translation have the
     * language in their names. Null when the package has no such card (any more).
     */
    static AskPackage.Card find(List<AskPackage.Card> cards, String file, String name, String languageTag) {
        for (AskPackage.Card c : cards) if (c.file.equals(file)) return c;
        if (name == null || name.isEmpty()) return null;
        for (AskPackage.Card c : cards) if (name(c, languageTag).equals(name)) return c;
        return null;
    }

    static List<AskPackage.Card> withEnglishTitles(List<AskPackage.Card> cards, List<AskPackage.Card> topLevel,
            String languageTag) {
        List<AskPackage.Card> out = new ArrayList<>(cards.size());
        for (AskPackage.Card c : cards) {
            String english = c.title;
            String n = name(c, languageTag);
            for (AskPackage.Card t : topLevel) {
                if (name(t, languageTag).equals(n)) {
                    english = t.title;
                    break;
                }
            }
            out.add(new AskPackage.Card(c.title, c.file, english));
        }
        return out;
    }

    /**
     * Reads the reply to {@link #checkQuestion} while it is being written: true when its first word is "yes", false
     * when it is another word, null while that word may still grow. complete: the reply has ended.
     */
    static Boolean confirmed(String reply, boolean complete) {
        int n = reply.length();
        int start = 0;
        while (start < n && !Character.isLetter(reply.charAt(start))) start++;
        if (start >= MAX) return false; // no word at the start
        int end = start;
        while (end < n && end - start < 4 && Character.isLetter(reply.charAt(end))) end++;
        int length = end - start;
        if (length == 4) return false; // longer than "yes"
        if (end == n && !complete) return null;
        return length == 3 && reply.regionMatches(true, start, "yes", 0, 3);
    }

    /**
     * The first line of a reply to {@link #pickQuestion}, without the blanks around it, once it is whole: a line break
     * has come, the reply has ended or the line is already too long to be a card line. Null while it may still grow.
     */
    static String firstLine(String reply, boolean complete) {
        int n = reply.length();
        int start = 0;
        while (start < n && Character.isWhitespace(reply.charAt(start))) start++;
        int end = reply.indexOf('\n', start);
        if (end < 0) {
            if (!complete && n - start <= 2 * MAX) return null;
            end = n;
        }
        return reply.substring(start, Math.max(start, trimmedEnd(reply, end)));
    }

    /**
     * The card a line of the reply to {@link #pickQuestion} names: "chest-pain-stroke", "[card: stroke]", "**burns**."
     * Null for "none" and for anything else, so a reply that is not understood costs a card and never shows a wrong one.
     */
    static AskPackage.Card picked(String line, List<AskPackage.Card> cards, String languageTag) {
        int start = 0;
        int end = line.length();
        while (start < end && isAround(line.charAt(start))) start++;
        while (end > start && isAround(line.charAt(end - 1))) end--;
        if (end - start >= 2 && line.charAt(start) == '[' && line.charAt(end - 1) == ']') {
            start++;
            end--;
        }
        return end - start > MAX ? null : named(line.substring(start, end), cards, languageTag);
    }

    /** The answer with the card line of card at its end, as the model writes it; a last line in brackets goes. */
    static String withLine(String answer, AskPackage.Card card, List<AskPackage.Card> cards, String languageTag) {
        return text(answer, cards, languageTag) + "\n\n[card: " + name(card, languageTag) + "]";
    }

    /** What a model puts around a word: blanks, bold, code, quotes, a full stop. */
    private static boolean isAround(char ch) {
        return Character.isWhitespace(ch) || ch == '*' || ch == '`' || ch == '"' || ch == '\'' || ch == '.';
    }

    /** The card the answer names, or null. Only a card of the list counts. */
    static AskPackage.Card card(String answer, List<AskPackage.Card> cards, String languageTag) {
        Ending e = Ending.of(answer);
        return e == null ? null : named(e.inside, cards, languageTag);
    }

    /**
     * The answer as the user sees, copies, saves and hears it: without a last line in brackets ("[No such line]" too),
     * without a card name at the end of the last sentence, and without such a line while it is still being written.
     */
    static String text(String answer, List<AskPackage.Card> cards, String languageTag) {
        int end = trimmedEnd(answer, answer.length());
        Ending e = Ending.of(answer);
        if (e != null && (e.ownLine || named(e.inside, cards, languageTag) != null)) {
            end = trimmedEnd(answer, e.start);
        } else {
            // A line that starts with "[" and is not closed yet: probably the card line being written.
            int lineStart = answer.lastIndexOf('\n', end - 1) + 1;
            int i = skipBlanks(answer, lineStart, end);
            if (i < end && answer.charAt(i) == '[' && end - i - 1 <= MAX && answer.indexOf(']', i) < 0) {
                end = trimmedEnd(answer, lineStart);
            }
        }
        return answer.substring(0, end);
    }

    /** "[…]" at the very end of an answer. */
    private static final class Ending {
        /** Text between the brackets. */
        final String inside;
        /** Where the brackets and the blanks before them start. */
        final int start;
        /** Nothing else on that line. */
        final boolean ownLine;

        private Ending(String inside, int start, boolean ownLine) {
            this.inside = inside;
            this.start = start;
            this.ownLine = ownLine;
        }

        static Ending of(String s) {
            int end = trimmedEnd(s, s.length());
            if (end == 0 || s.charAt(end - 1) != ']') return null;
            int open = s.lastIndexOf('[', end - 2);
            if (open < 0 || end - open - 2 < 1 || end - open - 2 > MAX) return null;
            String inside = s.substring(open + 1, end - 1);
            if (inside.indexOf('\n') >= 0 || inside.indexOf(']') >= 0) return null;
            int start = open;
            while (start > 0 && (s.charAt(start - 1) == ' ' || s.charAt(start - 1) == '\t')) start--;
            return new Ending(inside, start, start == 0 || s.charAt(start - 1) == '\n');
        }
    }

    private static AskPackage.Card named(String inside, List<AskPackage.Card> cards, String languageTag) {
        String wanted = inside.trim().toLowerCase(Locale.ROOT);
        if (wanted.startsWith("card")) {
            String rest = wanted.substring(4).trim();
            if (rest.startsWith(":")) wanted = rest.substring(1).trim();
        }
        if (wanted.isEmpty()) return null;
        for (int i = 0; i < wanted.length(); i++) {
            char ch = wanted.charAt(i);
            if (!(ch >= 'a' && ch <= 'z' || ch >= '0' && ch <= '9' || ch == '_' || ch == '-')) return null;
        }
        String own = languageTag.toLowerCase(Locale.ROOT) + "_";
        if (wanted.startsWith(own)) wanted = wanted.substring(own.length());
        AskPackage.Card part = null;
        int parts = 0;
        for (AskPackage.Card c : cards) {
            String n = name(c, languageTag).toLowerCase(Locale.ROOT);
            if (n.equals(wanted)) return c;
            if (("-" + n + "-").contains("-" + wanted + "-")) {
                part = c;
                parts++;
            }
        }
        return parts == 1 ? part : null; // "stroke": chest-pain-stroke; "cpr" fits two cards: none
    }

    private static int trimmedEnd(String s, int end) {
        while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) end--;
        return end;
    }

    private static int skipBlanks(String s, int i, int end) {
        while (i < end && (s.charAt(i) == ' ' || s.charAt(i) == '\t')) i++;
        return i;
    }
}
