package core.goze.translate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import core.goze.theme.AppLocale;
import core.goze.translate.Conversation.Request;
import core.goze.translate.Conversation.Side;
import core.goze.translate.Conversation.Work;

import org.junit.Test;

/** Face to face: direction, the message that stays, and results that come too late. */
public class ConversationTest {
    private static final AppLocale TR = AppLocale.byTag("tr");
    private static final AppLocale EN = AppLocale.ENGLISH;
    private static final AppLocale DE = AppLocale.byTag("de");
    private static final AppLocale AR = AppLocale.byTag("ar");

    /** One phrase in every language but Arabic. */
    private static final Conversation.PhraseTexts PHRASES = (phrase, l) -> l == AR ? null : phrase + "/" + l.tag;

    private static Conversation between(AppLocale near, AppLocale far) {
        return new Conversation(PHRASES, near, far);
    }

    @Test
    public void readyPhraseIsOnBothSidesAtOnce() {
        Conversation c = between(TR, EN);
        c.sendPhrase(Side.NEAR, "injured");
        assertEquals("injured/tr", c.shown(Side.NEAR));
        assertEquals("injured/en", c.shown(Side.FAR));
        assertEquals(Side.NEAR, c.message().from);
        assertEquals(Work.NONE, c.work());
        assertNull("no model needed", c.fill());

        c.sendPhrase(Side.FAR, "yes"); // the same from the other side
        assertEquals("yes/tr", c.shown(Side.NEAR));
        assertEquals("yes/en", c.shown(Side.FAR));
        assertEquals(Side.FAR, c.message().from);
    }

    @Test
    public void theSideThatSpeaksDecidesTheDirection() {
        Conversation c = between(TR, EN);
        assertTrue(c.listen(Side.FAR));
        Request r = c.heard(c.ticket(), "Where does it hurt?");
        assertEquals(EN, r.source);
        assertEquals(TR, r.target);
        assertTrue(c.translated(r, "Nereniz ağrıyor?"));
        assertEquals("Where does it hurt?", c.shown(Side.FAR));
        assertEquals("Nereniz ağrıyor?", c.shown(Side.NEAR));
        assertTrue(c.isTranslated(Side.NEAR));
        assertFalse(c.isTranslated(Side.FAR));

        assertTrue(c.listen(Side.NEAR));
        r = c.heard(c.ticket(), "Kolum ağrıyor.");
        assertEquals(TR, r.source);
        assertEquals(EN, r.target);
        assertEquals("languages stay where they are", TR, c.language(Side.NEAR));
    }

    @Test
    public void onlyOneMicrophone() {
        Conversation c = between(TR, EN);
        assertTrue(c.listen(Side.NEAR));
        long ticket = c.ticket();
        assertFalse(c.listen(Side.FAR));
        assertFalse(c.listen(Side.NEAR));
        assertEquals(Side.NEAR, c.worker());
        assertTrue("the first one goes on", c.isCurrent(ticket));
        c.heard(ticket, "Kolum ağrıyor.");
        assertFalse("nor while its words are being translated", c.listen(Side.FAR));
    }

    @Test
    public void lastMessageStaysUntilTheNextIsReady() {
        Conversation c = between(TR, EN);
        c.sendPhrase(Side.NEAR, "injured");
        c.listen(Side.FAR);
        Request r = c.heard(c.ticket(), "Where does it hurt?");
        assertEquals("injured/tr", c.shown(Side.NEAR));
        assertEquals("injured/en", c.shown(Side.FAR));
        assertEquals("Where does it hurt?", c.candidateText());

        assertFalse("an empty translation is none", c.translated(r, "  "));
        c.cancel(); // failed
        assertEquals("injured/tr", c.shown(Side.NEAR));
        assertNull(c.candidateText());
    }

    @Test
    public void lateResultsAreDropped() {
        Conversation c = between(TR, EN);
        c.sendPhrase(Side.NEAR, "injured");
        c.listen(Side.FAR);
        long heard = c.ticket();
        c.cancel(); // the screen went off, or Cancel
        assertNull(c.heard(heard, "Where does it hurt?"));
        assertEquals("injured/tr", c.shown(Side.NEAR));

        c.listen(Side.FAR);
        Request old = c.heard(c.ticket(), "Where does it hurt?");
        Request again = c.setLanguage(Side.NEAR, DE);
        assertFalse("Turkish must not appear as German", c.translated(old, "Nereniz ağrıyor?"));
        assertEquals("injured/de", c.shown(Side.NEAR));
        assertEquals("nobody has to repeat it", "Where does it hurt?", again.text);
        assertEquals(EN, again.source);
        assertEquals(DE, again.target);
        assertTrue(c.translated(again, "Wo tut es weh?"));
        assertEquals("Wo tut es weh?", c.shown(Side.NEAR));

        c.listen(Side.FAR);
        Request first = c.heard(c.ticket(), "one");
        c.cancel();
        c.listen(Side.FAR);
        Request second = c.heard(c.ticket(), "two");
        assertFalse("the result of an earlier message", c.translated(first, "eins"));
        assertTrue(c.translated(second, "zwei"));
        assertEquals("zwei", c.shown(Side.NEAR));
    }

