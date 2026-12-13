package core.goze.translate;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.R;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/**
 * Köprü: ifadeyi karşıdakine göstermek için. Büyük yazı, ekran açık ve en parlak, 180° çevirme (masanın karşısındaki
 * okusun), çevrimdışı sesli okuma. Modele bağlanmaz: metin hazır gelir.
 */
public class GosterActivity extends Activity {

    private static final String METIN = "metin";
    private static final String KAYNAK = "kaynak";
    private static final String DIL = "dil";
    private static final String MAKINE = "makine";

    private TextToSpeech ses;
    private boolean sesHazir;
    private boolean ters;

    /** dil: Diller dizini; makine: metin insan değil makine çevirisi (ekranda belirtilir). */
    static Intent niyet(Context c, String metin, String kaynak, int dil, boolean makine) {
        return new Intent(c, GosterActivity.class).putExtra(METIN, metin).putExtra(KAYNAK, kaynak)
                .putExtra(DIL, dil).putExtra(MAKINE, makine);
    }

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams pencere = getWindow().getAttributes();
        pencere.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL; // dışarıda da okunsun
        getWindow().setAttributes(pencere);

        Intent n = getIntent();
        final int dil = n.getIntExtra(DIL, 0);
        final String metin = n.getStringExtra(METIN) != null ? n.getStringExtra(METIN) : "";
        String kaynak = n.getStringExtra(KAYNAK);

        LinearLayout icerik = new LinearLayout(this);
        icerik.setOrientation(LinearLayout.VERTICAL);
        icerik.setGravity(Gravity.CENTER_VERTICAL);
        int bosluk = Gorunum.dp(this, Tema.XL);
        icerik.setPadding(bosluk, bosluk, bosluk, bosluk);

        String etiket = Diller.ad(dil);
        if (n.getBooleanExtra(MAKINE, false)) etiket += " · " + getString(R.string.makine_cevirisi);
        TextView dilYazi = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, etiket);
        dilYazi.setTextColor(Gorunum.t().yaziSoluk);
        icerik.addView(dilYazi);

        TextView buyuk = Gorunum.yazi(this, Tema.Stil.GOSTERIM_B, metin);
        Gorunum.icerikYonu(buyuk);
        buyuk.setTextColor(Gorunum.t().yaziGuclu);
        buyuk.setTextIsSelectable(true);
        buyuk.setPadding(0, Gorunum.dp(this, Tema.M), 0, 0);
        icerik.addView(buyuk);

        if (kaynak != null && !kaynak.equals(metin)) {
            TextView kucuk = Gorunum.yazi(this, Tema.Stil.GOVDE_B, kaynak);
            Gorunum.icerikYonu(kucuk);
            kucuk.setTextColor(Gorunum.t().yaziIkincil);
            kucuk.setPadding(0, Gorunum.dp(this, Tema.XL), 0, 0);
            icerik.addView(kucuk);
        }

        final ScrollView kaydirma = new ScrollView(this);
        kaydirma.setFillViewport(true);
        kaydirma.addView(icerik, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout eylemler = new LinearLayout(this);
        int kenar = Gorunum.dp(this, Tema.L);
        eylemler.setPadding(kenar, Gorunum.dp(this, Tema.S), kenar, kenar);
        final Button oku = dugme(eylemler, getString(R.string.sesli_oku));
        oku.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                oku(v, metin, dil);
            }
        });
        dugme(eylemler, getString(R.string.karsiya_cevir)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ters = !ters;
                kaydirma.setRotation(ters ? 180f : 0f);
            }
        });
        dugme(eylemler, getString(R.string.kapat)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        ekran.addView(eylemler);
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);

        ses = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int durum) {
                sesHazir = durum == TextToSpeech.SUCCESS;
            }
        });
    }

    private Button dugme(LinearLayout satir, String ad) {
        Button b = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, ad);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (satir.getChildCount() > 0) p.setMarginStart(Gorunum.dp(this, Tema.S));
        satir.addView(b, p);
        return b;
    }

    private void oku(View capa, String metin, int dil) {
        if (ses == null || !sesHazir) {
            Gorunum.ipucu(capa, getString(R.string.ses_hazir_degil_kisa));
            return;
        }
        Voice v = Sesler.cevrimdisi(ses, Diller.YEREL[dil]);
        if (v == null) {
            Gorunum.ipucu(capa, getString(R.string.ses_yok_kisa));
            return;
        }
        ses.setVoice(v);
        ses.speak(metin, TextToSpeech.QUEUE_FLUSH, null, "goze-goster");
    }

    @Override
    protected void onStop() {
        if (ses != null) ses.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (ses != null) ses.shutdown();
        super.onDestroy();
    }
}
