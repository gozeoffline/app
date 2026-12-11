package core.goze;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.tema.Dil;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/**
 * Tek giriş ekranı: Sor, Çevir, Modeller. Uygulama tek APK; Sor (core.goze.ask) ve Çevir (core.goze.translate)
 * kendi paketlerinde durur, modelleri aynı uygulamadaki servisler (ayrı süreçler) çalıştırır.
 */
public class AnaEkranActivity extends Activity {

    @Override
    protected void onCreate(Bundle durum) {
        Gorunum.etkinlik(this);
        super.onCreate(durum);
        // Cevap/çeviri sürerken görünen bildirim için (OnPlan). Verilmese de iş sürer, yalnız bildirim görünmez.
        if (Build.VERSION.SDK_INT >= 33 && durum == null
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }

        LinearLayout icerik = new LinearLayout(this);
        icerik.setOrientation(LinearLayout.VERTICAL);
        icerik.setPadding(dp(Tema.L), dp(Tema.L), dp(Tema.L), dp(Tema.XL));
        icerik.addView(arac(Tema.Urun.ASK.anahtar, Tema.Urun.ASK.ad(this), getString(R.string.ana_sor_aciklama),
                core.goze.ask.SohbetActivity.class));
        icerik.addView(arac(Tema.Urun.TRANSLATE.anahtar, Tema.Urun.TRANSLATE.ad(this),
                getString(R.string.ana_cevir_aciklama), core.goze.translate.AnaActivity.class));
        icerik.addView(arac("kopru", getString(R.string.kopru_adi), getString(R.string.ana_kopru_aciklama),
                core.goze.translate.KopruActivity.class));
        icerik.addView(arac(Tema.Urun.CORE.anahtar, getString(R.string.modeller_ve_paylasim),
                getString(R.string.ana_modeller_aciklama), DurumActivity.class));
        TextView not = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, getString(R.string.ana_not));
        not.setTextColor(Gorunum.t().yaziSoluk);
        not.setPadding(0, dp(Tema.S), 0, 0);
        icerik.addView(not);

        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(icerik);
        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        Gorunum.UstCubuk ust = new Gorunum.UstCubuk(this);
        ust.simgeEylem("dil", getString(R.string.dil), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dilSec();
            }
        });
        ekran.addView(ust.gorunum);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);
    }

    /** Bir aracın kartı: amblem (tema/res/drawable/amblem_{amblem}.xml; ürün anahtarı ya da "kopru"), ad, açıklama. */
    private View arac(String amblem, String ad, String aciklama, final Class<?> hedef) {
        LinearLayout kart = new LinearLayout(this);
        kart.setGravity(Gravity.CENTER_VERTICAL);
        Gorunum.dokunulurKart(kart);
        ImageView simge = Gorunum.amblem(this, amblem, 40);
        LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) simge.getLayoutParams();
        ap.setMarginEnd(dp(Tema.L));
        kart.addView(simge, ap);

        LinearLayout yazilar = new LinearLayout(this);
        yazilar.setOrientation(LinearLayout.VERTICAL);
        yazilar.addView(Gorunum.yazi(this, Tema.Stil.GOSTERIM_K, ad));
        TextView ac = Gorunum.yazi(this, Tema.Stil.GOVDE_K, aciklama);
        ac.setTextColor(Gorunum.t().yaziIkincil);
        ac.setPadding(0, dp(Tema.XXS), 0, 0);
        yazilar.addView(ac);
        kart.addView(yazilar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        kart.setContentDescription(ad + ". " + aciklama);
        kart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(AnaEkranActivity.this, hedef));
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(Tema.M);
        kart.setLayoutParams(p);
        return kart;
    }

    /** Dil: sistem dili ya da arayüz çevirisi olan diller (Dil.ARAYUZ); seçilince açık ekranlar yeni dille kurulur. */
    private void dilSec() {
        final String[] adlar = new String[Dil.ARAYUZ.length + 1];
        adlar[0] = getString(R.string.dil_sistem);
        for (int j = 0; j < Dil.ARAYUZ.length; j++) adlar[j + 1] = Dil.ad(Dil.ARAYUZ[j]);
        String secili = Dil.secili(this);
        int i = 0;
        for (int j = 0; j < Dil.ARAYUZ.length; j++) if (Dil.ARAYUZ[j].equals(secili)) i = j + 1;
        final int onceki = i;
        Gorunum.goster(Gorunum.diyalog(this).setTitle(R.string.dil)
                .setSingleChoiceItems(adlar, i, (d, k) -> {
                    d.dismiss();
                    if (k != onceki) Dil.sec(this, k == 0 ? "" : Dil.ARAYUZ[k - 1]);
                })
                .setNegativeButton(R.string.vazgec, null));
    }

    private int dp(float x) {
        return Gorunum.dp(this, x);
    }
}
