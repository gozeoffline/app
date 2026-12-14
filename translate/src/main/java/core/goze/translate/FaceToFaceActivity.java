package core.goze.translate;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import java.util.HashMap;
import java.util.Map;

import core.goze.R;
import core.goze.theme.AppLocale;
import core.goze.theme.Theme;
import core.goze.theme.Ui;
import core.goze.translate.Conversation.Side;
import core.goze.translate.Conversation.Work;

/**
 * Face to face: two people use one phone that lies between them. The lower half belongs to the owner, the upper half is
 * turned by 180° for the person across; each reads and answers in their own language. Ready phrases need neither the
 * model nor the microphone. Speech goes through on-device recognition and the translation service; if one of them is
 * missing for a language, the phrases remain. Nothing that is said is stored or logged: the message lives in the
 * memory of this screen.
 */
public class FaceToFaceActivity extends Activity implements PersonPanel.Host {

    private static final String PHRASE = "phrase";
    private static final String TEXT = "text";
    /** Language of the person across; absent = not known. Also in the result, so that the list of phrases keeps it. */
    static final String LANGUAGE = "language";

    private static final String NEAR = "near";
    private static final String FIRST = "first";
    private static final String FROM = "from";
    private static final String TEXT_LANGUAGE = "text_language";
    private static final String TRANSLATIONS = "translations";
    /** + ordinal of the side that wants to speak. */
    private static final int PERMISSION_REQUEST = 20;

    private Phrases phrases;
    private Conversation conversation;
    private SpeechInput speech;
    private TranslationClient translation;
    /** Free text from the list of phrases that waits for the translation service. */
    private String first;

    private LinearLayout screen;
    private View rail;
    private Button unknownLanguage;
    private final PersonPanel[] panels = new PersonPanel[2];
    private final int[] notices = new int[2];
    private final Runnable[] retries = new Runnable[2];
    private String partial = "";
    private boolean microphoneClosed;

    private TextToSpeech tts;
    private boolean ttsReady;
    private final Map<AppLocale, Voice> voices = new HashMap<>();
    private Side reading;
    private int readingNumber;

    /** Opens with a ready phrase or with free text of the owner; language: null if it is not known. */
    static Intent intent(Context c, String phrase, String text, AppLocale language) {
        return new Intent(c, FaceToFaceActivity.class).putExtra(PHRASE, phrase).putExtra(TEXT, text)
                .putExtra(LANGUAGE, language == null ? null : language.tag);
    }

    /** Replaced only by the check in the debug build. */
    SpeechInput createSpeech() {
        return new SpeechInput(this);
    }

    /** As above. */
    TranslationClient createTranslation(TranslationClient.Listener l) {
        return new TranslationClient(this, l);
    }

