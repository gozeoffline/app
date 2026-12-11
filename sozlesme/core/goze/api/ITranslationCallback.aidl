package core.goze.api;

// oneway: a slow client cannot block Goze.
oneway interface ITranslationCallback {
    void onPartial(String requestId, String text);

    void onDone(String requestId);

    void onError(String requestId, int code);
}
