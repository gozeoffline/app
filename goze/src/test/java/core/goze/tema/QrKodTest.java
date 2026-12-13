package core.goze.tema;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.security.MessageDigest;

/** Beklenen özetler bağımsız bir kodlayıcıdan (Python "qrcode", düzey M, bayt kipi): satır satır 0/1 dizisinin SHA-256'sı. */
public class QrKodTest {
    private static final String ADRES = "http://192.168.100.200:8765/123456/";
    private static final String[] BEKLENEN = {"56bad96c30617ab7", "d38463c2f72c35f6", "d9f0b1fd7078fb49",
            "20b21a4a241587ae", "3be92924478c98b9", "819f7028dd7e1adb", "053f1dc694a57b7a", "23ac9a8d2fad006f"};

    @Test
    public void bagimsizKodlayiciylaAyni() throws Exception {
        for (int maske = 0; maske < BEKLENEN.length; maske++) {
            QrKod q = QrKod.kodla(ADRES, maske);
            StringBuilder s = new StringBuilder();
            for (int y = 0; y < q.boyut; y++) for (int x = 0; x < q.boyut; x++) s.append(q.koyu(x, y) ? '1' : '0');
            StringBuilder h = new StringBuilder();
            byte[] b = MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes("US-ASCII"));
            for (int i = 0; i < 8; i++) h.append(String.format("%02x", b[i] & 0xff));
            assertEquals("maske " + maske, BEKLENEN[maske], h.toString());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void sigmayanMetinReddedilir() {
        QrKod.kodla(new String(new char[300]).replace('\0', 'a'));
    }
}
