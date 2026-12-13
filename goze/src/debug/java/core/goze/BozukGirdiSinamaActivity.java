package core.goze;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Yalnız debug: bozuk model başlıklarını (files/sinama/*.gguf) ve bozuk uzun satırları dener. Sonuç satır satır
 * files/sinama/bozuk.txt'ye yazılır; süreç düşerse son satır nerede düştüğünü gösterir. Ayrı süreçte çalışır.
 * adb shell am start -n core.goze/.BozukGirdiSinamaActivity --ei uzunluk 64000
 */
public class BozukGirdiSinamaActivity extends Activity {

    @Override
    protected void onCreate(Bundle durum) {
        super.onCreate(durum);
        File dizin = new File(getFilesDir(), "sinama");
        try (FileOutputStream o = new FileOutputStream(new File(dizin, "bozuk.txt"))) {
            File[] dosyalar = dizin.listFiles();
            if (dosyalar != null) {
                Arrays.sort(dosyalar);
                for (File d : dosyalar) {
                    if (!d.getName().endsWith(".gguf")) continue;
                    yaz(o, d.getName() + ": ");
                    ModelBilgisi b = ModelBilgisi.oku(d);
                    yaz(o, b == null ? "okunamadi\n" : "ad=[" + b.al("ad") + "] katman=" + b.sayi("katman")
                            + " tensor=" + b.sayi("tensor") + " dosya=[" + b.ozgunAd() + "]\n");
                }
            }
            // Sohbet ve kart metni; Bicim başka pakette ve dışarıya kapalı.
            Method bicimle = Class.forName("core.goze.ask.Bicim")
                    .getDeclaredMethod("bicimle", Context.class, CharSequence.class);
            bicimle.setAccessible(true);
            // Sıradan bir metnin biçimleri: "tür bas-son [parça]"
            android.text.Spanned ornek = (android.text.Spanned) bicimle.invoke(null, this,
                    "# Deprem\n- **Çök**, `kapan`, tutun\n2 * 3 ve ** tek\n```\nblok **x**\n```\nson <b>söz</b>");
            yaz(o, ornek.toString().replace("\n", "|") + "\n");
            for (Object b : ornek.getSpans(0, ornek.length(), Object.class)) {
                int bas = ornek.getSpanStart(b);
                int son = ornek.getSpanEnd(b);
                yaz(o, "  " + b.getClass().getSimpleName() + " " + bas + "-" + son + " ["
                        + ornek.subSequence(bas, son) + "]\n");
            }
            int uzunluk = getIntent().getIntExtra("uzunluk", 32_000);
            for (String parca : new String[]{"<a", "<button>", "</button", "*  ", "** ", "`a` ", "- a\n", "# a\n", "\n", "kelime "}) {
                StringBuilder s = new StringBuilder(parca.equals("*  ") ? "* " : "");
                while (s.length() < uzunluk) s.append(parca.equals("*  ") ? "  " : parca);
                yaz(o, "[" + parca.replace("\n", "\\n") + "] ");
                long t = SystemClock.elapsedRealtime();
                CharSequence c = (CharSequence) bicimle.invoke(null, this, s);
                yaz(o, "bicim " + (SystemClock.elapsedRealtime() - t) + " ms, ");
                t = SystemClock.elapsedRealtime();
                TextView g = new TextView(this);
                g.setText(c);
                g.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
                yaz(o, "yerlesim " + (SystemClock.elapsedRealtime() - t) + " ms, " + c.length() + " karakter\n");
            }
            yaz(o, "bitti\n");
        } catch (Exception e) {
            Log.e("GozeSinama", "bozuk girdi", e);
        }
        finish();
    }

    private static void yaz(FileOutputStream o, String s) throws IOException {
        o.write(s.getBytes(StandardCharsets.UTF_8));
        o.getFD().sync();
    }
}
