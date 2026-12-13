package core.goze.ask;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/** Modelin Markdown çıktısının en sık kısımları: başlık, madde, **kalın**, `kod`, ``` blok. Renkler temadan. */
final class Bicim {
    // Ardından gelen boşlukları desen değil bastanKirp atlar: "\s+(.*)" uzun boşluk dizilerinde karesel yavaşlar.
    private static final Pattern BASLIK = Pattern.compile("^#{1,6}\\s(.*)$");
    private static final Pattern MADDE = Pattern.compile("^(\\s*)[-*+]\\s(.*)$");
    private static final String DUGME_SONU = "</button>";
    private static final Set<String> HTML = new HashSet<>(Arrays.asList("a", "b", "i", "u", "em", "strong", "span",
            "div", "p", "br", "font", "center", "form", "button"));
    private static final int E = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;

    private Bicim() {
    }

    static CharSequence bicimle(Context c, CharSequence metin) {
        return bicimle(c, metin, Gorunum.t());
    }

    /** Belirli temayla (ör. PDF için açık tema). */
    static CharSequence bicimle(Context c, CharSequence metin, Tema tm) {
        SpannableStringBuilder s = new SpannableStringBuilder();
        String[] satirlar = metin.toString().split("\n", -1);
        boolean kod = false;
        for (int i = 0; i < satirlar.length; i++) {
            String satir = satirlar[i];
            if (satir.trim().startsWith("```")) {
                kod = !kod;
                continue;
            }
            int bas = s.length();
            if (kod) {
                s.append(satir);
                kodBicimi(tm, s, bas);
            } else {
                // Model ara sıra HTML yazıyor (ör. "<button>PDF Oluştur</button>"): düğme/girdi öğesi tümüyle,
                // diğer sık etiketler yalnız etiket olarak silinir. Yalnız HTML'den oluşan satır hiç gösterilmez.
                String temiz = htmlsiz(satir);
                if (!satir.trim().isEmpty() && temiz.trim().isEmpty()) continue;
                satir = temiz;
                Matcher b = BASLIK.matcher(satir);
                Matcher m = MADDE.matcher(satir);
                if (b.matches()) {
                    satirIci(c, tm, s, bastanKirp(b.group(1)));
                    kalin(c, s, bas);
                    s.setSpan(new RelativeSizeSpan(1.15f), bas, s.length(), E);
                    s.setSpan(new ForegroundColorSpan(tm.yaziGuclu), bas, s.length(), E);
                } else if (m.matches()) {
                    s.append(m.group(1)).append("•  ");
                    s.setSpan(new ForegroundColorSpan(tm.yaziSoluk), s.length() - 3, s.length() - 2, E);
                    satirIci(c, tm, s, bastanKirp(m.group(2)));
                } else {
                    satirIci(c, tm, s, satir);
                }
            }
            if (i < satirlar.length - 1) s.append('\n');
        }
        return s;
    }

    /**
     * Düğme ve girdi öğelerini, sık HTML etiketlerini siler. Metin dışarıdan eklenen bir paketten de gelebildiği için
     * tek geçişte, düzenli ifadesiz çalışır: kapanmayan binlerce etiket ekranı dondurmaz.
     */
    static String htmlsiz(String s) {
        int i = s.indexOf('<');
        if (i < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        int yazilan = 0;
        int kapanis = -1;
        int dugmeSonu = -1;
        while (i >= 0) {
            if (kapanis < i) kapanis = s.indexOf('>', i);
            if (kapanis < 0) break;
            boolean son = s.startsWith("/", i + 1);
            int a = son ? i + 2 : i + 1;
            int z = a;
            while (z < kapanis && z - a <= 6 && (Character.isLetterOrDigit(s.charAt(z)) || s.charAt(z) == '_')) z++;
            String ad = s.substring(a, z).toLowerCase(Locale.ROOT);
            int bitis = -1;
            if (HTML.contains(ad) || !son && (ad.equals("input") || ad.equals("img"))) bitis = kapanis + 1;
            if (!son && ad.equals("button")) {
                if (dugmeSonu <= kapanis && dugmeSonu != s.length()) dugmeSonu = dugmeSonu(s, kapanis + 1);
                if (dugmeSonu < s.length()) bitis = dugmeSonu + DUGME_SONU.length();
            }
            if (bitis > 0) {
                b.append(s, yazilan, i);
                yazilan = bitis;
            }
            i = s.indexOf('<', bitis > 0 ? bitis : i + 1);
        }
        return b.append(s, yazilan, s.length()).toString();
    }

    /** Sonraki {@code </button>}; yoksa metnin uzunluğu. */
    private static int dugmeSonu(String s, int bas) {
        for (int i = s.indexOf('<', bas); i >= 0; i = s.indexOf('<', i + 1)) {
            if (s.regionMatches(true, i, DUGME_SONU, 0, DUGME_SONU.length())) return i;
        }
        return s.length();
    }

    private static String bastanKirp(String s) {
        int i = 0;
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return s.substring(i);
    }

    private static void kalin(Context c, SpannableStringBuilder s, int bas) {
        if (Build.VERSION.SDK_INT >= 28) {
            s.setSpan(new TypefaceSpan(Gorunum.yaziTipi(c, 600, false)), bas, s.length(), E);
        } else {
            s.setSpan(new StyleSpan(Typeface.BOLD), bas, s.length(), E);
        }
    }

    private static void kodBicimi(Tema t, SpannableStringBuilder s, int bas) {
        s.setSpan(new TypefaceSpan(t.kodAilesi), bas, s.length(), E);
        s.setSpan(new BackgroundColorSpan(t.zeminYumusak), bas, s.length(), E);
        s.setSpan(new ForegroundColorSpan(t.kodYazi), bas, s.length(), E);
        s.setSpan(new RelativeSizeSpan(13f / 16f), bas, s.length(), E);
    }

    private static void satirIci(Context c, Tema tm, SpannableStringBuilder s, String t) {
        int i = 0;
        while (i < t.length()) {
            if (t.startsWith("**", i)) {
                int j = t.indexOf("**", i + 2);
                if (j > i + 2) {
                    int bas = s.length();
                    s.append(t, i + 2, j);
                    kalin(c, s, bas);
                    s.setSpan(new ForegroundColorSpan(tm.yaziGuclu), bas, s.length(), E);
                    i = j + 2;
                    continue;
                }
            }
            if (t.charAt(i) == '`') {
                int j = t.indexOf('`', i + 1);
                if (j > i + 1) {
                    int bas = s.length();
                    s.append(t, i + 1, j);
                    kodBicimi(tm, s, bas);
                    i = j + 1;
                    continue;
                }
            }
            s.append(t.charAt(i));
            i++;
        }
    }
}