    @Test
    public void unknownLanguageKeepsTheFirstMessage() {
        Conversation c = between(TR, null);
        c.sendPhrase(Side.NEAR, "injured");
        assertEquals("injured/tr", c.shown(Side.NEAR));
        assertNull(c.shown(Side.FAR));
        assertNull(c.fill());
        assertFalse("nobody can speak an unknown language", c.listen(Side.FAR));
        c.setLanguage(Side.FAR, DE);
        assertEquals("injured/de", c.shown(Side.FAR));

        Conversation free = between(TR, null);
        assertNull("nothing to translate into yet", free.send(Side.NEAR, "Kolum ağrıyor."));
        assertEquals("Kolum ağrıyor.", free.shown(Side.NEAR));
        free.setLanguage(Side.FAR, EN);
        assertNull(free.shown(Side.FAR));
        Request r = free.fill();
        assertEquals("Kolum ağrıyor.", r.text);
        assertEquals(TR, r.source);
        assertEquals(EN, r.target);
        assertTrue(free.translated(r, "My arm hurts."));
        assertEquals("My arm hurts.", free.shown(Side.FAR));
    }

    @Test
    public void oneSideChoosesItsLanguageWhileTheOtherSpeaks() {
        Conversation c = between(TR, null);
        assertTrue(c.listen(Side.NEAR));
        long ticket = c.ticket();
        assertNull(c.setLanguage(Side.FAR, DE));
        assertTrue(c.isCurrent(ticket));
        assertEquals(DE, c.heard(ticket, "Kolum ağrıyor.").target);

        Conversation own = between(TR, EN);
        own.listen(Side.NEAR);
        long old = own.ticket();
        own.setLanguage(Side.NEAR, DE); // the microphone listens for the wrong language
        assertFalse(own.isCurrent(old));
        assertEquals(Work.NONE, own.work());
    }

    @Test
    public void wrongLanguageIsTranslatedAgainFromTheSource() {
        Conversation c = between(TR, EN);
        assertTrue(c.translated(c.send(Side.NEAR, "Kolum ağrıyor."), "My arm hurts."));
        c.setLanguage(Side.FAR, DE);
        assertNull("no English under the German label", c.shown(Side.FAR));
        Request r = c.fill();
        assertEquals("from the words that were said, not from the English", "Kolum ağrıyor.", r.text);
        assertTrue(c.translated(r, "Mein Arm tut weh."));
        c.setLanguage(Side.FAR, EN);
        assertEquals("made before", "My arm hurts.", c.shown(Side.FAR));

        // the speaker changes the language: the own words are translated too
        c.setLanguage(Side.NEAR, DE);
        assertEquals("Mein Arm tut weh.", c.shown(Side.NEAR));
        c.setLanguage(Side.NEAR, AR);
        r = c.fill();
        assertEquals("Kolum ağrıyor.", r.text);
        assertEquals("the words stay Turkish", TR, r.source);
    }

    @Test
    public void phraseThatALanguageLacksComesFromEnglish() {
        Conversation c = between(TR, AR);
        c.sendPhrase(Side.NEAR, "injured");
        assertEquals("injured/tr", c.shown(Side.NEAR));
        assertNull(c.shown(Side.FAR));
        Request r = c.fill();
        assertEquals("injured/en", r.text);
        assertEquals(EN, r.source);
        assertEquals(AR, r.target);
        assertNull("one at a time", c.fill());
    }

    @Test
    public void sameLanguageNeedsNoModel() {
        Conversation c = between(TR, TR);
        c.listen(Side.FAR);
        assertNull(c.heard(c.ticket(), "Nereniz ağrıyor?"));
        assertEquals("Nereniz ağrıyor?", c.shown(Side.NEAR));
        assertEquals(Side.FAR, c.message().from);
        assertEquals(Work.NONE, c.work());
    }

    @Test
    public void aSentenceThatCameBackAsItWasIsNotATranslation() {
        assertTrue(Conversation.isUntranslated("Elim kanıyor.", "Elim kanıyor."));
        assertTrue(Conversation.isUntranslated("Elim kanıyor", " Elim kanıyor. "));
        assertFalse(Conversation.isUntranslated("Elim kanıyor.", "Meine Hand blutet."));
        assertFalse(Conversation.isUntranslated("Hospital", "Hospital"));
        assertFalse(Conversation.isUntranslated("Ahmet Yılmaz", "Ahmet Yılmaz"));
        assertFalse(Conversation.isUntranslated("...", "..."));
    }

    /** Measured on a computer: these came back in the source language, reworded (benchmarks/README.md). */
    @Test
    public void aSentenceWrittenAgainInItsOwnLanguageIsNotATranslation() {
        Request es = new Request(1, "Se me cortó el dedo", AppLocale.byTag("es"), AppLocale.ENGLISH);
        assertTrue(Conversation.isUntranslated(es, "Me corté el dedo."));
        assertFalse(Conversation.isUntranslated(es, "My finger was cut off."));
        Request ar = new Request(1, "زوجتي حامل وبدأ المخاض", AppLocale.byTag("ar"), AppLocale.byTag("fr"));
        assertTrue(Conversation.isUntranslated(ar, "زوجتي حاملة وقد بدأت الولادة."));
        assertFalse(Conversation.isUntranslated(ar, "Ma femme est enceinte et les contractions ont commencé."));
        Request tr = new Request(1, "En yakın hastane nerede", AppLocale.byTag("tr"), AppLocale.ENGLISH);
        assertTrue(Conversation.isUntranslated(tr, "En yakın hastane nerede?"));
        assertFalse(Conversation.isUntranslated(tr, "Where is the nearest hospital?"));
        // a name or a word that is the same in both languages is not judged
        assertFalse(Conversation.isUntranslated(tr, "Hospital"));
    }
}
