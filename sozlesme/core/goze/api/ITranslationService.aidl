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
}
