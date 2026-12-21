package core.goze.translate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import core.goze.theme.AppLocale;

/**
 * Face to face: two people, one message at a time. Holds who speaks which language, the message both sides see and the
 * work that is going on, without Android classes, so that the unit tests can run it.
 *
 * Rules: the side that speaks decides the direction of the translation. A message keeps its source (the id of a ready
 * phrase, or the words and the language they were said in); every other language is made from that source, never from
 * an earlier translation. Every piece of work has a ticket; what arrives with an old ticket is dropped.
 */
final class Conversation {

    enum Side {
        /** The owner of the phone, at the lower half. */
        NEAR,
        /** The person across, at the upper half. */
        FAR;

        Side other() {
            return this == NEAR ? FAR : NEAR;
        }
    }

    enum Work {
        NONE,
        /** The microphone is open for {@link #worker()}. */
        LISTENING,
        /** A new message of {@link #worker()} is being translated; the last one stays until it is ready. */
        TRANSLATING,
        /** The message on the screen is being translated into a newly chosen language of {@link #worker()}. */
        FILLING
    }

    /** Texts of the ready phrases; null if a phrase does not exist in a language. */
    interface PhraseTexts {
        String text(String phrase, AppLocale language);
    }

    static final class Message {
        final Side from;
        /** Id of a ready phrase; null for free text. */
        final String phrase;
        /** Free text as it was said or written, and its language; null for a ready phrase. */
        final String text;
        final AppLocale language;
        /** Language tag → text made by the translation model. */
        final Map<String, String> translations = new HashMap<>();

        Message(Side from, String phrase, String text, AppLocale language) {
            this.from = from;
            this.phrase = phrase;
            this.text = text;
            this.language = language;
        }
    }

    /** A text for the translation model. */
    static final class Request {
        final long ticket;
        final String text;
        /** The language the text was said or written in. */
        final AppLocale source;
        final AppLocale target;

        Request(long ticket, String text, AppLocale source, AppLocale target) {
            this.ticket = ticket;
            this.text = text;
            this.source = source;
            this.target = target;
        }
    }

    private final PhraseTexts phrases;
    private final AppLocale[] languages = new AppLocale[2];
    private Message message;

    private Work work = Work.NONE;
    private Side worker;
    /** The new message of {@link Work#TRANSLATING}. */
    private Message candidate;
    private long ticket;

    /** far: null if the language of the person across is not known yet. */
    Conversation(PhraseTexts phrases, AppLocale near, AppLocale far) {
        this.phrases = phrases;
        languages[Side.NEAR.ordinal()] = near;
        languages[Side.FAR.ordinal()] = far;
    }

    // ---------------------------------------------------------------- what the screen shows

    AppLocale language(Side s) {
        return languages[s.ordinal()];
    }

    /** The message both sides see; null before the first one. */
    Message message() {
        return message;
    }

    Work work() {
        return work;
    }

    Side worker() {
        return worker;
    }

    /** Somebody speaks, or what was said is on its way: the other side waits. */
    boolean isBusy() {
        return work == Work.LISTENING || work == Work.TRANSLATING;
    }

    long ticket() {
        return ticket;
    }

    /** The words of the new message while it is being translated; only its speaker sees them. */
    String candidateText() {
        return candidate == null ? null : candidate.text;
    }

    /** The message in the language of this side; null if it does not exist in that language (yet). */
    String shown(Side s) {
        return message == null ? null : text(message, language(s));
    }

    /** Was the text this side sees made by the model while talking (ready phrases: see {@link Phrases#isMachine}). */
    boolean isTranslated(Side s) {
        AppLocale l = language(s);
        return message != null && l != null && original(message, l) == null && message.translations.containsKey(l.tag);
    }

    private String original(Message m, AppLocale l) {
        if (m.phrase != null) return phrases.text(m.phrase, l);
        return m.language == l ? m.text : null;
    }

    private String text(Message m, AppLocale l) {
        if (l == null) return null;
        String t = original(m, l);
        return t != null ? t : m.translations.get(l.tag);
    }

    // ---------------------------------------------------------------- what people do

    /** Ends the current work; whatever it still delivers is dropped. The message on the screen stays. */
    void cancel() {
        ticket++;
        work = Work.NONE;
        worker = null;
        candidate = null;
    }

