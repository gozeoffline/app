package core.goze;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;

/**
 * The models Goze can download itself, from a fixed revision on Hugging Face (checked on 17 December 2026: sizes and
 * SHA-256 as listed by the Hugging Face API). Only addresses of Hugging Face over HTTPS are followed; the file is kept
 * only if its SHA-256 is that of the official file ({@link ModelStore}). No text of the user goes anywhere.
 */
final class ModelDownload {
    final String kind, name, repository, address, sha256;
    final long size;

    private ModelDownload(String kind, String name, String repository, String revision, long size, String sha256) {
        this.kind = kind;
        this.name = name;
        this.repository = repository;
        this.address = "https://huggingface.co/" + repository + "/resolve/" + revision + "/" + name;
        this.size = size;
        this.sha256 = sha256;
    }

    private static final ModelDownload[] ALL = {
            new ModelDownload(ModelStore.TRANSLATION, "Hy-MT3-1.8B-Q4_K_M.gguf", "tencent/Hy-MT3-1.8B-GGUF",
                    "02969629feae5b30a9c084179517a5de188f8862", 1348432160L,
                    "bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942"),
            new ModelDownload(ModelStore.CHAT, "gemma-4-E2B-it-Q4_0.gguf", "ggml-org/gemma-4-E2B-it-GGUF",
                    "2a8538c2e2d4687953a86c422c7c623cfd022880", 2841481184L,
                    "8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52"),
    };

    /** The recommended model of a kind (ModelStore.TRANSLATION or CHAT), or null. */
    static ModelDownload of(String kind) {
        for (ModelDownload d : ALL) if (d.kind.equals(kind)) return d;
        return null;
    }

    /** Hugging Face and its download servers (huggingface.co, hf.co and their subdomains). */
    static boolean allowedHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("huggingface.co") || h.endsWith(".huggingface.co") || h.equals("hf.co") || h.endsWith(".hf.co");
    }

    /** What a download reports while it runs. */
    interface Progress {
        boolean cancelled();

        void show(long received, double bytesPerSecond);
    }

    /**
     * One attempt: continues from the end of the part file until the file is complete, the connection fails
     * (IOException) or the download is cancelled. If the server sends the whole file (200), starts from the beginning.
     */
    void fetchInto(File part, Progress progress) throws IOException {
        long begin = part.length();
        HttpsURLConnection c = open(begin);
        try {
            int code = c.getResponseCode();
            boolean partial = code == 206;
            if (partial && !continues(c.getHeaderField("Content-Range"), begin, size)) {
                throw new IOException("unexpected range"); // i18n-ok: technical detail after a translated message
            }
            if (!partial && code != 200) throw new IOException("HTTP " + code); // i18n-ok: technical detail
            if (!partial && c.getContentLengthLong() != size) {
                throw new IOException("unexpected size " + c.getContentLengthLong()); // i18n-ok: technical detail
            }
            long received = partial ? begin : 0;
            long lastShown = 0, measuredAt = System.nanoTime(), measuredBytes = received;
            double speed = 0;
            try (InputStream g = new BufferedInputStream(c.getInputStream(), 1 << 16);
                 FileOutputStream f = new FileOutputStream(part, partial)) {
                byte[] t = new byte[1 << 16];
                int n;
                while (received < size && (n = g.read(t)) > 0) {
                    if (progress.cancelled()) return;
                    int kept = (int) Math.min(n, size - received);
                    f.write(t, 0, kept);
                    received += kept;
                    long now = System.nanoTime();
                    if (now - measuredAt > 1000000000L) {
                        double current = (received - measuredBytes) * 1e9 / (now - measuredAt);
                        speed = speed == 0 ? current : speed * 0.6 + current * 0.4;
                        measuredAt = now;
                        measuredBytes = received;
                    }
                    if (now - lastShown > 500000000L) {
                        lastShown = now;
                        progress.show(received, speed);
                    }
                }
            }
            if (received < size) throw new IOException("connection closed"); // i18n-ok: technical detail
        } finally {
            c.disconnect();
        }
    }

    /** Follows at most 5 redirects, only over HTTPS and only to Hugging Face. */
    private HttpsURLConnection open(long begin) throws IOException {
        URL u = new URL(address);
        for (int i = 0; i < 6; i++) {
            if (!"https".equals(u.getProtocol()) || !allowedHost(u.getHost())) {
                throw new IOException("unexpected address: " + u.getHost()); // i18n-ok: technical detail
            }
            HttpsURLConnection c = (HttpsURLConnection) u.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Accept-Encoding", "identity");
            if (begin > 0) c.setRequestProperty("Range", "bytes=" + begin + "-");
            int code = c.getResponseCode();
            if (code < 300 || code >= 400) return c;
            String to = c.getHeaderField("Location");
            c.disconnect();
            if (to == null) throw new IOException("HTTP " + code); // i18n-ok: technical detail
            u = new URL(u, to);
        }
        throw new IOException("too many redirects"); // i18n-ok: technical detail
    }

    /**
     * Whether a "Content-Range" answer continues the file where it stopped and has the expected size:
     * "bytes START-END/SIZE".
     */
    static boolean continues(String contentRange, long start, long size) {
        if (contentRange == null) return false;
        String r = contentRange.trim();
        return r.startsWith("bytes " + start + "-") && r.endsWith("/" + size);
    }
}
