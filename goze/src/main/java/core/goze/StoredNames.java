package core.goze;

/**
 * Names that installed copies of Goze already use on the phone: files, preferences, the chat database and ids known to
 * Android. They are Turkish because the first versions were written in Turkish. Renaming them would lose chats, models
 * or settings on an update, so they stay as they are and appear only here; new names are English
 * (INTERNATIONALIZATION_RULES.md, docs/localization.md).
 */
public final class StoredNames {
    private StoredNames() {
    }

    /** Files and folders under files/. */
    public static final String CHAT_MODEL_FILE = "sohbet.gguf";
    public static final String PACKAGES_FOLDER = "paketler";
    public static final String PHRASES_FOLDER = "ifadeler";
    public static final String DOWNLOADS_FOLDER = "indirme";
    public static final String SINGLE_MODEL_FILE = "bellek_tek_model";

    /** Settings of Ask: preference file, its keys and the values of the answer length. */
    public static final String ASK_PREFS = "ayarlar";
    public static final String ANSWER_LENGTH = "uzunluk";
    public static final String LENGTH_SHORT = "kisa";
    public static final String LENGTH_MEDIUM = "orta";
    public static final String LENGTH_LONG = "uzun";
    public static final String SELECTED_PACKAGE = "paket";

    /** State of the chat database: whether leftovers of insecure deletion have been cleaned. */
    public static final String STORE_PREFS = "depo";
    public static final String SECURE_DELETION_DONE = "guvenli_silme_1";

    /** Language of the app on Android 7–12, and whether the language screen has been answered. */
    public static final String LANGUAGE_PREFS = "dil";
    public static final String LANGUAGE = "dil";
    public static final String LANGUAGE_ASKED = "asked";

    /** The other language of translation. */
    public static final String TRANSLATION_PREFS = "ceviri";
    public static final String OTHER_LANGUAGE = "oteki";

    /** Notification channel of running tasks. */
    public static final String TASKS_CHANNEL = "isler";

    /** The chat database (ask.db). */
    public static final String CHATS = "sohbet";
    public static final String CHAT_TITLE = "baslik";
    public static final String CHAT_CREATED = "olusturma";
    public static final String CHAT_UPDATED = "guncelleme";
    public static final String MESSAGES = "mesaj";
    public static final String MESSAGE_CHAT = "sohbet";
    public static final String MESSAGE_ROLE = "rol";
    public static final String MESSAGE_CONTENT = "icerik";
    public static final String MESSAGE_TIME = "zaman";
    public static final String MESSAGE_INDEX = "mesaj_sohbet";

    /** File list of the Wi-Fi sharing server as the first versions ask for it and answer it (see LocalServer). */
    public static final String OLD_LIST = "liste";
    public static final String OLD_LIST_NAME = "ad";
    public static final String OLD_LIST_SIZE = "boyut";
    public static final String OLD_LIST_KIND = "tur";
    public static final String OLD_KIND_TRANSLATION = "ceviri";
    public static final String OLD_KIND_CHAT = "sohbet";
}
