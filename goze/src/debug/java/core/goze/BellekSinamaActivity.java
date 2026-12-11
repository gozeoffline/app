package core.goze;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.widget.TextView;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;
import core.goze.api.IChatService;
import core.goze.api.IChatCallback;

/**
 * Yalnız debug: bellek kuralını (BellekPlani) sınar. Sohbet modelini yükletir (ilk parçada iptal), 15 sn sonra bir
 * çeviri yaptırır, 20 sn daha bekleyip çıkar. Adımlar logcat'te "BellekSinama" etiketiyle ("ADIM …"); bellek adb'den
 * (dumpsys meminfo) okunur. adb shell am start -n core.goze/.BellekSinamaActivity
 */
public class BellekSinamaActivity extends Activity {
    private static final String E = "BellekSinama";
    private final Handler ana = new Handler(Looper.getMainLooper());
    private TextView yazi;
    private boolean sohbetBagli, ceviriBagli;
    private volatile boolean ilkParca;

    private void log(final String m) {
        Log.i(E, m);
        ana.post(new Runnable() {
            @Override
            public void run() {
                yazi.append(m + "\n");
            }
        });
    }

    @Override
    protected void onCreate(Bundle kayit) {
        super.onCreate(kayit);
        yazi = new TextView(this);
        setContentView(yazi);
        log("ADIM basladi tek_model=" + BellekPlani.tekModel(this));
        startForegroundService(new Intent(this, SohbetServisi.class));
        sohbetBagli = bindService(new Intent(this, SohbetServisi.class), sohbetBag, Context.BIND_AUTO_CREATE);
    }

    private final IChatCallback sohbetSonuc = new IChatCallback.Stub() {
        @Override
        public void onPartial(String id, String p) {
            if (ilkParca) return;
            ilkParca = true;
            log("ADIM sohbet_yuklendi");
            ana.postDelayed(new Runnable() {
                @Override
                public void run() {
                    cevirBaslat();
                }
            }, 15000);
        }

        @Override
        public void onDone(String id, boolean yarim) {
        }

        @Override
        public void onError(String id, int kod) {
            log("ADIM sohbet_hata " + kod);
        }
    };

    private IChatService sohbet;
    private final ServiceConnection sohbetBag = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder b) {
            sohbet = IChatService.Stub.asInterface(b);
            try {
                sohbet.chat("bellek-1", new String[]{"system", "user"},
                        new String[]{"You are a test assistant. Answer in one word.", "Merhaba"}, new IChatCallback.Stub() {
                            @Override
                            public void onPartial(String id, String p) throws android.os.RemoteException {
                                sohbet.cancel(id);
                                sohbetSonuc.onPartial(id, p);
                            }

                            @Override
                            public void onDone(String id, boolean yarim) {
                            }

                            @Override
                            public void onError(String id, int kod) throws android.os.RemoteException {
                                sohbetSonuc.onError(id, kod);
                            }
                        });
            } catch (Exception e) {
                log("ADIM sohbet_istisna " + e);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
            log("ADIM sohbet_koptu");
        }
    };

    private void cevirBaslat() {
        log("ADIM ceviri_basliyor");
        startForegroundService(new Intent(this, CeviriServisi.class));
        ceviriBagli = bindService(new Intent(this, CeviriServisi.class), ceviriBag, Context.BIND_AUTO_CREATE);
    }

    private final ServiceConnection ceviriBag = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName ad, IBinder b) {
            ITranslationService c = ITranslationService.Stub.asInterface(b);
            try {
                c.translate("bellek-2", "Hello, how are you today?", "Turkish", new ITranslationCallback.Stub() {
                    @Override
                    public void onPartial(String id, String p) {
                    }

                    @Override
                    public void onDone(String id) {
                        log("ADIM ceviri_bitti");
                        ana.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                log("ADIM son");
                                finish();
                            }
                        }, 20000);
                    }

                    @Override
                    public void onError(String id, int kod) {
                        log("ADIM ceviri_hata " + kod);
                    }
                });
            } catch (Exception e) {
                log("ADIM ceviri_istisna " + e);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName ad) {
            log("ADIM ceviri_koptu");
        }
    };

    @Override
    protected void onDestroy() {
        ana.removeCallbacksAndMessages(null);
        if (sohbetBagli) unbindService(sohbetBag);
        if (ceviriBagli) unbindService(ceviriBag);
        super.onDestroy();
    }
}
