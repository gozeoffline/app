package core.goze.translate;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;

import java.util.Set;
import java.util.TreeSet;

import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;

/**
 * Debug builds only: what this phone can do without internet for the languages of Goze: on-device speech recognition
 * (Android 13+) and voices. It opens no microphone and shows nothing. Result in the log.
 * <pre>adb shell am start -n core.goze/core.goze.translate.VoiceCheckActivity; adb logcat -d -s VoiceCheck</pre>
 */
public class VoiceCheckActivity extends Activity {
    private static final String TAG = "VoiceCheck";

    private TextToSpeech tts;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        final Context c = getApplicationContext(); // the answers come after the end of this activity
        tts = new TextToSpeech(c, state -> {
            StringBuilder with = new StringBuilder(), without = new StringBuilder();
            for (AppLocale l : AppLocale.ALL) {
                boolean has = state == TextToSpeech.SUCCESS && Voices.offline(tts, l) != null;
                (has ? with : without).append(' ').append(l.tag);
            }
            Log.i(TAG, "voices without internet:" + with + " | none:" + without);
            if (state == TextToSpeech.SUCCESS) {
                // Voices the engine offers but has not downloaded yet, and the engine itself.
                StringBuilder later = new StringBuilder();
                Set<String> seen = new TreeSet<>();
                try {
                    for (Voice v : tts.getVoices()) {
                        Set<String> f = v.getFeatures();
                        if (f == null || !f.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                        AppLocale l = AppLanguage.match(v.getLocale());
                        if (l != null && !v.isNetworkConnectionRequired()) seen.add(l.tag);
                    }
                } catch (RuntimeException e) {
                    later.append(" (listing failed)");
                }
                for (String t : seen) later.append(' ').append(t);
                Log.i(TAG, "engine " + tts.getDefaultEngine() + ", offline voices to download:" + later);
            }
            tts.shutdown();
        });
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) {
            Log.i(TAG, "speech: no on-device recognition, or Android does not tell its languages (before 13)");
        } else {
            final SpeechRecognizer r = SpeechRecognizer.createOnDeviceSpeechRecognizer(c);
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            r.checkRecognitionSupport(i, c.getMainExecutor(), new RecognitionSupportCallback() {
                @Override
                public void onSupportResult(RecognitionSupport s) {
                    Log.i(TAG, "speech installed: " + s.getInstalledOnDeviceLanguages());
                    Log.i(TAG, "speech being installed: " + s.getPendingOnDeviceLanguages());
                    Log.i(TAG, "speech can be installed: " + s.getSupportedOnDeviceLanguages());
                    r.destroy();
                }

                @Override
                public void onError(int error) {
                    Log.i(TAG, "speech: lookup failed, error " + error);
                    r.destroy();
                }
            });
        }
        finish();
    }
}
