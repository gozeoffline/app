package core.goze.ask;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

import core.goze.R;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/** A ready information card of a package: Markdown, shown without a model and without internet. */
public class CardActivity extends Activity {
    static final String PACKAGE = "package", FILE = "file";

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        AskPackage p = PackageStore.find(this, getIntent().getStringExtra(PACKAGE));
        String file = getIntent().getStringExtra(FILE);
        AskPackage.Card card = null;
        if (p != null) for (AskPackage.Card k : p.cards) if (k.file.equals(file)) card = k;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(new Ui.TopBar(this, card != null ? card.title : getString(R.string.card_title)).view);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(Theme.L), dp(Theme.L), dp(Theme.L), dp(Theme.XL));

        TextView body = Ui.label(this, Theme.Style.BODY);
        Ui.useContentDirection(body);
        body.setTextIsSelectable(true);
        if (card == null) {
            body.setText(R.string.card_not_found);
        } else {
            try {
                body.setText(Markdown.format(this, p.cardText(this, card)));
            } catch (IOException e) {
                body.setText(R.string.card_unreadable);
            }
        }
        content.addView(body);
        if (p != null) {
            TextView origin = Ui.label(this, Theme.Style.CAPTION, getString(R.string.card_source, p.name, p.origin(this))
                    + (p.license.isEmpty() ? "" : " · " + p.license));
            origin.setTextColor(Ui.t().textMuted);
            origin.setPadding(0, dp(Theme.XL), 0, 0);
            content.addView(origin);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(root);
        setContentView(root);
    }

    private int dp(float x) {
        return Ui.dp(this, x);
    }
}
