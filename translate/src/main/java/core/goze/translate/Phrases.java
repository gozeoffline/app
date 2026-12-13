package core.goze.translate;

import android.content.Context;

import core.goze.StoredNames;
import core.goze.theme.AppLocale;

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
 * Emergency phrases (Emergency talk). Two sources:
 * <ul>
 * <li>built-in translations ({@code assets/phrases/emergency.json}, language tag → text; all of AppLocale.ALL).
 * Languages in the "reviewed" list were checked by a qualified person (docs/localization.md); the others are shown as
 * machine translations;</li>
 * <li>machine translations made once on the phone ({@link StoredNames#PHRASES_FOLDER}/language.json). Their source is
 * the English text; if the English text changes later, the old translation is not used.</li>
 * </ul>
 *
 * So phrases are shown without loading the model and without spending battery and memory.
 */
final class Phrases {

    static final String ASSET = "phrases/emergency.json";

    static final class Phrase {
        final String id;
        /** Language tag → built-in text. "en" always exists. */
        final Map<String, String> text;

        Phrase(String id, Map<String, String> text) {
            this.id = id;
            this.text = text;
        }

        String english() {
            return text.get("en");
        }
    }

    static final class Section {
        final String id;
        private final Map<String, String> title;
        final List<Phrase> phrases;

        Section(String id, Map<String, String> title, List<Phrase> phrases) {
            this.id = id;
            this.title = title;
            this.phrases = phrases;
        }

        String title(String language) {
            String b = title.get(language);
            return b != null ? b : title.get("en");
        }
    }

    final List<Section> sections;
    /** Languages whose built-in text was reviewed by a person. */
    private final Set<String> reviewed;
    private final File folder;
    /** language → (phrase id → machine translation); only those whose source is still valid. */
    private final Map<String, Map<String, String>> machine = new HashMap<>();

    private Phrases(List<Section> sections, Set<String> reviewed, File folder) {
        this.sections = sections;
        this.reviewed = reviewed;
        this.folder = folder;
    }

    static Phrases load(Context c) throws IOException, JSONException {
        JSONObject root;
        try (InputStream g = c.getAssets().open(ASSET)) {
            root = new JSONObject(read(g));
        }
        List<Section> sections = new ArrayList<>();
        JSONArray b = root.getJSONArray("categories");
        for (int i = 0; i < b.length(); i++) {
            JSONObject bj = b.getJSONObject(i);
            List<Phrase> phrases = new ArrayList<>();
            JSONArray f = bj.getJSONArray("phrases");
            for (int k = 0; k < f.length(); k++) {
                JSONObject fj = f.getJSONObject(k);
                Map<String, String> text = map(fj.getJSONObject("text"));
                if (!text.containsKey("en")) throw new JSONException("phrase without English: " + fj.optString("id"));
                phrases.add(new Phrase(fj.getString("id"), text));
            }
            sections.add(new Section(bj.getString("id"), map(bj.getJSONObject("title")), phrases));
        }
        Set<String> reviewed = new HashSet<>();
        JSONArray d = root.optJSONArray("reviewed");
        for (int i = 0; d != null && i < d.length(); i++) reviewed.add(d.getString(i));
        return new Phrases(sections, reviewed, new File(c.getFilesDir(), StoredNames.PHRASES_FOLDER));
    }

    /** The built-in text or the machine translation in the cache; null if there is neither. */
    String text(Phrase i, String language) {
        String m = i.text.get(language);
        return m != null ? m : machine(language).get(i.id);
    }

    /** The text shown in the user's own language; English if there is none. */
    String own(Phrase i, String language) {
        String m = text(i, language);
        return m != null ? m : i.english();
    }

    /** There is a text, but no person has reviewed it (built in, or translated on the phone). */
    boolean isMachine(Phrase i, String language) {
        return i.text.containsKey(language) ? !reviewed.contains(language) : machine(language).containsKey(i.id);
    }

    /** Phrases that have neither a built-in text nor a machine translation in this language. */
    List<Phrase> missing(String language) {
        List<Phrase> e = new ArrayList<>();
        for (Section b : sections) for (Phrase i : b.phrases) if (text(i, language) == null) e.add(i);
        return e;
    }

    int total() {
        int n = 0;
        for (Section b : sections) n += b.phrases.size();
        return n;
    }

    /** Adds a machine translation to the cache and writes the file (it is small and written as a whole every time). */
    void addMachine(String language, Phrase i, String translation) throws IOException {
        machine(language).put(i.id, translation);
        JSONObject root = new JSONObject();
        try {
            for (Map.Entry<String, String> g : machine(language).entrySet()) {
                Phrase source = find(g.getKey());
                if (source == null) continue;
                root.put(g.getKey(), new JSONObject().put("src", source.english()).put("t", g.getValue()));
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("mkdir");
        File temporary = new File(folder, language + ".json.tmp");
        try (FileOutputStream c = new FileOutputStream(temporary)) {
            c.write(root.toString().getBytes(StandardCharsets.UTF_8));
            c.getFD().sync();
        }
        if (!temporary.renameTo(new File(folder, language + ".json"))) throw new IOException("rename");
    }

    /** The phrase with this id; null if there is none. */
    Phrase find(String id) {
        for (Section b : sections) for (Phrase i : b.phrases) if (i.id.equals(id)) return i;
        return null;
    }

    /** Reads the cache of a language when first asked; broken or outdated entries are skipped. */
    private Map<String, String> machine(String language) {
        Map<String, String> m = machine.get(language);
        if (m != null) return m;
        m = new HashMap<>();
        machine.put(language, m);
        File f = new File(folder, language + ".json");
        if (!f.isFile()) { // written by a version that used another key for this language
            AppLocale l = AppLocale.byTag(language);
            if (l == null || l.oldTag() == null) return m;
            f = new File(folder, l.oldTag() + ".json");
            if (!f.isFile()) return m;
        }
        try (InputStream g = new FileInputStream(f)) {
            JSONObject root = new JSONObject(read(g));
            for (Iterator<String> it = root.keys(); it.hasNext(); ) {
                String k = it.next();
                Phrase i = find(k);
                JSONObject saved = root.optJSONObject(k);
                if (i == null || saved == null) continue;
                String t = saved.optString("t", "").trim();
                if (i.english().equals(saved.optString("src")) && !t.isEmpty()) m.put(k, t);
            }
        } catch (IOException | JSONException e) {
            m.clear(); // broken cache: prepared again
        }
        return m;
    }

    private static Map<String, String> map(JSONObject j) throws JSONException {
        Map<String, String> m = new HashMap<>();
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String k = it.next();
            String v = j.getString(k).trim();
            if (!v.isEmpty()) m.put(k, v);
        }
        return m;
    }

    private static String read(InputStream g) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = g.read(buffer)) > 0) b.write(buffer, 0, n);
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }
}
