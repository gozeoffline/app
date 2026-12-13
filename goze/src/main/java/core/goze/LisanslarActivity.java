package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/**
 * Lisanslar: NOTICE (Goze, llama.cpp, Inter, modeller) ve tam metinler. Dosyalar derlemede kökten kopyalanır
 * (goze/build.gradle, lisanslariKopyala); Inter'in lisansı yazı dosyalarının yanında.
 */
public class LisanslarActivity extends Activity {
    private static final String[][] METINLER = {
            {"NOTICE", "lisanslar/NOTICE"},
            {"Apache License 2.0 · Goze, Material Icons, Hy-MT3, Gemma 4", "lisanslar/Apache-2.0.txt"},
            {"MIT · llama.cpp, ggml", "lisanslar/llama.cpp-MIT.txt"},
            {"MIT · llamafile", "lisanslar/llamafile-MIT.txt"},
            {"MIT · YaRN", "lisanslar/yarn-MIT.txt"},
            {"SIL Open Font License 1.1 · Inter", "yazi/INTER_LISANS.txt"},
    };

    @Override
    protected void onCreate(Bundle durum) {
        Gorunum.etkinlik(this);
        super.onCreate(durum);
        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        int k = Gorunum.dp(this, Tema.L);
        kok.setPadding(k, Gorunum.dp(this, Tema.S), k, Gorunum.dp(this, Tema.X3));
        for (String[] m : METINLER) {
            TextView baslik = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, m[0]);
            baslik.setTextColor(Gorunum.t().yaziSoluk);
            baslik.setPadding(0, Gorunum.dp(this, Tema.XXL), 0, Gorunum.dp(this, Tema.S));
            kok.addView(baslik);
            String s = oku(m[1]);
            TextView metin = Gorunum.yazi(this, Tema.Stil.GOVDE_K, m[1].endsWith("NOTICE") ? s.trim() : akit(s));
            Gorunum.icerikYonu(metin);
            metin.setTextIsSelectable(true);
            kok.addView(metin);
        }
        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(kok);
        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        ekran.addView(new Gorunum.UstCubuk(this, getString(R.string.lisanslar)).gorunum);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);
    }

    private String oku(String yol) {
        try (InputStream g = getAssets().open(yol)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] tampon = new byte[8192];
            for (int n; (n = g.read(tampon)) > 0; ) b.write(tampon, 0, n);
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return getString(R.string.dosya_bulunamadi, yol);
        }
    }

    /**
     * Lisans metinleri 80 sütunda elle bölünmüş; telefonda satırlar yarım kalmasın diye paragraf içindeki satır
     * sonları boşluk olur. Boş satırdan ve madde başından ("- ", "1.", "1)", "(a)") sonra yeni satır kalır.
     * NOTICE akıtılmaz (satırları bilerek kısa).
     */
    static String akit(String s) {
        String[] satirlar = s.replace("\r", "").split("\n", -1);
        StringBuilder b = new StringBuilder();
        boolean oncekiBos = true;
        for (String ham : satirlar) {
            String t = ham.trim();
            if (t.isEmpty()) {
                if (!oncekiBos) b.append("\n\n");
                oncekiBos = true;
                continue;
            }
            boolean yeni = oncekiBos || t.startsWith("- ") || t.matches("^(\\d+[.)]|\\([a-z0-9]+\\)).*");
            if (!yeni) b.append(' ');
            else if (!oncekiBos) b.append('\n');
            b.append(t.replaceAll(" {2,}", " "));
            oncekiBos = false;
        }
        return b.toString().trim();
    }
}
