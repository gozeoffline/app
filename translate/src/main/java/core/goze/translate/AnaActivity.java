package core.goze.translate;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import core.goze.R;
import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/** Goze Çevir ekranı: çeviriyi aynı uygulamadaki CeviriServisi (":ceviri" süreci) yapar. */
public class AnaActivity extends Activity {
    private ITranslationService servis;
    private boolean baglandi;
    private String aktifIstek;
    /** Yükleme notu yalnız bu ekranın ilk isteğinde gösterilir. */
    private boolean ilkIstek = true;
    /** Süre ölçümü (ms, SystemClock.elapsedRealtime). */
    private long baslangic;
    private long ilkParca;
    private LinearLayout kok;
    private TextView durumYazi;
    private TextView cikti;
    private EditText girdi;
    private Spinner dil;
    private final StringBuilder ceviri = new StringBuilder();
    private Button alternatifDugme;
    /** Yalnız çeviri sürerken görünür. */
    private ImageButton durdurDugme;
    /** Paylaş menüsünden gelen metin, servis bağlanınca çevrilecek. */
    private boolean bekleyenCeviri;
    /** Çıktının dili (sesli okuma için); çeviri başlarken seçilen dil. */
    private int ciktiDili;
    private TextToSpeech ses;
    private boolean sesHazir;
    /** Sesli oku ↔ okumayı durdur; simgesi okuma durumuna göre değişir. */
    private ImageButton okuDugme;
    private boolean okuyor;

