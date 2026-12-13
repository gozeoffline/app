package core.goze.ask;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import core.goze.R;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/**
 * Writes the question and the answer to an A4 PDF (with Android's PdfDocument; no internet, no extra library). Paper is
 * white, so Goze's light theme is used whatever the theme of the screen is; formatting comes from Markdown.
 */
final class PdfWriter {
    private static final int WIDTH = 595, HEIGHT = 842; // A4, in points
    private static final int MARGIN = 56;
    private static final int FOOTER_SPACE = 40;

    private final Context c;
    private final Theme t = Theme.goze(false, Theme.Product.ASK);
    private final PdfDocument document = new PdfDocument();
    private final TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private PdfDocument.Page page;
    private Canvas canvas;
    private int pageNumber;
    private float y;

    private PdfWriter(Context c) {
        this.c = c;
        body.setTypeface(Ui.typeface(c, 400, false));
        body.setTextSize(11);
        body.setColor(t.text);
    }

    static void write(Context c, String title, String question, String answer, OutputStream output) throws IOException {
        PdfWriter p = new PdfWriter(c);
        try {
            p.newPage();
            // As in the logo: GÖZE in capitals; the name of the tool is in the app's language.
            p.text("GÖZE " + Theme.Product.ASK.name(c).toUpperCase(Locale.getDefault()) + " · "
                    + new SimpleDateFormat("d MMMM yyyy HH:mm", Locale.getDefault())
                    .format(new Date()), 8, 600, p.t.textMuted, 1.6f);
            p.space(6);
            p.text(title, 18, 700, p.t.textStrong, 1.25f);
            p.space(18);
            if (question != null) {
                p.text("SORU", 8, 600, p.t.textMuted, 1.6f);
                p.space(4);
                p.text(question, 11, 600, p.t.textStrong, 1.45f);
                p.space(16);
            }
            p.text("CEVAP", 8, 600, p.t.textMuted, 1.6f);
            p.space(4);
            p.draw(p.layout(Markdown.format(c, answer, p.t), p.body, 1.45f));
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
        canvas.drawText(c.getString(R.string.pdf_footer),
                MARGIN, HEIGHT - 24, footer);
        String no = String.valueOf(pageNumber);
        canvas.drawText(no, WIDTH - MARGIN - footer.measureText(no), HEIGHT - 24, footer);
    }

    private void space(float pt) {
        y += pt;
    }

    private void text(String s, float size, int weight, int color, float range) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Ui.typeface(c, weight, false));
        p.setTextSize(size);
        p.setColor(color);
        draw(layout(s, p, range));
    }

    private StaticLayout layout(CharSequence s, TextPaint p, float range) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, WIDTH - 2 * MARGIN)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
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
