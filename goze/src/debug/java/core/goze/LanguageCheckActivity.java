package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import java.util.Locale;

import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;

/**
 * Debug builds only: which language Goze picks for a locale with the CLDR data of this phone (the unit tests cannot use
 * it), and what is in effect now. Result in the log.
 * <pre>adb shell am start -n core.goze/.LanguageCheckActivity; adb logcat -d -s LanguageCheck</pre>
 */
public class LanguageCheckActivity extends Activity {
    private static final String[][] EXPECTED = {
            {"tr-TR", "tr"}, {"de-AT", "de"}, {"es-MX", "es"}, {"pt-PT", "pt-BR"}, {"pt-BR", "pt-BR"},
            {"zh-CN", "zh-Hans"}, {"zh-SG", "zh-Hans"}, {"zh-TW", ""}, {"zh-HK", ""}, {"zh-Hant-CN", ""},
            {"ku-TR", "ku"}, {"ku-Arab-IQ", ""}, {"kmr-TR", "ku"}, {"ckb-IQ", ""}, {"tl-PH", "fil"}, {"fil-PH", "fil"},
            {"in-ID", "id"}, {"id-ID", "id"}, {"fi-FI", ""}, {"sr-Latn-RS", ""}, {"ps-AF", "ps"}, {"fa-AF", "fa"},
            {"ur-IN", "ur"}, {"ne-NP", "ne"}, {"am-ET", "am"}, {"und", ""},
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        int wrong = 0;
        for (String[] e : EXPECTED) {
            AppLocale l = AppLanguage.match(Locale.forLanguageTag(e[0]));
            String got = l == null ? "" : l.tag;
            if (!got.equals(e[1])) {
                wrong++;
                Log.i("LanguageCheck", e[0] + ": expected '" + e[1] + "', got '" + got + "'");
            }
        }
        AppLocale chosen = AppLanguage.chosen(this);
        AppLocale system = AppLanguage.systemMatch(this);
        Log.i("LanguageCheck", EXPECTED.length + " locales, " + wrong + " wrong. Phone "
                + AppLanguage.systemLocales(this) + " -> " + (system == null ? "none" : system.tag) + ", chosen "
                + (chosen == null ? "none" : chosen.tag) + ", in effect " + AppLanguage.active(this).tag + ", formats "
                + Locale.getDefault().toLanguageTag());
        finish();
    }
}
