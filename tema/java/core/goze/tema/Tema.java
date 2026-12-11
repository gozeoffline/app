package core.goze.tema;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/**
 * Goze'nin görsel jetonları (renk, yazı, aralık, köşe). Ekran kodu renk ya da boyut yazmaz: buradan alır,
 * {@link Gorunum} ile uygular.
 *
 * Etkin tema {@link #sec(Context)} içinde seçilir: Goze logosu (11 Aralık 2026: siyah, beyaz, turkuaz nokta),
 * açık/koyu telefonun gece moduna göre. Ürünlerin ayrı rengi yok; ürün amblemle ayrılır. Turkuaz yalnız vurgu:
 * koyu zeminde düğme ve bağlantı; açık zeminde (beyazda okunmadığı için) düğme siyah, bağlantı derin turkuaz.
 * Yapı (çerçeveli gölgesiz kart, Inter, aralık ölçeği) VoltAgent DESIGN.md'den gelir. Başka temaya geçiş: yeni bir
 * tanım (Kurucu) ve sec() içinde onu döndürmek.
 */
public final class Tema {
    /** Ürün: amblem ve marka yazısı. Ekranın paketinden bulunur. */
    public enum Urun {
        CORE("core"),
        ASK("ask"),
        TRANSLATE("translate");

        /** amblem_{anahtar} çizimi, urun_{anahtar} adı. */
        public final String anahtar;

        Urun(String anahtar) {
            this.anahtar = anahtar;
        }

        /** Marka yazısında "Goze"den sonraki sözcük, uygulama dilinde (urun_ask: Ask / Sor). Core için boş. */
        public String ad(Context c) {
            int k = c.getResources().getIdentifier("urun_" + anahtar, "string", c.getPackageName());
            return k == 0 ? "" : c.getString(k);
        }

        /** Paket ya da sınıf adından: tek APK'da ekranın paketi (core.goze.ask.*, core.goze.translate.*) belirler. */
        public static Urun paketten(String ad) {
            if (ad.endsWith(".ask") || ad.startsWith("core.goze.ask.")) return ASK;
            if (ad.endsWith(".translate") || ad.startsWith("core.goze.translate.")) return TRANSLATE;
            return CORE;
        }
    }

    // ---------------------------------------------------------------- marka renkleri (logo)
    /** Logodaki nokta (görselden ölçüldü, #00BCC4–#00C8CC arası). Siyahla 9,5:1, beyazla 2,2:1. */
    public static final int TURKUAZ = 0xFF00C1C8;
    /** Açık zeminde okunur turkuaz (beyazla 5,4:1): bağlantı ve ikincil vurgu. */
    public static final int TURKUAZ_DERIN = 0xFF00767C;
    public static final int KOYU_ZEMIN = 0xFF000000;
    public static final int ACIK_ZEMIN = 0xFFFFFFFF;

    // ---------------------------------------------------------------- renkler
    /** Koyu temada Android'in koyu tabanı (iletişim kutuları, sistem çubukları) kullanılır. */
    public final boolean karanlik;
    public final Urun urun;
    public final int zemin;          // sayfa zemini
    public final int zeminYumusak;   // giriş kutusu, kod, kullanıcı balonu
    public final int yazi;           // varsayılan metin
    public final int yaziGuclu;      // başlıklar
    public final int yaziIkincil;    // ikincil metin
    public final int yaziSoluk;      // açıklama, en düşük öncelik
    public final int cizgi;          // 1 px çerçeve ve ayırıcılar
    public final int vurgu;          // birincil düğme, canlı durum göstergesi
    public final int vurguYumusak;   // hayalet düğme, odak çerçevesi
    public final int vurguDerin;     // metin içi bağlantı
    public final int vurguUstu;      // vurgu zemini üstündeki metin
    public final int amblem;         // amblem halkaları ve marka yazısının "Goze" kısmı
    public final int amblemNokta;    // amblemin ortasındaki nokta
    public final int markaAdi;       // marka yazısındaki ürün adı ("Sor")
    public final int kodYazi;        // kod metni
    public final int hata;           // hata metni

