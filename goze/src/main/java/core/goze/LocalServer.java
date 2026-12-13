package core.goze;

import android.content.Context;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.text.TextUtils;
import android.view.View;
import android.os.SystemClock;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;
import core.goze.theme.Theme;
import core.goze.theme.WebTheme;

/**
 * A small HTTP server that offers only the given files; interrupted downloads resume (Range). The root page shows the
 * installation steps in Goze's theme (WebTheme); the font files come from the app's assets.
 */
public class LocalServer {
    private final AssetManager assets;
    private final ServerSocket socket;
    private final String root;
    private final Map<String, File> files;
    private final ExecutorService pool = Executors.newFixedThreadPool(16);
    /** Limits on open connections and header lines per request: nobody on the network can fill the phone's memory. */
    private static final int MAX_CONNECTIONS = 64;
    private static final int MAX_HEADERS = 100;
    private final Set<Socket> open =
            Collections.newSetFromMap(new ConcurrentHashMap<Socket, Boolean>());

    /** For the page and the summary texts (in the app's language). */
    private final Context context;
    /** Language code → resources in that language (the Wi-Fi page is in the receiver's language). */
    private final Map<String, Context> pageContexts = new java.util.concurrent.ConcurrentHashMap<>();

    public LocalServer(Context c, int port, String code, Map<String, File> files) throws IOException {
        this.context = c.getApplicationContext();
        this.assets = c.getApplicationContext().getAssets();
        // HTTP without encryption on the local network is deliberate: no trusted certificate exists for a local IP
        // address, and SHA-256 protects the integrity.
        this.socket = new ServerSocket(port); // nosemgrep: java.lang.security.audit.crypto.unencrypted-socket.unencrypted-socket
        this.root = "/" + code + "/";
        this.files = files;
        new Thread(new Runnable() {
            @Override
            public void run() {
                listen();
            }
        }).start();
    }

    public void stop() {
        try {
            socket.close();
            for (Socket s : open) s.close();
        } catch (IOException ignored) {
            // we are closing
        }
        pool.shutdownNow();
    }

