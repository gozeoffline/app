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

/** Gives Quick Share / Bluetooth only the app's APK and the models (translation, chat), read-only. */
public class ShareProvider extends ContentProvider {
    static final String APK = "goze.apk";
    static final String MODEL = "model.gguf";

    static Map<String, File> files(Context c) {
        Map<String, File> m = new LinkedHashMap<String, File>();
        ApplicationInfo info = c.getApplicationInfo();
        // In a split installation (from Play) one APK is not enough, so it is not offered.
        if (info.splitSourceDirs == null || info.splitSourceDirs.length == 0) {
            m.put(APK, new File(info.sourceDir));
        }
        File model = new File(c.getFilesDir(), MODEL);
        if (model.exists()) m.put(modelName(c), model);
        File chat = new File(c.getFilesDir(), ChatService.MODEL);
        if (chat.exists()) m.put(chatModelName(c), chat);
        return m;
    }

    /**
     * Name of the chat model when shared (for example gemma-4-E2B-Q4_0.gguf); does not clash with the translation
     * model.
     */
    static String chatModelName(Context c) {
        ModelInfo b = ModelInfo.read(new File(c.getFilesDir(), ChatService.MODEL));
        String name = b == null ? ChatService.MODEL : b.originalName();
        return name.equals(modelName(c)) ? "chat-" + name : name;
    }

    /** Name shown when sharing: the one the model was published under (for example Hy-MT3-1.8B-Q4_K_M.gguf). */
    static String modelName(Context c) {
        ModelInfo b = ModelInfo.read(new File(c.getFilesDir(), MODEL));
        return b == null ? MODEL : b.originalName();
    }

    static Uri address(String name) {
        return Uri.parse("content://core.goze.share/" + name);
    }

    static String kind(String name) {
        return APK.equals(name) ? "application/vnd.android.package-archive" : "application/octet-stream";
    }

    private File find(Uri uri) throws FileNotFoundException {
        File f = files(getContext()).get(uri.getLastPathSegment());
        if (f == null) throw new FileNotFoundException();
        return f;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String s, String[] a, String sortOrder) {
        MatrixCursor c = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        try {
            c.addRow(new Object[]{uri.getLastPathSegment(), find(uri).length()});
        } catch (FileNotFoundException ignored) {
            // empty result
        }
        return c;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("read only");
        return ParcelFileDescriptor.open(find(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return kind(uri.getLastPathSegment());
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
