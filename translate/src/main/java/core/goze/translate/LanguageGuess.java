package core.goze.translate;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Finds the language of a text, among the languages of the registry, without a model: by script, by the letters an
 * alphabet has or lacks, and by a few very common words. It answers only if one language is clearly ahead: the
 * translation model is told this language, and no answer is better than a wrong one.
 */
final class LanguageGuess {
    private LanguageGuess() {
    }

    /** Scripts that only one language of the registry uses. */
    private static final Object[][] OWN_SCRIPT = {
            {Character.UnicodeScript.HANGUL, "ko"}, {Character.UnicodeScript.BENGALI, "bn"},
            {Character.UnicodeScript.TAMIL, "ta"}, {Character.UnicodeScript.TELUGU, "te"},
            {Character.UnicodeScript.THAI, "th"}, {Character.UnicodeScript.ETHIOPIC, "am"},
    };

    /** Letters that all languages of a shared script may use; any other letter has to be in the language's own list. */
    private static final String LATIN = "abcdefghijklmnopqrstuvwxyz";
    private static final String CYRILLIC = "абвгдежзийклмнопрстуфхцчшщьюя";
    private static final String ARABIC = "ابتثجحخدذرزسشصضطظعغفقلمنهوءآئ";

    /** Tag, further letters of the alphabet, common words (none that is also common in another listed language). */
    private static final String[][] LATIN_LANGUAGES = {
            {"en", "",
                    "the and is are of to in you it that for with this not my have has where what how can do does "
                    + "please we they there was were he she your from will be been at on if help need an or but no "
                    + "me here am our his her any when who which as by so a"},
            {"de", "äöüß",
                    "bin jeden diese dieser dieses man gegen nach vor wenn dann "
                    + "der die das und ist sind nicht ich sie wir ein eine einen einer einem mit mein meine meinen "
                    + "wo wie was kann können bitte haben habe hat hast es zu zum zur auf im in für sich den dem "
                    + "des von wird wurde auch oder aber an am bei hier kein keine noch ihr ihre ihnen uns mich mir "
                    + "er so nur als aus war du"},
            {"es", "áéíóúüñ",
                    "muy todo todos algo alguien porque hasta desde he "
                    + "el los las es está están estoy y que no un una uno por para con mi mis su sus dónde donde "
                    + "cómo cuándo hay tengo tiene tienen necesito necesita favor usted yo del se en muy puede "
                    + "puedo la de me le lo te tu al si sí o a he ha fue son aquí pero como más esta este eso nos "
                    + "qué"},
            {"fr", "àâçèéêëîïôùûüœæ",
                    "le les est et je vous il elle nous ne pas un une des du dans pour avec mon ma mes votre vos "
                    + "où sur qui que ce cette ces au aux plaît être ai avez ont suis sont l d j c n s m qu la de "
                    + "en se me te tu on y a été ici mais plus non oui son sa si leur quel quelle"},
            {"it", "àèéìíîòóù",
                    "il gli è e che non un uno una per con mio mia miei dove come sono ho ha hai abbiamo del "
                    + "della dei delle di al alla favore questo questa si nel nella bisogno l la lo c d i le mi ci "
                    + "ti tu se a da in o qui ma più sua suo lei me sta può posso anche no quando"},
            {"pt-BR", "áâãàçéêíóôõú",
                    "o os as é e que não um uma por para com meu minha meus minhas onde como está estão estou eu "
                    + "você do da dos das no na nos em favor preciso precisa tem tenho se de a me te tu ele ela foi "
                    + "são aqui mas mais ao seu sua isso este esta pode posso há quando qual ou muito"},
            {"pl", "ąćęłńóśźż",
                    "i jest są nie się w z ze na do że to jak gdzie mam ma masz proszę mnie mi po czy dla od "
                    + "jestem pan pani ten ta tu o a u my je te co ale jego jej już tylko mogę może można "
                    + "potrzebuję był była tam tego gdy lub oraz za przy"},
            {"tr", "çğıöşüâîû",
                    "ve bir bu da de için ile var yok mı mi mu ne nerede nasıl çok ben sen siz biz o lütfen değil "
                    + "gibi daha kadar olan evet hayır yardım misiniz mısınız musunuz miyim mıyım benim bana beni "
                    + "burada oldu olarak ama ya veya her şey şu en ki kim me"},
            {"ku", "çêîşû",
                    "û li ji bi ku ez tu ev ew di de ye e ne min me we hûn heye tune kengî çi kî jî bo xwe ya yê "
                    + "yên in im te wî wê da bê na nîne dikin dike ser gelek her lê vê vî"},
            {"vi", "àáâãèéêìíòóôõùúýăđĩũơưạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ",
                    "tôi là và có không của bạn ở cho này được một các với người đang"},
            {"id", "",
                    "yang dan di ini itu tidak saya untuk dengan ada ke dari anda adalah bisa apa apakah mana "
                    + "sudah akan kami kita pada tolong butuh atau kalau jika sini dia mereka seorang dalam lebih "
                    + "satu tak belum oleh juga harus me"},
            {"sw", "",
                    "na ya wa kwa ni katika za hii huu sana yangu wangu wako yako wapi tafadhali hapa mimi nina "
                    + "una ana si sio au kuna huyu hapana ndiyo unaweza ninaweza la je tu cha vya kama lakini yake "
                    + "wake hakuna sijui mtu moja yetu wetu bila kila ili pia kuwa i"},
            {"fil", "ñ",
                    "ang ng sa mga ay hindi ako ito po ko mo si may nasaan kailangan saan ba kung para naman dito "
                    + "siya ka at na ninyi kayo kami namin niya akin iyong iyon wala walang mayroon isang ano paano "
                    + "pa lang nang o kong ni no me din rin"},
            // not languages of the registry: here so that their texts are not taken for one of them
            {null, "éëïóöü", "het een van en ik je niet dat die met voor op zijn heb heeft waar hoe wat naar er maar ook "
                    + "nog bij de is in mijn hij zij wij komt laat kan"},
            {null, "åäöé", "och att det som en ett på är av för med den till inte har jag var vi kan om min mig här hur "
                    + "behöver du de i hjälp"},
            {null, "åæøé", "og at det som en et på er af av for med den til ikke har jeg hvor vi kan om min mig meg her "
                    + "hvordan du de i hjelp hjælp"},
            {null, "ăâîșțşţ", "și şi este un o pe cu nu la în din care pentru sunt am are unde ce cum de ajutor vă eu mai "
                    + "acum aici dar sau a"},
            {null, "áéíóöőúüű", "a az egy és nem van hol mit ez hogy is meg én kérem segítség segítségre szükségem vagyok "
                    + "itt nincs volt de ki mi"},
            {null, "áčďéěíňóřšťúůýž", "a je se na v že to jsem není kde jak s do prosím potřebuji potrebujem pomoc pomoč mi "
                    + "si sme ako čo co pro som tady tu"},
            {null, "čćđšž", "je i u na se da ne gdje gde kje kako sam su nije treba mi pomoć pomoč molim za od s sa potrebujem "
                    + "potrebno koji što šta in ta tu"},
            {null, "çëâ", "është dhe në një nuk unë për me ku si kam ka që të e i se do ndihmë jam po ju lutem a"},
            {null, "äöå", "on ja ei se että missä minä olen mutta en hän ovat tämä kun niin apua tarvitsen voi ole mitä"},
    };
    private static final String[][] CYRILLIC_LANGUAGES = {
            {"ru", "ёъыэ", "и не что как это в на я мне где у меня вы он она мы с по за есть нет для от из пожалуйста "
                    + "помогите мой моя если нужно"},
            {"uk", "іїєґ", "і й не що як це в у на я мені де мене ви він вона ми з по за є немає для від будь ласка "
                    + "допоможіть мій моя якщо потрібно та"},
            // not languages of the registry: here so that their texts are not taken for one of them
            {null, "ъ", "е и на да се от за не в с са има къде кога как какво аз ми моля помощ нужда имам съм той тя го "
                    + "най беше"},
            {null, "әғқңөұүһіёъыэ", "және мен бұл бар жоқ қайда керек көмек бір үшін емес"},
            {null, "ђјљњћџ", "је и у на се да не где како сам су није треба ми помоћ молим за од"},
    };
    private static final String[][] ARABIC_LANGUAGES = {
            {"ar", "ةىيكأإؤ", "لدي هناك كل بعد قبل في من على إلى هل أين أنا لا هذا هذه ما مع أن عن هو هي كان لي نعم أو يا هنا"},
            {"fa", "پچژگیکأؤ", "است را از به در که این من با آن می برای یک نیست هستم دارم کجاست کجا لطفا لطفاً شما بله و ما"},
            {"ur", "ٹڈڑےںہھپچژگیکۂۓؤأ", "ہے ہیں کا کی کے میں نہیں سے کو اور یہ وہ مجھے آپ ہوں کیا پر نے کہاں میرا میری"},
            {"ps", "ټډړښږځڅېۍڼپچژګکگیيۀ", "دی ده د په نه زه تاسو ته او کې له چې یو دا څه زما مه یم شته سره کړئ"},
    };
    private static final String[][] DEVANAGARI_LANGUAGES = {
            {"hi", "", "है हैं हूँ का की के में और हमें हम नहीं मैं से को यह मुझे आप हूँ हूं क्या पर ने कहाँ कहां मेरा मेरी मेरे या तो हो रहा रही "
                    + "रहे करें कृपया लिए था थी"},
            {"mr", "", "आहे आहेत होते होतो होती का येते येता येतात लागते आणि नाही मी मला तुम्ही कुठे माझा माझी माझे हे ही हा काय आहात करा या किंवा साठी येथे इथे तर "
                    + "होत नका आम्ही कृपया"},
            {"ne", "", "छ छन् छैनन् थियो छु छु र मलाई हो छैन मेरो तपाईं तपाईंको कहाँ यो गर्नुहोस् भयो छौं हामी वा यहाँ को मा लाई हुनुहुन्छ पनि "
                    + "कृपया म के"},
    };

