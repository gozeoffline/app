package core.goze.theme;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TextsTest {
    @Test
    public void cutsBetweenCharactersOnly() {
        assertEquals("short", Texts.start("short", 10));
        assertEquals("ab", Texts.start("abc", 2));
        assertEquals("a", Texts.start("a😀b", 2)); // emoji of two units
        assertEquals("a😀", Texts.start("a😀b", 3));
        assertEquals("é", Texts.start("éé", 3)); // letter + accent
        assertEquals("😀", Texts.start("😀", 2));
    }

    @Test
    public void searchIgnoresCaseAndAccentsButNotVowelSigns() {
        assertEquals("espanol", Texts.searchKey(" Español "));
        assertEquals("i", Texts.searchKey("İ"));
        assertEquals(Texts.searchKey("हिन्दी"), Texts.searchKey("हिन्दी "));
        assertEquals(false, Texts.searchKey("हिन्दी").equals(Texts.searchKey("हन्द")));
    }
}
