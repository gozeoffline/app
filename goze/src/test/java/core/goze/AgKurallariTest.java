package core.goze;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class AgKurallariTest {
    @Test
    public void ozelIpv4YalnizYerelAglar() {
        for (String h : new String[]{"10.0.0.1", "172.16.0.1", "172.31.255.254", "192.168.43.1"}) {
            assertTrue(h, AgKurallari.ozelIpv4(h));
        }
        for (String h : new String[]{null, "", "8.8.8.8", "172.15.0.1", "172.32.0.1", "192.169.1.1", "127.0.0.1",
                "10.0.0.256", "10.0.0", "10.0.0.1.5", "example.org", "010.0.0.1@evil"}) {
            assertFalse(String.valueOf(h), AgKurallari.ozelIpv4(h));
        }
    }

    @Test
    public void yerelAdresInternetiEler() throws Exception {
        for (String h : new String[]{"127.0.0.1", "192.168.1.5", "10.1.2.3", "169.254.1.1", "::1", "fe80::1",
                "fd12:3456::1"}) {
            assertTrue(h, AgKurallari.yerelAdres(InetAddress.getByName(h)));
        }
        for (String h : new String[]{"8.8.8.8", "100.64.0.1", "2001:4860:4860::8888"}) {
            assertFalse(h, AgKurallari.yerelAdres(InetAddress.getByName(h)));
        }
        assertFalse(AgKurallari.yerelAdres(null));
    }

    @Test
    public void satirlarSinirliOkunur() throws Exception {
        ByteArrayInputStream g = new ByteArrayInputStream("GET / HTTP/1.1\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals("GET / HTTP/1.1", AgKurallari.satir(g));
        assertEquals("", AgKurallari.satir(g));
        try {
            AgKurallari.satir(g);
            fail("kapanan bağlantı boş satır sanılmamalı");
        } catch (IOException beklenen) {
            // doğru
        }
        byte[] uzun = new byte[1 << 20];
        Arrays.fill(uzun, (byte) 'a');
        ByteArrayInputStream u = new ByteArrayInputStream(uzun);
        try {
            AgKurallari.satir(u);
            fail("sonsuz satır reddedilmeli");
        } catch (IOException beklenen) {
            assertTrue("satır sonuna kadar okumamalı", u.available() > (1 << 20) - 10000);
        }
    }
}
