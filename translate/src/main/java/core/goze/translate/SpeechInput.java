package core.goze.translate;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.icu.util.ULocale;
import android.os.Build;
import android.os.Bundle;
import android.speech.ModelDownloadListener;
import android.speech.RecognitionListener;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;

/**
 * Speech to text for Face to face, in the language of the person who speaks. Only on-device recognition (Android 12+):
 * there is no fallback to a server. A missing language package is downloaded by the system, and only when somebody asks
 * for it ({@link #download}). Sound and text are neither stored nor logged. A session has its own recognizer; what an ended session still delivers is dropped.
 */
class SpeechInput {

    interface Listener {
        /** Words so far; they may still change, so only the speaker may see them. */
        void partial(String text);

        /** The microphone is closed, the last words are being recognized. */
        void recognizing();

        /** The final words. */
        void heard(String text);

        /** R.string of the reason, for the speaker. */
        void failed(int reason);
    }

    enum Support {
        YES,
        NO,
        /** The system could download the language package. */
        MISSING,
        /** The phone does not tell: try it. */
        UNKNOWN
    }

    /** Below this the recognizer itself is not sure. 0 and negative values mean that it does not tell. */
    private static final float UNCERTAIN_BELOW = 0.4f;

    private final Activity activity;
    private final boolean available;
    /** What is known; a language that is missing here is UNKNOWN. */
    private final Map<AppLocale, Support> support = new HashMap<>();
    private final Set<AppLocale> asked = new HashSet<>();
    /** The name of the language package ("de-DE"), which the recognizer wants to hear. */
    private final Map<AppLocale, String> packages = new HashMap<>();
    private SpeechRecognizer recognizer;
    private SpeechRecognizer checker;
    private Session session;

    SpeechInput(Activity activity) {
        this.activity = activity;
        available = isAvailable(activity);
    }

    private static boolean isAvailable(Context c) {
        return Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(c);
    }

    Support support(AppLocale l) {
        Support s = support.get(l);
        return !available ? Support.NO : s == null ? Support.UNKNOWN : s;
    }