    // ---------------------------------------------------------------- biçim (dp)
    public final int koseDugme;      // düğme, giriş kutusu
    public final int koseKart;       // kart, kod bloğu
    public final int cizgiKalinlik;  // dp
    public final int dugmeYukseklik; // en az dokunma yüksekliği

    // ---------------------------------------------------------------- yazı aileleri (assets/yazi altında)
    public final String yaziAilesi;  // "inter" → inter_400.ttf, inter_600.ttf, inter_700.ttf
    public final String kodAilesi;   // sistem ailesi
    public final boolean ustEtiketKod; // büyük harfli üst etiket kod yazısıyla mı

    /** 4 px tabanlı aralık ölçeği (dp). */
    public static final int XXS = 2, XS = 4, S = 8, M = 12, L = 16, XL = 20, XXL = 24, X3 = 32, X4 = 40, X5 = 48;

    /** Yazı stilleri: boyut (sp), ağırlık, satır yüksekliği (sp), harf aralığı (px). */
    public enum Stil {
        GOSTERIM_B(36, 400, 40, -0.9f),
        GOSTERIM_O(24, 700, 32, -0.6f),
        GOSTERIM_K(20, 600, 28, 0),
        MARKA(22, 700, 28, -0.6f),
        UST_ETIKET(13, 600, 20, 2.52f, true, false),
        GOVDE_B(18, 400, 28, 0),
        GOVDE(16, 400, 26, 0),
        GOVDE_GUCLU(16, 600, 24, 0),
        GOVDE_K(14, 400, 20, 0),
        GOVDE_K_GUCLU(14, 600, 23, 0),
        ACIKLAMA(12, 400, 16, 0),
        ACIKLAMA_GUCLU(12, 600, 16, 0),
        KOD(13, 400, 18, 0, false, true),
        DUGME(16, 600, 24, 0);

        public final int boyut;
        public final int agirlik;
        public final int satir;
        public final float harfAraligi;
        public final boolean buyukHarf;
        public final boolean kod;

        Stil(int boyut, int agirlik, int satir, float harfAraligi) {
            this(boyut, agirlik, satir, harfAraligi, false, false);
        }

        Stil(int boyut, int agirlik, int satir, float harfAraligi, boolean buyukHarf, boolean kod) {
            this.boyut = boyut;
            this.agirlik = agirlik;
            this.satir = satir;
            this.harfAraligi = harfAraligi;
            this.buyukHarf = buyukHarf;
            this.kod = kod;
        }
    }

    private Tema(Kurucu k) {
        karanlik = k.karanlik;
        urun = k.urun;
        zemin = k.zemin;
        zeminYumusak = k.zeminYumusak;
        yazi = k.yazi;
        yaziGuclu = k.yaziGuclu;
        yaziIkincil = k.yaziIkincil;
        yaziSoluk = k.yaziSoluk;
        cizgi = k.cizgi;
        vurgu = k.vurgu;
        vurguYumusak = k.vurguYumusak;
        vurguDerin = k.vurguDerin;
        vurguUstu = k.vurguUstu;
        amblem = k.amblem;
        amblemNokta = k.amblemNokta;
        markaAdi = k.markaAdi;
        kodYazi = k.kodYazi;
        hata = k.hata;
        koseDugme = k.koseDugme;
        koseKart = k.koseKart;
        cizgiKalinlik = k.cizgiKalinlik;
        dugmeYukseklik = k.dugmeYukseklik;
        yaziAilesi = k.yaziAilesi;
        kodAilesi = k.kodAilesi;
        ustEtiketKod = k.ustEtiketKod;
    }

