package core.goze.ask;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Debug builds only: checks that a deleted chat leaves no trace in the database files. Does not touch the user's chats.
 * <pre>adb shell am start -n core.goze/core.goze.ask.DeletionCheckActivity</pre>
 *
 * Result: files/deletion_check.txt
 */
public class DeletionCheckActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        TextView t = new TextView(this);
        setContentView(t);
        StringBuilder s = new StringBuilder();
        try {
            ChatStore store = ChatStore.get(this);
            String mark = "GOZE-CHECK-" + System.nanoTime();
            long id = store.newChat("title " + mark);
            store.addMessage(id, "user", "question " + mark + " a very secret text");
            long answer = store.addMessage(id, "assistant", "answer " + mark + " secret again");
            s.append("added, in the files: ").append(count(mark)).append('\n');
            store.deleteMessage(answer); // the path taken by "Regenerate"
            s.append("answer deleted, in the files: ").append(count("answer " + mark)).append('\n');
            store.deleteChat(id);
            s.append("chat deleted, in the files: ").append(count(mark)).append('\n');
        } catch (Exception e) {
            s.append("ERROR ").append(e);
        }
        t.setText(s);
        try (FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "deletion_check.txt"))) {
            o.write(s.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // also shown on screen
        }
    }

    /** How many times the mark occurs in all files of the database folder. */
    private int count(String mark) throws IOException {
        byte[] wanted = mark.getBytes(StandardCharsets.UTF_8);
        int n = 0;
        File[] files = getDatabasePath("ask.db").getParentFile().listFiles();
        if (files == null) return -1;
        for (File f : files) {
            byte[] b = new byte[(int) f.length()];
            try (FileInputStream g = new FileInputStream(f)) {
                int o = 0;
                while (o < b.length) {
                    int r = g.read(b, o, b.length - o);
                    if (r < 0) break;
                    o += r;
                }
            }
            outer:
            for (int i = 0; i + wanted.length <= b.length; i++) {
                for (int j = 0; j < wanted.length; j++) if (b[i + j] != wanted[j]) continue outer;
                n++;
            }
        }
        return n;
    }
}
