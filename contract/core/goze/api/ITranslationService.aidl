package core.goze.api;

import core.goze.api.ITranslationCallback;

// Translation contract used by every client app. New methods are only ever appended at the END.
interface ITranslationService {
    const int ERROR_TOO_LONG = 1;
    const int ERROR_BUSY = 2;
    const int ERROR_ENGINE = 3;
    const int ERROR_INVALID = 4;

    int apiVersion();

    boolean isModelReady();

    // targetLanguage: English language name ("Turkish", "Japanese").
    void translate(String requestId, String text, String targetLanguage, ITranslationCallback callback);

    void cancel(String requestId);

    // --- API 2 (apiVersion() >= 2) ---
    // option 0: default, the same text always gives the same translation.
    // OPTION_ALTERNATIVE: random sampling, a different translation each time.
    const int OPTION_ALTERNATIVE = 1;

    void translateWithOption(String requestId, String text, String targetLanguage, int option,
            ITranslationCallback callback);

    // --- API 3 (apiVersion() >= 3) ---
    // As translateWithOption, for a text whose language is known. sourceLanguage: English language name, like
    // targetLanguage; null if it is not known after all. The model then makes fewer mistakes in short sentences.
    void translateFrom(String requestId, String text, String sourceLanguage, String targetLanguage, int option,
            ITranslationCallback callback);
}
