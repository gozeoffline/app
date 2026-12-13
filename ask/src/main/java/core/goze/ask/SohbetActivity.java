package core.goze.ask;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import core.goze.api.IChatService;
import core.goze.api.IChatCallback;
import core.goze.R;
import core.goze.tema.Dil;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/** Sohbet ekranı. Açılışta yeni sohbet; geçmiş "Sohbetler" menüsünde. */
public class SohbetActivity extends Activity {
    private static final int GECMIS = 1;
    private static final int PDF_KAYDET = 2;
    /** Modele gönderilen geçmiş üst sınırı; Goze bağlama sığmayanı ayrıca kırpar. */
    private static final int GECMIS_KARAKTER = 24000;

    /** Seçili paket: karşılama, öneriler, talimat, kartlar (varsayılan gömülü "Acil durum"). */
    private Paket paket;
    private String paketImza;

    private SohbetDeposu depo;
    private long sohbetId;
    private final List<SohbetDeposu.Mesaj> mesajlar = new ArrayList<>();

    private LinearLayout liste;
    private ScrollView kaydirma;
    private EditText giris;
    private ImageButton gonderDugme;
    /** Gönder düğmesinin şu anki simgesi: "gonder", "durdur" ya da "kapat" (sıradan çıkar). */
    private String gonderIsi = "gonder";
    private TextView durum;
    private View eylemler;

