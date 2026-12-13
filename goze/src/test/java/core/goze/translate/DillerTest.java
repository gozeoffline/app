package core.goze.translate;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Çeviri yönü: metin ana dildeyse öteki dile, değilse ana dile. */
public class DillerTest {
    @Test
    public void anaDilTahmini() {
        assertTrue(Diller.anaDilde("En yakın hastane nerede? Yardıma ihtiyacım var.", "tr"));
        assertFalse(Diller.anaDilde("Where is the nearest hospital?", "tr"));
        assertTrue(Diller.anaDilde("أين أقرب مستشفى؟", "ar"));
        assertFalse(Diller.anaDilde("Where is the nearest hospital?", "ar"));
        assertTrue(Diller.anaDilde("最寄りの病院はどこですか", "ja"));
        assertTrue(Diller.anaDilde("Где ближайшая больница?", "ru"));
    }
}
