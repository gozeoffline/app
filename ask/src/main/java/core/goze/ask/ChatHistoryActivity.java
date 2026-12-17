package core.goze.ask;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.Texts;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/** Chat history: search, open, rename, delete. Result: EXTRA_CHAT (0 = new chat). */
public class ChatHistoryActivity extends Activity {
    /** Cards of the selected package, to hide the card line of the model in the previews (see {@link CardLink}). */
    private List<AskPackage.Card> cards;

    private ChatStore store;
    private EditText search;
    private TextView empty;
    private final List<ChatStore.Chat> chats = new ArrayList<>();
    private ChatAdapter adapter;

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        store = ChatStore.get(this);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        Ui.TopBar top = new Ui.TopBar(this, getString(R.string.chats_title));
        top.action(getString(R.string.chats_delete_all), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                deleteAll();
            }
        });
        screen.addView(top.view);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(Theme.L), dp(Theme.L), dp(Theme.L), 0);
        screen.addView(root, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        Button newChat = Ui.button(this, Ui.Kind.PRIMARY, getString(R.string.chats_new));
        newChat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                select(0);
            }
        });
        root.addView(newChat);

        search = Ui.input(this, getString(R.string.chats_search));
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refresh();
            }
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(Theme.M);
        root.addView(search, ap);

        empty = Ui.label(this, Theme.Style.CAPTION);
        empty.setTextColor(Ui.t().textMuted);
        empty.setPadding(0, dp(Theme.L), 0, dp(Theme.S));
        root.addView(empty);

        ListView list = new ListView(this);
        list.setDivider(new ColorDrawable(Ui.t().line));
        list.setDividerHeight(dp(Ui.t().lineWidth));
        adapter = new ChatAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> a, View v, int position, long id) {
                select(chats.get(position).id);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> a, View v, int position, long id) {
                options(chats.get(position));
                return true;
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen);
        setContentView(screen);
        refresh();
    }

    private void refresh() {
        chats.clear();
        chats.addAll(store.chats(search.getText().toString()));
        adapter.notifyDataSetChanged();
        boolean hasSearch = search.getText().length() > 0;
        empty.setText(chats.isEmpty()
                ? getString(hasSearch ? R.string.chats_no_match : R.string.chats_empty)
                : getString(R.string.chats_long_press_hint));
    }

    private void select(long id) {
        setResult(RESULT_OK, new Intent().putExtra("chat", id));
        finish();
    }

    private void options(final ChatStore.Chat s) {
        Ui.show(Ui.dialog(this)
                .setTitle(s.title)
                .setItems(new String[]{getString(R.string.action_rename), getString(R.string.action_delete)},
                        new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) rename(s);
                        else delete(s);
                    }
                }));
    }

    private void rename(final ChatStore.Chat s) {
        final EditText name = Ui.input(this, getString(R.string.chat_name_hint));
        name.setSingleLine(true);
        name.setText(s.title);
        name.setSelection(name.getText().length());
        LinearLayout container = new LinearLayout(this);
        container.setPadding(dp(Theme.XXL), dp(Theme.S), dp(Theme.XXL), 0);
        container.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.show(Ui.dialog(this)
                .setTitle(R.string.action_rename)
                .setView(container)
                .setPositiveButton(R.string.action_save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String newChat = name.getText().toString().trim();
                        if (!newChat.isEmpty()) store.rename(s.id, newChat);
                        refresh();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void delete(final ChatStore.Chat s) {
        Ui.show(Ui.dialog(this)
                .setMessage(getString(R.string.chat_delete_question, s.title))
                .setPositiveButton(R.string.action_delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        store.deleteChat(s.id);
                        refresh();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void deleteAll() {
        if (chats.isEmpty() && search.getText().length() == 0) return;
        Ui.show(Ui.dialog(this)
                .setMessage(R.string.chats_delete_all_question)
                .setPositiveButton(R.string.chats_delete_all, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        store.deleteAll();
                        refresh();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private int dp(int x) {
        return Ui.dp(this, x);
    }

    private final class ChatAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return chats.size();
        }

        @Override
        public Object getItem(int i) {
            return chats.get(i);
        }

        @Override
        public long getItemId(int i) {
            return chats.get(i).id;
        }

        @Override
        public View getView(int i, View old, ViewGroup top) {
            LinearLayout line;
            TextView title;
            TextView preview;
            if (old == null) {
                line = new LinearLayout(ChatHistoryActivity.this);
                line.setOrientation(LinearLayout.VERTICAL);
                line.setPadding(0, dp(Theme.M), 0, dp(Theme.M));
                title = Ui.label(ChatHistoryActivity.this, Theme.Style.BODY_STRONG);
                Ui.useContentDirection(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                preview = Ui.label(ChatHistoryActivity.this, Theme.Style.BODY_S);
                preview.setSingleLine(true);
                preview.setEllipsize(TextUtils.TruncateAt.END);
                preview.setTextColor(Ui.t().textMuted);
                line.addView(title);
                line.addView(preview);
            } else {
                line = (LinearLayout) old;
                title = (TextView) line.getChildAt(0);
                preview = (TextView) line.getChildAt(1);
            }
            ChatStore.Chat s = chats.get(i);
            title.setText(s.title);
            CharSequence time = DateUtils.getRelativeTimeSpanString(s.updated,
                    System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            if (cards == null) cards = PackageStore.selected(ChatHistoryActivity.this).cards;
            String shown = CardLink.text(s.last, cards, AppLanguage.active(ChatHistoryActivity.this).tag);
            String last = Markdown.format(ChatHistoryActivity.this, Texts.start(shown, 200)).toString();
            preview.setText(time + " · " + Ui.isolate(last.replaceAll("\\s+", " ")));
            return line;
        }
    }
}
