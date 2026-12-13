package core.goze.ask;

import android.content.Context;

import core.goze.R;
import core.goze.tema.Dil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Sor paketi (şema 1): Sor'un amacını belirleyen veri; kod içermez. Biçim: packages/README.md.
 * İçerik: kimlik bilgileri, karşılama, modele eklenen talimat, öneri soruları ve model gerekmeden okunan kartlar.
 * Gömülü paketler uygulamanın içinden (assets) gelir ve resmîdir; dışarıdan eklenenler "Bağımsız" sayılır.
 */
final class Paket {
    static final int SEMA = 1;
    static final Pattern KIMLIK = Pattern.compile("[a-z][a-z0-9]*(\\.[a-z0-9_-]+){1,5}");
    private static final int AZAMI_KART = 64 * 1024;
    static final Pattern KART_DOSYASI = Pattern.compile("cards/[A-Za-z0-9_-]{1,64}\\.md");
    /** Bu sürümün sağlayabildiği yetenekler. */
    private static final String[] YETENEKLER = {"chat"};

    final String kimlik, ad, aciklama, yayinci, surum, lisans;
    final boolean gomulu;
    final String karsilamaBaslik, karsilamaMetin, talimat;
    final List<String> oneriler;
    final List<Kart> kartlar;
    /** Dışarıdan eklenen paketin klasörü; gömülüde null. */
    private final File dizin;
    /** Gömülü paketin assets yolu (ör. "packages/emergency"); dışarıdan eklenende null. */
    private final String varlik;

    static final class Kart {
        final String baslik, dosya;

        Kart(String baslik, String dosya) {
            this.baslik = baslik;
            this.dosya = dosya;
        }
    }

    /** Pakette kullanıcıya gösterilecek hata. */
    static final class Hata extends Exception {
        Hata(String mesaj) {
            super(mesaj);
        }
    }

    /** "translations" içinde uygulamanın diline ait karşılık varsa yalnız bu alanlar onunla değişir. */
    private static final String[] CEVRILEBILIR = {"name", "description", "welcome", "suggestions", "cards"};

    private Paket(JSONObject j, boolean gomulu, File dizin, String varlik, Context c) throws Hata {
        j = yerellestir(j, c);
        this.gomulu = gomulu;
        this.dizin = dizin;
        this.varlik = varlik;
        int sema = j.optInt("schema", 0);
        if (sema != SEMA) {
            throw new Hata(c.getString(R.string.pk_sema, sema, SEMA));
        }
        kimlik = j.optString("id", "");
        if (kimlik.length() > 64 || !KIMLIK.matcher(kimlik).matches()) {
            throw new Hata(c.getString(R.string.pk_kimlik, kimlik));
        }
        ad = metin(c, j, "name", 40, true);
        aciklama = metin(c, j, "description", 300, false);
        yayinci = metin(c, j, "publisher", 60, true);
        surum = metin(c, j, "version", 20, true);
        lisans = metin(c, j, "license", 60, false);
        talimat = metin(c, j, "instructions", 3000, false);
        JSONObject k = j.optJSONObject("welcome");
        karsilamaBaslik = k != null ? metin(c, k, "title", 80, false) : "";
        karsilamaMetin = k != null ? metin(c, k, "text", 500, false) : "";

        JSONArray y = j.optJSONArray("capabilities");
        if (y != null) {
            for (int i = 0; i < y.length(); i++) {
                String ye = y.optString(i, "");
                boolean var = false;
                for (String s : YETENEKLER) var |= s.equals(ye);
                if (!var) throw new Hata(c.getString(R.string.pk_yetenek, ye));
            }
        }

        List<String> o = new ArrayList<>();
        JSONArray oa = j.optJSONArray("suggestions");
        if (oa != null) {
            if (oa.length() > 8) throw new Hata(c.getString(R.string.pk_oneri_sayi));
            for (int i = 0; i < oa.length(); i++) {
                String s = oa.optString(i, "").trim();
                if (s.isEmpty() || s.length() > 200) throw new Hata(c.getString(R.string.pk_oneri_boy));
                o.add(s);
            }
        }
        oneriler = Collections.unmodifiableList(o);

        List<Kart> ka = new ArrayList<>();
        JSONArray kd = j.optJSONArray("cards");
        if (kd != null) {
            if (kd.length() > 30) throw new Hata(c.getString(R.string.pk_kart_sayi));
            for (int i = 0; i < kd.length(); i++) {
                JSONObject kj = kd.optJSONObject(i);
                if (kj == null) throw new Hata(c.getString(R.string.pk_kart_bozuk));
                String baslik = metin(c, kj, "title", 60, true);
                String dosya = kj.optString("file", "");
                if (!KART_DOSYASI.matcher(dosya).matches()) {
                    throw new Hata(c.getString(R.string.pk_kart_ad, dosya));
                }
                Kart kart = new Kart(baslik, dosya);
                try {
                    kartMetni(c, kart); // var mı, okunuyor mu
                } catch (IOException e) {
                    throw new Hata(c.getString(R.string.pk_kart_okunamadi, dosya));
                }
                ka.add(kart);
            }
        }
        kartlar = Collections.unmodifiableList(ka);
    }

