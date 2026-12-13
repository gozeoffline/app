package core.goze.translate;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;
import java.util.UUID;

import core.goze.R;
import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;
import core.goze.theme.AppLocale;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/** The Goze Translate screen: TranslationService of the same app (process ":translation") does the translation. */
public class TranslateActivity extends Activity {
    /** Saved state: the selected target language, and the language of the translation on the screen. */
    private static final String TARGET = "target";
    private static final String OUTPUT = "output";

    private ITranslationService service;
    private boolean connected;
    private String activeRequest;
    /** The note about loading is shown only for the first request of this screen. */
    private boolean firstRequest = true;
    /** Time measurement (ms, SystemClock.elapsedRealtime). */
    private long startedAt;
    private long firstPart;
    private LinearLayout root;
    private TextView statusText;
    private TextView output;
    private EditText input;
    private LanguageSpinner language;
    private final StringBuilder translation = new StringBuilder();
    private Button alternativeButton;
    /** Visible only while translating. */
    private ImageButton stopButton;
    /** Text from the share menu, translated when the service is connected. */
    private boolean pendingTranslation;
    /** Language of the output (for reading aloud); the one selected when the translation starts. */
    private AppLocale outputLanguage = AppLocale.ENGLISH;
    private TextToSpeech tts;
    private boolean ttsReady;
    /** Read aloud ↔ stop reading; the icon follows the state. */
    private ImageButton readButton;
    private boolean reading;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ITranslationService.Stub.asInterface(binder);
            try {
                // A service with API 1 does not know the alternative translation.
                alternativeButton.setVisibility(service.apiVersion() >= 2 ? View.VISIBLE : View.GONE);
                boolean isReady = service.isModelReady();
                if (pendingTranslation && isReady) {
                    pendingTranslation = false;
                    translate(false);
                    return;
                }
                statusText.setText(isReady ? R.string.translate_ready : R.string.translate_no_model);
            } catch (RemoteException e) {
                statusText.setText(R.string.service_unreachable);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            statusText.setText(R.string.service_lost);
        }

