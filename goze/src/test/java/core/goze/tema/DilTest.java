package core.goze.tema;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;

public class DilTest {
    @Test
    public void otuzDilHerYerdeAyni() {
        assertEquals(30, Dil.KODLAR.length);
        assertEquals(Dil.KODLAR.length, Dil.INGILIZCE.length);
        assertEquals(30, new HashSet<>(Arrays.asList(Dil.KODLAR)).size());
        assertTrue(Arrays.asList(Dil.KODLAR).containsAll(Arrays.asList(Dil.ARAYUZ)));
    }

    /** Android eski ya da farklı kod verebilir (Endonezce "in", Filipince "fil"). */
    @Test
    public void androidKodlari() {
        assertEquals("id", Dil.kod(new Locale("in")));
        assertEquals("tl", Dil.kod(new Locale("fil")));
        assertEquals("fil", Dil.etiket("tl"));
        for (String k : Dil.KODLAR) assertEquals(k, Dil.kod(Locale.forLanguageTag(Dil.etiket(k))));
    }
}
