package core.goze;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Debug builds only: tries broken model headers (files/check/*.gguf) and broken long lines. The result is written line
 * by line to files/check/broken.txt; if the process crashes, the last line shows where. Runs in its own process.
 * <pre>adb shell am start -n core.goze/.BrokenInputCheckActivity --ei length 64000</pre>
 */
public class BrokenInputCheckActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        File directory = new File(getFilesDir(), "check");
        try (FileOutputStream o = new FileOutputStream(new File(directory, "broken.txt"))) {
            File[] files = directory.listFiles();
            if (files != null) {
                Arrays.sort(files);
                for (File d : files) {
                    if (!d.getName().endsWith(".gguf")) continue;
                    write(o, d.getName() + ": ");
                    ModelInfo b = ModelInfo.read(d);
                    write(o, b == null ? "unreadable\n" : "name=[" + b.get("name") + "] layers=" + b.number("layers")
                            + " tensors=" + b.number("tensors") + " file=[" + b.originalName() + "]\n");
                }
            }
            // Text of chats and cards; Markdown is in another package and not visible from here.
            Method format = Class.forName("core.goze.ask.Markdown")
                    .getDeclaredMethod("format", Context.class, CharSequence.class);
            format.setAccessible(true);
            // The styles of an ordinary text: "kind start-end [part]"
            android.text.Spanned sample = (android.text.Spanned) format.invoke(null, this,
                    "# Earthquake\n- **Drop**, `cover`, hold on\n2 * 3 and ** alone\n```\nblock **x**\n```\nlast <b>word</b>");
            write(o, sample.toString().replace("\n", "|") + "\n");
            for (Object b : sample.getSpans(0, sample.length(), Object.class)) {
                int start = sample.getSpanStart(b);
                int last = sample.getSpanEnd(b);
                write(o, "  " + b.getClass().getSimpleName() + " " + start + "-" + last + " ["
                        + sample.subSequence(start, last) + "]\n");
            }
            int length = getIntent().getIntExtra("length", 32_000);
            for (String part : new String[]{"<a", "<button>", "</button", "*  ", "** ", "`a` ", "- a\n", "# a\n", "\n",
                    "word "}) {
                StringBuilder s = new StringBuilder(part.equals("*  ") ? "* " : "");
                while (s.length() < length) s.append(part.equals("*  ") ? "  " : part);
                write(o, "[" + part.replace("\n", "\\n") + "] ");
                long t = SystemClock.elapsedRealtime();
                CharSequence c = (CharSequence) format.invoke(null, this, s);
                write(o, "format " + (SystemClock.elapsedRealtime() - t) + " ms, ");
                t = SystemClock.elapsedRealtime();
                TextView g = new TextView(this);
                g.setText(c);
                g.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
                write(o, "layout " + (SystemClock.elapsedRealtime() - t) + " ms, " + c.length() + " characters\n");
            }
            write(o, "done\n");
        } catch (Exception e) {
            Log.e("GozeCheck", "broken input", e);
        }
        finish();
    }

    private static void write(FileOutputStream o, String s) throws IOException {
        o.write(s.getBytes(StandardCharsets.UTF_8));
        o.getFD().sync();
    }
}
