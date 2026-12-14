package core.goze;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LlamaEngineTest {
    private static final String REST = " into German. Note that you should only output the translated result without any"
            + " additional explanation:\n\nKolum ağrıyor.";

    /** Other apps get the translations they always got. */
    @Test
    public void promptWithoutSourceLanguageIsUnchanged() {
        assertEquals("Translate the following text" + REST, LlamaEngine.prompt("Kolum ağrıyor.", null, "German"));
    }

    @Test
    public void promptNamesTheSourceLanguage() {
        assertEquals("Translate the following text from Turkish" + REST,
                LlamaEngine.prompt("Kolum ağrıyor.", "Turkish", "German"));
    }
}
