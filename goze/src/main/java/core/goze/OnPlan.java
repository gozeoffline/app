package core.goze;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import core.goze.tema.Dil;

/**
 * İş sürerken servisi bildirimli ön plana alır. Neden: Core ekranda değil; pil modunda MIUI arka plandaki
 * uygulamayı binder çağrısından ~5 sn sonra donduruyor (GreezeManager "FZ"), cevap yarıda kalıyordu. Android de
 * arka plandaki süreci yavaş çekirdeklere alıyordu (8,4 → 2,1 parça/sn).
 *
 * Arka plandaki uygulama kendini ön plana alamaz (Android 12+); bu yüzden ekrandaki istemci istekten hemen önce
 * startForegroundService ile servisi başlatır, onStartCommand burada ön plana geçer. İş bitince kısa bir süre
 * sonra (sıradaki istek gelebilir) bildirim kalkar. İstemci başlatmazsa servis eskisi gibi yalnız bağlı çalışır.
 */
final class OnPlan {
    private static final String KANAL = "isler";
    private static final long BEKLE_MS = 3000;

    private final Service servis;
    private final int kimlik;
    private final int metin;
    private final Handler ana = new Handler(Looper.getMainLooper());
    private int suren;
    private int sonBaslatma = -1;
    private boolean onde;

    private final Runnable birak = new Runnable() {
        @Override
        public void run() {
            synchronized (OnPlan.this) {
                if (suren > 0 || !onde) return;
                onde = false;
                if (Build.VERSION.SDK_INT >= 24) servis.stopForeground(Service.STOP_FOREGROUND_REMOVE);
                else servis.stopForeground(true);
                // Yalnız son başlatma buysa durur; servis bağlı kaldıkça zaten yaşar.
                servis.stopSelfResult(sonBaslatma);
            }
        }
    };

    /** metin: bildirim yazısının kaynak kimliği (alan başlatılırken servisin bağlamı henüz yok). */
    OnPlan(Service servis, int kimlik, int metin) {
        this.servis = servis;
        this.kimlik = kimlik;
        this.metin = metin;
    }

    /** onStartCommand'dan: istemci startForegroundService ile başlattı; ön plana geçmek zorunlu. */
    synchronized void baslatildi(int baslatma) {
        sonBaslatma = baslatma;
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                servis.startForeground(kimlik, bildirim(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                servis.startForeground(kimlik, bildirim());
            }
            onde = true;
        } catch (RuntimeException e) {
            // sistem izin vermedi: servis bağlı olarak sürer (eski davranış)
        }
        ana.removeCallbacks(birak);
        if (suren == 0) ana.postDelayed(birak, BEKLE_MS);
    }

    synchronized void isBasladi() {
        suren++;
        ana.removeCallbacks(birak);
    }

    synchronized void isBitti() {
        if (suren > 0) suren--;
        if (suren == 0) ana.postDelayed(birak, BEKLE_MS);
    }

    private Notification bildirim() {
        Dil.uygula(servis); // Android 7–12: ayrı süreçte seçili dil
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager y = servis.getSystemService(NotificationManager.class);
            // Her seferinde: ad ve açıklama uygulamanın o anki dilinde güncellenir.
            NotificationChannel k = new NotificationChannel(KANAL, servis.getString(R.string.kanal_adi),
                    NotificationManager.IMPORTANCE_LOW);
            k.setDescription(servis.getString(R.string.kanal_aciklama));
            k.setShowBadge(false);
            y.createNotificationChannel(k);
            b = new Notification.Builder(servis, KANAL);
        } else {
            b = new Notification.Builder(servis);
        }
        b.setSmallIcon(R.drawable.amblem_core)
                .setContentTitle("Goze")
                .setContentText(servis.getString(metin))
                .setOngoing(true)
                .setShowWhen(false);
        return b.build();
    }
}
