package core.goze.ask;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Official packages: what is signed, what breaks a signature, and the tool that signs packages on a computer. */
public class PackageSignatureTest {
    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    private static KeyPair pair(String curve) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec(curve));
        return g.generateKeyPair();
    }

    private static KeyPair pair() throws Exception {
        return pair("secp256r1");
    }

    private static List<PublicKey> keys(KeyPair... pairs) {
        List<PublicKey> l = new ArrayList<>();
        for (KeyPair p : pairs) l.add(p.getPublic());
        return l;
    }

    private static void write(File f, String text) throws IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("cannot make " + parent);
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return AskPackage.read(in, 1 << 20);
        }
    }

    /** A package folder with a manifest and two cards. */
    private File folder(String name) throws IOException {
        File d = temporary.newFolder(name);
        write(new File(d, "manifest.json"), "{\"schema\": 1, \"id\": \"core.goze.test\"}");
        write(new File(d, "cards/first.md"), "# First\n");
        write(new File(d, "cards/second.md"), "# Second\n");
        return d;
    }

    /** Signs the folder in place: what the app finds after it unpacks a signed zip. */
    private static void sign(File d, KeyPair k) throws Exception {
        String text = PackageSignature.sign(PackageSignature.digests(d), k.getPrivate(), k.getPublic());
        write(new File(d, PackageSignature.FILE), text);
    }

    private static PackageSignature.Status check(File d, List<PublicKey> keys) throws IOException {
        return PackageSignature.check(d, keys);
    }

    @Test
    public void whatIsSigned() throws Exception {
        File d = temporary.newFolder("p");
        write(new File(d, "manifest.json"), "{}");
        write(new File(d, "cards/a.md"), "");
        write(new File(d, PackageSignature.FILE), "left out");
        assertEquals("Goze package signature 1\n"
                        + "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855  cards/a.md\n"
                        + "44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a  manifest.json\n",
                new String(PackageSignature.signedBytes(PackageSignature.digests(d)), StandardCharsets.UTF_8));
    }

    @Test
    public void signedUnsignedAndOtherKeys() throws Exception {
        KeyPair k = pair();
        File d = folder("p");
        assertEquals(PackageSignature.Status.UNSIGNED, check(d, keys(k)));
        sign(d, k);
        assertEquals(PackageSignature.Status.OFFICIAL, check(d, keys(pair(), k)));
        assertEquals(PackageSignature.Status.UNKNOWN_KEY, check(d, keys(pair())));
        assertEquals(PackageSignature.Status.UNKNOWN_KEY, check(d, Collections.<PublicKey>emptyList()));
    }

    @Test
    public void anyChangeBreaksIt() throws Exception {
        KeyPair k = pair();
        for (String change : new String[]{"changed", "added", "removed", "renamed", "moved", "manifest"}) {
            File d = folder(change);
            sign(d, k);
            File second = new File(d, "cards/second.md");
            switch (change) {
                case "changed":
                    write(new File(d, "cards/first.md"), "# First!\n");
                    break;
                case "added":
                    write(new File(d, "cards/third.md"), "# Third\n");
                    break;
                case "removed":
                    assertTrue(second.delete());
                    break;
                case "renamed":
                    assertTrue(second.renameTo(new File(d, "cards/other.md")));
                    break;
                case "moved":
                    assertTrue(second.renameTo(new File(d, "second.md")));
                    break;
                default:
                    write(new File(d, "manifest.json"), "{\"schema\": 1, \"id\": \"core.goze.other\"}");
            }
            assertEquals(change, PackageSignature.Status.INVALID, check(d, keys(k)));
        }
    }

    @Test
    public void signatureOfAnotherPackage() throws Exception {
        KeyPair k = pair();
        File a = folder("a");
        File b = folder("b");
        write(new File(b, "cards/first.md"), "# Something else\n");
        sign(a, k);
        write(new File(b, PackageSignature.FILE), read(new File(a, PackageSignature.FILE)));
        assertEquals(PackageSignature.Status.INVALID, check(b, keys(k)));
    }

    @Test
    public void brokenSignatureFile() throws Exception {
        KeyPair k = pair();
        File d = folder("p");
        sign(d, k);
        File f = new File(d, PackageSignature.FILE);
        String good = read(f);
        String[] line = good.split("\n");
        StringBuilder tooLong = new StringBuilder(good);
        while (tooLong.length() <= 1024) tooLong.append(' ');
        String[] broken = {
                "",
                "Goze package signature 2\n" + line[1] + "\n" + line[2] + "\n",
                line[0] + "\n" + line[2] + "\n" + line[1] + "\n",
                good + "one line more\n",
                good.replace("signature ", "signature  "),
                line[0] + "\n" + line[1] + "\n" + line[2].substring(0, line[2].length() - 1) + "\n",
                line[0] + "\n" + line[1] + "\nsignature " + line[2].substring(10).toUpperCase() + "\n",
                line[0] + "\n" + line[1] + "\nsignature 3006020101020101\n", // well-formed DER, wrong values
                tooLong.toString(),
        };
        for (String b : broken) {
            write(f, b);
            assertEquals(b, PackageSignature.Status.INVALID, check(d, keys(k)));
        }
        write(f, good.replace("\n", "\r\n"));
        assertEquals(PackageSignature.Status.OFFICIAL, check(d, keys(k)));
        write(f, good.substring(0, good.length() - 1));
        assertEquals(PackageSignature.Status.OFFICIAL, check(d, keys(k)));
    }

    @Test
    public void publicKeysAndIds() throws Exception {
        KeyPair k = pair();
        String hex = PackageSignature.hex(k.getPublic().getEncoded());
        assertEquals(k.getPublic(), PackageSignature.publicKey(hex));
        assertEquals(182, hex.length()); // SubjectPublicKeyInfo of an uncompressed P-256 point
        assertEquals(PackageSignature.hex(PackageSignature.sha256(k.getPublic().getEncoded())).substring(0, 16),
                PackageSignature.keyId(k.getPublic()));
        for (String wrong : new String[]{PackageSignature.hex(pair("secp384r1").getPublic().getEncoded()), "00",
                hex.substring(1), "zz"}) {
            try {
                PackageSignature.publicKey(wrong);
                fail(wrong);
            } catch (IllegalArgumentException expected) {
                // only P-256 keys in hex
            }
        }
        Set<String> ids = new HashSet<>();
        for (PublicKey p : PackageSignature.officialKeys()) assertTrue(ids.add(PackageSignature.keyId(p)));
        // The key of the official packages; changing it makes every official package unusable.
        assertTrue(ids.contains("2398ef8c32a38b31"));
    }

    @Test
    public void toolSignsAZip() throws Exception {
        KeyPair k = pair();
        File d = folder("p");
        write(new File(d, PackageSignature.FILE), "an old signature");
        File zip = new File(temporary.getRoot(), "p.zip");
        PackageSignature.signInto(d, zip, k.getPrivate(), k.getPublic());
        assertEquals("an old signature", read(new File(d, PackageSignature.FILE)));
        List<String> names = new ArrayList<>();
        File unpacked = temporary.newFolder("unpacked");
        ByteArrayOutputStream wrapped = new ByteArrayOutputStream();
        ByteArrayOutputStream extended = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip));
             ZipOutputStream w = new ZipOutputStream(wrapped);
             ZipOutputStream x = new ZipOutputStream(extended)) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                names.add(e.getName());
                String text = AskPackage.read(in, 1 << 20);
                write(new File(unpacked, e.getName()), text);
                w.putNextEntry(new ZipEntry("p/" + e.getName())); // as Windows compresses a folder
                w.write(text.getBytes(StandardCharsets.UTF_8));
                x.putNextEntry(new ZipEntry(e.getName()));
                x.write(text.getBytes(StandardCharsets.UTF_8));
            }
            x.putNextEntry(new ZipEntry("cards/third.md"));
            x.write("# Added later\n".getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(Arrays.asList("cards/first.md", "cards/second.md", "manifest.json", "signature.txt"), names);
        assertEquals(PackageSignature.Status.OFFICIAL, PackageSignature.checkZip(zip, keys(k)));
        assertEquals(PackageSignature.Status.OFFICIAL, check(unpacked, keys(k)));
        File w = new File(temporary.getRoot(), "wrapped.zip");
        File x = new File(temporary.getRoot(), "extended.zip");
        try (FileOutputStream o = new FileOutputStream(w)) {
            o.write(wrapped.toByteArray());
        }
        try (FileOutputStream o = new FileOutputStream(x)) {
            o.write(extended.toByteArray());
        }
        assertEquals(PackageSignature.Status.OFFICIAL, PackageSignature.checkZip(w, keys(k)));
        assertEquals(PackageSignature.Status.INVALID, PackageSignature.checkZip(x, keys(k)));
    }

    @Test
    public void toolSignsOnlyPackages() throws Exception {
        KeyPair k = pair();
        File d = folder("p");
        write(new File(d, "notes.txt"), "not part of a package");
        File noManifest = temporary.newFolder("no-manifest");
        write(new File(noManifest, "cards/a.md"), "# A\n");
        for (File f : new File[]{d, noManifest}) {
            try {
                PackageSignature.signInto(f, new File(temporary.getRoot(), "out.zip"), k.getPrivate(), k.getPublic());
                fail(f.getName());
            } catch (IOException expected) {
                // nothing the app would refuse is signed
            }
        }
        try {
            PackageSignature.sign(PackageSignature.digests(folder("q")), k.getPrivate(), pair().getPublic());
            fail("a private key with another public key");
        } catch (java.security.GeneralSecurityException expected) {
            // the signature would not check
        }
    }

    /** The tool reads keys from a keystore as keytool makes it; here one made for this test and thrown away. */
    @Test
    public void keytoolKeystore() throws Exception {
        boolean windows = System.getProperty("os.name", "").startsWith("Windows");
        File keytool = new File(System.getProperty("java.home"), "bin/keytool" + (windows ? ".exe" : ""));
        assumeTrue("no keytool in " + keytool, keytool.isFile());
        String typed = "test-only";
        File ec = new File(temporary.getRoot(), "ec.p12");
        File rsa = new File(temporary.getRoot(), "rsa.p12");
        keytool(keytool, ec, typed, "-keyalg", "EC", "-groupname", "secp256r1");
        keytool(keytool, rsa, typed, "-keyalg", "RSA", "-keysize", "2048");
        KeyPair k = PackageSignature.load(ec, "packages", typed.toCharArray());
        File d = folder("p");
        sign(d, k);
        assertEquals(PackageSignature.Status.OFFICIAL, check(d, keys(k)));
        String[][] wrong = {{"ec", "other", typed}, {"ec", "packages", "not-it"}, {"rsa", "packages", typed}};
        for (String[] w : wrong) {
            try {
                PackageSignature.load(w[0].equals("ec") ? ec : rsa, w[1], w[2].toCharArray());
                fail(Arrays.toString(w));
            } catch (IOException expected) {
                // another alias, another password, not a P-256 key
            }
        }
    }

    private static void keytool(File keytool, File store, String typed, String... algorithm) throws Exception {
        List<String> command = new ArrayList<>(Arrays.asList(keytool.getPath(), "-genkeypair", "-keystore",
                store.getPath(), "-storetype", "PKCS12", "-storepass", typed, "-alias", "packages", "-dname", "CN=Test",
                "-validity", "2"));
        command.addAll(Arrays.asList(algorithm));
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = AskPackage.read(p.getInputStream(), 1 << 20);
        assertEquals(output, 0, p.waitFor());
    }
}
