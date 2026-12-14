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

import core.goze.theme.Ui;
import core.goze.theme.AppLocale;
import core.goze.translate.TranslationLanguages;
import core.goze.theme.Theme;

import core.goze.api.ITranslationService;
import core.goze.api.ITranslationCallback;

/** The "Translate with Goze" window that appears after selecting text in any app. */
public class ProcessTextActivity extends Activity {
    private TextView output;
    private String text = "";
    private boolean sent;

    private final ITranslationCallback result = new ITranslationCallback.Stub() {
        @Override
        public void onPartial(String id, final String p) {
            add(p);
        }

        @Override
        public void onDone(String id) {
        }

        @Override
        public void onError(String id, int code) {
            add(getString(R.string.translate_failed, code));
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (sent) return;
            sent = true;
            try {
                AppLocale target = TranslationLanguages.target(ProcessTextActivity.this, text);
                AppLocale source = TranslationLanguages.source(ProcessTextActivity.this, text, target);
                ITranslationService.Stub.asInterface(binder).translateFrom("selection", text,
                        source == null ? null : source.prompt, target.prompt, 0, result);
            } catch (RemoteException e) {
                add(getString(R.string.service_unreachable));
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
        }
    };

    private void add(final String p) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                output.append(p);
            }
        });
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.setUpDialogActivity(this);
        super.onCreate(state);
        output = Ui.label(this, Theme.Style.BODY_L);
        Ui.useContentDirection(output);
        int b = Ui.dp(this, Theme.XXL);
        output.setPadding(b, b, b, b);
        output.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        setContentView(scroll);

        CharSequence chosen = getIntent().getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (chosen != null) text = chosen.toString();
        bindService(new Intent(this, TranslationService.class), connection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onDestroy() {
        unbindService(connection);
        super.onDestroy();
    }
}
