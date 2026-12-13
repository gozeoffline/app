package core.goze.ask;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import core.goze.R;
import core.goze.tema.Gorunum;
import core.goze.tema.Tema;

/** Sohbet geçmişi: arama, açma, yeniden adlandırma, silme. Sonuç: "sohbet" (0 = yeni sohbet). */
public class GecmisActivity extends Activity {
    private SohbetDeposu depo;
    private EditText arama;
    private TextView bos;
    private final List<SohbetDeposu.Sohbet> sohbetler = new ArrayList<>();
    private Uyarlayici uyarlayici;

    @Override
    protected void onCreate(Bundle kayit) {
        Gorunum.etkinlik(this);
        super.onCreate(kayit);
        depo = SohbetDeposu.al(this);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);

        LinearLayout ekran = new LinearLayout(this);
        ekran.setOrientation(LinearLayout.VERTICAL);
        Gorunum.UstCubuk ust = new Gorunum.UstCubuk(this, getString(R.string.gecmis));
        ust.eylem(getString(R.string.tumunu_sil), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tumunuSil();
            }
        });
        ekran.addView(ust.gorunum);

        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setPadding(dp(Tema.L), dp(Tema.L), dp(Tema.L), 0);
        ekran.addView(kok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        Button yeni = Gorunum.dugme(this, Gorunum.Tur.BIRINCIL, getString(R.string.yeni_sohbet));
        yeni.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sec(0);
            }
        });
        kok.addView(yeni);

        arama = Gorunum.giris(this, getString(R.string.sohbetlerde_ara));
        arama.setSingleLine(true);
        arama.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        arama.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                yenile();
            }
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(Tema.M);
        kok.addView(arama, ap);

        bos = Gorunum.yazi(this, Tema.Stil.ACIKLAMA);
        bos.setTextColor(Gorunum.t().yaziSoluk);
        bos.setPadding(0, dp(Tema.L), 0, dp(Tema.S));
        kok.addView(bos);

        ListView liste = new ListView(this);
        liste.setDivider(new ColorDrawable(Gorunum.t().cizgi));
        liste.setDividerHeight(dp(Gorunum.t().cizgiKalinlik));
        uyarlayici = new Uyarlayici();
        liste.setAdapter(uyarlayici);
        liste.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> a, View v, int konum, long id) {
                sec(sohbetler.get(konum).id);
            }
        });
        liste.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> a, View v, int konum, long id) {
                secenekler(sohbetler.get(konum));
                return true;
            }
        });
        kok.addView(liste, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Gorunum.kenarBosluklari(ekran);
        setContentView(ekran);
        yenile();
    }

    private void yenile() {
        sohbetler.clear();
        sohbetler.addAll(depo.sohbetler(arama.getText().toString()));
        uyarlayici.notifyDataSetChanged();
        boolean aramaVar = arama.getText().length() > 0;
        bos.setText(sohbetler.isEmpty()
                ? getString(aramaVar ? R.string.eslesen_yok : R.string.henuz_sohbet_yok)
                : getString(R.string.basili_tutun));
    }

    private void sec(long id) {
        setResult(RESULT_OK, new Intent().putExtra("sohbet", id));
        finish();
    }

    private void secenekler(final SohbetDeposu.Sohbet s) {
        Gorunum.goster(Gorunum.diyalog(this)
                .setTitle(s.baslik)
                .setItems(new String[]{getString(R.string.yeniden_adlandir), getString(R.string.sil)}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int hangi) {
                        if (hangi == 0) adlandir(s);
                        else sil(s);
                    }
                }));
    }

    private void adlandir(final SohbetDeposu.Sohbet s) {
        final EditText ad = Gorunum.giris(this, getString(R.string.baslik));
        ad.setSingleLine(true);
        ad.setText(s.baslik);
        ad.setSelection(ad.getText().length());
        LinearLayout kap = new LinearLayout(this);
        kap.setPadding(dp(Tema.XXL), dp(Tema.S), dp(Tema.XXL), 0);
        kap.addView(ad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Gorunum.goster(Gorunum.diyalog(this)
                .setTitle(R.string.yeniden_adlandir)
                .setView(kap)
                .setPositiveButton(R.string.kaydet, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String yeni = ad.getText().toString().trim();
                        if (!yeni.isEmpty()) depo.yenidenAdlandir(s.id, yeni);
                        yenile();
                    }
                })
                .setNegativeButton(R.string.vazgec, null));
    }

    private void sil(final SohbetDeposu.Sohbet s) {
        Gorunum.goster(Gorunum.diyalog(this)
                .setMessage(getString(R.string.sil_soru, s.baslik))
                .setPositiveButton(R.string.sil, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        depo.sohbetSil(s.id);
                        yenile();
                    }
                })
                .setNegativeButton(R.string.vazgec, null));
    }

    private void tumunuSil() {
        if (sohbetler.isEmpty() && arama.getText().length() == 0) return;
        Gorunum.goster(Gorunum.diyalog(this)
                .setMessage(R.string.tumunu_sil_soru)
                .setPositiveButton(R.string.tumunu_sil, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        depo.tumunuSil();
                        yenile();
                    }
                })
                .setNegativeButton(R.string.vazgec, null));
    }

    private int dp(int x) {
        return Gorunum.dp(this, x);
    }

    private final class Uyarlayici extends BaseAdapter {
        @Override
        public int getCount() {
            return sohbetler.size();
        }

        @Override
        public Object getItem(int i) {
            return sohbetler.get(i);
        }

        @Override
        public long getItemId(int i) {
            return sohbetler.get(i).id;
        }

        @Override
        public View getView(int i, View eski, ViewGroup ust) {
            LinearLayout satir;
            TextView baslik;
            TextView alt;
            if (eski == null) {
                satir = new LinearLayout(GecmisActivity.this);
                satir.setOrientation(LinearLayout.VERTICAL);
                satir.setPadding(0, dp(Tema.M), 0, dp(Tema.M));
                baslik = Gorunum.yazi(GecmisActivity.this, Tema.Stil.GOVDE_GUCLU);
                Gorunum.icerikYonu(baslik);
                baslik.setSingleLine(true);
                alt = Gorunum.yazi(GecmisActivity.this, Tema.Stil.GOVDE_K);
                alt.setSingleLine(true);
                alt.setTextColor(Gorunum.t().yaziSoluk);
                satir.addView(baslik);
                satir.addView(alt);
            } else {
                satir = (LinearLayout) eski;
                baslik = (TextView) satir.getChildAt(0);
                alt = (TextView) satir.getChildAt(1);
            }
            SohbetDeposu.Sohbet s = sohbetler.get(i);
            baslik.setText(s.baslik);
            CharSequence zaman = DateUtils.getRelativeTimeSpanString(s.guncelleme,
                    System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            String son = s.son.length() > 200 ? s.son.substring(0, 200) : s.son;
            alt.setText(zaman + " · " + son.replaceAll("\\s+", " "));
            return satir;
        }
    }
}
