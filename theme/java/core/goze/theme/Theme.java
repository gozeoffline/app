package core.goze.theme;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/**
 * The visual tokens of Goze (color, text, spacing, corners). Screen code writes no colors or sizes: it takes them from
 * here and applies them with {@link Ui}.
 *
 * The active theme is selected in {@link #select(Context)}: the Goze logo (black, white, turquoise dot), light or dark
 * according to the phone's night mode. Products have no colors of their own; the emblem tells them apart. Turquoise is
 * only an accent: buttons and links on a dark background; on a light background, where it is not readable, buttons are
 * black and links deep turquoise. The structure (outlined cards without shadow, Inter, spacing scale) comes from the
 * first dark theme (VOLT). To switch to another theme: write a new definition (Builder) and return it in select().
 */
public final class Theme {
    /** A product: emblem and brand text. Found from the package of the screen. */
    public enum Product {
        CORE("core"),
        ASK("ask"),
        TRANSLATE("translate");

        /** the drawing emblem_{key} and the name product_{key} */
        public final String id;

        Product(String id) {
            this.id = id;
        }

        /** The word after "Goze" in the brand text, in the app's language (product_ask: Ask / Sor). Empty for Core. */
        public String name(Context c) {
            int k = c.getResources().getIdentifier("product_" + id, "string", c.getPackageName());
            return k == 0 ? "" : c.getString(k);
        }

        /**
         * From a package or class name: in the single APK the package of the screen (core.goze.ask.*,
         * core.goze.translate.*) decides.
         */
        public static Product fromPackage(String name) {
            if (name.endsWith(".ask") || name.startsWith("core.goze.ask.")) return ASK;
            if (name.endsWith(".translate") || name.startsWith("core.goze.translate.")) return TRANSLATE;
            return CORE;
        }
    }

    // ---------------------------------------------------------------- brand colors (logo)
    /**
     * The dot in the logo (measured from the image, between #00BCC4 and #00C8CC). 9.5:1 with black, 2.2:1 with white.
     */
    public static final int TURQUOISE = 0xFF00C1C8;
    /** Turquoise that is readable on a light background (5.4:1 with white): links and secondary accent. */
    public static final int DEEP_TURQUOISE = 0xFF00767C;
    public static final int DARK_BACKGROUND = 0xFF000000;
    public static final int LIGHT_BACKGROUND = 0xFFFFFFFF;

    // ---------------------------------------------------------------- colors
    /** The dark theme uses Android's dark base (dialogs, system bars). */
    public final boolean dark;
    public final Product product;
    public final int background;          // page background
    public final int backgroundSoft;   // input field, code, user's bubble
    public final int text;           // default text
    public final int textStrong;      // headings
    public final int textSecondary;    // secondary text
    public final int textMuted;      // captions, lowest priority
    public final int line;          // 1 px borders and dividers
    public final int accent;          // primary button, live state indicator
    public final int accentSoft;   // ghost button, focus border
    public final int accentDeep;     // link inside a text
    public final int onAccent;      // text on the accent background
    public final int emblem;         // rings of the emblem and the "Goze" part of the brand text
    public final int emblemDot;    // the dot in the middle of the emblem
    public final int brandName;       // product name in the brand text ("Ask")
    public final int codeText;        // code text
    public final int error;           // error text

    // ---------------------------------------------------------------- shape (dp)
    public final int buttonCorner;      // button, input field
    public final int cardCorner;       // card, code block
    public final int lineWidth;  // dp
    public final int buttonHeight; // minimum touch height

    // ---------------------------------------------------------------- typefaces (in assets/fonts)
    public final String textFamily;  // "inter" → inter_400.ttf, inter_600.ttf, inter_700.ttf
    public final String codeFamily;   // system family
    public final boolean overlineCode; // is the uppercase overline set in the code typeface

    /** Spacing scale based on 4 px (dp). */
    public static final int XXS = 2, XS = 4, S = 8, M = 12, L = 16, XL = 20, XXL = 24, X3 = 32, X4 = 40, X5 = 48;

    /** Smallest height and width of something that has to be hit in a hurry or by somebody who is hurt (dp). */
    public static final int TOUCH = 48;

    /** Text styles: size (sp), weight, line height (sp), letter spacing (px). */
    public enum Style {
        DISPLAY_L(36, 400, 40, -0.9f),
        DISPLAY_M(24, 700, 32, -0.6f),
        DISPLAY_S(20, 600, 28, 0),
        BRAND(22, 700, 28, -0.6f),
        OVERLINE(13, 600, 20, 2.52f, true, false),
        BODY_L(18, 400, 28, 0),
        BODY(16, 400, 26, 0),
        BODY_STRONG(16, 600, 24, 0),
        BODY_S(14, 400, 20, 0),
        BODY_S_STRONG(14, 600, 23, 0),
        CAPTION(12, 400, 16, 0),
        CAPTION_STRONG(12, 600, 16, 0),
        CODE(13, 400, 18, 0, false, true),
        BUTTON(16, 600, 24, 0);

        public final int size;
        public final int weight;
        public final int line;
        public final float letterSpacing;
        public final boolean upperCase;
        public final boolean code;

