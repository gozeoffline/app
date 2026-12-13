package core.goze.theme;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.ReplacementSpan;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import core.goze.LanguageActivity;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/** Applies the theme tokens to Android views. Screens use these helpers instead of colors and sizes. */
public final class Ui {
    public enum Kind { PRIMARY, OUTLINED, GHOST, CHIP }

    private static final Map<String, Typeface> TYPEFACES = new HashMap<>();

    private Ui() {
    }

    public static Theme t() {
        return Theme.active();
    }

    public static int dp(Context c, float x) {
        return Math.round(x * c.getResources().getDisplayMetrics().density);
    }

    // ---------------------------------------------------------------- activity

    /** Call BEFORE super.onCreate: base theme, window background, system bars. */
    public static void activity(Activity a) {
        AppLanguage.moveOldChoice(a);
        AppLanguage.apply(a);
        Theme t = Theme.select(a);
        watchTheme(a);
        a.setTheme(t.dark ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
        Window w = a.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(t.background));
        w.setStatusBarColor(t.background);
        // Android 7–8.0 draws the navigation buttons white only
        w.setNavigationBarColor(!t.dark && Build.VERSION.SDK_INT < 27 ? Color.BLACK : t.background);
        if (!t.dark) {
            int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    private static boolean watching;

    /**
     * In one APK, Ask, Translate and the home screen may use different products, while the selected theme is a single
     * static one. The screen that comes to the front selects the theme again; otherwise a screen the user returns to
     * would build new views in the colors of the previous one.
     */
    private static void watchTheme(Activity a) {
        if (watching) return;
        watching = true;
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity x) {
                Theme.select(x);
                if (AppLanguage.isOutdated(x)) {
                    x.recreate();
                } else if (!x.getWindow().isFloating() && !(x instanceof LanguageActivity) && AppLanguage.mustAsk(x)) {
                    x.startActivity(LanguageActivity.firstRun(x));
                }
            }

            @Override
            public void onActivityCreated(Activity x, Bundle b) {
            }

            @Override
            public void onActivityStarted(Activity x) {
            }

            @Override
            public void onActivityPaused(Activity x) {
            }

            @Override
            public void onActivityStopped(Activity x) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity x, Bundle b) {
            }

            @Override
            public void onActivityDestroyed(Activity x) {
            }
        });
    }

    /** For an activity that looks like a window (for example the text selection menu); call BEFORE super.onCreate. */
    public static void setUpDialogActivity(Activity a) {
        AppLanguage.apply(a);
        Theme t = Theme.select(a);
        a.setTheme(t.dark ? android.R.style.Theme_Material_Dialog_NoActionBar
                : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        a.getWindow().setBackgroundDrawable(shape(a, t.background, t.line, t.cardCorner));
    }

    /** Padding of the root view for the system bars and the keyboard (Android 15+ draws edge to edge). */
    public static void applyInsets(View root) {
        final int left = root.getPaddingLeft(), top = root.getPaddingTop();
        final int right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets all) {
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets i = all.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    v.setPadding(left + i.left, top + i.top, right + i.right, bottom + i.bottom);
                } else {
                    v.setPadding(left + all.getSystemWindowInsetLeft(), top + all.getSystemWindowInsetTop(),
                            right + all.getSystemWindowInsetRight(), bottom + all.getSystemWindowInsetBottom());
                }
                return all;
            }
        });
    }

    /**
     * A context for a part of the screen that somebody reads in another language: texts, direction and letter shapes
     * follow that language. Controls in little space would leave no room for the content with a very large system font,
     * so it counts here only up to maxFontScale.
     */
    public static Context inLanguage(Activity a, AppLocale l, float maxFontScale) {
        Configuration k = new Configuration();
        k.setLocale(l.locale());
        k.fontScale = Math.min(maxFontScale, a.getResources().getConfiguration().fontScale);
        ContextThemeWrapper c = new ContextThemeWrapper(a, t().dark ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
        c.applyOverrideConfiguration(k);
        return c;
    }

    // ---------------------------------------------------------------- text

    /** weight: 400, 600, 700 (500 → 600). The system typeface if the file is missing. */
    public static Typeface typeface(Context c, int weight, boolean code) {
        Theme t = t();
        if (code) {
            return Typeface.create(t.codeFamily, weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        }
        int w = weight <= 400 ? 400 : weight <= 600 ? 600 : 700;
        String path = "fonts/" + t.textFamily + "_" + w + ".ttf";
        synchronized (TYPEFACES) {
            Typeface y = TYPEFACES.get(path);
            if (y == null) {
                try {
                    y = Typeface.createFromAsset(c.getAssets(), path);
                } catch (RuntimeException e) {
                    y = Typeface.create("sans-serif", w >= 600 ? Typeface.BOLD : Typeface.NORMAL);
                }
                TYPEFACES.put(path, y);
            }
            return y;
        }
    }

    public static TextView label(Context c, Theme.Style s) {
        TextView v = new TextView(c);
        style(v, s);
        return v;
    }

    public static TextView label(Context c, Theme.Style s, CharSequence text) {
        TextView v = label(c, s);
        v.setText(text);
        return v;
    }

    /**
     * Text whose language may differ from the interface (chat, translation, phrase, address): direction from the first
     * letter.
     */
    public static void useContentDirection(TextView v) {
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
    }

    /**
     * An isolated piece (file name, size, address), so that its direction does not get mixed up in a right-to-left
     * sentence.
     */
    public static String isolate(String s) {
        return "\u2068" + s + "\u2069";
    }

    /**
     * Makes a one-line text smaller (down to 60 %) instead of cutting it: titles are longer in some languages, with a
     * large system font or on a narrow screen.
     */
    private static void shrinkToFit(final TextView v) {
        final float size = v.getTextSize();
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                int width = r - l - v.getPaddingLeft() - v.getPaddingRight();
                if (width <= 0) return;
                TextPaint p = new TextPaint(v.getPaint());
                p.setTextSize(size);
                float needed = Layout.getDesiredWidth(v.getText(), p);
                final float fitting = size * Math.max(0.6f, Math.min(1f, (width - 1) / needed));
                if (Math.abs(fitting - v.getTextSize()) < 0.5f) return;
                v.post(new Runnable() { // the size cannot change while the screen is being laid out
                    @Override
                    public void run() {
                        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, fitting);
                    }
                });
            }
        });
    }

    /** Size, weight, line height, letter spacing, direction (interface language) and default color. */
    public static void style(TextView v, Theme.Style s) {
        Context c = v.getContext();
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, s.size);
        v.setTypeface(typeface(c, s.weight, s == Theme.Style.OVERLINE ? t().overlineCode : s.code));
        float scale = c.getResources().getDisplayMetrics().scaledDensity;
        if (Build.VERSION.SDK_INT >= 28) {
            v.setLineHeight(Math.round(s.line * scale));
        } else {
            v.setLineSpacing(0f, Math.max(1f, s.line / (s.size * 1.2f)));
        }
        v.setLetterSpacing(AppLanguage.active(c).isJoined() ? 0f : s.letterSpacing / s.size);
        // an Arabic sentence that starts with "Goze" must run from right to left too; for content see
        // useContentDirection
        // (TEXT_DIRECTION_LOCALE depends on the locale of the process, which may change after the screen is built)
        if (!(v instanceof EditText)) {
            v.setTextDirection(AppLanguage.active(c).isRightToLeft()
                    ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        }
        v.setAllCaps(s.upperCase);
        v.setTextColor(t().text);
        v.setLinkTextColor(t().accentDeep);
        v.setHighlightColor((t().accentSoft & 0x00FFFFFF) | 0x55000000);
    }

    // ---------------------------------------------------------------- shapes

    public static GradientDrawable shape(Context c, int fill, int border, float cornerDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        if (border != Color.TRANSPARENT) g.setStroke(dp(c, t().lineWidth), border);
        g.setCornerRadius(dp(c, cornerDp));
        return g;
    }

    private static Drawable ripple(Context c, Drawable content, float cornerDp, int ripple) {
        return new RippleDrawable(ColorStateList.valueOf(ripple), content,
                shape(c, Color.WHITE, Color.TRANSPARENT, cornerDp));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // ---------------------------------------------------------------- components

    public static Button button(Context c, Kind kind, CharSequence text) {
        Button b = new Button(c, null, 0, 0); // without the default Material button style
        b.setText(text);
        setButtonKind(b, kind);
        return b;
    }

    /** Changes the kind of a button (for example Send ↔ Stop). */
    public static void setButtonKind(Button b, Kind kind) {
        Context c = b.getContext();
        Theme t = t();
        b.setStateListAnimator(null);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        if (kind == Kind.CHIP) {
            style(b, Theme.Style.BODY_S);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(dp(c, Theme.M), dp(c, Theme.XS), dp(c, Theme.M), dp(c, Theme.XS));
            b.setBackground(ripple(c, shape(c, t.background, t.line, 9999), 9999, withAlpha(t.text, 0x22)));
            b.setTextColor(t.text);
            return;
        }
        style(b, Theme.Style.BUTTON);
        b.setMinHeight(dp(c, t.buttonHeight));
        b.setMinimumHeight(dp(c, t.buttonHeight));
        b.setPadding(dp(c, Theme.L), dp(c, Theme.M), dp(c, Theme.L), dp(c, Theme.M));
        switch (kind) {
            case PRIMARY:
                b.setBackground(ripple(c, shape(c, t.accent, Color.TRANSPARENT, t.buttonCorner), t.buttonCorner,
                        withAlpha(t.onAccent, 0x33)));
                b.setTextColor(t.onAccent);
                break;
            case OUTLINED:
                b.setBackground(ripple(c, shape(c, t.background, t.line, t.buttonCorner), t.buttonCorner,
                        withAlpha(t.text, 0x22)));
                b.setTextColor(t.text);
                break;
            default: // GHOST
                b.setBackground(ripple(c, shape(c, Color.TRANSPARENT, Color.TRANSPARENT, t.buttonCorner),
                        t.buttonCorner, withAlpha(t.accentSoft, 0x33)));
                b.setTextColor(t.accentSoft);
                break;
        }
    }

    /**
     * A square button with only an icon (for example the microphone); the icon is theme/res/drawable/icon_{name}.xml.
     */
    public static ImageButton iconButton(Context c, String name, CharSequence description) {
        ImageButton b = new ImageButton(c, null, 0, 0);
        icon(b, name, description);
        b.setScaleType(ImageView.ScaleType.CENTER);
        // Same height as a button with text: 24 dp icon + M space on both sides (like a 24 dp line of text + M space).
        int space = dp(c, Theme.M);
        b.setPadding(space, space, space, space);
        b.setMinimumWidth(dp(c, t().buttonHeight));
        b.setMinimumHeight(dp(c, t().buttonHeight));
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setIconButtonKind(b, Kind.OUTLINED);
        return b;
    }

    /** An icon next to the text of a button (20 dp, in the color of the text). */
    public static Drawable smallIcon(Context c, String name) {
        Drawable d = c.getDrawable(c.getResources().getIdentifier("icon_" + name, "drawable", c.getPackageName())).mutate();
        d.setTint(t().text);
        return d;
    }

    /** Text with an icon in front (20 dp, in the given color): the icon stays next to the words in every direction. */
    public static CharSequence withIcon(Context c, String icon, int color, CharSequence text) {
        Drawable d = smallIcon(c, icon);
        d.setTint(color);
        d.setBounds(0, 0, dp(c, 20), dp(c, 20));
        SpannableStringBuilder s = new SpannableStringBuilder("\uFFFC");
        s.setSpan(new InlineIcon(d), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text.length() == 0 ? s : s.append("\u00A0 ").append(text);
    }

    /** An icon in the middle of the line; Android's own way of doing this exists only since Android 10. */
    private static final class InlineIcon extends ReplacementSpan {
        private final Drawable icon;

        InlineIcon(Drawable icon) {
            this.icon = icon;
        }

        @Override
        public int getSize(Paint p, CharSequence text, int start, int end, Paint.FontMetricsInt m) {
            if (m != null) p.getFontMetricsInt(m); // the height of the line if there is no other text in it
            return icon.getBounds().width();
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                         Paint p) {
            Paint.FontMetricsInt m = p.getFontMetricsInt();
            canvas.save();
            canvas.translate(x, y + (m.ascent + m.descent - icon.getBounds().height()) / 2f);
            icon.draw(canvas);
            canvas.restore();
        }
    }

    /** Sets the text of a button or label with an icon; screen readers hear only the words. */
    public static void iconText(TextView v, String icon, CharSequence text) {
        v.setText(withIcon(v.getContext(), icon, v.getCurrentTextColor(), text));
        v.setContentDescription(text);
    }

    /** Changes the icon of an icon button (for example send ↔ stop); the description is for screen readers. */
    public static void icon(ImageButton b, String name, CharSequence description) {
        Context c = b.getContext();
        int id = c.getResources().getIdentifier("icon_" + name, "drawable", c.getPackageName());
        if (id != 0) b.setImageDrawable(c.getDrawable(id).mutate());
        b.setContentDescription(description);
        if (Build.VERSION.SDK_INT >= 26) b.setTooltipText(description); // the name appears on a long press
    }

    /**
     * PRIMARY: filled with the accent color (for example while listening); CHIP: small, pill-shaped; GHOST: without a
     * border; OUTLINED.
     */
    public static void setIconButtonKind(ImageButton b, Kind kind) {
        Context c = b.getContext();
        Theme t = t();
        if (kind == Kind.CHIP) {
            // 20 dp icon + S space: a 36 dp touch area, on the same line as CHIP pills with text.
            int space = dp(c, Theme.S);
            b.setPadding(space, space, space, space);
            b.setMinimumWidth(0);
            b.setMinimumHeight(0);
            b.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int size = dp(c, 20) + 2 * space;
            b.setLayoutParams(new LinearLayout.LayoutParams(size + dp(c, Theme.S), size));
            b.setBackground(ripple(c, shape(c, t.background, t.line, 9999), 9999, withAlpha(t.text, 0x22)));
            b.setColorFilter(t.textSecondary);
            return;
        }
        if (kind == Kind.PRIMARY) {
            b.setBackground(ripple(c, shape(c, t.accent, Color.TRANSPARENT, t.buttonCorner), t.buttonCorner,
                    withAlpha(t.onAccent, 0x33)));
            b.setColorFilter(t.onAccent);
        } else if (kind == Kind.GHOST) {
            b.setBackground(ripple(c, shape(c, Color.TRANSPARENT, Color.TRANSPARENT, t.buttonCorner), t.buttonCorner,
                    withAlpha(t.accentSoft, 0x33)));
            b.setColorFilter(t.accentSoft);
        } else {
            b.setBackground(ripple(c, shape(c, t.background, t.line, t.buttonCorner), t.buttonCorner,
                    withAlpha(t.text, 0x22)));
            b.setColorFilter(t.text);
        }
    }

    private static WeakReference<View> lastHint;

    /**
     * Shows briefly what happened after a tap (for example "Copied"): a small pill in contrasting colors above the
     * button; it stays long enough to be read (2–4 s, depending on the length of the text) and fades. If the anchor is
     * not on screen, it is centered in the lower third of the screen.
     */
    public static void hint(View anchor, CharSequence text) {
        View root = anchor.getRootView().findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        final FrameLayout border = (FrameLayout) root;
        View old = lastHint != null ? lastHint.get() : null;
        if (old != null && old.getParent() instanceof ViewGroup) ((ViewGroup) old.getParent()).removeView(old);

        Context c = anchor.getContext();
        Theme t = t();
        final TextView v = label(c, Theme.Style.CAPTION_STRONG, text);
        v.setTextColor(t.background);
        v.setBackground(shape(c, t.textStrong, Color.TRANSPARENT, t.buttonCorner));
        v.setPadding(dp(c, Theme.M), dp(c, Theme.S), dp(c, Theme.M), dp(c, Theme.S));
        v.setMaxWidth(border.getWidth() - 2 * dp(c, Theme.L));
        v.measure(View.MeasureSpec.makeMeasureSpec(border.getWidth(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int width = v.getMeasuredWidth(), height = v.getMeasuredHeight();

        int x, y;
        if (anchor != border && anchor.isAttachedToWindow()) {
            int[] k = new int[2], a = new int[2];
            border.getLocationInWindow(k);
            anchor.getLocationInWindow(a);
            x = a[0] - k[0] + anchor.getWidth() / 2 - width / 2;
            y = a[1] - k[1] - height - dp(c, Theme.XS);
            if (y < 0) y = a[1] - k[1] + anchor.getHeight() + dp(c, Theme.XS);
        } else {
            x = (border.getWidth() - width) / 2;
            y = border.getHeight() * 2 / 3;
        }
        x = Math.max(dp(c, Theme.S), Math.min(x, border.getWidth() - width - dp(c, Theme.S)));

        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.gravity = Gravity.TOP | Gravity.LEFT; // i18n-ok: x is a screen coordinate, from the left in RTL too
        p.leftMargin = x; // i18n-ok: as above
        p.topMargin = y;
        v.setAlpha(0f);
        border.addView(v, p);
        lastHint = new WeakReference<View>(v);
        v.animate().alpha(1f).setDuration(150);
        long duration = Math.min(4000, Math.max(2000, 1200 + 60L * text.length()));
        v.postDelayed(new Runnable() {
            @Override
            public void run() {
                v.animate().alpha(0f).setDuration(250).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        border.removeView(v);
                    }
                });
            }
        }, duration);
    }

    /** Disabled look: the design has no separate color for it, so transparency is used. */
    public static void setEnabled(View v, boolean active) {
        v.setEnabled(active);
        v.setAlpha(active ? 1f : 0.45f);
    }

    /**
     * A row of a drop-down picker (Spinner). The Spinner measures the selected row before it is attached, so the row
     * cannot inherit the direction and the text stuck to the left in right-to-left languages. That is why the direction
     * and the alignment are set on the row itself.
     */
    public static View pickerRow(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            style(t, Theme.Style.BODY);
            t.setSingleLine(false);
            t.setMaxLines(1);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            t.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            t.setPadding(dp(v.getContext(), Theme.L), dp(v.getContext(), Theme.M), dp(v.getContext(), Theme.L),
                    dp(v.getContext(), Theme.M));
            // Android's own row has a fixed height that cuts large system fonts
            t.setMinHeight(dp(v.getContext(), Ui.t().buttonHeight));
            if (v.getLayoutParams() != null) v.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
        }
        return v;
    }

    public static EditText input(Context c, CharSequence hint) {
        Theme t = t();
        EditText e = new EditText(c);
        style(e, Theme.Style.BODY);
        // what the user writes decides the direction of the field, but the hint is interface text: with a mark in front,
        // one that starts with "Goze" runs from right to left too
        e.setHint(AppLanguage.active(c).isRightToLeft() ? "\u200F" + hint : hint);
        e.setHintTextColor(t.textMuted);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused},
                shape(c, t.backgroundSoft, t.accentSoft, t.buttonCorner));
        background.addState(new int[]{}, shape(c, t.backgroundSoft, t.line, t.buttonCorner));
        e.setBackground(background);
        e.setPadding(dp(c, Theme.L), dp(c, Theme.M), dp(c, Theme.L), dp(c, Theme.M));
        if (Build.VERSION.SDK_INT >= 29) {
            GradientDrawable cursor = new GradientDrawable();
            cursor.setColor(t.accent);
            cursor.setSize(dp(c, 2), dp(c, 20));
            e.setTextCursorDrawable(cursor);
        }
        return e;
    }

    /** A card without shadow: background, 1 px border, corner radius 8. */
    public static void card(View v) {
        Context c = v.getContext();
        v.setBackground(shape(c, t().background, t().line, t().cardCorner));
        v.setPadding(dp(c, Theme.L), dp(c, Theme.L), dp(c, Theme.L), dp(c, Theme.L));
    }

    /** A card that can be tapped (for example the tools on the home screen): like a card, with a ripple. */
    public static void touchableCard(View v) {
        card(v);
        Context c = v.getContext();
        v.setBackground(ripple(c, shape(c, t().background, t().line, t().cardCorner), t().cardCorner,
                withAlpha(t().text, 0x22)));
    }

    /** One of several choices (language, answer length, package): the selected one has the accent border. */
    public static void choiceCard(View v, final boolean selected) {
        Context c = v.getContext();
        Theme t = t();
        v.setPadding(dp(c, Theme.L), dp(c, Theme.M), dp(c, Theme.L), dp(c, Theme.M));
        v.setBackground(ripple(c, shape(c, selected ? t.backgroundSoft : t.background, selected ? t.accent : t.line,
                t.cardCorner), t.cardCorner, withAlpha(t.text, 0x22)));
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(host, n);
                n.setClassName(RadioButton.class.getName());
                n.setCheckable(true);
                n.setChecked(selected);
            }
        });
    }

    /** Name in a {@link #choiceCard}. */
    public static TextView choiceName(Context c, String name, boolean selected) {
        TextView v = label(c, Theme.Style.BODY_STRONG, selected ? name + "  ✓" : name);
        v.setTextColor(selected ? t().accentSoft : t().textStrong);
        return v;
    }

    /** A box with a soft background (input field, code block, user's bubble). */
    public static void box(View v) {
        Context c = v.getContext();
        v.setBackground(shape(c, t().backgroundSoft, t().line, t().cardCorner));
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(t().line);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(c, t().lineWidth)));
        return v;
    }

    /** A "● text" chip; when on, the dot has the accent color (live state), otherwise it is muted. */
    public static TextView statusChip(Context c, CharSequence text, boolean open) {
        TextView v = label(c, Theme.Style.CAPTION_STRONG);
        statusChip(v, text, open);
        v.setBackground(shape(c, t().background, t().line, 9999));
        v.setPadding(dp(c, Theme.M), dp(c, Theme.XS), dp(c, Theme.M), dp(c, Theme.XS));
        return v;
    }

    public static void statusChip(TextView v, CharSequence text, boolean open) {
        SpannableString s = new SpannableString("●  " + text);
        s.setSpan(new ForegroundColorSpan(open ? t().accent : t().textMuted), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setText(s);
        v.setTextColor(open ? t().text : t().textSecondary);
    }

    // ---------------------------------------------------------------- QR

    /**
     * QR code of a text ({@link QrCode}). Dark modules on a light background whatever the theme is: not every reader
     * recognizes an inverted QR code. 4 modules of quiet zone around it; modules are whole pixels, so they stay sharp.
     */
    public static ImageView qr(Context c, String text, int sizeDp) {
        QrCode q = QrCode.encode(text);
        int n = q.size + 8;
        int scale = Math.max(1, dp(c, sizeDp) / n);
        int k = n * scale;
        int[] p = new int[k * k];
        for (int y = 0; y < k; y++) {
            for (int x = 0; x < k; x++) {
                int mx = x / scale - 4, my = y / scale - 4;
                boolean isDark = mx >= 0 && my >= 0 && mx < q.size && my < q.size && q.isDark(mx, my);
                p[y * k + x] = isDark ? Theme.DARK_BACKGROUND : Theme.LIGHT_BACKGROUND;
            }
        }
        BitmapDrawable d = new BitmapDrawable(c.getResources(), Bitmap.createBitmap(p, k, k, Bitmap.Config.ARGB_8888));
        d.setFilterBitmap(false);
        ImageView v = new ImageView(c);
        v.setImageDrawable(d);
        v.setContentDescription("QR: " + text);
        v.setLayoutParams(new LinearLayout.LayoutParams(k, k));
        return v;
    }

    // ---------------------------------------------------------------- brand

    /** Emblem of the product of the screen. */
    public static ImageView emblem(Context c, int sizeDp) {
        ImageView v = emblem(c, t().product, sizeDp);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        v.setContentDescription(("Goze " + t().product.name(c)).trim());
        return v;
    }

    /**
     * Emblem of a product (theme/res/drawable/emblem_*.xml): lines in the emblem color of the theme, the dot in the
     * middle (emblem_dot.xml, in the same place in every emblem) turquoise. Transparency (fading rings) is kept.
     */
    public static ImageView emblem(Context c, Theme.Product u, int sizeDp) {
        return emblem(c, u.id, sizeDp);
    }

    /**
     * An emblem that is not a product (for example "emergency_talk" → emblem_emergency_talk.xml): same colors, same
     * dot.
     */
    public static ImageView emblem(Context c, String name, int sizeDp) {
        ImageView v = new ImageView(c);
        int id = c.getResources().getIdentifier("emblem_" + name, "drawable", c.getPackageName());
        int dot = c.getResources().getIdentifier("emblem_dot", "drawable", c.getPackageName());
        if (id != 0 && dot != 0) {
            Drawable d = c.getDrawable(id).mutate();
            d.setTint(t().emblem);
            Drawable n = c.getDrawable(dot).mutate();
            n.setTint(t().emblemDot);
            v.setImageDrawable(new LayerDrawable(new Drawable[]{d, n}));
        }
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** "Goze" + product name ("Goze Ask"): Goze in the emblem color, the product name in the accent color. */
    public static TextView brandText(Context c, Theme.Style s) {
        TextView v = label(c, s);
        String name = t().product.name(c);
        SpannableString m = new SpannableString(name.isEmpty() ? "Goze" : "Goze " + name);
        m.setSpan(new ForegroundColorSpan(t().emblem), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!name.isEmpty()) {
            m.setSpan(new ForegroundColorSpan(t().brandName), 5, m.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        v.setText(m);
        return v;
    }

    /** Top bar: emblem + brand text (or a plain title) at the start, actions at the end, a thin line below. */
    public static final class TopBar {
        public final LinearLayout view;
        public final TextView title;
        private final LinearLayout actions;
        private final TextView bottom;

        /** For main screens: emblem and brand text. */
        public TopBar(Context c) {
            this(c, null);
        }

        /** the brand if titleText is null; otherwise a plain title (sub-pages). */
        public TopBar(Context c, CharSequence titleText) {
            view = new LinearLayout(c);
            view.setOrientation(LinearLayout.VERTICAL);
            LinearLayout line = new LinearLayout(c);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPaddingRelative(dp(c, Theme.L), dp(c, Theme.S), dp(c, Theme.S), dp(c, Theme.S));
            if (titleText == null) {
                ImageView a = emblem(c, 28);
                a.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // the title says the same
                LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) a.getLayoutParams();
                ap.setMarginEnd(dp(c, Theme.S + Theme.XXS));
                line.addView(a, ap);
                title = brandText(c, Theme.Style.BRAND);
            } else {
                title = label(c, Theme.Style.DISPLAY_S, titleText);
                title.setTextColor(t().textStrong);
            }
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            shrinkToFit(title);
            line.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            actions = new LinearLayout(c);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(actions);
            view.addView(line);
            bottom = label(c, Theme.Style.BODY_S_STRONG);
            bottom.setTextColor(t().textSecondary);
            bottom.setSingleLine(true);
            bottom.setEllipsize(android.text.TextUtils.TruncateAt.END);
            bottom.setPadding(dp(c, Theme.L), 0, dp(c, Theme.L), dp(c, Theme.S));
            bottom.setVisibility(View.GONE);
            view.addView(bottom);
            view.addView(divider(c));
        }

        /** An icon before a plain title, so that the screen is recognizable without reading it. */
        public void leadingIcon(String name) {
            Context c = view.getContext();
            ImageView v = new ImageView(c);
            v.setImageDrawable(c.getDrawable(c.getResources().getIdentifier("icon_" + name, "drawable",
                    c.getPackageName())).mutate());
            v.setColorFilter(t().accentSoft);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24));
            p.setMarginEnd(dp(c, Theme.S));
            ((LinearLayout) title.getParent()).addView(v, 0, p);
        }

        /** Second line below the bar (for example the title of the open chat); hidden if null or empty. */
        public void setSubtitle(CharSequence text) {
            boolean shown = text != null && text.length() > 0;
            bottom.setText(shown ? text : "");
            bottom.setVisibility(shown ? View.VISIBLE : View.GONE);
        }

        /**
         * An action with only an icon (for example settings); the name is for screen readers and for the hint on a long
         * press.
         */
        public ImageButton iconAction(String icon, CharSequence name, View.OnClickListener d) {
            Context c = view.getContext();
            ImageButton b = iconButton(c, icon, name);
            setIconButtonKind(b, Kind.GHOST);
            b.setOnClickListener(d);
            actions.addView(b);
            return b;
        }

        public Button action(CharSequence name, View.OnClickListener d) {
            Button b = button(view.getContext(), Kind.GHOST, name);
            b.setOnClickListener(d);
            actions.addView(b);
            return b;
        }
    }

    // ---------------------------------------------------------------- dialog

    public static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, t().dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    /** Shows the dialog and fits it to the theme (background, border, button colors). */
    public static AlertDialog show(AlertDialog.Builder k) {
        AlertDialog d = k.create();
        d.show();
        Context c = d.getContext();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(shape(c, t().backgroundSoft, t().line, t().cardCorner));
        }
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button b = d.getButton(which);
            if (b != null) {
                b.setTextColor(t().accentSoft);
                b.setAllCaps(false);
                b.setTypeface(typeface(c, 600, false));
            }
        }
        return d;
    }
}
