package core.goze;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import core.goze.theme.AppLanguage;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * Goze itself gets the models from the Wi-Fi sharing of a nearby phone: through "Load the models into Goze" on the
 * sharing page (goze://receive?a=http://IP:PORT/CODE/) or Models and sharing → Get from a nearby phone (the user types
 * the code and the sharing phone is searched for on the local network). Connects only to private network addresses. An
 * interrupted download resumes ({@link StoredNames#DOWNLOADS_FOLDER}/*.part). At the end the SHA-256 is compared with
 * the known official files; a file that does not match is deleted. Where the file goes (translation/chat) is decided by
 * the kind listed for its digest, not by what the server says.
 */
public class ReceiveActivity extends Activity {
    private static final int MAX_ATTEMPTS = 8;
    private static final long RESERVE = 300L * 1000 * 1000; // free space that must remain on the disk
    static final Set<String> ACTIVE = new HashSet<>(); // two screens must not download the same file (also DownloadActivity)

    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private LinearLayout root;
    private TextView info;
    private Button stopButton;
    private String host;
    private int port = 8765;
    private String rootPath;
    private volatile boolean cancelled;
    private int pending;
    private EditText codeInput;
    private Button findButton;
    /** The code of the last sharing link that opened this screen, offered when the code is asked for. */
    private static String lastCode;

    private static final class Row {
        String name;
        String kind;
        long size;
        TextView state;
        Button button;
        volatile boolean installed;
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.activity(this);
        super.onCreate(state);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, Theme.L), Ui.dp(this, Theme.S), Ui.dp(this, Theme.L),
                Ui.dp(this, Theme.X3));
        info = Ui.label(this, Theme.Style.BODY);
        add(info, Theme.L);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(new Ui.TopBar(this, getString(R.string.receive_title)).view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);

        if (getIntent().getData() == null) {
            askForCode(lastCode);
            return;
        }
        if (!parse(getIntent().getData())) {
            info.setText(R.string.receive_invalid_link);
            return;
        }
        info.setText(getString(R.string.receive_loading_list, host));
        work.execute(new Runnable() {
            @Override
            public void run() {
                fetchList();
            }
        });
    }

    private void add(View v, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, topMargin);
        root.addView(v, p);
    }

    /**
     * Accepts only http, private IPv4 (10/8, 172.16/12, 192.168/16), port 1024 or higher and a path with a 6-digit
     * code.
     */
    private boolean parse(Uri data) {
        if (data == null || !"goze".equals(data.getScheme()) || !"receive".equals(data.getHost())) return false;
        String a = data.getQueryParameter("a");
        if (a == null) return false;
        Uri u = Uri.parse(a);
        String h = u.getHost();
        if (!"http".equals(u.getScheme()) || !NetworkRules.privateIpv4(h)) return false;
        String path = u.getPath();
        if (u.getPort() < 1024 || path == null || !path.matches("/\\d{6}/")) return false;
        host = h;
        port = u.getPort();
        rootPath = path;
        lastCode = path.substring(1, 7);
        return true;
    }

    // ---------------------------------------------------------------- finding by code

    /**
     * Opened without a link (Models and sharing → Get from a nearby phone), or the address of the link is not reached:
     * asks for the code and searches the network. The code of a sharing link, if known, is already written in the field
     * and can be changed.
     */
    private void askForCode(String code) {
        info.setText(R.string.receive_code_description);
        final EditText input = Ui.input(this, getString(R.string.receive_code_hint));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (code != null) input.setText(code);
        add(input, Theme.L);
        final Button find = Ui.button(this, Ui.Kind.PRIMARY, getString(R.string.receive_find));
        add(find, Theme.S);
        codeInput = input;
        findButton = find;
        find.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String code = input.getText().toString().trim();
                if (!code.matches("\\d{6}")) {
                    info.setText(R.string.receive_code_length);
                    return;
                }
                find.setEnabled(false);
                info.setText(R.string.receive_searching);
                work.execute(new Runnable() {
                    @Override
                    public void run() {
                        final boolean found = search("/" + code + "/");
                        ui(new Runnable() {
                            @Override
                            public void run() {
                                if (found) {
                                    lastCode = code;
                                    input.setVisibility(View.GONE);
                                    find.setVisibility(View.GONE);
                                } else {
                                    find.setEnabled(true);
                                    info.setText(R.string.receive_not_found);
                                }
                            }
                        });
                        if (found) fetchList();
                    }
                });
            }
        });
    }

    /**
     * Tries port 8765 on the local networks this phone is connected to (at most a /24); the first address that returns
     * a list for the code is the sharing phone. With a hotspot the sharing phone is the gateway, so .1 is tried first.
     * Only private addresses are scanned.
     */
    private boolean search(final String path) {
        List<String> candidates = new ArrayList<>();
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()
                        || network.getName().matches(NetworkRules.NON_LOCAL_INTERFACE)) continue;
                for (InterfaceAddress ia : network.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    byte[] b = a.getAddress();
                    String prefix = (b[0] & 0xff) + "." + (b[1] & 0xff) + "." + (b[2] & 0xff) + ".";
                    int own = b[3] & 0xff;
                    if (own != 1) candidates.add(prefix + 1);
                    for (int i = 2; i < 255; i++) if (i != own) candidates.add(prefix + i);
                }
            }
        } catch (SocketException e) {
            return false;
        }
        if (candidates.isEmpty()) return false;
        ExecutorService pool = Executors.newFixedThreadPool(32);
        ExecutorCompletionService<String> result = new ExecutorCompletionService<>(pool);
        for (final String h : candidates) {
            result.submit(new Callable<String>() {
                @Override
                public String call() {
                    try {
                        readList(h, path, 700);
                        return h;
                    } catch (IOException | JSONException e) {
                        return null;
                    }
                }
            });
        }
        try {
            for (int i = 0; i < candidates.size(); i++) {
                String h = result.take().get();
                if (h != null) {
                    host = h;
                    port = 8765;
                    rootPath = path;
                    return true;
                }
            }
        } catch (InterruptedException | ExecutionException e) {
            return false;
        } finally {
            pool.shutdownNow();
        }
        return false;
    }

    // ---------------------------------------------------------------- list

    /** The list of the sharing phone, also from the first versions of Goze (other address and names). */
    private JSONArray readList(String host, String path, int timeout) throws IOException, JSONException {
        try {
            return new JSONArray(new String(fetch(host, path + "files", timeout), "UTF-8"));
        } catch (FileNotFoundException e) {
            JSONArray old = new JSONArray(new String(fetch(host, path + StoredNames.OLD_LIST, timeout), "UTF-8"));
            JSONArray list = new JSONArray();
            for (int i = 0; i < old.length(); i++) {
                JSONObject o = old.getJSONObject(i);
                String kind = o.optString(StoredNames.OLD_LIST_KIND);
                list.put(new JSONObject()
                        .put("name", o.optString(StoredNames.OLD_LIST_NAME))
                        .put("size", o.optLong(StoredNames.OLD_LIST_SIZE, -1))
                        .put("kind", kind.equals(StoredNames.OLD_KIND_CHAT) ? ModelStore.CHAT
                                : kind.equals(StoredNames.OLD_KIND_TRANSLATION) ? ModelStore.TRANSLATION : kind));
            }
            return list;
        }
    }

    private void fetchList() {
        final JSONArray list;
        try {
            list = readList(host, rootPath, 5000);
        } catch (IOException | JSONException e) {
            ui(new Runnable() {
                @Override
                public void run() {
                    // the sharing phone may have another address now: offer to search for it by the same code
                    if (codeInput == null) askForCode(rootPath.substring(1, 7));
                    codeInput.setVisibility(View.VISIBLE);
                    findButton.setVisibility(View.VISIBLE);
                    findButton.setEnabled(true);
                    info.setText(getString(R.string.receive_unreachable, host));
                }
            });
            return;
        }
        ui(new Runnable() {
            @Override
            public void run() {
                buildRows(list);
            }
        });
    }

    private void buildRows(JSONArray list) {
        int number = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            final Row s = new Row();
            s.name = o.optString("name");
            s.kind = o.optString("kind");
            s.size = o.optLong("size", -1);
            // only models; the name is checked strictly because it is used as a file name
            if (!(s.kind.equals(ModelStore.TRANSLATION) || s.kind.equals(ModelStore.CHAT)) || s.size <= 0
                    || !s.name.matches("[A-Za-z0-9_-][A-Za-z0-9._-]{0,120}\\.gguf")) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            Ui.card(card);
            card.addView(Ui.label(this, Theme.Style.BODY_STRONG,
                    getString(s.kind.equals(ModelStore.CHAT) ? R.string.receive_chat_model
                            : R.string.receive_translation_model)));
            TextView name = Ui.label(this, Theme.Style.CAPTION, Ui.isolate(s.name) + " · " + Ui.isolate(size(s.size)));
            name.setTextColor(Ui.t().textSecondary);
            card.addView(name);
            s.state = Ui.label(this, Theme.Style.BODY_S);
            s.state.setVisibility(View.GONE);
            card.addView(s.state);
            boolean installed = new File(getFilesDir(),
                    s.kind.equals(ModelStore.CHAT) ? ChatService.MODEL : ShareProvider.MODEL).exists();
            s.button = Ui.button(this, installed ? Ui.Kind.OUTLINED : Ui.Kind.PRIMARY,
                    getString(installed ? R.string.receive_again : R.string.action_get));
            s.button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    enqueue(s);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.dp(this, Theme.M);
            card.addView(s.button, p);
            add(card, Theme.M);
            number++;
            // debug builds only: "--es auto translation|chat" gets that model by itself, for tests without touching the
            // screen
            boolean debug = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            if (debug && s.kind.equals(getIntent().getStringExtra("auto"))) automatic = s;
        }
        stopButton = Ui.button(this, Ui.Kind.OUTLINED, getString(R.string.action_stop));
        stopButton.setVisibility(View.GONE);
        stopButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelled = true;
                stopButton.setEnabled(false);
            }
        });
        add(stopButton, Theme.L);
        TextView note = Ui.label(this, Theme.Style.CAPTION, getString(R.string.receive_note));
        note.setTextColor(Ui.t().textMuted);
        add(note, Theme.L);
        info.setText(getString(number == 0 ? R.string.receive_no_models : R.string.receive_sharing_phone, host));
        if (automatic != null) enqueue(automatic);
    }

    private Row automatic;

    private void enqueue(final Row s) {
        if (pending == 0) cancelled = false;
        pending++;
        s.button.setEnabled(false);
        state(s, getString(R.string.receive_queued));
        stopButton.setVisibility(View.VISIBLE);
        stopButton.setEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        work.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    getAndInstall(s);
                } finally {
                    ui(new Runnable() {
                        @Override
                        public void run() {
                            // a model that was installed is not got a second time by mistake
                            if (s.installed) s.button.setVisibility(View.GONE);
                            else s.button.setEnabled(true);
                            if (--pending == 0) {
                                stopButton.setVisibility(View.GONE);
                                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            }
                        }
                    });
                }
            }
        });
    }

    // ---------------------------------------------------------------- download

    private void getAndInstall(Row s) {
        if (cancelled) {
            state(s, getString(R.string.receive_stopped));
            return;
        }
        synchronized (ACTIVE) {
            if (!ACTIVE.add(s.name)) {
                state(s, getString(R.string.receive_on_other_screen));
                return;
            }
        }
        try {
            File folder = new File(getFilesDir(), StoredNames.DOWNLOADS_FOLDER);
            if (!folder.isDirectory()
                    && !folder.mkdirs()) throw new IOException(getString(R.string.receive_folder_failed));
            File part = new File(folder, s.name + ".part");
            if (part.length() > s.size
                    && !part.delete()) throw new IOException(getString(R.string.receive_old_part_failed));
            long needed = s.size - part.length();
            if (getFilesDir().getUsableSpace() < needed + RESERVE) {
                state(s, getString(R.string.receive_no_space, (needed + RESERVE) / 1e9));
                return;
            }
            int error = 0;
            while (part.length() < s.size) {
                if (cancelled) {
                    state(s, getString(R.string.receive_stopped));
                    return;
                }
                long once = part.length();
                try {
                    download(s, part);
                } catch (IOException e) {
                    if (part.length() > once) error = 0;
                    if (++error > MAX_ATTEMPTS) {
                        state(s, getString(R.string.receive_connection_lost, e.getMessage()));
                        return;
                    }
                    state(s, getString(R.string.receive_retrying));
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException k) {
                        return;
                    }
                }
            }
            if (part.length() != s.size) throw new IOException(getString(R.string.receive_size_mismatch));
            state(s, getString(R.string.receive_checking));
            String sha = ModelStore.digest(part);
            String kind = ModelStore.knownKind(sha);
            if (kind == null) {
                part.delete();
                state(s, getString(R.string.receive_not_verified) + "\nSHA-256: " + sha);
                return;
            }
            File target = new File(getFilesDir(), kind.equals(ModelStore.CHAT) ? ChatService.MODEL : ShareProvider.MODEL);
            if (!part.renameTo(target)) throw new IOException(getString(R.string.model_save_failed));
            s.installed = true;
            state(s, getString(R.string.receive_installed, ModelStore.knownName(sha)));
        } catch (IOException e) {
            state(s, getString(R.string.model_import_failed, e.getMessage()));
        } finally {
            synchronized (ACTIVE) {
                ACTIVE.remove(s.name);
            }
        }
    }

    /** Continues from the end of the part (Range). If 200 arrives instead of 206, starts from the beginning. */
    private void download(Row s, File part) throws IOException {
        long start = part.length();
        try (Socket k = connect(host, 5000)) {
            sendRequest(k, rootPath + s.name, start);
            InputStream g = new BufferedInputStream(k.getInputStream(), 1 << 16);
            String state = NetworkRules.line(g);
            boolean partial = state.startsWith("HTTP/1.1 206");
            if (!partial && !state.startsWith("HTTP/1.1 200")) throw new IOException("server: " + state);
            String h;
            while (!(h = NetworkRules.line(g)).isEmpty()) {
                if (partial && h.regionMatches(true, 0, "Content-Range:", 0, 14)
                        && !h.substring(14).trim().startsWith("bytes " + start + "-")) {
                    throw new IOException("unexpected range");
                }
            }
            long received = partial ? start : 0;
            long lastShown = 0, measuredAt = System.nanoTime(), measuredBytes = received;
            double speed = 0;
            try (FileOutputStream f = new FileOutputStream(part, partial)) {
                byte[] t = new byte[1 << 16];
                int n;
                while ((n = g.read(t)) > 0) {
                    if (cancelled) return;
                    long excess = Math.max(0, received + n - s.size);
                    f.write(t, 0, (int) (n - excess));
                    received += n - excess;
                    long now = System.nanoTime();
                    if (now - measuredAt > 1000000000L) {
                        double current = (received - measuredBytes) * 1e9 / (now - measuredAt);
                        speed = speed == 0 ? current : speed * 0.6 + current * 0.4;
                        measuredAt = now;
                        measuredBytes = received;
                    }
                    if (now - lastShown > 500000000L) {
                        lastShown = now;
                        state(s, progress(received, s.size, speed));
                    }
                    if (received >= s.size) break;
                }
            }
        }
    }

    private String progress(long received, long total, double speed) {
        String m = AppLanguage.percent(received, total) + " · " + size(received) + " / " + size(total);
        if (speed > 0) {
            m += " · " + getString(R.string.transfer_speed_remaining, speed / 1e6,
                    Math.max(1, (long) Math.ceil((total - received) / speed / 60)));
        }
        return m;
    }

    private Socket connect(String h, int timeout) throws IOException {
        Socket k = new Socket(); // nosemgrep: java.lang.security.audit.crypto.unencrypted-socket.unencrypted-socket
        try {
            k.connect(new InetSocketAddress(h, port), timeout);
            k.setSoTimeout(20000);
        } catch (IOException e) {
            k.close();
            throw e;
        }
        return k;
    }

    private void sendRequest(Socket k, String path, long start) throws IOException {
        OutputStream o = k.getOutputStream();
        o.write(("GET " + path + " HTTP/1.1\r\nHost: " + k.getInetAddress().getHostAddress() + ":" + port + "\r\n"
                + (start > 0 ? "Range: bytes=" + start + "-\r\n" : "") + "Connection: close\r\n\r\n")
                .getBytes("ISO-8859-1"));
        o.flush();
    }

    /** The body of a small response (at most 64 KB); only status 200 is accepted. */
    private byte[] fetch(String h, String path, int timeout) throws IOException {
        try (Socket k = connect(h, timeout)) {
            sendRequest(k, path, 0);
            InputStream g = new BufferedInputStream(k.getInputStream());
            String state = NetworkRules.line(g);
            if (state.startsWith("HTTP/1.1 404")) throw new FileNotFoundException(path);
            if (!state.startsWith("HTTP/1.1 200")) throw new IOException("server: " + state);
            while (!NetworkRules.line(g).isEmpty()) {
                // skip the headers
            }
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] t = new byte[8192];
            int n;
            while ((n = g.read(t)) > 0) {
                b.write(t, 0, n);
                if (b.size() > 65536) throw new IOException("response too large");
            }
            return b.toByteArray();
        }
    }

    // ---------------------------------------------------------------- helpers

    private String size(long b) {
        return b >= 1000000000L ? String.format(Locale.getDefault(), "%.2f\u00A0GB", b / 1e9)
                : String.format(Locale.getDefault(), "%d\u00A0MB", Math.max(1, Math.round(b / 1e6)));
    }

    private void state(final Row s, final String text) {
        ui(new Runnable() {
            @Override
            public void run() {
                s.state.setVisibility(View.VISIBLE);
                s.state.setText(text);
            }
        });
    }

    private void ui(Runnable r) {
        if (!isDestroyed()) runOnUiThread(r);
    }

    @Override
    protected void onDestroy() {
        cancelled = true; // the part file stays; the download resumes when the screen is opened again
        work.shutdownNow();
        super.onDestroy();
    }
}
