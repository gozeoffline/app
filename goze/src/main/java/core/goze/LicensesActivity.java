package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * Licenses: NOTICE (Goze, llama.cpp, Inter, models) and the full texts. The files are copied from the root while
 * building (copyLicenses in goze/build.gradle); the license of Inter is next to the font files.
 */
public class LicensesActivity extends Activity {
    private static final String[][] TEXTS = {
            {"NOTICE", "licenses/NOTICE"},
            {"Apache License 2.0 · Goze, Material Icons, Hy-MT3, Gemma 4", "licenses/Apache-2.0.txt"},
            {"MIT · llama.cpp, ggml", "licenses/llama.cpp-MIT.txt"},
            {"MIT · llamafile", "licenses/llamafile-MIT.txt"},
            {"MIT · YaRN", "licenses/yarn-MIT.txt"},
            {"SIL Open Font License 1.1 · Inter", "fonts/INTER_LICENSE.txt"},
    };

    @Override
    protected void onCreate(Bundle state) {
        Ui.activity(this);
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int k = Ui.dp(this, Theme.L);
        root.setPadding(k, Ui.dp(this, Theme.S), k, Ui.dp(this, Theme.X3));
        for (String[] m : TEXTS) {
            TextView title = Ui.label(this, Theme.Style.OVERLINE, m[0]);
            title.setTextColor(Ui.t().textMuted);
            title.setPadding(0, Ui.dp(this, Theme.XXL), 0, Ui.dp(this, Theme.S));
            root.addView(title);
            String s = read(m[1]);
            TextView text = Ui.label(this, Theme.Style.BODY_S, m[1].endsWith("NOTICE") ? s.trim() : reflow(s));
            Ui.useContentDirection(text);
            text.setTextIsSelectable(true);
            root.addView(text);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(new Ui.TopBar(this, getString(R.string.licenses_title)).view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);
    }

    private String read(String path) {
        try (InputStream g = getAssets().open(path)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = g.read(buffer)) > 0; ) b.write(buffer, 0, n);
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return getString(R.string.file_not_found, path);
        }
    }

    /**
     * License texts are wrapped by hand at 80 columns; line ends inside a paragraph become spaces so that lines are not
     * left half empty on a phone. A new line stays after an empty line and before a list item ("- ", "1.", "1)",
     * "(a)"). NOTICE is not reflowed (its lines are short on purpose).
     */
    static String reflow(String s) {
        String[] lines = s.replace("\r", "").split("\n", -1);
        StringBuilder b = new StringBuilder();
        boolean previousEmpty = true;
        for (String raw : lines) {
            String t = raw.trim();
            if (t.isEmpty()) {
                if (!previousEmpty) b.append("\n\n");
                previousEmpty = true;
                continue;
            }
            boolean newChat = previousEmpty || t.startsWith("- ") || t.matches("^(\\d+[.)]|\\([a-z0-9]+\\)).*");
            if (!newChat) b.append(' ');
            else if (!previousEmpty) b.append('\n');
            b.append(t.replaceAll(" {2,}", " "));
            previousEmpty = false;
        }
        return b.toString().trim();
    }
}
