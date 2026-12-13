package core.goze;

import android.content.Context;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.text.TextUtils;
import android.view.View;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import core.goze.tema.Dil;
import core.goze.tema.Tema;
import core.goze.tema.WebTema;

/**
 * Yalnızca verilen dosyaları sunan küçük HTTP sunucusu; yarım kalan indirme devam eder (Range).
 * Kök sayfa Goze temasıyla (WebTema) kurulum adımlarını gösterir; yazı dosyaları uygulamanın varlıklarından.
 */
public class YerelSunucu {
    private final AssetManager varliklar;
    private final ServerSocket soket;
    private final String kok;
    private final Map<String, File> dosyalar;
    private final ExecutorService havuz = Executors.newFixedThreadPool(16);
    /** Aynı anda açık bağlantı ve istek başına başlık satırı sınırı: ağdaki biri telefonun belleğini dolduramasın. */
    private static final int AZAMI_BAGLANTI = 64;
    private static final int AZAMI_BASLIK = 100;
    private final Set<Socket> acik =
            Collections.newSetFromMap(new ConcurrentHashMap<Socket, Boolean>());

    /** Sayfa ve özet metinleri için (uygulamanın dilinde). */
    private final Context baglam;
    /** Dil kodu → o dilde kaynaklar (Wi-Fi sayfası alıcının dilinde). */
    private final Map<String, Context> sayfaBaglamlari = new java.util.concurrent.ConcurrentHashMap<>();

    public YerelSunucu(Context c, int port, String kod, Map<String, File> dosyalar) throws IOException {
        this.baglam = c.getApplicationContext();
        this.varliklar = c.getApplicationContext().getAssets();
        // Yerel ağda şifresiz HTTP bilinçli: yerel IP'ye güvenilir sertifika verilmez, bütünlüğü SHA-256 sağlar.
        this.soket = new ServerSocket(port); // nosemgrep: java.lang.security.audit.crypto.unencrypted-socket.unencrypted-socket
        this.kok = "/" + kod + "/";
        this.dosyalar = dosyalar;
        new Thread(new Runnable() {
            @Override
            public void run() {
                dinle();
            }
        }).start();
    }

    public void durdur() {
        try {
            soket.close();
            for (Socket s : acik) s.close();
        } catch (IOException ignored) {
            // kapanıyoruz
        }
        havuz.shutdownNow();
    }

    private void dinle() {
        while (!soket.isClosed()) {
            try {
                final Socket s = soket.accept();
                if (acik.size() >= AZAMI_BAGLANTI || !AgKurallari.kabul(s)) {
                    s.close();
                    continue;
                }
                acik.add(s);
                havuz.execute(new Runnable() {
                    @Override
                    public void run() {
                        hizmet(s);
                    }
                });
            } catch (IOException | RejectedExecutionException e) {
                return;
            }
        }
    }

