package core.goze.ask;

import core.goze.theme.AppLocale;
import core.goze.translate.TranslationLanguages;

/**
 * The language the answer should be in. The system instructions ask for the language of the user's last message, but in
 * a chat with several languages the small model sometimes keeps the language of earlier messages. When the language of a
 * question is clear, a short note after it names the language. The note goes only to the model: the saved message and
 * what the user sees stay as written. Every question of the history gets the same note each time, so the part of the
 * chat that the service keeps in its cache stays the same.
 */
final class AnswerLanguage {
    private AnswerLanguage() {
    }

    /** The question as the model gets it; unchanged if its language is not clear. */
    static String forModel(String question, AppLocale appLanguage) {
        AppLocale l = TranslationLanguages.languageOf(question, appLanguage);
        return l == null ? question : question + "\n\n(Answer in " + l.english + ".)";
    }
}
