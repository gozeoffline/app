package core.goze.ask;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Debug builds only: the card check of Ask ({@link CardLink}) for core.goze.BenchmarkActivity, which is in another
 * package. The cards come from a file instead of the installed package, so that any language can be measured.
 */
public final class BenchmarkCards {
    private final List<AskPackage.Card> cards = new ArrayList<>();
    private final String languageTag;

    /**
     * file: one card a line, "cards/tr_burns.md&lt;TAB&gt;Yanık&lt;TAB&gt;Burns", in the language languageTag; the
     * third column, the English title the check uses, may be left out (then the title is used).
     */
    public BenchmarkCards(File file, String languageTag) throws IOException {
        this.languageTag = languageTag;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] columns = line.split("\t");
                if (columns.length == 2) cards.add(new AskPackage.Card(columns[1], columns[0]));
                if (columns.length == 3) cards.add(new AskPackage.Card(columns[1], columns[0], columns[2]));
            }
        }
    }

    /** The name of the card the answer names, or null. */
    public String cardName(String answer) {
        AskPackage.Card c = CardLink.card(answer, cards, languageTag);
        return c == null ? null : CardLink.name(c, languageTag);
    }

    /** The question Ask asks after an answer that names no card (ChatActivity.pick), or null when it names one. */
    public String pickQuestion(String answer) {
        return cards.isEmpty() || CardLink.card(answer, cards, languageTag) != null ? null : CardLink.pickQuestion();
    }

    /** The first line of a reply to the pick question, or null while it may still grow. */
    public static String firstLine(String reply, boolean complete) {
        return CardLink.firstLine(reply, complete);
    }

    /** The answer with the line of the card a reply line to the pick question names, as Ask checks it; or null. */
    public String withPicked(String answer, String line) {
        AskPackage.Card c = CardLink.picked(line, cards, languageTag);
        return c == null ? null : CardLink.withLine(answer, c, cards, languageTag);
    }

    /** The question Ask asks after the answer, or null when the answer names no card. */
    public String checkQuestion(String answer) {
        AskPackage.Card c = CardLink.card(answer, cards, languageTag);
        return c == null ? null : CardLink.checkQuestion(c);
    }

    /** The answer as Ask saves it after the check: without its card line unless the reply was yes. */
    public String saved(String answer, boolean yes) {
        return yes ? answer : CardLink.text(answer, cards, languageTag);
    }

    public static Boolean confirmed(String reply, boolean complete) {
        return CardLink.confirmed(reply, complete);
    }
}