    /** A language has to reach this score, and to be this far ahead of the next one. */
    private static final double ENOUGH = 2.5;
    private static final double AHEAD = 1.5;
    private static final double EXPECTED = 1;

    /** The tag of the language ("tr", "zh-Hans"), or null if it is not clear. */
    static String of(String text) {
        return of(text, null);
    }

    /** The same with the language the text is expected to be in (a tag): it needs a little less evidence. */
    static String of(String text, String expected) {
        // Capital dotted I becomes two characters in lower case; dotless i says the same about the language
        String s = Normalizer.normalize(text, Normalizer.Form.NFC).replace('İ', 'ı').toLowerCase(Locale.ROOT);
        int letters = count(s, null);
        if (letters == 0) return null;
        for (Object[] o : OWN_SCRIPT) {
            if (count(s, (Character.UnicodeScript) o[0]) > 0.6 * letters) return (String) o[1];
        }
        int kana = count(s, Character.UnicodeScript.HIRAGANA) + count(s, Character.UnicodeScript.KATAKANA);
        int han = count(s, Character.UnicodeScript.HAN);
        if (kana + han > 0.6 * letters) {
            if (kana > 0.1 * letters) return "ja";
            return kana == 0 && han >= 4 ? "zh-Hans" : null; // a few characters may be Japanese as well
        }
        if (count(s, Character.UnicodeScript.LATIN) > 0.8 * letters) return best(s, LATIN, LATIN_LANGUAGES, expected);
        if (count(s, Character.UnicodeScript.CYRILLIC) > 0.6 * letters) return best(s, CYRILLIC, CYRILLIC_LANGUAGES, expected);
        if (count(s, Character.UnicodeScript.ARABIC) > 0.6 * letters) return best(s, ARABIC, ARABIC_LANGUAGES, expected);
        if (count(s, Character.UnicodeScript.DEVANAGARI) > 0.6 * letters) return best(s, null, DEVANAGARI_LANGUAGES, expected);
        return null;
    }

