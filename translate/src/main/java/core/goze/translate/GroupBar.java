package core.goze.translate;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

import core.goze.theme.Theme;
import core.goze.theme.Ui;

/**
 * The names of the phrase groups in one line that stays above the list. A touch brings the group to the top of the list,
 * so that nobody has to scroll through the other groups in an emergency.
 */
final class GroupBar {
    /** ScrollView moves for 250 ms. */
    private static final int ARRIVED_MS = 300;

    /** Goes above the list. */
    final HorizontalScrollView view;
    private final LinearLayout row;
    private final ScrollView scroll;
    /** The headings in the list, in the order of the buttons. */
    private final List<View> headings = new ArrayList<>();

    GroupBar(Context c, ScrollView scroll, Phrases phrases, String tag) {
        this.scroll = scroll;
        row = new LinearLayout(c);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (Phrases.Section s : phrases.sections) {
            final int i = row.getChildCount();
            Button b = Ui.button(c, Ui.Kind.CHIP, s.title(tag));
            b.setSingleLine(true);
            // looks like a chip, but is as high as a finger needs it
            int inset = Ui.dp(c, Theme.XS);
            b.setBackground(new InsetDrawable(b.getBackground(), 0, inset, 0, inset));
            b.setPadding(Ui.dp(c, Theme.M), inset, Ui.dp(c, Theme.M), inset);
            b.setMinHeight(Ui.dp(c, Theme.TOUCH));
            b.setMinimumWidth(Ui.dp(c, Theme.TOUCH));
            b.setOnClickListener(v -> jump(i));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) p.setMarginStart(Ui.dp(c, Theme.S));
            row.addView(b, p);
        }
        view = new HorizontalScrollView(c);
        view.setHorizontalScrollBarEnabled(false);
        view.setHorizontalFadingEdgeEnabled(true); // shows that there is more
        view.setFadingEdgeLength(Ui.dp(c, Theme.XL));
        view.addView(row);
    }

    /** Before the list is filled (again). */
    void clear() {
        headings.clear();
    }

    /** The heading of the next group. */
    void add(View heading) {
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        headings.add(heading);
    }

    private void jump(int group) {
        View heading = headings.get(group);
        Rect place = new Rect(0, 0, heading.getWidth(), heading.getHeight());
        scroll.offsetDescendantRectToMyCoords(heading, place);
        scroll.smoothScrollTo(0, place.top); // also ends a movement that is still going on
        // a screen reader goes on reading there, once the heading is on the screen; without one this does nothing
        heading.postDelayed(() -> heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
                null), ARRIVED_MS);
    }
}
