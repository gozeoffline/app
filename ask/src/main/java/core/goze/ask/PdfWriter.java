package core.goze.ask;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristic;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;

import java.io.IOException;
import java.io.OutputStream;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Date;
import java.util.Locale;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.Theme;
import core.goze.theme.Ui;

/**
 * Writes the question and the answer to an A4 PDF (with Android's PdfDocument; no internet, no extra library). Paper is
 * white, so Goze's light theme is used whatever the theme of the screen is; formatting comes from Markdown.
 */
final class PdfWriter {
    private static final int WIDTH = 595, HEIGHT = 842; // A4, in points
    private static final int MARGIN = 56;
    private static final int FOOTER_SPACE = 40;

    private final Context c;
    private final boolean rtl;
    private final Theme t = Theme.goze(false, Theme.Product.ASK);
    private final PdfDocument document = new PdfDocument();
    private final TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private PdfDocument.Page page;
    private Canvas canvas;
    private int pageNumber;
    private float y;

    private PdfWriter(Context c) {
        this.c = c;
        rtl = AppLanguage.active(c).isRightToLeft();
        body.setTypeface(Ui.typeface(c, 400, false));
        body.setTextSize(11);
        body.setColor(t.text);
    }

    private static String upperCase(Context c, int text) {
        return c.getString(text).toUpperCase(Locale.getDefault());
    }

    static void write(Context c, String title, String question, String answer, OutputStream output) throws IOException {
        PdfWriter p = new PdfWriter(c);
        try {
            p.newPage();
            // As in the logo: GÖZE in capitals; the name of the tool is in the app's language.
            p.label("GÖZE " + Theme.Product.ASK.name(c).toUpperCase(Locale.getDefault()) + " · "
                    + DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, Locale.getDefault())
                    .format(new Date()));
            p.space(6);
            p.text(title, 18, 700, p.t.textStrong, 1.25f);
            p.space(18);
            if (question != null) {
                p.label(upperCase(c, R.string.ask_question_title));
                p.space(4);
                p.text(question, 11, 600, p.t.textStrong, 1.45f);
                p.space(16);
            }
            p.label(upperCase(c, R.string.ask_answer_title));
            p.space(4);
            p.draw(p.layout(Markdown.format(c, answer, p.t), p.body, 1.45f, TextDirectionHeuristics.FIRSTSTRONG_LTR));
            p.document.finishPage(p.page);
            p.document.writeTo(output);
        } finally {
            p.document.close();
        }
    }

    private void newPage() {
        if (page != null) document.finishPage(page);
        pageNumber++;
        page = document.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, pageNumber).create());
        canvas = page.getCanvas();
        y = MARGIN;
        // Footer: page number and warning.
        TextPaint footer = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        footer.setTypeface(Ui.typeface(c, 400, false));
        footer.setTextSize(7.5f);
        footer.setColor(t.textMuted);
        canvas.save();
        canvas.translate(MARGIN, HEIGHT - 24 + footer.ascent());
        layout(c.getString(R.string.pdf_footer), footer, 1.2f, interfaceDirection()).draw(canvas);
        canvas.restore();
        footer.setTextAlign(rtl ? Paint.Align.LEFT : Paint.Align.RIGHT);
        canvas.drawText(NumberFormat.getIntegerInstance().format(pageNumber), rtl ? MARGIN : WIDTH - MARGIN,
                HEIGHT - 24, footer);
    }

    private TextDirectionHeuristic interfaceDirection() {
        return rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR;
    }

    private void space(float pt) {
        y += pt;
    }

    /** A small heading in the language of the app. Its direction is that of the app, also if it starts with "GÖZE". */
    private void label(String s) {
        text(s, 8, 600, t.textMuted, 1.6f, interfaceDirection());
    }

    /** Text of the chat: its first letter decides the direction. */
    private void text(String s, float size, int weight, int color, float range) {
        text(s, size, weight, color, range, TextDirectionHeuristics.FIRSTSTRONG_LTR);
    }

    private void text(String s, float size, int weight, int color, float range, TextDirectionHeuristic direction) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Ui.typeface(c, weight, false));
        p.setTextSize(size);
        p.setColor(color);
        draw(layout(s, p, range, direction));
    }

    private StaticLayout layout(CharSequence s, TextPaint p, float range, TextDirectionHeuristic direction) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, WIDTH - 2 * MARGIN)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(direction)
                .setLineSpacing(0, range)
                .setIncludePad(false)
                .build();
    }

    /** Splits the lines into pages: a line that does not fit moves to the next page. */
    private void draw(StaticLayout l) {
        float limit = HEIGHT - MARGIN - FOOTER_SPACE + 24;
        int line = 0;
        while (line < l.getLineCount()) {
            int last = line;
            while (last < l.getLineCount() && l.getLineBottom(last) - l.getLineTop(line) <= limit - y) last++;
            if (last == line) {
                if (y > MARGIN) {
                    newPage();
                    continue;
                }
                last = line + 1; // a single line taller than a page: left as it is
            }
            float height = l.getLineBottom(last - 1) - l.getLineTop(line);
            canvas.save();
            canvas.clipRect(MARGIN, y, WIDTH - MARGIN, y + height);
            canvas.translate(MARGIN, y - l.getLineTop(line));
            l.draw(canvas);
            canvas.restore();
            y += height;
            line = last;
            if (line < l.getLineCount()) newPage();
        }
    }
}
