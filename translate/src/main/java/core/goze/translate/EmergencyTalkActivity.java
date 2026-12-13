package core.goze.translate;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import core.goze.R;
import core.goze.api.ITranslationCallback;
import core.goze.api.ITranslationService;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * Emergency talk: ready phrases for talking with rescue and medical teams without a network. A tap shows the phrase
 * large in the other person's language (ShowPhraseActivity). Languages without a built-in text are prepared once with
 * the translation model and stored on the phone; after that they work without loading the model. The model is reached
 * only through the core.goze.TRANSLATE service (which applies the memory rule); without a model no translation is
 * requested (the service falls back to the test engine, and fake translations must not get into the cache).
 */
public class EmergencyTalkActivity extends Activity {

    private Phrases phrases;
    private ITranslationService service;
    private boolean connected;
    private boolean modelReady;

    private Spinner language;
    private TextView state;
    private Button prepareButton;
    private EditText input;
    private LinearLayout list;
    /** Phrase id → the target language line and machine label of its card (updated in place while preparing). */
    private final Map<String, TextView[]> lines = new HashMap<>();

    /** The running request; null when idle. */
    private String activeRequest;
    private final StringBuilder part = new StringBuilder();
    /** The next phrases of a batch. */
    private final ArrayDeque<Phrases.Phrase> queue = new ArrayDeque<>();
    private int queueTotal;
    /** The phrase being translated; null for free text. */
    private Phrases.Phrase activePhrase;
    private String activeSource;
    private boolean showWhenDone;
    /** The language selected when the request starts: the result is saved for this language. */
    private int requestLanguage;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ITranslationService.Stub.asInterface(binder);
            try {
                modelReady = service.isModelReady();
            } catch (RemoteException e) {
                modelReady = false;
            }
            refreshStatus();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            abandonWork();
            refreshStatus();
        }

        @Override
        public void onBindingDied(ComponentName name) {
            service = null;
            abandonWork();
            if (!connected) return;
            unbindService(this);
            bindService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()), this,
                    Context.BIND_AUTO_CREATE);
        }
    };

    private final ITranslationCallback result = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(final String id, final String p) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (id.equals(activeRequest)) part.append(p);
                }
            });
        }

        @Override
        public void onDone(final String id) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (id.equals(activeRequest)) done();
                }
            });
        }

        @Override
        public void onError(final String id, final int code) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!id.equals(activeRequest)) return;
                    abandonWork();
                    refreshStatus();
                    state.setText(code == ITranslationService.ERROR_BUSY ? getString(R.string.service_busy)
                            : getString(R.string.translate_failed, code));
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        try {
            phrases = Phrases.load(this);
        } catch (Exception e) {
            // a file that comes with the build: must not happen
            throw new IllegalStateException("built-in phrases unreadable", e);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int space = Ui.dp(this, Theme.L);
        root.setPadding(space, Ui.dp(this, Theme.S), space, Ui.dp(this, Theme.XL));

        TextView intro = Ui.label(this, Theme.Style.BODY_S, getString(R.string.emergency_talk_description));
        intro.setTextColor(Ui.t().textSecondary);
        add(root, intro, Theme.S);

        TextView languageLabel = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.emergency_talk_their_language));
        languageLabel.setTextColor(Ui.t().textMuted);
        add(root, languageLabel, Theme.L);
        language = new Spinner(this, Spinner.MODE_DROPDOWN);
        language.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                TranslationLanguages.names()) {
            @Override
            public View getView(int i, View old, ViewGroup top) {
                return Ui.pickerRow(super.getView(i, old, top));
            }

            @Override
            public View getDropDownView(int i, View old, ViewGroup top) {
                return Ui.pickerRow(super.getDropDownView(i, old, top));
            }
        });
        language.setSelection(TranslationLanguages.other(this));
        language.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> top, View v, int i, long id) {
                TranslationLanguages.selected(EmergencyTalkActivity.this, i);
                if (activeRequest != null) stop();
                drawList();
                refreshStatus();
            }

            @Override
            public void onNothingSelected(AdapterView<?> top) {
            }
        });
        add(root, language, Theme.XS);

        state = Ui.label(this, Theme.Style.BODY_S);
        state.setTextColor(Ui.t().textSecondary);
        add(root, state, Theme.M);
        prepareButton = Ui.button(this, Ui.Kind.OUTLINED, "");
        prepareButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (activeRequest != null) stop();
                else startPreparing();
            }
        });
        add(root, prepareButton, Theme.S);

        input = Ui.input(this, getString(R.string.emergency_talk_own_sentence));
        add(root, input, Theme.L);
        Button show = Ui.button(this, Ui.Kind.PRIMARY, getString(R.string.emergency_talk_translate_and_show));
        show.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                freeText(v);
            }
        });
        add(root, show, Theme.S);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        add(root, list, Theme.M);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(new Ui.TopBar(this, getString(R.string.emergency_talk_title)).view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);
        drawList();
        refreshStatus();
    }

    private String ownLanguage() {
        return TranslationLanguages.LOCAL[TranslationLanguages.main(this)];
    }

    private String targetLanguage() {
        return TranslationLanguages.LOCAL[language.getSelectedItemPosition()];
    }

    private void drawList() {
        list.removeAllViews();
        lines.clear();
        String own = ownLanguage();
        String target = targetLanguage();
        for (Phrases.Section b : phrases.sections) {
            TextView title = Ui.label(this, Theme.Style.OVERLINE, b.title(own));
            title.setTextColor(Ui.t().textMuted);
            add(list, title, Theme.XL);
            for (final Phrases.Phrase i : b.phrases) {
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                Ui.touchableCard(card);
                TextView ownScript = Ui.label(this, Theme.Style.BODY_STRONG, phrases.own(i, own));
                Ui.useContentDirection(ownScript);
                card.addView(ownScript);
                TextView opposite = Ui.label(this, Theme.Style.BODY);
                Ui.useContentDirection(opposite);
                opposite.setPadding(0, Ui.dp(this, Theme.XS), 0, 0);
                card.addView(opposite);
                TextView machine = Ui.label(this, Theme.Style.CAPTION, getString(R.string.machine_translation));
                machine.setTextColor(Ui.t().textMuted);
                card.addView(machine);
                lines.put(i.id, new TextView[]{opposite, machine});
                writeRow(i, target);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        phraseTapped(v, i);
                    }
                });
                add(list, card, Theme.S);
            }
        }
    }

    private void writeRow(Phrases.Phrase i, String target) {
        TextView[] s = lines.get(i.id);
        if (s == null) return;
        String m = phrases.text(i, target);
        if (m != null) {
            s[0].setText(m);
            s[0].setTextColor(Ui.t().text);
        } else {
            s[0].setText(R.string.emergency_talk_not_ready);
            s[0].setTextColor(Ui.t().textMuted);
        }
        s[1].setVisibility(phrases.isMachine(i, target) ? View.VISIBLE : View.GONE);
    }

    private void refreshStatus() {
        String target = targetLanguage();
        int missing = phrases.missing(target).size();
        int total = phrases.total();
        String name = TranslationLanguages.name(language.getSelectedItemPosition());
        if (activeRequest != null && activePhrase != null && queueTotal > 0) {
            state.setText(getString(R.string.emergency_talk_preparing, queueTotal - queue.size(), queueTotal));
        } else if (activeRequest != null) {
            state.setText(R.string.translate_working);
        } else if (missing == 0) {
            state.setText(getString(R.string.emergency_talk_all_ready, total, name));
        } else if (service == null) {
            state.setText(R.string.service_connecting);
        } else if (!modelReady) {
            state.setText(getString(R.string.emergency_talk_partly_ready_no_model, total - missing, total, name));
        } else {
            state.setText(getString(R.string.emergency_talk_partly_ready, total - missing, total, name));
        }
        boolean preparing = activeRequest != null && queueTotal > 0;
        prepareButton.setVisibility(preparing || (missing > 0 && modelReady && service != null) ? View.VISIBLE
                : View.GONE);
        prepareButton.setText(preparing ? getString(R.string.action_stop)
                : getString(R.string.emergency_talk_prepare, missing));
    }

    private void phraseTapped(View v, Phrases.Phrase i) {
        String target = targetLanguage();
        String m = phrases.text(i, target);
        int d = language.getSelectedItemPosition();
        if (m != null) {
            startActivity(ShowPhraseActivity.intent(this, m, phrases.own(i, ownLanguage()), d,
                    phrases.isMachine(i, target)));
            return;
        }
        if (!canTranslate(v)) return;
        queueTotal = 0;
        translate(i, i.english(), true);
    }

    private void freeText(View v) {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            Ui.hint(v, getString(R.string.emergency_talk_write_first));
            return;
        }
        if (!canTranslate(v)) return;
        queueTotal = 0;
        translate(null, text, true);
    }

    /** Can a translation be requested; if not, shows the reason above the button. */
    private boolean canTranslate(View v) {
        if (service == null) {
            Ui.hint(v, getString(R.string.service_connecting));
            return false;
        }
        if (!modelReady) {
            Ui.hint(v, getString(R.string.emergency_talk_needs_model));
            return false;
        }
        if (activeRequest != null) {
            Ui.hint(v, getString(R.string.service_busy));
            return false;
        }
        return true;
    }

    private void startPreparing() {
        if (service == null || !modelReady) return;
        queue.clear();
        queue.addAll(phrases.missing(targetLanguage()));
        queueTotal = queue.size();
        next();
    }

    private void next() {
        Phrases.Phrase i = queue.poll();
        if (i == null) {
            queueTotal = 0;
            refreshStatus();
            return;
        }
        translate(i, i.english(), false);
    }

    /**
     * If phrase is null it is free text. The English text of the phrase is the source (it gives the best translation).
     */
    private void translate(Phrases.Phrase phrase, String source, boolean show) {
        activePhrase = phrase;
        activeSource = source;
        showWhenDone = show;
        requestLanguage = language.getSelectedItemPosition();
        part.setLength(0);
        activeRequest = UUID.randomUUID().toString();
        refreshStatus();
        requestForeground();
        try {
            service.translate(activeRequest, source, TranslationLanguages.CODES[requestLanguage], result);
        } catch (RemoteException e) {
            abandonWork();
            refreshStatus();
            state.setText(R.string.service_unreachable);
        }
    }

    private void done() {
        String t = part.toString().trim();
        Phrases.Phrase phrase = activePhrase;
        String source = activeSource;
        boolean show = showWhenDone;
        int d = requestLanguage;
        activeRequest = null;
        if (!t.isEmpty() && phrase != null) {
            try {
                phrases.addMachine(TranslationLanguages.LOCAL[d], phrase, t);
            } catch (java.io.IOException e) {
                state.setText(R.string.model_save_failed);
            }
            if (d == language.getSelectedItemPosition()) writeRow(phrase, TranslationLanguages.LOCAL[d]);
        }
        if (show && !t.isEmpty()) {
            String own = phrase != null ? phrases.own(phrase, ownLanguage()) : source;
            startActivity(ShowPhraseActivity.intent(this, t, own, d, true));
        }
        if (queueTotal > 0) next();
        else refreshStatus();
    }

    private void stop() {
        if (service != null && activeRequest != null) {
            try {
                service.cancel(activeRequest);
            } catch (RemoteException ignored) {
                // the connection is already gone
            }
        }
        abandonWork();
        refreshStatus();
    }

    private void abandonWork() {
        activeRequest = null;
        queue.clear();
        queueTotal = 0;
    }

    private void add(LinearLayout top, View v, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, topMargin);
        top.addView(v, p);
    }

    @Override
    protected void onStart() {
        super.onStart();
        connected = bindService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()), connection,
                Context.BIND_AUTO_CREATE);
        if (!connected) state.setText(R.string.service_start_failed);
    }

    @Override
    protected void onStop() {
        if (connected) {
            stop(); // if the batch is interrupted, what was done is kept; the button continues it
            unbindService(connection);
            connected = false;
            service = null;
        }
        super.onStop();
    }

    /** On battery, keep MIUI from freezing the service (same as TranslateActivity.requestForeground). */
    private void requestForeground() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            startForegroundService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()));
        } catch (RuntimeException ignored) {
            // we are in the background or the service is missing
        }
    }
}
