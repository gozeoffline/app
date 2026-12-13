package core.goze;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** llama.cpp ile gerçek çeviri. */
public class LlamaMotor implements CeviriMotoru {
    private static final boolean KUTUPHANE = kutuphaneYukle();

    static final int VARSAYILAN_BAGLAM = 4096;

    private final File model;
    private final int baglam;
    private final int isParcacigi;
    private final int isToplu;
    private long tutamac;
    /** Model bellekte mi (kilitsiz okunur: servis, yüklemeden önce bellek kuralına bakar). */
    private volatile boolean yuklu;
    private long surum;

    public LlamaMotor(File model) {
        this(model, VARSAYILAN_BAGLAM);
    }

    LlamaMotor(File model, int baglam) {
        this(model, baglam, 0);
    }

    /** isParcacigi 0 ise çekirdek sayısına göre seçilir. */
    LlamaMotor(File model, int baglam, int isParcacigi) {
        this(model, baglam, isParcacigi, 0);
    }

    /** isToplu: istem işleme (prefill) iş parçacığı; 0 ise üretimle aynı. */
    LlamaMotor(File model, int baglam, int isParcacigi, int isToplu) {
        this.model = model;
        this.baglam = baglam;
        this.isParcacigi = isParcacigi;
        this.isToplu = isToplu;
    }

    /** Yüklenen ggml arka uçları ve seçilen CPU sürümü (ölçüm ve hata ayıklama için). */
    static String cpuBilgisi() {
        return KUTUPHANE ? cpuSurumu() : "no library";
    }


    private static boolean kutuphaneYukle() {
        try {
            System.loadLibrary("goze");
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false; // ör. arm64 olmayan cihaz
        }
    }

    @Override
    public boolean hazir() {
        return KUTUPHANE && model.exists();
    }

    @Override
    public synchronized void cevir(String metin, String hedefDil, boolean alternatif, Akis akis) {
        yukleGerekirse();
        String istem = "Translate the following text into " + hedefDil
                + ". Note that you should only output the translated result without any additional"
                + " explanation:\n\n" + metin;
        int kod = uret(tutamac, utf8(istem), new Utf8Akis(akis), alternatif);
        if (kod == 1) throw new IllegalArgumentException("text too long");
        if (kod != 0) throw new IllegalStateException("engine error " + kod);
    }

    /**
     * Sohbet cevabı üretir. roller: "system", "user", "assistant"; son mesaj kullanıcının.
     * Bağlama sığmayan en eski mesajlar atlanır. true: cevap üst sınırda kesildi.
     */
    public synchronized boolean sohbet(String[] roller, String[] icerikler, int azamiCevap, Akis akis) {
        yukleGerekirse();
        byte[][] r = new byte[roller.length][];
        byte[][] c = new byte[icerikler.length][];
        for (int i = 0; i < roller.length; i++) {
            r[i] = utf8(roller[i]);
            c[i] = utf8(icerikler[i]);
        }
        int kod = sohbetUret(tutamac, r, c, azamiCevap, new Utf8Akis(akis));
        if (kod == 1) throw new IllegalArgumentException("message too long");
        if (kod == 4) return true;
        if (kod != 0) throw new IllegalStateException("engine error " + kod);
        return false;
    }

    /** Model bellekte değilse (ya da dosya değiştiyse) yükler. */
    synchronized void yukleGerekirse() {
        if (tutamac == 0 || surum != model.lastModified()) {
            kapat();
            int is = isParcacigi > 0 ? isParcacigi : hizliCekirdekSayisi();
            // Üretim bellek hızına bağlı: hızlı çekirdekler yeter, yavaşlar ekleyince yavaşlıyor (6,5 → 5,3).
            // İstem işleme hesap ağırlıklı: tüm çekirdekler (Helio G99, Ask talimatı: 7,0 → 4,3 sn).
            int toplu = isToplu > 0 ? isToplu : (isParcacigi > 0 ? is : tumCekirdekler());
            tutamac = yukle(utf8(model.getPath()), is, toplu, baglam);
            if (tutamac == 0) throw new IllegalStateException("model could not be loaded");
            surum = model.lastModified();
            yuklu = true;
        }
    }

    boolean yuklu() {
        return yuklu;
    }

    /**
     * Yavaş (en düşük azami frekanslı) küme dışındaki çekirdekler, en fazla 4.
     * Helio G99'da 2 iş parçacığı 4'ten hızlı ölçüldü: yavaş çekirdekler hızlıları bekletiyor.
     */
    static int tumCekirdekler() {
        return Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));
    }

    static int hizliCekirdekSayisi() {
        int toplam = Runtime.getRuntime().availableProcessors();
        long[] frekans = new long[toplam];
        long enDusuk = Long.MAX_VALUE;
        for (int i = 0; i < toplam; i++) {
            frekans[i] = azamiFrekans(i);
            if (frekans[i] <= 0) return Math.max(1, Math.min(4, toplam)); // okunamadı
            enDusuk = Math.min(enDusuk, frekans[i]);
        }
        int hizli = 0;
        for (long f : frekans) if (f > enDusuk) hizli++;
        if (hizli == 0) hizli = toplam; // tek küme
        return Math.max(1, Math.min(4, hizli));
    }

    private static long azamiFrekans(int cekirdek) {
        File f = new File("/sys/devices/system/cpu/cpu" + cekirdek + "/cpufreq/cpuinfo_max_freq");
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
            return Long.parseLong(r.readLine().trim());
        } catch (Exception e) {
            return -1;
        }
    }

    public synchronized void kapat() {
        if (tutamac != 0) birak(tutamac);
        tutamac = 0;
        yuklu = false;
    }

    private static byte[] utf8(String s) {
        try {
            return s.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    /** Parçalara bölünmüş UTF-8 baytlarını tam karakterlere çevirir. */
    static final class Utf8Akis {
        private final Akis hedef;
        private final CharsetDecoder cozucu = Charset.forName("UTF-8").newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        private final ByteBuffer birikim = ByteBuffer.allocate(1024);

        Utf8Akis(Akis hedef) {
            this.hedef = hedef;
        }

        /** Yerel koddan çağrılır. */
        boolean bayt(byte[] b) {
            birikim.put(b);
            birikim.flip();
            CharBuffer c = CharBuffer.allocate(birikim.remaining());
            cozucu.decode(birikim, c, false);
            birikim.compact();
            c.flip();
            return hedef.parca(c.toString());
        }
    }

    private static native long yukle(byte[] yol, int isParcacigi, int isToplu, int baglam);

    private static native String cpuSurumu();

    private static native byte[] modelBilgisi(byte[] yol);

    /** GGUF başlığındaki bilgiler ("anahtar=değer" satırları); okunamazsa boş metin. */
    static String baslikOku(File dosya) {
        if (!KUTUPHANE || !dosya.exists()) return "";
        byte[] b = modelBilgisi(utf8(dosya.getPath()));
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }

    private static native int uret(long tutamac, byte[] istem, Utf8Akis akis, boolean alternatif);

    private static native int sohbetUret(long tutamac, byte[][] roller, byte[][] icerikler, int azamiCevap,
                                         Utf8Akis akis);

    private static native void birak(long tutamac);
}