    private final ServiceConnection baglanti = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder binder) {
            servis = ITranslationService.Stub.asInterface(binder);
            try {
                // API 1 servisi alternatif çeviriyi bilmez.
                alternatifDugme.setVisibility(servis.apiVersion() >= 2 ? View.VISIBLE : View.GONE);
                boolean hazir = servis.isModelReady();
                if (bekleyenCeviri && hazir) {
                    bekleyenCeviri = false;
                    cevir(false);
                    return;
                }
                durumYazi.setText(hazir ? R.string.cevir_hazir : R.string.cevir_model_yok);
            } catch (RemoteException e) {
                durumYazi.setText(R.string.servise_ulasilamadi);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
            servis = null;
            durumYazi.setText(R.string.servis_koptu);
        }

        // Model servisi zorla durdurulursa bağlantı ölür; yeniden kur.
        @Override
        public void onBindingDied(ComponentName ad) {
            servis = null;
            if (!baglandi) return;
            unbindService(this);
            Intent niyet = new Intent("core.goze.TRANSLATE").setPackage(getPackageName());
            bindService(niyet, this, Context.BIND_AUTO_CREATE);
            durumYazi.setText(R.string.servis_yeniden);
        }
    };

    private final ITranslationCallback sonuc = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(String id, String p) {
            goster(id, p, null, false);
        }

        @Override
        public void onDone(String id) {
            goster(id, "", null, true);
        }

        @Override
        public void onError(String id, int kod) {
            goster(id, "", kod == ITranslationService.ERROR_TOO_LONG ? getString(R.string.cevir_cok_uzun)
                    : kod == ITranslationService.ERROR_BUSY ? getString(R.string.mesgul)
                    : getString(R.string.cevrilemedi, kod), false);
        }
    };

    private void goster(final String id, final String p, final String durum, final boolean bitti) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (id == null || !id.equals(aktifIstek)) return;
                long simdi = SystemClock.elapsedRealtime();
                if (ilkParca == 0 && !p.isEmpty()) ilkParca = simdi;
                ceviri.append(p);
                cikti.setText(ceviri);
                if (bitti || durum != null) suruyor(null);
                if (bitti) {
                    durumYazi.setText(getString(R.string.cevir_tamamlandi,
                            (simdi - baslangic) / 1000.0,
                            ((ilkParca == 0 ? simdi : ilkParca) - baslangic) / 1000.0));
                } else if (durum != null) {
                    durumYazi.setText(durum);
                }
            }
        });
    }

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        int bosluk = Gorunum.dp(this, Tema.L);
        kok.setPadding(bosluk, Gorunum.dp(this, Tema.S), bosluk, bosluk);

        durumYazi = Gorunum.yazi(this, Tema.Stil.GOVDE_K);
        durumYazi.setTextColor(Gorunum.t().yaziIkincil);
        ekle(durumYazi, Tema.S);

        girdi = Gorunum.giris(this, getString(R.string.cevir_ipucu));
        girdi.setMinLines(3);
        girdi.setGravity(Gravity.TOP | Gravity.START);
        ekle(girdi, Tema.M);

        TextView hedef = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.hedef_dil));
        hedef.setTextColor(Gorunum.t().yaziSoluk);
        ekle(hedef, Tema.L);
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
        dil.setBackground(Gorunum.sekil(this, Gorunum.t().zeminYumusak, Gorunum.t().cizgi, Gorunum.t().koseDugme));
        dil.setPopupBackgroundDrawable(Gorunum.sekil(this, Gorunum.t().zeminYumusak, Gorunum.t().cizgi,
                Gorunum.t().koseKart));
        dil.setSelection(Diller.oteki(this));
        dil.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> ust, View v, int i, long id) {
                Diller.secildi(AnaActivity.this, i);
            }

            @Override
            public void onNothingSelected(AdapterView<?> ust) {
            }
        });
        ekle(dil, Tema.XS);

        Button cevirDugme = Gorunum.dugme(this, Gorunum.Tur.BIRINCIL, getString(R.string.cevir_dugme));
        cevirDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cevir(false);
            }
        });
        durdurDugme = Gorunum.simgeDugme(this, "durdur", getString(R.string.ceviriyi_durdur));
        durdurDugme.setVisibility(View.GONE);
        durdurDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                durdur();
                durumYazi.setText(R.string.durduruldu);
                Gorunum.ipucu(v, getString(R.string.ceviri_durduruldu));
            }
        });
        LinearLayout birinci = new LinearLayout(this);
        birinci.setBaselineAligned(false);
        birinci.addView(cevirDugme, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        // Boşluk durdurun solunda: gizliyken Çevir tam genişlikte kalır.
        LinearLayout.LayoutParams kare = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        kare.leftMargin = Gorunum.dp(this, Tema.S);
        birinci.addView(durdurDugme, kare);
        ekle(birinci, Tema.L);
        alternatifDugme = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, getString(R.string.alternatif));
        alternatifDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cevir(true);
            }
        });
        alternatifDugme.setVisibility(View.GONE);
        ekle(alternatifDugme, Tema.S);

        cikti = Gorunum.yazi(this, Tema.Stil.GOVDE_B);
        cikti.setTextColor(Gorunum.t().yaziGuclu);
        cikti.setTextIsSelectable(true);
        cikti.setMinLines(3);
        Gorunum.kart(cikti);
        ekle(cikti, Tema.XXL);

        LinearLayout eylemler = new LinearLayout(this);
        etiket(eylemler, "kopyala", getString(R.string.kopyala), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ceviriYok(v)) return;
                ClipboardManager pano = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                pano.setPrimaryClip(ClipData.newPlainText(getString(R.string.cevir_adi), ceviri.toString()));
                Gorunum.ipucu(v, getString(R.string.kopyalandi));
            }
        });
        okuDugme = etiket(eylemler, "sesli_oku", getString(R.string.sesli_oku), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (okuyor) {
                    if (ses != null) ses.stop();
                    okumaDurumu(false);
                    Gorunum.ipucu(v, getString(R.string.okuma_durduruldu));
                    return;
                }
                if (ceviriYok(v)) return;
                if (sesliOku()) Gorunum.ipucu(v, getString(R.string.okunuyor_ipucu));
            }
        });
        etiket(eylemler, "paylas", getString(R.string.paylas), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ceviriYok(v)) return;
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, ceviri.toString());
                startActivity(Intent.createChooser(i, getString(R.string.paylas)));
            }
        });
        ekle(eylemler, Tema.M);

        ses = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int durum) {
                sesHazir = durum == TextToSpeech.SUCCESS;
            }
        });
        ses.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
                okumaDurumuUi(true);
            }

            @Override
            public void onDone(String id) {
                okumaDurumuUi(false);
            }

            @Override
            public void onError(String id) {
                okumaDurumuUi(false);
            }

            @Override
            public void onStop(String id, boolean kesildi) {
                okumaDurumuUi(false);
            }
        });

        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(kok);
        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        Gorunum.UstCubuk ust = new Gorunum.UstCubuk(this);
        ekran.addView(ust.gorunum);
        ekran.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);
        if (kayit == null) paylasilan(getIntent());
    }

    /**
     * Başka uygulamadan "Paylaş → Goze Çevir": metin girişe gelir ve çevrilir. Metin ana dildeyse (uygulamanın
     * dili) öteki dile, değilse ana dile çevrilir (Diller.hedef); dil sonradan değiştirilebilir.
     */
    private void paylasilan(Intent niyet) {
        if (niyet == null || !Intent.ACTION_SEND.equals(niyet.getAction())) return;
        CharSequence m = niyet.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (m == null || m.toString().trim().isEmpty()) return;
        String metin = m.toString().trim();
        girdi.setText(metin);
        dil.setSelection(Diller.hedef(this, metin));
        bekleyenCeviri = true;
        if (servis != null) {
            try {
                if (servis.isModelReady()) {
                    bekleyenCeviri = false;
                    cevir(false);
                }
            } catch (RemoteException ignored) {
                // bağlanınca denenir
            }
        }
    }

    private void ekle(View v, int ustBosluk) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Gorunum.dp(this, ustBosluk);
        kok.addView(v, p);
    }

    /** Çıktının altındaki küçük simgeli hap (Sor'daki cevap düğmeleriyle aynı); basılı tutunca adı görünür. */
    private ImageButton etiket(LinearLayout satir, String simge, String ad, View.OnClickListener d) {
        ImageButton b = Gorunum.simgeDugme(this, simge, ad);
        Gorunum.simgeDugmeTuru(b, Gorunum.Tur.ETIKET);
        b.setOnClickListener(d);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
        p.rightMargin = Gorunum.dp(this, Tema.S);
        satir.addView(b, p);
        return b;
    }

    private boolean ceviriYok(View v) {
        if (ceviri.toString().trim().length() > 0) return false;
        Gorunum.ipucu(v, getString(R.string.henuz_ceviri_yok));
        return true;
    }

    private void okumaDurumuUi(final boolean acik) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                okumaDurumu(acik);
            }
        });
    }

    private void okumaDurumu(boolean acik) {
        okuyor = acik;
        if (okuDugme != null) {
            Gorunum.simge(okuDugme, acik ? "durdur" : "sesli_oku",
                    getString(acik ? R.string.okumayi_durdur : R.string.sesli_oku));
        }
    }

    private View dilSatiri(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Gorunum.stil(t, Tema.Stil.GOVDE);
            t.setPadding(Gorunum.dp(this, Tema.L), Gorunum.dp(this, Tema.M), Gorunum.dp(this, Tema.L),
                    Gorunum.dp(this, Tema.M));
        }
        return v;
    }

    /**
     * Yalnız telefonda yüklü seslerle okur: internet isteyen ses metni dışarı yollar,
     * "metin telefondan çıkmaz" ilkesine aykırıdır.
     */
    private boolean sesliOku() {
        String metin = ceviri.toString().trim();
        if (metin.isEmpty()) return false;
        if (ses == null || !sesHazir) {
            durumYazi.setText(R.string.ses_hazir_degil);
            if (okuDugme != null) Gorunum.ipucu(okuDugme, getString(R.string.ses_hazir_degil_kisa));
            return false;
        }
        String dilKodu = Diller.YEREL[ciktiDili];
        Voice secilen = null;
        try {
            Set<Voice> sesler = ses.getVoices();
            if (sesler != null) {
                for (Voice v : sesler) {
                    if (v.isNetworkConnectionRequired()) continue;
                    Set<String> ozellik = v.getFeatures();
                    if (ozellik != null && ozellik.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                    if (!dilKodu.equals(v.getLocale().getLanguage())) continue;
                    if (secilen == null || v.getQuality() > secilen.getQuality()) secilen = v;
                }
            }
        } catch (RuntimeException e) {
            secilen = null; // bazı motorlar ses listesinde hata verebiliyor
        }
        if (secilen == null) {
            durumYazi.setText(getString(R.string.ses_yok, Diller.ad(ciktiDili)));
            if (okuDugme != null) Gorunum.ipucu(okuDugme, getString(R.string.ses_yok_kisa));
            return false;
        }
        ses.setVoice(secilen);
        return ses.speak(metin, TextToSpeech.QUEUE_FLUSH, null, "goze-oku") == TextToSpeech.SUCCESS;
    }

    private void cevir(boolean alternatif) {
        String metin = girdi.getText().toString().trim();
        if (metin.isEmpty()) return;
        if (servis == null) {
            durumYazi.setText(R.string.servis_bagli_degil);
            return;
        }
        durdur();
        if (ses != null) ses.stop();
        ciktiDili = dil.getSelectedItemPosition();
        suruyor(UUID.randomUUID().toString());
        ceviri.setLength(0);
        cikti.setText("");
        durumYazi.setText(ilkIstek ? R.string.cevriliyor_ilk : R.string.cevriliyor);
        ilkIstek = false;
        baslangic = SystemClock.elapsedRealtime();
        ilkParca = 0;
        onPlanIste();
        try {
            if (alternatif) {
                servis.translateWithOption(aktifIstek, metin, Diller.KODLAR[ciktiDili],
                        ITranslationService.OPTION_ALTERNATIVE, sonuc);
            } else {
                servis.translate(aktifIstek, metin, Diller.KODLAR[ciktiDili], sonuc);
            }
        } catch (RemoteException e) {
            suruyor(null);
            durumYazi.setText(R.string.servise_ulasilamadi);
        }
    }

    /** Süren isteği ayarlar; Durdur yalnız istek varken görünür. */
    private void suruyor(String istek) {
        aktifIstek = istek;
        if (durdurDugme != null) durdurDugme.setVisibility(istek != null ? View.VISIBLE : View.GONE);
    }

    private void durdur() {
        if (servis != null && aktifIstek != null) {
            try {
                servis.cancel(aktifIstek);
            } catch (RemoteException ignored) {
                // bağlantı zaten kopmuş
            }
        }
        suruyor(null);
    }

    @Override
    protected void onDestroy() {
        if (ses != null) ses.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent niyet = new Intent("core.goze.TRANSLATE").setPackage(getPackageName());
        boolean basarili = bindService(niyet, baglanti, Context.BIND_AUTO_CREATE);
        baglandi = true;
        durumYazi.setText(basarili ? R.string.baglaniyor : R.string.servis_baslatilamadi);
    }

    @Override
    protected void onStop() {
        if (ses != null) ses.stop();
        if (baglandi) {
            durdur();
            unbindService(baglanti);
            baglandi = false;
            servis = null;
        }
        super.onStop();
    }

    /**
     * Core'dan iş sürerken ön planda kalmasını ister: yoksa pil modunda MIUI Core'u ~5 sn sonra donduruyor ve
     * yazı yarıda kalıyor. Yalnız ekrandayken izin var; değilse sessizce geçilir.
     */
    private void onPlanIste() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            startForegroundService(new Intent("core.goze.TRANSLATE").setPackage(getPackageName()));
        } catch (RuntimeException ignored) {
            // arka plandayız ya da Core yok
        }
    }
}
