package core.goze;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import core.goze.tema.Dil;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/**
 * Yakındaki telefonun Wi-Fi paylaşımından modelleri Goze'nin kendisi alır: paylaşım sayfasındaki "Modelleri
 * Goze'ye yükle" (goze://receive?a=http://IP:PORT/KOD/) ya da Modeller ve paylaşım → Yakındaki telefondan al (kod
 * yazılır, paylaşan yerel ağda aranır). Yalnız özel ağ adresine bağlanır. İndirme kaldığı yerden sürer
 * (files/indirme/*.part). Bitince SHA-256 bilinen resmî dosyalarla karşılaştırılır; tutmazsa dosya silinir.
 * Dosyanın nereye konacağına (çeviri/sohbet) sunucunun sözü değil, özetin listedeki türü karar verir.
 */
public class AlActivity extends Activity {
    private static final int EN_COK_DENEME = 8;
    private static final long PAY = 300L * 1000 * 1000; // diskte bırakılacak en az boş yer
    private static final Set<String> SURENLER = new HashSet<>(); // aynı dosyayı iki ekran indirmesin

    private final ExecutorService is = Executors.newSingleThreadExecutor();
    private LinearLayout kok;
    private TextView bilgi;
    private Button durdurDugme;
    private String host;
    private int port = 8765;
    private String kokYol;
    private volatile boolean iptal;
    private int bekleyen;

    private static final class Satir {
        String ad;
        String tur;
        long boyut;
        TextView durum;
        Button dugme;
    }

    @Override
    protected void onCreate(Bundle durum) {
        Gorunum.etkinlik(this);
        super.onCreate(durum);
        kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setPadding(Gorunum.dp(this, Tema.L), Gorunum.dp(this, Tema.S), Gorunum.dp(this, Tema.L),
                Gorunum.dp(this, Tema.X3));
        bilgi = Gorunum.yazi(this, Tema.Stil.GOVDE);
        ekle(bilgi, Tema.L);
        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(kok);
        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        ekran.addView(new Gorunum.UstCubuk(this, getString(R.string.al_baslik)).gorunum);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);

