package core.goze.ask;

import android.content.Context;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * An Ask package (schema 1): data that defines what Ask is for; it contains no code. Format: packages/README.md.
 * Contents: identity, welcome text, instructions added for the model, suggested questions and cards that can be read
 * without a model. Built-in packages come from the app itself (assets) and are official, and so are those added from
 * outside with a signature of one of the app's keys ({@link PackageSignature}); the others count as "Independent".
 */
final class AskPackage {
    static final int SCHEMA = 1;
    static final Pattern ID = Pattern.compile("[a-z][a-z0-9]*(\\.[a-z0-9_-]+){1,5}");
    /** Ids of official packages; a package added from outside may have one only if it is signed. */
    static final String OFFICIAL_PREFIX = "core.goze.";
    private static final int MAX_CARD = 64 * 1024;
    static final Pattern CARD_FILE = PackageSignature.CARD_FILE;
    /** What this version can offer to a package. */
    private static final String[] CAPABILITIES = {"chat"};

    final String id, name, description, publisher, version, license;
    final boolean builtIn;
    /** Built into the app, or signed with one of its keys. */
    final boolean official;
    final String welcomeTitle, welcomeText, instructions;
    final List<String> suggestions;
    final List<Card> cards;
    /** Folder of a package added from outside; null for a built-in one. */
    private final File directory;
    /** Assets path of a built-in package (for example "packages/emergency"); null for one added from outside. */
    private final String asset;

    static final class Card {
        final String title, file;
        /**
         * The title of the top-level card of the same name, which packages/README.md asks to be in English: the
         * question Ask asks the model in English names the card by it ({@link CardLink#checkQuestion}). The title
         * itself when the package shows its top-level texts or has no such card.
         */
        final String englishTitle;

        Card(String title, String file) {
            this(title, file, title);
        }

        Card(String title, String file, String englishTitle) {
            this.title = title;
            this.file = file;
            this.englishTitle = englishTitle;
        }
    }

    /** An error in a package, with a message for the user. */
    static final class PackageException extends Exception {
        PackageException(String message) {
            super(message);
        }
    }

    /** If "translations" has an entry for the app's language, only these fields are replaced by it. */
    private static final String[] TRANSLATABLE = {"name", "description", "welcome", "suggestions", "cards"};

    /**
     * A translation that breaks a limit (a card title too long in one language) must not make the package unusable in
     * that language: then the package's own texts are used.
     */
    private static AskPackage of(JSONObject j, boolean builtIn, boolean official, File directory, String asset,
            Context c) throws PackageException {
        JSONObject localized = localize(j, c);
        if (localized == j) return new AskPackage(j, j, builtIn, official, directory, asset, c);
        try {
            return new AskPackage(localized, j, builtIn, official, directory, asset, c);
        } catch (PackageException e) {
            return new AskPackage(j, j, builtIn, official, directory, asset, c);
        }
    }

    /** j: the texts shown (translated or top-level); topLevel: the top-level texts, for the cards' English titles. */
    private AskPackage(JSONObject j, JSONObject topLevel, boolean builtIn, boolean official, File directory,
            String asset, Context c) throws PackageException {
        this.builtIn = builtIn;
        this.official = official;
        this.directory = directory;
        this.asset = asset;
        int schema = j.optInt("schema", 0);
        if (schema != SCHEMA) {
            throw new PackageException(c.getString(R.string.package_error_schema, schema, SCHEMA));
        }
        id = j.optString("id", "");
        if (id.length() > 64 || !ID.matcher(id).matches()) {
            throw new PackageException(c.getString(R.string.package_error_id, id));
        }
        name = text(c, j, "name", 40, true);
        description = text(c, j, "description", 300, false);
        publisher = text(c, j, "publisher", 60, true);
        version = text(c, j, "version", 20, true);
        license = text(c, j, "license", 60, false);
        instructions = text(c, j, "instructions", 3000, false);
        JSONObject k = j.optJSONObject("welcome");
        welcomeTitle = k != null ? text(c, k, "title", 80, false) : "";
        welcomeText = k != null ? text(c, k, "text", 500, false) : "";

        JSONArray y = j.optJSONArray("capabilities");
        if (y != null) {
            for (int i = 0; i < y.length(); i++) {
                String capability = y.optString(i, "");
                boolean known = false;
                for (String s : CAPABILITIES) known |= s.equals(capability);
                if (!known) throw new PackageException(c.getString(R.string.package_error_capability, capability));
            }
        }

        List<String> o = new ArrayList<>();
        JSONArray oa = j.optJSONArray("suggestions");
        if (oa != null) {
            if (oa.length() > 8) throw new PackageException(c.getString(R.string.package_error_suggestion_count));
            for (int i = 0; i < oa.length(); i++) {
                String s = oa.optString(i, "").trim();
                if (s.isEmpty() || s.length() > 200) {
                    throw new PackageException(c.getString(R.string.package_error_suggestion_length));
                }
                o.add(s);
            }
        }
        suggestions = Collections.unmodifiableList(o);

        List<Card> ka = new ArrayList<>();
        JSONArray kd = j.optJSONArray("cards");
        if (kd != null) {
            if (kd.length() > 30) throw new PackageException(c.getString(R.string.package_error_card_count));
            for (int i = 0; i < kd.length(); i++) {
                JSONObject kj = kd.optJSONObject(i);
                if (kj == null) throw new PackageException(c.getString(R.string.package_error_card_list));
                String title = text(c, kj, "title", 60, true);
                String file = kj.optString("file", "");
                if (!CARD_FILE.matcher(file).matches()) {
                    throw new PackageException(c.getString(R.string.package_error_card_name, file));
                }
                Card card = new Card(title, file);
                try {
                    cardText(c, card); // does it exist and can it be read
                } catch (IOException e) {
                    throw new PackageException(c.getString(R.string.package_error_card_unreadable, file));
                }
                ka.add(card);
            }
        }
        if (j != topLevel) ka = CardLink.withEnglishTitles(ka, topLevelCards(topLevel), AppLanguage.active(c).tag);
        cards = Collections.unmodifiableList(ka);
    }

