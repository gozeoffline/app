package core.goze;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.LocaleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;
import core.goze.theme.Texts;
import core.goze.theme.Theme;
import core.goze.theme.Ui;

/**
 * Language of the interface. Opened from the home screen and from the settings, a tap changes the language at once.
 *
 * On the first run it opens by itself if Goze has none of the phone's languages: English is selected, a tap shows the
 * screen in the tapped language, and the button below confirms. Going back continues in English.
 *
 * Every language is shown under its own name in its own script, which never changes ({@link AppLocale#autonym}); the
 * name in the language of the interface stands below it.
 */
public class LanguageActivity extends Activity {
    private static final String FIRST_RUN = "first_run";
    private static final String PICKED = "picked";
    private static final String TAPPED = "tapped";

    private boolean firstRun;
    /** First run: the language that the button will confirm. */
    private AppLocale picked = AppLocale.ENGLISH;
    /** A row was just tapped: it keeps the focus of the screen reader and the keyboard when the list is rebuilt. */
    private boolean tapped;

    private LinearLayout screen;
    private Ui.TopBar top;
    private TextView explanation;
    private EditText search;
    private ScrollView scroll;
    private LinearLayout list;
    private View selectedRow;
    /** The rows of the list and the search text they were made for. */
    private final List<LinearLayout> rows = new ArrayList<>();
    private String filledFor;
    private Button confirm;