    private void hizmet(Socket s) {
        try (Socket baglanti = s) {
            baglanti.setSoTimeout(15000);
            InputStream giris = new BufferedInputStream(baglanti.getInputStream());
            String istek = AgKurallari.satir(giris);
            String aralik = null;
            String dilBasligi = "";
            String satir;
            int satirSayisi = 0;
            while (!(satir = AgKurallari.satir(giris)).isEmpty()) {
                if (++satirSayisi > AZAMI_BASLIK) return;
                if (satir.regionMatches(true, 0, "Range:", 0, 6)) aralik = satir.substring(6).trim();
                else if (satir.regionMatches(true, 0, "Accept-Language:", 0, 16)) dilBasligi = satir.substring(16).trim();
            }
            String[] p = istek.split(" ");
            if (p.length < 2) return;
            boolean govdesiz = p[0].equals("HEAD");
            String ip = baglanti.getInetAddress().getHostAddress();
            OutputStream cikis = baglanti.getOutputStream();
            if (!govdesiz && !p[0].equals("GET")) {
                baslik(cikis, "405 Method Not Allowed", "Content-Length: 0\r\n");
            } else if (p[1].equals(kok)) {
                sayfa(cikis, govdesiz, sayfaBaglami(dilBasligi));
            } else if (p[1].equals(kok + "durum")) {
                json(cikis, durum(ip), govdesiz);
            } else if (p[1].equals(kok + "liste")) {
                json(cikis, liste(), govdesiz);
            } else if (p[1].equals(kok.substring(0, kok.length() - 1))) {
                // sonda bölü unutulmuş: göreli bağlantılar çalışsın diye yönlendir
                baslik(cikis, "301 Moved Permanently", "Location: " + kok + "\r\nContent-Length: 0\r\n");
            } else if (p[1].startsWith(kok + "yazi/")
                    && Arrays.asList(WebTema.YAZI_DOSYALARI).contains(p[1].substring(kok.length() + 5))) {
                yaziDosyasi(cikis, p[1].substring(kok.length()), govdesiz);
            } else if (p[1].startsWith(kok) && dosyalar.containsKey(p[1].substring(kok.length()))) {
                String ad = p[1].substring(kok.length());
                dosya(cikis, ip, ad, dosyalar.get(ad), aralik, govdesiz);
            } else {
                baslik(cikis, "404 Not Found", "Content-Length: 0\r\n");
            }
            cikis.flush();
        } catch (IOException ignored) {
            // alıcı bağlantıyı kesti; tarayıcı kaldığı yerden isteyebilir
        } finally {
            acik.remove(s);
        }
    }

    /**
     * Sayfa alıcının dilinde: tarayıcının Accept-Language listesinden arayüz çevirisi olan ilk dil (Dil.ARAYUZ),
     * yoksa İngilizce. Paylaşan telefonun ekranı (ozetMetni) kendi dilinde kalır.
     */
    private Context sayfaBaglami(String dilBasligi) {
        String secilen = "en";
        for (String parca : dilBasligi.split(",")) {
            String etiket = parca.split(";")[0].trim();
            if (etiket.isEmpty() || etiket.equals("*")) continue;
            String kod = Dil.kod(Locale.forLanguageTag(etiket));
            if (Arrays.asList(Dil.ARAYUZ).contains(kod)) {
                secilen = kod;
                break;
            }
        }
        Context b = sayfaBaglamlari.get(secilen);
        if (b == null) {
            Configuration k = new Configuration(baglam.getResources().getConfiguration());
            k.setLocale(Locale.forLanguageTag(Dil.etiket(secilen)));
            b = baglam.createConfigurationContext(k);
            sayfaBaglamlari.put(secilen, b);
        }
        return b;
    }

    private static void baslik(OutputStream o, String durum, String ek) throws IOException {
        o.write(("HTTP/1.1 " + durum + "\r\n" + ek + "Connection: close\r\n\r\n").getBytes("ISO-8859-1"));
    }

