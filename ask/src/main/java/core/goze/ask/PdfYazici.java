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
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/**
 * Soruyu ve cevabı A4 PDF'e yazar (Android'in PdfDocument'ı; internet ve ek kütüphane yok). Kâğıt beyaz olduğu
 * için ekran teması ne olursa olsun Goze'nin açık teması kullanılır; Markdown biçimi Bicim'den gelir.
 */
final class PdfYazici {
    private static final int GEN = 595, YUK = 842; // A4, punto
    private static final int KENAR = 56;
    private static final int ALT_BOSLUK = 40;

    private final Context c;
    private final Tema t = Tema.goze(false, Tema.Urun.ASK);
    private final PdfDocument belge = new PdfDocument();
    private final TextPaint govde = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private PdfDocument.Page sayfa;
    private Canvas tuval;
    private int sayfaNo;
    private float y;

    private PdfYazici(Context c) {
        this.c = c;
        govde.setTypeface(Gorunum.yaziTipi(c, 400, false));
        govde.setTextSize(11);
        govde.setColor(t.yazi);
    }

    static void yaz(Context c, String baslik, String soru, String cevap, OutputStream cikis) throws IOException {
        PdfYazici p = new PdfYazici(c);
        try {
            p.yeniSayfa();
            // Logo biçimi: GÖZE büyük harfle; araç adı uygulamanın dilinde.
            p.metin("GÖZE " + Tema.Urun.ASK.ad(c).toUpperCase(Locale.getDefault()) + " · "
                    + new SimpleDateFormat("d MMMM yyyy HH:mm", Locale.getDefault())
                    .format(new Date()), 8, 600, p.t.yaziSoluk, 1.6f);
            p.bosluk(6);
            p.metin(baslik, 18, 700, p.t.yaziGuclu, 1.25f);
            p.bosluk(18);
            if (soru != null) {
                p.metin("SORU", 8, 600, p.t.yaziSoluk, 1.6f);
                p.bosluk(4);
                p.metin(soru, 11, 600, p.t.yaziGuclu, 1.45f);
                p.bosluk(16);
            }
            p.metin("CEVAP", 8, 600, p.t.yaziSoluk, 1.6f);
            p.bosluk(4);
            p.ciz(p.yerlesim(Bicim.bicimle(c, cevap, p.t), p.govde, 1.45f));
            p.belge.finishPage(p.sayfa);
            p.belge.writeTo(cikis);
        } finally {
            p.belge.close();
        }
    }

    private void yeniSayfa() {
        if (sayfa != null) belge.finishPage(sayfa);
        sayfaNo++;
        sayfa = belge.startPage(new PdfDocument.PageInfo.Builder(GEN, YUK, sayfaNo).create());
        tuval = sayfa.getCanvas();
        y = KENAR;
        // Alt bilgi: sayfa ve uyarı.
        TextPaint alt = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        alt.setTypeface(Gorunum.yaziTipi(c, 400, false));
        alt.setTextSize(7.5f);
        alt.setColor(t.yaziSoluk);
        tuval.drawText(c.getString(R.string.pdf_alt),
                KENAR, YUK - 24, alt);
        String no = String.valueOf(sayfaNo);
        tuval.drawText(no, GEN - KENAR - alt.measureText(no), YUK - 24, alt);
    }

    private void bosluk(float pt) {
        y += pt;
    }

    private void metin(String s, float boy, int agirlik, int renk, float aralik) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Gorunum.yaziTipi(c, agirlik, false));
        p.setTextSize(boy);
        p.setColor(renk);
        ciz(yerlesim(s, p, aralik));
    }

    private StaticLayout yerlesim(CharSequence s, TextPaint p, float aralik) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, GEN - 2 * KENAR)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0, aralik)
                .setIncludePad(false)
                .build();
    }

    /** Satırları sayfalara böler: sığmayan satır bir sonraki sayfaya geçer. */
    private void ciz(StaticLayout l) {
        float sinir = YUK - KENAR - ALT_BOSLUK + 24;
        int satir = 0;
        while (satir < l.getLineCount()) {
            int son = satir;
            while (son < l.getLineCount() && l.getLineBottom(son) - l.getLineTop(satir) <= sinir - y) son++;
            if (son == satir) {
                if (y > KENAR) {
                    yeniSayfa();
                    continue;
                }
                son = satir + 1; // sayfadan uzun tek satır: olduğu gibi
            }
            float yuk = l.getLineBottom(son - 1) - l.getLineTop(satir);
            tuval.save();
            tuval.clipRect(KENAR, y, GEN - KENAR, y + yuk);
            tuval.translate(KENAR, y - l.getLineTop(satir));
            l.draw(tuval);
            tuval.restore();
            y += yuk;
            satir = son;
            if (satir < l.getLineCount()) yeniSayfa();
        }
    }
}
