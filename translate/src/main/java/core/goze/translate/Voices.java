package core.goze.translate;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Set;

import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;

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
}
