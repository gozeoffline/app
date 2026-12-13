package core.goze.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;

public class AppLanguageTest {
    @Test
    public void thirtyLanguagesMatchEverywhere() {
        assertEquals(30, AppLanguage.CODES.length);
        assertEquals(AppLanguage.CODES.length, AppLanguage.ENGLISH.length);
        assertEquals(30, new HashSet<>(Arrays.asList(AppLanguage.CODES)).size());
        assertTrue(Arrays.asList(AppLanguage.CODES).containsAll(Arrays.asList(AppLanguage.UI)));
    }

    /** Android may return an old or different code (Indonesian "in", Filipino "fil"). */
    @Test
    public void androidCodes() {
        assertEquals("id", AppLanguage.code(new Locale("in")));
        assertEquals("tl", AppLanguage.code(new Locale("fil")));
        assertEquals("fil", AppLanguage.label("tl"));
        for (String k : AppLanguage.CODES) assertEquals(k, AppLanguage.code(Locale.forLanguageTag(AppLanguage.label(k))));
    }
}
