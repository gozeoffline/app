package core.goze.ask;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import core.goze.theme.AppLocale;

/** The note about the language of the answer: only when the language of the question is clear. */
public class AnswerLanguageTest {
    @Test
    public void clearLanguageGetsANote() {
        assertEquals("¿Cuántos días puede vivir una persona sin agua?\n\n(Answer in Spanish.)",
                AnswerLanguage.forModel("¿Cuántos días puede vivir una persona sin agua?", AppLocale.ENGLISH));
        assertEquals("كيف أوقف نزيفاً من الأنف؟\n\n(Answer in Arabic.)",
                AnswerLanguage.forModel("كيف أوقف نزيفاً من الأنف؟", AppLocale.ENGLISH));
    }

    @Test
    public void unclearLanguageStaysAsWritten() {
        assertEquals("ok", AnswerLanguage.forModel("ok", AppLocale.ENGLISH));
        assertEquals("112", AnswerLanguage.forModel("112", AppLocale.byTag("tr")));
        assertEquals("", AnswerLanguage.forModel("", AppLocale.ENGLISH));
    }
}
