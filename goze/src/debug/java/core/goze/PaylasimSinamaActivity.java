package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Yalnız debug: Wi-Fi paylaşım sunucusunu ekran açmadan başlatır (adb forward ile bilgisayardan sınamak için).
 * adb shell am start -n core.goze/.PaylasimSinamaActivity --es kod 123456 ; 10 dakika sonra kendi kapanır.
 */
public class PaylasimSinamaActivity extends Activity {
    private static YerelSunucu sunucu;

    @Override
    protected void onCreate(Bundle durum) {
        super.onCreate(durum);
        String kod = getIntent().getStringExtra("kod");
        if (kod == null) kod = "123456";
        if (sunucu != null) sunucu.durdur();
        try {
            sunucu = new YerelSunucu(this, 8765, kod, PaylasimSaglayici.dosyalar(this));
            Log.i("GozeSinama", "paylasim acik: " + PaylasimSaglayici.dosyalar(this).keySet());
            final YerelSunucu bu = sunucu;
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    bu.durdur();
                    if (sunucu == bu) sunucu = null;
                }
            }, 10 * 60 * 1000);
        } catch (Exception e) {
            Log.e("GozeSinama", "paylasim acilamadi", e);
        }
        finish();
    }
}
