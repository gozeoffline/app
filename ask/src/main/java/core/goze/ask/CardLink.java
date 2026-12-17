package core.goze.ask;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A card named by the model under its answer. The system prompt lists the cards of the package by name; when the
 * user's situation is that of a card, the model ends its answer with a line like "[card: choking]". The app hides that
 * line and shows a button that opens the card, so the sourced text is one tap away even if the answer is wrong.
 * Measured on a phone with Gemma 4 E2B (benchmarks/chat_card_link_*.tsv): the right card for 10 to 11 of 12 emergencies.
 */
final class CardLink {
    /** A last line that is only something in brackets: "[card: burns]", also "[burns]" or "[No such line]". */
    private static final Pattern LAST_LINE = Pattern.compile("(?:\\A|\\n)[ \\t]*\\[([^\\]\\n]{1,60})\\][ \\t]*\\s*\\z");
    /** A card name at the end of the last sentence: "… right away. [choking]". Counts only if it names a card. */
    private static final Pattern AT_END = Pattern.compile("[ \\t]*\\[([^\\]\\n]{1,60})\\][ \\t]*\\s*\\z");
    /** The same line while it is still being written. */
    private static final Pattern PARTIAL = Pattern.compile("(?:\\A|\\n)[ \\t]*\\[[^\\]\\n]{0,60}\\z");
    private static final Pattern TRAILING_SPACE = Pattern.compile("\\s+\\z");
    private static final Pattern NAME = Pattern.compile("(?i)^\\s*(?:card\\s*:\\s*)?([a-z0-9_-]+)\\s*$");

    private CardLink() {
    }

    /** The name the model sees for a card: its file name, without the folder, ".md" and the language ("tr_"). */
    static String name(AskPackage.Card card, String languageTag) {
        String n = card.file.replaceFirst("^cards/", "").replaceFirst("\\.md$", "");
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
                .append("], with the name of that card. If no card clearly fits, for example for a general question, do not add the line.").toString();
    }

    /** The card the answer names, or null. Only a card of the list counts. */
    static AskPackage.Card card(String answer, List<AskPackage.Card> cards, String languageTag) {
        Matcher m = LAST_LINE.matcher(answer);
        if (m.find()) return named(m.group(1), cards, languageTag);
        m = AT_END.matcher(answer);
        return m.find() ? named(m.group(1), cards, languageTag) : null;
    }

    private static AskPackage.Card named(String text, List<AskPackage.Card> cards, String languageTag) {
        Matcher n = NAME.matcher(text);
        if (!n.matches()) return null;
        String wanted = n.group(1).toLowerCase(Locale.ROOT);
        String own = languageTag.toLowerCase(Locale.ROOT) + "_";
        if (wanted.startsWith(own)) wanted = wanted.substring(own.length());
        for (AskPackage.Card c : cards) {
            if (name(c, languageTag).toLowerCase(Locale.ROOT).equals(wanted)) return c;
        }
        return null;
    }

    /**
     * The answer as the user sees, copies, saves and hears it: without a last line in brackets, without a card name at
     * the end, and without such a line while it is still being written.
     */
    static String text(String answer, List<AskPackage.Card> cards, String languageTag) {
        String s = LAST_LINE.matcher(answer).replaceFirst("");
        if (s.equals(answer)) {
            Matcher m = AT_END.matcher(answer);
            if (m.find() && named(m.group(1), cards, languageTag) != null) s = answer.substring(0, m.start());
        }
        return TRAILING_SPACE.matcher(PARTIAL.matcher(s).replaceFirst("")).replaceFirst("");
    }
}
