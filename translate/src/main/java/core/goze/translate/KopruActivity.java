package core.goze.translate;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import core.goze.R;
import core.goze.api.ITranslationCallback;
import core.goze.api.ITranslationService;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/**
 * Köprü (acil durum iletişimi): kurtarma ve sağlık ekipleriyle şebekesiz konuşmak için hazır ifadeler.
 * Dokununca ifade karşıdakinin dilinde büyük gösterilir (GosterActivity). İnsan yazımı olmayan diller bir kez
 * çeviri modeliyle hazırlanır ve telefonda saklanır; sonra model yüklenmeden çalışır. Modele yalnız
 * core.goze.TRANSLATE servisiyle erişilir (bellek kuralı servistedir); model yoksa hiçbir çeviri istenmez
 * (servis deneme motoruna düşer, önbelleğe sahte çeviri yazılmasın).
 */
public class KopruActivity extends Activity {

    private Ifadeler ifadeler;
    private ITranslationService servis;
    private boolean baglandi;
    private boolean modelHazir;

    private Spinner dil;
    private TextView durum;
    private Button hazirla;
    private EditText girdi;
    private LinearLayout liste;
    /** İfade kimliği → kartın hedef dil satırı ve makine etiketi (hazırlanırken yerinde güncellenir). */
    private final Map<String, TextView[]> satirlar = new HashMap<>();

    /** Süren istek; null ise boşta. */
    private String aktifIstek;
    private final StringBuilder parca = new StringBuilder();
    /** Toplu hazırlıkta sıradaki ifadeler. */
    private final ArrayDeque<Ifadeler.Ifade> sira = new ArrayDeque<>();
    private int siraToplam;
    /** Çevrilen ifade; null ise serbest metin. */
    private Ifadeler.Ifade aktifIfade;
    private String aktifKaynak;
    private boolean gosterBitince;
    /** İstek başlarken seçili dil: sonuç bu dile kaydedilir. */
    private int istekDili;

