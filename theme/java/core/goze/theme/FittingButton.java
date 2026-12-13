package core.goze.theme;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.TypedValue;
import android.widget.Button;

/**
 * A button for a narrow place: long words make the letters a little smaller instead of being broken in the middle, and
 * the text takes at most two lines if it can. The words are never cut off.
 */
@SuppressLint("ViewConstructor")
public final class FittingButton extends Button {
    /** Parts of the size from the style. Down to ONE_LINE, one line is worth smaller letters. */
    private static final float ONE_LINE = 0.8f, SMALLEST = 0.7f, STEP = 0.05f;

    private float full; // px

    public FittingButton(Context c, Ui.Kind kind, Theme.Style style, CharSequence text) {
        super(c, null, 0, 0);
        setText(text);
        Ui.setButtonKind(this, kind);
        ColorStateList color = getTextColors();
        Ui.style(this, style);
        setTextColor(color);
        full = getTextSize();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        if (full > 0 && MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY && width > 0) {
            float part = 1;
            while (part > ONE_LINE && !fits(full * part, width, 1)) part -= STEP;
            if (!fits(full * part, width, 1)) {
                part = 1;
                while (part > SMALLEST && !fits(full * part, width, 2)) part -= STEP;
            }
            if (Math.abs(full * part - getTextSize()) >= 0.1f) {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, full * part);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private boolean fits(float size, int width, int lines) {
        TextPaint paint = new TextPaint(getPaint());
        paint.setTextSize(size);
        CharSequence s = getText();
        int start = 0;
        for (int i = 0; i <= s.length(); i++) {
            // only spaces count: Japanese may break a line inside a word, which is hard to read on a button
            if (i < s.length() && s.charAt(i) != ' ') continue;
            if (Layout.getDesiredWidth(s, start, i, paint) > width) return false;
            start = i + 1;
        }
        return StaticLayout.Builder.obtain(s, 0, s.length(), paint, width).build().getLineCount() <= lines;
    }
}
