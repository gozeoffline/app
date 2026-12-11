package core.goze;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Quick Share / Bluetooth'a yalnızca uygulamanın APK'sını ve modelleri (çeviri, sohbet), salt okunur verir. */
public class PaylasimSaglayici extends ContentProvider {
    static final String APK = "goze.apk";
    static final String MODEL = "model.gguf";

    static Map<String, File> dosyalar(Context c) {
        Map<String, File> m = new LinkedHashMap<String, File>();
        ApplicationInfo bilgi = c.getApplicationInfo();
        // Parçalı kurulumda (Play'den) tek APK yetmez, o yüzden sunulmaz.
        if (bilgi.splitSourceDirs == null || bilgi.splitSourceDirs.length == 0) {
            m.put(APK, new File(bilgi.sourceDir));
        }
        File model = new File(c.getFilesDir(), MODEL);
        if (model.exists()) m.put(modelAdi(c), model);
        File sohbet = new File(c.getFilesDir(), SohbetServisi.MODEL);
        if (sohbet.exists()) m.put(sohbetAdi(c), sohbet);
        return m;
    }

    /** Sohbet modelinin paylaşımdaki adı (ör. gemma-4-E2B-Q4_0.gguf); çeviri modeliyle çakışmaz. */
    static String sohbetAdi(Context c) {
        ModelBilgisi b = ModelBilgisi.oku(new File(c.getFilesDir(), SohbetServisi.MODEL));
        String ad = b == null ? SohbetServisi.MODEL : b.ozgunAd();
        return ad.equals(modelAdi(c)) ? "sohbet-" + ad : ad;
    }

    /** Paylaşımda görünen ad: modelin yayımlandığı ad (ör. Hy-MT3-1.8B-Q4_K_M.gguf). */
    static String modelAdi(Context c) {
        ModelBilgisi b = ModelBilgisi.oku(new File(c.getFilesDir(), MODEL));
        return b == null ? MODEL : b.ozgunAd();
    }

    static Uri adres(String ad) {
        return Uri.parse("content://core.goze.share/" + ad);
    }

    static String tur(String ad) {
        return APK.equals(ad) ? "application/vnd.android.package-archive" : "application/octet-stream";
    }

    private File bul(Uri uri) throws FileNotFoundException {
        File f = dosyalar(getContext()).get(uri.getLastPathSegment());
        if (f == null) throw new FileNotFoundException();
        return f;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] sutunlar, String s, String[] a, String sira) {
        MatrixCursor c = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        try {
            c.addRow(new Object[]{uri.getLastPathSegment(), bul(uri).length()});
        } catch (FileNotFoundException ignored) {
            // boş sonuç
        }
        return c;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String kip) throws FileNotFoundException {
        if (!"r".equals(kip)) throw new SecurityException("read only");
        return ParcelFileDescriptor.open(bul(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return tur(uri.getLastPathSegment());
    }

    @Override
    public Uri insert(Uri uri, ContentValues v) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String s, String[] a) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] a) {
        throw new UnsupportedOperationException();
    }
}
