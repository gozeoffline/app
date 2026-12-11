package core.goze.ask;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Yalnız debug: silinen sohbetin veritabanı dosyalarında iz bırakmadığını sınar. Kullanıcı sohbetlerine dokunmaz.
 *   adb shell am start -n core.goze.ask/.SilmeSinamaActivity
 * Sonuç: files/silme_sinama.txt
 */
public class SilmeSinamaActivity extends Activity {
    @Override
    protected void onCreate(Bundle kayit) {
        super.onCreate(kayit);
        TextView t = new TextView(this);
        setContentView(t);
        StringBuilder s = new StringBuilder();
        try {
            SohbetDeposu depo = SohbetDeposu.al(this);
            String isaret = "GOZE-SINAMA-" + System.nanoTime();
            long id = depo.yeniSohbet("başlık " + isaret);
            depo.mesajEkle(id, "user", "soru " + isaret + " çok gizli bir metin");
            long cevap = depo.mesajEkle(id, "assistant", "cevap " + isaret + " yine gizli");
            s.append("eklendi, dosyada: ").append(say(isaret)).append('\n');
            depo.mesajSil(cevap); // "Yeniden üret" yolu
            s.append("cevap silindi, dosyada: ").append(say("cevap " + isaret)).append('\n');
            depo.sohbetSil(id);
            s.append("sohbet silindi, dosyada: ").append(say(isaret)).append('\n');
        } catch (Exception e) {
            s.append("HATA ").append(e);
        }
        t.setText(s);
        try (FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "silme_sinama.txt"))) {
            o.write(s.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // ekranda da yazıyor
        }
    }

    /** Veritabanı klasöründeki tüm dosyalarda işaretin kaç kez geçtiği. */
    private int say(String isaret) throws IOException {
        byte[] aranan = isaret.getBytes(StandardCharsets.UTF_8);
        int n = 0;
        File[] dosyalar = getDatabasePath("ask.db").getParentFile().listFiles();
        if (dosyalar == null) return -1;
        for (File f : dosyalar) {
            byte[] b = new byte[(int) f.length()];
            try (FileInputStream g = new FileInputStream(f)) {
                int o = 0;
                while (o < b.length) {
                    int r = g.read(b, o, b.length - o);
                    if (r < 0) break;
                    o += r;
                }
            }
            outer:
            for (int i = 0; i + aranan.length <= b.length; i++) {
                for (int j = 0; j < aranan.length; j++) if (b[i + j] != aranan[j]) continue outer;
                n++;
            }
        }
        return n;
    }
}