    /** The top-level cards, for their English titles; one that breaks a rule is left out. */
    private static List<Card> topLevelCards(JSONObject j) {
        List<Card> cards = new ArrayList<>();
        JSONArray a = j.optJSONArray("cards");
        for (int i = 0; a != null && i < a.length() && i < 30; i++) {
            JSONObject k = a.optJSONObject(i);
            String title = k == null ? "" : k.optString("title", "").trim();
            String file = k == null ? "" : k.optString("file", "");
            if (!title.isEmpty() && title.length() <= 60 && CARD_FILE.matcher(file).matches()) {
                cards.add(new Card(title, file));
            }
        }
        return cards;
    }

    private static String text(Context c, JSONObject j, String fields, int max,
            boolean required) throws PackageException {
        String s = j.optString(fields, "").trim();
        if (required && s.isEmpty()) throw new PackageException(c.getString(R.string.package_error_field_missing,
                fields));
        if (s.length() > max) throw new PackageException(c.getString(R.string.package_error_field_too_long, fields, max));
        return s;
    }

    /**
     * "translations": {"tr": {"name", "description", "welcome", "suggestions", "cards"}}. If there is an entry for the
     * app's language, it replaces these fields; id, publisher, version, instructions and capabilities do not change.
     * The key is the language tag; a tag without region or script ("pt", "zh") is accepted too. Without an entry the
     * package shows its own texts.
     */
    private static JSONObject localize(JSONObject j, Context c) throws PackageException {
        JSONObject t = j.optJSONObject("translations");
        if (t == null) return j;
        AppLocale l = AppLanguage.active(c);
        JSONObject d = null;
        for (String key : new String[]{l.tag, l.language(), l.oldTag()}) {
            if (d == null && key != null) d = t.optJSONObject(key);
        }
        if (d == null) return j;
        try {
            JSONObject k = new JSONObject(j.toString());
            for (String a : TRANSLATABLE) if (d.has(a)) k.put(a, d.get(a));
            return k;
        } catch (org.json.JSONException e) {
            throw new PackageException(e.getMessage());
        }
    }

    static AskPackage builtIn(Context c, String asset) throws PackageException, IOException {
        try (InputStream g = c.getAssets().open(asset + "/manifest.json")) {
            return of(json(c, g), true, true, null, asset, c);
        }
    }

    static AskPackage fromDirectory(Context c, File directory) throws PackageException, IOException {
        return fromDirectory(c, directory, PackageSignature.officialKeys());
    }

    /**
     * A package added from outside. A signature that does not match its files or the keys makes it unusable, and an id
     * that starts with {@link #OFFICIAL_PREFIX} needs a matching signature.
     */
    static AskPackage fromDirectory(Context c, File directory, List<PublicKey> keys)
            throws PackageException, IOException {
        PackageSignature.Status status = PackageSignature.check(directory, keys);
        if (status == PackageSignature.Status.INVALID || status == PackageSignature.Status.UNKNOWN_KEY) {
            throw new PackageException(c.getString(R.string.package_error_signature));
        }
        AskPackage p;
        try (InputStream g = new FileInputStream(new File(directory, "manifest.json"))) {
            p = of(json(c, g), false, status == PackageSignature.Status.OFFICIAL, directory, null, c);
        }
        if (!p.official && p.id.startsWith(OFFICIAL_PREFIX)) {
            throw new PackageException(c.getString(R.string.package_error_reserved_id, OFFICIAL_PREFIX));
        }
        return p;
    }

    private static JSONObject json(Context c, InputStream g) throws PackageException, IOException {
        try {
            return new JSONObject(read(g, 256 * 1024));
        } catch (org.json.JSONException e) {
            throw new PackageException(c.getString(R.string.package_error_json, e.getMessage()));
        }
    }

    /** Markdown text of the card; needs no model. */
    String cardText(Context c, Card k) throws IOException {
        InputStream g = directory != null ? new FileInputStream(new File(directory, k.file))
                : c.getAssets().open(asset + "/" + k.file);
        try {
            return read(g, MAX_CARD);
        } finally {
            g.close();
        }
    }

    /** The instructions follow the common part of the system prompt; if empty, nothing is added. */
    String instructionsSuffix() {
        return instructions.isEmpty() ? "" : " " + instructions;
    }

    /** Origin shown in the settings: official or not, and whose it is. */
    String origin(Context c) {
        return official ? c.getString(R.string.package_origin_official, version)
                : c.getString(R.string.package_origin_independent, publisher, version);
    }

    /** Has the package changed (another selection or a new version)? */
    String signature() {
        return id + "@" + version + "@" + (directory != null ? new File(directory, "manifest.json").lastModified() : 0);
    }

    static String read(InputStream g, int max) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] t = new byte[8192];
        int n;
        while ((n = g.read(t)) > 0) {
            if (b.size() + n > max) throw new IOException("file too large");
            b.write(t, 0, n);
        }
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }
}
