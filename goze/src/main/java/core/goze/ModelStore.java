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
import java.util.Locale;

final class ModelStore {
    /** Kinds of models, also used in the file list of Wi-Fi sharing. */
    static final String TRANSLATION = "translation";
    static final String CHAT = "chat";

    /** SHA-256 of the files on Hugging Face (9 December 2026): digest, name, repository, kind. */
    private static final String[][] KNOWN = {
            // Translation. Q8_0, not Q4_K_M: 25 instead of 31 wrong of 575 test sentences, 0.47 GB more memory
            // (benchmarks/translation_q8.tsv, 23 December 2026).
            {"03e246991a57d31fe01ac203331e032eabd327ffd0098e570411b811f6119af8", "Hy-MT3-1.8B-Q8_0.gguf",
                    "tencent/Hy-MT3-1.8B-GGUF", TRANSLATION},
            // Chat (Goze Ask). Recommended: Gemma 4 E2B (10 of 11 answers were right in a Turkish test, 9 December
            // 2026).
            {"8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52", "gemma-4-E2B-it-Q4_0.gguf",
                    "ggml-org/gemma-4-E2B-it-GGUF", CHAT},
            // An earlier attempt: made up answers in Turkish.
            {"aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223", "Qwen3.5-2B-Q4_K_M.gguf",
                    "unsloth/Qwen3.5-2B-GGUF", CHAT},
    };

    /** The name if it is a known file, otherwise null. */
    static String knownName(String sha256) {
        String[] b = known(sha256);
        return b != null ? b[1] : null;
    }

    /** The kind of a known file, otherwise null. The destination depends on this, not on what the server says. */
    static String knownKind(String sha256) {
        String[] b = known(sha256);
        return b != null ? b[3] : null;
    }

    /** Whether this is a known model made for something else. An unknown file may be of any kind. */
    static boolean isOtherKind(String sha256, String kind) {
        String known = knownKind(sha256);
        return known != null && !known.equals(kind);
    }

    private static String[] known(String sha256) {
        for (String[] b : KNOWN) if (b[0].equalsIgnoreCase(sha256)) return b;
        return null;
    }

    /** SHA-256 digest of the file (hexadecimal). Takes seconds for a large file; call it in the background. */
    static String digest(File file) throws IOException {
        try (InputStream input = new java.io.FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 20];
            int n;
            while ((n = input.read(buffer)) != -1) digest.update(buffer, 0, n);
            return hex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x & 0xff));
        return s.toString();
    }

    /** Text shown to the user for the result of importing and verifying. */
    static String verificationText(Context c, String sha256) {
        String[] b = known(sha256);
        return (b != null ? c.getString(R.string.model_verified, b[2], b[1]) : c.getString(R.string.model_unknown_file))
                + "\nSHA-256: " + sha256;
    }
    /**
     * Copies the file as .part first and puts it in place if that succeeds. Returns the SHA-256; the caller compares it
     * with the known files. A file without a GGUF header, or a known model of another kind, is refused and the model
     * that is in place stays.
     */
    static String importFrom(Context c, InputStream input, File target, String kind) throws IOException {
        File temporary = new File(target.getPath() + ".part");
        boolean ok = false;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] start = new byte[4];
            new DataInputStream(input).readFully(start);
            if (!"GGUF".equals(new String(start, "US-ASCII"))) {
                throw new IOException(c.getString(R.string.model_not_gguf));
            }
            try (OutputStream output = new FileOutputStream(temporary)) {
                output.write(start);
                digest.update(start);
                byte[] buffer = new byte[65536];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    output.write(buffer, 0, n);
                    digest.update(buffer, 0, n);
                }
            }
            String sha256 = hex(digest.digest());
            if (isOtherKind(sha256, kind)) {
                throw new IOException(c.getString(R.string.model_wrong_kind, knownName(sha256),
                        c.getString(TRANSLATION.equals(knownKind(sha256)) ? R.string.model_translation
                                : R.string.model_chat)));
            }
            if (!temporary.renameTo(target)) throw new IOException(c.getString(R.string.model_save_failed));
            ok = true;
            return sha256;
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            if (!ok) temporary.delete();
        }
    }
}