        if (getIntent().getData() == null) {
            kodSor();
            return;
        }
        if (!cozumle(getIntent().getData())) {
            bilgi.setText(R.string.al_gecersiz_baglanti);
            return;
        }
        bilgi.setText(getString(R.string.al_liste_aliniyor, host));
        is.execute(new Runnable() {
            @Override
            public void run() {
                listeyiAl();
            }
        });
    }

    private void ekle(View v, int ustBosluk) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Gorunum.dp(this, ustBosluk);
        kok.addView(v, p);
    }

    /** Yalnız http, özel IPv4 (10/8, 172.16/12, 192.168/16), 1024+ port ve 6 haneli kod yolu kabul edilir. */
    private boolean cozumle(Uri veri) {
        if (veri == null || !"goze".equals(veri.getScheme()) || !"receive".equals(veri.getHost())) return false;
        String a = veri.getQueryParameter("a");
        if (a == null) return false;
        Uri u = Uri.parse(a);
        String h = u.getHost();
        if (!"http".equals(u.getScheme()) || h == null || !h.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] p = h.split("\\.");
        int a0 = Integer.parseInt(p[0]), a1 = Integer.parseInt(p[1]);
        for (String x : p) if (Integer.parseInt(x) > 255) return false;
        boolean ozel = a0 == 10 || (a0 == 172 && a1 >= 16 && a1 <= 31) || (a0 == 192 && a1 == 168);
        String yol = u.getPath();
        if (!ozel || u.getPort() < 1024 || yol == null || !yol.matches("/\\d{6}/")) return false;
        host = h;
        port = u.getPort();
        kokYol = yol;
        return true;
    }

    // ---------------------------------------------------------------- kodla bulma

    /** Bağlantısız açılış (Modeller ve paylaşım → Yakındaki telefondan al): kodu sorar, paylaşanı ağda arar. */
    private void kodSor() {
        bilgi.setText(R.string.al_kod_aciklama);
        final EditText giris = Gorunum.giris(this, getString(R.string.al_kod_ipucu));
        giris.setInputType(InputType.TYPE_CLASS_NUMBER);
        ekle(giris, Tema.L);
        final Button bul = Gorunum.dugme(this, Gorunum.Tur.BIRINCIL, getString(R.string.al_bul));
        ekle(bul, Tema.S);
        bul.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String kod = giris.getText().toString().trim();
                if (!kod.matches("\\d{6}")) {
                    bilgi.setText(R.string.al_kod_6);
                    return;
                }
                bul.setEnabled(false);
                bilgi.setText(R.string.al_araniyor);
                is.execute(new Runnable() {
                    @Override
                    public void run() {
                        final boolean bulundu = ara("/" + kod + "/");
                        ui(new Runnable() {
                            @Override
                            public void run() {
                                if (bulundu) {
                                    giris.setVisibility(View.GONE);
                                    bul.setVisibility(View.GONE);
                                } else {
                                    bul.setEnabled(true);
                                    bilgi.setText(R.string.al_bulunamadi);
                                }
                            }
                        });
                        if (bulundu) listeyiAl();
                    }
                });
            }
        });
    }

    /**
     * Bu telefonun bağlı olduğu yerel ağlarda (en çok /24) 8765. portu dener; o kodla liste veren ilk adres
     * paylaşandır. Hotspot'ta paylaşan ağ geçididir, o yüzden .1 önce denenir. Yalnız özel adresler taranır.
     */
    private boolean ara(final String yol) {
        List<String> adaylar = new ArrayList<>();
        try {
            for (NetworkInterface ag : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ag.isUp() || ag.isLoopback() || ag.getName().matches("(rmnet|ccmni|tun|ppp).*")) continue;
                for (InterfaceAddress ia : ag.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    byte[] b = a.getAddress();
                    String on = (b[0] & 0xff) + "." + (b[1] & 0xff) + "." + (b[2] & 0xff) + ".";
                    int ben = b[3] & 0xff;
                    if (ben != 1) adaylar.add(on + 1);
                    for (int i = 2; i < 255; i++) if (i != ben) adaylar.add(on + i);
                }
            }
        } catch (SocketException e) {
            return false;
        }
        if (adaylar.isEmpty()) return false;
        ExecutorService havuz = Executors.newFixedThreadPool(32);
        ExecutorCompletionService<String> sonuc = new ExecutorCompletionService<>(havuz);
        for (final String h : adaylar) {
            sonuc.submit(new Callable<String>() {
                @Override
                public String call() {
                    try {
                        new JSONArray(new String(getir(h, yol + "liste", 700), "UTF-8"));
                        return h;
                    } catch (IOException | JSONException e) {
                        return null;
                    }
                }
            });
        }
        try {
            for (int i = 0; i < adaylar.size(); i++) {
                String h = sonuc.take().get();
                if (h != null) {
                    host = h;
                    port = 8765;
                    kokYol = yol;
                    return true;
                }
            }
        } catch (InterruptedException | ExecutionException e) {
            return false;
        } finally {
            havuz.shutdownNow();
        }
        return false;
    }

    // ---------------------------------------------------------------- liste

    private void listeyiAl() {
        final JSONArray liste;
        try {
            liste = new JSONArray(new String(getir(host, kokYol + "liste", 5000), "UTF-8"));
        } catch (IOException | JSONException e) {
            ui(new Runnable() {
                @Override
                public void run() {
                    bilgi.setText(getString(R.string.al_ulasilamadi, host));
                }
            });
            return;
        }
        ui(new Runnable() {
            @Override
            public void run() {
                satirlariKur(liste);
            }
        });
    }

    private void satirlariKur(JSONArray liste) {
        int sayi = 0;
        for (int i = 0; i < liste.length(); i++) {
            JSONObject o = liste.optJSONObject(i);
            if (o == null) continue;
            final Satir s = new Satir();
            s.ad = o.optString("ad");
            s.tur = o.optString("tur");
            s.boyut = o.optLong("boyut", -1);
            // yalnız modeller; ad dosya adı olarak kullanılacağı için sıkı denetlenir
            if (!(s.tur.equals("ceviri") || s.tur.equals("sohbet")) || s.boyut <= 0
                    || !s.ad.matches("[A-Za-z0-9_-][A-Za-z0-9._-]{0,120}\\.gguf")) continue;
            LinearLayout kart = new LinearLayout(this);
            kart.setOrientation(LinearLayout.VERTICAL);
            Gorunum.kart(kart);
            kart.addView(Gorunum.yazi(this, Tema.Stil.GOVDE_GUCLU,
                    getString(s.tur.equals("sohbet") ? R.string.al_sohbet_modeli : R.string.al_ceviri_modeli)));
            TextView ad = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, Gorunum.yalit(s.ad) + " · " + Gorunum.yalit(boyut(s.boyut)));
            ad.setTextColor(Gorunum.t().yaziIkincil);
            kart.addView(ad);
            s.durum = Gorunum.yazi(this, Tema.Stil.GOVDE_K);
            s.durum.setVisibility(View.GONE);
            kart.addView(s.durum);
            boolean var = new File(getFilesDir(),
                    s.tur.equals("sohbet") ? SohbetServisi.MODEL : PaylasimSaglayici.MODEL).exists();
            s.dugme = Gorunum.dugme(this, var ? Gorunum.Tur.CERCEVELI : Gorunum.Tur.BIRINCIL,
                    getString(var ? R.string.al_yeniden : R.string.al));
            s.dugme.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sirayaKoy(s);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Gorunum.dp(this, Tema.M);
            kart.addView(s.dugme, p);
            ekle(kart, Tema.M);
            sayi++;
            // yalnız debug: ekransız sınama için "--es otomatik ceviri|sohbet" o modeli kendiliğinden alır
            boolean debug = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            if (debug && s.tur.equals(getIntent().getStringExtra("otomatik"))) otomatik = s;
        }
        durdurDugme = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, getString(R.string.durdur));
        durdurDugme.setVisibility(View.GONE);
        durdurDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                iptal = true;
                durdurDugme.setEnabled(false);
            }
        });
        ekle(durdurDugme, Tema.L);
        TextView not = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, getString(R.string.al_not));
        not.setTextColor(Gorunum.t().yaziSoluk);
        ekle(not, Tema.L);
        bilgi.setText(getString(sayi == 0 ? R.string.al_model_yok : R.string.al_paylasan, host));
        if (otomatik != null) sirayaKoy(otomatik);
    }

    private Satir otomatik;

    private void sirayaKoy(final Satir s) {
        if (bekleyen == 0) iptal = false;
        bekleyen++;
        s.dugme.setEnabled(false);
        durum(s, getString(R.string.al_sirada));
        durdurDugme.setVisibility(View.VISIBLE);
        durdurDugme.setEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        is.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    alVeKur(s);
                } finally {
                    ui(new Runnable() {
                        @Override
                        public void run() {
                            s.dugme.setEnabled(true);
                            if (--bekleyen == 0) {
                                durdurDugme.setVisibility(View.GONE);
                                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            }
                        }
                    });
                }
            }
        });
    }

    // ---------------------------------------------------------------- indirme

    private void alVeKur(Satir s) {
        if (iptal) {
            durum(s, getString(R.string.al_durduruldu));
            return;
        }
        synchronized (SURENLER) {
            if (!SURENLER.add(s.ad)) {
                durum(s, getString(R.string.al_baska_ekranda));
                return;
            }
        }
        try {
            File klasor = new File(getFilesDir(), "indirme");
            if (!klasor.isDirectory() && !klasor.mkdirs()) throw new IOException(getString(R.string.al_klasor));
            File parca = new File(klasor, s.ad + ".part");
            if (parca.length() > s.boyut && !parca.delete()) throw new IOException(getString(R.string.al_eski_parca));
            long gereken = s.boyut - parca.length();
            if (getFilesDir().getUsableSpace() < gereken + PAY) {
                durum(s, getString(R.string.al_yer_yok, (gereken + PAY) / 1e9));
                return;
            }
            int hata = 0;
            while (parca.length() < s.boyut) {
                if (iptal) {
                    durum(s, getString(R.string.al_durduruldu));
                    return;
                }
                long once = parca.length();
                try {
                    indir(s, parca);
                } catch (IOException e) {
                    if (parca.length() > once) hata = 0;
                    if (++hata > EN_COK_DENEME) {
                        durum(s, getString(R.string.al_koptu, e.getMessage()));
                        return;
                    }
                    durum(s, getString(R.string.al_yeniden_deneniyor));
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException k) {
                        return;
                    }
                }
            }
            if (parca.length() != s.boyut) throw new IOException(getString(R.string.al_boyut));
            durum(s, getString(R.string.al_denetleniyor));
            String sha = ModelDeposu.ozet(parca);
            String tur = ModelDeposu.bilinenTur(sha);
            if (tur == null) {
                parca.delete();
                durum(s, getString(R.string.al_dogrulanamadi) + "\nSHA-256: " + sha);
                return;
            }
            File hedef = new File(getFilesDir(), tur.equals("sohbet") ? SohbetServisi.MODEL : PaylasimSaglayici.MODEL);
            if (!parca.renameTo(hedef)) throw new IOException(getString(R.string.kaydedilemedi));
            durum(s, getString(R.string.al_kuruldu, ModelDeposu.bilinenAd(sha)));
        } catch (IOException e) {
            durum(s, getString(R.string.alinamadi, e.getMessage()));
        } finally {
            synchronized (SURENLER) {
                SURENLER.remove(s.ad);
            }
        }
    }

    /** Parçanın sonundan devam eder (Range). 206 değil 200 gelirse baştan yazar. */
    private void indir(Satir s, File parca) throws IOException {
        long bas = parca.length();
        try (Socket k = baglan(host, 5000)) {
            istekGonder(k, kokYol + s.ad, bas);
            InputStream g = new BufferedInputStream(k.getInputStream(), 1 << 16);
            String durum = satir(g);
            boolean kismi = durum.startsWith("HTTP/1.1 206");
            if (!kismi && !durum.startsWith("HTTP/1.1 200")) throw new IOException("sunucu: " + durum);
            String h;
            while (!(h = satir(g)).isEmpty()) {
                if (kismi && h.regionMatches(true, 0, "Content-Range:", 0, 14)
                        && !h.substring(14).trim().startsWith("bytes " + bas + "-")) {
                    throw new IOException("unexpected range");
                }
            }
            long alinan = kismi ? bas : 0;
            long sonGosterim = 0, olcumZamani = System.nanoTime(), olcumBayt = alinan;
            double hiz = 0;
            try (FileOutputStream f = new FileOutputStream(parca, kismi)) {
                byte[] t = new byte[1 << 16];
                int n;
                while ((n = g.read(t)) > 0) {
                    if (iptal) return;
                    long fazla = Math.max(0, alinan + n - s.boyut);
                    f.write(t, 0, (int) (n - fazla));
                    alinan += n - fazla;
                    long simdi = System.nanoTime();
                    if (simdi - olcumZamani > 1000000000L) {
                        double anlik = (alinan - olcumBayt) * 1e9 / (simdi - olcumZamani);
                        hiz = hiz == 0 ? anlik : hiz * 0.6 + anlik * 0.4;
                        olcumZamani = simdi;
                        olcumBayt = alinan;
                    }
                    if (simdi - sonGosterim > 500000000L) {
                        sonGosterim = simdi;
                        durum(s, ilerleme(alinan, s.boyut, hiz));
                    }
                    if (alinan >= s.boyut) break;
                }
            }
        }
    }

    private String ilerleme(long alinan, long toplam, double hiz) {
        String m = Dil.yuzde(alinan, toplam) + " · " + boyut(alinan) + " / " + boyut(toplam);
        if (hiz > 0) {
            m += " · " + getString(R.string.hiz_kalan, hiz / 1e6,
                    Math.max(1, (long) Math.ceil((toplam - alinan) / hiz / 60)));
        }
        return m;
    }

    private Socket baglan(String h, int zamanAsimi) throws IOException {
        Socket k = new Socket();
        try {
            k.connect(new InetSocketAddress(h, port), zamanAsimi);
            k.setSoTimeout(20000);
        } catch (IOException e) {
            k.close();
            throw e;
        }
        return k;
    }

    private void istekGonder(Socket k, String yol, long bas) throws IOException {
        OutputStream o = k.getOutputStream();
        o.write(("GET " + yol + " HTTP/1.1\r\nHost: " + k.getInetAddress().getHostAddress() + ":" + port + "\r\n"
                + (bas > 0 ? "Range: bytes=" + bas + "-\r\n" : "") + "Connection: close\r\n\r\n")
                .getBytes("ISO-8859-1"));
        o.flush();
    }

    /** Küçük bir yanıtın gövdesi (en çok 64 KB); yalnız 200 kabul edilir. */
    private byte[] getir(String h, String yol, int zamanAsimi) throws IOException {
        try (Socket k = baglan(h, zamanAsimi)) {
            istekGonder(k, yol, 0);
            InputStream g = new BufferedInputStream(k.getInputStream());
            String durum = satir(g);
            if (!durum.startsWith("HTTP/1.1 200")) throw new IOException("sunucu: " + durum);
            while (!satir(g).isEmpty()) {
                // başlıkları atla
            }
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] t = new byte[8192];
            int n;
            while ((n = g.read(t)) > 0) {
                b.write(t, 0, n);
                if (b.size() > 65536) throw new IOException("response too large");
            }
            return b.toByteArray();
        }
    }

    private static String satir(InputStream g) throws IOException {
        StringBuilder s = new StringBuilder();
        int c;
        while ((c = g.read()) != -1 && c != '\n') {
            if (c != '\r') s.append((char) c);
            if (s.length() > 8192) throw new IOException("header too long");
        }
        if (c == -1 && s.length() == 0) throw new IOException("connection closed");
        return s.toString();
    }

    // ---------------------------------------------------------------- yardımcı

    private String boyut(long b) {
        return b >= 1000000000L ? String.format(Locale.getDefault(), "%.2f\u00A0GB", b / 1e9)
                : String.format(Locale.getDefault(), "%d\u00A0MB", Math.max(1, Math.round(b / 1e6)));
    }

    private void durum(final Satir s, final String metin) {
        ui(new Runnable() {
            @Override
            public void run() {
                s.durum.setVisibility(View.VISIBLE);
                s.durum.setText(metin);
            }
        });
    }

    private void ui(Runnable r) {
        if (!isDestroyed()) runOnUiThread(r);
    }

    @Override
    protected void onDestroy() {
        iptal = true; // parça dosyası kalır; yeniden açınca kaldığı yerden sürer
        is.shutdownNow();
        super.onDestroy();
    }
}