    private void sayfa(OutputStream o, boolean govdesiz, Context yb) throws IOException {
        Locale dil = yb.getResources().getConfiguration().getLocales().get(0);
        // sayılar sayfanın dilinde, rakamlar betiktekiyle aynı (0-9)
        Locale sayi = new Locale.Builder().setLocale(dil).setUnicodeLocaleKeyword("nu", "latn").build();
        StringBuilder uygulama = new StringBuilder();
        StringBuilder modeller = new StringBuilder();
        for (Map.Entry<String, File> g : dosyalar.entrySet()) {
            String ad = g.getKey();
            String boy = boyut(g.getValue().length(), sayi);
            String tur = tur(ad, g.getValue());
            if (tur.equals("apk")) {
                uygulama.append(dugme("birincil", ad, yb.getString(R.string.web_apk_indir), null, boy));
            } else {
                modeller.append(oge(ad, etiket(yb, tur), yb.getString(tur.equals("sohbet") ? R.string.sor_icin : R.string.ceviri_icin),
                        boy));
            }
        }
        boolean rtl = TextUtils.getLayoutDirectionFromLocale(dil) == View.LAYOUT_DIRECTION_RTL;
        StringBuilder h = new StringBuilder("<!doctype html><html lang=" + Dil.kod(dil) + (rtl ? " dir=rtl" : "")
                + "><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>" + yb.getString(R.string.web_baslik) + "</title><style>")
                .append(WebTema.css(Tema.Urun.CORE, "yazi/")).append("</style></head><body><main>")
                .append("<div class=ust>").append(WebTema.AMBLEM_SVG).append("<span>Goze</span></div>")
                .append("<h1>").append(yb.getString(R.string.web_h1)).append("</h1>")
                .append("<p class=giris>").append(yb.getString(R.string.web_giris)).append("</p>")
                .append("<p class=uyari id=kopuk hidden>").append(yb.getString(R.string.web_kopuk)).append("</p>");
        int adim = 1;
        if (uygulama.length() > 0) {
            h.append("<section class=kart id=uygulama><div class=etiket>").append(adim++)
                    .append(" · ").append(yb.getString(R.string.etiket_uygulama)).append("</div>")
                    .append(uygulama)
                    .append("<p class=aciklama>").append(yb.getString(R.string.web_apk_aciklama))
                    .append("</p></section>");
        }
        if (modeller.length() > 0) {
            // Modeller tarayıcıyla sunulmaz: Goze kendisi indirip SHA-256 ile doğrular (AlActivity).
            String kod = kok.substring(1, kok.length() - 1);
            h.append("<section class=kart><div class=etiket>").append(adim).append(" · ")
                    .append(yb.getString(R.string.web_modeller)).append("</div>")
                    .append("<a class='dugme birincil' id=al href='#'><span class=ad>")
                    .append(yb.getString(R.string.web_modelleri_yukle)).append("</span></a>")
                    .append("<p class=aciklama>").append(yb.getString(R.string.web_kod_aciklama, kod))
                    .append("</p>")
                    .append(modeller)
                    .append("<p class=aciklama>").append(yb.getString(R.string.web_model_aciklama))
                    .append("</p></section>");
        }
        if (dosyalar.isEmpty()) {
            h.append("<section class=kart><p class=aciklama>").append(yb.getString(R.string.web_dosya_yok))
                    .append("</p></section>");
        }
        h.append("<footer>").append(yb.getString(R.string.web_footer));
        for (File f : dosyalar.values()) {
            ModelBilgisi b = f.getName().endsWith(".gguf") ? ModelBilgisi.oku(f) : null;
            if (b == null || b.al("ad").isEmpty()) continue;
            h.append(' ').append(yb.getString(f.getName().equals(SohbetServisi.MODEL) ? R.string.model_sohbet
                    : R.string.model_ceviri)).append(": ").append(kacis(b.al("ad")));
            if (!b.al("lisans").isEmpty()) {
                h.append(", ").append(yb.getString(R.string.web_lisans, kacis(b.al("lisans"))));
            }
            h.append('.');
        }
        h.append(' ').append(yb.getString(R.string.web_yazi)).append("</footer></main><script>")
                .append(BETIK.replace("@TAMAM@", js(yb.getString(R.string.web_tamamlandi)))
                        .replace("@MBSN@", js(yb.getString(R.string.mb_sn)))
                        .replace("@DK@", js(yb.getString(R.string.dk)))
                        .replace("@DURDU@", js(yb.getString(R.string.durdu)))
                        .replace("@ONDALIK@", js(String.valueOf(
                                java.text.DecimalFormatSymbols.getInstance(sayi)
                                .getDecimalSeparator()))))
                .append("</script></body></html>");
        byte[] govde = h.toString().getBytes("UTF-8");
        baslik(o, "200 OK", "Content-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\n"
                + "Content-Length: " + govde.length + "\r\n");
        if (!govdesiz) o.write(govde);
    }

    /** İndirme düğmesi ve altında (sayfa betiğinin doldurduğu) ilerleme çubuğu. */
    private static String dugme(String tur, String ad, String baslik, String alt, String boy) {
        return "<a class='dugme " + tur + "' href='" + kacis(ad) + "' download><span class=ad>" + baslik
                + (alt == null ? "" : "<span class=alt>" + alt + "</span>") + "</span><span class=boy>"
                + boy + "</span></a>" + ilerleme(ad);
    }

