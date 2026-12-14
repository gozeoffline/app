package core.goze.translate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import core.goze.theme.AppLocale;

/** The model is told what is found here: a wrong language does harm, "not clear" does not. */
public class LanguageGuessTest {
    private static final Pattern TEXT = Pattern.compile("\"([a-z]{2,3}(?:-[A-Za-z]+)?)\":\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    @Test
    public void shortSentences() {
        assertEquals("tr", LanguageGuess.of("Yol kapalı"));
        assertEquals("tr", LanguageGuess.of("KOLUM AĞRIYOR"));
        assertEquals("tr", LanguageGuess.of("İlaç"));
        assertEquals("en", LanguageGuess.of("Where is the nearest hospital?"));
        assertEquals("es", LanguageGuess.of("¿Dónde está la estación?"));
        assertEquals("ja", LanguageGuess.of("最寄りの病院はどこですか"));
        assertEquals("zh-Hans", LanguageGuess.of("最近的医院在哪里"));
        assertEquals("fa", LanguageGuess.of("نزدیک‌ترین بیمارستان کجاست؟"));
        assertEquals("ar", LanguageGuess.of("أين أقرب مستشفى؟"));
    }

    @Test
    public void saysNothingIfItIsNotClear() {
        assertNull(LanguageGuess.of(""));
        assertNull(LanguageGuess.of("112 + 7"));
        assertNull(LanguageGuess.of("OK"));
        assertNull(LanguageGuess.of("Paris"));
        assertNull("may be Japanese", LanguageGuess.of("東京"));
    }

    @Test
    public void languagesGozeDoesNotHave() {
        for (String text : new String[]{"Waar is het ziekenhuis?", "Var ligger sjukhuset? Jag behöver hjälp.",
                "Где е болницата? Имам нужда от помощ.", "Unde este spitalul? Am nevoie de ajutor.",
                "Hol van a kórház? Segítségre van szükségem.", "Kur ndodhet spitali? Kam nevojë për ndihmë.",
                "Xəstəxana haradadır? Mənə kömək lazımdır.", "Πού είναι το νοσοκομείο;"}) {
            for (String expected : new String[]{null, "tr", "en", "de", "ru"}) {
                assertNull(text, LanguageGuess.of(text, expected));
            }
        }
    }

    /** The emergency phrases in all languages: none is taken for another language, most are recognized. */
    @Test
    public void emergencyPhrases() throws Exception {
        String json = new String(Files.readAllBytes(
                Paths.get("../translate/src/main/assets/phrases/emergency.json")), StandardCharsets.UTF_8);
        int texts = 0;
        int found = 0;
        for (Matcher m = TEXT.matcher(json); m.find(); ) {
            String tag = m.group(1);
            String text = m.group(2);
            if (AppLocale.byTag(tag) == null || text.matches("[a-z_-]+")) continue; // "id" is also the key of a phrase
            texts++;
            String guess = LanguageGuess.of(text, tag);
            if (guess == null) continue;
            assertEquals(text, tag, guess);
            found++;
        }
        assertTrue(texts + " texts", texts > 1900);
        assertTrue(found + " of " + texts, found > 0.8 * texts);
    }

    @Test
    public void sourceIsNeverTheTarget() {
        AppLocale tr = AppLocale.byTag("tr");
        AppLocale es = AppLocale.byTag("es");
        assertEquals(tr, TranslationLanguages.source("Yol kapalı", es, tr));
        assertNull(TranslationLanguages.source("Yol kapalı", tr, es));
        assertNull(TranslationLanguages.source("Paris", es, tr));
    }
}
