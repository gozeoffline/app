package core.goze.ask;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The package id becomes a folder name and the card path a file name: nothing that leaves the folder may pass. */
public class PackageRulesTest {
    @Test
    public void cardPath() {
        assertTrue(AskPackage.CARD_FILE.matcher("cards/first-aid_1.md").matches());
        for (String s : new String[]{"cards/../a.md", "../cards/a.md", "cards/a/b.md", "cards\\a.md", "/cards/a.md",
                "cards/a.txt", "cards/.md", "cards/a.md\n"}) {
            assertFalse(s, AskPackage.CARD_FILE.matcher(s).matches());
        }
    }

    @Test
    public void id() {
        assertTrue(AskPackage.ID.matcher("org.example.first-aid").matches());
        for (String s : new String[]{"", "..", "a", "a..b", "a/b.c", "a.b/../c", "A.b", ".a.b", "a.b\\c"}) {
            assertFalse(s, AskPackage.ID.matcher(s).matches());
        }
    }
}
