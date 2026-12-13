package core.goze.ask;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Paket kimliği klasör adı, kart yolu dosya adı olur: klasör dışına çıkan hiçbir yazım geçmemeli. */
public class PaketKurallariTest {
    @Test
    public void kartYolu() {
        assertTrue(Paket.KART_DOSYASI.matcher("cards/first-aid_1.md").matches());
        for (String s : new String[]{"cards/../a.md", "../cards/a.md", "cards/a/b.md", "cards\\a.md", "/cards/a.md",
                "cards/a.txt", "cards/.md", "cards/a.md\n"}) {
            assertFalse(s, Paket.KART_DOSYASI.matcher(s).matches());
        }
    }

    @Test
    public void kimlik() {
        assertTrue(Paket.KIMLIK.matcher("org.example.first-aid").matches());
        for (String s : new String[]{"", "..", "a", "a..b", "a/b.c", "a.b/../c", "A.b", ".a.b", "a.b\\c"}) {
            assertFalse(s, Paket.KIMLIK.matcher(s).matches());
        }
    }
}
