package core.goze.tema;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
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
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Tema jetonlarını Android görünümlerine uygular. Ekranlar renk/boyut yerine bu yardımcıları kullanır. */
public final class Gorunum {
    public enum Tur { BIRINCIL, CERCEVELI, HAYALET, ETIKET }

    private static final Map<String, Typeface> YAZI_TIPLERI = new HashMap<>();

    private Gorunum() {
    }

    public static Tema t() {
        return Tema.etkin();
    }

    public static int dp(Context c, float x) {
        return Math.round(x * c.getResources().getDisplayMetrics().density);
    }

    // ---------------------------------------------------------------- etkinlik

    /** super.onCreate'ten ÖNCE çağır: taban tema, pencere zemini, sistem çubukları. */
    public static void etkinlik(Activity a) {
        Dil.uygula(a);
        Tema t = Tema.sec(a);
        temayiIzle(a);
        a.setTheme(t.karanlik ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
        Window w = a.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(t.zemin));
        w.setStatusBarColor(t.zemin);
        w.setNavigationBarColor(t.zemin);
        if (!t.karanlik) {
            int bayrak = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) bayrak |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            w.getDecorView().setSystemUiVisibility(bayrak);
        }
    }

    private static boolean izleniyor;

    /**
     * Tek APK'da Sor, Çevir ve ana ekran farklı vurgu rengi kullanır; seçili tema tek (statik). Öne gelen ekran
     * temayı yeniden seçer, yoksa geri dönülen ekran öncekinin renkleriyle yeni görünüm kurar.
     */
    private static void temayiIzle(Activity a) {
        if (izleniyor) return;
        izleniyor = true;
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity x) {
                Tema.sec(x);
                if (Dil.eskiMi(x)) x.recreate();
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

    /** Pencere biçimli etkinlik (ör. metin seçme menüsü) için; super.onCreate'ten ÖNCE çağır. */
    public static void pencereEtkinlik(Activity a) {
        Dil.uygula(a);
        Tema t = Tema.sec(a);
        a.setTheme(t.karanlik ? android.R.style.Theme_Material_Dialog_NoActionBar
                : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        a.getWindow().setBackgroundDrawable(sekil(a, t.zemin, t.cizgi, t.koseKart));
    }

    /** Kök görünüme sistem çubukları ve klavye kadar iç boşluk (Android 15+ kenardan kenara çizer). */
    public static void kenarBosluklari(View kok) {
        final int sol = kok.getPaddingLeft(), ust = kok.getPaddingTop();
        final int sag = kok.getPaddingRight(), alt = kok.getPaddingBottom();
        kok.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ic) {
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets i = ic.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    v.setPadding(sol + i.left, ust + i.top, sag + i.right, alt + i.bottom);
                } else {
                    v.setPadding(sol + ic.getSystemWindowInsetLeft(), ust + ic.getSystemWindowInsetTop(),
                            sag + ic.getSystemWindowInsetRight(), alt + ic.getSystemWindowInsetBottom());
                }
                return ic;
            }
        });
    }

    // ---------------------------------------------------------------- yazı

    /** ağırlık: 400, 600, 700 (500 → 600). Dosya yoksa sistem yazı tipi. */
    public static Typeface yaziTipi(Context c, int agirlik, boolean kod) {
        Tema t = t();
        if (kod) {
            return Typeface.create(t.kodAilesi, agirlik >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        }
        int w = agirlik <= 400 ? 400 : agirlik <= 600 ? 600 : 700;
        String yol = "yazi/" + t.yaziAilesi + "_" + w + ".ttf";
        synchronized (YAZI_TIPLERI) {
            Typeface y = YAZI_TIPLERI.get(yol);
            if (y == null) {
                try {
                    y = Typeface.createFromAsset(c.getAssets(), yol);
                } catch (RuntimeException e) {
                    y = Typeface.create("sans-serif", w >= 600 ? Typeface.BOLD : Typeface.NORMAL);
                }
                YAZI_TIPLERI.put(yol, y);
            }
            return y;
        }
    }

    public static TextView yazi(Context c, Tema.Stil s) {
        TextView v = new TextView(c);
        stil(v, s);
        return v;
    }

    public static TextView yazi(Context c, Tema.Stil s, CharSequence metin) {
        TextView v = yazi(c, s);
        v.setText(metin);
        return v;
    }

    /** Dili arayüzden farklı olabilen yazı (sohbet, çeviri, ifade, adres): yön ilk harften. */
    public static void icerikYonu(TextView v) {
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
    }

    /** Sağdan sola cümlede yönü karışmasın diye yalıtılmış parça (dosya adı, boyut, adres). */
    public static String yalit(String s) {
        return "\u2068" + s + "\u2069";
    }

    /** Boyut, ağırlık, satır yüksekliği, harf aralığı, yön (arayüz dili) ve varsayılan renk. */
    public static void stil(TextView v, Tema.Stil s) {
        Context c = v.getContext();
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, s.boyut);
        v.setTypeface(yaziTipi(c, s.agirlik, s == Tema.Stil.UST_ETIKET ? t().ustEtiketKod : s.kod));
        float olcek = c.getResources().getDisplayMetrics().scaledDensity;
        if (Build.VERSION.SDK_INT >= 28) {
            v.setLineHeight(Math.round(s.satir * olcek));
        } else {
            v.setLineSpacing(0f, Math.max(1f, s.satir / (s.boyut * 1.2f)));
        }
        boolean bitisik = Arrays.asList(Dil.BITISIK).contains(Dil.kod(Locale.getDefault()));
        v.setLetterSpacing(bitisik ? 0f : s.harfAraligi / s.boyut);
        // "Goze" ile başlayan Arapça cümle de sağdan sola dizilsin; içerik için bkz. icerikYonu
        if (!(v instanceof EditText)) v.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        v.setAllCaps(s.buyukHarf);
        v.setTextColor(t().yazi);
        v.setLinkTextColor(t().vurguDerin);
        v.setHighlightColor((t().vurguYumusak & 0x00FFFFFF) | 0x55000000);
    }

    // ---------------------------------------------------------------- şekiller

    public static GradientDrawable sekil(Context c, int dolgu, int cerceve, float koseDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(dolgu);
        if (cerceve != Color.TRANSPARENT) g.setStroke(dp(c, t().cizgiKalinlik), cerceve);
        g.setCornerRadius(dp(c, koseDp));
        return g;
    }

    private static Drawable dokunma(Context c, Drawable icerik, float koseDp, int iz) {
        return new RippleDrawable(ColorStateList.valueOf(iz), icerik,
                sekil(c, Color.WHITE, Color.TRANSPARENT, koseDp));
    }

    private static int saydam(int renk, int alfa) {
        return (renk & 0x00FFFFFF) | (alfa << 24);
    }

    // ---------------------------------------------------------------- bileşenler

    public static Button dugme(Context c, Tur tur, CharSequence metin) {
        Button b = new Button(c, null, 0, 0); // varsayılan Material düğme stili olmadan
        b.setText(metin);
        dugmeTuru(b, tur);
        return b;
    }

    /** Düğmenin türünü değiştirir (ör. Gönder ↔ Durdur). */
    public static void dugmeTuru(Button b, Tur tur) {
        Context c = b.getContext();
        Tema t = t();
        b.setStateListAnimator(null);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        if (tur == Tur.ETIKET) {
            stil(b, Tema.Stil.GOVDE_K);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(dp(c, Tema.M), dp(c, Tema.XS), dp(c, Tema.M), dp(c, Tema.XS));
            b.setBackground(dokunma(c, sekil(c, t.zemin, t.cizgi, 9999), 9999, saydam(t.yazi, 0x22)));
            b.setTextColor(t.yazi);
            return;
        }
        stil(b, Tema.Stil.DUGME);
        b.setMinHeight(dp(c, t.dugmeYukseklik));
        b.setMinimumHeight(dp(c, t.dugmeYukseklik));
        b.setPadding(dp(c, Tema.L), dp(c, Tema.M), dp(c, Tema.L), dp(c, Tema.M));
        switch (tur) {
            case BIRINCIL:
                b.setBackground(dokunma(c, sekil(c, t.vurgu, Color.TRANSPARENT, t.koseDugme), t.koseDugme,
                        saydam(t.vurguUstu, 0x33)));
                b.setTextColor(t.vurguUstu);
                break;
            case CERCEVELI:
                b.setBackground(dokunma(c, sekil(c, t.zemin, t.cizgi, t.koseDugme), t.koseDugme,
                        saydam(t.yazi, 0x22)));
                b.setTextColor(t.yazi);
                break;
            default: // HAYALET
                b.setBackground(dokunma(c, sekil(c, Color.TRANSPARENT, Color.TRANSPARENT, t.koseDugme),
                        t.koseDugme, saydam(t.vurguYumusak, 0x33)));
                b.setTextColor(t.vurguYumusak);
                break;
        }
    }

    /** Yalnız simgeli kare düğme (ör. mikrofon); simge tema/res/drawable/simge_{ad}.xml. */
    public static ImageButton simgeDugme(Context c, String ad, CharSequence aciklama) {
        ImageButton b = new ImageButton(c, null, 0, 0);
        simge(b, ad, aciklama);
        b.setScaleType(ImageView.ScaleType.CENTER);
        // Yazılı düğmeyle aynı boy: 24 dp simge + iki yanda M boşluk (yazı satırı 24 dp + M boşluk gibi).
        int bosluk = dp(c, Tema.M);
        b.setPadding(bosluk, bosluk, bosluk, bosluk);
        b.setMinimumWidth(dp(c, t().dugmeYukseklik));
        b.setMinimumHeight(dp(c, t().dugmeYukseklik));
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        simgeDugmeTuru(b, Tur.CERCEVELI);
        return b;
    }

    /** Simgeli düğmenin simgesini değiştirir (ör. gönder ↔ durdur); açıklama ekran okuyucu içindir. */
    public static void simge(ImageButton b, String ad, CharSequence aciklama) {
        Context c = b.getContext();
        int kimlik = c.getResources().getIdentifier("simge_" + ad, "drawable", c.getPackageName());
        if (kimlik != 0) b.setImageDrawable(c.getDrawable(kimlik).mutate());
        b.setContentDescription(aciklama);
        if (Build.VERSION.SDK_INT >= 26) b.setTooltipText(aciklama); // basılı tutunca adı görünür
    }

    /** BIRINCIL: vurgu dolgulu (ör. dinlerken); ETIKET: küçük, hap biçimli; diğerleri çerçeveli. */
    public static void simgeDugmeTuru(ImageButton b, Tur tur) {
        Context c = b.getContext();
        Tema t = t();
        if (tur == Tur.ETIKET) {
            // 20 dp simge + S boşluk: 36 dp dokunma alanı, yazılı ETIKET haplarıyla aynı çizgi.
            int bosluk = dp(c, Tema.S);
            b.setPadding(bosluk, bosluk, bosluk, bosluk);
            b.setMinimumWidth(0);
            b.setMinimumHeight(0);
            b.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int boy = dp(c, 20) + 2 * bosluk;
            b.setLayoutParams(new LinearLayout.LayoutParams(boy + dp(c, Tema.S), boy));
            b.setBackground(dokunma(c, sekil(c, t.zemin, t.cizgi, 9999), 9999, saydam(t.yazi, 0x22)));
            b.setColorFilter(t.yaziIkincil);
            return;
        }
        if (tur == Tur.BIRINCIL) {
            b.setBackground(dokunma(c, sekil(c, t.vurgu, Color.TRANSPARENT, t.koseDugme), t.koseDugme,
                    saydam(t.vurguUstu, 0x33)));
            b.setColorFilter(t.vurguUstu);
        } else {
            b.setBackground(dokunma(c, sekil(c, t.zemin, t.cizgi, t.koseDugme), t.koseDugme,
                    saydam(t.yazi, 0x22)));
            b.setColorFilter(t.yazi);
        }
    }

    private static WeakReference<View> sonIpucu;

    /**
     * Bir düğmeye dokununca ne olduğunu kısa süre gösterir (ör. "Kopyalandı"): düğmenin üstünde, zıt renkli küçük
     * hap; okunacak kadar (2–4 sn, yazının uzunluğuna göre) kalır ve solar. Çapa ekranda değilse ekranın alt
     * üçte birinde ortalanır.
     */
    public static void ipucu(View capa, CharSequence metin) {
        View kok = capa.getRootView().findViewById(android.R.id.content);
        if (!(kok instanceof FrameLayout)) return;
        final FrameLayout cerceve = (FrameLayout) kok;
        View eski = sonIpucu != null ? sonIpucu.get() : null;
        if (eski != null && eski.getParent() instanceof ViewGroup) ((ViewGroup) eski.getParent()).removeView(eski);

        Context c = capa.getContext();
        Tema t = t();
        final TextView v = yazi(c, Tema.Stil.ACIKLAMA_GUCLU, metin);
        v.setTextColor(t.zemin);
        v.setBackground(sekil(c, t.yaziGuclu, Color.TRANSPARENT, t.koseDugme));
        v.setPadding(dp(c, Tema.M), dp(c, Tema.S), dp(c, Tema.M), dp(c, Tema.S));
        v.setMaxWidth(cerceve.getWidth() - 2 * dp(c, Tema.L));
        v.measure(View.MeasureSpec.makeMeasureSpec(cerceve.getWidth(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int gen = v.getMeasuredWidth(), yuk = v.getMeasuredHeight();

        int x, y;
        if (capa != cerceve && capa.isAttachedToWindow()) {
            int[] k = new int[2], a = new int[2];
            cerceve.getLocationInWindow(k);
            capa.getLocationInWindow(a);
            x = a[0] - k[0] + capa.getWidth() / 2 - gen / 2;
            y = a[1] - k[1] - yuk - dp(c, Tema.XS);
            if (y < 0) y = a[1] - k[1] + capa.getHeight() + dp(c, Tema.XS);
        } else {
            x = (cerceve.getWidth() - gen) / 2;
            y = cerceve.getHeight() * 2 / 3;
        }
        x = Math.max(dp(c, Tema.S), Math.min(x, cerceve.getWidth() - gen - dp(c, Tema.S)));

        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT); // x ekran koordinatı: RTL'de de soldan
        p.leftMargin = x;
        p.topMargin = y;
        v.setAlpha(0f);
        cerceve.addView(v, p);
        sonIpucu = new WeakReference<View>(v);
        v.animate().alpha(1f).setDuration(150);
        long sure = Math.min(4000, Math.max(2000, 1200 + 60L * metin.length()));
        v.postDelayed(new Runnable() {
            @Override
            public void run() {
                v.animate().alpha(0f).setDuration(250).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        cerceve.removeView(v);
                    }
                });
            }
        }, sure);
    }

    /** Devre dışı görünüm: tasarımda ayrı renk yok, saydamlıkla gösterilir. */
    public static void etkinMi(View v, boolean etkin) {
        v.setEnabled(etkin);
        v.setAlpha(etkin ? 1f : 0.45f);
    }

    /**
     * Açılır seçicinin (Spinner) satırı. Spinner seçili satırı ekrana eklemeden ölçer; yön üstten alınamadığı için
     * sağdan sola dillerde yazı sola yapışırdı. Yön ve hizalama bu yüzden satırın kendisinde.
     */
    public static View secimSatiri(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            stil(t, Tema.Stil.GOVDE);
            t.setSingleLine(false);
            t.setMaxLines(1);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            t.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            t.setPadding(dp(v.getContext(), Tema.L), dp(v.getContext(), Tema.M), dp(v.getContext(), Tema.L),
                    dp(v.getContext(), Tema.M));
        }
        return v;
    }

    public static EditText giris(Context c, CharSequence ipucu) {
        Tema t = t();
        EditText e = new EditText(c);
        stil(e, Tema.Stil.GOVDE);
        e.setHint(ipucu);
        e.setHintTextColor(t.yaziSoluk);
        StateListDrawable zemin = new StateListDrawable();
        zemin.addState(new int[]{android.R.attr.state_focused},
                sekil(c, t.zeminYumusak, t.vurguYumusak, t.koseDugme));
        zemin.addState(new int[]{}, sekil(c, t.zeminYumusak, t.cizgi, t.koseDugme));
        e.setBackground(zemin);
        e.setPadding(dp(c, Tema.L), dp(c, Tema.M), dp(c, Tema.L), dp(c, Tema.M));
        if (Build.VERSION.SDK_INT >= 29) {
            GradientDrawable imlec = new GradientDrawable();
            imlec.setColor(t.vurgu);
            imlec.setSize(dp(c, 2), dp(c, 20));
            e.setTextCursorDrawable(imlec);
        }
        return e;
    }

    /** Gölgesiz kart: zemin, 1 px çerçeve, 8 köşe. */
    public static void kart(View v) {
        Context c = v.getContext();
        v.setBackground(sekil(c, t().zemin, t().cizgi, t().koseKart));
        v.setPadding(dp(c, Tema.L), dp(c, Tema.L), dp(c, Tema.L), dp(c, Tema.L));
    }

    /** Dokunulabilir kart (ör. ana ekrandaki araçlar): kart gibi, basınca dalga izi. */
    public static void dokunulurKart(View v) {
        kart(v);
        Context c = v.getContext();
        v.setBackground(dokunma(c, sekil(c, t().zemin, t().cizgi, t().koseKart), t().koseKart, saydam(t().yazi, 0x22)));
    }

    /** Yumuşak zeminli kutu (giriş, kod bloğu, kullanıcı balonu). */
    public static void kutu(View v) {
        Context c = v.getContext();
        v.setBackground(sekil(c, t().zeminYumusak, t().cizgi, t().koseKart));
    }

    public static View ayirici(Context c) {
        View v = new View(c);
        v.setBackgroundColor(t().cizgi);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(c, t().cizgiKalinlik)));
        return v;
    }

    /** "● metin" etiketi; açıkken nokta vurgu renginde (canlı durum), kapalıyken soluk. */
    public static TextView durumEtiketi(Context c, CharSequence metin, boolean acik) {
        TextView v = yazi(c, Tema.Stil.ACIKLAMA_GUCLU);
        durumEtiketi(v, metin, acik);
        v.setBackground(sekil(c, t().zemin, t().cizgi, 9999));
        v.setPadding(dp(c, Tema.M), dp(c, Tema.XS), dp(c, Tema.M), dp(c, Tema.XS));
        return v;
    }

    public static void durumEtiketi(TextView v, CharSequence metin, boolean acik) {
        SpannableString s = new SpannableString("●  " + metin);
        s.setSpan(new ForegroundColorSpan(acik ? t().vurgu : t().yaziSoluk), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setText(s);
        v.setTextColor(acik ? t().yazi : t().yaziIkincil);
    }

    // ---------------------------------------------------------------- QR

    /**
     * Metnin QR kodu ({@link QrKod}). Temadan bağımsız olarak açık zemin üstünde koyu modül: koyu temada
     * ters renkli QR'ı her okuyucu tanımıyor. Kenarda 4 modül sessiz bölge; modüller tam piksel, keskin.
     */
    public static ImageView qr(Context c, String metin, int boyutDp) {
        QrKod q = QrKod.kodla(metin);
        int n = q.boyut + 8;
        int olcek = Math.max(1, dp(c, boyutDp) / n);
        int k = n * olcek;
        int[] p = new int[k * k];
        for (int y = 0; y < k; y++) {
            for (int x = 0; x < k; x++) {
                int mx = x / olcek - 4, my = y / olcek - 4;
                boolean koyu = mx >= 0 && my >= 0 && mx < q.boyut && my < q.boyut && q.koyu(mx, my);
                p[y * k + x] = koyu ? Tema.KOYU_ZEMIN : Tema.ACIK_ZEMIN;
            }
        }
        BitmapDrawable d = new BitmapDrawable(c.getResources(), Bitmap.createBitmap(p, k, k, Bitmap.Config.ARGB_8888));
        d.setFilterBitmap(false);
        ImageView v = new ImageView(c);
        v.setImageDrawable(d);
        v.setContentDescription("QR: " + metin);
        v.setLayoutParams(new LinearLayout.LayoutParams(k, k));
        return v;
    }

    // ---------------------------------------------------------------- marka

    /** Ekranın ürününün amblemi. */
    public static ImageView amblem(Context c, int boyutDp) {
        ImageView v = amblem(c, t().urun, boyutDp);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        v.setContentDescription(("Goze " + t().urun.ad(c)).trim());
        return v;
    }

    /**
     * Ürünün amblemi (tema/res/drawable/amblem_*.xml): çizgiler temanın amblem renginde, ortadaki nokta
     * (amblem_nokta.xml, her amblemde aynı yerde) turkuaz. Saydamlıklar (soluklaşan halkalar) korunur.
     */
    public static ImageView amblem(Context c, Tema.Urun u, int boyutDp) {
        return amblem(c, u.anahtar, boyutDp);
    }

    /** Ürün dışı amblem (ör. "kopru" → amblem_kopru.xml): aynı boyama, aynı nokta. */
    public static ImageView amblem(Context c, String anahtar, int boyutDp) {
        ImageView v = new ImageView(c);
        int kimlik = c.getResources().getIdentifier("amblem_" + anahtar, "drawable", c.getPackageName());
        int nokta = c.getResources().getIdentifier("amblem_nokta", "drawable", c.getPackageName());
        if (kimlik != 0 && nokta != 0) {
            Drawable d = c.getDrawable(kimlik).mutate();
            d.setTint(t().amblem);
            Drawable n = c.getDrawable(nokta).mutate();
            n.setTint(t().amblemNokta);
            v.setImageDrawable(new LayerDrawable(new Drawable[]{d, n}));
        }
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, boyutDp), dp(c, boyutDp)));
        return v;
    }

    /** "Goze" + ürün adı ("Goze Sor"): Goze amblem renginde, ürün adı vurgu renginde. */
    public static TextView markaYazisi(Context c, Tema.Stil s) {
        TextView v = yazi(c, s);
        String ad = t().urun.ad(c);
        SpannableString m = new SpannableString(ad.isEmpty() ? "Goze" : "Goze " + ad);
        m.setSpan(new ForegroundColorSpan(t().amblem), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!ad.isEmpty()) {
            m.setSpan(new ForegroundColorSpan(t().markaAdi), 5, m.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        v.setText(m);
        return v;
    }

    /** Üst çubuk: amblem + marka yazısı (ya da düz başlık) solda, eylemler sağda, altında ince çizgi. */
    public static final class UstCubuk {
        public final LinearLayout gorunum;
        public final TextView baslik;
        private final LinearLayout eylemler;
        private final TextView alt;

        /** Ana ekranlar için: amblem ve marka yazısı. */
        public UstCubuk(Context c) {
            this(c, null);
        }

        /** baslikMetni null ise marka; değilse düz başlık (alt sayfalar). */
        public UstCubuk(Context c, CharSequence baslikMetni) {
            gorunum = new LinearLayout(c);
            gorunum.setOrientation(LinearLayout.VERTICAL);
            LinearLayout satir = new LinearLayout(c);
            satir.setGravity(Gravity.CENTER_VERTICAL);
            satir.setPaddingRelative(dp(c, Tema.L), dp(c, Tema.S), dp(c, Tema.S), dp(c, Tema.S));
            if (baslikMetni == null) {
                ImageView a = amblem(c, 28);
                LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) a.getLayoutParams();
                ap.setMarginEnd(dp(c, Tema.S + Tema.XXS));
                satir.addView(a, ap);
                baslik = markaYazisi(c, Tema.Stil.MARKA);
            } else {
                baslik = yazi(c, Tema.Stil.GOSTERIM_K, baslikMetni);
                baslik.setTextColor(t().yaziGuclu);
            }
            baslik.setSingleLine(true);
            baslik.setEllipsize(android.text.TextUtils.TruncateAt.END);
            satir.addView(baslik, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            eylemler = new LinearLayout(c);
            eylemler.setGravity(Gravity.CENTER_VERTICAL);
            satir.addView(eylemler);
            gorunum.addView(satir);
            alt = yazi(c, Tema.Stil.GOVDE_K_GUCLU);
            alt.setTextColor(t().yaziIkincil);
            alt.setSingleLine(true);
            alt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            alt.setPadding(dp(c, Tema.L), 0, dp(c, Tema.L), dp(c, Tema.S));
            alt.setVisibility(View.GONE);
            gorunum.addView(alt);
            gorunum.addView(ayirici(c));
        }

        /** Çubuğun altında ikinci satır (ör. açık sohbetin başlığı); null ya da boşsa gizlenir. */
        public void altBaslik(CharSequence metin) {
            boolean var = metin != null && metin.length() > 0;
            alt.setText(var ? metin : "");
            alt.setVisibility(var ? View.VISIBLE : View.GONE);
        }

        /** Yalnız simgeli eylem (ör. ayarlar); ad ekran okuyucu ve basılı tutma ipucu içindir. */
        public ImageButton simgeEylem(String simge, CharSequence ad, View.OnClickListener d) {
            Context c = gorunum.getContext();
            ImageButton b = simgeDugme(c, simge, ad);
            b.setBackground(dokunma(c, sekil(c, Color.TRANSPARENT, Color.TRANSPARENT, t().koseDugme),
                    t().koseDugme, saydam(t().vurguYumusak, 0x33)));
            b.setColorFilter(t().vurguYumusak);
            b.setOnClickListener(d);
            eylemler.addView(b);
            return b;
        }

        public Button eylem(CharSequence ad, View.OnClickListener d) {
            Button b = dugme(gorunum.getContext(), Tur.HAYALET, ad);
            b.setOnClickListener(d);
            eylemler.addView(b);
            return b;
        }
    }

    // ---------------------------------------------------------------- iletişim kutusu

    public static AlertDialog.Builder diyalog(Context c) {
        return new AlertDialog.Builder(c, t().karanlik ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    /** Kurulan kutuyu gösterir ve temaya uydurur (zemin, çerçeve, düğme renkleri). */
    public static AlertDialog goster(AlertDialog.Builder k) {
        AlertDialog d = k.create();
        d.show();
        Context c = d.getContext();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(sekil(c, t().zeminYumusak, t().cizgi, t().koseKart));
        }
        for (int hangi : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button b = d.getButton(hangi);
            if (b != null) {
                b.setTextColor(t().vurguYumusak);
                b.setAllCaps(false);
                b.setTypeface(yaziTipi(c, 600, false));
            }
        }
        return d;
    }
}