    /** Bağlantısız satır (Goze'nin kendisi indirdiği model) ve ilerlemesi. */
    private static String oge(String ad, String baslik, String alt, String boy) {
        return "<div class=oge><span class=ad>" + baslik + "<span class=alt>" + alt + "</span></span>"
                + "<span class=boy>" + boy + "</span></div>" + ilerleme(ad);
    }

    private static String ilerleme(String ad) {
        return "<div class=ilerleme data-ad='" + kacis(ad) + "' hidden><div class=cubuk><i></i></div><span></span>"
                + "</div>";
    }

    /**
     * Sayfa betiği: "Goze ile al" bağlantısını (intent://) kurar; indirme durumunu saniyede bir sorar.
     * Durum sunucu tarafında, isteyenin IP'sine göre tutulur (tarayıcı indirmesini sayfa göremez).
     */
    private static final String BETIK = "(function(){"
            + "var u=location.href.split('#')[0],a=document.getElementById('al');"
            + "if(a)a.href='intent://receive?a='+encodeURIComponent(u)+'#Intent;scheme=goze;package=core.goze;"
            + "S.browser_fallback_url='+encodeURIComponent(u+'#uygulama')+';end';"
            + "var yz=new Intl.NumberFormat(document.documentElement.lang+'-u-nu-latn',{style:'percent'});"
            + "function b(x){return x>=1e9?(x/1e9).toFixed(2).replace('.','@ONDALIK@')+' GB'"
            + ":Math.max(1,Math.round(x/1e6))+' MB'}"
            + "function g(){fetch('durum',{cache:'no-store'}).then(function(r){return r.json()})"
            + ".then(function(j){document.getElementById('kopuk').hidden=true;var s=false;"
            + "j.forEach(function(d){var e=document.querySelector('[data-ad=\"'+d.ad+'\"]');if(!e)return;"
            + "e.hidden=false;var y=d.toplam?Math.floor(d.alinan*100/d.toplam):0,t;"
            + "if(d.alinan>=d.toplam)t='@TAMAM@ · '+b(d.toplam);"
            + "else{t=yz.format(y/100)+' · '+b(d.alinan)+' / '+b(d.toplam);"
            + "if(d.suruyor&&d.hiz>0)t+=' · '+(d.hiz/1e6).toFixed(1).replace('.','@ONDALIK@')+' @MBSN@ · ~'"
            + "+Math.max(1,Math.ceil((d.toplam-d.alinan)/d.hiz/60))+' @DK@';"
            + "else if(!d.suruyor)t+=' · @DURDU@';}"
            + "e.querySelector('i').style.width=y+'%';e.querySelector('span').textContent=t;"
            + "if(d.suruyor)s=true});setTimeout(g,s?1000:3000)})"
            + ".catch(function(){document.getElementById('kopuk').hidden=false;setTimeout(g,5000)})}"
            + "g()})();";

    /** "apk", "ceviri" ya da "sohbet". */
    static String tur(String ad, File f) {
        if (ad.equals(PaylasimSaglayici.APK)) return "apk";
        return f.getName().equals(SohbetServisi.MODEL) ? "sohbet" : "ceviri";
    }

    static String etiket(Context c, String tur) {
        return c.getString(tur.equals("apk") ? R.string.etiket_uygulama
                : tur.equals("sohbet") ? R.string.model_sohbet : R.string.model_ceviri);
    }

    private static void json(OutputStream o, String metin, boolean govdesiz) throws IOException {
        byte[] govde = metin.getBytes("UTF-8");
        baslik(o, "200 OK", "Content-Type: application/json; charset=utf-8\r\nCache-Control: no-store\r\n"
                + "Content-Length: " + govde.length + "\r\n");
        if (!govdesiz) o.write(govde);
    }