    boolean isPermitted() {
        return activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Looks up whether the language package is installed (Android 13+), once while the screen is open: somebody may
     * install it in the meantime. done runs after the answer.
     */
    void check(AppLocale l, Runnable done) {
        if (available && Build.VERSION.SDK_INT >= 33 && l != null && asked.add(l)) askSystem(l, done);
    }

    @TargetApi(33)
    private void askSystem(final AppLocale l, final Runnable done) {
        if (checker == null) checker = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
        checker.checkRecognitionSupport(intent(l), activity.getMainExecutor(), new RecognitionSupportCallback() {
            @Override
            public void onSupportResult(RecognitionSupport s) {
                if (checker == null) return;
                List<String> installed = s.getInstalledOnDeviceLanguages();
                boolean told = !installed.isEmpty() || !s.getSupportedOnDeviceLanguages().isEmpty()
                        || !s.getPendingOnDeviceLanguages().isEmpty();
                String name = matching(installed, l);
                if (name != null) packages.put(l, name);
                List<String> offered = new ArrayList<>(s.getSupportedOnDeviceLanguages());
                offered.addAll(s.getPendingOnDeviceLanguages());
                String offer = matching(offered, l);
                if (name == null && offer != null) packages.put(l, offer);
                if (name != null || told) {
                    support.put(l, name != null ? Support.YES : offer != null ? Support.MISSING : Support.NO);
                }
                done.run();
            }

            @Override
            public void onError(int error) {
                // could not be looked up: speaking is tried
            }
        });
    }

    /**
     * Has the system download the missing package; it asks for consent itself. Android 14+ tells the end: done runs
     * when the package is installed, failed if it was refused or did not work.
     */
    void download(final AppLocale l, final Runnable done, final Runnable failed) {
        if (!available || Build.VERSION.SDK_INT < 33) return;
        if (checker == null) checker = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
        if (Build.VERSION.SDK_INT < 34) {
            checker.triggerModelDownload(intent(l));
            return;
        }
        checker.triggerModelDownload(intent(l), activity.getMainExecutor(), new ModelDownloadListener() {
            @Override
            public void onProgress(int percent) {
            }

            @Override
            public void onSuccess() {
                if (checker != null) askSystem(l, done);
            }

            @Override
            public void onScheduled() {
                // later, for example when there is internet
            }

            @Override
            public void onError(int error) {
                if (checker != null) failed.run();
            }
        });
    }

    /** Asks again: somebody may have installed the package since. */
    void checkAgain(AppLocale l, Runnable done) {
        asked.remove(l);
        check(l, done);
    }

    /** The package for this language, preferably of a region the phone is set to. */
    private String matching(List<String> installed, AppLocale l) {
        String found = null;
        for (String p : installed) {
            Locale o = Locale.forLanguageTag(p);
            if (AppLanguage.match(o) != l) continue;
            if (found == null) found = p;
            for (Locale phone : AppLanguage.systemLocales(activity)) {
                if (AppLanguage.match(phone) == l && phone.getCountry().equals(o.getCountry())) return p;
            }
        }
        return found;
    }

    private Intent intent(AppLocale l) {
        String name = packages.get(l);
        // "de" alone is unknown to some recognizers: with its usual region "de-DE"
        if (name == null) {
            ULocale full = ULocale.addLikelySubtags(ULocale.forLocale(l.locale()));
            name = new Locale(full.getLanguage(), full.getCountry()).toLanguageTag();
        }
        Intent n = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        n.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        n.putExtra(RecognizerIntent.EXTRA_LANGUAGE, name);
        n.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        n.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        n.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        return n;
    }

    /** Opens the microphone; it closes by itself when the speaker stops. Needs the permission. */
    @TargetApi(31)
    void start(AppLocale l, Listener listener) {
        cancel();
        session = new Session(l, listener);
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
        recognizer.setRecognitionListener(session);
        recognizer.startListening(intent(l));
    }

    /** Closes the microphone and recognizes what was said so far. */
    void finish() {
        if (recognizer != null) recognizer.stopListening();
    }

    /** Closes the microphone and forgets what was said. */
    void cancel() {
        session = null;
        if (recognizer == null) return;
        recognizer.cancel();
        recognizer.destroy();
        recognizer = null;
    }

    /** Releases everything when the screen is left. */
    void close() {
        cancel();
        if (checker != null) checker.destroy();
        checker = null;
        asked.clear();
    }

    /** The recognizer tells that it is not sure about its best result. */
    static boolean isUncertain(float[] confidence) {
        return confidence != null && confidence.length > 0 && confidence[0] > 0 && confidence[0] < UNCERTAIN_BELOW;
    }

    private final class Session implements RecognitionListener {
        private final AppLocale language;
        private final Listener listener;

        Session(AppLocale language, Listener listener) {
            this.language = language;
            this.listener = listener;
        }

        private String first(Bundle b) {
            ArrayList<String> s = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            return s == null || s.isEmpty() || s.get(0) == null ? "" : s.get(0).trim();
        }

        @Override
        public void onPartialResults(Bundle b) {
            String s = first(b);
            if (session == this && !s.isEmpty()) listener.partial(s);
        }

        @Override
        public void onResults(Bundle b) {
            if (session != this) return;
            String s = first(b);
            boolean uncertain = b != null && isUncertain(b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES));
            cancel();
            if (s.isEmpty() || uncertain) listener.failed(R.string.speech_not_understood);
            else listener.heard(s);
        }

        @Override
        public void onError(int error) {
            if (session != this) return;
            cancel();
            listener.failed(reason(error));
        }

        private int reason(int error) {
            switch (error) {
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    return R.string.speech_not_heard;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    return R.string.speech_no_permission;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                    return R.string.speech_busy;
                case SpeechRecognizer.ERROR_AUDIO:
                    return R.string.speech_microphone_failed;
                case SpeechRecognizer.ERROR_NO_MATCH:
                    return R.string.speech_not_understood;
                case 12: // ERROR_LANGUAGE_NOT_SUPPORTED
                case 13: // ERROR_LANGUAGE_UNAVAILABLE
                    support.put(language, Support.NO);
                    return R.string.face_to_face_no_speech;
                default:
                    return R.string.face_to_face_speech_failed;
            }
        }

        @Override
        public void onEndOfSpeech() {
            if (session == this) listener.recognizing();
        }

        @Override
        public void onReadyForSpeech(Bundle b) {
        }

        @Override
        public void onBeginningOfSpeech() {
        }

        @Override
        public void onRmsChanged(float db) {
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
        }

        @Override
        public void onEvent(int kind, Bundle b) {
        }
    }
}
