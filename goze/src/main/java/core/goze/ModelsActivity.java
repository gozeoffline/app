package core.goze;

import android.app.Activity;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.theme.Ui;
import core.goze.theme.WrapRow;
import core.goze.theme.Theme;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Models and sharing". The prominent Wi-Fi sharing card at the top (QR, code, who has received how much), then "Get
 * from a nearby phone" and Quick Share; at the bottom the models on this phone (one card each, with state and actions).
 */
public class ModelsActivity extends Activity {
    private static final int PICK_MODEL = 1;
    private static final int PICK_CHAT_MODEL = 2;
    private static final int PORT = 8765;

    private LinearLayout root;

    // sharing card
    private TextView shareDescription;
    private TextView shareLabel;
    private TextView codeText;
    private LinearLayout addresses;
    private TextView transferText;
    private TextView shareInfo;
    private Button wifiButton;
    private LocalServer server;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Runnable updateTransfers = new Runnable() {
        @Override
        public void run() {
            if (server == null) return;
            String m = server.summaryText();
            transferText.setText(m.isEmpty() ? getString(R.string.share_no_transfers) : m);
            timer.postDelayed(this, 1000);
        }
    };

    // models
    private ModelCard translation;
    private ModelCard chat;

    /** Card of a model: name + state chip, summary line, actions, details that can be opened. */
    private static final class ModelCard {
        TextView label;
        TextView digest;
        Button download;
        Button importFrom;
        Button verify;
        Button detailsButton;
        /** Progress and result of an import or a verification. */
        TextView message;
        LinearLayout details;
        TextView technical;
        TextView about;
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.activity(this);
        super.onCreate(state);
        root = column();
        root.setPadding(Ui.dp(this, Theme.L), Ui.dp(this, Theme.L), Ui.dp(this, Theme.L),
                Ui.dp(this, Theme.X3));

