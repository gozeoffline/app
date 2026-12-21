package core.goze;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import core.goze.theme.AppLanguage;
import core.goze.theme.Theme;
import core.goze.theme.Ui;

/**
 * Downloads a recommended model from Hugging Face when the user taps Download on its card: the only connection Goze
 * makes outside the local network. Over a connection that may cost money (mobile data) it asks first. The download
 * resumes where it stopped (Range); when it is complete its SHA-256 is compared with the official file, otherwise it is
 * deleted. Ask and Translate still have no network code.
 */
public class DownloadActivity extends Activity {
    static final String KIND = "kind";
    private static final int MAX_ATTEMPTS = 8;
    private static final long RESERVE = 300L * 1000 * 1000; // free space that must remain on the disk

    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private ModelDownload model;
    private TextView state;
    private Button start;
    private volatile boolean cancelled, running;

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        model = ModelDownload.of(String.valueOf(getIntent().getStringExtra(KIND)));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, Theme.L), Ui.dp(this, Theme.S), Ui.dp(this, Theme.L), Ui.dp(this, Theme.X3));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(new Ui.TopBar(this, getString(R.string.download_title)).view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);
        if (model == null) {
            finish();
            return;
        }

        TextView what = Ui.label(this, Theme.Style.BODY_STRONG, getString(model.kind.equals(ModelStore.CHAT)
                ? R.string.receive_chat_model : R.string.receive_translation_model));
        add(root, what, Theme.L);
        TextView from = Ui.label(this, Theme.Style.BODY_S, getString(R.string.download_from,
                Ui.isolate(model.name), Ui.isolate(size(model.size)), Ui.isolate(model.repository)));
        from.setTextColor(Ui.t().textSecondary);
        from.setTextIsSelectable(true);
        add(root, from, Theme.XS);
        TextView note = Ui.label(this, Theme.Style.BODY_S, getString(R.string.receive_note));
        note.setTextColor(Ui.t().textSecondary);
        add(root, note, Theme.S);
        start = Ui.button(this, Ui.Kind.PRIMARY, getString(R.string.action_download));
        start.setOnClickListener(v -> {
            if (running) stop();
            else begin();
        });
        add(root, start, Theme.L);
        state = Ui.label(this, Theme.Style.BODY);
        state.setTextIsSelectable(true);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(root, state, Theme.M);
    }

    /**
     * Without a connection that reaches the internet (for example on the hotspot of an offline sharing phone) offers to
     * get the model from a nearby phone instead; Android's own check can be wrong, so a network that is up but not
     * confirmed may still be tried. Asks first over a connection that may cost money.
     */
    private void begin() {
        final ConnectivityManager c = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        Network n = c == null ? null : c.getActiveNetwork();
        NetworkCapabilities k = n == null ? null : c.getNetworkCapabilities(n);
        boolean up = k != null && k.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        if (!up || !k.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            AlertDialog.Builder d = Ui.dialog(this).setMessage(R.string.download_offline)
                    .setPositiveButton(R.string.receive_title, (x, w) -> {
                        startActivity(new Intent(this, ReceiveActivity.class));
                        finish();
                    })
                    .setNegativeButton(R.string.action_cancel, null);
            if (up) d.setNeutralButton(R.string.download_try_anyway, (x, w) -> askIfMetered(c));
            Ui.show(d);
            return;
        }
        askIfMetered(c);
    }

    private void askIfMetered(ConnectivityManager c) {
        if (c.isActiveNetworkMetered()) {
            Ui.show(Ui.dialog(this).setMessage(getString(R.string.download_metered, size(model.size)))
                    .setPositiveButton(R.string.action_download, (d, w) -> run())
                    .setNegativeButton(R.string.action_cancel, null));
            return;
        }
        run();
    }

    private void run() {
        cancelled = false;
        running = true;
        start.setText(R.string.action_stop);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        work.execute(this::getAndInstall);
    }

    private void stop() {
        cancelled = true;
    }

    private final ModelDownload.Progress progress = new ModelDownload.Progress() {
        @Override
        public boolean cancelled() {
            return cancelled;
        }

        @Override
        public void show(long received, double bytesPerSecond) {
            DownloadActivity.this.show(progress(received, bytesPerSecond));
        }
    };

    private void finished(final String text) {
        finished(text, false);
    }

    /** After an installation the button goes away: tapped again it would download the same model once more. */
    private void finished(final String text, final boolean installed) {
        ui(() -> {
            running = false;
            start.setText(R.string.action_download);
            if (installed) start.setVisibility(View.GONE);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            state.setText(text);
        });
    }

    private void getAndInstall() {
        synchronized (ReceiveActivity.ACTIVE) {
            if (!ReceiveActivity.ACTIVE.add(model.name)) {
                finished(getString(R.string.receive_on_other_screen));
                return;
            }
        }
        try {
            File folder = new File(getFilesDir(), StoredNames.DOWNLOADS_FOLDER);
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException(getString(R.string.receive_folder_failed));
            File part = new File(folder, model.name + ".part");
            if (part.length() > model.size && !part.delete()) {
                throw new IOException(getString(R.string.receive_old_part_failed));
            }
            long needed = model.size - part.length();
            if (getFilesDir().getUsableSpace() < needed + RESERVE) {
                finished(getString(R.string.receive_no_space, (needed + RESERVE) / 1e9));
                return;
            }
            int error = 0;
            while (part.length() < model.size) {
                if (cancelled) {
                    finished(getString(R.string.receive_stopped));
                    return;
                }
                long once = part.length();
                try {
                    model.fetchInto(part, progress);
                } catch (IOException e) {
                    if (part.length() > once) error = 0;
                    if (++error > MAX_ATTEMPTS) {
                        finished(getString(R.string.receive_connection_lost, e.getMessage()));
                        return;
                    }
                    show(getString(R.string.receive_retrying));
                    Thread.sleep(3000);
                }
            }
            show(getString(R.string.receive_checking));
            String sha = ModelStore.digest(part);
            if (!sha.equalsIgnoreCase(model.sha256) || !model.kind.equals(ModelStore.knownKind(sha))) {
                part.delete();
                finished(getString(R.string.receive_not_verified) + "\nSHA-256: " + sha);
                return;
            }
            File target = new File(getFilesDir(), model.kind.equals(ModelStore.CHAT) ? ChatService.MODEL
                    : ShareProvider.MODEL);
            if (!part.renameTo(target)) throw new IOException(getString(R.string.model_save_failed));
            finished(getString(R.string.receive_installed, model.name), true);
        } catch (IOException e) {
            finished(getString(R.string.model_import_failed, e.getMessage()));
        } catch (InterruptedException e) {
            finished(getString(R.string.receive_stopped));
        } finally {
            synchronized (ReceiveActivity.ACTIVE) {
                ReceiveActivity.ACTIVE.remove(model.name);
            }
        }
    }

    private String progress(long received, double speed) {
        String m = AppLanguage.percent(received, model.size) + " · " + size(received) + " / " + size(model.size);
        if (speed > 0) {
            m += " · " + getString(R.string.transfer_speed_remaining, speed / 1e6,
                    Math.max(1, (long) Math.ceil((model.size - received) / speed / 60)));
        }
        return m;
    }

    private String size(long b) {
        return b >= 1000000000L ? String.format(Locale.getDefault(), "%.2f GB", b / 1e9)
                : String.format(Locale.getDefault(), "%d MB", Math.max(1, Math.round(b / 1e6)));
    }

    private void add(LinearLayout root, View v, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, topMargin);
        root.addView(v, p);
    }

    private void show(final String text) {
        ui(() -> state.setText(text));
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

    static Intent intent(Context c, String kind) {
        return new Intent(c, DownloadActivity.class).putExtra(KIND, kind);
    }
}
