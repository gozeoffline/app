package core.goze.translate;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Set;

import core.goze.theme.AppLanguage;

/**
 * Choice of a voice for reading aloud: only voices installed on the phone that need no internet (text never leaves the
 * phone).
 */
final class Voices {

    private Voices() {
    }

    /** The best offline voice of a language (a TranslationLanguages.LOCAL code); null if there is none. */
    static Voice offline(TextToSpeech tts, String languageCode) {
        Voice chosen = null;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return null;
            for (Voice v : voices) {
                if (v.isNetworkConnectionRequired()) continue;
                Set<String> feature = v.getFeatures();
                if (feature != null && feature.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (!languageCode.equals(AppLanguage.code(v.getLocale()))) continue;
                if (chosen == null || v.getQuality() > chosen.getQuality()) chosen = v;
            }
        } catch (RuntimeException e) {
            return null; // some engines may fail when listing voices
        }
        return chosen;
    }
}