    /**
     * Every word gives 3 points, shared by the languages whose alphabet it fits, if it has a letter that not all of them
     * use, and takes 3 from the others. A common word gives 2 points, shared by the languages that list it.
     */
    private static String best(String text, String common, String[][] languages, String expected) {
        double[] score = new double[languages.length];
        for (String word : text.split("[^\\p{L}\\p{M}]+")) {
            if (word.isEmpty()) continue;
            boolean[] fits = new boolean[languages.length];
            boolean[] lists = new boolean[languages.length];
            int fitting = 0;
            int listing = 0;
            for (int i = 0; i < languages.length; i++) {
                fits[i] = common == null || consistsOf(word, common, languages[i][1]);
                lists[i] = (" " + languages[i][2] + " ").contains(" " + word + " ");
                if (fits[i]) fitting++;
                if (lists[i]) listing++;
            }
            for (int i = 0; i < languages.length; i++) {
                if (fitting < languages.length) score[i] += fits[i] ? 3.0 / fitting : -3;
                if (lists[i]) score[i] += 2.0 / listing;
            }
        }
        for (int i = 0; i < score.length; i++) {
            if (expected != null && expected.equals(languages[i][0]) && score[i] > 0) score[i] += EXPECTED;
        }
        int first = 0;
        for (int i = 1; i < score.length; i++) if (score[i] > score[first]) first = i;
        double second = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < score.length; i++) if (i != first) second = Math.max(second, score[i]);
        return score[first] >= ENOUGH && score[first] - second >= AHEAD ? languages[first][0] : null;
    }

    private static boolean consistsOf(String word, String common, String more) {
        for (int i = 0; i < word.length(); i++) {
            char ch = word.charAt(i);
            if (Character.isLetter(ch) && common.indexOf(ch) < 0 && more.indexOf(ch) < 0) return false;
        }
        return true;
    }

    /** Letters of this script, or all letters if it is null. */
    private static int count(String text, Character.UnicodeScript script) {
        int n = 0;
        for (int i = 0; i < text.length(); ) {
            int k = text.codePointAt(i);
            i += Character.charCount(k);
            if (Character.isLetter(k) && (script == null || Character.UnicodeScript.of(k) == script)) n++;
        }
        return n;
    }
}