    /** Yeni tema tanımlamak için: alanları doldurup kur(). Varsayılanlar VoltAgent DESIGN.md'dir. */
    public static final class Kurucu {
        public boolean karanlik = true;
        public Urun urun = Urun.CORE;
        public int zemin = 0xFF101010;
        public int zeminYumusak = 0xFF1A1A1A;
        public int yazi = 0xFFF2F2F2;
        public int yaziGuclu = 0xFFFFFFFF;
        public int yaziIkincil = 0xFFBDBDBD;
        public int yaziSoluk = 0xFF8B949E;
        public int cizgi = 0xFF3D3A39;
        public int vurgu = 0xFF00D992;
        public int vurguYumusak = 0xFF2FD6A1;
        public int vurguDerin = 0xFF10B981;
        public int vurguUstu = 0xFF101010;
        public int amblem = 0xFFFFFFFF;
        public int amblemNokta = 0xFF00D992;
        public int markaAdi = 0xFF00D992;
        public int kodYazi = 0xFFF5F6F7;
        public int hata = 0xFFF87171;
        public int koseDugme = 6;
        public int koseKart = 8;
        public int cizgiKalinlik = 1;
        public int dugmeYukseklik = 44;
        public String yaziAilesi = "inter";
        public String kodAilesi = "monospace";
        public boolean ustEtiketKod = true;

        public Tema kur() {
            return new Tema(this);
        }
    }

    /** VoltAgent DESIGN.md (önceki tema; örnek olarak duruyor). */
    public static final Tema VOLT = new Kurucu().kur();

    /** Goze: koyu zemin saf siyah (logo; OLED'de pil kazandırır), açık zemin beyaz; nokta ikisinde de turkuaz. */
    public static Tema goze(boolean karanlik, Urun u) {
        Kurucu k = new Kurucu();
        k.karanlik = karanlik;
        k.urun = u;
        k.ustEtiketKod = false;
        k.amblemNokta = TURKUAZ;
        if (karanlik) {
            k.zemin = KOYU_ZEMIN;
            k.zeminYumusak = 0xFF141616;
            k.cizgi = 0xFF2A2E2F;
            k.yazi = 0xFFE8EAEA;
            k.yaziGuclu = 0xFFFFFFFF;
            k.yaziIkincil = 0xFFB3B8B9;
            k.yaziSoluk = 0xFF858B8C;
            k.kodYazi = 0xFFE8EAEA;
            k.hata = 0xFFF87171;
            k.amblem = 0xFFFFFFFF;
            k.vurgu = TURKUAZ;          // turkuazda beyaz yazı okunmaz (2,2:1): siyah yazı
            k.vurguUstu = KOYU_ZEMIN;
            k.vurguYumusak = TURKUAZ;
            k.vurguDerin = TURKUAZ;
            k.markaAdi = TURKUAZ;
        } else {
            k.zemin = ACIK_ZEMIN;
            k.zeminYumusak = 0xFFF3F5F5;
            k.cizgi = 0xFFE2E6E6;
            k.yazi = 0xFF0A0A0A;
            k.yaziGuclu = KOYU_ZEMIN;
            k.yaziIkincil = 0xFF454B4C;
            k.yaziSoluk = 0xFF686F70;
            k.kodYazi = 0xFF0A0A0A;
            k.hata = 0xFFDC2626;
            k.amblem = KOYU_ZEMIN;
            k.vurgu = KOYU_ZEMIN;       // beyazda turkuaz düğme seçilmez: siyah düğme, beyaz yazı
            k.vurguUstu = ACIK_ZEMIN;
            k.vurguYumusak = TURKUAZ_DERIN;
            k.vurguDerin = TURKUAZ_DERIN;
            k.markaAdi = TURKUAZ_DERIN;
        }
        return k.kur();
    }

    private static Tema secili;

    /** Etkinliğin başında çağrılır (Gorunum.etkinlik). Başka temaya geçiş yalnız burada yapılır. */
    public static Tema sec(Context c) {
        int gece = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        String ad = c instanceof Activity ? c.getClass().getName() : c.getPackageName();
        secili = goze(gece == Configuration.UI_MODE_NIGHT_YES, Urun.paketten(ad));
        return secili;
    }

    /** Uygulamaların kullandığı tema (sec() çağrılmadıysa koyu Goze). */
    public static Tema etkin() {
        return secili != null ? secili : goze(true, Urun.CORE);
    }
}