    /** Sunulan dosyalar: [{"ad","boyut","tur"}]. Adlar [A-Za-z0-9._-] (ModelBilgisi.ozgunAd), kaçış gerekmez. */
    private String liste() {
        StringBuilder j = new StringBuilder("[");
        for (Map.Entry<String, File> g : dosyalar.entrySet()) {
            if (j.length() > 1) j.append(',');
            j.append("{\"ad\":\"").append(g.getKey()).append("\",\"boyut\":").append(g.getValue().length())
                    .append(",\"tur\":\"").append(tur(g.getKey(), g.getValue())).append("\"}");
        }
        return j.append(']').toString();
    }

    /** Bu IP'ye yapılan aktarımlar: [{"ad","alinan","toplam","suruyor","hiz"}]. */
    private String durum(String ip) {
        StringBuilder j = new StringBuilder("[");
        for (Aktarim a : aktarimlar.values()) {
            if (!a.ip.equals(ip)) continue;
            if (j.length() > 1) j.append(',');
            j.append("{\"ad\":\"").append(a.ad).append("\",\"alinan\":").append(a.alinan())
                    .append(",\"toplam\":").append(a.toplam).append(",\"suruyor\":").append(a.baglanti > 0)
                    .append(",\"hiz\":").append(Math.round(a.hiz())).append('}');
        }
        return j.append(']').toString();
    }

    /** Paylaşan ekran için: her aktarım bir satır ("192.168.43.20 · Çeviri modeli · %42 · 8,1 MB/sn"). */
    public String ozetMetni() {
        StringBuilder s = new StringBuilder();
        Locale tr = Locale.getDefault();
        for (Aktarim a : aktarimlar.values()) {
            File f = dosyalar.get(a.ad);
            if (f == null) continue;
            long alinan = a.alinan();
            if (s.length() > 0) s.append('\n');
            s.append(a.ip).append(" · ").append(etiket(baglam, tur(a.ad, f))).append(" · ");
            if (alinan >= a.toplam) s.append(baglam.getString(R.string.tamamlandi));
            else if (a.baglanti > 0) s.append(Dil.yuzde(alinan, a.toplam)).append(String.format(tr, " · %.1f ", a.hiz() / 1e6)).append(baglam.getString(R.string.mb_sn));
            else s.append(Dil.yuzde(alinan, a.toplam)).append(" · ")
                    .append(baglam.getString(R.string.durdu));
        }
        return s.toString();
    }

    /**
     * Bir alıcının (IP) bir dosyayı alışı. İndirme yöneticisi dosyayı paralel parçalarla isteyebilir; alınan
     * miktar, bu oturumda gönderilen aralıkların birleşimidir. Oturumun ilk isteği ortadan başlıyorsa
     * (önceki paylaşımdan devam) başı alınmış sayılır.
     */
    private static final class Aktarim {
        final String ip;
        final String ad;
        final long toplam;
        final List<long[]> araliklar = new ArrayList<>(); // [baş, şu anki son)
        volatile int baglanti;
        private long olcumZamani = System.nanoTime();
        private long olcumBayt;
        private long gonderilen;
        private volatile double hiz; // bayt/sn, üstel ortalama

        Aktarim(String ip, String ad, long toplam) {
            this.ip = ip;
            this.ad = ad;
            this.toplam = toplam;
        }

        synchronized long[] basla(long bas) {
            if (araliklar.isEmpty() && bas > 0) araliklar.add(new long[]{0, bas});
            long[] a = {bas, bas};
            araliklar.add(a);
            baglanti++;
            return a;
        }

        synchronized void ilerle(long[] a, int n) {
            a[1] += n;
            gonderilen += n;
            long simdi = System.nanoTime();
            if (simdi - olcumZamani > 1000000000L) {
                double anlik = (gonderilen - olcumBayt) * 1e9 / (simdi - olcumZamani);
                hiz = hiz == 0 ? anlik : hiz * 0.6 + anlik * 0.4;
                olcumZamani = simdi;
                olcumBayt = gonderilen;
            }
        }

        synchronized void bitir() {
            baglanti--;
            if (baglanti == 0) hiz = 0;
        }

        double hiz() {
            return hiz;
        }

