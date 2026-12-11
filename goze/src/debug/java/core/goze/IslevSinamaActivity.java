package core.goze;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;

/**
 * Yalnız debug, ekrana dokunmadan: (1) Çevir dillerinde telefonda kurulu internetsiz ses var mı, (2) alternatif çeviri
 * servis üzerinden uçtan uca (API 2, translateWithOption) açgözlüyle karşılaştırmalı. Sonuç files/islev_sinama.txt.
 * adb shell am start -n core.goze/.IslevSinamaActivity
 */
public class IslevSinamaActivity extends Activity {
    private static final String[] YEREL = {"en", "tr", "ar", "de", "fr", "es", "ru", "uk", "fa", "ku", "ja", "ko", "zh"};
    private static final String[][] CUMLELER = {
            {"Turkish", "Please buy baby formula on your way home."},
            {"Turkish", "She apologized to her brother for breaking his phone."},
            {"Turkish", "Take one tablet every eight hours with water."},
            {"Turkish", "It's raining cats and dogs, so let's stay inside."},
            {"English", "Deprem sırasında asansör kullanmayın, merdivenleri kullanın."},
    };
    private final StringBuilder sonuc = new StringBuilder();
    private TextToSpeech ses;
    private ITranslationService servis;
    private boolean bagli;

    private synchronized void yaz(String s) {
        sonuc.append(s).append('\n');
        Log.i("IslevSinama", s);
    }

    @Override
    protected void onCreate(Bundle kayit) {
        super.onCreate(kayit);
        setContentView(new TextView(this));
        ses = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int durum) {
                sesler(durum);
                try {
                    startForegroundService(new Intent(IslevSinamaActivity.this, CeviriServisi.class));
                } catch (RuntimeException e) {
                    yaz("on_plan_yok " + e.getClass().getSimpleName());
                }
                bagli = bindService(new Intent(IslevSinamaActivity.this, CeviriServisi.class), baglanti,
                        Context.BIND_AUTO_CREATE);
            }
        });
    }

    private void sesler(int durum) {
        yaz("tts_motor=" + ses.getDefaultEngine() + " durum=" + durum);
        Set<Voice> hepsi = null;
        try {
            hepsi = ses.getVoices();
        } catch (RuntimeException ignored) {
            // bazı motorlar hata verir
        }
        for (String dil : YEREL) {
            int yerel = 0, ag = 0, kurulmamis = 0;
            if (hepsi != null) {
                for (Voice v : hepsi) {
                    if (!dil.equals(v.getLocale().getLanguage())) continue;
                    Set<String> o = v.getFeatures();
                    if (v.isNetworkConnectionRequired()) ag++;
                    else if (o != null && o.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) kurulmamis++;
                    else yerel++;
                }
            }
            yaz("ses " + dil + " internetsiz_kurulu=" + yerel + " kurulmamis=" + kurulmamis + " internetli=" + ag);
        }
    }

    private final ServiceConnection baglanti = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder b) {
            servis = ITranslationService.Stub.asInterface(b);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    ceviriler();
                }
            }).start();
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
            yaz("servis_koptu");
        }
    };

    private void ceviriler() {
        try {
            yaz("api=" + servis.apiVersion() + " model_hazir=" + servis.isModelReady());
            int n = 0;
            for (String[] c : CUMLELER) {
                for (int secenek : new int[]{0, ITranslationService.OPTION_ALTERNATIVE}) {
                    final StringBuilder cikti = new StringBuilder();
                    final Object kilit = new Object();
                    final boolean[] bitti = {false};
                    final int[] hata = {0};
                    long bas = SystemClock.elapsedRealtime();
                    ITranslationCallback.Stub dinleyici = new ITranslationCallback.Stub() {
                        @Override
                        public void onPartial(String id, String p) {
                            synchronized (kilit) {
                                cikti.append(p);
                            }
                        }

                        @Override
                        public void onDone(String id) {
                            synchronized (kilit) {
                                bitti[0] = true;
                                kilit.notifyAll();
                            }
                        }

                        @Override
                        public void onError(String id, int kod) {
                            synchronized (kilit) {
                                hata[0] = kod;
                                bitti[0] = true;
                                kilit.notifyAll();
                            }
                        }
                    };
                    String id = "sinama-" + (n++);
                    if (secenek == 0) servis.translate(id, c[1], c[0], dinleyici);
                    else servis.translateWithOption(id, c[1], c[0], secenek, dinleyici);
                    synchronized (kilit) {
                        long son = SystemClock.elapsedRealtime() + 120_000;
                        while (!bitti[0] && SystemClock.elapsedRealtime() < son) kilit.wait(1000);
                    }
                    yaz(String.format(Locale.ROOT, "%s\t%s\t%.1fs\t%s\t%s", secenek == 0 ? "acgozlu" : "alternatif",
                            c[0], (SystemClock.elapsedRealtime() - bas) / 1000.0,
                            hata[0] != 0 ? "HATA " + hata[0] : (bitti[0] ? "" : "ZAMAN_ASIMI"),
                            c[1] + "  =>  " + cikti.toString().replace('\n', ' ')));
                }
            }
        } catch (Exception e) {
            yaz("istisna " + Log.getStackTraceString(e));
        }
        yaz("SON");
        try (FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "islev_sinama.txt"))) {
            o.write(sonuc.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // logcat'te var
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (bagli) unbindService(baglanti);
        if (ses != null) ses.shutdown();
        super.onDestroy();
    }
}
