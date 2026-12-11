package core.goze;

import android.content.Context;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class ModelDeposu {
    /** Hugging Face'teki dosyaların SHA-256 değerleri (9 Aralık 2026): özet, ad, depo, tür (ceviri/sohbet). */
    private static final String[][] BILINEN = {
            {"bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942", "Hy-MT3-1.8B-Q4_K_M.gguf",
                    "tencent/Hy-MT3-1.8B-GGUF", "ceviri"},
            {"03e246991a57d31fe01ac203331e032eabd327ffd0098e570411b811f6119af8", "Hy-MT3-1.8B-Q8_0.gguf",
                    "tencent/Hy-MT3-1.8B-GGUF", "ceviri"},
            // Sohbet (Goze Sor). Önerilen: Gemma 4 E2B (Türkçe ölçümde 11 cevabın 10'u doğru, 9 Aralık 2026).
            {"8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52", "gemma-4-E2B-it-Q4_0.gguf",
                    "ggml-org/gemma-4-E2B-it-GGUF", "sohbet"},
            // Önceki deneme: Türkçede uydurma cevaplar verdi.
            {"aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223", "Qwen3.5-2B-Q4_K_M.gguf",
                    "unsloth/Qwen3.5-2B-GGUF", "sohbet"},
    };

    /** Bilinen bir dosyaysa adı, değilse null. */
    static String bilinenAd(String sha256) {
        String[] b = bilinen(sha256);
        return b != null ? b[1] : null;
    }

    /** Bilinen dosyanın türü ("ceviri" / "sohbet"), değilse null. Hedef yer sunucunun sözüne değil buna göre. */
    static String bilinenTur(String sha256) {
        String[] b = bilinen(sha256);
        return b != null ? b[3] : null;
    }

    private static String[] bilinen(String sha256) {
        for (String[] b : BILINEN) if (b[0].equalsIgnoreCase(sha256)) return b;
        return null;
    }

    /** Dosyanın SHA-256 özeti (onaltılık). Büyük dosyada saniyeler sürer; arka planda çağır. */
    static String ozet(File dosya) throws IOException {
        try (InputStream giris = new java.io.FileInputStream(dosya)) {
            MessageDigest ozet = MessageDigest.getInstance("SHA-256");
            byte[] tampon = new byte[1 << 20];
            int n;
            while ((n = giris.read(tampon)) != -1) ozet.update(tampon, 0, n);
            return onaltilik(ozet.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String onaltilik(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 0xff));
        return s.toString();
    }

    /** İçe aktarma ve doğrulama sonucu için kullanıcıya gösterilecek metin. */
    static String dogrulamaMetni(Context c, String sha256) {
        String[] b = bilinen(sha256);
        return (b != null ? c.getString(R.string.dogrulandi, b[2], b[1]) : c.getString(R.string.bilinmeyen_dosya))
                + "\nSHA-256: " + sha256;
    }
    /**
     * Dosyayı önce .part olarak kopyalar, başarılıysa yerine koyar. SHA-256 döndürür.
     * Yalnızca GGUF başlığına bakar; bilinen özet listesi eklenene kadar bütünlük garantisi yoktur.
     */
    static String iceAktar(Context c, InputStream giris, File hedef) throws IOException {
        File gecici = new File(hedef.getPath() + ".part");
        boolean tamam = false;
        try {
            MessageDigest ozet = MessageDigest.getInstance("SHA-256");
            byte[] bas = new byte[4];
            new DataInputStream(giris).readFully(bas);
            if (!"GGUF".equals(new String(bas, "US-ASCII"))) {
                throw new IOException(c.getString(R.string.gguf_degil));
            }
            try (OutputStream cikis = new FileOutputStream(gecici)) {
                cikis.write(bas);
                ozet.update(bas);
                byte[] tampon = new byte[65536];
                int n;
                while ((n = giris.read(tampon)) != -1) {
                    cikis.write(tampon, 0, n);
                    ozet.update(tampon, 0, n);
                }
            }
            if (!gecici.renameTo(hedef)) throw new IOException(c.getString(R.string.kaydedilemedi));
            tamam = true;
            StringBuilder onaltilik = new StringBuilder();
            for (byte b : ozet.digest()) onaltilik.append(String.format("%02x", b & 0xff));
            return onaltilik.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            if (!tamam) gecici.delete();
        }
    }
}
