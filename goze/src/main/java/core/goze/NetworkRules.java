package core.goze;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;

/** Network limits of Wi-Fi sharing: which addresses are accepted and how much is read from the other side. */
final class NetworkRules {
    /** Mobile data and VPN interfaces: sharing is neither announced nor offered on them. */
    static final String NON_LOCAL_INTERFACE = "(rmnet|ccmni|tun|ppp).*";
    private static final int MAX_LINE = 8192;

    private NetworkRules() {
    }

    /** A private IPv4 address in dotted form: 10/8, 172.16/12, 192.168/16. */
    static boolean privateIpv4(String h) {
        if (h == null || !h.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] p = h.split("\\.");
        for (String x : p) if (Integer.parseInt(x) > 255) return false;
        int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
        return a == 10 || (a == 172 && b >= 16 && b <= 31) || (a == 192 && b == 168);
    }

    /**
     * An address that can be on the same network: private IPv4, link-local, IPv6 ULA (fc00::/7) or the phone itself.
     */
    static boolean isLocalAddress(InetAddress a) {
        if (a == null) return false;
        if (a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()) return true;
        return a instanceof Inet6Address && (a.getAddress()[0] & 0xfe) == 0xfc;
    }

    /** The server listens on all interfaces; connections from mobile data or the internet are dropped here. */
    static boolean accepts(Socket s) {
        if (!isLocalAddress(s.getInetAddress())) return false;
        try {
            NetworkInterface network = NetworkInterface.getByInetAddress(s.getLocalAddress());
            return network == null || !network.getName().matches(NON_LOCAL_INTERFACE);
        } catch (SocketException e) {
            return true; // the interface could not be read; the address is local anyway
        }
    }

    /** One header line ending in CRLF; limited so that a long line cannot fill the memory. */
    static String line(InputStream g) throws IOException {
        StringBuilder s = new StringBuilder();
        int c;
        while ((c = g.read()) != -1 && c != '\n') {
            if (c != '\r') s.append((char) c);
            if (s.length() > MAX_LINE) throw new IOException("header too long");
        }
        if (c == -1 && s.length() == 0) throw new IOException("connection closed");
        return s.toString();
    }
}
