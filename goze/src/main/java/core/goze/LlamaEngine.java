package core.goze;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** Real translation with llama.cpp. */
public class LlamaEngine implements TranslationEngine {
    private static final boolean LIBRARY = loadLibrary();

    static final int DEFAULT_CONTEXT = 4096;

    private final File model;
    private final int context;
    private final int threads;
    private final int batchThreads;
    private long handle;
    /** Is the model in memory (read without a lock: the service looks at the memory rule before loading). */
    private volatile boolean isLoaded;
    private long version;

    public LlamaEngine(File model) {
        this(model, DEFAULT_CONTEXT);
    }

    LlamaEngine(File model, int context) {
        this(model, context, 0);
    }

    /** If threads is 0 it is chosen from the number of cores. */
    LlamaEngine(File model, int context, int threads) {
        this(model, context, threads, 0);
    }

    /** batchThreads: threads for prompt processing (prefill); 0 means the same as for generation. */
    LlamaEngine(File model, int context, int threads, int batchThreads) {
        this.model = model;
        this.context = context;
        this.threads = threads;
        this.batchThreads = batchThreads;
    }

    /** The loaded ggml backends and the selected CPU variant (for measurements and debugging). */
    static String cpuInfo() {
        return LIBRARY ? cpuVariant() : "no library";
    }


    private static boolean loadLibrary() {
        try {
            System.loadLibrary("goze");
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false; // for example a device that is not arm64
        }
    }

    @Override
    public boolean isReady() {
        return LIBRARY && model.exists();
    }

    @Override
    public synchronized void translate(String text, String sourceLanguage, String targetLanguage,
                                       boolean alternative, Output output) {
        loadIfNeeded();
        int code = generate(handle, utf8(prompt(text, sourceLanguage, targetLanguage)), new Utf8Output(output),
                alternative);
        if (code == 1) throw new IllegalArgumentException("text too long");
        if (code != 0) throw new IllegalStateException("engine error " + code);
    }

    /**
     * The wording of the model page. With the source language the model confuses fewer words in short sentences; given
     * as "from Spanish into English" it often returned Spanish, French or Arabic text untranslated, given as a sentence
     * before the task it did not (benchmarks/README.md).
     */
    static String prompt(String text, String sourceLanguage, String targetLanguage) {
        return (sourceLanguage == null ? "Translate the following text into "
                : "The following text is in " + sourceLanguage + ". Translate it into ")
                + targetLanguage + ". Note that you should only output the translated result without any"
                + " additional explanation:\n\n" + text;
    }

    /**
     * Generates a chat answer. roles: "system", "user", "assistant"; the last message is the user's. The oldest
     * messages that do not fit the context are skipped. true: the answer was cut at the limit.
     */
    public synchronized boolean chat(String[] roles, String[] contents, int maxAnswer, Output output) {
        loadIfNeeded();
        byte[][] r = new byte[roles.length][];
        byte[][] c = new byte[contents.length][];
        for (int i = 0; i < roles.length; i++) {
            r[i] = utf8(roles[i]);
            c[i] = utf8(contents[i]);
        }
        int code = generateChat(handle, r, c, maxAnswer, new Utf8Output(output));
        if (code == 1) throw new IllegalArgumentException("message too long");
        if (code == 4) return true;
        if (code != 0) throw new IllegalStateException("engine error " + code);
        return false;
    }

    /** Loads the model if it is not in memory (or if the file has changed). */
    synchronized void loadIfNeeded() {
        if (handle == 0 || version != model.lastModified()) {
            close();
            int generating = threads > 0 ? threads : fastCoreCount();
            // Generation is limited by memory speed: the fast cores are enough, and adding slow ones makes it slower
            // (6.5 → 5.3 tokens/s). Prompt processing is limited by arithmetic: all cores (Helio G99, instructions of
            // Ask: 7.0 → 4.3 s).
            int batch = batchThreads > 0 ? batchThreads : (threads > 0 ? generating : allCores());
            handle = load(utf8(model.getPath()), generating, batch, context);
            if (handle == 0) throw new IllegalStateException("model could not be loaded");
            version = model.lastModified();
            isLoaded = true;
        }
    }

    boolean isLoaded() {
        return isLoaded;
    }

    static int allCores() {
        return Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));
    }

    /**
     * The cores outside the slow cluster (the one with the lowest maximum frequency), at most 4. On a Helio G99, 2
     * threads were measured faster than 4: slow cores keep the fast ones waiting.
     */
    static int fastCoreCount() {
        int total = Runtime.getRuntime().availableProcessors();
        long[] frequency = new long[total];
        long lowest = Long.MAX_VALUE;
        for (int i = 0; i < total; i++) {
            frequency[i] = maxFrequency(i);
            if (frequency[i] <= 0) return Math.max(1, Math.min(4, total)); // could not be read
            lowest = Math.min(lowest, frequency[i]);
        }
        int fast = 0;
        for (long f : frequency) if (f > lowest) fast++;
        if (fast == 0) fast = total; // a single cluster
        return Math.max(1, Math.min(4, fast));
    }

    private static long maxFrequency(int core) {
        File f = new File("/sys/devices/system/cpu/cpu" + core + "/cpufreq/cpuinfo_max_freq");
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
            return Long.parseLong(r.readLine().trim());
        } catch (Exception e) {
            return -1;
        }
    }

    public synchronized void close() {
        if (handle != 0) release(handle);
        handle = 0;
        isLoaded = false;
    }

    private static byte[] utf8(String s) {
        try {
            return s.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    /** Turns UTF-8 bytes that arrive in parts into complete characters. */
    static final class Utf8Output {
        private final Output target;
        private final CharsetDecoder decoder = Charset.forName("UTF-8").newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        private final ByteBuffer accumulated = ByteBuffer.allocate(1024);

        Utf8Output(Output target) {
            this.target = target;
        }

        /** Called from native code. */
        boolean accept(byte[] b) {
            accumulated.put(b);
            accumulated.flip();
            CharBuffer c = CharBuffer.allocate(accumulated.remaining());
            decoder.decode(accumulated, c, false);
            accumulated.compact();
            c.flip();
            return target.part(c.toString());
        }
    }

    private static native long load(byte[] path, int threads, int batchThreads, int context);

    private static native String cpuVariant();

    private static native byte[] modelInfo(byte[] path);

    /** Information in the GGUF header ("key=value" lines); empty if it cannot be read. */
    static String readHeader(File file) {
        if (!LIBRARY || !file.exists()) return "";
        byte[] b = modelInfo(utf8(file.getPath()));
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }

    private static native int generate(long handle, byte[] prompt, Utf8Output output, boolean alternative);

    private static native int generateChat(long handle, byte[][] roles, byte[][] contents, int maxAnswer,
                                         Utf8Output output);

    private static native void release(long handle);
}
