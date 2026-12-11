package core.goze.tema;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Küçük QR kodlayıcı (ISO/IEC 18004): bayt kipi, M düzeltme düzeyi, sürüm 1–10 (en çok 213 bayt).
 * Harici kütüphane yok; Android'e bağlı değil. Çizim: {@link Gorunum#qr}.
 */
public final class QrKod {
    /** Kenar başına modül sayısı (sessiz bölge hariç). */
    public final int boyut;
    public final int surum;
    private final boolean[][] modul; // [y][x], true = koyu
    private final boolean[][] islev; // sabit desen (bulucu, hizalama, biçim) mi

    private static final int[] DUZELTME = {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[] BLOK = {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5};
    private static final int M_BICIM = 0; // biçim bitlerinde M düzeyi

    public boolean koyu(int x, int y) {
        return modul[y][x];
    }

    /** En küçük uygun sürümle kodlar; sığmazsa IllegalArgumentException. */
    public static QrKod kodla(String metin) {
        return kodla(metin, -1);
    }

    /** maske −1: en düşük cezalı maske seçilir; 0–7: o maske (sınama için). */
    public static QrKod kodla(String metin, int maske) {
        byte[] veri = metin.getBytes(StandardCharsets.UTF_8);
        for (int s = 1; s <= 10; s++) {
            int bit = 4 + (s < 10 ? 8 : 16) + veri.length * 8;
            if (bit <= veriSozcugu(s) * 8) return new QrKod(s, veri, maske);
        }
        throw new IllegalArgumentException("text too long for QR: " + veri.length + " bytes");
    }

    private QrKod(int s, byte[] veri, int maske) {
        surum = s;
        boyut = s * 4 + 17;
        modul = new boolean[boyut][boyut];
        islev = new boolean[boyut][boyut];
        sabitDesenler();
        sozcukleriYerlestir(duzeltmeEkle(veriSozcukleri(veri)));
        if (maske < 0) {
            int enAz = Integer.MAX_VALUE;
            for (int m = 0; m < 8; m++) {
                maskele(m);
                bicimBitleri(m);
                int c = ceza();
                if (c < enAz) {
                    enAz = c;
                    maske = m;
                }
                maskele(m); // XOR: geri alır
            }
        }
        maskele(maske);
        bicimBitleri(maske);
    }

    // ---------------------------------------------------------------- veri

    private static int hamModul(int s) {
        int n = (16 * s + 128) * s + 64;
        if (s >= 2) {
            int h = s / 7 + 2;
            n -= (25 * h - 10) * h - 55;
            if (s >= 7) n -= 36;
        }
        return n;
    }

    private static int veriSozcugu(int s) {
        return hamModul(s) / 8 - DUZELTME[s] * BLOK[s];
    }

    private byte[] veriSozcukleri(byte[] veri) {
        int kapasite = veriSozcugu(surum);
        byte[] b = new byte[kapasite];
        int[] konum = {0};
        bitEkle(b, konum, 0x4, 4); // bayt kipi
        bitEkle(b, konum, veri.length, surum < 10 ? 8 : 16);
        for (byte x : veri) bitEkle(b, konum, x & 0xFF, 8);
        bitEkle(b, konum, 0, Math.min(4, kapasite * 8 - konum[0])); // sonlandırıcı
        konum[0] = (konum[0] + 7) / 8 * 8;
        for (int i = konum[0] / 8, d = 0; i < kapasite; i++, d ^= 1) b[i] = (byte) (d == 0 ? 0xEC : 0x11);
        return b;
    }

    private static void bitEkle(byte[] b, int[] konum, int deger, int uzunluk) {
        for (int i = uzunluk - 1; i >= 0; i--, konum[0]++) {
            if (((deger >>> i) & 1) != 0) b[konum[0] >>> 3] |= (byte) (0x80 >>> (konum[0] & 7));
        }
    }

    /** Bloklara böler, her bloğa Reed–Solomon ekler, sütun sütun harmanlar. */
    private byte[] duzeltmeEkle(byte[] veri) {
        int bloklar = BLOK[surum];
        int ekUzunluk = DUZELTME[surum];
        int ham = hamModul(surum) / 8;
        int kisaBlok = bloklar - ham % bloklar;
        int kisaUzunluk = ham / bloklar;
        byte[] bolen = rsBolen(ekUzunluk);
        byte[][] b = new byte[bloklar][];
        for (int i = 0, k = 0; i < bloklar; i++) {
            int n = kisaUzunluk - ekUzunluk + (i < kisaBlok ? 0 : 1);
            byte[] parca = Arrays.copyOfRange(veri, k, k + n);
            k += n;
            byte[] blok = Arrays.copyOf(parca, kisaUzunluk + 1);
            byte[] ek = rsKalan(parca, bolen);
            System.arraycopy(ek, 0, blok, blok.length - ekUzunluk, ek.length);
            b[i] = blok;
        }
        byte[] sonuc = new byte[ham];
        for (int i = 0, k = 0; i < b[0].length; i++) {
            for (int j = 0; j < bloklar; j++) {
                // kısa bloklarda boş bırakılan yer atlanır
                if (i != kisaUzunluk - ekUzunluk || j >= kisaBlok) sonuc[k++] = b[j][i];
            }
        }
        return sonuc;
    }

    private static byte[] rsBolen(int derece) {
        byte[] r = new byte[derece];
        r[derece - 1] = 1;
        int kok = 1;
        for (int i = 0; i < derece; i++) {
            for (int j = 0; j < derece; j++) {
                r[j] = (byte) carp(r[j] & 0xFF, kok);
                if (j + 1 < derece) r[j] ^= r[j + 1];
            }
            kok = carp(kok, 0x02);
        }
        return r;
    }

    private static byte[] rsKalan(byte[] veri, byte[] bolen) {
        byte[] r = new byte[bolen.length];
        for (byte x : veri) {
            int carpan = (x ^ r[0]) & 0xFF;
            System.arraycopy(r, 1, r, 0, r.length - 1);
            r[r.length - 1] = 0;
            for (int i = 0; i < r.length; i++) r[i] ^= (byte) carp(bolen[i] & 0xFF, carpan);
        }
        return r;
    }

    /** GF(2^8) çarpımı, indirgeme çokterimlisi 0x11D. */
    private static int carp(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    // ---------------------------------------------------------------- yerleşim

    private void koy(int x, int y, boolean koyu) {
        modul[y][x] = koyu;
        islev[y][x] = true;
    }

    private void sabitDesenler() {
        for (int i = 0; i < boyut; i++) {
            koy(6, i, i % 2 == 0);
            koy(i, 6, i % 2 == 0);
        }
        bulucu(3, 3);
        bulucu(boyut - 4, 3);
        bulucu(3, boyut - 4);
        int[] h = hizalamaKonumlari();
        for (int i = 0; i < h.length; i++) {
            for (int j = 0; j < h.length; j++) {
                boolean koseler = (i == 0 && j == 0) || (i == 0 && j == h.length - 1)
                        || (i == h.length - 1 && j == 0);
                if (!koseler) hizalama(h[i], h[j]);
            }
        }
        bicimBitleri(0); // yer ayırır; maskeden sonra doğrusu yazılır
        surumBitleri();
    }

    private void bulucu(int x, int y) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int u = Math.max(Math.abs(dx), Math.abs(dy));
                int xx = x + dx, yy = y + dy;
                if (xx >= 0 && xx < boyut && yy >= 0 && yy < boyut) koy(xx, yy, u != 2 && u != 4);
            }
        }
    }

    private void hizalama(int x, int y) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) koy(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
    }

    private int[] hizalamaKonumlari() {
        if (surum == 1) return new int[0];
        int n = surum / 7 + 2;
        int adim = (surum * 4 + n * 2 + 1) / (n * 2 - 2) * 2;
        int[] r = new int[n];
        r[0] = 6;
        for (int i = n - 1, k = boyut - 7; i >= 1; i--, k -= adim) r[i] = k;
        return r;
    }

    private void bicimBitleri(int maske) {
        int veri = M_BICIM << 3 | maske;
        int kalan = veri;
        for (int i = 0; i < 10; i++) kalan = (kalan << 1) ^ ((kalan >>> 9) * 0x537);
        int b = (veri << 10 | kalan) ^ 0x5412;
        for (int i = 0; i <= 5; i++) koy(8, i, bit(b, i));
        koy(8, 7, bit(b, 6));
        koy(8, 8, bit(b, 7));
        koy(7, 8, bit(b, 8));
        for (int i = 9; i < 15; i++) koy(14 - i, 8, bit(b, i));
        for (int i = 0; i < 8; i++) koy(boyut - 1 - i, 8, bit(b, i));
        for (int i = 8; i < 15; i++) koy(8, boyut - 15 + i, bit(b, i));
        koy(8, boyut - 8, true); // hep koyu modül
    }

    private void surumBitleri() {
        if (surum < 7) return;
        int kalan = surum;
        for (int i = 0; i < 12; i++) kalan = (kalan << 1) ^ ((kalan >>> 11) * 0x1F25);
        int b = surum << 12 | kalan;
        for (int i = 0; i < 18; i++) {
            boolean k = bit(b, i);
            int a = boyut - 11 + i % 3, c = i / 3;
            koy(a, c, k);
            koy(c, a, k);
        }
    }

    private static boolean bit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }

    /** Sağdan sola ikişer sütun, yukarı-aşağı zikzak; 6. sütun (zamanlama) atlanır. */
    private void sozcukleriYerlestir(byte[] v) {
        int i = 0;
        for (int sag = boyut - 1; sag >= 1; sag -= 2) {
            if (sag == 6) sag = 5;
            boolean yukari = ((sag + 1) & 2) == 0;
            for (int d = 0; d < boyut; d++) {
                int y = yukari ? boyut - 1 - d : d;
                for (int j = 0; j < 2; j++) {
                    int x = sag - j;
                    if (!islev[y][x] && i < v.length * 8) {
                        modul[y][x] = bit(v[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void maskele(int m) {
        for (int y = 0; y < boyut; y++) {
            for (int x = 0; x < boyut; x++) {
                if (islev[y][x]) continue;
                boolean t;
                switch (m) {
                    case 0: t = (x + y) % 2 == 0; break;
                    case 1: t = y % 2 == 0; break;
                    case 2: t = x % 3 == 0; break;
                    case 3: t = (x + y) % 3 == 0; break;
                    case 4: t = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: t = x * y % 2 + x * y % 3 == 0; break;
                    case 6: t = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    default: t = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                }
                if (t) modul[y][x] = !modul[y][x];
            }
        }
    }

    /** Standart dört ceza kuralı: uzun diziler, 2×2 bloklar, bulucuya benzeyen desen, koyu oranı. */
    private int ceza() {
        int c = 0;
        for (int yon = 0; yon < 2; yon++) {
            for (int a = 0; a < boyut; a++) {
                int dizi = 1;
                for (int b = 1; b < boyut; b++) {
                    if (m(yon, a, b) == m(yon, a, b - 1)) {
                        dizi++;
                        if (dizi == 5) c += 3;
                        else if (dizi > 5) c++;
                    } else {
                        dizi = 1;
                    }
                }
                for (int b = -4; b < boyut; b++) {
                    if (desen(yon, a, b, true)) c += 40;
                    if (desen(yon, a, b, false)) c += 40;
                }
            }
        }
        int koyu = 0;
        for (int y = 0; y < boyut; y++) {
            for (int x = 0; x < boyut; x++) {
                if (modul[y][x]) koyu++;
                if (x > 0 && y > 0) {
                    boolean k = modul[y][x];
                    if (k == modul[y - 1][x] && k == modul[y][x - 1] && k == modul[y - 1][x - 1]) c += 3;
                }
            }
        }
        int toplam = boyut * boyut;
        int k = (Math.abs(koyu * 20 - toplam * 10) + toplam - 1) / toplam - 1;
        return c + Math.max(0, k) * 10;
    }

    private static final boolean[] BULUCU = {true, false, true, true, true, false, true};

    /** b'den başlayan 11 modül "0000 1011101" (onde) ya da "1011101 0000" mı; sınır dışı açık sayılır. */
    private boolean desen(int yon, int a, int b, boolean onde) {
        for (int i = 0; i < 11; i++) {
            boolean beklenen = onde ? (i >= 4 && BULUCU[i - 4]) : (i < 7 && BULUCU[i]);
            int k = b + i;
            boolean gercek = k >= 0 && k < boyut && m(yon, a, k);
            if (gercek != beklenen) return false;
        }
        return true;
    }

    private boolean m(int yon, int a, int b) {
        return yon == 0 ? modul[a][b] : modul[b][a];
    }
}
