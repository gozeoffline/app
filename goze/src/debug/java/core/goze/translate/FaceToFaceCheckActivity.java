package core.goze.translate;

import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.HashSet;
import java.util.Set;

import core.goze.R;
import core.goze.theme.AppLocale;

/**
 * Debug builds only: Face to face with a pretended microphone and translator, for an emulator that has neither, and to
 * see what late or missing results do. Started from a computer:
 * <pre>adb shell am start -n core.goze/core.goze.translate.FaceToFaceCheckActivity --es phrase injured --es language en</pre>
 *
 * phrase or text, language: as in {@link FaceToFaceActivity#intent}. speech: ok (default), fail, silent (no result until
 * Done), none (not supported), missing (the package has to be downloaded). said: what "Speak" hears. translator: ok
 * (default), fail, none (no model), real (the service with its model). ms: time until a result. locked: true shows the
 * screen over the lock screen, for a phone that nobody has to unlock.
 */
public class FaceToFaceCheckActivity extends FaceToFaceActivity {

    private final Set<AppLocale> downloaded = new HashSet<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle saved) {
        if (Build.VERSION.SDK_INT >= 27 && getIntent().getBooleanExtra("locked", false)) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        super.onCreate(saved);
    }

    private boolean is(String name, String value) {
        return value.equals(getIntent().getStringExtra(name));
    }

    private int ms() {
        return getIntent().getIntExtra("ms", 1500);
    }

    @Override
    SpeechInput createSpeech() {
        return new SpeechInput(this) {
            private Listener listener;

            @Override
            Support support(AppLocale l) {
                return is("speech", "none") ? Support.NO
                        : is("speech", "missing") && !downloaded.contains(l) ? Support.MISSING : Support.YES;
            }

            @Override
            void download(AppLocale l, Runnable done, Runnable failed) {
                handler.postDelayed(() -> {
                    downloaded.add(l);
                    done.run();
                }, ms());
            }

            @Override
            void check(AppLocale l, Runnable done) {
            }

            @Override
            void start(AppLocale l, final Listener now) {
                listener = now;
                String text = getIntent().getStringExtra("said");
                final String said = text != null ? text : "Spoken in " + l.english + ".";
                handler.postDelayed(() -> now.partial("Spoken"), ms() / 2);
                if (is("speech", "silent")) return;
                // not cancelled by cancel(): a late result has to be dropped by the screen
                handler.postDelayed(() -> {
                    if (is("speech", "fail")) now.failed(R.string.speech_not_understood);
                    else now.heard(said);
                }, ms());
            }

            @Override
            void finish() {
                final Listener now = listener;
                handler.postDelayed(() -> now.heard("Finished by hand."), ms() / 3);
            }

            @Override
            void cancel() {
            }
        };
    }

    @Override
    TranslationClient createTranslation(final TranslationClient.Listener l) {
        if (is("translator", "real")) return super.createTranslation(l);
        return new TranslationClient(this, l) {
            private boolean connected;

            @Override
            void connect() {
                handler.postDelayed(() -> {
                    connected = true;
                    l.availabilityChanged();
                }, 300);
            }

            @Override
            void disconnect() {
            }

            @Override
            boolean isConnecting() {
                return !connected;
            }

            @Override
            boolean isReady() {
                return connected && !is("translator", "none");
            }

            @Override
            void translate(Conversation.Request r) {
                if (!isReady()) {
                    l.failed(r, R.string.emergency_talk_needs_model);
                    return;
                }
                handler.postDelayed(() -> {
                    if (is("translator", "fail")) l.failed(r, R.string.face_to_face_not_translated);
                    else l.translated(r, r.target.english + ": " + r.text);
                }, ms());
            }

            @Override
            void cancel() {
            }
        };
    }
}
