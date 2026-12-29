package core.goze.ask;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/** A ready information card of a package: Markdown, shown without a model and without internet. */
public class CardActivity extends Activity {
    static final String PACKAGE = "package", FILE = "file", NAME = "name";

    /** Opens a card. Its name, without the language, finds the same card if the app's language changes meanwhile. */
    static Intent intent(Context c, AskPackage pack, AskPackage.Card card) {
        return new Intent(c, CardActivity.class).putExtra(PACKAGE, pack.id).putExtra(FILE, card.file)
                .putExtra(NAME, CardLink.name(card, AppLanguage.active(c).tag));
    }

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        AskPackage p = PackageStore.find(this, getIntent().getStringExtra(PACKAGE));
        AskPackage.Card card = p == null ? null : CardLink.find(p.cards, getIntent().getStringExtra(FILE),
                getIntent().getStringExtra(NAME), AppLanguage.active(this).tag);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.TopBar bar = new Ui.TopBar(this, card != null ? card.title : getString(R.string.card_title));
        // the title of a card is said only here: with a large font it continues on more lines instead of being cut
        bar.title.setSingleLine(false);
        bar.title.setMaxLines(4);
        root.addView(bar.view);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(Theme.L), dp(Theme.L), dp(Theme.L), dp(Theme.XL));

        if (p != null && p.builtIn && card != null) content.addView(notChecked());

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

    /**
     * The built-in cards have not been checked by a first-aid expert yet, nor their translations by a native speaker:
     * the reader is told before the text, not only after it.
     */
    private LinearLayout notChecked() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Ui.box(box);
        box.setPadding(dp(Theme.M), dp(Theme.M), dp(Theme.M), dp(Theme.M));
        box.addView(Ui.label(this, Theme.Style.BODY_STRONG, getString(R.string.card_not_checked)));
        if (!AppLanguage.active(this).tag.equals("en")) {
            TextView machine = Ui.label(this, Theme.Style.CAPTION, getString(R.string.machine_translation));
            machine.setTextColor(Ui.t().textMuted);
            machine.setPadding(0, dp(Theme.XS), 0, 0);
            box.addView(machine);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(Theme.L);
        box.setLayoutParams(lp);
        return box;
    }

    private int dp(float x) {
        return Ui.dp(this, x);
    }
}
