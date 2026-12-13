package core.goze.ask;

import android.content.Context;
import android.content.SharedPreferences;

import core.goze.StoredNames;

/** Settings of Ask (only on this phone; never backed up). */
final class AskSettings {
    static final String SHORT = StoredNames.LENGTH_SHORT;
    static final String MEDIUM = StoredNames.LENGTH_MEDIUM;
    static final String LONG = StoredNames.LENGTH_LONG;

    private AskSettings() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(StoredNames.ASK_PREFS, Context.MODE_PRIVATE);
    }

    /** Answer length; short by default, so that in an emergency the most important steps arrive first. */
    static String length(Context c) {
        return prefs(c).getString(StoredNames.ANSWER_LENGTH, SHORT);
    }

    static void length(Context c, String value) {
        prefs(c).edit().putString(StoredNames.ANSWER_LENGTH, value).apply();
    }

    /**
     * The sentence about length that is added to the system instructions. Generation speed is limited by the hardware
     * (about 6–7 tokens/s); a shorter answer is what shortens the total time most.
     */
    static String lengthInstruction(Context c) {
        switch (length(c)) {
            case MEDIUM:
                return " Answer length: medium; be clear and concise, add brief explanations only where they help.";
            case LONG:
                return " Answer length: detailed; give thorough answers with explanations and examples when helpful.";
            default:
                return " Answer length: short; at most about 5 short sentences or 5 numbered steps, with no"
                        + " introduction or closing summary, unless the user explicitly asks for more detail.";
        }
    }
}
