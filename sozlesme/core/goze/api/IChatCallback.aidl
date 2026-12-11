package core.goze.api;

// oneway: a slow client cannot block Goze.
oneway interface IChatCallback {
    void onPartial(String requestId, String text);

    // truncated: the answer was cut at the length limit.
    void onDone(String requestId, boolean truncated);

    void onError(String requestId, int code);
}
