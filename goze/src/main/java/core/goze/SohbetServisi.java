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

import core.goze.api.IChatService;
import core.goze.api.IChatCallback;

/**
 * Genel sohbet (Goze Sor). Ayrı süreçte (":sohbet") çalışır; çeviri modeliyle aynı belleği paylaşmaz.
 * Konuşmalar burada saklanmaz ve loglanmaz: geçmiş istemcide durur, her istekte yeniden gönderilir.
 */
public class SohbetServisi extends Service {
    static final String MODEL = "sohbet.gguf";
    private static final int AZAMI_MESAJ = 400;
    private static final int AZAMI_KARAKTER = 200_000; // Binder sınırı (1 MB) altında kalsın
    private static final int AZAMI_CEVAP = 1024;       // belirteç

    private LlamaMotor llama;
    private File model;
    private final ThreadPoolExecutor sira = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(4));
    private final OnPlan onPlan = new OnPlan(this, 2, R.string.bildirim_sor);
    private final Set<String> bekleyen =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** Tek model kuralında öteki servisin "modelini bırak" haberi (BellekPlani). */
    private BroadcastReceiver birakDinleyici;

    @Override
    public void onCreate() {
        super.onCreate();
        birakDinleyici = BellekPlani.dinle(this, "sohbet", new Runnable() {
            @Override
            public void run() {
                modeliBirak();
            }
        });
        model = new File(getFilesDir(), MODEL);
        llama = new LlamaMotor(model);
        // Uygulama bağlanır bağlanmaz modeli yükle: kullanıcı yazarken yükleme biter (~5 sn).
        // Tek iş parçacıklı sıra: gelen istek yüklemenin arkasında bekler.
        sira.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (llama.hazir()) {
                        if (!llama.yuklu()) BellekPlani.yuklemedenOnce(SohbetServisi.this, "sohbet");
                        llama.yukleGerekirse();
                    }
                } catch (RuntimeException ignored) {
                    // istek geldiğinde yeniden denenir ve hata bildirilir
                }
            }
        });
    }

    private final IChatService.Stub baglayici = new IChatService.Stub() {
        @Override
        public int apiVersion() {
            return 1;
        }

        @Override
        public boolean isModelReady() {
            return llama.hazir();
        }

        @Override
        public String modelName() {
            ModelBilgisi b = model.exists() ? ModelBilgisi.oku(model) : null;
            if (b == null) return "";
            String ad = b.al("ad");
            return ad.isEmpty() ? b.ozgunAd() : ad;
        }

        @Override
        public void chat(final String istekId, String[] roller, String[] icerikler,
                           final IChatCallback sonuc) {
            if (sonuc == null) return;
            if (istekId == null || !gecerli(roller, icerikler)) {
                hataBildir(sonuc, istekId, IChatService.ERROR_INVALID);
                return;
            }
            if (!llama.hazir()) {
                hataBildir(sonuc, istekId, IChatService.ERROR_NO_MODEL);
                return;
            }
            final String anahtar = Binder.getCallingUid() + ":" + istekId;
            if (!bekleyen.add(anahtar)) {
                hataBildir(sonuc, istekId, IChatService.ERROR_INVALID);
                return;
            }
            final String[] r = roller.clone();
            final String[] c = icerikler.clone();
            try {
                sira.execute(new Runnable() {
                    @Override
                    public void run() {
                        isle(anahtar, istekId, r, c, sonuc);
                    }
                });
            } catch (RejectedExecutionException e) {
                bekleyen.remove(anahtar);
                hataBildir(sonuc, istekId, IChatService.ERROR_BUSY);
            }
        }

        @Override
        public void cancel(String istekId) {
            bekleyen.remove(Binder.getCallingUid() + ":" + istekId);
        }
    };

    /** Sistem mesajı yalnız başta; son mesaj kullanıcının; boyut sınırları. */
    private static boolean gecerli(String[] roller, String[] icerikler) {
        if (roller == null || icerikler == null || roller.length != icerikler.length
                || roller.length == 0 || roller.length > AZAMI_MESAJ) {
            return false;
        }
        long toplam = 0;
        for (int i = 0; i < roller.length; i++) {
            String r = roller[i];
            if (r == null || icerikler[i] == null) return false;
            boolean uygun = "user".equals(r) || "assistant".equals(r) || ("system".equals(r) && i == 0);
            if (!uygun) return false;
            toplam += icerikler[i].length();
        }
        return toplam <= AZAMI_KARAKTER && "user".equals(roller[roller.length - 1]);
    }

    private void isle(final String anahtar, final String istekId, String[] roller, String[] icerikler,
                      final IChatCallback sonuc) {
        onPlan.isBasladi();
        try {
            if (!bekleyen.contains(anahtar)) return;
            if (!llama.yuklu()) BellekPlani.yuklemedenOnce(this, "sohbet");
            boolean yarim = llama.sohbet(roller, icerikler, AZAMI_CEVAP, new CeviriMotoru.Akis() {
                @Override
                public boolean parca(String p) {
                    if (!bekleyen.contains(anahtar)) return false;
                    if (p.isEmpty()) return true; // yalnız iptal denetimi
                    try {
                        sonuc.onPartial(istekId, p);
                        return true;
                    } catch (RemoteException e) {
                        bekleyen.remove(anahtar); // istemci kapanmış
                        return false;
                    }
                }
            });
            if (bekleyen.contains(anahtar)) sonuc.onDone(istekId, yarim);
        } catch (RemoteException e) {
            // istemci kapanmış
        } catch (IllegalArgumentException e) {
            hataBildir(sonuc, istekId, IChatService.ERROR_TOO_LONG);
        } catch (RuntimeException e) {
            hataBildir(sonuc, istekId, IChatService.ERROR_ENGINE);
        } finally {
            bekleyen.remove(anahtar);
            onPlan.isBitti();
        }
    }

    private static void hataBildir(IChatCallback sonuc, String istekId, int kod) {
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
        bekleyen.clear();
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
