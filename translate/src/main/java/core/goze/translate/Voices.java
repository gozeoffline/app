package core.goze.translate;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Set;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;
import core.goze.theme.Ui;

/**
 * Choice of a voice for reading aloud: only voices installed on the phone that need no internet (text never leaves the
 * phone).
 */
public final class Voices {

    private Voices() {
    }

    /** The best voice of a language that is installed and works offline; null if there is none. */
    public static Voice offline(TextToSpeech tts, AppLocale language) {
        Voice chosen = null;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return null;
            for (Voice v : voices) {
                if (v.isNetworkConnectionRequired()) continue;
                Set<String> feature = v.getFeatures();
                if (feature != null && feature.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (!language.language().equals(AppLocale.language(v.getLocale()))) continue;
                if (chosen == null || score(v, language) > score(chosen, language)) chosen = v;
            }
        } catch (RuntimeException e) {
            return null; // some engines may fail when listing voices
        }
        return chosen;
    }

    /** A voice of the same script and region first ("pt-BR" before "pt-PT"), then the better quality. */
    private static int score(Voice v, AppLocale language) {
        boolean sameScript = AppLanguage.match(v.getLocale()) == language;
        String region = language.locale().getCountry();
        boolean sameRegion = !region.isEmpty() && region.equals(v.getLocale().getCountry());
        return v.getQuality() + (sameScript ? 10000 : 0) + (sameRegion ? 1000 : 0);
    }

    /**
     * Says that a language has no voice on this phone and offers the screen where the voice engine downloads voices.
     * Any engine works, also one from F-Droid; only installed voices are used later (see {@link #offline}).
     */
    public static void offerDownload(final Activity a, String languageInSentence, final TextToSpeech tts) {
        Ui.show(Ui.dialog(a).setMessage(a.getString(R.string.voice_missing, languageInSentence))
                .setPositiveButton(R.string.voice_download, (d, w) -> openDownload(a, tts))
                .setNegativeButton(R.string.action_cancel, null));
    }

    /** The voice download screen of the engine; if it has none, the text-to-speech settings, then the settings. */
    static void openDownload(Activity a, TextToSpeech tts) {
        Intent download = new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA);
        String engine = tts != null ? tts.getDefaultEngine() : null;
        if (engine != null) download.setPackage(engine);
        Intent[] screens = {download, new Intent("com.android.settings.TTS_SETTINGS"), // i18n-ok: system action name
                new Intent(Settings.ACTION_SETTINGS)};
        for (Intent i : screens) {
            try {
                a.startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // try the next screen
            }
        }
    }
}
