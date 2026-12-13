package core.goze.ask;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;

import core.goze.R;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/** Settings of Ask: the package (what Ask is for) and the answer length (the choice that affects speed most). */
public class AskSettingsActivity extends Activity {
    private static final String[] LENGTH_CODES = {AskSettings.SHORT, AskSettings.MEDIUM, AskSettings.LONG};
    private static final int[][] LENGTH_TEXTS = {
            {R.string.answer_length_short, R.string.answer_length_short_description},
            {R.string.answer_length_medium, R.string.answer_length_medium_description},
            {R.string.answer_length_long, R.string.answer_length_long_description},
    };

    private static final int PICK_PACKAGE = 1;
    private LinearLayout options;
    private LinearLayout packages;

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(new Ui.TopBar(this, getString(R.string.settings_title)).view);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(Theme.L), dp(Theme.L), dp(Theme.L), dp(Theme.XL));

        TextView pb = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.package_title));
        pb.setTextColor(Ui.t().textMuted);
        content.addView(pb);
        TextView pa = Ui.label(this, Theme.Style.BODY_S, getString(R.string.package_description));
        pa.setTextColor(Ui.t().textSecondary);
        pa.setPadding(0, dp(Theme.S), 0, dp(Theme.M));
        content.addView(pa);
        packages = new LinearLayout(this);
        packages.setOrientation(LinearLayout.VERTICAL);
        content.addView(packages);
        Button add = Ui.button(this, Ui.Kind.OUTLINED, getString(R.string.package_add));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_PACKAGE);
                } catch (RuntimeException e) {
                    Ui.hint(v, getString(R.string.file_picker_missing));
                }
            }
        });
        content.addView(add, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        fillPackages();
        if (saved == null) packageFromOutside(getIntent());

        TextView title = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.answer_length_title));
        title.setTextColor(Ui.t().textMuted);
        title.setPadding(0, dp(Theme.X3), 0, 0);
        content.addView(title);
        TextView description = Ui.label(this, Theme.Style.BODY_S, getString(R.string.answer_length_description));
        description.setTextColor(Ui.t().textSecondary);
        description.setPadding(0, dp(Theme.S), 0, dp(Theme.M));
        content.addView(description);
        options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        content.addView(options);
        fill();

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(root);
        setContentView(root);
    }

    private void fill() {
        options.removeAllViews();
        Theme t = Ui.t();
        String selected = AskSettings.length(this);
        for (int i = 0; i < LENGTH_CODES.length; i++) {
            final String[] u = {LENGTH_CODES[i], getString(LENGTH_TEXTS[i][0]),
                    getString(LENGTH_TEXTS[i][1])};
            boolean self = u[0].equals(selected);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(Theme.L), dp(Theme.M), dp(Theme.L), dp(Theme.M));
            card.setBackground(new RippleDrawable(ColorStateList.valueOf((t.text & 0x00FFFFFF) | 0x22000000),
                    Ui.shape(this, self ? t.backgroundSoft : t.background, self ? t.accent : t.line, t.cardCorner),
                    Ui.shape(this, Color.WHITE, Color.TRANSPARENT, t.cardCorner)));
            TextView name = Ui.label(this, Theme.Style.BODY_STRONG, self ? u[1] + "  ✓" : u[1]);
            name.setTextColor(self ? t.accentSoft : t.textStrong);
            card.addView(name);
            TextView detail = Ui.label(this, Theme.Style.CAPTION, u[2]);
            detail.setTextColor(t.textSecondary);
            card.addView(detail);
            card.setContentDescription(u[1] + (self ? ", " + getString(R.string.state_selected) : "") + ". " + u[2]);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AskSettings.length(AskSettingsActivity.this, u[0]);
                    fill();
                    Ui.hint(options, getString(R.string.settings_saved, u[1]));
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(Theme.S);
            options.addView(card, p);
        }
    }

    private void fillPackages() {
        packages.removeAllViews();
        Theme t = Ui.t();
        String selected = PackageStore.selected(this).id;
        for (final AskPackage p : PackageStore.all(this)) {
            boolean self = p.id.equals(selected);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(Theme.L), dp(Theme.M), dp(Theme.L), dp(Theme.M));
            card.setBackground(new RippleDrawable(ColorStateList.valueOf((t.text & 0x00FFFFFF) | 0x22000000),
                    Ui.shape(this, self ? t.backgroundSoft : t.background, self ? t.accent : t.line, t.cardCorner),
                    Ui.shape(this, Color.WHITE, Color.TRANSPARENT, t.cardCorner)));
            TextView name = Ui.label(this, Theme.Style.BODY_STRONG, self ? p.name + "  ✓" : p.name);
            name.setTextColor(self ? t.accentSoft : t.textStrong);
            card.addView(name);
            TextView origin = Ui.label(this, Theme.Style.CAPTION_STRONG, p.origin(this));
            origin.setTextColor(t.textSecondary);
            card.addView(origin);
            if (!p.description.isEmpty()) {
                TextView detail = Ui.label(this, Theme.Style.CAPTION, p.description);
                Ui.useContentDirection(detail); // the package may not be in the interface language
                detail.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                detail.setTextColor(t.textSecondary);
                card.addView(detail);
            }
            if (!p.builtIn) {
                Button remove = Ui.button(this, Ui.Kind.CHIP, getString(R.string.action_remove));
                remove.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmRemoval(p);
                    }
                });
                LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                kp.topMargin = dp(Theme.S);
                card.addView(remove, kp);
            }
            card.setContentDescription(p.name + (self ? ", " + getString(R.string.state_selected) : "") + ". "
                    + p.origin(this) + ". "
                    + p.description);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    PackageStore.select(AskSettingsActivity.this, p.id);
                    fillPackages();
                    Ui.hint(packages, getString(R.string.package_selected, p.name));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(Theme.S);
            packages.addView(card, lp);
        }
    }

    private void confirmRemoval(final AskPackage p) {
        Ui.show(Ui.dialog(this)
                .setTitle(R.string.package_remove_question)
                .setMessage(getString(R.string.package_remove_message, p.name, p.publisher))
                .setPositiveButton(R.string.action_remove, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        PackageStore.remove(AskSettingsActivity.this, p.id);
                        fillPackages();
                        Ui.hint(packages, getString(R.string.package_removed));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    @Override
    protected void onActivityResult(int request, int resultCode, Intent data) {
        if (request != PICK_PACKAGE || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        importFrom(data.getData());
    }

    /** A zip that arrives through "Open" in a file manager or through "Share → Add as Goze package". */
    private void packageFromOutside(Intent intent) {
        android.net.Uri uri = null;
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        }
        if (uri == null) return;
        // Only content addresses given by another app are accepted, not file paths and not our own provider: another
        // app must not trick Goze into reading Goze's own files.
        String authority = uri.getAuthority();
        if (!"content".equals(uri.getScheme()) || authority == null || authority.startsWith(getPackageName())) {
            Ui.show(Ui.dialog(this).setTitle(R.string.package_add_failed)
                    .setMessage(R.string.file_open_failed).setPositiveButton(R.string.action_ok, null));
            return;
        }
        importFrom(uri);
    }

    private void importFrom(final android.net.Uri uri) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                AskPackage p = null;
                String error = null;
                try (InputStream g = getContentResolver().openInputStream(uri)) {
                    if (g == null) throw new AskPackage.PackageException(getString(R.string.file_open_failed));
                    p = PackageStore.importFrom(AskSettingsActivity.this, g);
                } catch (AskPackage.PackageException e) {
                    error = e.getMessage();
                } catch (Exception e) {
                    error = getString(R.string.file_read_failed);
                }
                final AskPackage added = p;
                final String problem = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        fillPackages();
                        if (added != null) added(added);
                        else Ui.show(Ui.dialog(AskSettingsActivity.this).setTitle(R.string.package_add_failed)
                                .setMessage(problem).setPositiveButton(R.string.action_ok, null));
                    }
                });
            }
        }).start();
    }

    private void added(final AskPackage p) {
        StringBuilder m = new StringBuilder(p.origin(this));
        if (!p.description.isEmpty()) m.append("\n\n").append(p.description);
        m.append("\n\n").append(getString(p.instructions.isEmpty() ? R.string.package_contents
                : R.string.package_contents_with_instructions,
                p.suggestions.size(), p.cards.size()));
        m.append("\n\n").append(getString(R.string.package_not_reviewed));
        Ui.show(Ui.dialog(this)
                .setTitle(getString(R.string.package_added, p.name))
                .setMessage(m)
                .setPositiveButton(R.string.action_use, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        PackageStore.select(AskSettingsActivity.this, p.id);
                        fillPackages();
                        Ui.hint(packages, getString(R.string.package_selected, p.name));
                    }
                })
                .setNegativeButton(R.string.action_not_now, null));
    }

    private int dp(float x) {
        return Ui.dp(this, x);
    }
}