    public static Intent firstRun(Context c) {
        return new Intent(c, LanguageActivity.class).putExtra(FIRST_RUN, true);
    }

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        firstRun = getIntent().getBooleanExtra(FIRST_RUN, false);
        if (saved != null && AppLocale.byTag(saved.getString(PICKED)) != null) {
            picked = AppLocale.byTag(saved.getString(PICKED));
        }
        tapped = saved != null && saved.getBoolean(TAPPED);

        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        addHead();

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(Theme.L), dp(Theme.S), dp(Theme.L), dp(Theme.XL));
        scroll = new ScrollView(this);
        scroll.addView(list);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        if (firstRun) {
            confirm = Ui.button(this, Ui.Kind.PRIMARY, "");
            confirm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirm(picked);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMargins(dp(Theme.L), dp(Theme.M), dp(Theme.L), dp(Theme.L));
            screen.addView(Ui.divider(this));
            screen.addView(confirm, p);
        }
        Ui.applyInsets(screen);
        setContentView(screen);
        draw();
        showSelected();
    }

    /** The top bar and the search field (with the explanation on the first run), at the top of the screen. */
    private void addHead() {
        top = new Ui.TopBar(this, getString(R.string.language_title));
        top.leadingIcon("language");
        screen.addView(top.view, 0);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(Theme.L), dp(Theme.M), dp(Theme.L), dp(Theme.S));
        if (firstRun) {
            explanation = Ui.label(this, Theme.Style.BODY_S);
            explanation.setTextColor(Ui.t().textSecondary);
            explanation.setPadding(0, 0, 0, dp(Theme.M));
            head.addView(explanation);
        }
        search = Ui.input(this, "");
        search.setId(R.id.language_search); // keeps its text when the screen is rebuilt
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                fill();
            }
        });
        head.addView(search, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        screen.addView(head, 1);
    }

    /**
     * A new language (manifest: configChanges) is shown in the same views: when the window or the tapped row was built
     * again, TalkBack moved its focus from the tapped language to the search field. Only the head is new, for the
     * direction and the letters of the new language; the rows stay and get their new texts.
     */
    @Override
    public void onConfigurationChanged(Configuration changed) {
        super.onConfigurationChanged(changed);
        AppLanguage.apply(this); // Android 7–12: the phone's language changed, the language chosen in Goze stays
        String wanted = search.getText().toString();
        screen.removeView(top.view);
        screen.removeView((View) search.getParent());
        search = null;
        addHead();
        search.setText(wanted);
        draw();
    }

    /** Once the list is laid out: the selected row is on the screen, and keeps the focus if it was just tapped. */
    private void showSelected() {
        scroll.post(new Runnable() {
            @Override
            public void run() {
                if (selectedRow == null) return;
                Rect row = new Rect(0, 0, selectedRow.getWidth(), selectedRow.getHeight());
                scroll.offsetDescendantRectToMyCoords(selectedRow, row);
                int top = scroll.getScrollY();
                if (row.top < top || row.bottom > top + scroll.getHeight()) {
                    scroll.scrollTo(0, row.top - scroll.getHeight() / 2);
                }
                if (!tapped) return;
                selectedRow.requestFocus();
                selectedRow.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            }
        });
    }

    /** The texts of this screen: first run in the picked language, otherwise in the language of the app. */
    private Context texts() {
        if (!firstRun) return this;
        Configuration k = new Configuration(getResources().getConfiguration());
        k.setLocale(picked.locale());
        return createConfigurationContext(k);
    }

    private void draw() {
        Context c = texts();
        if (firstRun) {
            boolean rtl = picked.isRightToLeft();
            screen.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            for (TextView v : new TextView[]{top.title, explanation, confirm, search}) {
                v.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
                v.setTextLocale(picked.locale());
            }
            explanation.setText(c.getString(R.string.language_first_run));
            confirm.setText(c.getString(R.string.language_continue));
        }
        top.title.setText(c.getString(R.string.language_title));
        search.setHint(c.getString(R.string.language_search));
        fill();
    }

    private void fill() {
        if (list == null || search == null) return; // the search text is restored before the list exists
        Context c = texts();
        Locale in = c.getResources().getConfiguration().getLocales().get(0);
        String wanted = search.getText().toString();
        AppLocale current = firstRun ? picked : AppLanguage.chosen(this);
        // the same rows with new texts if only the language changed: a row that is replaced loses the screen reader
        boolean again = !wanted.equals(filledFor) || rows.isEmpty();
        if (again) {
            list.removeAllViews();
            rows.clear();
        }
        filledFor = wanted;
        selectedRow = null;
        int at = 0;
        if (!firstRun && wanted.trim().isEmpty()) {
            AppLocale system = AppLanguage.systemMatch(this);
            row(at++, null, c.getString(R.string.language_system_default),
                    (system == null ? AppLocale.ENGLISH : system).autonym, current == null);
            if (again) {
                View line = Ui.divider(this);
                ((LinearLayout.LayoutParams) line.getLayoutParams()).setMargins(0, dp(Theme.S), 0, dp(Theme.L));
                list.addView(line);
            }
        }
        for (AppLocale l : AppLocale.ALL) {
            String name = AppLanguage.name(l, in);
            if (!l.isFoundBy(wanted, name)) continue;
            row(at++, l, l.autonym, name, l == current);
        }
        while (rows.size() > at) list.removeView(rows.remove(rows.size() - 1)); // the search finds other names now
        if (at == 0) {
            list.removeAllViews();
            TextView none = Ui.label(this, Theme.Style.BODY_S, c.getString(R.string.language_no_match));
            none.setTextColor(Ui.t().textMuted);
            list.addView(none);
        }
    }

    /** A language, or the phone's language if l is null, as row number at: a new row, or the one already there. */
    private void row(int at, final AppLocale l, String name, String detail, boolean selected) {
        LinearLayout card;
        if (at < rows.size()) {
            card = rows.get(at);
            card.removeAllViews();
        } else {
            card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(Theme.S);
            list.addView(card, p);
            rows.add(card);
        }
        Ui.choiceCard(card, selected);
        TextView first = Ui.choiceName(this, name, selected);
        TextView second = Ui.label(this, Theme.Style.CAPTION, detail);
        second.setTextColor(Ui.t().textSecondary);
        for (TextView v : new TextView[]{first, second}) {
            Ui.useContentDirection(v); // the letters of the name decide, not the interface
            v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            card.addView(v);
        }
        SpannableStringBuilder spoken = new SpannableStringBuilder(name);
        if (l != null) {
            first.setTextLocale(l.locale()); // the right shapes for Chinese, Japanese, Urdu …
            spoken.setSpan(new LocaleSpan(l.locale()), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (Texts.searchKey(detail).equals(Texts.searchKey(name))) second.setVisibility(View.GONE);
        else spoken.append(", ").append(detail);
        card.setContentDescription(spoken);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pick(l);
            }
        });
        if (selected) selectedRow = card;
    }

    private void pick(AppLocale l) {
        tapped = true;
        if (firstRun) {
            picked = l;
            draw();
            showSelected();
            return;
        }
        if (l == AppLanguage.chosen(this)) return;
        AppLanguage.choose(this, l);
        if (Build.VERSION.SDK_INT < 33) {
            recreate();
        } else { // the system rebuilds the screen only if the texts change
            fill();
            showSelected();
        }
    }

    private void confirm(AppLocale l) {
        AppLanguage.choose(this, l);
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (firstRun) confirm(AppLocale.ENGLISH);
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle saved) {
        super.onSaveInstanceState(saved);
        saved.putString(PICKED, picked.tag);
        saved.putBoolean(TAPPED, tapped);
    }

    private int dp(float x) {
        return Ui.dp(this, x);
    }
}
