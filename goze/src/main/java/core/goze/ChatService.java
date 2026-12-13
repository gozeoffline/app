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

import core.goze.api.IChatService;
import core.goze.api.IChatCallback;

/**
 * General chat (Goze Ask). Runs in its own process (":chat") and does not share memory with the translation model.
 * Conversations are neither stored nor logged here: the client keeps the history and sends it with every request.
 */
public class ChatService extends Service {
    static final String MODEL = StoredNames.CHAT_MODEL_FILE;
    private static final int MAX_MESSAGES = 400;
    private static final int MAX_CHARACTERS = 200_000; // stay below the Binder limit (1 MB)
    private static final int MAX_ANSWER = 1024;       // tokens

    private LlamaEngine llama;
    private File model;
    private final ThreadPoolExecutor queue = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(4));
    private final ForegroundMode foreground = new ForegroundMode(this, 2, R.string.notification_answering);
    private final Set<String> pending =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    /** "Release your model" from the other service under the one-model rule (MemoryPolicy). */
    private BroadcastReceiver releaseReceiver;

    @Override
    public void onCreate() {
        super.onCreate();
        releaseReceiver = MemoryPolicy.listen(this, ModelStore.CHAT, new Runnable() {
            @Override
            public void run() {
                releaseModel();
            }
        });
        model = new File(getFilesDir(), MODEL);
        llama = new LlamaEngine(model);
        // Load the model as soon as an app connects: loading ends while the user types (about 5 s). The queue has one
        // thread: a request that arrives waits behind the loading.
        queue.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (llama.isReady()) {
                        if (!llama.isLoaded()) MemoryPolicy.beforeLoading(ChatService.this, ModelStore.CHAT);
                        llama.loadIfNeeded();
                    }
                } catch (RuntimeException ignored) {
                    // tried again when a request arrives, and the error is reported then
                }
            }
        });
    }

    private final IChatService.Stub binder = new IChatService.Stub() {
        @Override
        public int apiVersion() {
            return 1;
        }

        @Override
        public boolean isModelReady() {
            return llama.isReady();
        }

        @Override
        public String modelName() {
            ModelInfo b = model.exists() ? ModelInfo.read(model) : null;
            if (b == null) return "";
            String name = b.get("name");
            return name.isEmpty() ? b.originalName() : name;
        }

        @Override
        public void chat(final String requestId, String[] roles, String[] contents,
                           final IChatCallback result) {
            if (result == null) return;
            if (requestId == null || !isValid(roles, contents)) {
                reportError(result, requestId, IChatService.ERROR_INVALID);
                return;
            }
            if (!llama.isReady()) {
                reportError(result, requestId, IChatService.ERROR_NO_MODEL);
                return;
            }
            final String key = Binder.getCallingUid() + ":" + requestId;
            if (!pending.add(key)) {
                reportError(result, requestId, IChatService.ERROR_INVALID);
                return;
            }
            final String[] r = roles.clone();
            final String[] c = contents.clone();
            try {
                queue.execute(new Runnable() {
                    @Override
                    public void run() {
                        process(key, requestId, r, c, result);
                    }
                });
            } catch (RejectedExecutionException e) {
                pending.remove(key);
                reportError(result, requestId, IChatService.ERROR_BUSY);
            }
        }

        @Override
        public void cancel(String requestId) {
            pending.remove(Binder.getCallingUid() + ":" + requestId);
        }
    };

    /** A system message only at the start; the last message is the user's; size limits. */
    private static boolean isValid(String[] roles, String[] contents) {
        if (roles == null || contents == null || roles.length != contents.length
                || roles.length == 0 || roles.length > MAX_MESSAGES) {
            return false;
        }
        long total = 0;
        for (int i = 0; i < roles.length; i++) {
            String r = roles[i];
            if (r == null || contents[i] == null) return false;
            boolean suitable = "user".equals(r) || "assistant".equals(r) || ("system".equals(r) && i == 0);
            if (!suitable) return false;
            total += contents[i].length();
        }
        return total <= MAX_CHARACTERS && "user".equals(roles[roles.length - 1]);
    }

    private void process(final String key, final String requestId, String[] roles, String[] contents,
                      final IChatCallback result) {
        foreground.workStarted();
        try {
            if (!pending.contains(key)) return;
            if (!llama.isLoaded()) MemoryPolicy.beforeLoading(this, ModelStore.CHAT);
            boolean truncated = llama.chat(roles, contents, MAX_ANSWER, new TranslationEngine.Output() {
                @Override
                public boolean part(String p) {
                    if (!pending.contains(key)) return false;
                    if (p.isEmpty()) return true; // only checks for cancellation
                    try {
                        result.onPartial(requestId, p);
                        return true;
                    } catch (RemoteException e) {
                        pending.remove(key); // the client is gone
                        return false;
                    }
                }
            });
            if (pending.contains(key)) result.onDone(requestId, truncated);
        } catch (RemoteException e) {
            // the client is gone
        } catch (IllegalArgumentException e) {
            reportError(result, requestId, IChatService.ERROR_TOO_LONG);
        } catch (RuntimeException e) {
            reportError(result, requestId, IChatService.ERROR_ENGINE);
        } finally {
            pending.remove(key);
            foreground.workFinished();
        }
    }

    private static void reportError(IChatCallback result, String requestId, int code) {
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
        pending.clear();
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