    private void listen() {
        while (!socket.isClosed()) {
            try {
                final Socket s = socket.accept();
                if (open.size() >= MAX_CONNECTIONS || !NetworkRules.accepts(s)) {
                    s.close();
                    continue;
                }
                open.add(s);
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        serve(s);
                    }
                });
            } catch (RejectedExecutionException e) {
                return; // stopped
            } catch (IOException e) {
                // One connection failed (for example, the receiver gave up meanwhile): the others must still get in.
                // The pause keeps a lasting error from using up the battery.
                SystemClock.sleep(50);
            }
        }
    }

    private void serve(Socket s) {
        try (Socket connection = s) {
            connection.setSoTimeout(15000);
            InputStream input = new BufferedInputStream(connection.getInputStream());
            String request = NetworkRules.line(input);
            String range = null;
            String languageHeader = "";
            String line;
            int lineCount = 0;
            while (!(line = NetworkRules.line(input)).isEmpty()) {
                if (++lineCount > MAX_HEADERS) return;
                if (line.regionMatches(true, 0, "Range:", 0, 6)) range = line.substring(6).trim();
                else if (line.regionMatches(true, 0, "Accept-Language:", 0,
                        16)) languageHeader = line.substring(16).trim();
            }
            String[] p = request.split(" ");
            if (p.length < 2) return;
            boolean headOnly = p[0].equals("HEAD");
            String ip = connection.getInetAddress().getHostAddress();
            OutputStream output = connection.getOutputStream();
            if (!headOnly && !p[0].equals("GET")) {
                title(output, "405 Method Not Allowed", "Content-Length: 0\r\n");
            } else if (p[1].equals(root)) {
                page(output, headOnly, pageContext(languageHeader));
            } else if (p[1].equals(root + "status")) {
                json(output, state(ip), headOnly);
            } else if (p[1].equals(root + "files")) {
                json(output, list("name", "size", "kind", ModelStore.TRANSLATION, ModelStore.CHAT), headOnly);
            } else if (p[1].equals(root + StoredNames.OLD_LIST)) {
                json(output, list(StoredNames.OLD_LIST_NAME, StoredNames.OLD_LIST_SIZE, StoredNames.OLD_LIST_KIND,
                        StoredNames.OLD_KIND_TRANSLATION, StoredNames.OLD_KIND_CHAT), headOnly);
            } else if (p[1].equals(root.substring(0, root.length() - 1))) {
                // the trailing slash is missing: redirect so that relative links work
                title(output, "301 Moved Permanently", "Location: " + root + "\r\nContent-Length: 0\r\n");
            } else if (p[1].startsWith(root + "fonts/")
                    && Arrays.asList(WebTheme.FONT_FILES).contains(p[1].substring(root.length() + 6))) {
                sendFontFile(output, p[1].substring(root.length()), headOnly);
            } else if (p[1].startsWith(root) && files.containsKey(p[1].substring(root.length()))) {
                String name = p[1].substring(root.length());
                file(output, ip, name, files.get(name), range, headOnly);
            } else {
                title(output, "404 Not Found", "Content-Length: 0\r\n");
            }
            output.flush();
        } catch (IOException ignored) {
            // the receiver closed the connection; the browser can ask for the rest
        } finally {
            open.remove(s);
        }
    }

    /**
     * The page is in the receiver's language: the first language in the browser's Accept-Language list that has an
     * interface translation, otherwise English. The screen of the sharing phone (summaryText) stays in its own
     * language.
     */
    private Context pageContext(String languageHeader) {
        AppLocale chosen = AppLocale.ENGLISH;
        for (String part : languageHeader.split(",")) {
            String tag = part.split(";")[0].trim();
            if (tag.isEmpty() || tag.equals("*")) continue;
            AppLocale known = AppLanguage.match(Locale.forLanguageTag(tag));
            if (known != null) {
                chosen = known;
                break;
            }
        }
        Context b = pageContexts.get(chosen.tag);
        if (b == null) {
            Configuration k = new Configuration(context.getResources().getConfiguration());
            k.setLocale(chosen.locale());
            b = context.createConfigurationContext(k);
            pageContexts.put(chosen.tag, b);
        }
        return b;
    }

    private static void title(OutputStream o, String state, String extra) throws IOException {
        o.write(("HTTP/1.1 " + state + "\r\n" + extra + "Connection: close\r\n\r\n").getBytes("ISO-8859-1"));
    }

    private void page(OutputStream o, boolean headOnly, Context yb) throws IOException {
        Locale language = yb.getResources().getConfiguration().getLocales().get(0);
        // numbers in the page's language, with the same digits as in the script (0-9)
        Locale number = new Locale.Builder().setLocale(language).setUnicodeLocaleKeyword("nu", "latn").build();
        StringBuilder app = new StringBuilder();
        StringBuilder models = new StringBuilder();
        for (Map.Entry<String, File> g : files.entrySet()) {
            String name = g.getKey();
            String size = size(g.getValue().length(), number);
            String kind = kind(name, g.getValue());
            if (kind.equals(APP)) {
                app.append(button("primary", name, yb.getString(R.string.web_download_app), null, size));
            } else {
                models.append(item(name, label(yb, kind), yb.getString(kind.equals(ModelStore.CHAT)
                        ? R.string.model_for_ask : R.string.model_for_translate),
                        size));
            }
        }
        boolean rtl = TextUtils.getLayoutDirectionFromLocale(language) == View.LAYOUT_DIRECTION_RTL;
        StringBuilder h = new StringBuilder("<!doctype html><html lang=" + language.toLanguageTag()
                + (rtl ? " dir=rtl" : "")
                + "><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>" + yb.getString(R.string.web_title) + "</title><style>")
                .append(WebTheme.css(Theme.Product.CORE, "fonts/")).append("</style></head><body><main>")
                .append("<div class=top>").append(WebTheme.EMBLEM_SVG).append("<span>Goze</span></div>")
                .append("<h1>").append(yb.getString(R.string.web_heading)).append("</h1>")
                .append("<p class=intro>").append(yb.getString(R.string.web_intro)).append("</p>")
                .append("<p class=warning id=disconnected hidden>").append(yb.getString(R.string.web_disconnected))
                        .append("</p>");
        int step = 1;
        if (app.length() > 0) {
            h.append("<section class=card id=app><div class=chip>").append(step++)
                    .append(" · ").append(yb.getString(R.string.share_app_label)).append("</div>")
                    .append(app)
                    .append("<p class=caption>").append(yb.getString(R.string.web_app_instructions))
                    .append("</p></section>");
        }
        if (models.length() > 0) {
            // Models are not offered to the browser: Goze downloads them itself and verifies the SHA-256
            // (ReceiveActivity).
            String code = root.substring(1, root.length() - 1);
            h.append("<section class=card><div class=chip>").append(step).append(" · ")
                    .append(yb.getString(R.string.web_models)).append("</div>")
                    .append("<a class='button primary' id=load href='#'><span class=name>")
                    .append(yb.getString(R.string.web_load_models)).append("</span></a>")
                    .append("<p class=caption>").append(yb.getString(R.string.web_code_instructions, code))
                    .append("</p>")
                    .append(models)
                    .append("<p class=caption>").append(yb.getString(R.string.web_models_description))
                    .append("</p></section>");
        }
        if (files.isEmpty()) {
            h.append("<section class=card><p class=caption>").append(yb.getString(R.string.web_no_files))
                    .append("</p></section>");
        }
        h.append("<footer>").append(yb.getString(R.string.web_footer));
        for (File f : files.values()) {
            ModelInfo b = f.getName().endsWith(".gguf") ? ModelInfo.read(f) : null;
            if (b == null || b.get("name").isEmpty()) continue;
            h.append(' ').append(yb.getString(f.getName().equals(ChatService.MODEL) ? R.string.model_chat
                    : R.string.model_translation)).append(": ").append(escape(b.get("name")));
            if (!b.get("license").isEmpty()) {
                h.append(", ").append(yb.getString(R.string.web_license, escape(b.get("license"))));
            }
            h.append('.');
        }
        h.append(' ').append(yb.getString(R.string.web_font_credit)).append("</footer></main><script>")
                .append(SCRIPT.replace("@DONE@", js(yb.getString(R.string.web_done)))
                        .replace("@MB_PER_S@", js(yb.getString(R.string.unit_mb_per_second)))
                        .replace("@MIN@", js(yb.getString(R.string.unit_minutes)))
                        .replace("@PAUSED@", js(yb.getString(R.string.transfer_paused)))
                        .replace("@DECIMAL@", js(String.valueOf(
                                java.text.DecimalFormatSymbols.getInstance(number)
                                .getDecimalSeparator()))))
                .append("</script></body></html>");
        byte[] body = h.toString().getBytes("UTF-8");
        title(o, "200 OK", "Content-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\n"
                + "Content-Length: " + body.length + "\r\n");
        if (!headOnly) o.write(body);
    }

    /** Download button with a progress bar below it (filled in by the page script). */
    private static String button(String kind, String name, String title, String sub, String size) {
        return "<a class='button " + kind + "' href='" + escape(name) + "' download><span class=name>" + title
                + (sub == null ? "" : "<span class=sub>" + sub + "</span>") + "</span><span class=size>"
                + size + "</span></a>" + progress(name);
    }

    /** A row without a link (a model that Goze downloads itself) and its progress. */
    private static String item(String name, String title, String sub, String size) {
        return "<div class=item><span class=name>" + title + "<span class=sub>" + sub + "</span></span>"
                + "<span class=size>" + size + "</span></div>" + progress(name);
    }

    private static String progress(String name) {
        return "<div class=progress data-name='" + escape(name) + "' hidden><div class=bar><i></i></div><span></span>"
                + "</div>";
    }

    /**
     * Page script: builds the "Load the models into Goze" link (intent://) and asks for the download state every
     * second. The state is kept on the server by the IP address of the receiver (a page cannot see downloads of the
     * browser).
     */
    private static final String SCRIPT = "(function(){"
            + "var u=location.href.split('#')[0],a=document.getElementById('load');"
            + "if(a)a.href='intent://receive?a='+encodeURIComponent(u)+'#Intent;scheme=goze;package=core.goze;"
            + "S.browser_fallback_url='+encodeURIComponent(u+'#app')+';end';"
            + "var pf=new Intl.NumberFormat(document.documentElement.lang+'-u-nu-latn',{style:'percent'});"
            + "function b(x){return x>=1e9?(x/1e9).toFixed(2).replace('.','@DECIMAL@')+' GB'"
            + ":Math.max(1,Math.round(x/1e6))+' MB'}"
            + "function g(){fetch('status',{cache:'no-store'}).then(function(r){return r.json()})"
            + ".then(function(j){document.getElementById('disconnected').hidden=true;var s=false;"
            + "j.forEach(function(d){var e=document.querySelector('[data-name=\"'+d.name+'\"]');if(!e)return;"
            + "e.hidden=false;var y=d.total?Math.floor(d.received*100/d.total):0,t;"
            + "if(d.received>=d.total)t='@DONE@ · '+b(d.total);"
            + "else{t=pf.format(y/100)+' · '+b(d.received)+' / '+b(d.total);"
            + "if(d.running&&d.speed>0)t+=' · '+(d.speed/1e6).toFixed(1).replace('.','@DECIMAL@')+' @MB_PER_S@ · ~'"
            + "+Math.max(1,Math.ceil((d.total-d.received)/d.speed/60))+' @MIN@';"
            + "else if(!d.running)t+=' · @PAUSED@';}"
            + "e.querySelector('i').style.width=y+'%';e.querySelector('span').textContent=t;"
            + "if(d.running)s=true});setTimeout(g,s?1000:3000)})"
            + ".catch(function(){document.getElementById('disconnected').hidden=false;setTimeout(g,5000)})}"
            + "g()})();";

    private static final String APP = "app";

    /** Kind of a shared file: APP, ModelStore.TRANSLATION or ModelStore.CHAT. */
    static String kind(String name, File f) {
        if (name.equals(ShareProvider.APK)) return APP;
        return f.getName().equals(ChatService.MODEL) ? ModelStore.CHAT : ModelStore.TRANSLATION;
    }

    static String label(Context c, String kind) {
        return c.getString(kind.equals(APP) ? R.string.share_app_label
                : kind.equals(ModelStore.CHAT) ? R.string.model_chat : R.string.model_translation);
    }

    private static void json(OutputStream o, String text, boolean headOnly) throws IOException {
        byte[] body = text.getBytes("UTF-8");
        title(o, "200 OK", "Content-Type: application/json; charset=utf-8\r\nCache-Control: no-store\r\n"
                + "Content-Length: " + body.length + "\r\n");
        if (!headOnly) o.write(body);
    }

    /**
     * The offered files: [{"name","size","kind"}]; with other field and kind names for the first versions of Goze.
     * Names are [A-Za-z0-9._-] (ModelInfo.originalName), so no escaping is needed.
     */
    private String list(String nameKey, String sizeKey, String kindKey, String translation, String chat) {
        StringBuilder j = new StringBuilder("[");
        for (Map.Entry<String, File> g : files.entrySet()) {
            if (j.length() > 1) j.append(',');
            String kind = kind(g.getKey(), g.getValue());
            if (kind.equals(ModelStore.TRANSLATION)) kind = translation;
            else if (kind.equals(ModelStore.CHAT)) kind = chat;
            j.append("{\"").append(nameKey).append("\":\"").append(g.getKey()).append("\",\"").append(sizeKey)
                    .append("\":").append(g.getValue().length()).append(",\"").append(kindKey).append("\":\"")
                    .append(kind).append("\"}");
        }
        return j.append(']').toString();
    }

    /** Transfers to this IP address: [{"name","received","total","running","speed"}]. */
    private String state(String ip) {
        StringBuilder j = new StringBuilder("[");
        for (Transfer a : transfers.values()) {
            if (!a.ip.equals(ip)) continue;
            if (j.length() > 1) j.append(',');
            j.append("{\"name\":\"").append(a.name).append("\",\"received\":").append(a.received())
                    .append(",\"total\":").append(a.total).append(",\"running\":").append(a.connection > 0)
                    .append(",\"speed\":").append(Math.round(a.speed())).append('}');
        }
        return j.append(']').toString();
    }

    /** For the sharing screen: one line per transfer ("192.168.43.20 · Translation model · 42% · 8.1 MB/s"). */
    public String summaryText() {
        StringBuilder s = new StringBuilder();
        Locale tr = Locale.getDefault();
        for (Transfer a : transfers.values()) {
            File f = files.get(a.name);
            if (f == null) continue;
            long received = a.received();
            if (s.length() > 0) s.append('\n');
            s.append(a.ip).append(" · ").append(label(context, kind(a.name, f))).append(" · ");
            if (received >= a.total) s.append(context.getString(R.string.transfer_done));
            else if (a.connection > 0) s.append(AppLanguage.percent(received, a.total))
                    .append(String.format(tr, " · %.1f ", a.speed() / 1e6))
                    .append(context.getString(R.string.unit_mb_per_second));
            else s.append(AppLanguage.percent(received, a.total)).append(" · ")
                    .append(context.getString(R.string.transfer_paused));
        }
        return s.toString();
    }

    /**
     * One receiver (IP address) getting one file. A download manager may ask for the file in parallel parts; the
     * received amount is the union of the ranges sent in this session. If the first request of the session starts in
     * the middle (resumed from an earlier sharing), the beginning counts as received.
     */
    private static final class Transfer {
        final String ip;
        final String name;
        final long total;
        final List<long[]> ranges = new ArrayList<>(); // [start, current end)
        volatile int connection;
        private long measuredAt = System.nanoTime();
        private long measuredBytes;
        private long sent;
        private volatile double speed; // bytes/s, exponential average

        Transfer(String ip, String name, long total) {
            this.ip = ip;
            this.name = name;
            this.total = total;
        }

        synchronized long[] begin(long start) {
            if (ranges.isEmpty() && start > 0) ranges.add(new long[]{0, start});
            long[] a = {start, start};
            ranges.add(a);
            connection++;
            return a;
        }

        synchronized void advance(long[] a, int n) {
            a[1] += n;
            sent += n;
            long now = System.nanoTime();
            if (now - measuredAt > 1000000000L) {
                double current = (sent - measuredBytes) * 1e9 / (now - measuredAt);
                speed = speed == 0 ? current : speed * 0.6 + current * 0.4;
                measuredAt = now;
                measuredBytes = sent;
            }
        }

        synchronized void finish() {
            connection--;
            if (connection == 0) speed = 0;
        }

        double speed() {
            return speed;
        }

        synchronized long received() {
            List<long[]> s = new ArrayList<>(ranges);
            Collections.sort(s, new java.util.Comparator<long[]>() {
                @Override
                public int compare(long[] x, long[] y) {
                    return Long.compare(x[0], y[0]);
                }
            });
            long totalReceived = 0, start = -1, last = -1;
            for (long[] a : s) {
                if (a[0] > last) {
                    totalReceived += last - start;
                    start = a[0];
                    last = a[1];
                } else {
                    last = Math.max(last, a[1]);
                }
            }
            totalReceived += last - start;
            return Math.min(total, totalReceived);
        }
    }

    private final Map<String, Transfer> transfers = new ConcurrentHashMap<>();

    /** For use inside a JavaScript string in single quotes. */
    private static String js(String s) {
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("<", "\\x3c");
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("'", "&#39;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String size(long b, Locale l) {
        return b >= 1000000000L ? String.format(l, "%.2f\u00A0GB", b / 1e9)
                : String.format(l, "%d\u00A0MB", Math.max(1, Math.round(b / 1e6)));
    }

    /** An Inter font file (theme/assets/fonts); downloaded once when the page opens, then cached by the browser. */
    private void sendFontFile(OutputStream o, String path, boolean headOnly) throws IOException {
        byte[] b;
        try (InputStream input = assets.open(path)) {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] part = new byte[65536];
            int n;
            while ((n = input.read(part)) > 0) buffer.write(part, 0, n);
            b = buffer.toByteArray();
        }
        title(o, "200 OK", "Content-Type: font/ttf\r\nCache-Control: max-age=86400\r\n"
                + "Content-Length: " + b.length + "\r\n");
        if (!headOnly) o.write(b);
    }

    private void file(OutputStream o, String ip, String name, File f, String range, boolean headOnly)
            throws IOException {
        long size = f.length();
        long start = 0;
        long last = size - 1;
        boolean partial = false;
        if (range != null && range.matches("bytes=\\d{1,18}-\\d{0,18}")) {
            String[] u = range.substring(6).split("-", -1);
            start = Long.parseLong(u[0]);
            if (!u[1].isEmpty()) last = Math.min(last, Long.parseLong(u[1]));
            if (start > last) {
                title(o, "416 Range Not Satisfiable",
                        "Content-Range: bytes */" + size + "\r\nContent-Length: 0\r\n");
                return;
            }
            partial = true;
        }
        String kind = name.endsWith(".apk")
                ? "application/vnd.android.package-archive" : "application/octet-stream";
        title(o, partial ? "206 Partial Content" : "200 OK",
                "Content-Type: " + kind + "\r\n"
                        + "Content-Disposition: attachment; filename=\"" + name + "\"\r\n"
                        + "Accept-Ranges: bytes\r\n"
                        + "ETag: \"" + size + "-" + f.lastModified() + "\"\r\n"
                        + "Content-Length: " + (last - start + 1) + "\r\n"
                        + (partial ? "Content-Range: bytes " + start + "-" + last + "/" + size + "\r\n" : ""));
        if (headOnly) return;
        String key = ip + "|" + name;
        Transfer a = transfers.get(key);
        if (a == null) {
            transfers.putIfAbsent(key, new Transfer(ip, name, size));
            a = transfers.get(key);
        }
        long[] rangeHeader = a.begin(start);
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            r.seek(start);
            byte[] buffer = new byte[65536];
            long remainder = last - start + 1;
            while (remainder > 0) {
                int n = r.read(buffer, 0, (int) Math.min(buffer.length, remainder));
                if (n < 0) break;
                o.write(buffer, 0, n);
                a.advance(rangeHeader, n);
                remainder -= n;
            }
        } finally {
            a.finish();
        }
    }
}
