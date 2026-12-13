package core.goze;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.ContextWrapper;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Wi-Fi paylaşım sunucusu gerçek bağlantılarla (telefon gerekmez; sayfanın kendisi Android kaynağı ister, sınanmaz). */
public class YerelSunucuTest {
    private static final String KOD = "123456";

    @Rule
    public final TemporaryFolder klasor = new TemporaryFolder();
    private YerelSunucu sunucu;
    private int port;
    private byte[] icerik;

    @Before
    public void baslat() throws Exception {
        icerik = new byte[200000];
        for (int i = 0; i < icerik.length; i++) icerik[i] = (byte) (i * 31);
        File f = klasor.newFile("model.gguf");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(icerik);
        }
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        Context c = new ContextWrapper(null) {
            @Override
            public Context getApplicationContext() {
                return this;
            }
        };
        sunucu = new YerelSunucu(c, port, KOD, Collections.singletonMap("model.gguf", f));
    }

    @After
    public void durdur() {
        sunucu.durdur();
    }

    private Socket baglan() throws IOException {
        Socket s = new Socket(InetAddress.getLoopbackAddress(), port);
        s.setSoTimeout(10000);
        return s;
    }

    private static byte[] oku(Socket s) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        InputStream g = s.getInputStream();
        byte[] t = new byte[8192];
        try {
            for (int n; (n = g.read(t)) > 0; ) b.write(t, 0, n);
        } catch (java.net.SocketException e) {
            // sunucu bağlantıyı okumadan kesti (RST)
        }
        return b.toByteArray();
    }

    /** {başlık, gövde} */
    private byte[][] iste(String istek) throws IOException {
        try (Socket s = baglan()) {
            s.getOutputStream().write((istek + "\r\n\r\n").getBytes("ISO-8859-1"));
            byte[] y = oku(s);
            int i = new String(y, "ISO-8859-1").indexOf("\r\n\r\n");
            assertTrue("yanıt yok: " + istek, i > 0);
            return new byte[][]{Arrays.copyOf(y, i), Arrays.copyOfRange(y, i + 4, y.length)};
        }
    }

    private String durumSatiri(String istek) throws IOException {
        return new String(iste(istek)[0], "ISO-8859-1").split("\r\n")[0];
    }

    @Test
    public void dosyaVeKaldigiYerdenDevam() throws Exception {
        byte[][] tam = iste("GET /" + KOD + "/model.gguf HTTP/1.1\r\nHost: x");
        assertTrue(new String(tam[0]).startsWith("HTTP/1.1 200"));
        assertArrayEquals(icerik, tam[1]);
        byte[][] kalan = iste("GET /" + KOD + "/model.gguf HTTP/1.1\r\nRange: bytes=150000-");
        assertTrue(new String(kalan[0]).startsWith("HTTP/1.1 206"));
        assertArrayEquals(Arrays.copyOfRange(icerik, 150000, icerik.length), kalan[1]);
        assertEquals("HTTP/1.1 416 Range Not Satisfiable",
                durumSatiri("GET /" + KOD + "/model.gguf HTTP/1.1\r\nRange: bytes=999999-"));
    }

    @Test
    public void listeVeDurum() throws Exception {
        assertEquals("[{\"ad\":\"model.gguf\",\"boyut\":200000,\"tur\":\"ceviri\"}]",
                new String(iste("GET /" + KOD + "/liste HTTP/1.1")[1], "UTF-8"));
        iste("GET /" + KOD + "/model.gguf HTTP/1.1");
        assertTrue(new String(iste("GET /" + KOD + "/durum HTTP/1.1")[1], "UTF-8").contains("\"alinan\":200000"));
    }

    @Test
    public void yanlisKodVeYolReddedilir() throws Exception {
        for (String yol : new String[]{"/", "/654321/", "/654321/model.gguf", "/model.gguf", "/" + KOD + "/../model.gguf",
                "/" + KOD + "/yok", "/" + KOD + "/yazi/../../x"}) {
            assertEquals(yol, "HTTP/1.1 404 Not Found", durumSatiri("GET " + yol + " HTTP/1.1"));
        }
        assertEquals("HTTP/1.1 405 Method Not Allowed", durumSatiri("POST /" + KOD + "/ HTTP/1.1"));
    }

    @Test
    public void asiriBaslikKesilirSunucuCalisir() throws Exception {
        byte[] uzun = new byte[1 << 16];
        Arrays.fill(uzun, (byte) 'a');
        try (Socket s = baglan()) {
            try {
                for (int i = 0; i < 200; i++) s.getOutputStream().write(uzun); // satır sonu yok
            } catch (IOException e) {
                // sunucu kesti: doğru
            }
            assertEquals(0, oku(s).length);
        }
        StringBuilder cok = new StringBuilder("GET /" + KOD + "/liste HTTP/1.1");
        for (int i = 0; i < 500; i++) cok.append("\r\nX-").append(i).append(": 1");
        try (Socket s = baglan()) {
            s.getOutputStream().write((cok + "\r\n\r\n").getBytes("ISO-8859-1"));
            assertEquals(0, oku(s).length);
        } catch (java.net.SocketException e) {
            // yazarken kesildi: doğru
        }
        assertEquals("HTTP/1.1 200 OK", durumSatiri("GET /" + KOD + "/liste HTTP/1.1"));
    }

    @Test
    public void baglantiSayisiSinirli() throws Exception {
        List<Socket> acik = new ArrayList<>();
        try {
            for (int i = 0; i < 100; i++) {
                acik.add(baglan());
                Thread.sleep(20); // sistemin bağlantı kuyruğu (50) dolmasın; ölçülen sunucunun kendi sınırı
            }
            Thread.sleep(500);
            int kesilen = 0;
            for (Socket s : acik) {
                s.setSoTimeout(50);
                try {
                    if (s.getInputStream().read() == -1) kesilen++;
                } catch (java.net.SocketTimeoutException e) {
                    // açık duruyor
                } catch (java.net.SocketException e) {
                    kesilen++;
                }
            }
            assertEquals(100 - 64, kesilen);
        } finally {
            for (Socket s : acik) s.close();
        }
        Thread.sleep(500);
        assertEquals("kapananların yeri boşalmalı", "HTTP/1.1 200 OK", durumSatiri("GET /" + KOD + "/liste HTTP/1.1"));
    }
}
