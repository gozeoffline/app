package core.goze;

import android.app.Activity;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Modeller ve paylaşım". Üstte öne çıkan Wi-Fi paylaşım kartı (QR, kod, kimin ne kadar aldığı), altında
 * "Yakındaki telefondan al" ve Quick Share; en altta bu telefondaki modeller (kart başına durum ve eylemler).
 */
public class DurumActivity extends Activity {
    private static final int MODEL_SEC = 1;
    private static final int SOHBET_SEC = 2;
    private static final int PORT = 8765;

    private LinearLayout kok;

    // paylaşım kartı
    private TextView paylasimAciklama;
    private TextView paylasimEtiketi;
    private TextView kodYazi;
    private LinearLayout adresler;
    private TextView aktarimYazi;
    private TextView paylasimBilgi;
    private Button wifiDugme;
    private YerelSunucu sunucu;
    private final Handler zamanlayici = new Handler(Looper.getMainLooper());
    private final Runnable aktarimGuncelle = new Runnable() {
        @Override
        public void run() {
            if (sunucu == null) return;
            String m = sunucu.ozetMetni();
            aktarimYazi.setText(m.isEmpty() ? getString(R.string.durum_indiren_yok) : m);
            zamanlayici.postDelayed(this, 1000);
        }
    };

    // modeller
    private ModelKarti ceviri;
    private ModelKarti sohbet;
    private TextView modelBilgi;

    /** Bir modelin kartı: ad + durum etiketi, özet satırı, eylemler, açılır ayrıntılar. */
    private static final class ModelKarti {
        TextView etiket;
        TextView ozet;
        Button iceAktar;
        Button dogrula;
        Button ayrintiDugme;
        LinearLayout ayrintilar;
        TextView teknik;
        TextView hakkinda;
    }

