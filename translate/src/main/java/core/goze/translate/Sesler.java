package core.goze.translate;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Set;

import core.goze.tema.Dil;

/** Sesli okuma için ses seçimi: yalnız telefonda yüklü, internet istemeyen sesler (metin telefondan çıkmaz). */
final class Sesler {

    private Sesler() {
    }

    /** Dilin (Diller.YEREL kodu) en kaliteli çevrimdışı sesi; yoksa null. */
    static Voice cevrimdisi(TextToSpeech ses, String dilKodu) {
        Voice secilen = null;
        try {
            Set<Voice> sesler = ses.getVoices();
            if (sesler == null) return null;
            for (Voice v : sesler) {
                if (v.isNetworkConnectionRequired()) continue;
                Set<String> ozellik = v.getFeatures();
                if (ozellik != null && ozellik.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (!dilKodu.equals(Dil.kod(v.getLocale()))) continue;
                if (secilen == null || v.getQuality() > secilen.getQuality()) secilen = v;
            }
        } catch (RuntimeException e) {
            return null; // bazı motorlar ses listesinde hata verebiliyor
        }
        return secilen;
    }
}
