package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Debug builds only: measures speed, memory and quality. Started from a computer:
 * <pre>adb shell am start -n core.goze/.BenchmarkActivity --es label NAME --ez greedy true --ei context 2048</pre>
 *
 * Input: files/benchmark_input.txt, each line "TargetLanguage<TAB>text[<TAB>SourceLanguage]". Output: files/benchmark_LABEL.tsv;
 * files/benchmark_LABEL.done is created at the end. Optional: --es model FILE and --es input FILE (under files/).
 */
public class BenchmarkActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        final TextView text = new TextView(this);
        text.setPadding(48, 48, 48, 48);
        text.setText("Measuring…");
        setContentView(text);

        final String label = getIntent().getStringExtra("label") == null
                ? "benchmark" : getIntent().getStringExtra("label");
        final boolean greedy = getIntent().getBooleanExtra("greedy", false);
        final int context = getIntent().getIntExtra("context", LlamaEngine.DEFAULT_CONTEXT);
        final int threads = getIntent().getIntExtra("threads", 0);
        final File directory = getFilesDir();

        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result = getIntent().getBooleanExtra("chat", false)
                        ? measureChat(directory, label, context, threads, getIntent().getIntExtra("batch", 0),
                                getIntent().getIntExtra("max", 1024), getIntent().getStringExtra("system"),
                                getIntent().getStringExtra("model"), getIntent().getStringExtra("input"),
                                getIntent().getStringExtra("cards"), getIntent().getStringExtra("tag"))
                        : measure(directory, label, greedy, context, threads, getIntent().getStringExtra("model"),
                                getIntent().getStringExtra("input"));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        text.setText(result);
                    }
                });
            }
        }, "goze-benchmark").start();
    }

    /** model: a file under files/ (default: the translation model); input: default benchmark_input.txt. */
    private static String measure(File directory, String label, boolean greedy, int context, int threads,
                                  String modelName, String input) {
        File outputFile = new File(directory, "benchmark_" + label + ".tsv");
        LlamaEngine engine = new LlamaEngine(new File(directory, modelName != null ? modelName : ShareProvider.MODEL),
                context, threads);
        try (PrintWriter output = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(outputFile), "UTF-8"))) {
            List<String[]> lines = readInput(new File(directory, input != null ? input : "benchmark_input.txt"));

            long t0 = SystemClock.elapsedRealtime();
            engine.loadIfNeeded();
            long loading = SystemClock.elapsedRealtime() - t0;
            output.printf(Locale.ROOT,
                    "#\tlabel=%s\tgreedy=%b\tcontext=%d\tthreads=%d\tload_ms=%d\tpss_kb_loaded=%d\tcpu=%s%n",
                    label, greedy, context, threads, loading, Debug.getPss(), LlamaEngine.cpuInfo());
            output.println("no\tlanguage\tfirst_part_ms\ttotal_ms\tparts\tparts_per_s\tinput\ttranslation");

            int no = 0;
            long maxPss = 0;
            for (String[] s : lines) {
                no++;
                final StringBuilder translation = new StringBuilder();
                final long[] first = {0};
                final int[] part = {0};
                final long start = SystemClock.elapsedRealtime();
                String error = "";
                try {
                    engine.translate(s[1], s.length > 2 ? s[2] : null, s[0], !greedy, new TranslationEngine.Output() {
                        @Override
                        public boolean part(String p) {
                            if (!p.isEmpty() && first[0] == 0) first[0] = SystemClock.elapsedRealtime();
                            if (first[0] != 0) part[0]++;
                            translation.append(p);
                            return true;
                        }
                    });
                } catch (RuntimeException e) {
                    error = "ERROR: " + e.getMessage();
                }
                long last = SystemClock.elapsedRealtime();
                long firstMs = first[0] == 0 ? -1 : first[0] - start;
                double speed = first[0] == 0 || last == first[0] ? 0 : part[0] * 1000.0 / (last - first[0]);
                output.printf(Locale.ROOT, "%d\t%s\t%d\t%d\t%d\t%.1f\t%s\t%s%n", no, s[0], firstMs, last - start,
                        part[0], speed, single(s[1]), error.isEmpty() ? single(translation.toString()) : error);
                output.flush();
                maxPss = Math.max(maxPss, Debug.getPss());
            }
            output.printf(Locale.ROOT, "#\tpss_kb_max=%d%n", maxPss);
        } catch (Exception e) {
            return "Benchmark failed: " + e;
        } finally {
            engine.close();
            try {
                new File(directory, "benchmark_" + label + ".done").createNewFile();
            } catch (Exception ignored) {
                // the computer can also look at the .tsv
            }
        }
        return "Benchmark done: " + outputFile.getName();
    }

    /**
     * Benchmark of the chat (Goze Ask): each line of files/chat_input.txt is a question in the same conversation; an
     * "@again" line regenerates the last answer. If the cache works, the first part stays fast in later turns.
     * model: a file under files/ (default: the chat model); input: the file with the questions (default:
     * chat_input.txt); batch: threads for prompt processing (0: same as generation); max: token limit of an answer;
     * system: file with the instructions. An "@check" line asks the card check of Ask after the last answer, as Ask
     * does (cards: file under files/ with "cards/tr_burns.md&lt;TAB&gt;Yanık&lt;TAB&gt;Burns" lines, the English title
     * optional; tag: their language); the row is
     * "cN" after turn N, its answer column "card =&gt; yes|no | reply".
     */
    private static String measureChat(File directory, String label, int context, int threads, int batchThreads, int max,
                                    String systemFile, String modelName, String input, String cardsFile, String tag) {
        File outputFile = new File(directory, "benchmark_" + label + ".tsv");
        LlamaEngine engine = new LlamaEngine(new File(directory, modelName != null ? modelName : ChatService.MODEL),
                context, threads, batchThreads);
        try (PrintWriter output = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(outputFile), "UTF-8"));
             BufferedReader r = new BufferedReader(new InputStreamReader(
                     new FileInputStream(new File(directory, input != null ? input : "chat_input.txt")), "UTF-8"))) {
            long t0 = SystemClock.elapsedRealtime();
            engine.loadIfNeeded();
            output.printf(Locale.ROOT,
                    "#\tlabel=%s\tcontext=%d\tthreads=%d\tbatch=%d\tmax=%d\tload_ms=%d\tpss_kb_loaded=%d%n",
                    label, context, threads, batchThreads, max, SystemClock.elapsedRealtime() - t0, Debug.getPss());
            output.println("turn\tfirst_part_ms\ttotal_ms\tparts\tparts_per_s\ttruncated\tquestion\tanswer");
            List<String> roles = new ArrayList<>();
            List<String> content = new ArrayList<>();
            roles.add("system");
            content.add(systemFile != null ? readText(new File(directory, systemFile))
                    : "You are Goze Ask, a helpful assistant that runs fully offline on the user's phone."
                    + " Always answer in the language of the user's last message. Be clear and concise.");
            core.goze.ask.BenchmarkCards cards = cardsFile == null ? null
                    : new core.goze.ask.BenchmarkCards(new File(directory, cardsFile), tag == null ? "en" : tag);
            String line;
            int kind = 0;
            long maxPss = 0;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.equals("@check")) {
                    if (cards != null && roles.size() > 1) check(engine, cards, roles, content, max, kind, output);
                    continue;
                }
                // The warm-up of Ask: process the instructions with an empty question and stop at the first part
                if (line.equals("@warmup")) {
                    long b0 = SystemClock.elapsedRealtime();
                    roles.add("user");
                    content.add("");
                    try {
                        engine.chat(roles.toArray(new String[0]), content.toArray(new String[0]), 1,
                                new TranslationEngine.Output() {
                                    @Override
                                    public boolean part(String p) {
                                        return true;
                                    }
                                });
                    } catch (RuntimeException ignored) {
                        // only the time matters here
                    }
                    roles.remove(roles.size() - 1);
                    content.remove(content.size() - 1);
                    output.printf(Locale.ROOT, "#\twarmup_ms=%d%n", SystemClock.elapsedRealtime() - b0);
                    continue;
                }
                if (line.equals("@new")) { // new chat: only the system message stays
                    while (roles.size() > 1) {
                        roles.remove(roles.size() - 1);
                        content.remove(content.size() - 1);
                    }
                    continue;
                }
                kind++;
                if (line.equals("@again")) {
                    roles.remove(roles.size() - 1);
                    line = content.remove(content.size() - 1).isEmpty() ? "" : "@again";
                } else {
                    roles.add("user");
                    content.add(line);
                }
                final StringBuilder answer = new StringBuilder();
                final long[] first = {0};
                final int[] part = {0};
                final long start = SystemClock.elapsedRealtime();
                boolean truncated = false;
                try {
                    truncated = engine.chat(roles.toArray(new String[0]), content.toArray(new String[0]), max,
                            new TranslationEngine.Output() {
                                @Override
                                public boolean part(String p) {
                                    if (!p.isEmpty() && first[0] == 0) first[0] = SystemClock.elapsedRealtime();
                                    if (first[0] != 0) part[0]++;
                                    answer.append(p);
                                    return true;
                                }
                            });
                } catch (RuntimeException e) {
                    answer.append("ERROR: ").append(e.getMessage());
                }
                long last = SystemClock.elapsedRealtime();
                double speed = first[0] == 0 || last == first[0] ? 0 : part[0] * 1000.0 / (last - first[0]);
                output.printf(Locale.ROOT, "%d\t%d\t%d\t%d\t%.1f\t%b\t%s\t%s%n", kind,
                        first[0] == 0 ? -1 : first[0] - start, last - start, part[0], speed, truncated, single(line),
                        single(answer.toString()));
                output.flush();
                roles.add("assistant");
                content.add(answer.toString().trim());
                maxPss = Math.max(maxPss, Debug.getPss());
            }
            output.printf(Locale.ROOT, "#\tpss_kb_max=%d%n", maxPss);
        } catch (Exception e) {
            return "Benchmark failed: " + e;
        } finally {
            engine.close();
            try {
                new File(directory, "benchmark_" + label + ".done").createNewFile();
            } catch (Exception ignored) {
                // the computer can also look at the .tsv
            }
        }
        return "Benchmark done: " + outputFile.getName();
    }

    /**
     * The card check of Ask (ChatActivity.check): if the last answer names a card, one more user turn asks whether it
     * fits; generation stops at the first word of the reply. If it names none, the turn before asks which card fits
     * (ChatActivity.pick, row "pN": "card | reply"); generation stops at the end of the first line, and a card it names
     * is added to the answer and checked. The turns are then removed and the answer kept as Ask saves it, so the next
     * question shows what they leave in the cache.
     */
    private static void check(LlamaEngine engine, core.goze.ask.BenchmarkCards cards, List<String> roles,
                              List<String> content, int max, int turn, PrintWriter output) {
        String answer = content.get(content.size() - 1);
        String pick = cards.pickQuestion(answer);
        if (pick != null) {
            StringBuilder reply = new StringBuilder();
            long[] t = askAfter(engine, roles, content, pick, max, reply, new Enough() {
                @Override
                public boolean of(String r) {
                    return core.goze.ask.BenchmarkCards.firstLine(r, false) != null;
                }
            });
            String picked = cards.withPicked(answer, core.goze.ask.BenchmarkCards.firstLine(reply.toString(), true));
            output.printf(Locale.ROOT, "p%d\t%d\t%d\t%d\t0.0\tfalse\t%s\t%s | %s%n", turn, t[0], t[1], t[2],
                    single(pick), picked == null ? "none" : cards.cardName(picked), single(reply.toString()));
            output.flush();
            if (picked == null) return;
            answer = picked;
            content.set(content.size() - 1, answer);
        }
        String question = cards.checkQuestion(answer);
        if (question == null) {
            output.printf(Locale.ROOT, "c%d\t-1\t0\t0\t0.0\tfalse\t-\tnone%n", turn);
            output.flush();
            return;
        }
        StringBuilder reply = new StringBuilder();
        long[] t = askAfter(engine, roles, content, question, max, reply, new Enough() {
            @Override
            public boolean of(String r) {
                return core.goze.ask.BenchmarkCards.confirmed(r, false) != null;
            }
        });
        boolean yes = Boolean.TRUE.equals(core.goze.ask.BenchmarkCards.confirmed(reply.toString(), true));
        content.set(content.size() - 1, cards.saved(answer, yes));
        output.printf(Locale.ROOT, "c%d\t%d\t%d\t%d\t0.0\tfalse\t%s\t%s => %s | %s%n", turn, t[0], t[1], t[2],
                single(question), cards.cardName(answer), yes ? "yes" : "no", single(reply.toString()));
        output.flush();
    }

    /** Says when a reply to a question of the app is long enough to read. */
    private interface Enough {
        boolean of(String reply);
    }

    /**
     * Asks one more user question after the last answer, as Ask does, until the reply is enough; the question is then
     * removed again. Returns the time to the first part and in all (ms, -1: no part) and the number of parts.
     */
    private static long[] askAfter(LlamaEngine engine, List<String> roles, List<String> content, String question,
                                   int max, final StringBuilder reply, final Enough enough) {
        roles.add("user");
        content.add(question);
        final long[] first = {0};
        final int[] parts = {0};
        long start = SystemClock.elapsedRealtime();
        try {
            engine.chat(roles.toArray(new String[0]), content.toArray(new String[0]), max,
                    new TranslationEngine.Output() {
                        @Override
                        public boolean part(String p) {
                            if (!p.isEmpty() && first[0] == 0) first[0] = SystemClock.elapsedRealtime();
                            if (first[0] != 0) parts[0]++;
                            reply.append(p);
                            return !enough.of(reply.toString());
                        }
                    });
        } catch (RuntimeException e) {
            reply.append(" ERROR: ").append(e.getMessage());
        }
        long last = SystemClock.elapsedRealtime();
        roles.remove(roles.size() - 1);
        content.remove(content.size() - 1);
        return new long[]{first[0] == 0 ? -1 : first[0] - start, last - start, parts[0]};
    }

    private static List<String[]> readInput(File file) throws Exception {
        List<String[]> list = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] columns = line.split("\t");
                if (line.startsWith("#") || columns.length < 2) continue;
                list.add(columns);
            }
        }
        return list;
    }

    /** Puts the text on one line for TSV. */
    private static String single(String s) {
        return s.replace("\t", " ").replace("\r", " ").replace("\n", " / ").trim();
    }

    private static String readText(File f) throws java.io.IOException {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream g = new FileInputStream(f)) {
            int n = 0;
            while (n < b.length) {
                int k = g.read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
        }
        return new String(b, "UTF-8").trim();
    }
}
