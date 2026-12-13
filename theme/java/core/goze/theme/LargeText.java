package core.goze.theme;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.BreakIterator;

/**
 * A text to be read from a distance: as large as its place allows without breaking a word. If it does not fit at the
 * smallest size either, it scrolls; nothing is ever cut.
 */
@SuppressLint("ViewConstructor") // never created from XML
public final class LargeText extends ScrollView {
    private static final float SMALLEST = 22, LINE = 1.15f;

    public final TextView text;
    /** Same look as text, but on no screen: trying out sizes on it triggers no new layout. */
    private final TextView ruler;
    private final float smallest, largest, remarkSize; // px

    /**
     * c: in the language of the text ({@link Ui#inLanguage}), whose font scale may be limited; fontScale: the one the
     * user has set, which is respected here; largestSp: for a text with much room.
     */
    public LargeText(Context c, float fontScale, float largestSp) {
        super(c);
        text = view(c);
        ruler = view(c);
        ruler.setLayoutParams(new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        float sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1, c.getResources().getDisplayMetrics());
        float density = c.getResources().getDisplayMetrics().density;
        // never smaller than ordinary text on the other screens
        smallest = Math.max(SMALLEST * sp, Theme.Style.BODY.size * fontScale * density);
        largest = Math.max(smallest, largestSp * sp);
        remarkSize = Theme.Style.BODY_S.size * sp;
        setFillViewport(true);
        setScrollbarFadingEnabled(false); // shows that there is more
        addView(text, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @SuppressLint("WrongConstant") // lint knows only the names of these constants in LineBreaker (Android 10)
    private static TextView view(Context c) {
        TextView v = Ui.label(c, Theme.Style.DISPLAY_S);
        v.setTextColor(Ui.t().textStrong);
        v.setLineSpacing(0, LINE);
        v.setGravity(Gravity.CENTER);
        v.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);
        v.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        return v;
    }

    public void setText(CharSequence s) {
        setText("", s);
    }

    /** remark: a short small line above the text that scrolls with it; may be empty. */
    public void setText(CharSequence remark, CharSequence s) {
        SpannableStringBuilder all = new SpannableStringBuilder(remark);
        if (remark.length() > 0) {
            all.append('\n');
            all.setSpan(new AbsoluteSizeSpan((int) remarkSize), 0, all.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            all.setSpan(new ForegroundColorSpan(Ui.t().textMuted), 0, all.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        all.append(s);
        if (all.toString().contentEquals(text.getText())) return;
        text.setText(all);
        scrollTo(0, 0);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int height = MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom();
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED && width > 0 && height > 0) {
            float size = fitting(width, height);
            if (Math.abs(size - text.getTextSize()) >= 0.5f) text.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private float fitting(int width, int height) {
        ruler.setText(text.getText());
        float low = smallest, high = largest;
        if (fits(high, width, height)) return high;
        while (high - low > 1) {
            float middle = (low + high) / 2;
            if (fits(middle, width, height)) low = middle;
            else high = middle;
        }
        return low;
    }

    private boolean fits(float size, int width, int height) {
        ruler.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        CharSequence all = ruler.getText(); // with the size of the remark
        String s = all.toString();
        // where this language may break a line; not only at spaces (Thai, Chinese, Japanese)
        BreakIterator lines = BreakIterator.getLineInstance(
                ruler.getResources().getConfiguration().getLocales().get(0));
        lines.setText(s);
        for (int a = lines.first(), b = lines.next(); b != BreakIterator.DONE; a = b, b = lines.next()) {
            int end = b;
            while (end > a && Character.isWhitespace(s.charAt(end - 1))) end--;
            if (Layout.getDesiredWidth(all, a, end, ruler.getPaint()) > width) return false;
        }
        ruler.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return ruler.getMeasuredHeight() <= height;
    }
}
