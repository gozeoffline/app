package core.goze.ask;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

import core.goze.R;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/** Paketin hazır bilgi kartı: Markdown, model gerekmeden ve internetsiz gösterilir. */
public class KartActivity extends Activity {
    static final String PAKET = "paket", DOSYA = "dosya";

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        Paket p = PaketDeposu.bul(this, getIntent().getStringExtra(PAKET));
        String dosya = getIntent().getStringExtra(DOSYA);
        Paket.Kart kart = null;
        if (p != null) for (Paket.Kart k : p.kartlar) if (k.dosya.equals(dosya)) kart = k;

        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.addView(new Gorunum.UstCubuk(this, kart != null ? kart.baslik : getString(R.string.kart)).gorunum);
        LinearLayout icerik = new LinearLayout(this);
        icerik.setOrientation(LinearLayout.VERTICAL);
        icerik.setPadding(dp(Tema.L), dp(Tema.L), dp(Tema.L), dp(Tema.XL));

        TextView govde = Gorunum.yazi(this, Tema.Stil.GOVDE);
        Gorunum.icerikYonu(govde);
        govde.setTextIsSelectable(true);
        if (kart == null) {
            govde.setText(R.string.kart_bulunamadi);
        } else {
            try {
                govde.setText(Bicim.bicimle(this, p.kartMetni(this, kart)));
            } catch (IOException e) {
                govde.setText(R.string.kart_okunamadi);
            }
        }
        icerik.addView(govde);
        if (p != null) {
            TextView koken = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, getString(R.string.kart_kaynak, p.ad, p.koken(this))
                    + (p.lisans.isEmpty() ? "" : " · " + p.lisans));
            koken.setTextColor(Gorunum.t().yaziSoluk);
            koken.setPadding(0, dp(Tema.XL), 0, 0);
            icerik.addView(koken);
        }
        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(icerik);
        kok.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(kok);
        setContentView(kok);
    }

    private int dp(float x) {
        return Gorunum.dp(this, x);
    }
}
