package core.goze.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.Set;

public class AppLocaleTest {

    /** Test data: the scripts that CLDR gives on the phone for the locales used below (see LocaleCheckActivity). */
    private static final AppLocale.Scripts SCRIPTS = l -> {
        String tag = l.toLanguageTag();
        if (tag.equals("zh-TW") || tag.equals("zh-HK")) return "Hant";
        for (AppLocale a : AppLocale.ALL) if (a.language().equals(AppLocale.language(l))) return a.script;
        return "";
    };

    private static String match(String tag) {
        AppLocale l = AppLocale.match(Locale.forLanguageTag(tag), SCRIPTS);
        return l == null ? null : l.tag;
    }

    @Test
    public void registryIsValid() throws IllformedLocaleException {
        Set<String> tags = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (AppLocale l : AppLocale.ALL) {
            assertEquals(l.tag, new Locale.Builder().setLanguageTag(l.tag).build().toLanguageTag());
            assertTrue(l.tag, tags.add(l.tag));
            assertTrue(l.autonym, names.add(l.autonym));
            assertSame(l, AppLocale.byTag(l.tag));
            assertEquals(l.tag, match(l.tag));
        }
        assertEquals("en", AppLocale.ENGLISH.tag);
        assertEquals("Türkçe", AppLocale.byTag("tr").autonym);
    }

    @Test
    public void regionalVariantsMatchTheSameScriptOnly() {
        assertEquals("es", match("es-MX"));
        assertEquals("de", match("de-AT"));
        assertEquals("pt-BR", match("pt-PT"));
        assertEquals("zh-Hans", match("zh-CN"));
        assertEquals("zh-Hans", match("zh-Hans-SG"));
        assertNull(match("zh-TW"));
        assertNull(match("zh-Hant-HK"));
        assertNull(match("ku-Arab-IQ"));
        assertNull(match("fi-FI"));
        assertNull(match("und"));
    }

    /** Android may return an old or a more specific code. */
    @Test
    public void otherCodesOfTheSameLanguage() {
        assertEquals("id", match("in"));
        assertEquals("id", AppLocale.language(new Locale("in")));
        assertEquals("fil", match("tl"));
        assertEquals("ku", match("kmr"));
    }

    /** Keys that earlier versions wrote into preferences, phrase files and packages. */
    @Test
    public void oldKeysStillWork() {
        assertEquals("fil", AppLocale.byTag("tl").tag);
        assertEquals("zh-Hans", AppLocale.byTag("zh").tag);
        assertEquals("pt-BR", AppLocale.byTag("pt").tag);
        assertEquals("tl", AppLocale.byTag("fil").oldTag());
        assertNull(AppLocale.byTag("tr").oldTag());
        assertNull(AppLocale.byTag(""));
        assertNull(AppLocale.byTag(null));
    }

    @Test
    public void searchFindsNativeEnglishAndLocalizedNamesAndCodes() {
        AppLocale german = AppLocale.byTag("de");
        assertTrue(german.isFoundBy("deut", "Almanca"));
        assertTrue(german.isFoundBy("GERMAN", "Almanca"));
        assertTrue(german.isFoundBy("almanca", "Almanca"));
        assertTrue(german.isFoundBy("de", "Almanca"));
        assertFalse(german.isFoundBy("fran", "Almanca"));
        assertTrue(AppLocale.byTag("tr").isFoundBy("turkce", "Turkish"));
        assertTrue(AppLocale.byTag("vi").isFoundBy("tieng viet", "Vietnamese"));
        assertTrue(AppLocale.byTag("ar").isFoundBy("العرب", "Arabic"));
        assertTrue(AppLocale.byTag("fa").isFoundBy("فارسي", "Persian")); // Arabic keyboard
        assertTrue(AppLocale.byTag("ja").isFoundBy("日本", "Japanese"));
    }

    /** The result must not depend on the phone's language: in Turkish, "I" and "i" are different letters. */
    @Test
    public void turkishPhoneComparesCodesCorrectly() {
        Locale before = Locale.getDefault();
        Locale.setDefault(new Locale("tr", "TR"));
        try {
            assertEquals("id", AppLocale.byTag("ID").tag);
            assertTrue(AppLocale.byTag("it").isFoundBy("ITALIAN", "İtalyanca"));
            assertTrue(AppLocale.byTag("it").isFoundBy("italyanca", "İtalyanca"));
            assertEquals(Texts.searchKey("ISI"), Texts.searchKey("ısı"));
        } finally {
            Locale.setDefault(before);
        }
    }
}
