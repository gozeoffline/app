package core.goze.translate;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import core.goze.R;
import core.goze.theme.AppLocale;
import core.goze.theme.LargeText;
import core.goze.theme.Theme;
import core.goze.theme.Ui;

/**
 * Face to face → Show: the message for the person across on the whole screen, upright, for holding up the phone. Screen
 * on and at full brightness, in the language of the reader, offline reading aloud. The text arrives ready; closing
 * leads back to the same message.
 */
public class ShowPhraseActivity extends Activity {

    private static final String TEXT = "text";
    private static final String LANGUAGE = "language";
    private static final String MACHINE = "machine";

    private TextToSpeech tts;

    /** machine: the text was translated by a machine and not checked by a person (stated on the screen). */
    static Intent intent(Context c, String text, AppLocale language, boolean machine) {
        return new Intent(c, ShowPhraseActivity.class).putExtra(TEXT, text).putExtra(LANGUAGE, language.tag)
                .putExtra(MACHINE, machine);
    }

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams window = getWindow().getAttributes();
        window.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL; // readable outdoors too
        getWindow().setAttributes(window);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);

        Intent n = getIntent();
        AppLocale asked = AppLocale.byTag(n.getStringExtra(LANGUAGE));
        final AppLocale language = asked != null ? asked : AppLocale.ENGLISH;
        final String text = n.getStringExtra(TEXT) != null ? n.getStringExtra(TEXT) : "";
        Context c = Ui.inLanguage(this, language, PersonPanel.controlScale(this));

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setLayoutDirection(language.isRightToLeft() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        int edge = Ui.dp(this, Theme.L);

        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPaddingRelative(edge, Ui.dp(this, Theme.S), Ui.dp(this, Theme.S), 0);
        TextView label = Ui.label(c, Theme.Style.BODY_S_STRONG);
        label.setTextColor(Ui.t().textSecondary);
        Ui.iconText(label, "language", n.getBooleanExtra(MACHINE, false)
                ? language.autonym + " · " + c.getString(R.string.machine_translation) : language.autonym);
        bar.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        // for the one who holds the phone: its name is in the language of the app
        ImageButton close = Ui.iconButton(this, "close", getString(R.string.action_close));
        close.setMinimumWidth(Ui.dp(this, Theme.TOUCH));
        close.setMinimumHeight(Ui.dp(this, Theme.TOUCH));
        close.setOnClickListener(v -> finish());
        bar.addView(close);
        screen.addView(bar);

        LargeText large = new LargeText(c, getResources().getConfiguration().fontScale, 88);
        large.setText(text);
        large.setPadding(edge, edge, edge, edge);
        screen.addView(large, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        final Button read = Ui.button(c, Ui.Kind.OUTLINED, "");
        Ui.iconText(read, "read_aloud", c.getString(R.string.action_read_aloud));
        read.setMinHeight(Ui.dp(this, Theme.TOUCH));
        read.setVisibility(View.GONE); // until the phone is known to have an offline voice for this language
        read.setOnClickListener(v -> tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "goze-show"));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.setMargins(edge, 0, edge, edge);
        screen.addView(read, rp);
        Ui.applyInsets(screen);
        setContentView(screen);

        tts = new TextToSpeech(this, state -> {
            Voice v = state == TextToSpeech.SUCCESS ? Voices.offline(tts, language) : null;
            if (v == null) return;
            tts.setVoice(v);
            read.setVisibility(View.VISIBLE);
        });
    }

    @Override
    protected void onStop() {
        tts.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        super.onDestroy();
    }
}
