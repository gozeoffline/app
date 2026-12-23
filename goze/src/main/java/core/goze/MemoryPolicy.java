package core.goze;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import java.io.File;

/**
 * Two models in memory together (translation about 2.0–2.3 GB + chat about 1.75 GB PSS) make the system kill the app on
 * phones with little RAM. Phones with less than 7 GiB in total (6 GB and below) follow a one-model rule: before a
 * service loads its model it tells the other one, which releases its model at once if idle, or after its current work.
 * A released model is loaded again when needed (about 4–5 s). With 8 GB or more both models stay loaded (no waiting
 * when switching). To force the rule for measurements: create the file {@link StoredNames#SINGLE_MODEL_FILE} in files/.
 */
public final class MemoryPolicy {
    private static final String RELEASE = "core.goze.action.RELEASE_MODEL";
    private static final String WHO = "who";
    /** A broadcast that only this app can send and receive (signature permission). */
    private static final String PERMISSION = "core.goze.permission.INTERNAL";
    private static final long LIMIT = 7L << 30;

    private MemoryPolicy() {
    }

    public static boolean singleModel(Context c) {
        if (new File(c.getFilesDir(), StoredNames.SINGLE_MODEL_FILE).exists()) return true;
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        if (am.isLowRamDevice()) return true;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(m);
        return m.totalMem > 0 && m.totalMem < LIMIT;
    }

    /** Called just before the model is loaded (on the service's thread). */
    static void beforeLoading(Context c, String who) {
        if (!singleModel(c)) return;
        c.sendBroadcast(new Intent(RELEASE).setPackage(c.getPackageName()).putExtra(WHO, who), PERMISSION);
    }

    /**
     * Listens to the other service (ignores its own messages); unregistered with unregisterReceiver when the service
     * stops.
     */
    static BroadcastReceiver listen(Context c, final String who, final Runnable release) {
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context x, Intent i) {
                if (!who.equals(i.getStringExtra(WHO))) release.run();
            }
        };
        IntentFilter f = new IntentFilter(RELEASE);
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(r, f, PERMISSION, null, Context.RECEIVER_NOT_EXPORTED);
        else c.registerReceiver(r, f, PERMISSION, null);
        return r;
    }
}
