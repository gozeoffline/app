package core.goze.tema;

import android.text.TextUtils;

import java.util.Locale;

/**
 * Tarayıcıda açılan Goze sayfaları (Wi-Fi paylaşımı) için tema: uygulamadaki jetonlardan CSS üretir.
 * Açık/koyu, tarayıcının prefers-color-scheme bilgisine göre; yazı Inter (sayfanın sunduğu dosyalardan).
 */
public final class WebTema {
    private WebTema() {
    }

    /** Goze amblemi (tema/res/drawable/amblem_core.xml ile aynı): halkalar currentColor, nokta turkuaz. */
    public static final String AMBLEM_SVG = "<svg viewBox='0 0 60 60' aria-hidden='true' fill='none'"
            + " stroke='currentColor' stroke-width='3'>"
            + "<circle cx='30' cy='30' r='27' stroke-opacity='.4'/>"
            + "<circle cx='30' cy='30' r='18.5' stroke-opacity='.7'/>"
            + "<circle cx='30' cy='30' r='10.5'/>"
            + "<circle cx='30' cy='30' r='5' stroke='none' fill='" + renk(Tema.TURKUAZ) + "'/></svg>";

    /** Sayfanın sunması gereken yazı dosyaları (tema/assets/yazi). */
    public static final String[] YAZI_DOSYALARI = {"inter_400.ttf", "inter_600.ttf", "inter_700.ttf"};

    public static String renk(int c) {
        return String.format(Locale.ROOT, "#%06X", c & 0xFFFFFF);
    }

    private static String px(float x) {
        return (x == (int) x ? String.valueOf((int) x) : String.format(Locale.ROOT, "%.2f", x)) + "px";
    }

    private static String degiskenler(Tema t) {
        return "--zemin:" + renk(t.zemin) + ";--yumusak:" + renk(t.zeminYumusak) + ";--cizgi:" + renk(t.cizgi)
                + ";--yazi:" + renk(t.yazi) + ";--guclu:" + renk(t.yaziGuclu)
                + ";--ikincil:" + renk(t.yaziIkincil) + ";--soluk:" + renk(t.yaziSoluk)
                + ";--vurgu:" + renk(t.vurgu) + ";--vurgu-ustu:" + renk(t.vurguUstu)
                + ";--derin:" + renk(t.vurguDerin) + ";--amblem:" + renk(t.amblem) + ";--kod:" + renk(t.kodYazi)
                + ";--hata:" + renk(t.hata);
    }

    /** Yazı stili → CSS (yazı kısaltması, harf aralığı, büyük harf). */
    public static String yazi(Tema.Stil s) {
        StringBuilder b = new StringBuilder("font:").append(s.agirlik).append(' ').append(px(s.boyut))
                .append('/').append(px(s.satir)).append(' ')
                .append(s.kod ? "ui-monospace,monospace" : "Inter,system-ui,sans-serif");
        if (s.harfAraligi != 0) b.append(";letter-spacing:").append(px(s.harfAraligi));
        if (s.buyukHarf) b.append(";text-transform:uppercase");
        return b.append(';').toString();
    }