    private static String metin(Context c, JSONObject j, String alan, int azami, boolean gerekli) throws Hata {
        String s = j.optString(alan, "").trim();
        if (gerekli && s.isEmpty()) throw new Hata(c.getString(R.string.pk_alan_yok, alan));
        if (s.length() > azami) throw new Hata(c.getString(R.string.pk_alan_uzun, alan, azami));
        return s;
    }

    /**
     * "translations": {"tr": {"name", "description", "welcome", "suggestions", "cards"}}. Uygulamanın dilinde
     * karşılık varsa bu alanlar onunla değişir; kimlik, yayıncı, sürüm, talimat ve yetenekler değişmez.
     */
    private static JSONObject yerellestir(JSONObject j, Context c) throws Hata {
        JSONObject t = j.optJSONObject("translations");
        if (t == null) return j;
        JSONObject d = t.optJSONObject(Dil.kod(c.getResources().getConfiguration().getLocales().get(0)));
        if (d == null) return j;
        try {
            JSONObject k = new JSONObject(j.toString());
            for (String a : CEVRILEBILIR) if (d.has(a)) k.put(a, d.get(a));
            return k;
        } catch (org.json.JSONException e) {
            throw new Hata(e.getMessage());
        }
    }

    static Paket gomulu(Context c, String varlik) throws Hata, IOException {
        try (InputStream g = c.getAssets().open(varlik + "/manifest.json")) {
            return new Paket(json(c, g), true, null, varlik, c);
        }
    }

    static Paket dizinden(Context c, File dizin) throws Hata, IOException {
        try (InputStream g = new FileInputStream(new File(dizin, "manifest.json"))) {
            return new Paket(json(c, g), false, dizin, null, c);
        }
    }

    private static JSONObject json(Context c, InputStream g) throws Hata, IOException {
        try {
            return new JSONObject(oku(g, 256 * 1024));
        } catch (org.json.JSONException e) {
            throw new Hata(c.getString(R.string.pk_json, e.getMessage()));
        }
    }

    /** Kartın Markdown metni; model gerekmez. */
    String kartMetni(Context c, Kart k) throws IOException {
        InputStream g = dizin != null ? new FileInputStream(new File(dizin, k.dosya))
                : c.getAssets().open(varlik + "/" + k.dosya);
        try {
            return oku(g, AZAMI_KART);
        } finally {
            g.close();
        }
    }

    /** Talimat sistem isteminde ortak kısımdan sonra durur; boşsa hiçbir şey eklenmez. */
    String talimatEki() {
        return talimat.isEmpty() ? "" : " " + talimat;
    }

    /** Ayarlarda gösterilen köken: resmî mi, kimin. */
    String koken(Context c) {
        return gomulu ? c.getString(R.string.koken_resmi, surum) : c.getString(R.string.koken_bagimsiz, yayinci, surum);
    }

    /** Paket değişti mi (seçim ya da yeni sürüm)? */
    String imza() {
        return kimlik + "@" + surum + "@" + (dizin != null ? new File(dizin, "manifest.json").lastModified() : 0);
    }

    static String oku(InputStream g, int azami) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] t = new byte[8192];
        int n;
        while ((n = g.read(t)) > 0) {
            if (b.size() + n > azami) throw new IOException("file too large");
            b.write(t, 0, n);
        }
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }
}
