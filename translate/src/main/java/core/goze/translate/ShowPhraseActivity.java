package core.goze.translate;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.R;
import core.goze.theme.AppLocale;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * Emergency talk: shows a phrase to the other person. Large text, screen on and at full brightness, 180° rotation (for
 * someone across the table), offline reading aloud. Does not connect to the model: the text arrives ready.
 */
public class ShowPhraseActivity extends Activity {

    private static final String TEXT = "text";
    private static final String SOURCE = "source";
    private static final String LANGUAGE = "language";
    private static final String MACHINE = "machine";

    private TextToSpeech tts;
    private boolean ttsReady;
    private boolean flipped;

    /**
     * language: index in TranslationLanguages; machine: the text was translated by a machine, not a person (stated on
     * the screen).
     */
    static Intent intent(Context c, String text, String source, AppLocale language, boolean machine) {
        return new Intent(c, ShowPhraseActivity.class).putExtra(TEXT, text).putExtra(SOURCE, source)
                .putExtra(LANGUAGE, language.tag).putExtra(MACHINE, machine);
    }

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams window = getWindow().getAttributes();
        window.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL; // readable outdoors too
        getWindow().setAttributes(window);

        Intent n = getIntent();
        AppLocale asked = AppLocale.byTag(n.getStringExtra(LANGUAGE));
        final AppLocale language = asked != null ? asked : AppLocale.ENGLISH;
        final String text = n.getStringExtra(TEXT) != null ? n.getStringExtra(TEXT) : "";
        String source = n.getStringExtra(SOURCE);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        int space = Ui.dp(this, Theme.XL);
        content.setPadding(space, space, space, space);

        String label = TranslationLanguages.name(language);
        if (n.getBooleanExtra(MACHINE, false)) label += " · " + getString(R.string.machine_translation);
        TextView languageText = Ui.label(this, Theme.Style.OVERLINE, label);
        languageText.setTextColor(Ui.t().textMuted);
        content.addView(languageText);

        TextView large = Ui.label(this, Theme.Style.DISPLAY_L, text);
        Ui.useContentDirection(large);
        large.setTextColor(Ui.t().textStrong);
        large.setTextIsSelectable(true);
        large.setPadding(0, Ui.dp(this, Theme.M), 0, 0);
        content.addView(large);

        if (source != null && !source.equals(text)) {
            TextView small = Ui.label(this, Theme.Style.BODY_L, source);
            Ui.useContentDirection(small);
            small.setTextColor(Ui.t().textSecondary);
            small.setPadding(0, Ui.dp(this, Theme.XL), 0, 0);
            content.addView(small);
        }

        final ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout actions = new LinearLayout(this);
        int margin = Ui.dp(this, Theme.L);
        actions.setPadding(margin, Ui.dp(this, Theme.S), margin, margin);
        final Button read = button(actions, getString(R.string.action_read_aloud));
        read.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                read(v, text, language);
            }
        });
        button(actions, getString(R.string.phrase_turn_around)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                flipped = !flipped;
                scroll.setRotation(flipped ? 180f : 0f);
            }
        });
        button(actions, getString(R.string.action_close)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        screen.addView(actions);
        Ui.applyInsets(screen);
        setContentView(screen);

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int state) {
                ttsReady = state == TextToSpeech.SUCCESS;
            }
        });
    }

    private Button button(LinearLayout line, String name) {
        Button b = Ui.button(this, Ui.Kind.OUTLINED, name);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (line.getChildCount() > 0) p.setMarginStart(Ui.dp(this, Theme.S));
        line.addView(b, p);
        return b;
    }

    private void read(View anchor, String text, AppLocale language) {
        if (tts == null || !ttsReady) {
            Ui.hint(anchor, getString(R.string.voice_not_ready_short));
            return;
        }
        Voice v = Voices.offline(tts, language);
        if (v == null) {
            Ui.hint(anchor, getString(R.string.voice_missing_short));
            return;
        }
        tts.setVoice(v);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "goze-show");
    }

    @Override
    protected void onStop() {
        if (tts != null) tts.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
