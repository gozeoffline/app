package core.goze;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import core.goze.theme.AppLanguage;

/**
 * Keeps a service in the foreground with a notification while it works. Reason: the services are not on screen; on
 * battery MIUI freezes a background app about 5 s after the binder call (GreezeManager "FZ") and the answer stopped
 * half way. Android also moved the background process to slow cores (8.4 → 2.1 tokens/s).
 *
 * An app in the background cannot bring itself to the foreground (Android 12+), so the client on screen starts the
 * service with startForegroundService just before the request, and onStartCommand comes here. The notification goes
 * away shortly after the work ends (the next request may follow). If the client does not start it, the service works
 * only bound, as before.
 */
final class ForegroundMode {
    private static final String CHANNEL = StoredNames.TASKS_CHANNEL;
    private static final long LINGER_MS = 3000;

    private final Service service;
    private final int id;
    private final int text;
    private final Handler main = new Handler(Looper.getMainLooper());
    private int active;
    private int lastStartId = -1;
    private boolean inFront;

    private final Runnable release = new Runnable() {
        @Override
        public void run() {
            synchronized (ForegroundMode.this) {
                if (active > 0 || !inFront) return;
                inFront = false;
                if (Build.VERSION.SDK_INT >= 24) service.stopForeground(Service.STOP_FOREGROUND_REMOVE);
                else service.stopForeground(true);
                // Stops only if this was the last start; the service lives on as long as it is bound.
                service.stopSelfResult(lastStartId);
            }
        }
    };

    /** text: resource id of the notification text (the service has no context yet when the field is initialized). */
    ForegroundMode(Service service, int id, int text) {
        this.service = service;
        this.id = id;
        this.text = text;
    }

    /** From onStartCommand: the client used startForegroundService, so going to the foreground is mandatory. */
    synchronized void started(int startId) {
        lastStartId = startId;
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                service.startForeground(id, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                service.startForeground(id, notification());
            }
            inFront = true;
        } catch (RuntimeException e) {
            // the system did not allow it: the service goes on as a bound one
        }
        main.removeCallbacks(release);
        if (active == 0) main.postDelayed(release, LINGER_MS);
    }

    synchronized void workStarted() {
        active++;
        main.removeCallbacks(release);
    }

    synchronized void workFinished() {
        if (active > 0) active--;
        if (active == 0) main.postDelayed(release, LINGER_MS);
    }

    private Notification notification() {
        AppLanguage.apply(service); // Android 7–12: the selected language in a separate process
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager y = service.getSystemService(NotificationManager.class);
            // Every time: the name and description are updated to the current language of the app.
            NotificationChannel k = new NotificationChannel(CHANNEL,
                    service.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            k.setDescription(service.getString(R.string.notification_channel_description));
            k.setShowBadge(false);
            y.createNotificationChannel(k);
            b = new Notification.Builder(service, CHANNEL);
        } else {
            b = new Notification.Builder(service);
        }
        b.setSmallIcon(R.drawable.emblem_core)
                .setContentTitle("Goze")
                .setContentText(service.getString(text))
                .setOngoing(true)
                .setShowWhen(false);
        return b.build();
    }
}
