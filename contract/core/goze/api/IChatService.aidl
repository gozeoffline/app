package core.goze.api;

import core.goze.api.IChatCallback;

// General chat, separate from the translation contract. New methods are only ever appended at the END.
// Goze keeps no history: every request sends the whole conversation; history lives in the client.
interface IChatService {
    const int ERROR_TOO_LONG = 1;
    const int ERROR_BUSY = 2;
    const int ERROR_ENGINE = 3;
    const int ERROR_INVALID = 4;
    const int ERROR_NO_MODEL = 5;

    int apiVersion();

    boolean isModelReady();

    // Name of the installed chat model (e.g. "gemma-4-E2B-it"); empty when there is no model.
    String modelName();

    // roles: "system" (first message only), "user", "assistant"; the last message must be "user".
    // The oldest messages that do not fit in the context are dropped.
    void chat(String requestId, in String[] roles, in String[] contents, IChatCallback callback);

    void cancel(String requestId);
}
