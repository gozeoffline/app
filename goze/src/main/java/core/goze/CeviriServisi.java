package core.goze;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteException;

import java.io.File;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;

/** Model tek yerde durur; istekler sıraya alınır. Metinler saklanmaz, loglanmaz. */
public class CeviriServisi extends Service {
    private static final int AZAMI_KARAKTER = 4000;

    private final CeviriMotoru deneme = new SahteMotor();
    private LlamaMotor llama;
    private final ThreadPoolExecutor sira = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(16));
    // Anahtar: çağıran uid + istek kimliği; uygulamalar birbirinin isteğine dokunamaz.
    private final OnPlan onPlan = new OnPlan(this, 1, R.string.bildirim_cevir);
    private final Set<String> bekleyen =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** Tek model kuralında öteki servisin "modelini bırak" haberi (BellekPlani). */
    private BroadcastReceiver birakDinleyici;

    @Override
    public void onCreate() {
        super.onCreate();
        birakDinleyici = BellekPlani.dinle(this, "ceviri", new Runnable() {
            @Override
            public void run() {
                modeliBirak();
            }
        });
        llama = new LlamaMotor(new File(getFilesDir(), PaylasimSaglayici.MODEL));
        // Uygulama bağlanır bağlanmaz modeli yükle: kullanıcı yazarken yükleme biter (~5 sn).
        // Tek iş parçacıklı sıra: gelen istek yüklemenin arkasında bekler.
        sira.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (llama.hazir()) {
                        if (!llama.yuklu()) BellekPlani.yuklemedenOnce(CeviriServisi.this, "ceviri");
                        llama.yukleGerekirse();
                    }
                } catch (RuntimeException ignored) {
                    // istek geldiğinde yeniden denenir ve hata bildirilir
                }
            }
        });
    }

    /** Model yüklüyse gerçek motor, değilse deneme motoru. */
    private CeviriMotoru motor() {
        return llama.hazir() ? llama : deneme;
    }

    private final ITranslationService.Stub baglayici = new ITranslationService.Stub() {
        @Override
        public int apiVersion() {
            return 2;
        }

        @Override
        public boolean isModelReady() {
            return llama.hazir();
        }

        @Override
        public void translate(String istekId, String metin, String hedefDil, ITranslationCallback sonuc) {
            translateWithOption(istekId, metin, hedefDil, 0, sonuc);
        }

        @Override
        public void translateWithOption(final String istekId, final String metin, final String hedefDil,
                                   int secenek, final ITranslationCallback sonuc) {
            if (sonuc == null) return;
            final boolean alternatif = secenek == ITranslationService.OPTION_ALTERNATIVE;
            if (istekId == null || metin == null || hedefDil == null
                    || (secenek != 0 && !alternatif)
                    || !hedefDil.matches("[A-Za-z ()-]{2,40}")) {
                hataBildir(sonuc, istekId, ITranslationService.ERROR_INVALID);
                return;
            }
            if (metin.length() > AZAMI_KARAKTER) {
                hataBildir(sonuc, istekId, ITranslationService.ERROR_TOO_LONG);
                return;
            }
            final String anahtar = Binder.getCallingUid() + ":" + istekId;
            if (!bekleyen.add(anahtar)) {
                hataBildir(sonuc, istekId, ITranslationService.ERROR_INVALID);
                return;
            }
            try {
                sira.execute(new Runnable() {
                    @Override
                    public void run() {
                        isle(anahtar, istekId, metin, hedefDil, alternatif, sonuc);
                    }
                });
            } catch (RejectedExecutionException e) {
                bekleyen.remove(anahtar);
                hataBildir(sonuc, istekId, ITranslationService.ERROR_BUSY);
            }
        }

        @Override
        public void cancel(String istekId) {
            bekleyen.remove(Binder.getCallingUid() + ":" + istekId);
        }
    };

    private void isle(final String anahtar, final String istekId, String metin,
                      String hedefDil, boolean alternatif, final ITranslationCallback sonuc) {
        onPlan.isBasladi();
        try {
            if (!bekleyen.contains(anahtar)) return;
            if (llama.hazir() && !llama.yuklu()) BellekPlani.yuklemedenOnce(this, "ceviri");
            motor().cevir(metin, hedefDil, alternatif, new CeviriMotoru.Akis() {
                @Override
                public boolean parca(String p) {
                    if (!bekleyen.contains(anahtar)) return false;
                    try {
                        sonuc.onPartial(istekId, p);
                        return true;
                    } catch (RemoteException e) {
                        bekleyen.remove(anahtar); // istemci kapanmış
                        return false;
                    }
                }
            });
            if (bekleyen.contains(anahtar)) sonuc.onDone(istekId);
        } catch (RemoteException e) {
            // istemci kapanmış, yapılacak bir şey yok
        } catch (IllegalArgumentException e) {
            hataBildir(sonuc, istekId, ITranslationService.ERROR_TOO_LONG);
        } catch (RuntimeException e) {
            hataBildir(sonuc, istekId, ITranslationService.ERROR_ENGINE);
        } finally {
            bekleyen.remove(anahtar);
            onPlan.isBitti();
        }
    }

    private static void hataBildir(ITranslationCallback sonuc, String istekId, int kod) {
        try {
            sonuc.onError(istekId, kod);
        } catch (RemoteException ignored) {
            // istemci kapanmış
        }
    }

    /** İstemci istekten önce startForegroundService çağırır: iş sürerken ön planda kal (bkz. OnPlan). */
    @Override
    public int onStartCommand(Intent intent, int bayrak, int baslatma) {
        onPlan.baslatildi(baslatma);
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return baglayici;
    }

    /** Sırada iş yoksa modeli bırakır; iş varsa (model gerekecek) dokunmaz. Süren iş bitince çalışır. */
    private void modeliBirak() {
        try {
            sira.execute(new Runnable() {
                @Override
                public void run() {
                    if (sira.getQueue().isEmpty() && bekleyen.isEmpty()) llama.kapat();
                }
            });
        } catch (RejectedExecutionException ignored) {
            // sıra dolu: model zaten kullanılıyor
        }
    }

    @Override
    public void onDestroy() {
        if (birakDinleyici != null) unregisterReceiver(birakDinleyici);
        bekleyen.clear(); // süren üretim durur
        sira.getQueue().clear();
        sira.execute(new Runnable() {
            @Override
            public void run() {
                llama.kapat();
            }
        });
        sira.shutdown();
        super.onDestroy();
    }
}