    private IChatService servis;
    private boolean bagli;
    private boolean ilkIstek = true;
    private String aktifIstek;
    /** Cevabı yazılan sohbet; ekranda başka sohbet açıkken de yazım sürer ve oraya kaydedilir. */
    private long aktifSohbet;
    /** Cevap bekleyen sohbetler, sırayla. */
    private final List<Long> sira = new ArrayList<>();
    private TextView siraGorunum;
    private boolean kapaniyor;
    private StringBuilder cevap;
    private TextView cevapGorunum;
    private Gorunum.UstCubuk ust;
    private SesleYazma ses;
    /** Açılışta sistem talimatını önceden işleten istek (bkz. isit); cevabı kullanılmaz. */
    private volatile String isinmaIstek;
    /** Kaydedilmek üzere seçilen soru/cevap (dosya seçici dönene kadar). */
    private String pdfSoru, pdfCevap;
    private TextToSpeech okuyucu;
    private boolean okuyucuHazir;
    private String bekleyenOkuma;
    private ImageButton okuDugme;
    private ImageButton mikrofon;
    /** Dinleme başladığında girişte olan metin; tanınan söz bunun sonuna eklenir. */
    private String sesOncesi = "";

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        depo = SohbetDeposu.al(this);
        paket = PaketDeposu.secili(this);
        paketImza = paket.imza();
        // Veritabanını hemen aç: eski sürümden kalan silinmiş artıklar açılışta temizlenir.
        new Thread(new Runnable() {
            @Override
            public void run() {
                depo.getWritableDatabase();
            }
        }).start();
        // Son uygulamalar ekranında sohbetin görüntüsü saklanmasın.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);

        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        ust = new Gorunum.UstCubuk(this);
        // simge: yazılı düğmeler Almanca, Tamilce gibi dillerde başlığa yer bırakmıyordu
        ust.simgeEylem("yeni", getString(R.string.yeni), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                yeni();
            }
        });
        ust.simgeEylem("gecmis", getString(R.string.gecmis), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(SohbetActivity.this, GecmisActivity.class), GECMIS);
            }
        });
        ust.simgeEylem("ayarlar", getString(R.string.ayarlar), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SohbetActivity.this, AyarlarActivity.class));
            }
        });
        kok.addView(ust.gorunum);

        kaydirma = new ScrollView(this);
        liste = new LinearLayout(this);
        liste.setOrientation(LinearLayout.VERTICAL);
        liste.setPadding(dp(Tema.L), dp(Tema.S), dp(Tema.L), dp(Tema.L));
        kaydirma.addView(liste);
        kok.addView(kaydirma, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        durum = Gorunum.yazi(this, Tema.Stil.ACIKLAMA);
        durum.setTextColor(Gorunum.t().yaziSoluk);
        durum.setPadding(dp(Tema.L), 0, dp(Tema.L), 0);
        kok.addView(durum);

        LinearLayout alt = new LinearLayout(this);
        alt.setGravity(Gravity.BOTTOM);
        // Taban çizgisi hizası kapalı: yoksa Gönder, çok satırlı girişin ilk satırına yapışıyor.
        alt.setBaselineAligned(false);
        alt.setPadding(dp(Tema.M), dp(Tema.S), dp(Tema.M), dp(Tema.M));
        giris = Gorunum.giris(this, getString(R.string.sor_ipucu));
        giris.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        giris.setMaxLines(6);
        // Klavye bu metinlerden öğrenmesin (kişisel sözlük, öneriler).
        giris.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        gp.setMarginEnd(dp(Tema.S));
        alt.addView(giris, gp);
        if (SesleYazma.destekleniyor()) {
            ses = new SesleYazma(this, sesDinleyici);
            mikrofon = Gorunum.simgeDugme(this, "mikrofon", getString(R.string.sesle_yaz));
            mikrofon.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (ses.dinliyorMu()) {
                        ses.durdur();
                    } else {
                        sesOncesi = giris.getText().toString().trim();
                        ses.baslat();
                    }
                }
            });
            LinearLayout.LayoutParams mp = (LinearLayout.LayoutParams) mikrofon.getLayoutParams();
            mp.setMarginEnd(dp(Tema.S));
            alt.addView(mikrofon, mp);
        }
        gonderDugme = Gorunum.simgeDugme(this, "gonder", getString(R.string.gonder));
        Gorunum.simgeDugmeTuru(gonderDugme, Gorunum.Tur.BIRINCIL);
        gonderDugme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dugmeTiklandi();
            }
        });
        alt.addView(gonderDugme);
        kok.addView(Gorunum.ayirici(this));
        kok.addView(alt);
        Gorunum.kenarBosluklari(kok);
        setContentView(kok);

        long id = kayit != null ? kayit.getLong("sohbet", 0) : 0;
        if (id != 0 && depo.baslik(id) != null) yukle(id);
        else yeni();
        if (kayit == null) paylasilan(getIntent());

        Intent niyet = new Intent("core.goze.CHAT").setPackage(getPackageName());
        bagli = bindService(niyet, baglanti, Context.BIND_AUTO_CREATE);
        if (!bagli) durum.setText(R.string.servis_baslatilamadi);
    }

    // Bağlantı ekran yaşadıkça sürer: model arka plana geçince de bellekte kalır, cevap yarıda kesilmez.
    private final ServiceConnection baglanti = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder binder) {
            servis = IChatService.Stub.asInterface(binder);
            try {
                if (!servis.isModelReady()) {
                    durum.setText(R.string.sohbet_model_yok);
                } else if (aktifIstek == null) {
                    durum.setText("");
                    sonraki(); // bağlantı kopukken sıraya girenler
                    if (aktifIstek == null) isit();
                }
            } catch (RemoteException e) {
                servis = null;
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
            servis = null;
            if (aktifIstek != null) bitir(getString(R.string.servis_kapandi));
        }

        // Sistem model servisini zorla durdurursa (ör. MIUI bellek servisi) bağlantı ölür; kendiliğinden yeniden kurulmaz.
        @Override
        public void onBindingDied(ComponentName ad) {
            servis = null;
            if (aktifIstek != null) bitir(getString(R.string.servis_kapandi));
            if (bagli) unbindService(this);
            bagli = false;
            if (kapaniyor) return;
            Intent niyet = new Intent("core.goze.CHAT").setPackage(getPackageName());
            bagli = bindService(niyet, this, Context.BIND_AUTO_CREATE);
        }
    };

    private final IChatCallback.Stub sonuc = new IChatCallback.Stub() {
        @Override
        public void onPartial(final String istekId, final String metin) {
            if (istekId.equals(isinmaIstek)) { // talimat işlendi, ilk parça geldi: yeter
                isinmaIstek = null;
                IChatService s = servis;
                try {
                    if (s != null) s.cancel(istekId);
                } catch (RemoteException ignored) {
                    // Core kapanmış
                }
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!istekId.equals(aktifIstek)) return;
                    cevap.append(metin);
                    if (cevapGorunum == null) return; // başka sohbet açık
                    boolean altta = alttaMi();
                    durum.setText("");
                    cevapGorunum.setText(Bicim.bicimle(SohbetActivity.this, cevap));
                    if (altta) asagi();
                }
            });
        }

        @Override
        public void onDone(final String istekId, final boolean yarim) {
            if (istekId.equals(isinmaIstek)) isinmaIstek = null;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (istekId.equals(aktifIstek)) bitir(yarim ? getString(R.string.cevap_kesildi) : null);
                }
            });
        }

        @Override
        public void onError(final String istekId, final int kod) {
            if (istekId.equals(isinmaIstek)) isinmaIstek = null;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (istekId.equals(aktifIstek)) bitir(hataMetni(kod));
                }
            });
        }
    };

    private String hataMetni(int kod) {
        switch (kod) {
            case IChatService.ERROR_NO_MODEL:
                return getString(R.string.sohbet_model_yok);
            case IChatService.ERROR_TOO_LONG:
                return getString(R.string.mesaj_cok_uzun);
            case IChatService.ERROR_BUSY:
                return getString(R.string.mesgul);
            default:
                return getString(R.string.cevap_uretilemedi, kod);
        }
    }

    // ------------------------------------------------------------------ sohbet akışı

    private void gonder() {
        String metin = giris.getText().toString().trim();
        if (metin.isEmpty() || sohbetMesgul(sohbetId)) return;
        if (servis == null) {
            durum.setText(R.string.servise_ulasilamadi);
            return;
        }
        if (sohbetId == 0) {
            sohbetId = depo.yeniSohbet(baslikYap(metin));
            setTitle(depo.baslik(sohbetId));
            liste.removeAllViews(); // karşılama
        }
        long id = depo.mesajEkle(sohbetId, "user", metin);
        mesajlar.add(new SohbetDeposu.Mesaj(id, "user", metin));
        giris.setText("");
        eylemleriKaldir();
        balon("user", metin);
        baslat(sohbetId);
    }

    /** Motor boşsa hemen cevap ister; değilse sohbeti sıraya alır (tek motor, tek cevap). */
    private void baslat(long sohbet) {
        if (aktifIstek == null) {
            iste(sohbet);
            return;
        }
        if (!sira.contains(sohbet)) sira.add(sohbet);
        if (sohbet == sohbetId) siraBalonu();
        durumNotu();
        dugmeGuncelle();
    }

    /** Sıradaki ilk geçerli sohbeti başlatır (silinmiş ya da cevabı olmuşsa atlar). */
    private void sonraki() {
        while (aktifIstek == null && servis != null && !sira.isEmpty()) {
            long s = sira.remove(0);
            if (depo.baslik(s) != null) iste(s);
        }
        dugmeGuncelle();
    }

    /** Geçmişle birlikte cevap ister. Son mesaj kullanıcının değilse istemez. */
    private void iste(long sohbet) {
        List<SohbetDeposu.Mesaj> m = sohbet == sohbetId ? mesajlar : depo.mesajlar(sohbet);
        if (m.isEmpty() || !"user".equals(m.get(m.size() - 1).rol)) return;
        List<String> roller = new ArrayList<>();
        List<String> icerikler = new ArrayList<>();
        roller.add("system");
        icerikler.add(sistemMesaji());
        int bas = m.size() - 1;
        int toplam = m.get(bas).icerik.length();
        while (bas > 0 && toplam + m.get(bas - 1).icerik.length() <= GECMIS_KARAKTER) {
            bas--;
            toplam += m.get(bas).icerik.length();
        }
        while (bas < m.size() - 1 && !"user".equals(m.get(bas).rol)) bas++;
        for (int i = bas; i < m.size(); i++) {
            roller.add(m.get(i).rol);
            icerikler.add(m.get(i).icerik);
        }

        cevap = new StringBuilder();
        aktifSohbet = sohbet;
        aktifIstek = UUID.randomUUID().toString();
        if (sohbet == sohbetId) {
            siraBalonuKaldir();
            eylemleriKaldir();
            cevapGorunum = balon("assistant", "…");
            durum.setText(ilkIstek ? R.string.dusunuyor_ilk : R.string.dusunuyor);
        } else {
            cevapGorunum = null;
            durumNotu();
        }
        ilkIstek = false;
        dugmeGuncelle();
        try {
            onPlanIste();
            servis.chat(aktifIstek, roller.toArray(new String[0]), icerikler.toArray(new String[0]), sonuc);
        } catch (RemoteException | RuntimeException e) {
            bitir(getString(R.string.servise_ulasilamadi));
        }
    }

    /**
     * Isınma: model yüklenir yüklenmez sistem talimatını Core'a işletir; Core istemi önbellekte tutar, kullanıcının
     * ilk sorusu yalnız kendi metnini işler (Helio G99'da ilk parça ~4,3 sn yerine ~0,6 sn). İlk parça gelince
     * iptal edilir. Sözleşmede değişiklik yok: boş soruyla sıradan bir sohbet isteğidir.
     */
    private void isit() {
        if (servis == null || aktifIstek != null || !sira.isEmpty() || isinmaIstek != null) return;
        String id = "isinma-" + UUID.randomUUID();
        isinmaIstek = id;
        onPlanIste(); // pilde MIUI Core'u dondurmasın
        try {
            servis.chat(id, new String[]{"system", "user"}, new String[]{sistemMesaji(), ""}, sonuc);
        } catch (RemoteException | RuntimeException e) {
            isinmaIstek = null;
        }
    }

    private String sistemMesaji() {
        String tarih = new SimpleDateFormat("d MMMM yyyy, EEEE", Locale.getDefault()).format(new Date());
        return "You are " + getString(R.string.sor_adi) + ", a helpful assistant that runs fully offline on the user's phone."
                + " Always answer in the language of the user's last message."
                // Paketin amacı (gömülü "Acil durum": önce güvenlik, kısa adımlar, 112). Paket değişince önbellek
                // buradan sonrasını yeniden hesaplar.
                + paket.talimatEki()
                + " The app (not you) can save any answer as a PDF: the user taps the PDF button under the answer."
                + " If the user asks for a PDF, document or file: write only the content itself as plain text or"
                + " Markdown, then add one short plain sentence in the user's language saying they can tap the PDF"
                + " button under this answer to save it. Never say you are unable to make a PDF."
                + " Never write HTML, buttons, links or code to create a file."
                + " If you are not sure about something, say so instead of guessing."
                + " You have no internet access and your knowledge may be out of date."
                // Değişebilen kısımlar sonda: önceki kısım Core'un önbelleğinde aynı kalsın.
                + Ayarlar.uzunlukTalimati(this)
                + " Today's date: " + tarih + ".";
    }

    private void durdur() {
        if (aktifIstek == null) return;
        try {
            if (servis != null) servis.cancel(aktifIstek);
        } catch (RemoteException ignored) {
            // servis kapanmış
        }
        bitir(getString(R.string.durduruldu));
    }

    /** Açık sohbetin sırasını iptal eder; soru kalır, "Yeniden dene" ile istenebilir. */
    private void siradanCikar() {
        sira.remove(sohbetId);
        siraBalonuKaldir();
        eylemleriGoster();
        durumNotu();
        dugmeGuncelle();
    }

    /** Akan cevabı bitirir, boş değilse kaydeder, sonra sıradakini başlatır. not: durum satırı açıklaması. */
    private void bitir(String not) {
        if (aktifIstek == null) return;
        aktifIstek = null;
        String c = cevap.toString().trim();
        boolean gorunur = cevapGorunum != null && sohbetId == aktifSohbet;
        long id = 0;
        if (!c.isEmpty() && depo.baslik(aktifSohbet) != null) { // sohbet bu arada silinmiş olabilir
            id = depo.mesajEkle(aktifSohbet, "assistant", c);
        }
        if (gorunur) {
            if (id != 0) {
                mesajlar.add(new SohbetDeposu.Mesaj(id, "assistant", c));
                cevapGorunum.setText(Bicim.bicimle(this, c));
            } else {
                liste.removeView(cevapGorunum);
            }
            eylemleriGoster();
        }
        cevapGorunum = null;
        durum.setText(gorunur && not != null ? not : "");
        if (!kapaniyor) sonraki();
        if (aktifIstek == null || sohbetId != aktifSohbet) durumNotu();
        dugmeGuncelle();
    }

    private void yenidenUret() {
        if (sohbetMesgul(sohbetId) || mesajlar.isEmpty()) return;
        SohbetDeposu.Mesaj son = mesajlar.get(mesajlar.size() - 1);
        eylemleriKaldir();
        if ("assistant".equals(son.rol)) {
            depo.mesajSil(son.id);
            mesajlar.remove(mesajlar.size() - 1);
            liste.removeViewAt(liste.getChildCount() - 1);
        }
        if (!mesajlar.isEmpty()) baslat(sohbetId);
    }

    /** Bu sohbette cevap yazılıyor ya da sırada mı? */
    private boolean sohbetMesgul(long sohbet) {
        return sohbet != 0 && ((aktifIstek != null && sohbet == aktifSohbet) || sira.contains(sohbet));
    }

    /** Gönder / Durdur / Sıradan çıkar: açık sohbetin durumuna göre. */
    private void dugmeGuncelle() {
        String simge = aktifIstek != null && sohbetId == aktifSohbet ? "durdur"
                : sohbetId != 0 && sira.contains(sohbetId) ? "kapat" : "gonder";
        if (simge.equals(gonderIsi)) return;
        gonderIsi = simge;
        // Alışılmış simgeler: yukarı ok gönderir, kare durdurur, çarpı sıradan çıkarır.
        Gorunum.simge(gonderDugme, simge, getString(simge.equals("gonder") ? R.string.gonder
                : simge.equals("durdur") ? R.string.durdur : R.string.siradan_cikar));
        Gorunum.simgeDugmeTuru(gonderDugme, simge.equals("kapat") ? Gorunum.Tur.CERCEVELI
                : Gorunum.Tur.BIRINCIL);
    }

    private void dugmeTiklandi() {
        if (ses != null) ses.kapat();
        okumayiDurdur(); // yeni soru: önceki cevabın okunması biter
        if (aktifIstek != null && sohbetId == aktifSohbet) durdur();
        else if (sohbetId != 0 && sira.contains(sohbetId)) siradanCikar();
        else gonder();
    }

    /** Başka sohbette cevap yazılırken açık sohbet hakkında bilgi. */
    private void durumNotu() {
        if (aktifIstek == null || sohbetId == aktifSohbet) return;
        int yer = sira.indexOf(sohbetId);
        durum.setText(yer >= 0 ? getString(R.string.sira_yer, yer + 1) : getString(R.string.sira_baska));
    }

    private void siraBalonu() {
        siraBalonuKaldir();
        TextView t = Gorunum.yazi(this, Tema.Stil.GOVDE_K, getString(R.string.sira_balonu));
        t.setTextColor(Gorunum.t().yaziSoluk);
        t.setPadding(0, dp(Tema.M), 0, dp(Tema.XS));
        siraGorunum = t;
        liste.addView(t);
        asagi();
    }

    private void siraBalonuKaldir() {
        if (siraGorunum != null) liste.removeView(siraGorunum);
        siraGorunum = null;
    }

    // ------------------------------------------------------------------ görünüm

    /** Süren cevap durmaz: kendi sohbetine yazılmaya devam eder. */
    private void yeni() {
        cevapGorunum = null;
        siraGorunum = null;
        sohbetId = 0;
        mesajlar.clear();
        setTitle(R.string.sor_adi);
        liste.removeAllViews();
        eylemler = null;
        karsilama();
        durum.setText("");
        durumNotu();
        dugmeGuncelle();
    }

    private void yukle(long id) {
        cevapGorunum = null;
        siraGorunum = null;
        sohbetId = id;
        mesajlar.clear();
        mesajlar.addAll(depo.mesajlar(id));
        setTitle(depo.baslik(id));
        liste.removeAllViews();
        eylemler = null;
        for (SohbetDeposu.Mesaj m : mesajlar) balon(m.rol, m.icerik);
        if (aktifIstek != null && id == aktifSohbet) {
            cevapGorunum = balon("assistant", cevap.length() == 0 ? "…" : cevap.toString()); // akış sürüyor
        } else if (sira.contains(id)) {
            siraBalonu();
        } else if (mesajlar.isEmpty()) {
            karsilama();
        } else {
            eylemleriGoster();
        }
        durum.setText("");
        durumNotu();
        dugmeGuncelle();
        kaydirma.post(new Runnable() {
            @Override
            public void run() {
                kaydirma.scrollTo(0, liste.getHeight());
            }
        });
    }

    private void karsilama() {
        android.widget.ImageView amblem = Gorunum.amblem(this, 56);
        LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) amblem.getLayoutParams();
        ap.topMargin = dp(Tema.X3);
        liste.addView(amblem, ap);
        TextView ust = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.cevrimdisi_burada));
        ust.setTextColor(Gorunum.t().yaziSoluk);
        ust.setPadding(0, dp(Tema.XL), 0, dp(Tema.S));
        liste.addView(ust);
        TextView baslik = Gorunum.yazi(this, Tema.Stil.GOSTERIM_O,
                paket.karsilamaBaslik.isEmpty() ? getString(R.string.karsilama_baslik) : paket.karsilamaBaslik);
        Gorunum.icerikYonu(baslik);
        baslik.setTextColor(Gorunum.t().yaziGuclu);
        liste.addView(baslik);
        TextView t = Gorunum.yazi(this, Tema.Stil.GOVDE_K, paket.karsilamaMetin.isEmpty()
                ? getString(R.string.karsilama_metin) : paket.karsilamaMetin);
        Gorunum.icerikYonu(t);
        t.setTextColor(Gorunum.t().yaziIkincil);
        t.setPadding(0, dp(Tema.S), 0, dp(Tema.XXL));
        liste.addView(t);
        if (!paket.gomulu) {
            TextView k = Gorunum.yazi(this, Tema.Stil.ACIKLAMA, getString(R.string.paket_koken, paket.ad, paket.koken(this)));
            k.setTextColor(Gorunum.t().yaziSoluk);
            k.setPadding(0, 0, 0, dp(Tema.L));
            liste.addView(k);
        }
        if (!paket.kartlar.isEmpty()) {
            TextView kb = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.hazir_bilgiler));
            kb.setTextColor(Gorunum.t().yaziSoluk);
            kb.setPadding(0, 0, 0, dp(Tema.S));
            liste.addView(kb);
            for (final Paket.Kart kart : paket.kartlar) {
                Button b = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, kart.baslik);
                Gorunum.stil(b, Tema.Stil.GOVDE_K_GUCLU);
                Gorunum.icerikYonu(b);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(SohbetActivity.this, KartActivity.class)
                                .putExtra(KartActivity.PAKET, paket.kimlik).putExtra(KartActivity.DOSYA, kart.dosya));
                    }
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                p.bottomMargin = dp(Tema.S);
                liste.addView(b, p);
            }
            if (!paket.oneriler.isEmpty()) {
                TextView ob = Gorunum.yazi(this, Tema.Stil.UST_ETIKET, getString(R.string.sorular));
                ob.setTextColor(Gorunum.t().yaziSoluk);
                ob.setPadding(0, dp(Tema.L), 0, dp(Tema.S));
                liste.addView(ob);
            }
        }
        for (final String o : paket.oneriler) {
            Button b = Gorunum.dugme(this, Gorunum.Tur.CERCEVELI, o);
            Gorunum.stil(b, Tema.Stil.GOVDE_K);
            Gorunum.icerikYonu(b);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    giris.setText(o); // acil durumda tek dokunuş: doğrudan gönder
                    gonder();
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(Tema.S);
            liste.addView(b, p);
        }
    }

    private TextView balon(String rol, String metin) {
        TextView t = Gorunum.yazi(this, Tema.Stil.GOVDE);
        Gorunum.icerikYonu(t);
        t.setTextIsSelectable(true);
        LinearLayout.LayoutParams p;
        if ("user".equals(rol)) {
            t.setText(metin);
            Gorunum.kutu(t);
            t.setPadding(dp(Tema.L), dp(Tema.M), dp(Tema.L), dp(Tema.M));
            p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.gravity = Gravity.END;
            p.setMarginStart(dp(Tema.X5));
            p.topMargin = dp(Tema.L);
        } else {
            t.setText(Bicim.bicimle(this, metin));
            t.setPadding(0, dp(Tema.XS), 0, dp(Tema.XS));
            p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = dp(Tema.M);
        }
        liste.addView(t, p);
        asagi();
        return t;
    }

    /** Son cevabın altındaki simgeli eylemler: Kopyala, Sesli oku, PDF, Yeniden üret. */
    private void eylemleriGoster() {
        eylemleriKaldir();
        if (mesajlar.isEmpty()) return;
        final SohbetDeposu.Mesaj son = mesajlar.get(mesajlar.size() - 1);
        LinearLayout satir = new LinearLayout(this);
        if ("assistant".equals(son.rol)) {
            satir.addView(kucukDugme("kopyala", getString(R.string.kopyala), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    kopyala(son.icerik);
                    Gorunum.ipucu(v, getString(R.string.kopyalandi));
                }
            }));
            boolean okuyor = okuyucu != null && okuyucu.isSpeaking();
            okuDugme = kucukDugme(okuyor ? "durdur" : "sesli_oku", getString(okuyor ? R.string.okumayi_durdur : R.string.sesli_oku),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            sesliOku(son.icerik);
                        }
                    });
            satir.addView(okuDugme);
            satir.addView(kucukDugme("pdf", getString(R.string.pdf_kaydet), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Gorunum.ipucu(v, getString(R.string.kayit_yeri_secin));
                    pdfIste(son);
                }
            }));
        }
        // Cevapsız kalan soru (hata, durdurma) için de: yeniden dene.
        satir.addView(kucukDugme("yenile", getString("assistant".equals(son.rol) ? R.string.yeniden_uret : R.string.yeniden_dene),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Gorunum.ipucu(v, getString("assistant".equals(son.rol) ? R.string.yeniden_yaziliyor
                                : R.string.yeniden_deneniyor));
                        yenidenUret();
                    }
                }));
        eylemler = satir;
        liste.addView(satir);
    }

    private void eylemleriKaldir() {
        if (eylemler != null) liste.removeView(eylemler);
        eylemler = null;
    }

    private ImageButton kucukDugme(String simge, String ad, View.OnClickListener d) {
        ImageButton b = Gorunum.simgeDugme(this, simge, ad);
        Gorunum.simgeDugmeTuru(b, Gorunum.Tur.ETIKET);
        b.setOnClickListener(d);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
        p.setMarginEnd(dp(Tema.S));
        p.topMargin = dp(Tema.S);
        b.setLayoutParams(p);
        return b;
    }

    private void kopyala(String metin) {
        ClipboardManager pano = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        pano.setPrimaryClip(ClipData.newPlainText(getString(R.string.sor_adi), metin));
    }

    private boolean alttaMi() {
        return kaydirma.getScrollY() + kaydirma.getHeight() >= liste.getHeight() - dp(80);
    }

    private void asagi() {
        kaydirma.post(new Runnable() {
            @Override
            public void run() {
                kaydirma.scrollTo(0, liste.getHeight());
            }
        });
    }

    /** İlk sorudan başlık: en çok 40 karakter, sözcük ortasından kesmeden. */
    static String baslikYap(String metin) {
        String t = metin.replaceAll("\\s+", " ").trim();
        if (t.length() <= 40) return t;
        int kes = t.lastIndexOf(' ', 40);
        return t.substring(0, kes > 20 ? kes : 40) + "…";
    }

    private int dp(int x) {
        return Math.round(x * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------------ menü ve yaşam döngüsü

    /** setTitle üst çubuğa yansır (eylem çubuğu yok). */
    @Override
    protected void onTitleChanged(CharSequence baslik, int renk) {
        super.onTitleChanged(baslik, renk);
        if (ust != null) ust.altBaslik(getString(R.string.sor_adi).contentEquals(baslik) ? null : baslik);
    }

    @Override
    protected void onActivityResult(int istek, int sonucKodu, Intent veri) {
        if (istek == PDF_KAYDET) {
            if (sonucKodu == RESULT_OK && veri != null && veri.getData() != null) pdfYaz(veri.getData());
            return;
        }
        if (istek != GECMIS) return;
        if (aktifIstek != null && depo.baslik(aktifSohbet) == null) durdur(); // yazılan sohbet silinmiş
        long secilen = veri != null ? veri.getLongExtra("sohbet", -1) : -1;
        if (sonucKodu == RESULT_OK && secilen > 0) {
            yukle(secilen);
        } else if (sonucKodu == RESULT_OK && secilen == 0) {
            yeni();
        } else if (sohbetId != 0 && depo.baslik(sohbetId) == null) {
            yeni(); // açık sohbet geçmişten silinmiş
        } else if (sohbetId != 0 && aktifIstek == null) {
            setTitle(depo.baslik(sohbetId)); // yeniden adlandırılmış olabilir
        }
    }

    /** Cevabı (ve sorusunu) PDF olarak kaydetmek için yer sorar; dosya telefonda kalır, internet gerekmez. */
    private void pdfIste(SohbetDeposu.Mesaj cevap) {
        int i = mesajlar.indexOf(cevap);
        pdfSoru = i > 0 && "user".equals(mesajlar.get(i - 1).rol) ? mesajlar.get(i - 1).icerik : null;
        pdfCevap = cevap.icerik;
        String baslik = sohbetId != 0 ? depo.baslik(sohbetId) : null;
        String ad = (getString(R.string.sor_adi) + " - " + (baslik == null ? getString(R.string.cevap) : baslik)).replaceAll("[\\\\/:*?\"<>|\\n]+", " ").trim();
        Intent n = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE, ad + ".pdf");
        try {
            startActivityForResult(n, PDF_KAYDET);
        } catch (RuntimeException e) {
            Gorunum.ipucu(giris, getString(R.string.kayit_ekrani_yok));
        }
    }

    private void pdfYaz(final android.net.Uri yer) {
        final String soru = pdfSoru, cevap = pdfCevap;
        if (cevap == null) return;
        final String baslik = sohbetId != 0 && depo.baslik(sohbetId) != null ? depo.baslik(sohbetId) : getString(R.string.cevap_baslik);
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean tamam;
                try (java.io.OutputStream o = getContentResolver().openOutputStream(yer)) {
                    if (o == null) throw new java.io.IOException("no stream");
                    PdfYazici.yaz(SohbetActivity.this, baslik, soru, cevap, o);
                    tamam = true;
                } catch (java.io.IOException | RuntimeException e) {
                    tamam = false;
                }
                final boolean sonuc = tamam;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Gorunum.ipucu(giris, getString(sonuc ? R.string.pdf_kaydedildi : R.string.pdf_yazilamadi));
                    }
                });
            }
        }).start();
    }

    // ---------------------------------------------------------------- sesli okuma

    /**
     * Cevabı telefonun seslendirme motoruyla okur; yalnız internetsiz (telefonda yüklü) seslerle: internet
     * isteyen ses metni dışarı yollar. Motor ilk dokunuşta bağlanır.
     */
    private void sesliOku(String metin) {
        if (okuyucu != null && okuyucu.isSpeaking()) {
            okumayiDurdur();
            if (okuDugme != null) Gorunum.ipucu(okuDugme, getString(R.string.okuma_durduruldu));
            return;
        }
        if (okuDugme != null && okuyucu == null) Gorunum.ipucu(okuDugme, getString(R.string.ses_hazirlaniyor));
        bekleyenOkuma = metin;
        if (okuyucu == null) {
            okuyucu = new TextToSpeech(getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int sonuc) {
                    okuyucuHazir = sonuc == TextToSpeech.SUCCESS;
                    if (!okuyucuHazir) {
                        durum.setText(R.string.ses_hazir_degil);
                        return;
                    }
                    okuyucu.setOnUtteranceProgressListener(okumaDinleyici);
                    if (bekleyenOkuma != null) oku(bekleyenOkuma);
                }
            });
            return;
        }
        if (okuyucuHazir) oku(metin);
    }

    private void oku(String metin) {
        bekleyenOkuma = null;
        Voice secilen = cevrimdisiSes(Dil.kod(Locale.getDefault()));
        if (secilen == null) {
            durum.setText(getString(R.string.ses_yok, Locale.getDefault().getDisplayLanguage()));
            return;
        }
        okuyucu.setVoice(secilen);
        // Markdown işaretleri okunmasın: biçimlenmiş hâlin düz metni, madde imleri olmadan.
        String duz = Bicim.bicimle(this, metin).toString().replace("•", "");
        List<String> parcalar = parcala(duz, Math.min(3500, TextToSpeech.getMaxSpeechInputLength() - 100));
        for (int i = 0; i < parcalar.size(); i++) {
            okuyucu.speak(parcalar.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null,
                    i == parcalar.size() - 1 ? "son" : "parca" + i);
        }
        okuDugmeYazisi(true);
        Gorunum.ipucu(okuDugme != null && okuDugme.isAttachedToWindow() ? okuDugme : giris, getString(R.string.okunuyor_ipucu));
    }

    private Voice cevrimdisiSes(String dil) {
        Voice secilen = null;
        try {
            Set<Voice> sesler = okuyucu.getVoices();
            if (sesler == null) return null;
            for (Voice v : sesler) {
                if (v.isNetworkConnectionRequired()) continue;
                Set<String> ozellik = v.getFeatures();
                if (ozellik != null && ozellik.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (!dil.equals(Dil.kod(v.getLocale()))) continue;
                if (secilen == null || v.getQuality() > secilen.getQuality()) secilen = v;
            }
        } catch (RuntimeException e) {
            return null; // bazı motorlar ses listesinde hata veriyor
        }
        return secilen;
    }

    /** Motorun metin sınırı için: satır ve cümle sonlarından böler, olmazsa sınırdan keser. */
    private static List<String> parcala(String metin, int sinir) {
        List<String> parcalar = new ArrayList<>();
        StringBuilder p = new StringBuilder();
        for (String cumle : metin.split("(?<=[.!?\n])")) {
            if (p.length() + cumle.length() > sinir && p.length() > 0) {
                parcalar.add(p.toString());
                p.setLength(0);
            }
            while (cumle.length() > sinir) {
                parcalar.add(cumle.substring(0, sinir));
                cumle = cumle.substring(sinir);
            }
            p.append(cumle);
        }
        if (p.toString().trim().length() > 0) parcalar.add(p.toString());
        return parcalar;
    }

    private void okumayiDurdur() {
        bekleyenOkuma = null;
        if (okuyucu != null) okuyucu.stop();
        okuDugmeYazisi(false);
    }

    private void okuDugmeYazisi(boolean okuyor) {
        if (okuDugme != null) {
            Gorunum.simge(okuDugme, okuyor ? "durdur" : "sesli_oku",
                    getString(okuyor ? R.string.okumayi_durdur : R.string.sesli_oku));
        }
    }

    private final UtteranceProgressListener okumaDinleyici = new UtteranceProgressListener() {
        @Override
        public void onStart(String kimlik) {
        }

        @Override
        public void onDone(String kimlik) {
            if ("son".equals(kimlik)) bitti();
        }

        @Override
        public void onError(String kimlik) {
            bitti();
        }

        @Override
        public void onStop(String kimlik, boolean kesildi) {
            bitti();
        }

        private void bitti() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    okuDugmeYazisi(false);
                }
            });
        }
    };

    private final SesleYazma.Dinleyici sesDinleyici = new SesleYazma.Dinleyici() {
        @Override
        public void metin(String metin, boolean son) {
            String yeni = sesOncesi.isEmpty() ? metin : sesOncesi + " " + metin;
            giris.setText(yeni);
            giris.setSelection(yeni.length());
        }

        @Override
        public void not(String not) {
            durum.setText(not == null ? "" : not);
            if (not == null) durumNotu();
        }

        @Override
        public void dinliyor(boolean evet) {
            Gorunum.simgeDugmeTuru(mikrofon, evet ? Gorunum.Tur.BIRINCIL : Gorunum.Tur.CERCEVELI);
            mikrofon.setContentDescription(getString(evet ? R.string.dinlemeyi_bitir : R.string.sesle_yaz));
        }
    };

    @Override
    public void onRequestPermissionsResult(int istek, String[] izinler, int[] sonuclar) {
        if (istek != SesleYazma.IZIN_ISTEGI || ses == null) return;
        if (sonuclar.length > 0 && sonuclar[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) ses.baslat();
        else durum.setText(R.string.mikrofon_izni_yok);
    }

    /** Başka uygulamadan "Paylaş → Goze Sor": metin yeni sohbetin giriş kutusuna gelir, gönderilmez. */
    @Override
    protected void onNewIntent(Intent niyet) {
        super.onNewIntent(niyet);
        paylasilan(niyet);
    }

    private void paylasilan(Intent niyet) {
        if (niyet == null || !Intent.ACTION_SEND.equals(niyet.getAction())) return;
        CharSequence metin = niyet.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (metin == null || metin.toString().trim().isEmpty()) return;
        if (sohbetId != 0 || !mesajlar.isEmpty()) yeni();
        String m = metin.toString().trim();
        if (m.length() > 8000) m = m.substring(0, 8000);
        giris.setText(m);
        giris.setSelection(giris.getText().length());
        giris.requestFocus();
        durum.setText(R.string.paylasilan_eklendi);
    }

    /** Ayarlarda paket değiştiyse: boş sohbetin karşılaması yenilenir, yeni talimatla ısınılır. */
    @Override
    protected void onResume() {
        super.onResume();
        // Düşük RAM'de Çevir açılınca sohbet modeli bırakılmış olabilir: dönünce hemen yeniden yüklensin.
        if (core.goze.BellekPlani.tekModel(this)) isit();
        Paket p = PaketDeposu.secili(this);
        if (p.imza().equals(paketImza)) return;
        paket = p;
        paketImza = p.imza();
        if (sohbetId == 0 && mesajlar.isEmpty()) yeni();
        isit();
    }

    @Override
    protected void onStop() {
        if (ses != null) ses.kapat(); // ekrandan çıkınca mikrofon açık kalmasın
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle kayit) {
        super.onSaveInstanceState(kayit);
        kayit.putLong("sohbet", sohbetId);
    }

    @Override
    protected void onDestroy() {
        kapaniyor = true;
        durdur();
        if (okuyucu != null) okuyucu.shutdown();
        if (bagli) unbindService(baglanti);
        super.onDestroy();
    }

    /**
     * Core'dan iş sürerken ön planda kalmasını ister: yoksa pil modunda MIUI Core'u ~5 sn sonra donduruyor ve
     * yazı yarıda kalıyor. Yalnız ekrandayken izin var; değilse sessizce geçilir.
     */
    private void onPlanIste() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            startForegroundService(new Intent("core.goze.CHAT").setPackage(getPackageName()));
        } catch (RuntimeException ignored) {
            // arka plandayız ya da Core yok
        }
    }
}
