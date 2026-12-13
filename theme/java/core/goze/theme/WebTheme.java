package core.goze.theme;

import java.util.Locale;

/**
 * Theme of the Goze pages opened in a browser (Wi-Fi sharing): makes CSS from the tokens of the app. Light or dark
 * follows prefers-color-scheme of the browser; the typeface is Inter (from files served by the page).
 */
public final class WebTheme {
    private WebTheme() {
    }

    /** The Goze emblem (same as theme/res/drawable/emblem_core.xml): rings in currentColor, dot turquoise. */
    public static final String EMBLEM_SVG = "<svg viewBox='0 0 60 60' aria-hidden='true' fill='none'"
            + " stroke='currentColor' stroke-width='3'>"
            + "<circle cx='30' cy='30' r='27' stroke-opacity='.4'/>"
            + "<circle cx='30' cy='30' r='18.5' stroke-opacity='.7'/>"
            + "<circle cx='30' cy='30' r='10.5'/>"
            + "<circle cx='30' cy='30' r='5' stroke='none' fill='" + color(Theme.TURQUOISE) + "'/></svg>";

    /** Font files the page must serve (theme/assets/fonts). */
    public static final String[] FONT_FILES = {"inter_400.ttf", "inter_600.ttf", "inter_700.ttf"};

    public static String color(int c) {
        return String.format(Locale.ROOT, "#%06X", c & 0xFFFFFF);
    }

    private static String px(float x) {
        return (x == (int) x ? String.valueOf((int) x) : String.format(Locale.ROOT, "%.2f", x)) + "px";
    }

    private static String variables(Theme t) {
        return "--background:" + color(t.background) + ";--soft:" + color(t.backgroundSoft) + ";--line:" + color(t.line)
                + ";--text:" + color(t.text) + ";--strong:" + color(t.textStrong)
                + ";--secondary:" + color(t.textSecondary) + ";--muted:" + color(t.textMuted)
                + ";--accent:" + color(t.accent) + ";--on-accent:" + color(t.onAccent)
                + ";--deep:" + color(t.accentDeep) + ";--emblem:" + color(t.emblem) + ";--code:" + color(t.codeText)
                + ";--error:" + color(t.error);
    }

    /** Text style → CSS (font shorthand, letter spacing, upper case). */
    public static String fontCss(Theme.Style s) {
        StringBuilder b = new StringBuilder("font:").append(s.weight).append(' ').append(px(s.size))
                .append('/').append(px(s.line)).append(' ')
                .append(s.code ? "ui-monospace,monospace" : "Inter,system-ui,sans-serif");
        if (s.letterSpacing != 0) b.append(";letter-spacing:").append(px(s.letterSpacing));
        if (s.upperCase) b.append(";text-transform:uppercase");
        return b.append(';').toString();
    }