        shareCard();
        Button get = Ui.button(this, Ui.Kind.OUTLINED, getString(R.string.receive_title));
        get.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ModelsActivity.this, ReceiveActivity.class));
            }
        });
        add(root, get, Theme.M);
        Button quick = Ui.button(this, Ui.Kind.OUTLINED, getString(R.string.share_quick_button));
        quick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                quickShare();
            }
        });
        add(root, quick, Theme.S);

        TextView section = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.models_on_this_phone));
        section.setTextColor(Ui.t().textMuted);
        add(root, section, Theme.X4);
        translation = modelCard(getString(R.string.model_translation), PICK_MODEL);
        chat = modelCard(getString(R.string.model_chat), PICK_CHAT_MODEL);
        Button licenses = Ui.button(this, Ui.Kind.CHIP, getString(R.string.licenses_title));
        licenses.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ModelsActivity.this, LicensesActivity.class));
            }
        });
        add(root, licenses, Theme.X4);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        LinearLayout screen = column();
        screen.addView(new Ui.TopBar(this, getString(R.string.models_title)).view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen); // the state of the models is read in onResume
    }

    // ---------------------------------------------------------------- layout helpers

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void add(LinearLayout top, View v, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, topMargin);
        top.addView(v, p);
    }

    private void addNarrow(LinearLayout top, View v, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, topMargin);
        top.addView(v, p);
    }

    private TextView secondary(Theme.Style s, CharSequence text) {
        TextView t = Ui.label(this, s, text);
        t.setTextColor(Ui.t().textSecondary);
        return t;
    }

    // ---------------------------------------------------------------- sharing card

    private void shareCard() {
        LinearLayout card = column();
        Ui.card(card);
        add(root, card, 0);
        TextView title = Ui.label(this, Theme.Style.DISPLAY_S, getString(R.string.share_wifi_title));
        title.setTextColor(Ui.t().textStrong);
        card.addView(title);
        shareDescription = secondary(Theme.Style.BODY_S, getString(R.string.share_wifi_description));
        add(card, shareDescription, Theme.XS);
        shareLabel = Ui.statusChip(this, getString(R.string.share_active), true);
        shareLabel.setVisibility(View.GONE);
        addNarrow(card, shareLabel, Theme.M);
        codeText = Ui.label(this, Theme.Style.DISPLAY_M);
        codeText.setTextColor(Ui.t().textStrong);
        codeText.setTextIsSelectable(true);
        codeText.setVisibility(View.GONE);
        add(card, codeText, Theme.M);
        addresses = column();
        addresses.setGravity(Gravity.CENTER_HORIZONTAL);
        add(card, addresses, 0);
        transferText = Ui.label(this, Theme.Style.CODE);
        transferText.setTextColor(Ui.t().codeText);
        Ui.box(transferText);
        int b = Ui.dp(this, Theme.M);
        transferText.setPadding(b, b, b, b);
        transferText.setVisibility(View.GONE);
        add(card, transferText, Theme.M);
        shareInfo = secondary(Theme.Style.BODY_S, "");
        shareInfo.setVisibility(View.GONE);
        add(card, shareInfo, Theme.M);
        wifiButton = Ui.button(this, Ui.Kind.PRIMARY, getString(R.string.share_wifi_start));
        wifiButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (server == null) startServer();
                else stopServer();
            }
        });
        add(card, wifiButton, Theme.L);
    }

    private void startServer() {
        String code = String.valueOf(100000 + new SecureRandom().nextInt(900000));
        List<String> addressList = new ArrayList<>();
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                // do not show mobile data and VPN interfaces
                if (!network.isUp() || network.getName().matches(NetworkRules.NON_LOCAL_INTERFACE)) continue;
                for (InetAddress a : Collections.list(network.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        addressList.add("http://" + a.getHostAddress() + ":" + PORT + "/" + code + "/");
                    }
                }
            }
        } catch (SocketException e) {
            // the missing address is reported below
        }
        if (addressList.isEmpty()) {
            showInfo(getString(R.string.share_no_local_network));
            return;
        }
        try {
            server = new LocalServer(this, PORT, code, ShareProvider.files(this));
        } catch (IOException e) {
            showInfo(getString(R.string.share_start_failed, e.getMessage()));
            return;
        }
        addresses.removeAllViews();
        for (String a : addressList) addAddress(a);
        shareDescription.setVisibility(View.GONE);
        shareLabel.setVisibility(View.VISIBLE);
        codeText.setText(getString(R.string.share_code, code));
        codeText.setVisibility(View.VISIBLE);
        transferText.setVisibility(View.VISIBLE);
        showInfo(getString(R.string.share_wifi_instructions));
        Ui.setButtonKind(wifiButton, Ui.Kind.OUTLINED);
        wifiButton.setText(R.string.share_wifi_stop);
        timer.post(updateTransfers);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** QR code of the address with its text below, centered. */
    private void addAddress(String address) {
        View qr = Ui.qr(this, address, 220);
        LinearLayout.LayoutParams q = (LinearLayout.LayoutParams) qr.getLayoutParams();
        q.topMargin = Ui.dp(this, Theme.M);
        addresses.addView(qr, q);
        TextView text = Ui.label(this, Theme.Style.CODE, address);
        Ui.useContentDirection(text);
        text.setTextColor(Ui.t().codeText);
        text.setTextIsSelectable(true);
        text.setGravity(Gravity.CENTER);
        add(addresses, text, Theme.S);
    }

    private void showInfo(String text) {
        shareInfo.setText(text);
        shareInfo.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void stopServer() {
        if (server != null) server.stop();
        server = null;
        timer.removeCallbacks(updateTransfers);
        addresses.removeAllViews();
        shareDescription.setVisibility(View.VISIBLE);
        shareLabel.setVisibility(View.GONE);
        codeText.setVisibility(View.GONE);
        transferText.setVisibility(View.GONE);
        showInfo("");
        Ui.setButtonKind(wifiButton, Ui.Kind.PRIMARY);
        wifiButton.setText(R.string.share_wifi_start);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** Quick Share / Bluetooth: asks what to send (only what is on this phone). */
    private void quickShare() {
        final Map<String, File> files = ShareProvider.files(this);
        final List<String> names = new ArrayList<>(files.keySet());
        if (names.isEmpty()) {
            Ui.hint(wifiButton, getString(R.string.share_nothing_to_send));
            return;
        }
        String[] labels = new String[names.size()];
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            labels[i] = LocalServer.label(this, LocalServer.kind(name, files.get(name))) + " · "
                    + size(files.get(name).length());
        }
        Ui.show(Ui.dialog(this).setTitle(R.string.share_quick_button)
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        send(names.get(i));
                    }
                }));
    }

    private void send(String name) {
        Uri uri = ShareProvider.address(name);
        Intent i = new Intent(Intent.ACTION_SEND)
                .setType(ShareProvider.kind(name))
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(name, uri));
        startActivity(Intent.createChooser(i, getString(R.string.action_send)));
    }

    // ---------------------------------------------------------------- model cards

    private ModelCard modelCard(String name, final int request) {
        final ModelCard m = new ModelCard();
        LinearLayout card = column();
        Ui.card(card);
        add(root, card, Theme.M);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.label(this, Theme.Style.BODY_STRONG, name);
        title.setTextColor(Ui.t().textStrong);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        m.label = Ui.statusChip(this, "…", false);
        top.addView(m.label);
        card.addView(top);
        m.digest = secondary(Theme.Style.BODY_S, "");
        add(card, m.digest, Theme.XS);

        // wraps with a large font instead of squeezing the last button (WrapRow)
        WrapRow actions = new WrapRow(this, Ui.dp(this, Theme.S), Ui.dp(this, Theme.S));
        m.download = action(actions, getString(R.string.action_download), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(DownloadActivity.intent(ModelsActivity.this,
                        request == PICK_CHAT_MODEL ? ModelStore.CHAT : ModelStore.TRANSLATION));
            }
        });
        m.importFrom = action(actions, getString(R.string.action_import), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent select = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(select, request);
            }
        });
        m.verify = action(actions, getString(R.string.action_verify), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                verify(m, request == PICK_CHAT_MODEL ? ChatService.MODEL : ShareProvider.MODEL);
            }
        });
        m.detailsButton = action(actions, getString(R.string.action_show_details), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean detail = m.details.getVisibility() != View.VISIBLE;
                m.details.setVisibility(detail ? View.VISIBLE : View.GONE);
                m.detailsButton.setText(detail ? R.string.action_hide_details : R.string.action_show_details);
            }
        });
        add(card, actions, Theme.M);

        m.message = Ui.label(this, Theme.Style.BODY_S);
        m.message.setTextIsSelectable(true);
        m.message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        m.message.setVisibility(View.GONE);
        add(card, m.message, Theme.M);

        m.details = column();
        m.details.setVisibility(View.GONE);
        m.technical = Ui.label(this, Theme.Style.CODE);
        m.technical.setTextColor(Ui.t().codeText);
        m.technical.setTextIsSelectable(true);
        Ui.box(m.technical);
        int b = Ui.dp(this, Theme.M);
        m.technical.setPadding(b, b, b, b);
        add(m.details, m.technical, 0);
        m.about = secondary(Theme.Style.BODY_S, "");
        m.about.setTextIsSelectable(true);
        add(m.details, m.about, Theme.S);
        add(card, m.details, Theme.M);
        return m;
    }

    private Button action(WrapRow line, String name, View.OnClickListener d) {
        Button b = Ui.button(this, Ui.Kind.CHIP, name);
        b.setOnClickListener(d);
        line.addView(b, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    private void updateStatus() {
        showModelState(translation, new File(getFilesDir(), ShareProvider.MODEL),
                getString(R.string.model_for_translate), true);
        showModelState(chat, new File(getFilesDir(), ChatService.MODEL), getString(R.string.model_for_ask), false);
    }

    private void showModelState(final ModelCard m, final File f, final String product, final boolean isTranslation) {
        boolean present = f.exists();
        Ui.statusChip(m.label, getString(present ? R.string.model_state_ready : R.string.model_state_missing), present);
        m.verify.setVisibility(present ? View.VISIBLE : View.GONE);
        m.download.setVisibility(present ? View.GONE : View.VISIBLE);
        m.detailsButton.setVisibility(present ? View.VISIBLE : View.GONE);
        if (!present) {
            m.details.setVisibility(View.GONE);
            m.digest.setText(getString(isTranslation ? R.string.model_missing_translation : R.string.model_missing_chat,
                    product));
            return;
        }
        m.digest.setText(getString(R.string.model_state_reading, product));
        // The header is a few MB (vocabulary); it is read in the background so that the screen does not wait.
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ModelInfo b = ModelInfo.read(f);
                final boolean runs = !isTranslation || new LlamaEngine(f).isReady();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!runs) Ui.statusChip(m.label, getString(R.string.model_state_not_working), false);
                        m.digest.setText(product + " · " + Ui.isolate(b == null ? f.getName() : b.originalName()) + " · "
                                + Ui.isolate(size(f.length()))
                                + (runs ? "" : "\n" + getString(R.string.model_engine_unsupported)));
                        m.technical.setText(b == null ? getString(R.string.model_header_unreadable)
                                : b.technical(ModelsActivity.this, LlamaEngine.DEFAULT_CONTEXT,
                                        LlamaEngine.fastCoreCount()));
                        m.about.setText(isTranslation && b != null ? about(b)
                                : getString(R.string.about_chat_model));
                    }
                });
            }
        }).start();
    }

    /** About section. Model page: huggingface.co/tencent/Hy-MT3-1.8B-GGUF (9 December 2026). */
    private String about(ModelInfo b) {
        String general = getString(R.string.about_translation);
        if (!b.get("base").startsWith("Hy-MT")) return getString(R.string.about_unknown_model, general);
        return getString(R.string.about_hy_mt3, general);
    }

    /** In the card the button belongs to, and scrolled to: an import takes minutes and must not look like nothing. */
    private void showModelMessage(final ModelCard m, String text) {
        m.message.setText(text);
        m.message.setVisibility(View.VISIBLE);
        m.message.post(() -> m.message.requestRectangleOnScreen(
                new Rect(0, 0, m.message.getWidth(), m.message.getHeight())));
    }

    private void verify(final ModelCard m, String fileName) {
        final File model = new File(getFilesDir(), fileName);
        m.verify.setEnabled(false);
        showModelMessage(m, getString(R.string.model_verifying));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    message = ModelStore.verificationText(ModelsActivity.this, ModelStore.digest(model));
                } catch (IOException e) {
                    message = getString(R.string.model_verify_failed, e.getMessage());
                }
                final String last = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showModelMessage(m, last);
                        m.verify.setEnabled(true);
                    }
                });
            }
        }).start();
    }

    private static String size(long b) {
        Locale l = Locale.getDefault();
        return b >= 1000000000L ? String.format(l, "%.2f\u00A0GB", b / 1e9)
                : String.format(l, "%d\u00A0MB", Math.max(1, Math.round(b / 1e6)));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if ((request != PICK_MODEL && request != PICK_CHAT_MODEL) || result != RESULT_OK || data == null) return;
        final Uri source = data.getData();
        final File target = new File(getFilesDir(),
                request == PICK_CHAT_MODEL ? ChatService.MODEL : ShareProvider.MODEL);
        stopServer();
        translation.importFrom.setEnabled(false);
        chat.importFrom.setEnabled(false);
        final ModelCard m = request == PICK_CHAT_MODEL ? chat : translation;
        showModelMessage(m, getString(R.string.model_copying));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String message;
                try (InputStream input = getContentResolver().openInputStream(source)) {
                    String digest = ModelStore.importFrom(ModelsActivity.this, input, target,
                            m == chat ? ModelStore.CHAT : ModelStore.TRANSLATION);
                    message = getString(R.string.model_imported,
                            ModelStore.verificationText(ModelsActivity.this, digest));
                } catch (IOException | SecurityException e) {
                    message = getString(R.string.model_import_failed, e.getMessage());
                }
                final String last = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showModelMessage(m, last);
                        translation.importFrom.setEnabled(true);
                        chat.importFrom.setEnabled(true);
                        updateStatus();
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // a model may have changed after "Get from a nearby phone"
        if (translation != null) updateStatus();
    }

    @Override
    protected void onDestroy() {
        timer.removeCallbacks(updateTransfers);
        if (server != null) server.stop();
        super.onDestroy();
    }
}
