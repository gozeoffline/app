package core.goze.ask;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Yalnız debug: files/sinama/*.zip paketlerini içe aktarır, sonucu files/sinama/sonuc.txt'ye yazar, eklenenleri
 * kaldırır (seçimi değiştirmez). Gömülü paketin talimatını eski sabit istemle (eski_istem.txt) karşılaştırır.
 * adb shell am start -n core.goze/core.goze.ask.PaketSinamaActivity
 */
public class PaketSinamaActivity extends Activity {
    @Override
    protected void onCreate(Bundle kayit) {
        super.onCreate(kayit);
        File dizin = new File(getFilesDir(), "sinama");
        StringBuilder s = new StringBuilder();
        String onceki = PaketDeposu.secili(this).kimlik;
        try {
            Paket g = PaketDeposu.gomulu(this);
            s.append("gomulu ").append(g.kimlik).append(" oneri=").append(g.oneriler.size())
                    .append(" kart=").append(g.kartlar.size()).append('\n');
            File eski = new File(dizin, "eski_istem.txt");
            if (eski.isFile()) {
                String e;
                try (InputStream in = new FileInputStream(eski)) {
                    e = Paket.oku(in, 1 << 20);
                }
                String on = "You are " + getString(core.goze.R.string.sor_adi) + ", a helpful assistant that runs fully offline on the user's phone."
                        + " Always answer in the language of the user's last message." + g.talimatEki()
                        + " The app (not you)";
                s.append("istem_ayni=").append(e.startsWith(on)).append('\n');
            }
            File[] zipler = dizin.listFiles();
            if (zipler != null) {
                Arrays.sort(zipler);
                for (File z : zipler) {
                    if (!z.getName().endsWith(".zip")) continue;
                    s.append(z.getName()).append(": ");
                    try (InputStream in = new FileInputStream(z)) {
                        Paket p = PaketDeposu.iceAktar(this, in);
                        s.append("EKLENDI ").append(p.kimlik).append(" kart=").append(p.kartlar.size());
                        if (!p.kartlar.isEmpty()) {
                            String m = p.kartMetni(this, p.kartlar.get(0));
                            s.append(" ilk_kart_uzunluk=").append(m.length());
                        }
                        s.append(" listede=").append(PaketDeposu.bul(this, p.kimlik) != null);
                        PaketDeposu.kaldir(this, p.kimlik);
                        s.append(" kaldirildi=").append(PaketDeposu.bul(this, p.kimlik) == null);
                    } catch (Paket.Hata h) {
                        s.append("RED ").append(h.getMessage());
                    }
                    s.append('\n');
                }
            }
            String[] artik = new File(getFilesDir(), "paketler").list();
            s.append("kalan_paket=").append(artik == null ? 0 : artik.length).append('\n');
            s.append("secili_degismedi=").append(onceki.equals(PaketDeposu.secili(this).kimlik)).append('\n');
        } catch (Throwable t) {
            s.append("HATA ").append(Log.getStackTraceString(t));
        }
        try (FileOutputStream o = new FileOutputStream(new File(dizin, "sonuc.txt"))) {
            o.write(s.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // logcat'te de var
        }
        Log.i("PaketSinama", s.toString());
        finish();
    }
}