    /**
     * The positions and the message stay; a translation into the old language ends. Nobody has to repeat anything: the
     * other side may go on speaking, and a new message that was being translated starts again from its source (the
     * request is returned; null if there is none).
     */
    Request setLanguage(Side s, AppLocale l) {
        languages[s.ordinal()] = l;
        if (work == Work.LISTENING && worker != s) return null;
        Message m = candidate;
        cancel();
        return m == null ? null : begin(m);
    }

    /** A ready phrase is on both sides at once, without the model. */
    void sendPhrase(Side from, String phrase) {
        cancel();
        message = new Message(from, phrase, null, null);
    }

    /** Puts back a message after the screen was rebuilt. */
    void restore(Message m) {
        cancel();
        message = m;
    }

    /** Opens the microphone for one side. False if it is open already or a message is on its way. */
    boolean listen(Side s) {
        if (isBusy() || language(s) == null) return false;
        cancel();
        work = Work.LISTENING;
        worker = s;
        return true;
    }

    boolean isCurrent(long t) {
        return work != Work.NONE && t == ticket;
    }

    /** The final words of the microphone. See {@link #send}; null also if they came too late. */
    Request heard(long t, String text) {
        if (!isCurrent(t) || work != Work.LISTENING) return null;
        return send(worker, text);
    }

    /**
     * Free text of one side. If the other side needs a translation, the message waits for it and the request is
     * returned; if it does not (same language, or not known yet), the message is on the screen at once.
     */
    Request send(Side from, String text) {
        cancel();
        return begin(new Message(from, null, text, language(from)));
    }

    private Request begin(Message m) {
        AppLocale target = language(m.from.other());
        if (target == null || text(m, target) != null) {
            message = m;
            return null;
        }
        work = Work.TRANSLATING;
        worker = m.from;
        candidate = m;
        return new Request(ticket, m.text, m.language, target);
    }

    /** Asks for the message on the screen in a language it does not have; null if nothing is missing. */
    Request fill() {
        if (work != Work.NONE || message == null) return null;
        for (Side s : Side.values()) {
            if (language(s) == null || shown(s) != null) continue;
            AppLocale l = message.phrase == null ? message.language : AppLocale.ENGLISH;
            String text = message.phrase == null ? message.text : phrases.text(message.phrase, l);
            if (text == null) continue;
            cancel();
            work = Work.FILLING;
            worker = s;
            return new Request(ticket, text, l, language(s));
        }
        return null;
    }

    /**
     * Has the model returned the sentence as it was? Such a text would reach the other side as if it were translated.
     * One word ("Hospital") and names ("Ahmet Yılmaz") may well be the same in both languages, so there has to be a
     * word after the first one that begins with a small letter; scripts without small letters are not judged.
     */
    static boolean isUntranslated(String source, String result) {
        String[] a = words(source), b = words(result);
        if (a.length < 2 || !Arrays.equals(a, b)) return false;
        for (int i = 1; i < a.length; i++) {
            if (Character.isLowerCase(a[i].codePointAt(0))) return true;
        }
        return false;
    }

    /**
     * The same for a request, and also when the model wrote the sentence again in its own language ("Se me cortó el
     * dedo" came back as "Me corté el dedo"): the result is recognized as the source language. The target language
     * gets the small advantage of the expected one, so a translation is not taken for its source when in doubt.
     */
    static boolean isUntranslated(Request r, String result) {
        if (isUntranslated(r.text, result)) return true;
        if (r.source == null || r.source.tag.equals(r.target.tag)) return false;
        return r.source.tag.equals(LanguageGuess.of(result, r.target.tag));
    }

    private static String[] words(String s) {
        return s.replaceAll("[\\p{Punct}\\p{Po}]+", " ").trim().split("\\s+");
    }

    /** The finished translation of a request. False if it came too late or is empty: nothing changes then. */
    boolean translated(Request r, String text) {
        if (!isCurrent(r.ticket) || text.trim().isEmpty()) return false;
        Message m = work == Work.TRANSLATING ? candidate : message;
        cancel();
        m.translations.put(r.target.tag, text.trim());
        message = m;
        return true;
    }
}