        // If the model service is force-stopped, the connection dies; connect again.
        @Override
        public void onBindingDied(ComponentName name) {
            service = null;
            if (!connected) return;
            unbindService(this);
            Intent intent = new Intent("core.goze.TRANSLATE").setPackage(getPackageName());
            bindService(intent, this, Context.BIND_AUTO_CREATE);
            statusText.setText(R.string.service_restarting);
        }
    };

    private final ITranslationCallback result = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(String id, String p) {
            show(id, p, null, false);
        }

        @Override
        public void onDone(String id) {
            show(id, "", null, true);
        }

        @Override
        public void onError(String id, int code) {
            show(id, "", code == ITranslationService.ERROR_TOO_LONG ? getString(R.string.translate_text_too_long)
                    : code == ITranslationService.ERROR_BUSY ? getString(R.string.service_busy)
                    : getString(R.string.translate_failed, code), false);
        }
    };

    private void show(final String id, final String p, final String state, final boolean done) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (id == null || !id.equals(activeRequest)) return;
                long now = SystemClock.elapsedRealtime();
                if (firstPart == 0 && !p.isEmpty()) firstPart = now;
                translation.append(p);
                output.setText(translation);
                if (done || state != null) running(null);
                if (done) {
                    statusText.setText(getString(R.string.translate_finished,
                            (now - startedAt) / 1000.0,
                            ((firstPart == 0 ? now : firstPart) - startedAt) / 1000.0));
                } else if (state != null) {
                    statusText.setText(state);
                }
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle saved) {
        super.onSaveInstanceState(saved);
        saved.putString(TARGET, language.selected().tag);
        saved.putString(OUTPUT, outputLanguage.tag);
    }

    @Override
    protected void onRestoreInstanceState(Bundle saved) {
        super.onRestoreInstanceState(saved);
        translation.append(output.getText());
        AppLocale l = AppLocale.byTag(saved.getString(OUTPUT));
        if (l != null) outputLanguage = l;
    }

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int space = Ui.dp(this, Theme.L);
        root.setPadding(space, Ui.dp(this, Theme.S), space, space);

        statusText = Ui.label(this, Theme.Style.BODY_S);
        statusText.setTextColor(Ui.t().textSecondary);
        add(statusText, Theme.S);

        input = Ui.input(this, getString(R.string.translate_input_hint));
        input.setId(R.id.translate_input); // input and output stay when the screen is rebuilt
        input.setMinLines(3);
        input.setGravity(Gravity.TOP | Gravity.START);
        add(input, Theme.M);

        TextView targetLabel = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.translate_target_language));
        targetLabel.setTextColor(Ui.t().textMuted);
        add(targetLabel, Theme.L);
        language = new LanguageSpinner(this);
        language.setBackground(Ui.shape(this, Ui.t().backgroundSoft, Ui.t().line, Ui.t().buttonCorner));
        language.setPopupBackgroundDrawable(Ui.shape(this, Ui.t().backgroundSoft, Ui.t().line,
                Ui.t().cardCorner));
        AppLocale target = saved == null ? null : AppLocale.byTag(saved.getString(TARGET));
        language.select(target != null ? target : TranslationLanguages.other(this));
        language.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> top, View v, int i, long id) {
                TranslationLanguages.selected(TranslateActivity.this, language.selected());
            }

            @Override
            public void onNothingSelected(AdapterView<?> top) {
            }
        });
        add(language, Theme.XS);

        Button translateButton = Ui.button(this, Ui.Kind.PRIMARY, getString(R.string.translate_button));
        translateButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                translate(false);
            }
        });
        stopButton = Ui.iconButton(this, "stop", getString(R.string.translate_stop));
        stopButton.setVisibility(View.GONE);
        stopButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stop();
                statusText.setText(R.string.stopped);
                Ui.hint(v, getString(R.string.translate_stopped));
            }
        });
        LinearLayout first = new LinearLayout(this);
        first.setBaselineAligned(false);
        first.addView(translateButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        // The space is on the side of Stop: when Stop is hidden, Translate takes the full width.
        LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        square.setMarginStart(Ui.dp(this, Theme.S));
        first.addView(stopButton, square);
        add(first, Theme.L);
        alternativeButton = Ui.button(this, Ui.Kind.OUTLINED, getString(R.string.translate_alternative));
        alternativeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                translate(true);
            }
        });
        alternativeButton.setVisibility(View.GONE);
        add(alternativeButton, Theme.S);

        output = Ui.label(this, Theme.Style.BODY_L);
        Ui.useContentDirection(output);
        output.setTextColor(Ui.t().textStrong);
        output.setTextIsSelectable(true);
        output.setId(R.id.translate_output);
        output.setFreezesText(true);
        output.setMinLines(3);
        Ui.card(output);
        add(output, Theme.XXL);

        LinearLayout actions = new LinearLayout(this);
        label(actions, "copy", getString(R.string.action_copy), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (noTranslation(v)) return;
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name_translate),
                        translation.toString()));
                Ui.hint(v, getString(R.string.copied));
            }
        });
        readButton = label(actions, "read_aloud", getString(R.string.action_read_aloud), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (reading) {
                    if (tts != null) tts.stop();
                    setReading(false);
                    Ui.hint(v, getString(R.string.reading_stopped));
                    return;
                }
                if (noTranslation(v)) return;
                if (readAloud()) Ui.hint(v, getString(R.string.reading_active));
            }
        });
        label(actions, "share", getString(R.string.action_share), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (noTranslation(v)) return;
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, translation.toString());
                startActivity(Intent.createChooser(i, getString(R.string.action_share)));
            }
        });
        add(actions, Theme.M);

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int state) {
                ttsReady = state == TextToSpeech.SUCCESS;
            }
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
                showReading(true);
            }

            @Override
            public void onDone(String id) {
                showReading(false);
            }

            @Override
            public void onError(String id) {
                showReading(false);
            }

            @Override
            public void onStop(String id, boolean interrupted) {
                showReading(false);
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        Ui.TopBar top = new Ui.TopBar(this);
        top.iconAction("emergency", getString(R.string.emergency_talk_title), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(TranslateActivity.this, EmergencyTalkActivity.class));
            }
        });
        screen.addView(top.view);
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);
        if (saved == null) sharedText(getIntent());
    }

    /**
     * "Share → Goze Translate" from another app: the text goes to the input and is translated. Text in the home
     * language (the language of the app) is translated to the other language, anything else to the home language
     * (TranslationLanguages.target); the language can be changed afterwards.
     */
    private void sharedText(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        CharSequence m = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (m == null || m.toString().trim().isEmpty()) return;
        String text = m.toString().trim();
        input.setText(text);
        language.select(TranslationLanguages.target(this, text));
        pendingTranslation = true;
        if (service != null) {
            try {
                if (service.isModelReady()) {
                    pendingTranslation = false;
                    translate(false);
                }
            } catch (RemoteException ignored) {
                // tried when connected
            }
        }
    }

    private void add(View v, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, topMargin);
        root.addView(v, p);
    }

    /**
     * The small pill with an icon below the output (same as the answer buttons in Ask); its name appears on a long
     * press.
     */
    private ImageButton label(LinearLayout line, String icon, String name, View.OnClickListener d) {
        ImageButton b = Ui.iconButton(this, icon, name);
        Ui.setIconButtonKind(b, Ui.Kind.CHIP);
        b.setOnClickListener(d);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
        p.setMarginEnd(Ui.dp(this, Theme.S));
        line.addView(b, p);
        return b;
    }

    private boolean noTranslation(View v) {
        if (translation.toString().trim().length() > 0) return false;
        Ui.hint(v, getString(R.string.translate_empty));
        return true;
    }

    private void showReading(final boolean open) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                setReading(open);
            }
        });
    }

    private void setReading(boolean open) {
        reading = open;
        if (readButton != null) {
            Ui.icon(readButton, open ? "stop" : "read_aloud",
                    getString(open ? R.string.action_stop_reading : R.string.action_read_aloud));
        }
    }

    /**
     * Reads only with voices installed on the phone: a voice that needs the internet sends the text away, against the
     * principle that text never leaves the phone.
     */
    private boolean readAloud() {
        String text = translation.toString().trim();
        if (text.isEmpty()) return false;
        if (tts == null || !ttsReady) {
            statusText.setText(R.string.voice_not_ready);
            if (readButton != null) Ui.hint(readButton, getString(R.string.voice_not_ready_short));
            return false;
        }
        Voice chosen = Voices.offline(tts, outputLanguage);
        if (chosen == null) {
            statusText.setText(getString(R.string.voice_missing,
                    TranslationLanguages.nameInSentence(outputLanguage)));
            if (readButton != null) Ui.hint(readButton, getString(R.string.voice_missing_short));
            return false;
        }
        tts.setVoice(chosen);
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "goze-read") == TextToSpeech.SUCCESS;
    }

    private void translate(boolean alternative) {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        if (service == null) {
            statusText.setText(R.string.service_not_connected);
            return;
        }
        stop();
        if (tts != null) tts.stop();
        outputLanguage = language.selected();
        running(UUID.randomUUID().toString());
        translation.setLength(0);
        output.setText("");
        statusText.setText(firstRequest ? R.string.translate_working_first : R.string.translate_working);
        firstRequest = false;
        startedAt = SystemClock.elapsedRealtime();
        firstPart = 0;
        requestForeground();
        try {
            if (alternative) {
                service.translateWithOption(activeRequest, text, outputLanguage.prompt,
                        ITranslationService.OPTION_ALTERNATIVE, result);
            } else {
                service.translate(activeRequest, text, outputLanguage.prompt, result);
            }
        } catch (RemoteException e) {
            running(null);
            statusText.setText(R.string.service_unreachable);
        }
    }

    /** Sets the running request; Stop is visible only while there is one. */
    private void running(String request) {
        activeRequest = request;
        if (stopButton != null) stopButton.setVisibility(request != null ? View.VISIBLE : View.GONE);
    }

    private void stop() {
        if (service != null && activeRequest != null) {
            try {
                service.cancel(activeRequest);
            } catch (RemoteException ignored) {
                // the connection is already gone
            }
        }
        running(null);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent intent = new Intent("core.goze.TRANSLATE").setPackage(getPackageName());
        boolean success = bindService(intent, connection, Context.BIND_AUTO_CREATE);
        connected = true;
        statusText.setText(success ? R.string.service_connecting : R.string.service_start_failed);
    }

    @Override
    protected void onStop() {
        if (tts != null) tts.stop();
        if (connected) {
            stop();
            unbindService(connection);
            connected = false;
            service = null;
        }
        super.onStop();
    }

    /**
     * Asks the service to stay in the foreground while it works: otherwise, on battery, MIUI freezes it after about 5 s
     * and the text stops half way. Only allowed while we are on screen; silently skipped otherwise.
     */
    private void requestForeground() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            startForegroundService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()));
        } catch (RuntimeException ignored) {
            // we are in the background or the service is missing
        }
    }
}
