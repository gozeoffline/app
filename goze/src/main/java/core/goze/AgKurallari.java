package core.goze;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;

/** Wi-Fi paylaşımının ağ sınırları: hangi adres kabul edilir, karşıdan en çok ne kadar okunur. */
final class AgKurallari {
    /** Mobil veri ve VPN arayüzleri: paylaşım bunlardan ne duyurulur ne sunulur. */
    static final String YEREL_OLMAYAN_AG = "(rmnet|ccmni|tun|ppp).*";
    private static final int AZAMI_SATIR = 8192;

    private AgKurallari() {
    }

    /** Noktalı yazılmış özel IPv4: 10/8, 172.16/12, 192.168/16. */
    static boolean ozelIpv4(String h) {
        if (h == null || !h.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] p = h.split("\\.");
        for (String x : p) if (Integer.parseInt(x) > 255) return false;
        int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
        return a == 10 || (a == 172 && b >= 16 && b <= 31) || (a == 192 && b == 168);
    }

    /** Aynı ağdan olabilecek adres: özel IPv4, bağlantı yerel, IPv6 ULA (fc00::/7) ya da telefonun kendisi. */
    static boolean yerelAdres(InetAddress a) {
        if (a == null) return false;
        if (a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()) return true;
        return a instanceof Inet6Address && (a.getAddress()[0] & 0xfe) == 0xfc;
    }

    /** Sunucu bütün arayüzleri dinler; mobil veriden ya da internetten gelen bağlantı burada elenir. */
    static boolean kabul(Socket s) {
        if (!yerelAdres(s.getInetAddress())) return false;
        try {
            NetworkInterface ag = NetworkInterface.getByInetAddress(s.getLocalAddress());
            return ag == null || !ag.getName().matches(YEREL_OLMAYAN_AG);
        } catch (SocketException e) {
            return true; // arayüz okunamadı; adres zaten yerel
        }
    }

    /** CRLF ile biten bir başlık satırı; uzun satır belleği doldurmasın diye sınırlı. */
    static String satir(InputStream g) throws IOException {
        StringBuilder s = new StringBuilder();
        int c;
        while ((c = g.read()) != -1 && c != '\n') {
            if (c != '\r') s.append((char) c);
            if (s.length() > AZAMI_SATIR) throw new IOException("header too long");
        }
        if (c == -1 && s.length() == 0) throw new IOException("connection closed");
        return s.toString();
    }
}