    /**
     * CSS of the page. Classes: .top (emblem + name), h1, .intro, .card, .chip, .button (.primary / .outlined, with
     * .name, .sub and .size inside), .caption, ol, .code, .item, .section, .progress (.bar), .warning, footer.
     * @param fontRoot path of the Inter files relative to the page, for example "fonts/"
     */
    public static String css(Theme.Product u, String fontRoot) {
        Theme a = Theme.goze(false, u);
        Theme k = Theme.goze(true, u);
        StringBuilder c = new StringBuilder();
        for (String d : FONT_FILES) {
            c.append("@font-face{font-family:Inter;font-display:swap;src:url(").append(fontRoot).append(d)
                    .append(");font-weight:").append(d.substring(6, 9)).append('}');
        }
        c.append(":root{color-scheme:light dark;").append(variables(a)).append('}')
                .append("@media(prefers-color-scheme:dark){:root{").append(variables(k)).append("}}")
                .append("*{box-sizing:border-box}")
                .append("body{margin:0;background:var(--background);color:var(--text);-webkit-text-size-adjust:100%;")
                .append(fontCss(Theme.Style.BODY)).append('}')
                .append("main{max-width:560px;margin:0 auto;padding:").append(px(Theme.XXL)).append(' ')
                .append(px(Theme.L)).append(' ').append(px(Theme.X5)).append('}')
                .append(".top{display:flex;align-items:center;gap:").append(px(Theme.M))
                .append(";color:var(--emblem);").append(fontCss(Theme.Style.BRAND)).append('}')
                .append(".top svg{width:").append(px(Theme.X3)).append(";height:").append(px(Theme.X3)).append('}')
                .append("h1{margin:").append(px(Theme.X3)).append(" 0 ").append(px(Theme.S))
                .append(";color:var(--strong);").append(fontCss(Theme.Style.DISPLAY_M)).append('}')
                .append(".intro{margin:0;color:var(--secondary)}")
                .append(".card{margin-top:").append(px(Theme.L)).append(";padding:").append(px(Theme.L))
                .append(";border:").append(px(a.lineWidth)).append(" solid var(--line);border-radius:")
                .append(px(a.cardCorner)).append('}')
                .append(".chip{color:var(--muted);").append(fontCss(Theme.Style.OVERLINE)).append('}')
                .append(".button{display:flex;justify-content:space-between;align-items:center;gap:")
                .append(px(Theme.M)).append(";min-height:").append(px(a.buttonHeight)).append(";margin-top:")
                .append(px(Theme.M)).append(";padding:").append(px(Theme.S + Theme.XXS)).append(' ')
                .append(px(Theme.L)).append(";border-radius:").append(px(a.buttonCorner))
                .append(";text-decoration:none;").append(fontCss(Theme.Style.BUTTON)).append('}')
                .append(".button:active{opacity:.8}")
                .append(".primary{background:var(--accent);color:var(--on-accent);border:")
                .append(px(a.lineWidth)).append(" solid var(--accent)}")
                .append(".outlined{background:var(--background);color:var(--strong);border:")
                .append(px(a.lineWidth)).append(" solid var(--line)}")
                .append(".name{display:flex;flex-direction:column}")
                .append(".sub{opacity:.75;").append(fontCss(Theme.Style.CAPTION)).append('}')
                .append(".size{direction:ltr;unicode-bidi:isolate;white-space:nowrap;opacity:.8;")
                        .append(fontCss(Theme.Style.BODY_S)).append('}')
                .append(".caption{margin:").append(px(Theme.S)).append(" 0 0;color:var(--secondary);")
                .append(fontCss(Theme.Style.BODY_S)).append('}')
                .append("ol{margin:").append(px(Theme.S)).append(" 0 0;padding-inline-start:").append(px(Theme.XL))
                .append(";color:var(--text)}li+li{margin-top:").append(px(Theme.XS)).append('}')
                .append("b{color:var(--strong);font-weight:600}")
                .append(".code{color:var(--code);background:var(--soft);border-radius:").append(px(a.buttonCorner))
                .append(";padding:").append(px(Theme.XXS)).append(' ').append(px(Theme.XS)).append(';')
                .append(fontCss(Theme.Style.CODE)).append('}')
                .append("[hidden]{display:none!important}")
                .append(joinedLanguages()).append("{letter-spacing:0!important}")
                .append(".item{display:flex;justify-content:space-between;align-items:center;gap:")
                .append(px(Theme.M)).append(";margin-top:").append(px(Theme.M)).append(";padding-top:")
                .append(px(Theme.M)).append(";border-top:").append(px(a.lineWidth))
                .append(" solid var(--line);color:var(--strong);").append(fontCss(Theme.Style.BODY_STRONG)).append('}')
                .append(".section{margin-top:").append(px(Theme.XL)).append(";color:var(--secondary);")
                .append(fontCss(Theme.Style.BODY_S_STRONG)).append('}')
                .append(".progress{margin-top:").append(px(Theme.S)).append(";color:var(--secondary);")
                .append(fontCss(Theme.Style.CAPTION)).append('}')
                .append(".bar{height:").append(px(Theme.XS)).append(";margin-bottom:").append(px(Theme.XS))
                .append(";background:var(--soft);border-radius:").append(px(Theme.XXS))
                .append(";overflow:hidden}.bar i{display:block;height:100%;width:0;background:var(--accent)}")
                .append(".warning{margin:").append(px(Theme.L)).append(" 0 0;padding:").append(px(Theme.M))
                .append(";border:").append(px(a.lineWidth)).append(" solid var(--error);border-radius:")
                .append(px(a.cardCorner)).append(";color:var(--error);").append(fontCss(Theme.Style.BODY_S)).append('}')
                .append("footer{margin-top:").append(px(Theme.X3)).append(";color:var(--muted);")
                .append(fontCss(Theme.Style.CAPTION)).append('}');
        return c.toString();
    }

    /** CSS selector of the languages whose letters must not be spaced apart. */
    private static String joinedLanguages() {
        StringBuilder s = new StringBuilder();
        for (AppLocale l : AppLocale.ALL) {
            if (l.isJoined()) s.append(s.length() == 0 ? "" : ",").append(":lang(").append(l.language()).append(')');
        }
        return s.toString();
    }
}
