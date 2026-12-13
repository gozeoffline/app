package core.goze;

import android.content.Context;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Information read from the header of a model file. The model is not loaded into memory. */
final class ModelInfo {
    private static final Locale TR = new Locale("tr", "TR");
    // cached per file: the translation and chat models are read in turn
    private static final Map<File, Long> stamps = new HashMap<>();
    private static final Map<File, ModelInfo> cache = new HashMap<>();

    private final Map<String, String> fields = new HashMap<>();
    final long bytes;

    private ModelInfo(String raw, long bytes) {
        this.bytes = bytes;
        for (String line : raw.split("\n")) {
            int e = line.indexOf('=');
            if (e > 0) fields.put(line.substring(0, e), line.substring(e + 1));
        }
    }

    /** null if the header cannot be read. The result is kept until the file changes. */
    static synchronized ModelInfo read(File file) {
        if (!file.exists()) return null;
        long d = file.lastModified() * 31 + file.length();
        Long old = stamps.get(file);
        if (old != null && old == d) return cache.get(file);
        String raw = LlamaEngine.readHeader(file);
        ModelInfo b = raw.isEmpty() ? null : new ModelInfo(raw, file.length());
        stamps.put(file, d);
        cache.put(file, b);
        return b;
    }

    String get(String key) {
        String v = fields.get(key);
        return v == null ? "" : v;
    }

    long number(String key) {
        try {
            return Long.parseLong(get(key));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Name of the quantization for llama.cpp's file type number. */
    String quantization() {
        switch ((int) number("file_type")) {
            case 0: return "F32";
            case 1: return "F16";
            case 2: return "Q4_0";
            case 3: return "Q4_1";
            case 7: return "Q8_0";
            case 8: return "Q5_0";
            case 9: return "Q5_1";
            case 10: return "Q2_K";
            case 11: return "Q3_K_S";
            case 12: return "Q3_K_M";
            case 13: return "Q3_K_L";
            case 14: return "Q4_K_S";
            case 15: return "Q4_K_M";
            case 16: return "Q5_K_S";
            case 17: return "Q5_K_M";
            case 18: return "Q6_K";
            case 30: return "IQ4_XS";
            case 32: return "BF16";
            default: return get("file_type").isEmpty() ? "" : "type " + get("file_type");
        }
    }

    /** File name as published, for example "Hy-MT3-1.8B-Q4_K_M.gguf". */
    String originalName() {
        StringBuilder s;
        if (get("base").isEmpty() && !get("name").isEmpty()) {
            // for example Gemma: no base name, the name is "gemma-4-E2B-it"; the size label (4.6B) is misleading and
            // left out
            s = new StringBuilder(get("name"));
        } else {
            s = new StringBuilder(get("base").isEmpty() ? "model" : get("base"));
            if (!get("size").isEmpty()) s.append('-').append(get("size"));
        }
        if (!quantization().isEmpty() && !quantization().startsWith("type ")) s.append('-').append(quantization());
        return s.append(".gguf").toString().replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /** The technical section on the screen. */
    String technical(Context c, int context, int threads) {
        Locale l = Locale.getDefault();
        long parameters = number("parameters");
        StringBuilder s = new StringBuilder();
        s.append(c.getString(R.string.model_detail_file, originalName(), String.format(l, "%,d", bytes / 1000000)))
                .append('\n');
        s.append(c.getString(R.string.model_detail_name, get("name")));
        if (!get("architecture").isEmpty()) s.append(" · ").append(c.getString(R.string.model_detail_architecture,
                get("architecture")));
        s.append('\n');
        if (parameters > 0) {
            s.append(c.getString(R.string.model_detail_parameters, String.format(l, "%.2f", parameters / 1e9),
                    quantization(),
                    String.format(l, "%.1f", bytes * 8.0 / parameters))).append('\n');
        }
        s.append(c.getString(R.string.model_detail_layers, get("layers"), get("embedding"), get("heads"),
                get("heads_kv")))
                .append('\n');
        s.append(c.getString(R.string.model_detail_vocabulary, String.format(l, "%,d", number("vocabulary"))))
                .append('\n');
        s.append(c.getString(R.string.model_detail_context, String.format(l, "%,d", context), String.format(l, "%,d",
                number("context")))).append('\n');
        s.append(c.getString(R.string.model_detail_engine, threads));
        return s.toString();
    }
}
