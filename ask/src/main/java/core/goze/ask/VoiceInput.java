package core.goze.ask;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import core.goze.R;
import core.goze.theme.AppLanguage;

/**
 * Voice typing, only with on-device recognition (Android 12+). Speech never leaves the phone: only
 * createOnDeviceSpeechRecognizer is used, and there is no fallback to recognition on a server. The keyboard's own voice
 * typing (Gboard) stays off, because the input field keeps the keyboard in incognito mode.
 */
final class VoiceInput implements RecognitionListener {
    static final int PERMISSION_REQUEST = 7;

    interface Listener {
        /** The recognized text; a partial result if last == false. */
        void text(String text, boolean last);

        /** A note for the user; null removes it. */
        void note(String note);

        void listening(boolean yes);
    }

    private final Activity activity;
    private final Listener listener;
    private SpeechRecognizer recognizer;
    private boolean listening;

    VoiceInput(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 31;
    }

    boolean isListening() {
        return listening;
    }

    @TargetApi(31)
    void start() {
        if (listening) return;
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
            listener.note(activity.getString(R.string.speech_unavailable));
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST);
            return;
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
            recognizer.setRecognitionListener(this);
        }
        final Intent intent = intent();
        if (Build.VERSION.SDK_INT >= 33) checkLanguage(intent);
        else listen(intent);
    }

    /**
     * Is the speech package of the language installed? If not, asks the system to download it (once; the system
     * downloads it).
     */
    @TargetApi(33)
    private void checkLanguage(final Intent intent) {
        recognizer.checkRecognitionSupport(intent, activity.getMainExecutor(), new RecognitionSupportCallback() {
            @Override
            public void onSupportResult(RecognitionSupport d) {
                if (recognizer == null) return;
                List<String> installed = d.getInstalledOnDeviceLanguages();
                List<String> downloadable = new ArrayList<>(d.getSupportedOnDeviceLanguages());
                downloadable.addAll(d.getPendingOnDeviceLanguages());
                if (matchesLanguage(installed) || (installed.isEmpty() && downloadable.isEmpty())) {
                    listen(intent); // installed, or the service gives no information: just try
                } else if (matchesLanguage(downloadable)) {
                    recognizer.triggerModelDownload(intent);
                    listener.note(activity.getString(R.string.speech_downloading,
                            AppLanguage.nameInSentence(AppLanguage.active(activity), Locale.getDefault())));
                } else {
                    listener.note(activity.getString(R.string.speech_language_unsupported,
                            AppLanguage.nameInSentence(AppLanguage.active(activity), Locale.getDefault())));
                }
            }

            @Override
            public void onError(int error) {
                if (recognizer != null) listen(intent); // could not be checked: just try
            }
        });
    }

    private static boolean matchesLanguage(List<String> languages) {
        String language = Locale.getDefault().getLanguage();
        for (String d : languages) {
            if (language.equals(Locale.forLanguageTag(d).getLanguage())) return true;
        }
        return false;
    }

    private static Intent intent() {
        Intent n = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        n.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        n.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag());
        n.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        n.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        n.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        return n;
    }

    private void listen(Intent intent) {
        listening = true;
        listener.listening(true);
        listener.note(activity.getString(R.string.speech_listening));
        recognizer.startListening(intent);
    }

    /** Ends listening and recognizes what was said so far. */
    void stop() {
        if (recognizer != null && listening) {
            recognizer.stopListening();
            listener.note(activity.getString(R.string.speech_recognizing));
        }
    }

    /** Releases everything (when leaving the screen or sending). */
    void close() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        if (listening) finish(null);
    }

    private void finish(String note) {
        listening = false;
        listener.listening(false);
        listener.note(note);
    }

    private static String firstResult(Bundle b) {
        ArrayList<String> s = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return s == null || s.isEmpty() ? null : s.get(0);
    }

    @Override
    public void onPartialResults(Bundle b) {
        String s = firstResult(b);
        if (s != null && !s.isEmpty()) listener.text(s, false);
    }

    @Override
    public void onResults(Bundle b) {
        String s = firstResult(b);
        if (s != null) listener.text(s, true);
        finish(null);
    }

    @Override
    public void onError(int error) {
        if (!listening) return;
        finish(errorText(error));
    }

    private String errorText(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
                return activity.getString(R.string.speech_not_understood);
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return activity.getString(R.string.speech_not_heard);
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return activity.getString(R.string.speech_no_permission);
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return activity.getString(R.string.speech_busy);
            case SpeechRecognizer.ERROR_AUDIO:
                return activity.getString(R.string.speech_microphone_failed);
            case 12: // ERROR_LANGUAGE_NOT_SUPPORTED
            case 13: // ERROR_LANGUAGE_UNAVAILABLE
                return activity.getString(R.string.speech_package_missing);
            default:
                return activity.getString(R.string.speech_error, error);
        }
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
    public void onEndOfSpeech() {
        if (listening) listener.note(activity.getString(R.string.speech_recognizing));
    }

    @Override
    public void onEvent(int kind, Bundle b) {
    }
}
