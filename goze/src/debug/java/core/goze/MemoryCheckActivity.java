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
 * Debug builds only: checks the memory rule (MemoryPolicy). Loads the chat model (cancelled at the first part), asks
 * for a translation 15 s later, waits another 20 s and exits. The steps are in logcat under the tag "MemoryCheck"
 * ("STEP …"); memory is read through adb (dumpsys meminfo).
 * <pre>adb shell am start -n core.goze/.MemoryCheckActivity</pre>
 */
public class MemoryCheckActivity extends Activity {
    private static final String E = "MemoryCheck";
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView text;
    private boolean chatBound, translationBound;
    private volatile boolean firstPart;

    private void log(final String m) {
        Log.i(E, m);
        main.post(new Runnable() {
            @Override
            public void run() {
                text.append(m + "\n");
            }
        });
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        text = new TextView(this);
        setContentView(text);
        log("STEP started single_model=" + MemoryPolicy.singleModel(this));
        foreground(ChatService.class);
        chatBound = bindService(new Intent(this, ChatService.class), chatConnection, Context.BIND_AUTO_CREATE);
    }

    private final IChatCallback chatResult = new IChatCallback.Stub() {
        @Override
        public void onPartial(String id, String p) {
            if (firstPart) return;
            firstPart = true;
            log("STEP chat_loaded");
            main.postDelayed(new Runnable() {
                @Override
                public void run() {
                    startTranslation();
                }
            }, 15000);
        }

        @Override
        public void onDone(String id, boolean truncated) {
        }

        @Override
        public void onError(String id, int code) {
            log("STEP chat_error " + code);
        }
    };

    private IChatService chat;
    private final ServiceConnection chatConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder b) {
            chat = IChatService.Stub.asInterface(b);
            try {
                chat.chat("memory-1", new String[]{"system", "user"},
                        new String[]{"You are a test assistant. Answer in one word.", "Hello"}, new IChatCallback.Stub() {
                            @Override
                            public void onPartial(String id, String p) throws android.os.RemoteException {
                                chat.cancel(id);
                                chatResult.onPartial(id, p);
                            }

                            @Override
                            public void onDone(String id, boolean truncated) {
                            }

                            @Override
                            public void onError(String id, int code) throws android.os.RemoteException {
                                chatResult.onError(id, code);
                            }
                        });
            } catch (Exception e) {
                log("STEP chat_exception " + e);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            log("STEP chat_disconnected");
        }
    };

    /** Refused when this screen is not in front (for example on a locked phone): measured anyway, logged. */
    private void foreground(Class<?> service) {
        try {
            startForegroundService(new Intent(this, service));
        } catch (RuntimeException e) {
            log("STEP foreground_refused " + service.getSimpleName());
        }
    }

    private void startTranslation() {
        log("STEP translation_starts");
        foreground(TranslationService.class);
        translationBound = bindService(new Intent(this, TranslationService.class), translationConnection,
                Context.BIND_AUTO_CREATE);
    }

    private final ServiceConnection translationConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder b) {
            ITranslationService c = ITranslationService.Stub.asInterface(b);
            try {
                c.translate("memory-2", "Hello, how are you today?", "Turkish", new ITranslationCallback.Stub() {
                    @Override
                    public void onPartial(String id, String p) {
                    }

                    @Override
                    public void onDone(String id) {
                        log("STEP translation_done");
                        main.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                log("STEP end");
                                finish();
                            }
                        }, 20000);
                    }

                    @Override
                    public void onError(String id, int code) {
                        log("STEP translation_error " + code);
                    }
                });
            } catch (Exception e) {
                log("STEP translation_exception " + e);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            log("STEP translation_disconnected");
        }
    };

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (chatBound) unbindService(chatConnection);
        if (translationBound) unbindService(translationConnection);
        super.onDestroy();
    }
}
