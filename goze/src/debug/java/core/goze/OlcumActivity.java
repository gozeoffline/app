package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Yalnız debug derlemesinde: hız, bellek ve kalite ölçümü. Bilgisayardan başlatılır:
 *   adb shell am start -n core.goze/.OlcumActivity --es etiket ad --ez acgozlu true --ei baglam 2048
 * Girdi: files/olcum_girdi.txt, her satır "HedefDil<TAB>metin".
 * Çıktı: files/olcum_ETIKET.tsv; bitince files/olcum_ETIKET.bitti oluşur.
 */
public class OlcumActivity extends Activity {
    @Override
    protected void onCreate(Bundle kayit) {
        super.onCreate(kayit);
        final TextView yazi = new TextView(this);
        yazi.setPadding(48, 48, 48, 48);
        yazi.setText("Ölçüm sürüyor…");
        setContentView(yazi);

        final String etiket = getIntent().getStringExtra("etiket") == null
                ? "olcum" : getIntent().getStringExtra("etiket");
        final boolean acgozlu = getIntent().getBooleanExtra("acgozlu", false);
        final int baglam = getIntent().getIntExtra("baglam", LlamaMotor.VARSAYILAN_BAGLAM);
        final int is = getIntent().getIntExtra("is", 0);
        final File dizin = getFilesDir();

        new Thread(new Runnable() {
            @Override
            public void run() {
                final String sonuc = getIntent().getBooleanExtra("sohbet", false)
                        ? olcSohbet(dizin, etiket, baglam, is, getIntent().getIntExtra("isb", 0),
                                getIntent().getIntExtra("azami", 1024), getIntent().getStringExtra("sistem"),
                                getIntent().getStringExtra("model"), getIntent().getStringExtra("girdi"))
                        : olc(dizin, etiket, acgozlu, baglam, is);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        yazi.setText(sonuc);
                    }
                });
            }
        }, "goze-olcum").start();
    }

    private static String olc(File dizin, String etiket, boolean acgozlu, int baglam, int is) {
        File cikisDosyasi = new File(dizin, "olcum_" + etiket + ".tsv");
        LlamaMotor motor = new LlamaMotor(new File(dizin, PaylasimSaglayici.MODEL), baglam, is);
        try (PrintWriter cikis = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(cikisDosyasi), "UTF-8"))) {
            List<String[]> satirlar = girdiOku(new File(dizin, "olcum_girdi.txt"));

            long t0 = SystemClock.elapsedRealtime();
            motor.yukleGerekirse();
            long yukleme = SystemClock.elapsedRealtime() - t0;
            cikis.printf(Locale.ROOT, "#\tetiket=%s\tacgozlu=%b\tbaglam=%d\tis=%d\tyukleme_ms=%d\tpss_kb_yuklu=%d\tcpu=%s%n",
                    etiket, acgozlu, baglam, is, yukleme, Debug.getPss(), LlamaMotor.cpuBilgisi());
            cikis.println("no\tdil\tilk_parca_ms\ttoplam_ms\tparca\tparca_sn\tgirdi\tceviri");

            int no = 0;
            long enCokPss = 0;
            for (String[] s : satirlar) {
                no++;
                final StringBuilder ceviri = new StringBuilder();
                final long[] ilk = {0};
                final int[] parca = {0};
                final long bas = SystemClock.elapsedRealtime();
                String hata = "";
                try {
                    motor.cevir(s[1], s[0], !acgozlu, new CeviriMotoru.Akis() {
                        @Override
                        public boolean parca(String p) {
                            if (!p.isEmpty() && ilk[0] == 0) ilk[0] = SystemClock.elapsedRealtime();
                            if (ilk[0] != 0) parca[0]++;
                            ceviri.append(p);
                            return true;
                        }
                    });
                } catch (RuntimeException e) {
                    hata = "HATA: " + e.getMessage();
                }
                long son = SystemClock.elapsedRealtime();
                long ilkMs = ilk[0] == 0 ? -1 : ilk[0] - bas;
                double hiz = ilk[0] == 0 || son == ilk[0] ? 0 : parca[0] * 1000.0 / (son - ilk[0]);
                cikis.printf(Locale.ROOT, "%d\t%s\t%d\t%d\t%d\t%.1f\t%s\t%s%n", no, s[0], ilkMs, son - bas,
                        parca[0], hiz, tek(s[1]), hata.isEmpty() ? tek(ceviri.toString()) : hata);
                cikis.flush();
                enCokPss = Math.max(enCokPss, Debug.getPss());
            }
            cikis.printf(Locale.ROOT, "#\tpss_kb_en_cok=%d%n", enCokPss);
        } catch (Exception e) {
            return "Ölçüm başarısız: " + e;
        } finally {
            motor.kapat();
            try {
                new File(dizin, "olcum_" + etiket + ".bitti").createNewFile();
            } catch (Exception ignored) {
                // bilgisayar tarafı .tsv'ye de bakabilir
            }
        }
        return "Ölçüm bitti: " + cikisDosyasi.getName();
    }

    /**
     * Sohbet (Goze Sor) ölçümü: files/sohbet_girdi.txt'deki her satır aynı konuşmada bir soru;
     * "@yeniden" satırı son cevabı yeniden üretir. Önbellek çalışıyorsa sonraki turlarda ilk parça kısa kalır.
     */
    /** model: files/ altındaki dosya (yoksa sohbet.gguf); girdi: soru dosyası (yoksa sohbet_girdi.txt). */
    /** isb: istem işleme iş parçacığı (0: üretimle aynı); azami: cevap belirteç sınırı; sistem: talimat dosyası. */
    private static String olcSohbet(File dizin, String etiket, int baglam, int is, int isb, int azami,
                                    String sistemDosyasi, String modelAdi, String girdi) {
        File cikisDosyasi = new File(dizin, "olcum_" + etiket + ".tsv");
        LlamaMotor motor = new LlamaMotor(new File(dizin, modelAdi != null ? modelAdi : SohbetServisi.MODEL),
                baglam, is, isb);
        try (PrintWriter cikis = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(cikisDosyasi), "UTF-8"));
             BufferedReader r = new BufferedReader(new InputStreamReader(
                     new FileInputStream(new File(dizin, girdi != null ? girdi : "sohbet_girdi.txt")), "UTF-8"))) {
            long t0 = SystemClock.elapsedRealtime();
            motor.yukleGerekirse();
            cikis.printf(Locale.ROOT,
                    "#\tetiket=%s\tbaglam=%d\tis=%d\tisb=%d\tazami=%d\tyukleme_ms=%d\tpss_kb_yuklu=%d%n",
                    etiket, baglam, is, isb, azami, SystemClock.elapsedRealtime() - t0, Debug.getPss());
            cikis.println("tur\tilk_parca_ms\ttoplam_ms\tparca\tparca_sn\tyarim\tsoru\tcevap");
            List<String> roller = new ArrayList<>();
            List<String> icerik = new ArrayList<>();
            roller.add("system");
            icerik.add(sistemDosyasi != null ? metinOku(new File(dizin, sistemDosyasi))
                    : "You are Goze Sor, a helpful assistant that runs fully offline on the user's phone."
                    + " Always answer in the language of the user's last message. Be clear and concise.");
            String satir;
            int tur = 0;
            long enCokPss = 0;
            while ((satir = r.readLine()) != null) {
                satir = satir.trim();
                if (satir.isEmpty() || satir.startsWith("#")) continue;
                if (satir.equals("@isit")) { // Ask'ın ısınması: boş soruyla talimatı işlet, ilk parçada dur
                    long b0 = SystemClock.elapsedRealtime();
                    roller.add("user");
                    icerik.add("");
                    try {
                        motor.sohbet(roller.toArray(new String[0]), icerik.toArray(new String[0]), 1,
                                new CeviriMotoru.Akis() {
                                    @Override
                                    public boolean parca(String p) {
                                        return true;
                                    }
                                });
                    } catch (RuntimeException ignored) {
                        // ölçümde yalnız süre önemli
                    }
                    roller.remove(roller.size() - 1);
                    icerik.remove(icerik.size() - 1);
                    cikis.printf(Locale.ROOT, "#\tisinma_ms=%d%n", SystemClock.elapsedRealtime() - b0);
                    continue;
                }
                if (satir.equals("@yeni")) { // yeni sohbet: yalnız sistem mesajı kalır
                    while (roller.size() > 1) {
                        roller.remove(roller.size() - 1);
                        icerik.remove(icerik.size() - 1);
                    }
                    continue;
                }
                tur++;
                if (satir.equals("@yeniden")) {
                    roller.remove(roller.size() - 1);
                    satir = icerik.remove(icerik.size() - 1).isEmpty() ? "" : "@yeniden";
                } else {
                    roller.add("user");
                    icerik.add(satir);
                }
                final StringBuilder cevap = new StringBuilder();
                final long[] ilk = {0};
                final int[] parca = {0};
                final long bas = SystemClock.elapsedRealtime();
                boolean yarim = false;
                try {
                    yarim = motor.sohbet(roller.toArray(new String[0]), icerik.toArray(new String[0]), azami,
                            new CeviriMotoru.Akis() {
                                @Override
                                public boolean parca(String p) {
                                    if (!p.isEmpty() && ilk[0] == 0) ilk[0] = SystemClock.elapsedRealtime();
                                    if (ilk[0] != 0) parca[0]++;
                                    cevap.append(p);
                                    return true;
                                }
                            });
                } catch (RuntimeException e) {
                    cevap.append("HATA: ").append(e.getMessage());
                }
                long son = SystemClock.elapsedRealtime();
                double hiz = ilk[0] == 0 || son == ilk[0] ? 0 : parca[0] * 1000.0 / (son - ilk[0]);
                cikis.printf(Locale.ROOT, "%d\t%d\t%d\t%d\t%.1f\t%b\t%s\t%s%n", tur,
                        ilk[0] == 0 ? -1 : ilk[0] - bas, son - bas, parca[0], hiz, yarim, tek(satir),
                        tek(cevap.toString()));
                cikis.flush();
                roller.add("assistant");
                icerik.add(cevap.toString().trim());
                enCokPss = Math.max(enCokPss, Debug.getPss());
            }
            cikis.printf(Locale.ROOT, "#\tpss_kb_en_cok=%d%n", enCokPss);
        } catch (Exception e) {
            return "Ölçüm başarısız: " + e;
        } finally {
            motor.kapat();
            try {
                new File(dizin, "olcum_" + etiket + ".bitti").createNewFile();
            } catch (Exception ignored) {
                // bilgisayar tarafı .tsv'ye de bakabilir
            }
        }
        return "Ölçüm bitti: " + cikisDosyasi.getName();
    }

    private static List<String[]> girdiOku(File dosya) throws Exception {
        List<String[]> liste = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(dosya), "UTF-8"))) {
            String satir;
            while ((satir = r.readLine()) != null) {
                int sekme = satir.indexOf('\t');
                if (satir.trim().isEmpty() || satir.startsWith("#") || sekme < 0) continue;
                liste.add(new String[] {satir.substring(0, sekme), satir.substring(sekme + 1)});
            }
        }
        return liste;
    }

    /** TSV için tek satıra indirir. */
    private static String tek(String s) {
        return s.replace("\t", " ").replace("\r", " ").replace("\n", " / ").trim();
    }

    private static String metinOku(File f) throws java.io.IOException {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream g = new FileInputStream(f)) {
            int n = 0;
            while (n < b.length) {
                int k = g.read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
        }
        return new String(b, "UTF-8").trim();
    }
}
