package core.goze.ask;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;

import core.goze.R;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/** Sor ayarları: paket (Sor'un amacı) ve cevap uzunluğu (hızı en çok etkileyen tercih). */
public class AyarlarActivity extends Activity {
    private static final String[] UZUNLUK_KODLARI = {Ayarlar.KISA, Ayarlar.ORTA, Ayarlar.UZUN};
    private static final int[][] UZUNLUK_METINLERI = {
            {R.string.uzunluk_kisa, R.string.uzunluk_kisa_ac},
            {R.string.uzunluk_orta, R.string.uzunluk_orta_ac},
            {R.string.uzunluk_uzun, R.string.uzunluk_uzun_ac},
    };

    private static final int PAKET_SEC = 1;
    private LinearLayout secenekler;
    private LinearLayout paketler;

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.addView(new Gorunum.UstCubuk(this, getString(R.string.ayarlar)).gorunum);

        LinearLayout icerik = new LinearLayout(this);
        icerik.setOrientation(LinearLayout.VERTICAL);
        icerik.setPadding(dp(Tema.L), dp(Tema.L), dp(Tema.L), dp(Tema.XL));

        TextView pb = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.paket));
        pb.setTextColor(Gorunum.t().yaziSoluk);
        icerik.addView(pb);
        TextView pa = Gorunum.yazi(this, Tema.Stil.GOVDE_K, getString(R.string.paket_aciklama));
        pa.setTextColor(Gorunum.t().yaziIkincil);
        pa.setPadding(0, dp(Tema.S), 0, dp(Tema.M));
        icerik.addView(pa);
        paketler = new LinearLayout(this);
        paketler.setOrientation(LinearLayout.VERTICAL);
        icerik.addView(paketler);
        Button ekle = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, getString(R.string.paket_ekle));
        ekle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PAKET_SEC);
                } catch (RuntimeException e) {
                    Gorunum.ipucu(v, getString(R.string.dosya_secici_yok));
                }
            }
        });
        icerik.addView(ekle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        paketDoldur();
        if (kayit == null) disaridanPaket(getIntent());

        TextView baslik = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.cevap_uzunlugu));
        baslik.setTextColor(Gorunum.t().yaziSoluk);
        baslik.setPadding(0, dp(Tema.X3), 0, 0);
        icerik.addView(baslik);
        TextView aciklama = Gorunum.yazi(this, Tema.Stil.GOVDE_K, getString(R.string.uzunluk_aciklama));
        aciklama.setTextColor(Gorunum.t().yaziIkincil);
        aciklama.setPadding(0, dp(Tema.S), 0, dp(Tema.M));
        icerik.addView(aciklama);
        secenekler = new LinearLayout(this);
        secenekler.setOrientation(LinearLayout.VERTICAL);
        icerik.addView(secenekler);
        doldur();

        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(icerik);
        kok.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(kok);
        setContentView(kok);
    }

    private void doldur() {
        secenekler.removeAllViews();
        Tema t = Gorunum.t();
        String secili = Ayarlar.uzunluk(this);
        for (int i = 0; i < UZUNLUK_KODLARI.length; i++) {
            final String[] u = {UZUNLUK_KODLARI[i], getString(UZUNLUK_METINLERI[i][0]),
                    getString(UZUNLUK_METINLERI[i][1])};
            boolean bu = u[0].equals(secili);
            LinearLayout kart = new LinearLayout(this);
            kart.setOrientation(LinearLayout.VERTICAL);
            kart.setPadding(dp(Tema.L), dp(Tema.M), dp(Tema.L), dp(Tema.M));
            kart.setBackground(new RippleDrawable(ColorStateList.valueOf((t.yazi & 0x00FFFFFF) | 0x22000000),
                    Gorunum.sekil(this, bu ? t.zeminYumusak : t.zemin, bu ? t.vurgu : t.cizgi, t.koseKart),
                    Gorunum.sekil(this, Color.WHITE, Color.TRANSPARENT, t.koseKart)));
            TextView ad = Gorunum.yazi(this, Tema.Stil.GOVDE_GUCLU, bu ? u[1] + "  ✓" : u[1]);
            ad.setTextColor(bu ? t.vurguYumusak : t.yaziGuclu);
            kart.addView(ad);
            TextView ac = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, u[2]);
            ac.setTextColor(t.yaziIkincil);
            kart.addView(ac);
            kart.setContentDescription(u[1] + (bu ? ", " + getString(R.string.secili) : "") + ". " + u[2]);
            kart.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ayarlar.uzunluk(AyarlarActivity.this, u[0]);
                    doldur();
                    Gorunum.ipucu(secenekler, getString(R.string.kaydedildi, u[1]));
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(Tema.S);
            secenekler.addView(kart, p);
        }
    }

    private void paketDoldur() {
        paketler.removeAllViews();
        Tema t = Gorunum.t();
        String secili = PaketDeposu.secili(this).kimlik;
        for (final Paket p : PaketDeposu.hepsi(this)) {
            boolean bu = p.kimlik.equals(secili);
            LinearLayout kart = new LinearLayout(this);
            kart.setOrientation(LinearLayout.VERTICAL);
            kart.setPadding(dp(Tema.L), dp(Tema.M), dp(Tema.L), dp(Tema.M));
            kart.setBackground(new RippleDrawable(ColorStateList.valueOf((t.yazi & 0x00FFFFFF) | 0x22000000),
                    Gorunum.sekil(this, bu ? t.zeminYumusak : t.zemin, bu ? t.vurgu : t.cizgi, t.koseKart),
                    Gorunum.sekil(this, Color.WHITE, Color.TRANSPARENT, t.koseKart)));
            TextView ad = Gorunum.yazi(this, Tema.Stil.GOVDE_GUCLU, bu ? p.ad + "  ✓" : p.ad);
            ad.setTextColor(bu ? t.vurguYumusak : t.yaziGuclu);
            kart.addView(ad);
            TextView koken = Gorunum.yazi(this, Tema.Stil.ACIKLAMA_GUCLU, p.koken(this));
            koken.setTextColor(t.yaziIkincil);
            kart.addView(koken);
            if (!p.aciklama.isEmpty()) {
                TextView ac = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, p.aciklama);
                Gorunum.icerikYonu(ac); // paket arayüz dilinde olmayabilir
                ac.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                ac.setTextColor(t.yaziIkincil);
                kart.addView(ac);
            }
            if (!p.gomulu) {
                Button kaldir = Gorunum.dugme(this, Gorunum.Tur.ETIKET, getString(R.string.kaldir));
                kaldir.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        kaldirSor(p);
                    }
                });
                LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                kp.topMargin = dp(Tema.S);
                kart.addView(kaldir, kp);
            }
            kart.setContentDescription(p.ad + (bu ? ", " + getString(R.string.secili) : "") + ". " + p.koken(this) + ". "
                    + p.aciklama);
            kart.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    PaketDeposu.sec(AyarlarActivity.this, p.kimlik);
                    paketDoldur();
                    Gorunum.ipucu(paketler, getString(R.string.paket_secildi, p.ad));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(Tema.S);
            paketler.addView(kart, lp);
        }
    }

    private void kaldirSor(final Paket p) {
        Gorunum.goster(Gorunum.diyalog(this)
                .setTitle(R.string.paket_kaldir_soru)
                .setMessage(getString(R.string.paket_kaldir_mesaj, p.ad, p.yayinci))
                .setPositiveButton(R.string.kaldir, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        PaketDeposu.kaldir(AyarlarActivity.this, p.kimlik);
                        paketDoldur();
                        Gorunum.ipucu(paketler, getString(R.string.paket_kaldirildi));
                    }
                })
                .setNegativeButton(R.string.vazgec, null));
    }

    @Override
    protected void onActivityResult(int istek, int sonucKodu, Intent veri) {
        if (istek != PAKET_SEC || sonucKodu != RESULT_OK || veri == null || veri.getData() == null) return;
        iceAktar(veri.getData());
    }

    /** Dosya yöneticisinden "Aç" ya da "Paylaş → Goze paketi olarak ekle" ile gelen zip. */
    private void disaridanPaket(Intent niyet) {
        android.net.Uri uri = null;
        if (Intent.ACTION_VIEW.equals(niyet.getAction())) {
            uri = niyet.getData();
        } else if (Intent.ACTION_SEND.equals(niyet.getAction())) {
            uri = niyet.getParcelableExtra(Intent.EXTRA_STREAM);
        }
        if (uri == null) return;
        // Yalnız başka uygulamanın verdiği içerik adresi: dosya yolu ya da kendi sağlayıcımız (başka bir uygulama
        // Goze'ye kendi dosyalarını okutmaya çalışmasın) kabul edilmez.
        String yetki = uri.getAuthority();
        if (!"content".equals(uri.getScheme()) || yetki == null || yetki.startsWith(getPackageName())) {
            Gorunum.goster(Gorunum.diyalog(this).setTitle(R.string.paket_eklenemedi)
                    .setMessage(R.string.dosya_acilamadi).setPositiveButton(R.string.tamam, null));
            return;
        }
        iceAktar(uri);
    }

    private void iceAktar(final android.net.Uri uri) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Paket p = null;
                String hata = null;
                try (InputStream g = getContentResolver().openInputStream(uri)) {
                    if (g == null) throw new Paket.Hata(getString(R.string.dosya_acilamadi));
                    p = PaketDeposu.iceAktar(AyarlarActivity.this, g);
                } catch (Paket.Hata e) {
                    hata = e.getMessage();
                } catch (Exception e) {
                    hata = getString(R.string.dosya_okunamadi);
                }
                final Paket eklenen = p;
                final String sorun = hata;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        paketDoldur();
                        if (eklenen != null) eklendi(eklenen);
                        else Gorunum.goster(Gorunum.diyalog(AyarlarActivity.this).setTitle(R.string.paket_eklenemedi)
                                .setMessage(sorun).setPositiveButton(R.string.tamam, null));
                    }
                });
            }
        }).start();
    }

    private void eklendi(final Paket p) {
        StringBuilder m = new StringBuilder(p.koken(this));
        if (!p.aciklama.isEmpty()) m.append("\n\n").append(p.aciklama);
        m.append("\n\n").append(getString(p.talimat.isEmpty() ? R.string.paket_icerik : R.string.paket_icerik_talimat,
                p.oneriler.size(), p.kartlar.size()));
        m.append("\n\n").append(getString(R.string.paket_incelenmedi));
        Gorunum.goster(Gorunum.diyalog(this)
                .setTitle(getString(R.string.paket_eklendi, p.ad))
                .setMessage(m)
                .setPositiveButton(R.string.kullan, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        PaketDeposu.sec(AyarlarActivity.this, p.kimlik);
                        paketDoldur();
                        Gorunum.ipucu(paketler, getString(R.string.paket_secildi, p.ad));
                    }
                })
                .setNegativeButton(R.string.simdi_degil, null));
    }

    private int dp(float x) {
        return Gorunum.dp(this, x);
    }
}
