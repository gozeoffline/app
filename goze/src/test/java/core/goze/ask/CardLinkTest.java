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
    public void aCardScreenKeepsItsCardWhenTheLanguageChanges() {
        List<AskPackage.Card> arabic = Arrays.asList(new AskPackage.Card("A", "cards/ar_cpr-adult.md"),
                new AskPackage.Card("B", "cards/ar_unconscious-breathing.md"));
        // opened in English, made again in Arabic
        assertEquals("cards/ar_unconscious-breathing.md",
                CardLink.find(arabic, "cards/unconscious-breathing.md", "unconscious-breathing", "ar").file);
        // the same language: its file
        assertEquals("cards/ar_cpr-adult.md", CardLink.find(arabic, "cards/ar_cpr-adult.md", "cpr-adult", "ar").file);
        // opened in Turkish, made again in English (the top-level cards)
        List<AskPackage.Card> english = Arrays.asList(new AskPackage.Card("Burns", "cards/burns.md"));
        assertEquals("cards/burns.md", CardLink.find(english, "cards/tr_burns.md", "burns", "en").file);
        // a card the package no longer has; a screen opened without a name keeps the old rule
        assertNull(CardLink.find(english, "cards/tr_choking.md", "choking", "en"));
        assertNull(CardLink.find(english, "cards/tr_burns.md", null, "en"));
        assertNull(CardLink.find(english, "cards/tr_burns.md", "", "en"));
    }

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
    public void aWholePartOfTheNameOfOneCardCounts() {
        AskPackage.Card stroke = new AskPackage.Card("Kalp krizi, inme", "cards/tr_chest-pain-stroke.md");
        AskPackage.Card adult = new AskPackage.Card("Yetişkinde kalp masajı", "cards/tr_cpr-adult.md");
        AskPackage.Card child = new AskPackage.Card("Çocukta kalp masajı", "cards/tr_cpr-child.md");
        AskPackage.Card smoke = new AskPackage.Card("Yangın, duman", "cards/tr_fire-smoke.md");
        AskPackage.Card fire = new AskPackage.Card("Yangın", "cards/tr_fire.md");
        List<AskPackage.Card> list = Arrays.asList(stroke, adult, child, smoke, fire);
        assertSame(stroke, CardLink.card("Hemen arayın.\n\n[card: stroke]", list, "tr"));
        assertSame(stroke, CardLink.card("Hemen arayın.\n[card: chest-pain]", list, "tr"));
        assertSame(stroke, CardLink.card("Hemen arayın.\n[card: tr_stroke]", list, "tr"));
        assertSame(adult, CardLink.card("Bastırın.\n[card: adult]", list, "tr"));
        assertSame(fire, CardLink.card("Çıkın.\n[card: fire]", list, "tr")); // the whole name of one card wins
        assertSame(smoke, CardLink.card("Çıkın.\n[card: smoke]", list, "tr"));
        assertNull(CardLink.card("Bastırın.\n[card: cpr]", list, "tr")); // part of two names
        assertNull(CardLink.card("Hemen arayın.\n[card: troke]", list, "tr")); // not a whole part
        assertNull(CardLink.card("Hemen arayın.\n[card: pain-str]", list, "tr"));
        assertNull(CardLink.card("Hemen arayın.\n[card: none]", list, "tr"));
        assertNull(CardLink.card("Hemen arayın.\n[card: -]", list, "tr"));
        assertEquals("Hemen arayın.", CardLink.text("Hemen arayın. [stroke]", list, "tr"));
    }

    @Test
    public void theCheckNamesTheCardByItsEnglishTitle() {
        AskPackage.Card stroke = new AskPackage.Card("Kalp krizi, inme", "cards/tr_chest-pain-stroke.md",
                "Heart attack, stroke");
        String q = CardLink.checkQuestion(stroke);
        assertTrue(q, q.contains("\"Heart attack, stroke\""));
        assertTrue(q, !q.contains("inme"));
        assertTrue(q, q.contains("yes or no, in English"));
        q = CardLink.checkQuestion(burns); // no English title: its own
        assertTrue(q, q.contains("Yanık"));
    }

    @Test
    public void englishTitlesComeFromTheTopLevelCardOfTheSameName() {
        AskPackage.Card own = new AskPackage.Card("Yalnız Türkçe", "cards/tr_extra.md");
        List<AskPackage.Card> topLevel = Arrays.asList(new AskPackage.Card("Choking", "cards/choking.md"),
                new AskPackage.Card("Burns", "cards/burns.md"));
        List<AskPackage.Card> out = CardLink.withEnglishTitles(Arrays.asList(burns, own, choking), topLevel, "tr");
        assertEquals(3, out.size());
        assertEquals("Yanık", out.get(0).title);
        assertEquals("cards/tr_burns.md", out.get(0).file);
        assertEquals("Burns", out.get(0).englishTitle);
        assertEquals("Yalnız Türkçe", out.get(1).englishTitle); // no top-level card of that name
        assertEquals("Choking", out.get(2).englishTitle);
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

    @Test
    public void theReplyToThePickIsReadAtTheEndOfItsFirstLine() {
        assertNull(CardLink.firstLine("", false));
        assertNull(CardLink.firstLine(" \n ", false));
        assertNull(CardLink.firstLine("[card: cho", false));
        assertNull(CardLink.firstLine("none", false)); // may still grow
        assertEquals("[card: choking]", CardLink.firstLine("[card: choking]\nBecause", false));
        assertEquals("[card: choking]", CardLink.firstLine("\n [card: choking] \nBecause", false));
        assertEquals("none", CardLink.firstLine("none", true));
        assertEquals("", CardLink.firstLine(" \n ", true));
        StringBuilder words = new StringBuilder();
        for (int i = 0; i < 30; i++) words.append("word ");
        assertEquals(words.toString().trim(), CardLink.firstLine(words.toString(), false)); // too long for a card line
    }

    @Test
    public void thePickNamesACardByItsNameOrItsLine() {
        assertSame(choking, CardLink.picked("choking", cards, "tr"));
        assertSame(choking, CardLink.picked("[card: choking]", cards, "tr"));
        assertSame(burns, CardLink.picked("**burns**.", cards, "tr"));
        assertSame(burns, CardLink.picked("`[card: tr_burns]`", cards, "tr"));
        assertSame(burns, CardLink.picked("Card: burns", cards, "tr"));
        assertNull(CardLink.picked("none", cards, "tr"));
        assertNull(CardLink.picked("None.", cards, "tr"));
        assertNull(CardLink.picked("[card: none]", cards, "tr"));
        assertNull(CardLink.picked("Yanık", cards, "tr")); // a title, not a name
        assertNull(CardLink.picked("The card is burns.", cards, "tr"));
        assertNull(CardLink.picked("[card: flood]", cards, "tr")); // not in the list
        assertNull(CardLink.picked("", cards, "tr"));
        assertNull(CardLink.picked("[]", cards, "tr"));
        assertNull(CardLink.picked("[", cards, "tr"));
    }

    @Test
    public void aPickedCardIsAddedAsTheModelWritesIt() {
        String a = CardLink.withLine("1. Öne eğin.\n\n[No card fits]", choking, cards, "tr");
        assertEquals("1. Öne eğin.\n\n[card: choking]", a);
        assertSame(choking, CardLink.card(a, cards, "tr"));
        assertEquals("1. Öne eğin.", CardLink.text(a, cards, "tr"));
        assertEquals("Soğutun.\n\n[card: burns]", CardLink.withLine("Soğutun.", burns, cards, "tr"));
        String q = CardLink.pickQuestion();
        assertTrue(q, q.contains("none"));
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
