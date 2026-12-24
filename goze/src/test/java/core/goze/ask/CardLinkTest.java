package core.goze.ask;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class CardLinkTest {
    private final AskPackage.Card burns = new AskPackage.Card("Yanık", "cards/tr_burns.md");
    private final AskPackage.Card choking = new AskPackage.Card("Boğazına bir şey kaçtı", "cards/tr_choking.md");
    private final List<AskPackage.Card> cards = Arrays.asList(burns, choking);

    @Test
    public void namesLeaveOutFolderExtensionAndLanguage() {
        assertEquals("burns", CardLink.name(burns, "tr"));
        assertEquals("tr_burns", CardLink.name(burns, "de"));
        assertEquals("tips", CardLink.name(new AskPackage.Card("Tips", "cards/tips.md"), "en"));
        String s = CardLink.instructions(cards, "tr");
        assertTrue(s, s.contains("burns (Yanık); choking (Boğazına bir şey kaçtı)"));
        assertTrue(s, s.contains("[card: choking]"));
        assertEquals("", CardLink.instructions(Arrays.<AskPackage.Card>asList(), "tr"));
    }

    @Test
    public void findsTheCardOfTheLastLine() {
        assertSame(choking, CardLink.card("1. Öne eğin.\n2. Sırtına vurun.\n\n[card: choking]", cards, "tr"));
        assertSame(burns, CardLink.card("Soğutun.\n[Card: Burns]  \n", cards, "tr"));
        assertSame(burns, CardLink.card("Soğutun.\n[burns]", cards, "tr"));
        assertSame(burns, CardLink.card("Soğutun.\n[card: tr_burns]", cards, "tr"));
        assertSame(choking, CardLink.card("Hemen arayın. [choking]", cards, "tr")); // at the end of the sentence
    }

    @Test
    public void noCardForOtherLines() {
        assertNull(CardLink.card("Soğutun.\n[card: flood]", cards, "tr")); // not in the list
        assertNull(CardLink.card("Soğutun.\n[No such line]", cards, "tr"));
        assertNull(CardLink.card("[card: burns] is the card.\nSoğutun.", cards, "tr")); // not the last line
        assertNull(CardLink.card("Soğutun.\n4", cards, "tr"));
        assertNull(CardLink.card("Bkz. kaynak [1]", cards, "tr"));
        assertNull(CardLink.card("", cards, "tr"));
    }

    @Test
    public void theLineIsHiddenAlsoWhileWritten() {
        assertEquals("1. Öne eğin.", CardLink.text("1. Öne eğin.\n\n[card: choking]", cards, "tr"));
        assertEquals("Soğutun.", CardLink.text("Soğutun.\n[No such line]\n", cards, "tr"));
        assertEquals("Soğutun.", CardLink.text("Soğutun.\n\n[car", cards, "tr"));
        assertEquals("", CardLink.text("[card: bur", cards, "tr"));
        assertEquals("See [the guide](x) for more.", CardLink.text("See [the guide](x) for more.", cards, "tr"));
        assertEquals("- [x] done", CardLink.text("- [x] done", cards, "tr"));
        assertEquals("Soğutun.", CardLink.text("Soğutun.", cards, "tr"));
        assertEquals("Hemen arayın.", CardLink.text("Hemen arayın. [choking]\n", cards, "tr"));
        assertEquals("Bkz. kaynak [1]", CardLink.text("Bkz. kaynak [1]", cards, "tr")); // not a card: stays
    }

    @Test
    public void theCheckNamesTheCardByItsTitle() {
        String q = CardLink.checkQuestion(burns);
        assertTrue(q, q.contains("Yanık"));
        assertTrue(q, q.contains("yes or no, in English"));
    }

    @Test
    public void onlyAnEnglishYesKeepsTheCard() {
        assertEquals(Boolean.TRUE, CardLink.confirmed("Yes", true));
        assertEquals(Boolean.TRUE, CardLink.confirmed("Yes.", false));
        assertEquals(Boolean.TRUE, CardLink.confirmed("**yes**", false));
        assertEquals(Boolean.TRUE, CardLink.confirmed(" YES, it is", false));
        assertEquals(Boolean.TRUE, CardLink.confirmed("Yes\n[card: burns]", false));
        assertEquals(Boolean.FALSE, CardLink.confirmed("No", true));
        assertEquals(Boolean.FALSE, CardLink.confirmed("No. [card: none]", false));
        assertEquals(Boolean.FALSE, CardLink.confirmed("Evet", false)); // not English: no card
        assertEquals(Boolean.FALSE, CardLink.confirmed("نعم", true));
        assertEquals(Boolean.FALSE, CardLink.confirmed("Yesterday", false));
        assertEquals(Boolean.FALSE, CardLink.confirmed("Ye", true));
        assertEquals(Boolean.FALSE, CardLink.confirmed("", true));
        StringBuilder dashes = new StringBuilder();
        for (int i = 0; i < 100; i++) dashes.append('-');
        assertEquals(Boolean.FALSE, CardLink.confirmed(dashes + "yes", false));
    }

    @Test
    public void theCheckWaitsForAWholeWord() {
        assertNull(CardLink.confirmed("", false));
        assertNull(CardLink.confirmed("**", false));
        assertNull(CardLink.confirmed("Ye", false));
        assertNull(CardLink.confirmed("Yes", false)); // may still become "Yesterday"
        assertNull(CardLink.confirmed("No", false));
    }

    @Test(timeout = 2000)
    public void longRunsOfBlanksStayFast() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < 200000; i++) b.append(i % 2 == 0 ? '\t' : ' ');
        String odd = b.append("x").toString();
        assertNull(CardLink.card(odd, cards, "tr"));
        assertEquals(odd, CardLink.text(odd, cards, "tr"));
        String blanks = "a" + odd.substring(1, odd.length() - 1) + "[choking]";
        assertEquals("a", CardLink.text(blanks, cards, "tr"));
    }
}
