package core.goze.ask;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Debug builds only: imports the packages files/check/*.zip, writes the result to files/check/result.txt and removes
 * what it added (the selected package does not change). Also compares the instructions of the built-in package with the
 * prompt saved in old_prompt.txt. Public keys in files/check/keys.txt (hex, one per line) count as official here
 * besides the app's, so that signed packages can be tried with a test key.
 * <pre>adb shell am start -n core.goze/core.goze.ask.PackageCheckActivity</pre>
 */
public class PackageCheckActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        File directory = new File(getFilesDir(), "check");
        StringBuilder s = new StringBuilder();
        String previous = PackageStore.selected(this).id;
        try {
            AskPackage g = PackageStore.builtIn(this);
            s.append("built_in ").append(g.id).append(" suggestions=").append(g.suggestions.size())
                    .append(" cards=").append(g.cards.size()).append('\n');
            File old = new File(directory, "old_prompt.txt");
            if (old.isFile()) {
                String e;
                try (InputStream in = new FileInputStream(old)) {
                    e = AskPackage.read(in, 1 << 20);
                }
                String on = "You are " + getString(core.goze.R.string.app_name_ask)
                        + ", a helpful assistant that runs fully offline on the user's phone."
                        + " Always answer in the language of the user's last message." + g.instructionsSuffix()
                        + " The app (not you)";
                s.append("prompt_same=").append(e.startsWith(on)).append('\n');
            }
            List<PublicKey> keys = new ArrayList<>(PackageSignature.officialKeys());
            File keyFile = new File(directory, "keys.txt");
            if (keyFile.isFile()) {
                try (InputStream in = new FileInputStream(keyFile)) {
                    for (String line : AskPackage.read(in, 1 << 16).split("\n")) {
                        if (!line.trim().isEmpty()) keys.add(PackageSignature.publicKey(line.trim()));
                    }
                }
                s.append("test_keys=").append(keys.size() - PackageSignature.officialKeys().size()).append('\n');
            }
            File[] zips = directory.listFiles();
            if (zips != null) {
                Arrays.sort(zips);
                for (File z : zips) {
                    if (!z.getName().endsWith(".zip")) continue;
                    s.append(z.getName()).append(": ");
                    try (InputStream in = new FileInputStream(z)) {
                        AskPackage p = PackageStore.importFrom(this, in, keys);
                        s.append("ADDED ").append(p.id).append(" official=").append(p.official)
                                .append(" origin=").append(p.origin(this)).append(" cards=").append(p.cards.size());
                        if (!p.cards.isEmpty()) {
                            String m = p.cardText(this, p.cards.get(0));
                            s.append(" first_card_length=").append(m.length());
                        }
                        s.append(" listed=").append(PackageStore.find(this, p.id, keys) != null);
                        PackageStore.remove(this, p.id);
                        s.append(" removed=").append(PackageStore.find(this, p.id, keys) == null);
                    } catch (AskPackage.PackageException h) {
                        s.append("REJECTED ").append(h.getMessage());
                    }
                    s.append('\n');
                }
            }
            String[] leftover = new File(getFilesDir(), core.goze.StoredNames.PACKAGES_FOLDER).list();
            s.append("remaining_packages=").append(leftover == null ? 0 : leftover.length).append('\n');
            s.append("selection_unchanged=").append(previous.equals(PackageStore.selected(this).id)).append('\n');
        } catch (Throwable t) {
            s.append("ERROR ").append(Log.getStackTraceString(t));
        }
        try (FileOutputStream o = new FileOutputStream(new File(directory, "result.txt"))) {
            o.write(s.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // also in logcat
        }
        Log.i("PackageCheck", s.toString());
        finish();
    }
}
