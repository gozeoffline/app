package core.goze.ask;

import core.goze.ask.AskPackage.PackageException;

import android.content.Context;
import android.content.SharedPreferences;

import core.goze.StoredNames;
import core.goze.R;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.PublicKey;
import java.text.Collator;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Where Ask packages are stored and which one is selected. The built-in package is in assets/packages/emergency; those
 * added from outside are in {@link StoredNames#PACKAGES_FOLDER}/{id}. No network: a package is read from a file the
 * user picked (downloaded, received through Quick Share…).
 */
final class PackageStore {
    static final String BUILT_IN = "core.goze.emergency";
    private static final String BUILT_IN_PATH = "packages/emergency";
    private static final long MAX_SIZE = 2L * 1024 * 1024;
    private static final int MAX_FILES = 64;

    private PackageStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(StoredNames.ASK_PREFS, Context.MODE_PRIVATE);
    }

    private static File root(Context c) {
        return new File(c.getFilesDir(), StoredNames.PACKAGES_FOLDER);
    }

    /** The built-in package always exists; if it cannot be read, the app was built incorrectly. */
    static AskPackage builtIn(Context c) {
        try {
            return AskPackage.builtIn(c, BUILT_IN_PATH);
        } catch (PackageException | IOException e) {
            throw new IllegalStateException("built-in package unreadable", e);
        }
    }

    /** The built-in package first, then those added from outside (by name). Broken folders are skipped. */
    static List<AskPackage> all(Context c) {
        List<AskPackage> l = new ArrayList<>();
        l.add(builtIn(c));
        File[] directories = root(c).listFiles();
        List<AskPackage> outside = new ArrayList<>();
        if (directories != null) {
            for (File d : directories) {
                try {
                    outside.add(AskPackage.fromDirectory(c, d));
                } catch (PackageException | IOException ignored) {
                    // a folder left half finished or damaged by hand
                }
            }
        }
        final Collator order = Collator.getInstance(Locale.getDefault());
        Collections.sort(outside, new Comparator<AskPackage>() {
            @Override
            public int compare(AskPackage a, AskPackage b) {
                return order.compare(a.name, b.name);
            }
        });
        l.addAll(outside);
        return l;
    }

    static AskPackage find(Context c, String id) {
        return find(c, id, PackageSignature.officialKeys());
    }

    /** keys: the keys that make a package official; other than the app's only in debug checks. */
    static AskPackage find(Context c, String id, List<PublicKey> keys) {
        if (id == null) return null;
        if (BUILT_IN.equals(id)) return builtIn(c);
        File d = new File(root(c), id);
        if (!AskPackage.ID.matcher(id).matches() || !d.isDirectory()) return null;
        try {
            return AskPackage.fromDirectory(c, d, keys);
        } catch (PackageException | IOException e) {
            return null;
        }
    }

    /** The selected package; the built-in one if it is missing or broken. */
    static AskPackage selected(Context c) {
        AskPackage p = find(c, prefs(c).getString(StoredNames.SELECTED_PACKAGE, BUILT_IN));
        return p != null ? p : builtIn(c);
    }

    static void select(Context c, String id) {
        prefs(c).edit().putString(StoredNames.SELECTED_PACKAGE, id).apply();
    }

    static void remove(Context c, String id) {
        if (BUILT_IN.equals(id) || !AskPackage.ID.matcher(id).matches()) return;
        delete(new File(root(c), id));
        if (id.equals(prefs(c).getString(StoredNames.SELECTED_PACKAGE, BUILT_IN))) select(c, BUILT_IN);
    }

    static AskPackage importFrom(Context c, InputStream input) throws PackageException {
        return importFrom(c, input, PackageSignature.officialKeys());
    }

    /**
     * Adds a package from a zip (or updates a package of the same publisher). The zip contains manifest.json, .md files
     * under "cards/" and, in an official package, signature.txt (all of it may be inside one top folder); other files,
     * paths that leave the folder and anything above 2 MB are rejected, and so is a signature that does not match.
     * keys: the keys that make a package official; other than the app's only in debug checks.
     */
    static AskPackage importFrom(Context c, InputStream input, List<PublicKey> keys) throws PackageException {
        File temporary = new File(c.getCacheDir(), "package-" + System.nanoTime());
        try {
            if (!temporary.mkdirs()) throw new PackageException(c.getString(R.string.package_error_folder));
            String packageRoot = temporary.getCanonicalPath() + File.separator;
            ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input));
            byte[] buffer = new byte[8192];
            long total = 0;
            int count = 0;
            boolean empty = true;
            // Compressing a folder from a file manager puts everything inside one top folder: that folder is skipped.
            String commonParent = null;
            ZipEntry g;
            while ((g = zip.getNextEntry()) != null) {
                empty = false;
                String name = g.getName();
                if (g.isDirectory() || name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) continue;
                String top1 = "";
                String path = name;
                int slash = name.indexOf('/');
                if (!name.equals("manifest.json") && !AskPackage.CARD_FILE.matcher(name).matches() && slash > 0) {
                    top1 = name.substring(0, slash + 1);
                    path = name.substring(slash + 1);
                }
                if (commonParent == null) commonParent = top1;
                boolean suitable = top1.equals(commonParent) && !top1.equals("../") && !top1.equals("./")
                        && (path.equals("manifest.json") || path.equals(PackageSignature.FILE)
                        || AskPackage.CARD_FILE.matcher(path).matches());
                if (!suitable) {
                    throw new PackageException(c.getString(R.string.package_error_file_not_allowed, name));
                }
                if (++count > MAX_FILES) {
                    throw new PackageException(c.getString(R.string.package_error_too_many_files));
                }
                File target = new File(temporary, path);
                if (!target.getCanonicalPath().startsWith(packageRoot)) {
                    throw new PackageException(c.getString(R.string.package_error_path, name));
                }
                File top = target.getParentFile();
                if (top != null && !top.isDirectory() && !top.mkdirs()) {
                    throw new PackageException(c.getString(R.string.package_error_folder));
                }
                try (OutputStream o = new FileOutputStream(target)) {
                    int n;
                    while ((n = zip.read(buffer)) > 0) {
                        total += n;
                        if (total > MAX_SIZE) {
                            throw new PackageException(c.getString(R.string.package_error_too_large));
                        }
                        o.write(buffer, 0, n);
                    }
                }
            }
            if (empty) throw new PackageException(c.getString(R.string.package_error_not_zip));
            if (!new File(temporary, "manifest.json").isFile()) {
                throw new PackageException(c.getString(R.string.package_error_no_manifest));
            }
            AskPackage p = AskPackage.fromDirectory(c, temporary, keys);
            // A folder with this id would never be read: the built-in package answers to it.
            if (BUILT_IN.equals(p.id)) throw new PackageException(c.getString(R.string.package_error_built_in));
            File targetDirectory = new File(root(c), p.id);
            AskPackage old = find(c, p.id, keys);
            if (old != null && !old.publisher.equals(p.publisher)) {
                throw new PackageException(c.getString(R.string.package_error_other_publisher, old.publisher));
            }
            if (!root(c).isDirectory() && !root(c).mkdirs()) {
                throw new PackageException(c.getString(R.string.package_error_folder));
            }
            delete(targetDirectory);
            if (!temporary.renameTo(targetDirectory)) {
                throw new PackageException(c.getString(R.string.package_error_save));
            }
            return AskPackage.fromDirectory(c, targetDirectory, keys);
        } catch (IOException e) {
            throw new PackageException(c.getString(R.string.package_error_read, e.getMessage()));
        } finally {
            delete(temporary);
        }
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File a : children) delete(a);
        // noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
