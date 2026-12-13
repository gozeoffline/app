package core.goze;

/** The real model (llama.cpp) is behind this interface. */
public interface TranslationEngine {
    interface Output {
        /** generation stops if this returns false */
        boolean part(String text);
    }

    boolean isReady();

    /** alternative: random sampling (different every time); false: always the same, most likely translation. */
    void translate(String text, String targetLanguage, boolean alternative, Output output);
}
