package core.goze.translate;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.IBinder;
import android.os.RemoteException;

import java.util.UUID;

import core.goze.R;
import core.goze.api.ITranslationCallback;
import core.goze.api.ITranslationService;

/**
 * Face to face: one translation at a time from the model service (core.goze.TRANSLATE), which applies the memory rule
 * and works without a network. Without a model nothing is requested: the service would answer with its test engine.
 */
class TranslationClient {

    interface Listener {
        /** The service came or went: what can be translated may have changed. */
        void availabilityChanged();

        void translated(Conversation.Request r, String text);

        /** R.string of the reason. */
        void failed(Conversation.Request r, int reason);
    }

    private final Activity activity;
    private final Listener listener;
    private ITranslationService service;
    private boolean bound;
    private boolean modelReady;

    private String id;
    private Conversation.Request request;
    private final StringBuilder text = new StringBuilder();

    TranslationClient(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    private static Intent intent(Context c) {
        return new Intent("core.goze.TRANSLATE").setPackage(c.getPackageName());
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ITranslationService.Stub.asInterface(binder);
            try {
                modelReady = service.isModelReady();
            } catch (RemoteException e) {
                modelReady = false;
            }
            listener.availabilityChanged();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            lost();
        }

        @Override
        public void onBindingDied(ComponentName name) {
            lost();
            if (!bound) return;
            activity.unbindService(this);
            bound = activity.bindService(intent(activity), this, Context.BIND_AUTO_CREATE);
        }
    };

    private void lost() {
        service = null;
        Conversation.Request r = request;
        forget();
        if (r != null) listener.failed(r, R.string.service_lost);
        listener.availabilityChanged();
    }

    private final ITranslationCallback callback = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(final String from, final String part) {
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (from != null && from.equals(id)) text.append(part);
                }
            });
        }

        @Override
        public void onDone(final String from) {
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (from == null || !from.equals(id)) return;
                    Conversation.Request r = request;
                    String t = text.toString().trim();
                    forget();
                    if (t.isEmpty()) listener.failed(r, R.string.face_to_face_not_translated);
                    else listener.translated(r, t);
                }
            });
        }

        @Override
        public void onError(final String from, final int code) {
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (from == null || !from.equals(id)) return;
                    Conversation.Request r = request;
                    forget();
                    listener.failed(r, code == ITranslationService.ERROR_BUSY ? R.string.service_busy
                            : code == ITranslationService.ERROR_TOO_LONG ? R.string.translate_text_too_long
                            : R.string.face_to_face_not_translated);
                }
            });
        }
    };

    private void forget() {
        id = null;
        request = null;
        text.setLength(0);
    }

    /** True while the service is being started: it is not known yet whether there is a model. */
    boolean isConnecting() {
        return bound && service == null;
    }

    boolean isReady() {
        return service != null && modelReady;
    }

    void connect() {
        bound = activity.bindService(intent(activity), connection, Context.BIND_AUTO_CREATE);
    }

    void disconnect() {
        cancel();
        if (bound) activity.unbindService(connection);
        bound = false;
        service = null;
    }

    void translate(Conversation.Request r) {
        cancel();
        if (!isReady()) {
            listener.failed(r, isConnecting() ? R.string.service_connecting : R.string.emergency_talk_needs_model);
            return;
        }
        request = r;
        id = UUID.randomUUID().toString();
        keepAwake();
        try {
            service.translateFrom(id, r.text, r.source == null ? null : r.source.prompt, r.target.prompt, 0,
                    callback);
        } catch (RemoteException e) {
            forget();
            listener.failed(r, R.string.service_unreachable);
        }
    }

    /** Stops the current translation; nothing more of it is reported. */
    void cancel() {
        if (service != null && id != null) {
            try {
                service.cancel(id);
            } catch (RemoteException ignored) {
                // the connection is already gone
            }
        }
        forget();
    }

    /** On battery, keep MIUI from freezing the service (same as TranslateActivity.requestForeground). */
    private void keepAwake() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            activity.startForegroundService(intent(activity));
        } catch (RuntimeException ignored) {
            // we are in the background or the service is missing
        }
    }
}
