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

public class NetworkRulesTest {
    @Test
    public void privateIpv4OnlyLocalNetworks() {
        for (String h : new String[]{"10.0.0.1", "172.16.0.1", "172.31.255.254", "192.168.43.1"}) {
            assertTrue(h, NetworkRules.privateIpv4(h));
        }
        for (String h : new String[]{null, "", "8.8.8.8", "172.15.0.1", "172.32.0.1", "192.169.1.1", "127.0.0.1",
                "10.0.0.256", "10.0.0", "10.0.0.1.5", "example.org", "010.0.0.1@evil"}) {
            assertFalse(String.valueOf(h), NetworkRules.privateIpv4(h));
        }
    }

    @Test
    public void localAddressRejectsTheInternet() throws Exception {
        for (String h : new String[]{"127.0.0.1", "192.168.1.5", "10.1.2.3", "169.254.1.1", "::1", "fe80::1",
                "fd12:3456::1"}) {
            assertTrue(h, NetworkRules.isLocalAddress(InetAddress.getByName(h)));
        }
        for (String h : new String[]{"8.8.8.8", "100.64.0.1", "2001:4860:4860::8888"}) {
            assertFalse(h, NetworkRules.isLocalAddress(InetAddress.getByName(h)));
        }
        assertFalse(NetworkRules.isLocalAddress(null));
    }

    @Test
    public void linesAreReadWithALimit() throws Exception {
        ByteArrayInputStream g = new ByteArrayInputStream("GET / HTTP/1.1\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals("GET / HTTP/1.1", NetworkRules.line(g));
        assertEquals("", NetworkRules.line(g));
        try {
            NetworkRules.line(g);
            fail("a closed connection must not look like an empty line");
        } catch (IOException expected) {
            // as expected
        }
        byte[] longLength = new byte[1 << 20];
        Arrays.fill(longLength, (byte) 'a');
        ByteArrayInputStream u = new ByteArrayInputStream(longLength);
        try {
            NetworkRules.line(u);
            fail("an endless line must be rejected");
        } catch (IOException expected) {
            assertTrue("must not read to the end of the line", u.available() > (1 << 20) - 10000);
        }
    }
}
