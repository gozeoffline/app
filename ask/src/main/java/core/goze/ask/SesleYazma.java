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

/**
 * Sesle yazma, yalnız cihaz içi tanımayla (Android 12+). Ses telefondan çıkmaz: yalnız
 * createOnDeviceSpeechRecognizer kullanılır. Cihaz içi tanıma yoksa sunucuya giden tanımaya düşülmez.
 * Klavyenin (Gboard) sesle yazması kapalı kalır: giriş alanı klavyeyi gizli modda tutuyor.
 */
final class SesleYazma implements RecognitionListener {
    static final int IZIN_ISTEGI = 7;

    interface Dinleyici {
        /** Tanınan metin; son == false ise kısmi sonuç. */
        void metin(String metin, boolean son);

        /** Kullanıcıya not; null ise not kaldırılır. */
        void not(String not);

        void dinliyor(boolean evet);
    }

    private final Activity etkinlik;
    private final Dinleyici dinleyici;
    private SpeechRecognizer tanima;
    private boolean dinliyor;

    SesleYazma(Activity etkinlik, Dinleyici dinleyici) {
        this.etkinlik = etkinlik;
        this.dinleyici = dinleyici;
    }

    static boolean destekleniyor() {
        return Build.VERSION.SDK_INT >= 31;
    }

    boolean dinliyorMu() {
        return dinliyor;
    }

    @TargetApi(31)
    void baslat() {
        if (dinliyor) return;
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(etkinlik)) {
            dinleyici.not(etkinlik.getString(R.string.sy_yok));
            return;
        }
        if (etkinlik.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            etkinlik.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, IZIN_ISTEGI);
            return;
        }
        if (tanima == null) {
            tanima = SpeechRecognizer.createOnDeviceSpeechRecognizer(etkinlik);
            tanima.setRecognitionListener(this);
        }
        final Intent niyet = niyet();
        if (Build.VERSION.SDK_INT >= 33) dilDenetle(niyet);
        else dinle(niyet);
    }

    /** Türkçe paket kurulu mu? Kurulu değilse sistemin indirmesini başlatır (bir kerelik; sistem indirir). */
    @TargetApi(33)
    private void dilDenetle(final Intent niyet) {
        tanima.checkRecognitionSupport(niyet, etkinlik.getMainExecutor(), new RecognitionSupportCallback() {
            @Override
            public void onSupportResult(RecognitionSupport d) {
                if (tanima == null) return;
                List<String> kurulu = d.getInstalledOnDeviceLanguages();
                List<String> indirilebilir = new ArrayList<>(d.getSupportedOnDeviceLanguages());
                indirilebilir.addAll(d.getPendingOnDeviceLanguages());
                if (iceriyor(kurulu) || (kurulu.isEmpty() && indirilebilir.isEmpty())) {
                    dinle(niyet); // kurulu ya da hizmet bilgi vermiyor: doğrudan dene
                } else if (iceriyor(indirilebilir)) {
                    tanima.triggerModelDownload(niyet);
                    dinleyici.not(etkinlik.getString(R.string.sy_indiriliyor, Locale.getDefault().getDisplayLanguage()));
                } else {
                    dinleyici.not(etkinlik.getString(R.string.sy_desteklemiyor,
                            Locale.getDefault().getDisplayLanguage()));
                }
            }

            @Override
            public void onError(int hata) {
                if (tanima != null) dinle(niyet); // denetlenemedi: doğrudan dene
            }
        });
    }

    private static boolean iceriyor(List<String> diller) {
        String dil = Locale.getDefault().getLanguage();
        for (String d : diller) {
            if (dil.equals(Locale.forLanguageTag(d).getLanguage())) return true;
        }
        return false;
    }

    private static Intent niyet() {
        Intent n = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        n.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        n.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag());
        n.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        n.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        n.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        return n;
    }

    private void dinle(Intent niyet) {
        dinliyor = true;
        dinleyici.dinliyor(true);
        dinleyici.not(etkinlik.getString(R.string.sy_dinliyorum));
        tanima.startListening(niyet);
    }

    /** Dinlemeyi bitirir; o ana kadar söyleneni tanır. */
    void durdur() {
        if (tanima != null && dinliyor) {
            tanima.stopListening();
            dinleyici.not(etkinlik.getString(R.string.sy_taniniyor));
        }
    }

    /** Her şeyi bırakır (ekrandan çıkarken, gönderirken). */
    void kapat() {
        if (tanima != null) {
            tanima.destroy();
            tanima = null;
        }
        if (dinliyor) bitir(null);
    }

    private void bitir(String not) {
        dinliyor = false;
        dinleyici.dinliyor(false);
        dinleyici.not(not);
    }

    private static String ilkSonuc(Bundle b) {
        ArrayList<String> s = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return s == null || s.isEmpty() ? null : s.get(0);
    }

    @Override
    public void onPartialResults(Bundle b) {
        String s = ilkSonuc(b);
        if (s != null && !s.isEmpty()) dinleyici.metin(s, false);
    }

    @Override
    public void onResults(Bundle b) {
        String s = ilkSonuc(b);
        if (s != null) dinleyici.metin(s, true);
        bitir(null);
    }

    @Override
    public void onError(int hata) {
        if (!dinliyor) return;
        bitir(hataMetni(hata));
    }

    private String hataMetni(int hata) {
        switch (hata) {
            case SpeechRecognizer.ERROR_NO_MATCH:
                return etkinlik.getString(R.string.sy_anlasilamadi);
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return etkinlik.getString(R.string.sy_duyulmadi);
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return etkinlik.getString(R.string.sy_izin_yok);
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return etkinlik.getString(R.string.sy_mesgul);
            case SpeechRecognizer.ERROR_AUDIO:
                return etkinlik.getString(R.string.sy_mikrofon);
            case 12: // ERROR_LANGUAGE_NOT_SUPPORTED
            case 13: // ERROR_LANGUAGE_UNAVAILABLE
                return etkinlik.getString(R.string.sy_paket_yok);
            default:
                return etkinlik.getString(R.string.sy_hata, hata);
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
    public void onBufferReceived(byte[] tampon) {
    }

    @Override
    public void onEndOfSpeech() {
        if (dinliyor) dinleyici.not(etkinlik.getString(R.string.sy_taniniyor));
    }

    @Override
    public void onEvent(int tur, Bundle b) {
    }
}
