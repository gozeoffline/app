package core.goze.translate;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Acil durum ifadeleri (Köprü). İki kaynak:
 * <ul>
 * <li>gömülü çeviriler ({@code assets/phrases/emergency.json}, dil kodu → metin; Dil.KODLAR'ın hepsi). "reviewed"
 * listesindeki dilleri insan denetledi; ötekiler makine çevirisi diye gösterilir;</li>
 * <li>telefonda bir kez yapılmış makine çevirileri ({@code files/ifadeler/<dil>.json}). Kaynak İngilizce metindir;
 * İngilizce metin sonradan değişirse eski çeviri kullanılmaz.</li>
 * </ul>
 * Böylece ifadeler model yüklenmeden, pil ve bellek harcamadan gösterilir.
 */
final class Ifadeler {

    static final String VARLIK = "phrases/emergency.json";

    static final class Ifade {
        final String kimlik;
        /** Diller.YEREL kodu → gömülü metin. "en" hep vardır. */
        final Map<String, String> metin;

        Ifade(String kimlik, Map<String, String> metin) {
            this.kimlik = kimlik;
            this.metin = metin;
        }

        String ingilizce() {
            return metin.get("en");
        }
    }

    static final class Bolum {
        final String kimlik;
        private final Map<String, String> baslik;
        final List<Ifade> ifadeler;

        Bolum(String kimlik, Map<String, String> baslik, List<Ifade> ifadeler) {
            this.kimlik = kimlik;
            this.baslik = baslik;
            this.ifadeler = ifadeler;
        }

        String baslik(String dil) {
            String b = baslik.get(dil);
            return b != null ? b : baslik.get("en");
        }
    }

    final List<Bolum> bolumler;
    /** Gömülü metni insanın denetlediği diller. */
    private final Set<String> denetlenen;
    private final File klasor;
    /** dil → (ifade kimliği → makine çevirisi); yalnız kaynağı hâlâ geçerli olanlar. */
    private final Map<String, Map<String, String>> makine = new HashMap<>();

    private Ifadeler(List<Bolum> bolumler, Set<String> denetlenen, File klasor) {
        this.bolumler = bolumler;
        this.denetlenen = denetlenen;
        this.klasor = klasor;
    }

    static Ifadeler yukle(Context c) throws IOException, JSONException {
        JSONObject kok;
        try (InputStream g = c.getAssets().open(VARLIK)) {
            kok = new JSONObject(oku(g));
        }
        List<Bolum> bolumler = new ArrayList<>();
        JSONArray b = kok.getJSONArray("categories");
        for (int i = 0; i < b.length(); i++) {
            JSONObject bj = b.getJSONObject(i);
            List<Ifade> ifadeler = new ArrayList<>();
            JSONArray f = bj.getJSONArray("phrases");
            for (int k = 0; k < f.length(); k++) {
                JSONObject fj = f.getJSONObject(k);
                Map<String, String> metin = harita(fj.getJSONObject("text"));
                if (!metin.containsKey("en")) throw new JSONException("phrase without English: " + fj.optString("id"));
                ifadeler.add(new Ifade(fj.getString("id"), metin));
            }
            bolumler.add(new Bolum(bj.getString("id"), harita(bj.getJSONObject("title")), ifadeler));
        }
        Set<String> denetlenen = new HashSet<>();
        JSONArray d = kok.optJSONArray("reviewed");
        for (int i = 0; d != null && i < d.length(); i++) denetlenen.add(d.getString(i));
        return new Ifadeler(bolumler, denetlenen, new File(c.getFilesDir(), "ifadeler"));
    }

    /** Gömülü metin ya da önbellekteki makine çevirisi; ikisi de yoksa null. */
    String metin(Ifade i, String dil) {
        String m = i.metin.get(dil);
        return m != null ? m : makine(dil).get(i.kimlik);
    }

    /** Kullanıcının kendi dilinde gösterilecek metin: yoksa İngilizce. */
    String kendi(Ifade i, String dil) {
        String m = metin(i, dil);
        return m != null ? m : i.ingilizce();
    }

    /** Metin var ama insan denetlemedi (gömülü ya da telefonda yapılmış çeviri). */
    boolean makineMi(Ifade i, String dil) {
        return i.metin.containsKey(dil) ? !denetlenen.contains(dil) : makine(dil).containsKey(i.kimlik);
    }

    /** Bu dilde ne gömülü metni ne makine çevirisi olan ifadeler. */
    List<Ifade> eksikler(String dil) {
        List<Ifade> e = new ArrayList<>();
        for (Bolum b : bolumler) for (Ifade i : b.ifadeler) if (metin(i, dil) == null) e.add(i);
        return e;
    }

    int toplam() {
        int n = 0;
        for (Bolum b : bolumler) n += b.ifadeler.size();
        return n;
    }

    /** Makine çevirisini önbelleğe ekler ve dosyaya yazar (dosya küçük, her seferinde bütünüyle). */
    void makineEkle(String dil, Ifade i, String ceviri) throws IOException {
        makine(dil).put(i.kimlik, ceviri);
        JSONObject kok = new JSONObject();
        try {
            for (Map.Entry<String, String> g : makine(dil).entrySet()) {
                Ifade kaynak = bul(g.getKey());
                if (kaynak == null) continue;
                kok.put(g.getKey(), new JSONObject().put("src", kaynak.ingilizce()).put("t", g.getValue()));
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        if (!klasor.isDirectory() && !klasor.mkdirs()) throw new IOException("mkdir");
        File gecici = new File(klasor, dil + ".json.tmp");
        try (FileOutputStream c = new FileOutputStream(gecici)) {
            c.write(kok.toString().getBytes(StandardCharsets.UTF_8));
            c.getFD().sync();
        }
        if (!gecici.renameTo(new File(klasor, dil + ".json"))) throw new IOException("rename");
    }

    private Ifade bul(String kimlik) {
        for (Bolum b : bolumler) for (Ifade i : b.ifadeler) if (i.kimlik.equals(kimlik)) return i;
        return null;
    }

    /** Dilin önbelleğini ilk istendiğinde okur; bozuk ya da eski kayıtlar atlanır. */
    private Map<String, String> makine(String dil) {
        Map<String, String> m = makine.get(dil);
        if (m != null) return m;
        m = new HashMap<>();
        makine.put(dil, m);
        File f = new File(klasor, dil + ".json");
        if (!f.isFile()) return m;
        try (InputStream g = new FileInputStream(f)) {
            JSONObject kok = new JSONObject(oku(g));
            for (Iterator<String> it = kok.keys(); it.hasNext(); ) {
                String k = it.next();
                Ifade i = bul(k);
                JSONObject kayit = kok.optJSONObject(k);
                if (i == null || kayit == null) continue;
                String t = kayit.optString("t", "").trim();
                if (i.ingilizce().equals(kayit.optString("src")) && !t.isEmpty()) m.put(k, t);
            }
        } catch (IOException | JSONException e) {
            m.clear(); // bozuk önbellek: yeniden hazırlanır
        }
        return m;
    }

    private static Map<String, String> harita(JSONObject j) throws JSONException {
        Map<String, String> m = new HashMap<>();
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String k = it.next();
            String v = j.getString(k).trim();
            if (!v.isEmpty()) m.put(k, v);
        }
        return m;
    }

    private static String oku(InputStream g) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] tampon = new byte[8192];
        int n;
        while ((n = g.read(tampon)) > 0) b.write(tampon, 0, n);
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }
}
