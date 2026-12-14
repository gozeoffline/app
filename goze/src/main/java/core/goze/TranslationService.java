package core.goze;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteException;

import java.io.File;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;

/** The model is in one place and requests are queued. Texts are neither stored nor logged. */
public class TranslationService extends Service {
    private static final int MAX_CHARACTERS = 4000;

    private final TranslationEngine attempt = new EchoEngine();
    private LlamaEngine llama;
    private final ThreadPoolExecutor queue = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(16));
    // Key: uid of the caller + request id; apps cannot touch each other's requests.
    private final ForegroundMode foreground = new ForegroundMode(this, 1, R.string.notification_translating);
    private final Set<String> pending =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** "Release your model" from the other service under the one-model rule (MemoryPolicy). */
    private BroadcastReceiver releaseReceiver;

    @Override
    public void onCreate() {
        super.onCreate();
        releaseReceiver = MemoryPolicy.listen(this, ModelStore.TRANSLATION, new Runnable() {
            @Override
            public void run() {
                releaseModel();
            }
        });
        llama = new LlamaEngine(new File(getFilesDir(), ShareProvider.MODEL));
        // Load the model as soon as an app connects: loading ends while the user types (about 5 s). The queue has one
        // thread: a request that arrives waits behind the loading.
        queue.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (llama.isReady()) {
                        if (!llama.isLoaded()) MemoryPolicy.beforeLoading(TranslationService.this,
                                ModelStore.TRANSLATION);
                        llama.loadIfNeeded();
                    }
                } catch (RuntimeException ignored) {
                    // tried again when a request arrives, and the error is reported then
                }
            }
        });
    }

    /** The real engine if the model is installed, otherwise the test engine. */
    private TranslationEngine engine() {
        return llama.isReady() ? llama : attempt;
    }

    private final ITranslationService.Stub binder = new ITranslationService.Stub() {
        @Override
        public int apiVersion() {
            return 3;
        }

        @Override
        public boolean isModelReady() {
            return llama.isReady();
        }

        @Override
        public void translate(String requestId, String text, String targetLanguage, ITranslationCallback result) {
            translateWithOption(requestId, text, targetLanguage, 0, result);
        }

        @Override
        public void translateWithOption(String requestId, String text, String targetLanguage, int option,
                                        ITranslationCallback result) {
            translateFrom(requestId, text, null, targetLanguage, option, result);
        }

        @Override
        public void translateFrom(final String requestId, final String text, final String sourceLanguage,
                                  final String targetLanguage, int option, final ITranslationCallback result) {
            if (result == null) return;
            final boolean alternative = option == ITranslationService.OPTION_ALTERNATIVE;
            if (requestId == null || text == null || targetLanguage == null
                    || (option != 0 && !alternative)
                    || !isLanguageName(targetLanguage)
                    || (sourceLanguage != null && !isLanguageName(sourceLanguage))) {
                reportError(result, requestId, ITranslationService.ERROR_INVALID);
                return;
            }
            if (text.length() > MAX_CHARACTERS) {
                reportError(result, requestId, ITranslationService.ERROR_TOO_LONG);
                return;
            }
            final String key = Binder.getCallingUid() + ":" + requestId;
            if (!pending.add(key)) {
                reportError(result, requestId, ITranslationService.ERROR_INVALID);
                return;
            }
            try {
                queue.execute(new Runnable() {
                    @Override
                    public void run() {
                        process(key, requestId, text, sourceLanguage, targetLanguage, alternative, result);
                    }
                });
            } catch (RejectedExecutionException e) {
                pending.remove(key);
                reportError(result, requestId, ITranslationService.ERROR_BUSY);
            }
        }

        @Override
        public void cancel(String requestId) {
            pending.remove(Binder.getCallingUid() + ":" + requestId);
        }
    };

    /** It becomes part of the instruction to the model. */
    private static boolean isLanguageName(String s) {
        return s.matches("[A-Za-z ()-]{2,40}");
    }

    private void process(final String key, final String requestId, String text, String sourceLanguage,
                         String targetLanguage, boolean alternative, final ITranslationCallback result) {
        foreground.workStarted();
        try {
            if (!pending.contains(key)) return;
            if (llama.isReady() && !llama.isLoaded()) MemoryPolicy.beforeLoading(this, ModelStore.TRANSLATION);
            engine().translate(text, sourceLanguage, targetLanguage, alternative, new TranslationEngine.Output() {
                @Override
                public boolean part(String p) {
                    if (!pending.contains(key)) return false;
                    try {
                        result.onPartial(requestId, p);
                        return true;
                    } catch (RemoteException e) {
                        pending.remove(key); // the client is gone
                        return false;
                    }
                }
            });
            if (pending.contains(key)) result.onDone(requestId);
        } catch (RemoteException e) {
            // the client is gone, nothing to do
        } catch (IllegalArgumentException e) {
            reportError(result, requestId, ITranslationService.ERROR_TOO_LONG);
        } catch (RuntimeException e) {
            reportError(result, requestId, ITranslationService.ERROR_ENGINE);
        } finally {
            pending.remove(key);
            foreground.workFinished();
        }
    }

    private static void reportError(ITranslationCallback result, String requestId, int code) {
        try {
            result.onError(requestId, code);
        } catch (RemoteException ignored) {
            // the client is gone
        }
    }

    /**
     * The client calls startForegroundService before the request: stay in the foreground while working (see
     * ForegroundMode).
     */
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        foreground.started(startId);
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    /**
     * Releases the model if nothing is queued; otherwise leaves it (it will be needed). Runs after the current work.
     */
    private void releaseModel() {
        try {
            queue.execute(new Runnable() {
                @Override
                public void run() {
                    if (queue.getQueue().isEmpty() && pending.isEmpty()) llama.close();
                }
            });
        } catch (RejectedExecutionException ignored) {
            // the queue is not empty: the model is in use anyway
        }
    }

    @Override
    public void onDestroy() {
        if (releaseReceiver != null) unregisterReceiver(releaseReceiver);
        pending.clear(); // stops the current generation
        queue.getQueue().clear();
        queue.execute(new Runnable() {
            @Override
            public void run() {
                llama.close();
            }
        });
        queue.shutdown();
        super.onDestroy();
    }
}
