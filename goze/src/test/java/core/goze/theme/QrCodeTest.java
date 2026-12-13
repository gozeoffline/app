package core.goze.theme;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.security.MessageDigest;

/**
 * The expected digests come from an independent encoder (Python "qrcode", level M, byte mode): SHA-256 of the rows as
 * 0/1.
 */
public class QrCodeTest {
    private static final String ADDRESS = "http://192.168.100.200:8765/123456/";
    private static final String[] EXPECTED = {"56bad96c30617ab7", "d38463c2f72c35f6", "d9f0b1fd7078fb49",
            "20b21a4a241587ae", "3be92924478c98b9", "819f7028dd7e1adb", "053f1dc694a57b7a", "23ac9a8d2fad006f"};

    @Test
    public void matchesAnIndependentEncoder() throws Exception {
        for (int mask = 0; mask < EXPECTED.length; mask++) {
            QrCode q = QrCode.encode(ADDRESS, mask);
            StringBuilder s = new StringBuilder();
            for (int y = 0; y < q.size; y++) for (int x = 0; x < q.size; x++) s.append(q.isDark(x, y) ? '1' : '0');
            StringBuilder h = new StringBuilder();
            byte[] b = MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes("US-ASCII"));
            for (int i = 0; i < 8; i++) h.append(String.format("%02x", b[i] & 0xff));
            assertEquals("mask " + mask, EXPECTED[mask], h.toString());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void tooLongTextIsRejected() {
        QrCode.encode(new String(new char[300]).replace('\0', 'a'));
    }
}