        Style(int size, int weight, int line, float letterSpacing) {
            this(size, weight, line, letterSpacing, false, false);
        }

        Style(int size, int weight, int line, float letterSpacing, boolean upperCase, boolean code) {
            this.size = size;
            this.weight = weight;
            this.line = line;
            this.letterSpacing = letterSpacing;
            this.upperCase = upperCase;
            this.code = code;
        }
    }

    private Theme(Builder k) {
        dark = k.dark;
        product = k.product;
        background = k.background;
        backgroundSoft = k.backgroundSoft;
        text = k.text;
        textStrong = k.textStrong;
        textSecondary = k.textSecondary;
        textMuted = k.textMuted;
        line = k.line;
        accent = k.accent;
        accentSoft = k.accentSoft;
        accentDeep = k.accentDeep;
        onAccent = k.onAccent;
        emblem = k.emblem;
        emblemDot = k.emblemDot;
        brandName = k.brandName;
        codeText = k.codeText;
        error = k.error;
        buttonCorner = k.buttonCorner;
        cardCorner = k.cardCorner;
        lineWidth = k.lineWidth;
        buttonHeight = k.buttonHeight;
        textFamily = k.textFamily;
        codeFamily = k.codeFamily;
        overlineCode = k.overlineCode;
    }

    /**
     * To define a new theme: fill in the fields and call build(). The defaults are those of the first dark theme
     * (VOLT).
     */
    public static final class Builder {
        public boolean dark = true;
        public Product product = Product.CORE;
        public int background = 0xFF101010;
        public int backgroundSoft = 0xFF1A1A1A;
        public int text = 0xFFF2F2F2;
        public int textStrong = 0xFFFFFFFF;
        public int textSecondary = 0xFFBDBDBD;
        public int textMuted = 0xFF8B949E;
        public int line = 0xFF3D3A39;
        public int accent = 0xFF00D992;
        public int accentSoft = 0xFF2FD6A1;
        public int accentDeep = 0xFF10B981;
        public int onAccent = 0xFF101010;
        public int emblem = 0xFFFFFFFF;
        public int emblemDot = 0xFF00D992;
        public int brandName = 0xFF00D992;
        public int codeText = 0xFFF5F6F7;
        public int error = 0xFFF87171;
        public int buttonCorner = 6;
        public int cardCorner = 8;
        public int lineWidth = 1;
        public int buttonHeight = 44;
        public String textFamily = "inter";
        public String codeFamily = "monospace";
        public boolean overlineCode = true;

        public Theme build() {
            return new Theme(this);
        }
    }

    /** The first dark theme; kept as an example of a theme definition. */
    public static final Theme VOLT = new Builder().build();

    /**
     * Goze: the dark background is pure black (logo; saves battery on OLED), the light background white; the dot is
     * turquoise in both.
     */
    public static Theme goze(boolean dark, Product u) {
        Builder k = new Builder();
        k.dark = dark;
        k.product = u;
        k.overlineCode = false;
        k.emblemDot = TURQUOISE;
        if (dark) {
            k.background = DARK_BACKGROUND;
            k.backgroundSoft = 0xFF141616;
            k.line = 0xFF2A2E2F;
            k.text = 0xFFE8EAEA;
            k.textStrong = 0xFFFFFFFF;
            k.textSecondary = 0xFFB3B8B9;
            k.textMuted = 0xFF858B8C;
            k.codeText = 0xFFE8EAEA;
            k.error = 0xFFF87171;
            k.emblem = 0xFFFFFFFF;
            k.accent = TURQUOISE;          // white text on turquoise is not readable (2.2:1): black text
            k.onAccent = DARK_BACKGROUND;
            k.accentSoft = TURQUOISE;
            k.accentDeep = TURQUOISE;
            k.brandName = TURQUOISE;
        } else {
            k.background = LIGHT_BACKGROUND;
            k.backgroundSoft = 0xFFF3F5F5;
            k.line = 0xFFE2E6E6;
            k.text = 0xFF0A0A0A;
            k.textStrong = DARK_BACKGROUND;
            k.textSecondary = 0xFF454B4C;
            k.textMuted = 0xFF686F70;
            k.codeText = 0xFF0A0A0A;
            k.error = 0xFFDC2626;
            k.emblem = DARK_BACKGROUND;
            k.accent = DARK_BACKGROUND;       // a turquoise button does not stand out on white: black button, white text
            k.onAccent = LIGHT_BACKGROUND;
            k.accentSoft = DEEP_TURQUOISE;
            k.accentDeep = DEEP_TURQUOISE;
            k.brandName = DEEP_TURQUOISE;
        }
        return k.build();
    }

    private static Theme selected;

    /** Called at the start of an activity (Ui.activity). Switching to another theme is done only here. */
    public static Theme select(Context c) {
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        String name = c instanceof Activity ? c.getClass().getName() : c.getPackageName();
        selected = goze(night == Configuration.UI_MODE_NIGHT_YES, Product.fromPackage(name));
        return selected;
    }

    /** The theme used by the app (the dark Goze theme if select() was not called). */
    public static Theme active() {
        return selected != null ? selected : goze(true, Product.CORE);
    }
}
