package core.goze.theme;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * Lays its children side by side from the start, and continues on a new line when the next one does not fit: with a
 * large font a row of buttons wraps instead of squeezing the last one into a column of letters. Right to left as well.
 */
public final class WrapRow extends ViewGroup {
    private final int gapX, gapY;

    public WrapRow(Context c, int gapX, int gapY) {
        super(c);
        this.gapX = gapX;
        this.gapY = gapY;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        boolean bounded = MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED;
        int room = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, lineHeight = 0, widest = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            LayoutParams p = v.getLayoutParams();
            v.measure(getChildMeasureSpec(bounded ? MeasureSpec.makeMeasureSpec(Math.max(0, room), MeasureSpec.AT_MOST)
                            : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0, p.width),
                    getChildMeasureSpec(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0, p.height));
            int w = v.getMeasuredWidth();
            if (x > 0 && bounded && x + gapX + w > room) {
                y += lineHeight + gapY;
                x = 0;
                lineHeight = 0;
            }
            if (x > 0) x += gapX;
            x += w;
            lineHeight = Math.max(lineHeight, v.getMeasuredHeight());
            widest = Math.max(widest, x);
        }
        setMeasuredDimension(resolveSize(widest + getPaddingLeft() + getPaddingRight(), widthSpec),
                resolveSize(y + lineHeight + getPaddingTop() + getPaddingBottom(), heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int room = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, lineHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
            if (x > 0 && x + gapX + w > room) {
                y += lineHeight + gapY;
                x = 0;
                lineHeight = 0;
            }
            if (x > 0) x += gapX;
            int left = rtl ? r - l - getPaddingRight() - x - w : getPaddingLeft() + x;
            v.layout(left, getPaddingTop() + y, left + w, getPaddingTop() + y + h);
            x += w;
            lineHeight = Math.max(lineHeight, h);
        }
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