    // ---------------------------------------------------------------- life cycle

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // the conversation must not stay on the phone as a picture in the list of recent apps
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        try {
            phrases = Phrases.load(this);
        } catch (Exception e) {
            // a file that comes with the build: must not happen
            throw new IllegalStateException("built-in phrases unreadable", e);
        }
        speech = createSpeech();
        translation = createTranslation(translationListener);
        Bundle b = saved != null ? saved : getIntent().getExtras() != null ? getIntent().getExtras() : new Bundle();
        AppLocale near = AppLocale.byTag(b.getString(NEAR));
        conversation = new Conversation((id, l) -> {
            Phrases.Phrase p = phrases.find(id);
            return p == null ? null : phrases.text(p, l.tag);
        }, near != null ? near : TranslationLanguages.main(this), AppLocale.byTag(b.getString(LANGUAGE)));
        if (saved != null) {
            conversation.restore(message(saved));
            first = saved.getString(FIRST);
        } else if (b.getString(PHRASE) != null) {
            conversation.sendPhrase(Side.NEAR, b.getString(PHRASE));
        } else {
            first = b.getString(TEXT);
        }

        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        for (Side s : new Side[]{Side.FAR, Side.NEAR}) {
            PersonPanel p = new PersonPanel(this, this, s);
            panels[s.ordinal()] = p;
            if (s == Side.FAR) p.view.setRotation(180); // Android turns the touches with the view
            screen.addView(p.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        buildRail();
        Ui.applyInsets(screen);
        setContentView(screen);
        result();
        if (conversation.language(Side.FAR) == null) panel(Side.FAR).openLanguages();

        tts = new TextToSpeech(this, state -> {
            ttsReady = state == TextToSpeech.SUCCESS;
            refresh();
        });
        tts.setOnUtteranceProgressListener(readingListener);
    }

    /** The line between the halves: leave, and hand the choice of the language to the person across. */
    private void buildRail() {
        AppLocale l = conversation.language(Side.NEAR);
        Context c = Ui.inLanguage(this, l, PersonPanel.controlScale(this));
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(Ui.divider(c));
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPaddingRelative(Ui.dp(c, Theme.XS), 0, Ui.dp(c, Theme.L), 0);
        r.setLayoutDirection(l.isRightToLeft() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        ImageButton leave = Ui.iconButton(c, "close", c.getString(R.string.action_close));
        Ui.setIconButtonKind(leave, Ui.Kind.GHOST);
        leave.setMinimumWidth(Ui.dp(c, Theme.TOUCH));
        leave.setMinimumHeight(Ui.dp(c, Theme.TOUCH));
        leave.setOnClickListener(v -> finish());
        r.addView(leave);
        Button unknown = Ui.button(c, Ui.Kind.GHOST, "");
        Ui.style(unknown, Theme.Style.BODY_S_STRONG);
        unknown.setTextColor(Ui.t().textSecondary);
        unknown.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        unknown.setPaddingRelative(Ui.dp(c, Theme.S), Ui.dp(c, Theme.XS), 0, Ui.dp(c, Theme.XS));
        unknown.setMinHeight(Ui.dp(c, Theme.TOUCH));
        Ui.iconText(unknown, "language", c.getString(R.string.face_to_face_unknown));
        unknown.setOnClickListener(v -> panel(Side.FAR).openLanguages());
        unknownLanguage = unknown;
        r.addView(unknown, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        column.addView(r);
        column.addView(Ui.divider(c));
        if (rail != null) screen.removeView(rail);
        rail = column;
        screen.addView(rail, 1);
    }

    @Override
    protected void onStart() {
        super.onStart();
        translation.connect();
        checkSpeech();
        sendFirst();
        refresh();
    }

    /** Screen off, another app, or the large view: the microphone, the voice and the translation stop. */
    @Override
    protected void onStop() {
        first = unsent();
        abort();
        speech.close();
        translation.disconnect();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        super.onDestroy();
    }

    /** The text the screen was opened with, until it is shown; without it the screen would come back empty. */
    private String unsent() {
        return first != null ? first : conversation.message() == null ? conversation.candidateText() : null;
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString(NEAR, conversation.language(Side.NEAR).tag);
        AppLocale far = conversation.language(Side.FAR);
        if (far != null) b.putString(LANGUAGE, far.tag);
        b.putString(FIRST, unsent());
        Conversation.Message m = conversation.message();
        if (m == null) return;
        b.putString(FROM, m.from.name());
        b.putString(PHRASE, m.phrase);
        b.putString(TEXT, m.text);
        if (m.language != null) b.putString(TEXT_LANGUAGE, m.language.tag);
        Bundle t = new Bundle();
        for (Map.Entry<String, String> e : m.translations.entrySet()) t.putString(e.getKey(), e.getValue());
        b.putBundle(TRANSLATIONS, t);
    }

    private static Conversation.Message message(Bundle b) {
        if (b.getString(FROM) == null) return null;
        Conversation.Message m = new Conversation.Message(Side.valueOf(b.getString(FROM)), b.getString(PHRASE),
                b.getString(TEXT), AppLocale.byTag(b.getString(TEXT_LANGUAGE)));
        Bundle t = b.getBundle(TRANSLATIONS);
        if (t != null) for (String k : t.keySet()) m.translations.put(k, t.getString(k));
        return m;
    }

    @Override
    public void onBackPressed() {
        if (panel(Side.NEAR).closeSheet() || panel(Side.FAR).closeSheet()) return;
        if (conversation.isBusy()) cancelWork();
        else super.onBackPressed();
    }

    private void result() {
        AppLocale far = conversation.language(Side.FAR);
        setResult(RESULT_OK, new Intent().putExtra(LANGUAGE, far == null ? null : far.tag));
    }

    // ---------------------------------------------------------------- messages

    private PersonPanel panel(Side s) {
        return panels[s.ordinal()];
    }

    private void refresh() {
        for (PersonPanel p : panels) p.refresh();
        Ui.setEnabled(unknownLanguage, !conversation.isBusy());
    }

    private void note(Side s, int text, Runnable retry) {
        notices[s.ordinal()] = text;
        retries[s.ordinal()] = retry;
    }

    private void clearNotes() {
        for (Side s : Side.values()) note(s, 0, null);
    }

    /** Ends everything that is going on; the message on the screen stays. */
    private void abort() {
        speech.cancel();
        translation.cancel();
        stopReading();
        conversation.cancel();
        partial = "";
        microphoneClosed = false;
        clearNotes();
    }

    private void sendFirst() {
        // with a known language the translation needs the service; without one the text is shown at once
        if (first == null || translation.isConnecting() && conversation.language(Side.FAR) != null) {
            fillMissing();
            return;
        }
        send(Side.NEAR, first);
    }

    @Override
    public void sendPhrase(Side s, String phrase) {
        abort();
        first = null;
        conversation.sendPhrase(s, phrase);
        arrived();
    }

    private void send(Side s, String text) {
        abort();
        first = null;
        deliver(conversation.send(s, text));
    }

    /** A message that needs a translation waits for it; one that does not (null) is on the screen already. */
    private void deliver(Conversation.Request r) {
        if (r == null) {
            arrived();
            return;
        }
        refresh();
        translation.translate(r);
    }

    /** A new message is on the screen. */
    private void arrived() {
        for (PersonPanel p : panels) p.closePhrases();
        if (conversation.language(Side.FAR) == null && !panel(Side.FAR).isChoosingLanguage()) {
            panel(Side.FAR).openLanguages();
        }
        fillMissing();
        refresh();
    }

    private boolean isMissing(Side s) {
        return conversation.message() != null && conversation.language(s) != null && conversation.shown(s) == null;
    }

    /** The message exists, but not in the language of one side: has it translated from its source. */
    private void fillMissing() {
        if (!translation.isReady()) return;
        for (Side s : Side.values()) {
            if (isMissing(s) && notices[s.ordinal()] != 0) return; // failed before: the person decides about a retry
        }
        Conversation.Request r = conversation.fill();
        if (r != null) deliver(r);
    }

    private final TranslationClient.Listener translationListener = new TranslationClient.Listener() {
        @Override
        public void availabilityChanged() {
            sendFirst();
            refresh();
        }

        @Override
        public void translated(Conversation.Request r, String text) {
            if (Conversation.isUntranslated(r.text, text)) failed(r, R.string.face_to_face_not_translated);
            else if (conversation.translated(r, text)) arrived();
        }

        @Override
        public void failed(Conversation.Request r, int reason) {
            if (!conversation.isCurrent(r.ticket)) return;
            final Side s = conversation.worker();
            final String said = conversation.candidateText();
            conversation.cancel();
            Runnable fill = () -> {
                clearNotes();
                fillMissing();
                refresh();
            };
            if (said != null && conversation.message() == null) {
                // nothing to go back to: the writer sees the own text, the other side that the translation is missing
                conversation.restore(new Conversation.Message(s, null, said, conversation.language(s)));
                note(s, reason, fill);
                note(s.other(), reason, fill);
            } else {
                note(s, reason, said != null ? () -> send(s, said) : fill);
            }
            refresh();
        }
    };

    @Override
    public void chooseLanguage(Side s, AppLocale l) {
        Conversation.Request again = conversation.setLanguage(s, l);
        if (conversation.work() != Work.LISTENING) speech.cancel(); // the other side may go on speaking
        translation.cancel();
        stopReading();
        clearNotes();
        panel(s).build();
        if (s == Side.NEAR) buildRail();
        result();
        checkSpeech();
        if (again != null) deliver(again);
        else fillMissing();
        refresh();
    }

    @Override
    public void cancelWork() {
        abort();
        fillMissing();
        refresh();
    }

    @Override
    public void retry(Side s) {
        Runnable r = retries[s.ordinal()];
        if (r != null) r.run();
    }

    @Override
    public void showLarge() {
        String text = conversation.shown(Side.FAR);
        if (text == null) return;
        startActivity(ShowPhraseActivity.intent(this, text, conversation.language(Side.FAR),
                panel(Side.FAR).isMachine()));
    }

    // ---------------------------------------------------------------- speaking

    private void checkSpeech() {
        for (Side s : Side.values()) speech.check(conversation.language(s), this::speechChecked);
    }

    @Override
    public void speak(final Side s) {
        if (conversation.isBusy()) return; // one microphone at a time
        if (!speech.isPermitted()) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST + s.ordinal());
            return;
        }
        abort();
        if (!conversation.listen(s)) return;
        final long ticket = conversation.ticket();
        for (PersonPanel p : panels) p.closePhrases();
        refresh();
        speech.start(conversation.language(s), new SpeechInput.Listener() {
            @Override
            public void partial(String text) {
                if (!conversation.isCurrent(ticket)) return;
                partial = text;
                refresh();
            }

            @Override
            public void recognizing() {
                if (!conversation.isCurrent(ticket)) return;
                microphoneClosed = true;
                refresh();
            }

            @Override
            public void heard(String text) {
                if (conversation.isCurrent(ticket)) deliver(conversation.heard(ticket, text));
            }

            @Override
            public void failed(int reason) {
                if (!conversation.isCurrent(ticket)) return;
                cancelWork();
                note(s, reason, null);
                refresh();
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        int side = request - PERMISSION_REQUEST;
        // empty: both sides asked at the same moment, and the first question counts
        if (side < 0 || side >= Side.values().length || results.length == 0) return;
        Side s = Side.values()[side];
        if (results[0] == PackageManager.PERMISSION_GRANTED) {
            speak(s);
        } else {
            note(s, R.string.speech_no_permission, null);
            refresh();
        }
    }

    @Override
    public void finishSpeaking() {
        if (conversation.work() != Work.LISTENING) return;
        microphoneClosed = true;
        speech.finish();
        refresh();
    }

    @Override
    public int speechProblem(Side s) {
        AppLocale own = conversation.language(s);
        SpeechInput.Support support = speech.support(own);
        if (support == SpeechInput.Support.NO) return R.string.face_to_face_no_speech;
        if (support == SpeechInput.Support.MISSING) return R.string.face_to_face_package_missing;
        boolean possible = conversation.language(s.other()) == own || translation.isReady()
                || translation.isConnecting();
        return possible ? 0 : R.string.emergency_talk_needs_model;
    }

    @Override
    public void explainSpeechProblem(Side s) {
        int problem = speechProblem(s);
        note(s, notices[s.ordinal()] == problem ? 0 : problem, null); // a second touch takes the note away
        refresh();
        speech.checkAgain(conversation.language(s), this::speechChecked);
    }

    @Override
    public boolean canDownload(Side s) {
        return notices[s.ordinal()] == R.string.face_to_face_package_missing;
    }

    /** The only step of this screen that uses the internet: the system does it, after somebody asked for it. */
    @Override
    public void download(final Side s) {
        final AppLocale l = conversation.language(s);
        note(s, R.string.speech_downloading, null);
        refresh();
        speech.download(l, this::speechChecked, () -> {
            if (conversation.language(s) != l || notices[s.ordinal()] != R.string.speech_downloading) return;
            note(s, R.string.face_to_face_package_missing, null); // with the button, to try again
            refresh();
        });
    }

    /** A package may have arrived: then the note about it is out of date. */
    private void speechChecked() {
        for (Side s : Side.values()) {
            int note = notices[s.ordinal()];
            if ((note == R.string.face_to_face_package_missing || note == R.string.speech_downloading)
                    && speechProblem(s) != R.string.face_to_face_package_missing) note(s, 0, null);
        }
        refresh();
    }

    // ---------------------------------------------------------------- reading aloud

    private final UtteranceProgressListener readingListener = new UtteranceProgressListener() {
        @Override
        public void onStart(String id) {
        }

        @Override
        public void onDone(String id) {
            ended(id, false);
        }

        @Override
        public void onError(String id) {
            ended(id, true);
        }

        private void ended(final String id, final boolean failed) {
            runOnUiThread(() -> {
                if (reading == null || !id.equals(String.valueOf(readingNumber))) return;
                if (failed) note(reading, R.string.voice_not_ready_short, null);
                reading = null;
                refresh();
            });
        }
    };

    private Voice voice(Side s) {
        AppLocale l = conversation.language(s);
        if (!ttsReady || l == null) return null;
        if (!voices.containsKey(l)) voices.put(l, Voices.offline(tts, l));
        return voices.get(l);
    }

    @Override
    public boolean hasVoice(Side s) {
        return voice(s) != null;
    }

    @Override
    public boolean isReading(Side s) {
        return reading == s;
    }

    /** Reads what this side sees, in the language of this side; never starts by itself. */
    @Override
    public void read(Side s) {
        boolean stop = reading == s;
        stopReading();
        Voice v = voice(s);
        String text = conversation.shown(s);
        if (!stop && v != null && text != null) {
            tts.setVoice(v);
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, String.valueOf(++readingNumber))
                    == TextToSpeech.SUCCESS) reading = s;
            else note(s, R.string.voice_not_ready_short, null);
        }
        refresh();
    }

    private void stopReading() {
        if (reading == null) return;
        reading = null;
        tts.stop();
    }

    // ---------------------------------------------------------------- state for the halves

    @Override
    public Conversation conversation() {
        return conversation;
    }

    @Override
    public Phrases phrases() {
        return phrases;
    }

    @Override
    public String partial() {
        return partial;
    }

    @Override
    public boolean isMicrophoneClosed() {
        return microphoneClosed;
    }

    @Override
    public boolean isPreparing(Side s) {
        if (conversation.message() == null) return first != null;
        return isMissing(s) && notices[s.ordinal()] == 0 && (translation.isReady() || translation.isConnecting());
    }

    @Override
    public int notice(Side s) {
        if (notices[s.ordinal()] != 0) return notices[s.ordinal()];
        return isMissing(s) && !isPreparing(s) ? R.string.face_to_face_not_available : 0;
    }

    @Override
    public boolean canRetry(Side s) {
        return retries[s.ordinal()] != null;
    }
}
