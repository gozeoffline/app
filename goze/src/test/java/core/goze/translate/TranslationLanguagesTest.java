package core.goze.translate;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Direction of translation: text in the home language goes to the other language, anything else to the home language.
 */
public class TranslationLanguagesTest {
    @Test
    public void homeLanguageGuess() {
        assertTrue(TranslationLanguages.isInHomeLanguage("En yakın hastane nerede? Yardıma ihtiyacım var.", "tr"));
        assertFalse(TranslationLanguages.isInHomeLanguage("Where is the nearest hospital?", "tr"));
        assertTrue(TranslationLanguages.isInHomeLanguage("أين أقرب مستشفى؟", "ar"));
        assertFalse(TranslationLanguages.isInHomeLanguage("Where is the nearest hospital?", "ar"));
        assertTrue(TranslationLanguages.isInHomeLanguage("最寄りの病院はどこですか", "ja"));
        assertTrue(TranslationLanguages.isInHomeLanguage("Где ближайшая больница?", "ru"));
    }
}
