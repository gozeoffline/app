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

/**
 * The Wi-Fi sharing server with real connections (no phone needed; the page itself needs Android resources and is not
 * tested here).
 */
public class LocalServerTest {
    private static final String CODE = "123456";

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();
    private LocalServer server;
    private int port;
    private byte[] content;

    @Before
    public void start() throws Exception {
        content = new byte[200000];
        for (int i = 0; i < content.length; i++) content[i] = (byte) (i * 31);
        File f = folder.newFile("model.gguf");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(content);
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
        server = new LocalServer(c, port, CODE, Collections.singletonMap("model.gguf", f));
    }

    @After
    public void stop() {
        server.stop();
    }

    /** On a slow computer the system refuses connections while 50 wait to be accepted: then later again. */
    private Socket connect() throws IOException {
        for (int attempt = 0; ; attempt++) {
            try {
                Socket s = new Socket(InetAddress.getLoopbackAddress(), port);
                s.setSoTimeout(10000);
                return s;
            } catch (java.net.ConnectException e) {
                if (attempt == 50) throw e;
                pause(100);
            }
        }
    }

    private static void pause(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** How many of the connections the server has closed. */
    private static int closedBy(List<Socket> open) throws IOException {
        int cut = 0;
        for (Socket s : open) {
            s.setSoTimeout(5);
            try {
                if (s.getInputStream().read() == -1) cut++;
            } catch (java.net.SocketTimeoutException e) {
                // stays open
            } catch (java.net.SocketException e) {
                cut++;
            }
        }
        return cut;
    }

    private static byte[] read(Socket s) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        InputStream g = s.getInputStream();
        byte[] t = new byte[8192];
        try {
            for (int n; (n = g.read(t)) > 0; ) b.write(t, 0, n);
        } catch (java.net.SocketException e) {
            // the server closed the connection without reading (RST)
        }
        return b.toByteArray();
    }

    /** {headers, body} */
    private byte[][] requestAnswer(String request) throws IOException {
        try (Socket s = connect()) {
            s.getOutputStream().write((request + "\r\n\r\n").getBytes("ISO-8859-1"));
            byte[] y = read(s);
            int i = new String(y, "ISO-8859-1").indexOf("\r\n\r\n");
            assertTrue("no answer: " + request, i > 0);
            return new byte[][]{Arrays.copyOf(y, i), Arrays.copyOfRange(y, i + 4, y.length)};
        }
    }

    private String statusLine(String request) throws IOException {
        return new String(requestAnswer(request)[0], "ISO-8859-1").split("\r\n")[0];
    }

    @Test
    public void fileAndResume() throws Exception {
        byte[][] full = requestAnswer("GET /" + CODE + "/model.gguf HTTP/1.1\r\nHost: x");
        assertTrue(new String(full[0]).startsWith("HTTP/1.1 200"));
        assertArrayEquals(content, full[1]);
        byte[][] remainder = requestAnswer("GET /" + CODE + "/model.gguf HTTP/1.1\r\nRange: bytes=150000-");
        assertTrue(new String(remainder[0]).startsWith("HTTP/1.1 206"));
        assertArrayEquals(Arrays.copyOfRange(content, 150000, content.length), remainder[1]);
        assertEquals("HTTP/1.1 416 Range Not Satisfiable",
                statusLine("GET /" + CODE + "/model.gguf HTTP/1.1\r\nRange: bytes=999999-"));
    }

    @Test
    public void listAndStatus() throws Exception {
        assertEquals("[{\"name\":\"model.gguf\",\"size\":200000,\"kind\":\"translation\"}]",
                new String(requestAnswer("GET /" + CODE + "/files HTTP/1.1")[1], "UTF-8"));
        // the first versions of Goze ask for another address and read other names
        assertEquals("[{\"ad\":\"model.gguf\",\"boyut\":200000,\"tur\":\"ceviri\"}]",
                new String(requestAnswer("GET /" + CODE + "/" + StoredNames.OLD_LIST + " HTTP/1.1")[1], "UTF-8"));
        requestAnswer("GET /" + CODE + "/model.gguf HTTP/1.1");
        assertTrue(new String(requestAnswer("GET /" + CODE + "/status HTTP/1.1")[1],
                "UTF-8").contains("\"received\":200000"));
    }

    @Test
    public void wrongCodeAndPathAreRejected() throws Exception {
        for (String path : new String[]{"/", "/654321/", "/654321/model.gguf", "/model.gguf", "/" + CODE
                + "/../model.gguf",
                "/" + CODE + "/missing", "/" + CODE + "/fonts/../../x"}) {
            assertEquals(path, "HTTP/1.1 404 Not Found", statusLine("GET " + path + " HTTP/1.1"));
        }
        assertEquals("HTTP/1.1 405 Method Not Allowed", statusLine("POST /" + CODE + "/ HTTP/1.1"));
    }

    @Test
    public void tooManyHeadersAreCutAndServerSurvives() throws Exception {
        byte[] longLength = new byte[1 << 16];
        Arrays.fill(longLength, (byte) 'a');
        try (Socket s = connect()) {
            try {
                for (int i = 0; i < 200; i++) s.getOutputStream().write(longLength); // no line end
            } catch (IOException e) {
                // closed by the server: as expected
            }
            assertEquals(0, read(s).length);
        }
        StringBuilder many = new StringBuilder("GET /" + CODE + "/files HTTP/1.1");
        for (int i = 0; i < 500; i++) many.append("\r\nX-").append(i).append(": 1");
        try (Socket s = connect()) {
            s.getOutputStream().write((many + "\r\n\r\n").getBytes("ISO-8859-1"));
            assertEquals(0, read(s).length);
        } catch (java.net.SocketException e) {
            // closed while writing: as expected
        }
        assertEquals("HTTP/1.1 200 OK", statusLine("GET /" + CODE + "/files HTTP/1.1"));
    }

    @Test
    public void connectionCountIsLimited() throws Exception {
        List<Socket> open = new ArrayList<>();
        try {
            for (int i = 0; i < 100; i++) open.add(connect());
            int cut = 0;
            for (int i = 0; i < 50 && cut < 100 - 64; i++) { // until the server has seen all of them
                pause(200);
                cut = closedBy(open);
            }
            assertEquals(100 - 64, cut);
        } finally {
            for (Socket s : open) s.close();
        }
        pause(500);
        assertEquals("closed connections must free their places", "HTTP/1.1 200 OK",
                statusLine("GET /" + CODE + "/files HTTP/1.1"));
    }
}
