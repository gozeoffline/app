package core.goze;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Debug builds only: starts the Wi-Fi sharing server without a screen (to test it from a computer through adb forward).
 * <pre>adb shell am start -n core.goze/.SharingCheckActivity --es code 123456</pre>
 *
 * Stops by itself after 10 minutes.
 */
public class SharingCheckActivity extends Activity {
    private static LocalServer server;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String code = getIntent().getStringExtra("code");
        if (code == null) code = "123456";
        if (server != null) server.stop();
        try {
            server = new LocalServer(this, 8765, code, ShareProvider.files(this));
            Log.i("GozeCheck", "sharing: " + ShareProvider.files(this).keySet());
            final LocalServer self = server;
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    self.stop();
                    if (server == self) server = null;
                }
            }, 10 * 60 * 1000);
        } catch (Exception e) {
            Log.e("GozeCheck", "sharing failed", e);
        }
        finish();
    }
}