        synchronized long alinan() {
            List<long[]> s = new ArrayList<>(araliklar);
            Collections.sort(s, new java.util.Comparator<long[]>() {
                @Override
                public int compare(long[] x, long[] y) {
                    return Long.compare(x[0], y[0]);
                }
            });
            long toplamAlinan = 0, bas = -1, son = -1;
            for (long[] a : s) {
                if (a[0] > son) {
                    toplamAlinan += son - bas;
                    bas = a[0];
                    son = a[1];
                } else {
                    son = Math.max(son, a[1]);
                }
            }
            toplamAlinan += son - bas;
            return Math.min(toplam, toplamAlinan);
        }
    }

    private final Map<String, Aktarim> aktarimlar = new ConcurrentHashMap<>();

    /** Tek tırnaklı JavaScript dizgisi içine. */
    private static String js(String s) {
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("<", "\\x3c");
    }

    private static String kacis(String s) {
        return s.replace("&", "&amp;").replace("'", "&#39;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String boyut(long b, Locale l) {
        return b >= 1000000000L ? String.format(l, "%.2f\u00A0GB", b / 1e9)
                : String.format(l, "%d\u00A0MB", Math.max(1, Math.round(b / 1e6)));
    }

    /** Inter yazı dosyası (tema/assets/yazi); sayfa açılışında bir kez iner, tarayıcı saklar. */
    private void yaziDosyasi(OutputStream o, String yol, boolean govdesiz) throws IOException {
        byte[] b;
        try (InputStream giris = varliklar.open(yol)) {
            java.io.ByteArrayOutputStream tampon = new java.io.ByteArrayOutputStream();
            byte[] parca = new byte[65536];
            int n;
            while ((n = giris.read(parca)) > 0) tampon.write(parca, 0, n);
            b = tampon.toByteArray();
        }
        baslik(o, "200 OK", "Content-Type: font/ttf\r\nCache-Control: max-age=86400\r\n"
                + "Content-Length: " + b.length + "\r\n");
        if (!govdesiz) o.write(b);
    }

    private void dosya(OutputStream o, String ip, String ad, File f, String aralik, boolean govdesiz)
            throws IOException {
        long boy = f.length();
        long bas = 0;
        long son = boy - 1;
        boolean kismi = false;
        if (aralik != null && aralik.matches("bytes=\\d{1,18}-\\d{0,18}")) {
            String[] u = aralik.substring(6).split("-", -1);
            bas = Long.parseLong(u[0]);
            if (!u[1].isEmpty()) son = Math.min(son, Long.parseLong(u[1]));
            if (bas > son) {
                baslik(o, "416 Range Not Satisfiable",
                        "Content-Range: bytes */" + boy + "\r\nContent-Length: 0\r\n");
                return;
            }
            kismi = true;
        }
        String tur = ad.endsWith(".apk")
                ? "application/vnd.android.package-archive" : "application/octet-stream";
        baslik(o, kismi ? "206 Partial Content" : "200 OK",
                "Content-Type: " + tur + "\r\n"
                        + "Content-Disposition: attachment; filename=\"" + ad + "\"\r\n"
                        + "Accept-Ranges: bytes\r\n"
                        + "ETag: \"" + boy + "-" + f.lastModified() + "\"\r\n"
                        + "Content-Length: " + (son - bas + 1) + "\r\n"
                        + (kismi ? "Content-Range: bytes " + bas + "-" + son + "/" + boy + "\r\n" : ""));
        if (govdesiz) return;
        String anahtar = ip + "|" + ad;
        Aktarim a = aktarimlar.get(anahtar);
        if (a == null) {
            aktarimlar.putIfAbsent(anahtar, new Aktarim(ip, ad, boy));
            a = aktarimlar.get(anahtar);
        }
        long[] aralikIzi = a.basla(bas);
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            r.seek(bas);
            byte[] tampon = new byte[65536];
            long kalan = son - bas + 1;
            while (kalan > 0) {
                int n = r.read(tampon, 0, (int) Math.min(tampon.length, kalan));
                if (n < 0) break;
                o.write(tampon, 0, n);
                a.ilerle(aralikIzi, n);
                kalan -= n;
            }
        } finally {
            a.bitir();
        }
    }
}