    /**
     * Sayfa CSS'i. Sınıflar: .ust (amblem + ad), h1, .giris, .kart, .etiket, .dugme (.birincil / .cerceveli,
     * içinde .ad, .alt, .boy), .aciklama, ol, .kod, .oge, .ara, .ilerleme (.cubuk), .uyari, footer.
     *
     * @param yaziKoku Inter dosyalarının sayfaya göre yolu, ör. "yazi/"
     */
    public static String css(Tema.Urun u, String yaziKoku) {
        Tema a = Tema.goze(false, u);
        Tema k = Tema.goze(true, u);
        StringBuilder c = new StringBuilder();
        for (String d : YAZI_DOSYALARI) {
            c.append("@font-face{font-family:Inter;font-display:swap;src:url(").append(yaziKoku).append(d)
                    .append(");font-weight:").append(d.substring(6, 9)).append('}');
        }
        c.append(":root{color-scheme:light dark;").append(degiskenler(a)).append('}')
                .append("@media(prefers-color-scheme:dark){:root{").append(degiskenler(k)).append("}}")
                .append("*{box-sizing:border-box}")
                .append("body{margin:0;background:var(--zemin);color:var(--yazi);-webkit-text-size-adjust:100%;")
                .append(yazi(Tema.Stil.GOVDE)).append('}')
                .append("main{max-width:560px;margin:0 auto;padding:").append(px(Tema.XXL)).append(' ')
                .append(px(Tema.L)).append(' ').append(px(Tema.X5)).append('}')
                .append(".ust{display:flex;align-items:center;gap:").append(px(Tema.M))
                .append(";color:var(--amblem);").append(yazi(Tema.Stil.MARKA)).append('}')
                .append(".ust svg{width:").append(px(Tema.X3)).append(";height:").append(px(Tema.X3)).append('}')
                .append("h1{margin:").append(px(Tema.X3)).append(" 0 ").append(px(Tema.S))
                .append(";color:var(--guclu);").append(yazi(Tema.Stil.GOSTERIM_O)).append('}')
                .append(".giris{margin:0;color:var(--ikincil)}")
                .append(".kart{margin-top:").append(px(Tema.L)).append(";padding:").append(px(Tema.L))
                .append(";border:").append(px(a.cizgiKalinlik)).append(" solid var(--cizgi);border-radius:")
                .append(px(a.koseKart)).append('}')
                .append(".etiket{color:var(--soluk);").append(yazi(Tema.Stil.UST_ETIKET)).append('}')
                .append(".dugme{display:flex;justify-content:space-between;align-items:center;gap:")
                .append(px(Tema.M)).append(";min-height:").append(px(a.dugmeYukseklik)).append(";margin-top:")
                .append(px(Tema.M)).append(";padding:").append(px(Tema.S + Tema.XXS)).append(' ')
                .append(px(Tema.L)).append(";border-radius:").append(px(a.koseDugme))
                .append(";text-decoration:none;").append(yazi(Tema.Stil.DUGME)).append('}')
                .append(".dugme:active{opacity:.8}")
                .append(".birincil{background:var(--vurgu);color:var(--vurgu-ustu);border:")
                .append(px(a.cizgiKalinlik)).append(" solid var(--vurgu)}")
                .append(".cerceveli{background:var(--zemin);color:var(--guclu);border:")
                .append(px(a.cizgiKalinlik)).append(" solid var(--cizgi)}")
                .append(".ad{display:flex;flex-direction:column}")
                .append(".alt{opacity:.75;").append(yazi(Tema.Stil.ACIKLAMA)).append('}')
                .append(".boy{direction:ltr;unicode-bidi:isolate;white-space:nowrap;opacity:.8;").append(yazi(Tema.Stil.GOVDE_K)).append('}')
                .append(".aciklama{margin:").append(px(Tema.S)).append(" 0 0;color:var(--ikincil);")
                .append(yazi(Tema.Stil.GOVDE_K)).append('}')
                .append("ol{margin:").append(px(Tema.S)).append(" 0 0;padding-inline-start:").append(px(Tema.XL))
                .append(";color:var(--yazi)}li+li{margin-top:").append(px(Tema.XS)).append('}')
                .append("b{color:var(--guclu);font-weight:600}")
                .append(".kod{color:var(--kod);background:var(--yumusak);border-radius:").append(px(a.koseDugme))
                .append(";padding:").append(px(Tema.XXS)).append(' ').append(px(Tema.XS)).append(';')
                .append(yazi(Tema.Stil.KOD)).append('}')
                .append("[hidden]{display:none!important}")
                .append(":lang(").append(TextUtils.join("),:lang(", Dil.BITISIK)).append("){letter-spacing:0!important}")
                .append(".oge{display:flex;justify-content:space-between;align-items:center;gap:")
                .append(px(Tema.M)).append(";margin-top:").append(px(Tema.M)).append(";padding-top:")
                .append(px(Tema.M)).append(";border-top:").append(px(a.cizgiKalinlik))
                .append(" solid var(--cizgi);color:var(--guclu);").append(yazi(Tema.Stil.GOVDE_GUCLU)).append('}')
                .append(".ara{margin-top:").append(px(Tema.XL)).append(";color:var(--ikincil);")
                .append(yazi(Tema.Stil.GOVDE_K_GUCLU)).append('}')
                .append(".ilerleme{margin-top:").append(px(Tema.S)).append(";color:var(--ikincil);")
                .append(yazi(Tema.Stil.ACIKLAMA)).append('}')
                .append(".cubuk{height:").append(px(Tema.XS)).append(";margin-bottom:").append(px(Tema.XS))
                .append(";background:var(--yumusak);border-radius:").append(px(Tema.XXS))
                .append(";overflow:hidden}.cubuk i{display:block;height:100%;width:0;background:var(--vurgu)}")
                .append(".uyari{margin:").append(px(Tema.L)).append(" 0 0;padding:").append(px(Tema.M))
                .append(";border:").append(px(a.cizgiKalinlik)).append(" solid var(--hata);border-radius:")
                .append(px(a.koseKart)).append(";color:var(--hata);").append(yazi(Tema.Stil.GOVDE_K)).append('}')
                .append("footer{margin-top:").append(px(Tema.X3)).append(";color:var(--soluk);")
                .append(yazi(Tema.Stil.ACIKLAMA)).append('}');
        return c.toString();
    }
}