    @Override
    protected void onCreate(Bundle durum) {
        Gorunum.etkinlik(this);
        super.onCreate(durum);
        kok = dikey();
        kok.setPadding(Gorunum.dp(this, Tema.L), Gorunum.dp(this, Tema.L), Gorunum.dp(this, Tema.L),
                Gorunum.dp(this, Tema.X3));

        paylasimKarti();
        Button al = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, getString(R.string.al_baslik));
        al.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(DurumActivity.this, AlActivity.class));
            }
        });
        ekle(kok, al, Tema.M);
        Button quick = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, getString(R.string.quick_gonder));
        quick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                quickShare();
            }
        });
        ekle(kok, quick, Tema.S);

        TextView bolum = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.durum_bu_telefondaki));
        bolum.setTextColor(Gorunum.t().yaziSoluk);
        ekle(kok, bolum, Tema.X4);
        ceviri = modelKarti(getString(R.string.model_ceviri), MODEL_SEC);
        sohbet = modelKarti(getString(R.string.model_sohbet), SOHBET_SEC);
        modelBilgi = Gorunum.yazi(this, Tema.Stil.GOVDE_K);
        modelBilgi.setTextIsSelectable(true);
        modelBilgi.setVisibility(View.GONE);
        ekle(kok, modelBilgi, Tema.M);
        Button lisanslar = Gorunum.dugme(this, Gorunum.Tur.ETIKET, getString(R.string.lisanslar));
        lisanslar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(DurumActivity.this, LisanslarActivity.class));
            }
        });
        ekle(kok, lisanslar, Tema.X4);

        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(kok);
        LinearLayout ekran = dikey();
        ekran.addView(new Gorunum.UstCubuk(this, getString(R.string.modeller_ve_paylasim)).gorunum);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran); // model durumu onResume'da okunur
    }

    // ---------------------------------------------------------------- yerleşim yardımcıları

    private LinearLayout dikey() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void ekle(LinearLayout ust, View v, int ustBosluk) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Gorunum.dp(this, ustBosluk);
        ust.addView(v, p);
    }

    private void ekleDar(LinearLayout ust, View v, int ustBosluk) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Gorunum.dp(this, ustBosluk);
        ust.addView(v, p);
    }

    private TextView ikincil(Tema.Stil s, CharSequence metin) {
        TextView t = Gorunum.yazi(this, s, metin);
        t.setTextColor(Gorunum.t().yaziIkincil);
        return t;
    }

    // ---------------------------------------------------------------- paylaşım kartı

    private void paylasimKarti() {
        LinearLayout kart = dikey();
        Gorunum.kart(kart);
        ekle(kok, kart, 0);
        TextView baslik = Gorunum.yazi(this, Tema.Stil.GOSTERIM_K, getString(R.string.paylas_baslik));
        baslik.setTextColor(Gorunum.t().yaziGuclu);
        kart.addView(baslik);
        paylasimAciklama = ikincil(Tema.Stil.GOVDE_K, getString(R.string.paylas_aciklama));
        ekle(kart, paylasimAciklama, Tema.XS);
        paylasimEtiketi = Gorunum.durumEtiketi(this, getString(R.string.paylasiliyor), true);
        paylasimEtiketi.setVisibility(View.GONE);
        ekleDar(kart, paylasimEtiketi, Tema.M);
        kodYazi = Gorunum.yazi(this, Tema.Stil.GOSTERIM_O);
        kodYazi.setTextColor(Gorunum.t().yaziGuclu);
        kodYazi.setTextIsSelectable(true);
        kodYazi.setVisibility(View.GONE);
        ekle(kart, kodYazi, Tema.M);
        adresler = dikey();
        adresler.setGravity(Gravity.CENTER_HORIZONTAL);
        ekle(kart, adresler, 0);
        aktarimYazi = Gorunum.yazi(this, Tema.Stil.KOD);
        aktarimYazi.setTextColor(Gorunum.t().kodYazi);
        Gorunum.kutu(aktarimYazi);
        int b = Gorunum.dp(this, Tema.M);
        aktarimYazi.setPadding(b, b, b, b);
        aktarimYazi.setVisibility(View.GONE);
        ekle(kart, aktarimYazi, Tema.M);
        paylasimBilgi = ikincil(Tema.Stil.GOVDE_K, "");
        paylasimBilgi.setVisibility(View.GONE);
        ekle(kart, paylasimBilgi, Tema.M);
        wifiDugme = Gorunum.dugme(this, Gorunum.Tur.BIRINCIL, getString(R.string.wifi_paylas));
        wifiDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (sunucu == null) sunucuBaslat();
                else sunucuDurdur();
            }
        });
        ekle(kart, wifiDugme, Tema.L);
    }

    private void sunucuBaslat() {
        String kod = String.valueOf(100000 + new SecureRandom().nextInt(900000));
        List<String> adresListesi = new ArrayList<>();
        try {
            for (NetworkInterface ag : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                // mobil veri ve VPN arayüzlerini gösterme
                if (!ag.isUp() || ag.getName().matches(AgKurallari.YEREL_OLMAYAN_AG)) continue;
                for (InetAddress a : Collections.list(ag.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        adresListesi.add("http://" + a.getHostAddress() + ":" + PORT + "/" + kod + "/");
                    }
                }
            }
        } catch (SocketException e) {
            // aşağıda adres yok denir
        }
        if (adresListesi.isEmpty()) {
            bilgiGoster(getString(R.string.yerel_ag_yok));
            return;
        }
        try {
            sunucu = new YerelSunucu(this, PORT, kod, PaylasimSaglayici.dosyalar(this));
        } catch (IOException e) {
            bilgiGoster(getString(R.string.paylasim_acilamadi, e.getMessage()));
            return;
        }
        adresler.removeAllViews();
        for (String a : adresListesi) adresEkle(a);
        paylasimAciklama.setVisibility(View.GONE);
        paylasimEtiketi.setVisibility(View.VISIBLE);
        kodYazi.setText(getString(R.string.kod_metni, kod));
        kodYazi.setVisibility(View.VISIBLE);
        aktarimYazi.setVisibility(View.VISIBLE);
        bilgiGoster(getString(R.string.paylas_bilgi));
        Gorunum.dugmeTuru(wifiDugme, Gorunum.Tur.CERCEVELI);
        wifiDugme.setText(R.string.paylasimi_durdur);
        zamanlayici.post(aktarimGuncelle);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** Adresin QR kodu ve altında yazılışı, ortalı. */
    private void adresEkle(String adres) {
        View qr = Gorunum.qr(this, adres, 220);
        LinearLayout.LayoutParams q = (LinearLayout.LayoutParams) qr.getLayoutParams();
        q.topMargin = Gorunum.dp(this, Tema.M);
        adresler.addView(qr, q);
        TextView yazi = Gorunum.yazi(this, Tema.Stil.KOD, adres);
        Gorunum.icerikYonu(yazi);
        yazi.setTextColor(Gorunum.t().kodYazi);
        yazi.setTextIsSelectable(true);
        yazi.setGravity(Gravity.CENTER);
        ekle(adresler, yazi, Tema.S);
    }

    private void bilgiGoster(String metin) {
        paylasimBilgi.setText(metin);
        paylasimBilgi.setVisibility(metin.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void sunucuDurdur() {
        if (sunucu != null) sunucu.durdur();
        sunucu = null;
        zamanlayici.removeCallbacks(aktarimGuncelle);
        adresler.removeAllViews();
        paylasimAciklama.setVisibility(View.VISIBLE);
        paylasimEtiketi.setVisibility(View.GONE);
        kodYazi.setVisibility(View.GONE);
        aktarimYazi.setVisibility(View.GONE);
        bilgiGoster("");
        Gorunum.dugmeTuru(wifiDugme, Gorunum.Tur.BIRINCIL);
        wifiDugme.setText(R.string.wifi_paylas);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** Quick Share / Bluetooth: ne gönderileceğini sorar (yalnız bu telefonda olanlar). */
    private void quickShare() {
        final Map<String, File> dosyalar = PaylasimSaglayici.dosyalar(this);
        final List<String> adlar = new ArrayList<>(dosyalar.keySet());
        if (adlar.isEmpty()) {
            Gorunum.ipucu(wifiDugme, getString(R.string.gonderilecek_yok));
            return;
        }
        String[] etiketler = new String[adlar.size()];
        for (int i = 0; i < adlar.size(); i++) {
            String ad = adlar.get(i);
            etiketler[i] = YerelSunucu.etiket(this, YerelSunucu.tur(ad, dosyalar.get(ad))) + " · "
                    + boyut(dosyalar.get(ad).length());
        }
        Gorunum.goster(Gorunum.diyalog(this).setTitle(R.string.quick_gonder)
                .setItems(etiketler, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        gonder(adlar.get(i));
                    }
                }));
    }

    private void gonder(String ad) {
        Uri uri = PaylasimSaglayici.adres(ad);
        Intent i = new Intent(Intent.ACTION_SEND)
                .setType(PaylasimSaglayici.tur(ad))
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(ad, uri));
        startActivity(Intent.createChooser(i, getString(R.string.gonder)));
    }

    // ---------------------------------------------------------------- model kartları

    private ModelKarti modelKarti(String ad, final int istek) {
        final ModelKarti m = new ModelKarti();
        LinearLayout kart = dikey();
        Gorunum.kart(kart);
        ekle(kok, kart, Tema.M);

        LinearLayout ust = new LinearLayout(this);
        ust.setGravity(Gravity.CENTER_VERTICAL);
        TextView baslik = Gorunum.yazi(this, Tema.Stil.GOVDE_GUCLU, ad);
        baslik.setTextColor(Gorunum.t().yaziGuclu);
        ust.addView(baslik, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        m.etiket = Gorunum.durumEtiketi(this, "…", false);
        ust.addView(m.etiket);
        kart.addView(ust);
        m.ozet = ikincil(Tema.Stil.GOVDE_K, "");
        ekle(kart, m.ozet, Tema.XS);

        LinearLayout eylemler = new LinearLayout(this);
        m.iceAktar = eylem(eylemler, getString(R.string.ice_aktar), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent sec = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(sec, istek);
            }
        });
        m.dogrula = eylem(eylemler, getString(R.string.dogrula), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dogrula(m, istek == SOHBET_SEC ? SohbetServisi.MODEL : PaylasimSaglayici.MODEL);
            }
        });
        m.ayrintiDugme = eylem(eylemler, getString(R.string.ayrintilar), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean ac = m.ayrintilar.getVisibility() != View.VISIBLE;
                m.ayrintilar.setVisibility(ac ? View.VISIBLE : View.GONE);
                m.ayrintiDugme.setText(ac ? R.string.ayrintilari_gizle : R.string.ayrintilar);
            }
        });
        ekle(kart, eylemler, Tema.M);

        m.ayrintilar = dikey();
        m.ayrintilar.setVisibility(View.GONE);
        m.teknik = Gorunum.yazi(this, Tema.Stil.KOD);
        m.teknik.setTextColor(Gorunum.t().kodYazi);
        m.teknik.setTextIsSelectable(true);
        Gorunum.kutu(m.teknik);
        int b = Gorunum.dp(this, Tema.M);
        m.teknik.setPadding(b, b, b, b);
        ekle(m.ayrintilar, m.teknik, 0);
        m.hakkinda = ikincil(Tema.Stil.GOVDE_K, "");
        m.hakkinda.setTextIsSelectable(true);
        ekle(m.ayrintilar, m.hakkinda, Tema.S);
        ekle(kart, m.ayrintilar, Tema.M);
        return m;
    }

    private Button eylem(LinearLayout satir, String ad, View.OnClickListener d) {
        Button b = Gorunum.dugme(this, Gorunum.Tur.ETIKET, ad);
        b.setOnClickListener(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        if (satir.getChildCount() > 0) p.setMarginStart(Gorunum.dp(this, Tema.S));
        satir.addView(b, p);
        return b;
    }

    private void durumGuncelle() {
        modelDurumu(ceviri, new File(getFilesDir(), PaylasimSaglayici.MODEL), getString(R.string.ceviri_icin), true);
        modelDurumu(sohbet, new File(getFilesDir(), SohbetServisi.MODEL), getString(R.string.sor_icin), false);
    }

    private void modelDurumu(final ModelKarti m, final File f, final String urun, final boolean ceviriMi) {
        boolean var = f.exists();
        Gorunum.durumEtiketi(m.etiket, getString(var ? R.string.hazir : R.string.yok), var);
        m.dogrula.setVisibility(var ? View.VISIBLE : View.GONE);
        m.ayrintiDugme.setVisibility(var ? View.VISIBLE : View.GONE);
        if (!var) {
            m.ayrintilar.setVisibility(View.GONE);
            m.ozet.setText(getString(ceviriMi ? R.string.model_yok_ceviri : R.string.model_yok_sohbet, urun));
            return;
        }
        m.ozet.setText(getString(R.string.okunuyor, urun));
        // Başlık birkaç MB (sözlük); ekranı bekletmemek için arka planda okunur.
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ModelBilgisi b = ModelBilgisi.oku(f);
                final boolean calisir = !ceviriMi || new LlamaMotor(f).hazir();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!calisir) Gorunum.durumEtiketi(m.etiket, getString(R.string.calismiyor), false);
                        m.ozet.setText(urun + " · " + Gorunum.yalit(b == null ? f.getName() : b.ozgunAd()) + " · "
                                + Gorunum.yalit(boyut(f.length()))
                                + (calisir ? "" : "\n" + getString(R.string.motor_calismiyor)));
                        m.teknik.setText(b == null ? getString(R.string.baslik_okunamadi)
                                : b.teknik(DurumActivity.this, LlamaMotor.VARSAYILAN_BAGLAM, LlamaMotor.hizliCekirdekSayisi()));
                        m.hakkinda.setText(ceviriMi && b != null ? hakkinda(b)
                                : getString(R.string.sohbet_hakkinda));
                    }
                });
            }
        }).start();
    }

    /** Bilgi bölümü. Model sayfası: huggingface.co/tencent/Hy-MT3-1.8B-GGUF (9 Aralık 2026). */
    private String hakkinda(ModelBilgisi b) {
        String genel = getString(R.string.ceviri_genel);
        if (!b.al("temel").startsWith("Hy-MT")) return getString(R.string.model_tanitim_yok, genel);
        return getString(R.string.hymt_hakkinda, genel);
    }

    private void modelMesaji(String metin) {
        modelBilgi.setText(metin);
        modelBilgi.setVisibility(metin.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void dogrula(final ModelKarti m, String dosyaAdi) {
        final File model = new File(getFilesDir(), dosyaAdi);
        m.dogrula.setEnabled(false);
        modelMesaji(getString(R.string.dogrulaniyor));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String mesaj;
                try {
                    mesaj = ModelDeposu.dogrulamaMetni(DurumActivity.this, ModelDeposu.ozet(model));
                } catch (IOException e) {
                    mesaj = getString(R.string.dogrulanamadi, e.getMessage());
                }
                final String son = mesaj;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        modelMesaji(son);
                        m.dogrula.setEnabled(true);
                    }
                });
            }
        }).start();
    }

    private static String boyut(long b) {
        Locale l = Locale.getDefault();
        return b >= 1000000000L ? String.format(l, "%.2f\u00A0GB", b / 1e9)
                : String.format(l, "%d\u00A0MB", Math.max(1, Math.round(b / 1e6)));
    }

    @Override
    protected void onActivityResult(int istek, int sonuc, Intent veri) {
        if ((istek != MODEL_SEC && istek != SOHBET_SEC) || sonuc != RESULT_OK || veri == null) return;
        final Uri kaynak = veri.getData();
        final File hedef = new File(getFilesDir(),
                istek == SOHBET_SEC ? SohbetServisi.MODEL : PaylasimSaglayici.MODEL);
        sunucuDurdur();
        ceviri.iceAktar.setEnabled(false);
        sohbet.iceAktar.setEnabled(false);
        modelMesaji(getString(R.string.kopyalaniyor));
        new Thread(new Runnable() {
            @Override
            public void run() {
                String mesaj;
                try (InputStream giris = getContentResolver().openInputStream(kaynak)) {
                    String ozet = ModelDeposu.iceAktar(DurumActivity.this, giris, hedef);
                    mesaj = getString(R.string.model_alindi, ModelDeposu.dogrulamaMetni(DurumActivity.this, ozet));
                } catch (IOException | SecurityException e) {
                    mesaj = getString(R.string.alinamadi, e.getMessage());
                }
                final String son = mesaj;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        modelMesaji(son);
                        ceviri.iceAktar.setEnabled(true);
                        sohbet.iceAktar.setEnabled(true);
                        durumGuncelle();
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // "Yakındaki telefondan al" dönüşünde model değişmiş olabilir
        if (ceviri != null) durumGuncelle();
    }

    @Override
    protected void onDestroy() {
        zamanlayici.removeCallbacks(aktarimGuncelle);
        if (sunucu != null) sunucu.durdur();
        super.onDestroy();
    }
}
