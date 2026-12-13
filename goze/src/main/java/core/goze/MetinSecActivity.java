package core.goze;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.tema.Gorunum;
import core.goze.translate.Diller;
import core.goze.tema.Tema;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;

/** Herhangi bir uygulamada metin seçince çıkan "Goze ile çevir" penceresi. */
public class MetinSecActivity extends Activity {
    private TextView cikti;
    private String metin = "";
    private boolean gonderildi;

    private final ITranslationCallback sonuc = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(String id, final String p) {
            ekle(p);
        }

        @Override
        public void onDone(String id) {
        }

        @Override
        public void onError(String id, int kod) {
            ekle(getString(R.string.cevrilemedi, kod));
        }
    };

    private final ServiceConnection baglanti = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder binder) {
            if (gonderildi) return;
            gonderildi = true;
            try {
                ITranslationService.Stub.asInterface(binder).translate("secim", metin,
                        Diller.KODLAR[Diller.hedef(MetinSecActivity.this, metin)], sonuc);
            } catch (RemoteException e) {
                ekle(getString(R.string.servise_ulasilamadi));
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
        }
    };

    private void ekle(final String p) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                cikti.append(p);
            }
        });
    }

    @Override
    protected void onCreate(Bundle durum) {
        Gorunum.pencereEtkinlik(this);
        super.onCreate(durum);
        cikti = Gorunum.yazi(this, Tema.Stil.GOVDE_B);
        Gorunum.icerikYonu(cikti);
        int b = Gorunum.dp(this, Tema.XXL);
        cikti.setPadding(b, b, b, b);
        cikti.setTextIsSelectable(true);
        ScrollView kaydirma = new ScrollView(this);
        kaydirma.addView(cikti);
        setContentView(kaydirma);

        CharSequence secilen = getIntent().getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (secilen != null) metin = secilen.toString();
        bindService(new Intent(this, CeviriServisi.class), baglanti, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onDestroy() {
        unbindService(baglanti);
        super.onDestroy();
    }
}
