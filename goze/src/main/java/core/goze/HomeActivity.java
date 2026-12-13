package core.goze;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.theme.AppLanguage;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * The single entry screen: Ask, Translate, Models. The app is one APK; Ask (core.goze.ask) and Translate
 * (core.goze.translate) are in their own packages, and services of the same app (separate processes) run the models.
 */
public class HomeActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        Ui.activity(this);
        super.onCreate(state);
        // For the notification shown while an answer or a translation is running (ForegroundMode). Work goes on without
        // the permission; only the notification is missing.
        if (Build.VERSION.SDK_INT >= 33 && state == null
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(Theme.L), dp(Theme.L), dp(Theme.L), dp(Theme.XL));
        content.addView(tool(Theme.Product.ASK.id, Theme.Product.ASK.name(this),
                getString(R.string.home_ask_description),
                core.goze.ask.ChatActivity.class));
        content.addView(tool(Theme.Product.TRANSLATE.id, Theme.Product.TRANSLATE.name(this),
                getString(R.string.home_translate_description), core.goze.translate.TranslateActivity.class));
        content.addView(tool("emergency_talk", getString(R.string.emergency_talk_title),
                getString(R.string.home_emergency_talk_description),
                core.goze.translate.EmergencyTalkActivity.class));
        content.addView(tool(Theme.Product.CORE.id, getString(R.string.models_title),
                getString(R.string.home_models_description), ModelsActivity.class));
        TextView note = Ui.label(this, Theme.Style.CAPTION, getString(R.string.home_note));
        note.setTextColor(Ui.t().textMuted);
        note.setPadding(0, dp(Theme.S), 0, 0);
        content.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        Ui.TopBar top = new Ui.TopBar(this);
        top.iconAction("language", getString(R.string.language_title), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickLanguage();
            }
        });
        screen.addView(top.view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);
    }

    /**
     * Card of a tool: emblem (theme/res/drawable/emblem_{emblem}.xml; a product key or "emergency_talk"), name,
     * description.
     */
    private View tool(String emblem, String name, String description, final Class<?> target) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        Ui.touchableCard(card);
        ImageView icon = Ui.emblem(this, emblem, 40);
        LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) icon.getLayoutParams();
        ap.setMarginEnd(dp(Theme.L));
        card.addView(icon, ap);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.label(this, Theme.Style.DISPLAY_S, name));
        TextView detail = Ui.label(this, Theme.Style.BODY_S, description);
        detail.setTextColor(Ui.t().textSecondary);
        detail.setPadding(0, dp(Theme.XXS), 0, 0);
        texts.addView(detail);
        card.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        card.setContentDescription(name + ". " + description);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, target));
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(Theme.M);
        card.setLayoutParams(p);
        return card;
    }

    /**
     * Language: the system language or a language with an interface translation; open screens are rebuilt in the new
     * language.
     */
    private void pickLanguage() {
        final String[] names = new String[AppLanguage.UI.length + 1];
        names[0] = getString(R.string.language_system_default);
        for (int j = 0; j < AppLanguage.UI.length; j++) names[j + 1] = AppLanguage.name(AppLanguage.UI[j]);
        String selected = AppLanguage.selected(this);
        int i = 0;
        for (int j = 0; j < AppLanguage.UI.length; j++) if (AppLanguage.UI[j].equals(selected)) i = j + 1;
        final int previous = i;
        Ui.show(Ui.dialog(this).setTitle(R.string.language_title)
                .setSingleChoiceItems(names, i, (d, k) -> {
                    d.dismiss();
                    if (k != previous) AppLanguage.select(this, k == 0 ? "" : AppLanguage.UI[k - 1]);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private int dp(float x) {
        return Ui.dp(this, x);
    }
}
