package core.goze.ask;

import java.io.ByteArrayOutputStream;
import java.io.Console;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The signature that makes a package official: signature.txt at the top of the package, beside manifest.json. It signs
 * the SHA-256 of every other file of the package with ECDSA on the P-256 curve, so a file that is changed, added,
 * removed or renamed after signing breaks it. Android has this algorithm on every version Goze runs on; Ed25519 came
 * only with API 33. Format: packages/README.md.
 *
 * <p>Only java.* is used, so that the same code signs packages on a computer, with a key made by keytool:
 * <pre>
 * java ask/src/main/java/core/goze/ask/PackageSignature.java sign FOLDER PACKAGE.zip --keystore FILE --alias NAME
 * </pre>
 */
final class PackageSignature {
    /** The file that holds the signature, at the top of the package. */
    static final String FILE = "signature.txt";
    /** A card; a package holds only manifest.json and cards (and, signed, signature.txt). */
    static final Pattern CARD_FILE = Pattern.compile("cards/[A-Za-z0-9_-]{1,64}\\.md");
    private static final String MANIFEST = "manifest.json";
    private static final String HEADER = "Goze package signature 1";
    private static final String ALGORITHM = "SHA256withECDSA";
    /** The order of the P-256 curve (secp256r1), which tells it from other curves with 256-bit numbers. */
    private static final BigInteger P256_ORDER =
            new BigInteger("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16);
    private static final int MAX_SIGNATURE_FILE = 1024;
    private static final long MAX_ZIP_ENTRY = 2L * 1024 * 1024;

    /**
     * Keys whose signature makes a package official: the X.509 SubjectPublicKeyInfo of an EC P-256 key, in hex. A key
     * comes with a version of the app; removing one makes the packages it signed unusable.
     */
    private static final String[] OFFICIAL_KEYS = {
        // key id 2398ef8c32a38b31, "CN=Goze packages, O=The Goze authors", made on 2 January 2027
        "3059301306072a8648ce3d020106082a8648ce3d03010703420004695953dd24ec45ba005cf086af288ecffcb43a1291626cf5db1ac0ff"
                + "07e1936db8e8a6e6f9c5d6999320e1494ea4eddb6c74b444374cba3eebea59d5f8855637",
    };

    enum Status {
        /** No signature.txt: an independent package. */
        UNSIGNED,
        /** The signature matches the files and one of the keys. */
        OFFICIAL,
        /** Signed with a key that is not among those given. */
        UNKNOWN_KEY,
        /** signature.txt is broken, or it does not match the files. */
        INVALID
    }

    private static List<PublicKey> official;

    private PackageSignature() {
    }

    /** The keys of {@link #OFFICIAL_KEYS}. */
    static synchronized List<PublicKey> officialKeys() {
        if (official == null) {
            List<PublicKey> keys = new ArrayList<>();
            for (String k : OFFICIAL_KEYS) keys.add(publicKey(k));
            official = Collections.unmodifiableList(keys);
        }
        return official;
    }

    /** An EC P-256 public key from the hex of its SubjectPublicKeyInfo. */
    static PublicKey publicKey(String hex) {
        try {
            PublicKey k = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(unhex(hex)));
            if (!isP256(k)) throw new IllegalArgumentException("not a key on the P-256 curve");
            return k;
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("not an EC public key", e);
        }
    }

    private static boolean isP256(PublicKey k) {
        return k instanceof ECPublicKey && P256_ORDER.equals(((ECPublicKey) k).getParams().getOrder());
    }

    /** The first 16 hex digits of the SHA-256 of the key's SubjectPublicKeyInfo: which key signed. */
    static String keyId(PublicKey key) {
        return hex(sha256(key.getEncoded())).substring(0, 16);
    }

    /** Whether the package in the folder is signed, and by one of the keys. */
    static Status check(File directory, List<PublicKey> keys) throws IOException {
        File f = new File(directory, FILE);
        if (!f.isFile()) return Status.UNSIGNED;
        String[] parsed = f.length() > MAX_SIGNATURE_FILE ? null : parse(new String(read(f), StandardCharsets.UTF_8));
        if (parsed == null) return Status.INVALID;
        for (PublicKey k : keys) {
            if (keyId(k).equals(parsed[0])) {
                return verify(k, signedBytes(digests(directory)), unhex(parsed[1])) ? Status.OFFICIAL : Status.INVALID;
            }
        }
        return Status.UNKNOWN_KEY;
    }

