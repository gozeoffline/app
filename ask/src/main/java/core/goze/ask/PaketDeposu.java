package core.goze.ask;

import android.content.Context;
import android.content.SharedPreferences;

import core.goze.R;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Sor paketlerinin yeri ve seçimi. Gömülü paket assets/packages/emergency; dışarıdan eklenenler files/paketler/{kimlik}.
 * Ağ yok: paket dosyası kullanıcının seçtiği dosyadan (indirilmiş, Quick Share ile gelmiş…) okunur.
 */
final class PaketDeposu {
    static final String GOMULU = "core.goze.emergency";
    private static final String GOMULU_YOL = "packages/emergency";
    /** "core.goze." Goze'nin resmî paketlerine ayrılmış; imza doğrulaması gelene dek dışarıdan kabul edilmez. */
    private static final String RESMI_ON_EK = "core.goze.";
    private static final long AZAMI_BOYUT = 2L * 1024 * 1024;
    private static final int AZAMI_DOSYA = 64;

    private PaketDeposu() {
    }

    private static SharedPreferences tercih(Context c) {
        return c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE);
    }

    private static File kok(Context c) {
        return new File(c.getFilesDir(), "paketler");
    }

    /** Gömülü paket her zaman vardır; okunamazsa uygulama hatalı derlenmiştir. */
    static Paket gomulu(Context c) {
        try {
            return Paket.gomulu(c, GOMULU_YOL);
        } catch (Paket.Hata | IOException e) {
            throw new IllegalStateException("built-in package unreadable", e);
        }
    }

    /** Önce gömülü, sonra dışarıdan eklenenler (ada göre). Bozuk klasörler atlanır. */
    static List<Paket> hepsi(Context c) {
        List<Paket> l = new ArrayList<>();
        l.add(gomulu(c));
        File[] dizinler = kok(c).listFiles();
        List<Paket> disari = new ArrayList<>();
        if (dizinler != null) {
            for (File d : dizinler) {
                try {
                    disari.add(Paket.dizinden(c, d));
                } catch (Paket.Hata | IOException ignored) {
                    // yarım kalmış ya da elle bozulmuş klasör
                }
            }
        }
        java.util.Collections.sort(disari, new java.util.Comparator<Paket>() {
            @Override
            public int compare(Paket a, Paket b) {
                return a.ad.compareToIgnoreCase(b.ad);
            }
        });
        l.addAll(disari);
        return l;
    }

    static Paket bul(Context c, String kimlik) {
        if (kimlik == null) return null;
        if (GOMULU.equals(kimlik)) return gomulu(c);
        File d = new File(kok(c), kimlik);
        if (!Paket.KIMLIK.matcher(kimlik).matches() || !d.isDirectory()) return null;
        try {
            return Paket.dizinden(c, d);
        } catch (Paket.Hata | IOException e) {
            return null;
        }
    }

    /** Seçili paket; yoksa ya da bozulduysa gömülü. */
    static Paket secili(Context c) {
        Paket p = bul(c, tercih(c).getString("paket", GOMULU));
        return p != null ? p : gomulu(c);
    }

    static void sec(Context c, String kimlik) {
        tercih(c).edit().putString("paket", kimlik).apply();
    }

    static void kaldir(Context c, String kimlik) {
        if (GOMULU.equals(kimlik) || !Paket.KIMLIK.matcher(kimlik).matches()) return;
        sil(new File(kok(c), kimlik));
        if (kimlik.equals(tercih(c).getString("paket", GOMULU))) sec(c, GOMULU);
    }

    /**
     * Zip'ten paket ekler (ya da aynı yayıncının paketini günceller). Zip'te manifest.json ve "cards/" altında .md
     * dosyaları olur (hepsi tek üst klasörün içinde de olabilir); başka dosya, klasör dışına çıkan yol ve 2 MB'tan
     * büyüğü reddedilir.
     */
    static Paket iceAktar(Context c, InputStream giris) throws Paket.Hata {
        File gecici = new File(c.getCacheDir(), "paket-" + System.nanoTime());
        try {
            if (!gecici.mkdirs()) throw new Paket.Hata(c.getString(R.string.pk_klasor));
            String gecKok = gecici.getCanonicalPath() + File.separator;
            ZipInputStream zip = new ZipInputStream(new BufferedInputStream(giris));
            byte[] tampon = new byte[8192];
            long toplam = 0;
            int adet = 0;
            boolean bos = true;
            // Klasörü sağ tıklayıp sıkıştırınca her şey tek üst klasörün içinde olur: o klasör atlanır.
            String ortakUst = null;
            ZipEntry g;
            while ((g = zip.getNextEntry()) != null) {
                bos = false;
                String ad = g.getName();
                if (g.isDirectory() || ad.startsWith("__MACOSX/") || ad.endsWith(".DS_Store")) continue;
                String ust1 = "";
                String yol = ad;
                int bolu = ad.indexOf('/');
                if (!ad.equals("manifest.json") && !Paket.KART_DOSYASI.matcher(ad).matches() && bolu > 0) {
                    ust1 = ad.substring(0, bolu + 1);
                    yol = ad.substring(bolu + 1);
                }
                if (ortakUst == null) ortakUst = ust1;
                boolean uygun = ust1.equals(ortakUst) && !ust1.equals("../") && !ust1.equals("./")
                        && (yol.equals("manifest.json") || Paket.KART_DOSYASI.matcher(yol).matches());
                if (!uygun) {
                    throw new Paket.Hata(c.getString(R.string.pk_izinsiz_dosya, ad));
                }
                if (++adet > AZAMI_DOSYA) throw new Paket.Hata(c.getString(R.string.pk_cok_dosya));
                File hedef = new File(gecici, yol);
                if (!hedef.getCanonicalPath().startsWith(gecKok)) throw new Paket.Hata(c.getString(R.string.pk_yol, ad));
                File ust = hedef.getParentFile();
                if (ust != null && !ust.isDirectory() && !ust.mkdirs()) throw new Paket.Hata(c.getString(R.string.pk_klasor));
                try (OutputStream o = new FileOutputStream(hedef)) {
                    int n;
                    while ((n = zip.read(tampon)) > 0) {
                        toplam += n;
                        if (toplam > AZAMI_BOYUT) throw new Paket.Hata(c.getString(R.string.pk_buyuk));
                        o.write(tampon, 0, n);
                    }
                }
            }
            if (bos) throw new Paket.Hata(c.getString(R.string.pk_zip_degil));
            if (!new File(gecici, "manifest.json").isFile()) {
                throw new Paket.Hata(c.getString(R.string.pk_manifest_yok));
            }
            Paket p = Paket.dizinden(c, gecici);
            if (p.kimlik.startsWith(RESMI_ON_EK)) {
                throw new Paket.Hata(c.getString(R.string.pk_resmi, RESMI_ON_EK));
            }
            File hedefDizin = new File(kok(c), p.kimlik);
            Paket eski = bul(c, p.kimlik);
            if (eski != null && !eski.yayinci.equals(p.yayinci)) {
                throw new Paket.Hata(c.getString(R.string.pk_baska_yayinci, eski.yayinci));
            }
            if (!kok(c).isDirectory() && !kok(c).mkdirs()) throw new Paket.Hata(c.getString(R.string.pk_klasor));
            sil(hedefDizin);
            if (!gecici.renameTo(hedefDizin)) throw new Paket.Hata(c.getString(R.string.pk_kaydedilemedi));
            return Paket.dizinden(c, hedefDizin);
        } catch (IOException e) {
            throw new Paket.Hata(c.getString(R.string.pk_okunamadi, e.getMessage()));
        } finally {
            sil(gecici);
        }
    }

    private static void sil(File f) {
        File[] alt = f.listFiles();
        if (alt != null) for (File a : alt) sil(a);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
