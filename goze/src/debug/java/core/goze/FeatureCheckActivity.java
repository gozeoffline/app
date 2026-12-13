package core.goze;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;

/**
 * Debug builds only, without touching the screen: (1) which Translate languages have an offline voice installed on the
 * phone, (2) alternative translation end to end through the service (API 2, translateWithOption) compared with the
 * greedy one. Result: files/feature_check.txt.
 * <pre>adb shell am start -n core.goze/.FeatureCheckActivity</pre>
 */
public class FeatureCheckActivity extends Activity {
    private static final String[] LOCAL = {"en", "tr", "ar", "de", "fr", "es", "ru", "uk", "fa", "ku", "ja", "ko", "zh"};
    private static final String[][] SENTENCES = {
            {"Turkish", "Please buy baby formula on your way home."},
            {"Turkish", "She apologized to her brother for breaking his phone."},
            {"Turkish", "Take one tablet every eight hours with water."},
            {"Turkish", "It's raining cats and dogs, so let's stay inside."},
            {"English", "Deprem sırasında asansör kullanmayın, merdivenleri kullanın."},
    };
    private final StringBuilder result = new StringBuilder();
    private TextToSpeech tts;
    private ITranslationService service;
    private boolean bound;

    private synchronized void write(String s) {
        result.append(s).append('\n');
        Log.i("FeatureCheck", s);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(new TextView(this));
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int state) {
                voices(state);
                try {
                    startForegroundService(new Intent(FeatureCheckActivity.this, TranslationService.class));
                } catch (RuntimeException e) {
                    write("no_foreground " + e.getClass().getSimpleName());
                }
                bound = bindService(new Intent(FeatureCheckActivity.this, TranslationService.class), connection,
                        Context.BIND_AUTO_CREATE);
            }
        });
    }

    private void voices(int state) {
        write("tts_engine=" + tts.getDefaultEngine() + " status=" + state);
        Set<Voice> all = null;
        try {
            all = tts.getVoices();
        } catch (RuntimeException ignored) {
            // some engines fail here
        }
        for (String language : LOCAL) {
            int local = 0, network = 0, notInstalled = 0;
            if (all != null) {
                for (Voice v : all) {
                    if (!language.equals(v.getLocale().getLanguage())) continue;
                    Set<String> o = v.getFeatures();
                    if (v.isNetworkConnectionRequired()) network++;
                    else if (o != null && o.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) notInstalled++;
                    else local++;
                }
            }
            write("voice " + language + " offline_installed=" + local + " not_installed=" + notInstalled + " online="
                    + network);
        }
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder b) {
            service = ITranslationService.Stub.asInterface(b);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    translations();
                }
            }).start();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            write("service_disconnected");
        }
    };

    private void translations() {
        try {
            write("api=" + service.apiVersion() + " model_ready=" + service.isModelReady());
            int n = 0;
            for (String[] c : SENTENCES) {
                for (int option : new int[]{0, ITranslationService.OPTION_ALTERNATIVE}) {
                    final StringBuilder output = new StringBuilder();
                    final Object lock = new Object();
                    final boolean[] done = {false};
                    final int[] error = {0};
                    long start = SystemClock.elapsedRealtime();
                    ITranslationCallback.Stub listener = new ITranslationCallback.Stub() {
                        @Override
                        public void onPartial(String id, String p) {
                            synchronized (lock) {
                                output.append(p);
                            }
                        }

                        @Override
                        public void onDone(String id) {
                            synchronized (lock) {
                                done[0] = true;
                                lock.notifyAll();
                            }
                        }

                        @Override
                        public void onError(String id, int code) {
                            synchronized (lock) {
                                error[0] = code;
                                done[0] = true;
                                lock.notifyAll();
                            }
                        }
                    };
                    String id = "check-" + (n++);
                    if (option == 0) service.translate(id, c[1], c[0], listener);
                    else service.translateWithOption(id, c[1], c[0], option, listener);
                    synchronized (lock) {
                        long last = SystemClock.elapsedRealtime() + 120_000;
                        while (!done[0] && SystemClock.elapsedRealtime() < last) lock.wait(1000);
                    }
                    write(String.format(Locale.ROOT, "%s\t%s\t%.1fs\t%s\t%s", option == 0 ? "greedy" : "alternative",
                            c[0], (SystemClock.elapsedRealtime() - start) / 1000.0,
                            error[0] != 0 ? "ERROR " + error[0] : (done[0] ? "" : "TIMEOUT"),
                            c[1] + "  =>  " + output.toString().replace('\n', ' ')));
                }
            }
        } catch (Exception e) {
            write("exception " + Log.getStackTraceString(e));
        }
        write("END");
        try (FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "feature_check.txt"))) {
            o.write(result.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // also in logcat
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (bound) unbindService(connection);
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
