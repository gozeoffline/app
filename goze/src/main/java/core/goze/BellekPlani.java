package core.goze;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import java.io.File;

/**
 * İki model birlikte bellekte (çeviri ~1,5 GB + sohbet ~1,75 GB PSS) düşük RAM'li telefonda sistemin uygulamayı
 * kapatmasına yol açar. Toplam belleği 7 GiB'ten az telefonlarda (6 GB ve altı) tek model kuralı: bir servis modelini
 * yüklemeden önce ötekine haber verir; öteki boştaysa modelini hemen, meşgulse işi bitince bırakır. Bırakılan model
 * gerektiğinde yeniden yüklenir (~4–5 sn). 8 GB ve üstünde iki model birlikte kalır (geçişte bekleme olmasın).
 * Ölçüm için elle açmak: files/bellek_tek_model dosyası.
 */
public final class BellekPlani {
    private static final String BIRAK = "core.goze.action.RELEASE_MODEL";
    private static final String KIM = "kim";
    /** Yalnız bu uygulamanın gönderebildiği ve alabildiği yayın (imza düzeyi izin). */
    private static final String IZIN = "core.goze.permission.INTERNAL";
    private static final long SINIR = 7L << 30;

    private BellekPlani() {
    }

    public static boolean tekModel(Context c) {
        if (new File(c.getFilesDir(), "bellek_tek_model").exists()) return true;
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        if (am.isLowRamDevice()) return true;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(m);
        return m.totalMem > 0 && m.totalMem < SINIR;
    }

    /** Model yüklenmeden hemen önce çağrılır (servisin iş parçacığında). */
    static void yuklemedenOnce(Context c, String kim) {
        if (!tekModel(c)) return;
        c.sendBroadcast(new Intent(BIRAK).setPackage(c.getPackageName()).putExtra(KIM, kim), IZIN);
    }

    /** Öteki servisin haberini dinler (kendi haberini yok sayar); servis kapanırken unregisterReceiver edilir. */
    static BroadcastReceiver dinle(Context c, final String kim, final Runnable birak) {
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context x, Intent i) {
                if (!kim.equals(i.getStringExtra(KIM))) birak.run();
            }
        };
        IntentFilter f = new IntentFilter(BIRAK);
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(r, f, IZIN, null, Context.RECEIVER_NOT_EXPORTED);
        else c.registerReceiver(r, f, IZIN, null);
        return r;
    }
}