    private final ServiceConnection baglanti = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder binder) {
            servis = ITranslationService.Stub.asInterface(binder);
            try {
                modelHazir = servis.isModelReady();
            } catch (RemoteException e) {
                modelHazir = false;
            }
            durumYenile();
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
            servis = null;
            isiBirak();
            durumYenile();
        }

        @Override
        public void onBindingDied(ComponentName ad) {
            servis = null;
            isiBirak();
            if (!baglandi) return;
            unbindService(this);
            bindService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()), this,
                    Context.BIND_AUTO_CREATE);
        }
    };

    private final ITranslationCallback sonuc = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(final String id, final String p) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (id.equals(aktifIstek)) parca.append(p);
                }
            });
        }

        @Override
        public void onDone(final String id) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (id.equals(aktifIstek)) bitti();
                }
            });
        }

        @Override
        public void onError(final String id, final int kod) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!id.equals(aktifIstek)) return;
                    isiBirak();
                    durumYenile();
                    durum.setText(kod == ITranslationService.ERROR_BUSY ? getString(R.string.mesgul)
                            : getString(R.string.cevrilemedi, kod));
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        try {
            ifadeler = Ifadeler.yukle(this);
        } catch (Exception e) {
            throw new IllegalStateException("built-in phrases unreadable", e); // derlemeyle gelen dosya: olmamalı
        }

        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        int bosluk = Gorunum.dp(this, Tema.L);
        kok.setPadding(bosluk, Gorunum.dp(this, Tema.S), bosluk, Gorunum.dp(this, Tema.XL));

        TextView giris = Gorunum.yazi(this, Tema.Stil.GOVDE_K, getString(R.string.kopru_aciklama));
        giris.setTextColor(Gorunum.t().yaziIkincil);
        ekle(kok, giris, Tema.S);

        TextView dilEtiket = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.kopru_onlarin_dili));
        dilEtiket.setTextColor(Gorunum.t().yaziSoluk);
        ekle(kok, dilEtiket, Tema.L);
        dil = new Spinner(this, Spinner.MODE_DROPDOWN);
        dil.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                Diller.adlar()) {
            @Override
            public View getView(int i, View eski, ViewGroup ust) {
                return dilSatiri(super.getView(i, eski, ust));
            }

            @Override
            public View getDropDownView(int i, View eski, ViewGroup ust) {
                return dilSatiri(super.getDropDownView(i, eski, ust));
            }
        });
        dil.setSelection(Diller.oteki(this));
        dil.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> ust, View v, int i, long id) {
                Diller.secildi(KopruActivity.this, i);
                if (aktifIstek != null) durdur();
                listeyiCiz();
                durumYenile();
            }

            @Override
            public void onNothingSelected(AdapterView<?> ust) {
            }
        });
        ekle(kok, dil, Tema.XS);

        durum = Gorunum.yazi(this, Tema.Stil.GOVDE_K);
        durum.setTextColor(Gorunum.t().yaziIkincil);
        ekle(kok, durum, Tema.M);
        hazirla = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, "");
        hazirla.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (aktifIstek != null) durdur();
                else hazirlikBaslat();
            }
        });
        ekle(kok, hazirla, Tema.S);

        girdi = Gorunum.giris(this, getString(R.string.kopru_kendi_cumlen));
        ekle(kok, girdi, Tema.L);
        Button goster = Gorunum.dugme(this, Gorunum.Tur.BIRINCIL, getString(R.string.kopru_cevir_goster));
        goster.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                serbestMetin(v);
            }
        });
        ekle(kok, goster, Tema.S);

        liste = new LinearLayout(this);
        liste.setOrientation(LinearLayout.VERTICAL);
        ekle(kok, liste, Tema.M);

        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(kok);
        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        ekran.addView(new Gorunum.UstCubuk(this, getString(R.string.kopru_adi)).gorunum);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);
        listeyiCiz();
        durumYenile();
    }

    private String kendiDil() {
        return Diller.YEREL[Diller.ana(this)];
    }

    private String hedefDil() {
        return Diller.YEREL[dil.getSelectedItemPosition()];
    }

    private void listeyiCiz() {
        liste.removeAllViews();
        satirlar.clear();
        String kendi = kendiDil();
        String hedef = hedefDil();
        for (Ifadeler.Bolum b : ifadeler.bolumler) {
            TextView baslik = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, b.baslik(kendi));
            baslik.setTextColor(Gorunum.t().yaziSoluk);
            ekle(liste, baslik, Tema.XL);
            for (final Ifadeler.Ifade i : b.ifadeler) {
                LinearLayout kart = new LinearLayout(this);
                kart.setOrientation(LinearLayout.VERTICAL);
                Gorunum.dokunulurKart(kart);
                kart.addView(Gorunum.yazi(this, Tema.Stil.GOVDE_GUCLU, ifadeler.kendi(i, kendi)));
                TextView karsi = Gorunum.yazi(this, Tema.Stil.GOVDE);
                karsi.setPadding(0, Gorunum.dp(this, Tema.XS), 0, 0);
                kart.addView(karsi);
                TextView makine = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, getString(R.string.makine_cevirisi));
                makine.setTextColor(Gorunum.t().yaziSoluk);
                kart.addView(makine);
                satirlar.put(i.kimlik, new TextView[]{karsi, makine});
                satiriYaz(i, hedef);
                kart.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        ifadeyeDokun(v, i);
                    }
                });
                ekle(liste, kart, Tema.S);
            }
        }
    }

    private void satiriYaz(Ifadeler.Ifade i, String hedef) {
        TextView[] s = satirlar.get(i.kimlik);
        if (s == null) return;
        String m = ifadeler.metin(i, hedef);
        if (m != null) {
            s[0].setText(m);
            s[0].setTextColor(Gorunum.t().yazi);
        } else {
            s[0].setText(R.string.kopru_hazir_degil);
            s[0].setTextColor(Gorunum.t().yaziSoluk);
        }
        s[1].setVisibility(ifadeler.makineMi(i, hedef) ? View.VISIBLE : View.GONE);
    }

    private void durumYenile() {
        String hedef = hedefDil();
        int eksik = ifadeler.eksikler(hedef).size();
        int toplam = ifadeler.toplam();
        String ad = Diller.ad(dil.getSelectedItemPosition());
        if (aktifIstek != null && aktifIfade != null && siraToplam > 0) {
            durum.setText(getString(R.string.kopru_hazirlaniyor, siraToplam - sira.size(), siraToplam));
        } else if (aktifIstek != null) {
            durum.setText(R.string.cevriliyor);
        } else if (eksik == 0) {
            durum.setText(getString(R.string.kopru_hepsi_hazir, toplam, ad));
        } else if (servis == null) {
            durum.setText(R.string.baglaniyor);
        } else if (!modelHazir) {
            durum.setText(getString(R.string.kopru_model_yok, toplam - eksik, toplam, ad));
        } else {
            durum.setText(getString(R.string.kopru_eksik, toplam - eksik, toplam, ad));
        }
        boolean hazirlikVar = aktifIstek != null && siraToplam > 0;
        hazirla.setVisibility(hazirlikVar || (eksik > 0 && modelHazir && servis != null) ? View.VISIBLE : View.GONE);
        hazirla.setText(hazirlikVar ? getString(R.string.durdur) : getString(R.string.kopru_hazirla, eksik));
    }

    private void ifadeyeDokun(View v, Ifadeler.Ifade i) {
        String hedef = hedefDil();
        String m = ifadeler.metin(i, hedef);
        int d = dil.getSelectedItemPosition();
        if (m != null) {
            startActivity(GosterActivity.niyet(this, m, ifadeler.kendi(i, kendiDil()), d, ifadeler.makineMi(i, hedef)));
            return;
        }
        if (!cevirebilir(v)) return;
        siraToplam = 0;
        cevir(i, i.ingilizce(), true);
    }

    private void serbestMetin(View v) {
        String metin = girdi.getText().toString().trim();
        if (metin.isEmpty()) {
            Gorunum.ipucu(v, getString(R.string.kopru_once_yaz));
            return;
        }
        if (!cevirebilir(v)) return;
        siraToplam = 0;
        cevir(null, metin, true);
    }

    /** Çeviri istenebilir mi; değilse nedenini düğmenin üstünde söyler. */
    private boolean cevirebilir(View v) {
        if (servis == null) {
            Gorunum.ipucu(v, getString(R.string.baglaniyor));
            return false;
        }
        if (!modelHazir) {
            Gorunum.ipucu(v, getString(R.string.kopru_model_gerek));
            return false;
        }
        if (aktifIstek != null) {
            Gorunum.ipucu(v, getString(R.string.mesgul));
            return false;
        }
        return true;
    }

    private void hazirlikBaslat() {
        if (servis == null || !modelHazir) return;
        sira.clear();
        sira.addAll(ifadeler.eksikler(hedefDil()));
        siraToplam = sira.size();
        sonraki();
    }

    private void sonraki() {
        Ifadeler.Ifade i = sira.poll();
        if (i == null) {
            siraToplam = 0;
            durumYenile();
            return;
        }
        cevir(i, i.ingilizce(), false);
    }

    /** ifade null ise serbest metin. Kaynak olarak ifadenin İngilizcesi verilir (çeviri en iyi oradan). */
    private void cevir(Ifadeler.Ifade ifade, String kaynak, boolean goster) {
        aktifIfade = ifade;
        aktifKaynak = kaynak;
        gosterBitince = goster;
        istekDili = dil.getSelectedItemPosition();
        parca.setLength(0);
        aktifIstek = UUID.randomUUID().toString();
        durumYenile();
        onPlanIste();
        try {
            servis.translate(aktifIstek, kaynak, Diller.KODLAR[istekDili], sonuc);
        } catch (RemoteException e) {
            isiBirak();
            durumYenile();
            durum.setText(R.string.servise_ulasilamadi);
        }
    }

    private void bitti() {
        String t = parca.toString().trim();
        Ifadeler.Ifade ifade = aktifIfade;
        String kaynak = aktifKaynak;
        boolean goster = gosterBitince;
        int d = istekDili;
        aktifIstek = null;
        if (!t.isEmpty() && ifade != null) {
            try {
                ifadeler.makineEkle(Diller.YEREL[d], ifade, t);
            } catch (java.io.IOException e) {
                durum.setText(R.string.kaydedilemedi);
            }
            if (d == dil.getSelectedItemPosition()) satiriYaz(ifade, Diller.YEREL[d]);
        }
        if (goster && !t.isEmpty()) {
            String kendi = ifade != null ? ifadeler.kendi(ifade, kendiDil()) : kaynak;
            startActivity(GosterActivity.niyet(this, t, kendi, d, true));
        }
        if (siraToplam > 0) sonraki();
        else durumYenile();
    }

    private void durdur() {
        if (servis != null && aktifIstek != null) {
            try {
                servis.cancel(aktifIstek);
            } catch (RemoteException ignored) {
                // bağlantı zaten kopmuş
            }
        }
        isiBirak();
        durumYenile();
    }

    private void isiBirak() {
        aktifIstek = null;
        sira.clear();
        siraToplam = 0;
    }

    private View dilSatiri(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Gorunum.stil(t, Tema.Stil.GOVDE);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(Gorunum.dp(this, Tema.L), Gorunum.dp(this, Tema.M), Gorunum.dp(this, Tema.L),
                    Gorunum.dp(this, Tema.M));
        }
        return v;
    }

    private void ekle(LinearLayout ust, View v, int ustBosluk) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Gorunum.dp(this, ustBosluk);
        ust.addView(v, p);
    }

    @Override
    protected void onStart() {
        super.onStart();
        baglandi = bindService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()), baglanti,
                Context.BIND_AUTO_CREATE);
        if (!baglandi) durum.setText(R.string.servis_baslatilamadi);
    }

    @Override
    protected void onStop() {
        if (baglandi) {
            durdur(); // hazırlık yarıda kalırsa yapılanlar saklıdır; düğmeyle sürer
            unbindService(baglanti);
            baglandi = false;
            servis = null;
        }
        super.onStop();
    }

    /** Pil modunda MIUI Core'u dondurmasın (AnaActivity.onPlanIste ile aynı). */
    private void onPlanIste() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            startForegroundService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()));
        } catch (RuntimeException ignored) {
            // arka plandayız ya da Core yok
        }
    }
}