    /**
     * What is signed: the line "Goze package signature 1", then for each file but signature.txt, in the order of their
     * paths, a line with its SHA-256 in hex, two spaces and its path in the package (with "/").
     */
    static byte[] signedBytes(Map<String, String> digests) {
        StringBuilder s = new StringBuilder(HEADER).append('\n');
        for (Map.Entry<String, String> e : digests.entrySet()) {
            s.append(e.getValue()).append("  ").append(e.getKey()).append('\n');
        }
        return s.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** The SHA-256 in hex of every file of the folder but the top signature.txt, by path. */
    static TreeMap<String, String> digests(File directory) throws IOException {
        TreeMap<String, String> d = new TreeMap<>();
        for (Map.Entry<String, File> e : files(directory).entrySet()) {
            d.put(e.getKey(), hex(sha256(read(e.getValue()))));
        }
        return d;
    }

    private static TreeMap<String, File> files(File directory) throws IOException {
        TreeMap<String, File> found = new TreeMap<>();
        collect(directory, "", found);
        found.remove(FILE);
        return found;
    }

    private static void collect(File directory, String prefix, Map<String, File> found) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) throw new IOException("cannot list " + directory);
        for (File f : children) {
            if (f.isDirectory()) collect(f, prefix + f.getName() + "/", found);
            else found.put(prefix + f.getName(), f);
        }
    }

    /** {key id, signature} from the text of signature.txt, or null if it is not in that form. */
    static String[] parse(String text) {
        String[] lines = text.replace("\r\n", "\n").split("\n", -1);
        int n = lines.length == 4 && lines[3].isEmpty() ? 3 : lines.length;
        if (n != 3 || !lines[0].equals(HEADER) || !lines[1].startsWith("key ")
                || !lines[2].startsWith("signature ")) {
            return null;
        }
        String id = lines[1].substring(4);
        String signature = lines[2].substring(10);
        // an ECDSA P-256 signature in DER takes 8 to 72 bytes
        if (id.length() != 16 || !isHex(id) || signature.length() < 16 || signature.length() > 160
                || signature.length() % 2 != 0 || !isHex(signature)) {
            return null;
        }
        return new String[]{id, signature};
    }

    private static boolean verify(PublicKey key, byte[] data, byte[] signature) {
        try {
            Signature v = Signature.getInstance(ALGORITHM);
            v.initVerify(key);
            v.update(data);
            return v.verify(signature);
        } catch (GeneralSecurityException | RuntimeException e) {
            return false; // a signature that is not valid DER, among others
        }
    }

    /** The text of signature.txt for files with these digests. */
    static String sign(Map<String, String> digests, PrivateKey key, PublicKey publicKey)
            throws GeneralSecurityException {
        byte[] data = signedBytes(digests);
        Signature s = Signature.getInstance(ALGORITHM);
        s.initSign(key);
        s.update(data);
        byte[] signature = s.sign();
        if (!verify(publicKey, data, signature)) throw new GeneralSecurityException("the keys do not belong together");
        return HEADER + "\nkey " + keyId(publicKey) + "\nsignature " + hex(signature) + "\n";
    }

    /**
     * Signs a package folder into a zip that holds its files and signature.txt; the folder does not change. The folder
     * holds manifest.json and cards/*.md and nothing else (an old signature.txt at the top is left out).
     */
    static void signInto(File folder, File zip, PrivateKey key, PublicKey publicKey)
            throws IOException, GeneralSecurityException {
        TreeMap<String, byte[]> contents = new TreeMap<>();
        TreeMap<String, String> digests = new TreeMap<>();
        for (Map.Entry<String, File> e : files(folder).entrySet()) {
            String path = e.getKey();
            if (!path.equals(MANIFEST) && !CARD_FILE.matcher(path).matches()) {
                throw new IOException(path + " cannot be in a package: only manifest.json and cards/*.md");
            }
            byte[] b = read(e.getValue());
            contents.put(path, b);
            digests.put(path, hex(sha256(b)));
        }
        if (!contents.containsKey(MANIFEST)) throw new IOException("no manifest.json in " + folder);
        String signature = sign(digests, key, publicKey);
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
            for (Map.Entry<String, byte[]> e : contents.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
            z.putNextEntry(new ZipEntry(FILE));
            z.write(signature.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
    }

    /**
     * Checks a zip as the app reads it: folders, __MACOSX/ and .DS_Store are skipped, and so is one top folder that
     * holds everything.
     */
    static Status checkZip(File zip, List<PublicKey> keys) throws IOException {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory() || name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) continue;
                entries.put(name, readAtMost(z, MAX_ZIP_ENTRY));
            }
        }
        String top = null;
        for (String name : entries.keySet()) {
            int slash = name.indexOf('/');
            String first = slash > 0 ? name.substring(0, slash + 1) : "";
            if (top == null) top = first;
            else if (!top.equals(first)) top = "";
        }
        if (top != null && !top.isEmpty() && !top.equals("cards/")) {
            TreeMap<String, byte[]> inside = new TreeMap<>();
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                inside.put(e.getKey().substring(top.length()), e.getValue());
            }
            entries = inside;
        }
        byte[] signature = entries.remove(FILE);
        if (signature == null) return Status.UNSIGNED;
        String[] parsed = signature.length > MAX_SIGNATURE_FILE ? null
                : parse(new String(signature, StandardCharsets.UTF_8));
        if (parsed == null) return Status.INVALID;
        TreeMap<String, String> digests = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : entries.entrySet()) digests.put(e.getKey(), hex(sha256(e.getValue())));
        for (PublicKey k : keys) {
            if (keyId(k).equals(parsed[0])) {
                return verify(k, signedBytes(digests), unhex(parsed[1])) ? Status.OFFICIAL : Status.INVALID;
            }
        }
        return Status.UNKNOWN_KEY;
    }

    /** The key pair of an alias in a PKCS12 keystore, as keytool makes it. */
    static KeyPair load(File keystore, String alias, char[] password) throws IOException, GeneralSecurityException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = new FileInputStream(keystore)) {
            store.load(in, password);
        }
        Key key = store.getKey(alias, password);
        Certificate certificate = store.getCertificate(alias);
        if (!(key instanceof PrivateKey) || certificate == null) {
            throw new IOException("no key named " + alias + " in " + keystore);
        }
        PublicKey publicKey = certificate.getPublicKey();
        if (!isP256(publicKey)) {
            throw new IOException("the key " + alias + " is not an EC key on the P-256 curve (keytool -keyalg EC"
                    + " -groupname secp256r1)");
        }
        return new KeyPair(publicKey, (PrivateKey) key);
    }

    // No String.join: it came with API 26, and this class is loaded on API 24 too.
    private static final String USAGE = "Signs and checks official Goze packages (packages/README.md).\n"
            + "  sign FOLDER PACKAGE.zip --keystore FILE --alias NAME   sign a package folder into a zip\n"
            + "  key --keystore FILE --alias NAME                       show the public key, to add it to the app\n"
            + "  verify PACKAGE.zip [--key HEX]                         check a package (the app's keys, or this)\n"
            + "The keystore password is asked for in the terminal, without showing it.";

    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            System.err.println("error: " + e.getMessage());
            code = 1;
        }
        System.exit(code);
    }

    private static int run(String[] args) throws IOException, GeneralSecurityException {
        List<String> rest = new ArrayList<>();
        String keystore = null, alias = null, keyHex = null;
        for (int i = 0; i < args.length; i++) {
            boolean option = args[i].startsWith("--") && i + 1 < args.length;
            if (option && args[i].equals("--keystore")) keystore = args[++i];
            else if (option && args[i].equals("--alias")) alias = args[++i];
            else if (option && args[i].equals("--key")) keyHex = args[++i];
            else rest.add(args[i]);
        }
        String command = rest.isEmpty() ? "" : rest.get(0);
        if (command.equals("verify") && rest.size() == 2) {
            List<PublicKey> keys = keyHex != null ? Collections.singletonList(publicKey(keyHex)) : officialKeys();
            Status status = checkZip(new File(rest.get(1)), keys);
            System.out.println(rest.get(1) + ": " + status);
            return status == Status.OFFICIAL ? 0 : 1;
        }
        if ((command.equals("sign") && rest.size() == 3 || command.equals("key") && rest.size() == 1)
                && keystore != null && alias != null) {
            char[] password = password(keystore);
            KeyPair pair;
            try {
                pair = load(new File(keystore), alias, password);
            } finally {
                Arrays.fill(password, '\0');
            }
            System.out.println("key id: " + keyId(pair.getPublic()));
            System.out.println("public key: " + hex(pair.getPublic().getEncoded()));
            if (command.equals("sign")) {
                File zip = new File(rest.get(2));
                signInto(new File(rest.get(1)), zip, pair.getPrivate(), pair.getPublic());
                if (checkZip(zip, Collections.singletonList(pair.getPublic())) != Status.OFFICIAL) {
                    throw new IOException("the signed zip does not check: " + zip);
                }
                System.out.println("signed: " + zip + " (SHA-256 " + hex(sha256(read(zip))) + ")");
            }
            return 0;
        }
        System.err.println(USAGE);
        return 2;
    }

    private static char[] password(String keystore) throws IOException {
        Console console = System.console();
        if (console == null || !isTerminal(console)) {
            throw new IOException("the password is read from a terminal, without showing it: run this in a terminal"
                    + " window (Command Prompt, PowerShell or a Linux/macOS terminal)");
        }
        char[] p = console.readPassword("Password of %s: ", keystore);
        if (p == null) throw new IOException("no password");
        return p;
    }

    /** From Java 22 on there is a console without a terminal too; Console.isTerminal tells them apart. */
    private static boolean isTerminal(Console console) {
        try {
            return (Boolean) Console.class.getMethod("isTerminal").invoke(console);
        } catch (ReflectiveOperationException e) {
            return true; // before Java 22 System.console() is null without a terminal
        }
    }

    private static byte[] read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return readAtMost(in, Long.MAX_VALUE);
        }
    }

    private static byte[] readAtMost(InputStream in, long max) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) {
            if (b.size() + n > max) throw new IOException("file too large");
            b.write(buffer, 0, n);
        }
        return b.toByteArray();
    }

    static byte[] sha256(byte[] b) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(b);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String hex(byte[] b) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] s = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            s[2 * i] = digits[(b[i] >> 4) & 15];
            s[2 * i + 1] = digits[b[i] & 15];
        }
        return new String(s);
    }

    static byte[] unhex(String s) {
        if (s.length() % 2 != 0 || !isHex(s)) throw new IllegalArgumentException("not hex: " + s);
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    /** Lower-case hex digits only. */
    private static boolean isHex(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c < '0' || c > '9') && (c < 'a' || c > 'f')) return false;
        }
        return true;
    }
}
