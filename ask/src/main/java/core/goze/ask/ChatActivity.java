package core.goze.ask;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import core.goze.api.IChatService;
import core.goze.api.IChatCallback;
import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;
import core.goze.theme.Texts;
import core.goze.translate.Voices;
import core.goze.theme.Ui;
import core.goze.theme.Theme;

/** The chat screen. Opens with a new chat; older ones are under "Chats". */
public class ChatActivity extends Activity {
    private static final int HISTORY = 1;
    private static final int SAVE_PDF = 2;
    private static final String CARD_LINK = "card-link";
    /** Upper limit of the history sent to the model; the service also trims what does not fit the context. */
    private static final int HISTORY_CHARACTERS = 24000;

    /** The selected package: welcome text, suggestions, instructions, cards (by default the built-in "Emergency"). */
    private AskPackage pack;
    private String packSignature;

    private ChatStore store;
    private long chatId;
    private final List<ChatStore.Message> messages = new ArrayList<>();

    private LinearLayout list;
    private ScrollView scroll;
    private EditText input;
    private ImageButton sendButton;
    /** Current icon of the send button: "send", "stop" or "close" (leave the queue). */
    private String sendAction = "send";
    private TextView state;
    private View actions;

    private IChatService service;
    private boolean bound;
    private boolean firstRequest = true;
    private String activeRequest;
    /** The chat whose answer is being written; writing goes on and is saved there even while another chat is open. */
    private long activeChat;
    /** Chats waiting for an answer, in order. */
    private final List<Long> queue = new ArrayList<>();
    private TextView queueView;
    private boolean closing;
    private StringBuilder answer;
    private TextView answerView;
    /** The messages of the request being answered, for the check of the card its answer names. */
    private String[] sentRoles, sentContents;
    /** The card the finished answer named, while the model is asked whether it fits (see check); else null. */
    private AskPackage.Card checking;
    private final StringBuilder checkReply = new StringBuilder();
    /** The answer with the card line being checked: saved as it is only if the model says yes. */
    private String checked;
    /** The finished answer named no card and the model is asked which card fits (see pick). */
    private boolean picking;
    private final StringBuilder pickReply = new StringBuilder();
    private Ui.TopBar top;
    private VoiceInput tts;
    /** The request that processes the system instructions ahead of time (see warmUp); its answer is not used. */
    private volatile String warmUpRequest;
    /** The question and answer chosen for saving (until the file picker returns). */
    private String pdfQuestion, pdfAnswer;
    private TextToSpeech reader;
    private boolean readerReady;
    private String pendingReading;
    private ImageButton readButton;
    private ImageButton microphone;
    /** The text in the input field when listening started; recognized speech is appended to it. */
    private String textBeforeVoice = "";

    @Override
    protected void onCreate(Bundle saved) {
        Ui.activity(this);
        super.onCreate(saved);
        store = ChatStore.get(this);
        pack = PackageStore.selected(this);
        packSignature = pack.signature();
        // Open the database right away: leftovers of deleted chats from an old version are cleaned at startup.
        new Thread(new Runnable() {
            @Override
            public void run() {
                store.getWritableDatabase();
            }
        }).start();
        // Do not keep a picture of the chat in the recent apps screen.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        top = new Ui.TopBar(this);
        // icons: buttons with text left no room for the title in languages such as German and Tamil
        top.iconAction("new", getString(R.string.ask_new_chat), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newChat();
            }
        });
        top.iconAction("history", getString(R.string.chats_title), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(ChatActivity.this, ChatHistoryActivity.class), HISTORY);
            }
        });
        top.iconAction("settings", getString(R.string.settings_title), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ChatActivity.this, AskSettingsActivity.class));
            }
        });
        root.addView(top.view);

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(Theme.L), dp(Theme.S), dp(Theme.L), dp(Theme.L));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        state = Ui.label(this, Theme.Style.CAPTION);
        state.setTextColor(Ui.t().textMuted);
        state.setPadding(dp(Theme.L), 0, dp(Theme.L), 0);
        root.addView(state);

        LinearLayout inputBar = new LinearLayout(this);
        inputBar.setGravity(Gravity.BOTTOM);
        // Baseline alignment is off: otherwise Send sticks to the first line of a multi-line input.
        inputBar.setBaselineAligned(false);
        inputBar.setPadding(dp(Theme.M), dp(Theme.S), dp(Theme.M), dp(Theme.M));
        input = Ui.input(this, getString(R.string.ask_input_hint));
        input.setId(R.id.ask_input); // keeps the draft when the screen is rebuilt
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(6);
        // The keyboard must not learn from these texts (personal dictionary, suggestions).
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        gp.setMarginEnd(dp(Theme.S));
        inputBar.addView(input, gp);
        if (VoiceInput.isSupported()) {
            tts = new VoiceInput(this, voiceListener);
            microphone = Ui.iconButton(this, "microphone", getString(R.string.ask_voice_typing));
            microphone.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (tts.isListening()) {
                        tts.stop();
                    } else {
                        textBeforeVoice = input.getText().toString().trim();
                        tts.start();
                    }
                }
            });
            LinearLayout.LayoutParams mp = (LinearLayout.LayoutParams) microphone.getLayoutParams();
            mp.setMarginEnd(dp(Theme.S));
            inputBar.addView(microphone, mp);
        }
        sendButton = Ui.iconButton(this, "send", getString(R.string.action_send));
        Ui.setIconButtonKind(sendButton, Ui.Kind.PRIMARY);
        sendButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendButtonClicked();
            }
        });
        inputBar.addView(sendButton);
        root.addView(Ui.divider(this));
        root.addView(inputBar);
        Ui.applyInsets(root);
        setContentView(root);

        long id = saved != null ? saved.getLong("chat", 0) : 0;
        if (id != 0 && store.title(id) != null) load(id);
        else newChat();
        if (saved == null) sharedText(getIntent());

        Intent intent = new Intent("core.goze.CHAT").setPackage(getPackageName());
        bound = bindService(intent, connection, Context.BIND_AUTO_CREATE);
        if (!bound) state.setText(R.string.service_start_failed);
    }

    // The connection lasts as long as the screen: the model stays in memory in the background and the answer is not cut
    // off.
    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = IChatService.Stub.asInterface(binder);
            try {
                if (!service.isModelReady()) {
                    state.setText(R.string.ask_no_model);
                } else if (activeRequest == null) {
                    state.setText("");
                    next(); // those queued while the connection was down
                    if (activeRequest == null) warmUp();
                }
            } catch (RemoteException e) {
                service = null;
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            if (activeRequest != null) finish(getString(R.string.ask_service_stopped));
        }

        // If the system force-stops the model service (for example MIUI's memory service), the connection dies and does
        // not come back by itself.
        @Override
        public void onBindingDied(ComponentName name) {
            service = null;
            if (activeRequest != null) finish(getString(R.string.ask_service_stopped));
            if (bound) unbindService(this);
            bound = false;
            if (closing) return;
            Intent intent = new Intent("core.goze.CHAT").setPackage(getPackageName());
            bound = bindService(intent, this, Context.BIND_AUTO_CREATE);
        }
    };

    private final IChatCallback.Stub result = new IChatCallback.Stub() {
        @Override
        public void onPartial(final String requestId, final String text) {
            // the instructions are processed and the first part has arrived: enough
            if (requestId.equals(warmUpRequest)) {
                warmUpRequest = null;
                IChatService s = service;
                try {
                    if (s != null) s.cancel(requestId);
                } catch (RemoteException ignored) {
                    // the service has stopped
                }
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!requestId.equals(activeRequest)) return;
                    if (picking) {
                        pickReply.append(text);
                        readPick(false);
                        return;
                    }
                    if (checking != null) {
                        checkReply.append(text);
                        Boolean yes = CardLink.confirmed(checkReply.toString(), false);
                        if (yes != null) endCheck(yes);
                        return;
                    }
                    answer.append(text);
                    if (answerView == null) return; // another chat is open
                    boolean atBottom = isAtBottom();
                    state.setText("");
                    answerView.setText(Markdown.format(ChatActivity.this, shown(answer.toString())));
                    if (atBottom) scrollDown();
                }
            });
        }

        @Override
        public void onDone(final String requestId, final boolean truncated) {
            if (requestId.equals(warmUpRequest)) warmUpRequest = null;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!requestId.equals(activeRequest)) return;
                    if (picking) readPick(true);
                    else if (checking == null) finish(truncated ? getString(R.string.ask_answer_truncated) : null);
                    else endCheck(Boolean.TRUE.equals(CardLink.confirmed(checkReply.toString(), true)));
                }
            });
        }

        @Override
        public void onError(final String requestId, final int code) {
            if (requestId.equals(warmUpRequest)) warmUpRequest = null;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!requestId.equals(activeRequest)) return;
                    if (picking) endPick(null);
                    else if (checking != null) endCheck(false);
                    else finish(errorText(code));
                }
            });
        }
    };

    private String errorText(int code) {
        switch (code) {
            case IChatService.ERROR_NO_MODEL:
                return getString(R.string.ask_no_model);
            case IChatService.ERROR_TOO_LONG:
                return getString(R.string.ask_message_too_long);
            case IChatService.ERROR_BUSY:
                return getString(R.string.service_busy);
            default:
                return getString(R.string.ask_answer_failed, code);
        }
    }

    // ---------------------------------------------------------------- chat flow

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || isChatBusy(chatId)) return;
        if (service == null) {
            state.setText(R.string.service_unreachable);
            return;
        }
        if (chatId == 0) {
            chatId = store.newChat(makeTitle(text));
            setTitle(store.title(chatId));
            list.removeAllViews(); // welcome
        }
        long id = store.addMessage(chatId, "user", text);
        messages.add(new ChatStore.Message(id, "user", text));
        input.setText("");
        removeActions();
        bubble("user", text);
        start(chatId);
    }

    /**
     * Asks for an answer at once if the engine is free; otherwise queues the chat (one engine, one answer at a time).
     */
    private void start(long chat) {
        if (activeRequest == null) {
            requestAnswer(chat);
            return;
        }
        if (!queue.contains(chat)) queue.add(chat);
        if (chat == chatId) showQueueBubble();
        showQueueNote();
        updateSendButton();
    }

    /** Starts the first valid chat in the queue (skips those deleted or already answered). */
    private void next() {
        while (activeRequest == null && service != null && !queue.isEmpty()) {
            long s = queue.remove(0);
            if (store.title(s) != null) requestAnswer(s);
        }
        updateSendButton();
    }

    /** Asks for an answer with the history. Does nothing if the last message is not the user's. */
    private void requestAnswer(long chat) {
        List<ChatStore.Message> m = chat == chatId ? messages : store.messages(chat);
        if (m.isEmpty() || !"user".equals(m.get(m.size() - 1).role)) return;
        List<String> roles = new ArrayList<>();
        List<String> contents = new ArrayList<>();
        roles.add("system");
        contents.add(systemMessage());
        int start = m.size() - 1;
        int total = m.get(start).content.length();
        while (start > 0 && total + m.get(start - 1).content.length() <= HISTORY_CHARACTERS) {
            start--;
            total += m.get(start).content.length();
        }
        while (start < m.size() - 1 && !"user".equals(m.get(start).role)) start++;
        AppLocale appLanguage = AppLanguage.active(this);
        for (int i = start; i < m.size(); i++) {
            roles.add(m.get(i).role);
            contents.add("user".equals(m.get(i).role)
                    ? AnswerLanguage.forModel(m.get(i).content, appLanguage) : m.get(i).content);
        }

        answer = new StringBuilder();
        activeChat = chat;
        activeRequest = UUID.randomUUID().toString();
        if (chat == chatId) {
            removeQueueBubble();
            removeActions();
            answerView = bubble("assistant", "…");
            state.setText(firstRequest ? R.string.ask_thinking_first : R.string.ask_thinking);
        } else {
            answerView = null;
            showQueueNote();
        }
        firstRequest = false;
        updateSendButton();
        sentRoles = roles.toArray(new String[0]);
        sentContents = contents.toArray(new String[0]);
        try {
            requestForeground();
            service.chat(activeRequest, sentRoles, sentContents, result);
        } catch (RemoteException | RuntimeException e) {
            finish(getString(R.string.service_unreachable));
        }
    }

    /**
     * Warm-up: as soon as the model is loaded, lets the service process the system instructions. The service keeps the
     * prompt cached, so the user's first question only needs its own text processed (first part in about 0.6 s instead
     * of 4.3 s on a Helio G99). Cancelled when the first part arrives. The contract does not change: this is an
     * ordinary chat request with an empty question.
     */
    private void warmUp() {
        if (service == null || activeRequest != null || !queue.isEmpty() || warmUpRequest != null) return;
        String id = "warm-up-" + UUID.randomUUID();
        warmUpRequest = id;
        requestForeground(); // on battery, keep MIUI from freezing the service
        try {
            service.chat(id, new String[]{"system", "user"}, new String[]{systemMessage(), ""}, result);
        } catch (RemoteException | RuntimeException e) {
            warmUpRequest = null;
        }
    }

    private String systemMessage() {
        String date = new SimpleDateFormat("d MMMM yyyy, EEEE", Locale.getDefault()).format(new Date());
        return "You are " + getString(R.string.app_name_ask)
                + ", a helpful assistant that runs fully offline on the user's phone."
                + " Always answer in the language of the user's last message."
                // The purpose of the package (built-in "Emergency": safety first, short steps, emergency number). When
                // the package changes, the cache recomputes everything after this point.
                + pack.instructionsSuffix()
                + CardLink.instructions(pack.cards, AppLanguage.active(this).tag)
                + " The app (not you) can save any answer as a PDF: the user taps the PDF button under the answer."
                + " If the user asks for a PDF, document or file: write only the content itself as plain text or"
                + " Markdown, then add one short plain sentence in the user's language saying they can tap the PDF"
                + " button under this answer to save it. Never say you are unable to make a PDF."
                + " Never write HTML, buttons, links or code to create a file."
                + " If you are not sure about something, say so instead of guessing."
                + " You have no internet access and your knowledge may be out of date."
                // Parts that can change come last, so that the earlier part stays the same in the service's cache.
                + AskSettings.lengthInstruction(this)
                + " Today's date: " + date + ".";
    }

    private void stop() {
        if (activeRequest == null) return;
        try {
            if (service != null) service.cancel(activeRequest);
        } catch (RemoteException ignored) {
            // the service has stopped
        }
        finish(getString(R.string.stopped));
    }

    /** Takes the open chat out of the queue; the question stays and can be asked again with "Try again". */
    private void leaveQueue() {
        queue.remove(chatId);
        removeQueueBubble();
        showActions();
        showQueueNote();
        updateSendButton();
    }

    /**
     * Ends the answer being written. If it ended by itself, the model is first asked whether the card it names fits
     * (see check) or, if it names none, which card fits (see pick); otherwise the answer is saved. note: text for the
     * status line.
     */
    private void finish(String note) {
        if (activeRequest == null) return;
        String c = answer.toString().trim();
        if (checking != null || picking) { // stopped or the service is gone: the answer stays, without a card
            save(shown(c), null);
            return;
        }
        AskPackage.Card card = CardLink.card(c, pack.cards, AppLanguage.active(this).tag);
        boolean ask = note == null && service != null && !c.isEmpty() && store.title(activeChat) != null;
        if (card != null && ask) {
            check(c, card);
        } else if (card == null && ask && !pack.cards.isEmpty()) {
            pick(c);
        } else {
            save(card == null ? c : shown(c), note);
        }
    }

    /**
     * Asks the model, in the same chat, which card fits the question when its answer c named none ({@link
     * CardLink#pickQuestion}): the model often ends a list of steps without the card line. The card it names is then
     * checked like one named in the answer (see check).
     */
    private void pick(String c) {
        picking = true;
        pickReply.setLength(0);
        if (!askAfter(c, CardLink.pickQuestion())) endPick(null);
    }

    /** Reads the reply to the pick; once its first line is whole, the pick ends. complete: the reply has ended. */
    private void readPick(boolean complete) {
        String line = CardLink.firstLine(pickReply.toString(), complete);
        if (line != null) endPick(CardLink.picked(line, pack.cards, AppLanguage.active(this).tag));
    }

    /** The reply to the pick: the card it names is checked with its card line added; without one the answer is saved. */
    private void endPick(AskPackage.Card card) {
        cancelActive(); // the first line is enough
        picking = false;
        String c = answer.toString().trim();
        if (card == null) {
            save(c, null);
        } else {
            check(CardLink.withLine(c, card, pack.cards, AppLanguage.active(this).tag), card);
        }
    }

    /**
     * Asks the model, in the same chat, whether the card its answer c names fits the question ({@link
     * CardLink#checkQuestion}). The answer is saved when the first word of the reply has come. The answer is already
     * on the screen; the card button appears after the reply.
     */
    private void check(String c, AskPackage.Card card) {
        checking = card;
        checked = c;
        checkReply.setLength(0);
        if (!askAfter(c, CardLink.checkQuestion(card))) endCheck(false);
    }

    /** Sends the last request again with its answer c and one more question of the app; false if it could not. */
    private boolean askAfter(String c, String question) {
        activeRequest = UUID.randomUUID().toString();
        int n = sentRoles.length;
        String[] roles = Arrays.copyOf(sentRoles, n + 2);
        String[] contents = Arrays.copyOf(sentContents, n + 2);
        roles[n] = "assistant";
        contents[n] = c;
        roles[n + 1] = "user";
        contents[n + 1] = question;
        try {
            requestForeground();
            service.chat(activeRequest, roles, contents, result);
            return true;
        } catch (RemoteException | RuntimeException e) {
            return false;
        }
    }

    /** The reply to the check: saves the answer, with its card line only if the model said yes. */
    private void endCheck(boolean yes) {
        cancelActive(); // the first word is enough
        save(yes ? checked : shown(checked), null);
    }

    private void cancelActive() {
        try {
            if (service != null) service.cancel(activeRequest);
        } catch (RemoteException ignored) {
            // the service has stopped
        }
    }

    /** Saves the answer unless empty, shows it, then starts the next request. note: text for the status line. */
    private void save(String c, String note) {
        activeRequest = null;
        checking = null;
        checked = null;
        picking = false;
        boolean visible = answerView != null && chatId == activeChat;
        long id = 0;
        if (!c.isEmpty() && store.title(activeChat) != null) { // the chat may have been deleted meanwhile
            id = store.addMessage(activeChat, "assistant", c);
        }
        if (visible) {
            if (id != 0) {
                messages.add(new ChatStore.Message(id, "assistant", c));
                answerView.setText(Markdown.format(this, shown(c)));
                View link = cardButton(c);
                if (link != null) list.addView(link, list.indexOfChild(answerView) + 1);
            } else {
                list.removeView(answerView);
            }
            showActions();
        }
        answerView = null;
        state.setText(visible && note != null ? note : "");
        if (!closing) next();
        if (activeRequest == null || chatId != activeChat) showQueueNote();
        updateSendButton();
    }

    private void regenerate() {
        if (isChatBusy(chatId) || messages.isEmpty()) return;
        ChatStore.Message last = messages.get(messages.size() - 1);
        removeActions();
        if ("assistant".equals(last.role)) {
            store.deleteMessage(last.id);
            messages.remove(messages.size() - 1);
            if (CARD_LINK.equals(list.getChildAt(list.getChildCount() - 1).getTag())) {
                list.removeViewAt(list.getChildCount() - 1);
            }
            list.removeViewAt(list.getChildCount() - 1);
        }
        if (!messages.isEmpty()) start(chatId);
    }

    /** Is an answer being written in this chat, or is it queued? */
    private boolean isChatBusy(long chat) {
        return chat != 0 && ((activeRequest != null && chat == activeChat) || queue.contains(chat));
    }

    /** Send / Stop / Leave the queue, depending on the state of the open chat. */
    private void updateSendButton() {
        String icon = activeRequest != null && chatId == activeChat ? "stop"
                : chatId != 0 && queue.contains(chatId) ? "close" : "send";
        if (icon.equals(sendAction)) return;
        sendAction = icon;
        // Familiar icons: the up arrow sends, the square stops, the cross leaves the queue.
        Ui.icon(sendButton, icon, getString(icon.equals("send") ? R.string.action_send
                : icon.equals("stop") ? R.string.action_stop : R.string.ask_leave_queue));
        Ui.setIconButtonKind(sendButton, icon.equals("close") ? Ui.Kind.OUTLINED
                : Ui.Kind.PRIMARY);
    }

    private void sendButtonClicked() {
        if (tts != null) tts.close();
        stopReading(); // a new question ends the reading of the previous answer
        if (activeRequest != null && chatId == activeChat) stop();
        else if (chatId != 0 && queue.contains(chatId)) leaveQueue();
        else send();
    }

    /** Information about the open chat while an answer is being written in another one. */
    private void showQueueNote() {
        if (activeRequest == null || chatId == activeChat) return;
        int place = queue.indexOf(chatId);
        state.setText(place >= 0 ? getString(R.string.ask_queue_position, place + 1)
                : getString(R.string.ask_queue_other_chat));
    }

    private void showQueueBubble() {
        removeQueueBubble();
        TextView t = Ui.label(this, Theme.Style.BODY_S, getString(R.string.ask_queue_note));
        t.setTextColor(Ui.t().textMuted);
        t.setPadding(0, dp(Theme.M), 0, dp(Theme.XS));
        queueView = t;
        list.addView(t);
        scrollDown();
    }

    private void removeQueueBubble() {
        if (queueView != null) list.removeView(queueView);
        queueView = null;
    }

    // ---------------------------------------------------------------- view

    /** A running answer does not stop: it goes on being written to its own chat. */
    private void newChat() {
        answerView = null;
        queueView = null;
        chatId = 0;
        messages.clear();
        setTitle(R.string.app_name_ask);
        list.removeAllViews();
        actions = null;
        showWelcome();
        state.setText("");
        showQueueNote();
        updateSendButton();
    }

    private void load(long id) {
        answerView = null;
        queueView = null;
        chatId = id;
        messages.clear();
        messages.addAll(store.messages(id));
        setTitle(store.title(id));
        list.removeAllViews();
        actions = null;
        for (ChatStore.Message m : messages) {
            bubble(m.role, m.content);
            View link = "assistant".equals(m.role) ? cardButton(m.content) : null;
            if (link != null) list.addView(link);
        }
        if (activeRequest != null && id == activeChat) {
            answerView = bubble("assistant", answer.length() == 0 ? "…" : shown(answer.toString())); // still being written
        } else if (queue.contains(id)) {
            showQueueBubble();
        } else if (messages.isEmpty()) {
            showWelcome();
        } else {
            showActions();
        }
        state.setText("");
        showQueueNote();
        updateSendButton();
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.scrollTo(0, list.getHeight());
            }
        });
    }

    private void showWelcome() {
        android.widget.ImageView emblem = Ui.emblem(this, 56);
        LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) emblem.getLayoutParams();
        ap.topMargin = dp(Theme.X3);
        list.addView(emblem, ap);
        TextView top = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.ask_offline_here));
        top.setTextColor(Ui.t().textMuted);
        top.setPadding(0, dp(Theme.XL), 0, dp(Theme.S));
        list.addView(top);
        TextView title = Ui.label(this, Theme.Style.DISPLAY_M,
                pack.welcomeTitle.isEmpty() ? getString(R.string.ask_welcome_title) : pack.welcomeTitle);
        Ui.useContentDirection(title);
        title.setTextColor(Ui.t().textStrong);
        list.addView(title);
        TextView t = Ui.label(this, Theme.Style.BODY_S, pack.welcomeText.isEmpty()
                ? getString(R.string.ask_welcome_text) : pack.welcomeText);
        Ui.useContentDirection(t);
        t.setTextColor(Ui.t().textSecondary);
        t.setPadding(0, dp(Theme.S), 0, dp(Theme.XXL));
        list.addView(t);
        if (!pack.builtIn) {
            TextView k = Ui.label(this, Theme.Style.CAPTION,
                    getString(R.string.ask_package_origin, pack.name, pack.origin(this)));
            k.setTextColor(Ui.t().textMuted);
            k.setPadding(0, 0, 0, dp(Theme.L));
            list.addView(k);
        }
        if (!pack.cards.isEmpty()) {
            TextView kb = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.ask_ready_cards));
            kb.setTextColor(Ui.t().textMuted);
            kb.setPadding(0, 0, 0, dp(Theme.S));
            list.addView(kb);
            for (final AskPackage.Card card : pack.cards) {
                Button b = Ui.button(this, Ui.Kind.OUTLINED, card.title);
                Ui.style(b, Theme.Style.BODY_S_STRONG);
                Ui.useContentDirection(b);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(ChatActivity.this, CardActivity.class)
                                .putExtra(CardActivity.PACKAGE, pack.id).putExtra(CardActivity.FILE, card.file));
                    }
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                p.bottomMargin = dp(Theme.S);
                list.addView(b, p);
            }
            if (!pack.suggestions.isEmpty()) {
                TextView ob = Ui.label(this, Theme.Style.OVERLINE, getString(R.string.ask_questions));
                ob.setTextColor(Ui.t().textMuted);
                ob.setPadding(0, dp(Theme.L), 0, dp(Theme.S));
                list.addView(ob);
            }
        }
        for (final String o : pack.suggestions) {
            Button b = Ui.button(this, Ui.Kind.OUTLINED, o);
            Ui.style(b, Theme.Style.BODY_S);
            Ui.useContentDirection(b);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    input.setText(o); // one tap in an emergency: send right away
                    send();
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(Theme.S);
            list.addView(b, p);
        }
    }

    private TextView bubble(String role, String text) {
        TextView t = Ui.label(this, Theme.Style.BODY);
        Ui.useContentDirection(t);
        t.setTextIsSelectable(true);
        LinearLayout.LayoutParams p;
        if ("user".equals(role)) {
            t.setText(text);
            Ui.box(t);
            t.setPadding(dp(Theme.L), dp(Theme.M), dp(Theme.L), dp(Theme.M));
            p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.gravity = Gravity.END;
            p.setMarginStart(dp(Theme.X5));
            p.topMargin = dp(Theme.L);
        } else {
            t.setText(Markdown.format(this, shown(text)));
            t.setPadding(0, dp(Theme.XS), 0, dp(Theme.XS));
            p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = dp(Theme.M);
        }
        list.addView(t, p);
        scrollDown();
        return t;
    }

    /** An answer without the card line of the model (see {@link CardLink}). */
    private String shown(String answer) {
        return CardLink.text(answer, pack.cards, AppLanguage.active(this).tag);
    }

    /** The button under an answer that opens the card the model named, or null. */
    private View cardButton(String answer) {
        final AskPackage.Card card = CardLink.card(answer, pack.cards, AppLanguage.active(this).tag);
        if (card == null) return null;
        Button b = Ui.button(this, Ui.Kind.OUTLINED, getString(R.string.ask_open_card, card.title));
        Ui.style(b, Theme.Style.BODY_S_STRONG);
        Ui.useContentDirection(b);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTag(CARD_LINK);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ChatActivity.this, CardActivity.class)
                        .putExtra(CardActivity.PACKAGE, pack.id).putExtra(CardActivity.FILE, card.file));
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(Theme.S);
        b.setLayoutParams(p);
        return b;
    }

    /** Actions with icons under the last answer: Copy, Read aloud, PDF, Regenerate. */
    private void showActions() {
        removeActions();
        if (messages.isEmpty()) return;
        final ChatStore.Message last = messages.get(messages.size() - 1);
        LinearLayout line = new LinearLayout(this);
        if ("assistant".equals(last.role)) {
            line.addView(smallButton("copy", getString(R.string.action_copy), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    copy(shown(last.content));
                    Ui.hint(v, getString(R.string.copied));
                }
            }));
            boolean reading = reader != null && reader.isSpeaking();
            readButton = smallButton(reading ? "stop" : "read_aloud",
                    getString(reading ? R.string.action_stop_reading : R.string.action_read_aloud),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            readAloud(shown(last.content));
                        }
                    });
            line.addView(readButton);
            line.addView(smallButton("pdf", getString(R.string.ask_save_pdf), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ui.hint(v, getString(R.string.ask_choose_location));
                    requestPdf(last);
                }
            }));
        }
        // Also for a question left without an answer (error, stopped): try again.
        line.addView(smallButton("refresh", getString("assistant".equals(last.role) ? R.string.ask_regenerate
                : R.string.ask_try_again),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Ui.hint(v, getString("assistant".equals(last.role) ? R.string.ask_rewriting
                                : R.string.ask_retrying));
                        regenerate();
                    }
                }));
        actions = line;
        list.addView(line);
    }

    private void removeActions() {
        if (actions != null) list.removeView(actions);
        actions = null;
    }

    private ImageButton smallButton(String icon, String name, View.OnClickListener d) {
        ImageButton b = Ui.iconButton(this, icon, name);
        Ui.setIconButtonKind(b, Ui.Kind.CHIP);
        b.setOnClickListener(d);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
        p.setMarginEnd(dp(Theme.S));
        p.topMargin = dp(Theme.S);
        b.setLayoutParams(p);
        return b;
    }

    private void copy(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name_ask), text));
    }

    private boolean isAtBottom() {
        return scroll.getScrollY() + scroll.getHeight() >= list.getHeight() - dp(80);
    }

    private void scrollDown() {
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.scrollTo(0, list.getHeight());
            }
        });
    }

    /** Title from the first question: at most 40 characters, without cutting a word. */
    static String makeTitle(String text) {
        String t = text.replaceAll("\\s+", " ").trim();
        if (t.length() <= 40) return t;
        int cut = t.lastIndexOf(' ', 40);
        return (cut > 20 ? t.substring(0, cut) : Texts.start(t, 40)) + "…";
    }

    private int dp(int x) {
        return Math.round(x * getResources().getDisplayMetrics().density);
    }

    // ---------------------------------------------------------------- menu and life cycle

    /** setTitle is shown in the top bar (there is no action bar). */
    @Override
    protected void onTitleChanged(CharSequence title, int color) {
        super.onTitleChanged(title, color);
        if (top != null) top.setSubtitle(getString(R.string.app_name_ask).contentEquals(title) ? null : title);
    }

    @Override
    protected void onActivityResult(int request, int resultCode, Intent data) {
        if (request == SAVE_PDF) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) writePdf(data.getData());
            return;
        }
        if (request != HISTORY) return;
        if (activeRequest != null && store.title(activeChat) == null) stop(); // the chat being written was deleted
        long chosen = data != null ? data.getLongExtra("chat", -1) : -1;
        if (resultCode == RESULT_OK && chosen > 0) {
            load(chosen);
        } else if (resultCode == RESULT_OK && chosen == 0) {
            newChat();
        } else if (chatId != 0 && store.title(chatId) == null) {
            newChat(); // the open chat was deleted from the history
        } else if (chatId != 0 && activeRequest == null) {
            setTitle(store.title(chatId)); // it may have been renamed
        }
    }

    /**
     * Asks where to save the answer (and its question) as PDF; the file stays on the phone and no internet is needed.
     */
    private void requestPdf(ChatStore.Message answer) {
        int i = messages.indexOf(answer);
        pdfQuestion = i > 0 && "user".equals(messages.get(i - 1).role) ? messages.get(i - 1).content : null;
        pdfAnswer = shown(answer.content);
        String title = chatId != 0 ? store.title(chatId) : null;
        String name = (getString(R.string.app_name_ask) + " - "
                + (title == null ? getString(R.string.ask_answer_file_name) : title))
                .replaceAll("[\\\\/:*?\"<>|\\n]+", " ").trim();
        Intent n = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE, name + ".pdf");
        try {
            startActivityForResult(n, SAVE_PDF);
        } catch (RuntimeException e) {
            Ui.hint(input, getString(R.string.ask_save_screen_missing));
        }
    }

    private void writePdf(final android.net.Uri place) {
        final String question = pdfQuestion, answer = pdfAnswer;
        if (answer == null) return;
        final String title = chatId != 0 && store.title(chatId) != null ? store.title(chatId)
                : getString(R.string.ask_answer_title);
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok;
                try (java.io.OutputStream o = getContentResolver().openOutputStream(place)) {
                    if (o == null) throw new java.io.IOException("no stream");
                    PdfWriter.write(ChatActivity.this, title, question, answer, o);
                    ok = true;
                } catch (java.io.IOException | RuntimeException e) {
                    ok = false;
                }
                final boolean result = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Ui.hint(input, getString(result ? R.string.ask_pdf_saved : R.string.ask_pdf_failed));
                    }
                });
            }
        }).start();
    }

    // ---------------------------------------------------------------- reading aloud

    /**
     * Reads the answer with the phone's text-to-speech engine, only with offline voices installed on the phone: a voice
     * that needs the internet sends the text away. The engine is connected on the first tap.
     */
    private void readAloud(String text) {
        if (reader != null && reader.isSpeaking()) {
            stopReading();
            if (readButton != null) Ui.hint(readButton, getString(R.string.reading_stopped));
            return;
        }
        if (readButton != null && reader == null) Ui.hint(readButton, getString(R.string.voice_preparing));
        pendingReading = text;
        if (reader == null) {
            reader = new TextToSpeech(getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int result) {
                    readerReady = result == TextToSpeech.SUCCESS;
                    if (!readerReady) {
                        state.setText(R.string.voice_not_ready);
                        return;
                    }
                    reader.setOnUtteranceProgressListener(readingListener);
                    if (pendingReading != null) read(pendingReading);
                }
            });
            return;
        }
        if (readerReady) read(text);
    }

    private void read(String text) {
        pendingReading = null;
        Voice chosen = Voices.offline(reader, AppLanguage.active(this));
        if (chosen == null) {
            Voices.offerDownload(this, AppLanguage.nameInSentence(AppLanguage.active(this), Locale.getDefault()), reader);
            return;
        }
        reader.setVoice(chosen);
        // Do not read Markdown marks aloud: the plain text of the formatted version, without bullets.
        String plain = Markdown.format(this, text).toString().replace("•", "");
        List<String> parts = split(plain, Math.min(3500, TextToSpeech.getMaxSpeechInputLength() - 100));
        for (int i = 0; i < parts.size(); i++) {
            reader.speak(parts.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null,
                    i == parts.size() - 1 ? "last" : "part" + i);
        }
        updateReadButton(true);
        Ui.hint(readButton != null && readButton.isAttachedToWindow() ? readButton : input,
                getString(R.string.reading_active));
    }

    /** For the engine's text limit: splits at ends of lines and sentences, otherwise at the limit. */
    private static List<String> split(String text, int limit) {
        List<String> parts = new ArrayList<>();
        StringBuilder p = new StringBuilder();
        for (String sentence : text.split("(?<=[.!?\n])")) {
            if (p.length() + sentence.length() > limit && p.length() > 0) {
                parts.add(p.toString());
                p.setLength(0);
            }
            while (sentence.length() > limit) {
                String start = Texts.start(sentence, limit);
                parts.add(start);
                sentence = sentence.substring(start.length());
            }
            p.append(sentence);
        }
        if (p.toString().trim().length() > 0) parts.add(p.toString());
        return parts;
    }

    private void stopReading() {
        pendingReading = null;
        if (reader != null) reader.stop();
        updateReadButton(false);
    }

    private void updateReadButton(boolean reading) {
        if (readButton != null) {
            Ui.icon(readButton, reading ? "stop" : "read_aloud",
                    getString(reading ? R.string.action_stop_reading : R.string.action_read_aloud));
        }
    }

    private final UtteranceProgressListener readingListener = new UtteranceProgressListener() {
        @Override
        public void onStart(String id) {
        }

        @Override
        public void onDone(String id) {
            if ("last".equals(id)) done();
        }

        @Override
        public void onError(String id) {
            done();
        }

        @Override
        public void onStop(String id, boolean interrupted) {
            done();
        }

        private void done() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    updateReadButton(false);
                }
            });
        }
    };

    private final VoiceInput.Listener voiceListener = new VoiceInput.Listener() {
        @Override
        public void text(String text, boolean last) {
            String newChat = textBeforeVoice.isEmpty() ? text : textBeforeVoice + " " + text;
            input.setText(newChat);
            input.setSelection(newChat.length());
        }

        @Override
        public void note(String note) {
            state.setText(note == null ? "" : note);
            if (note == null) showQueueNote();
        }

        @Override
        public void listening(boolean yes) {
            Ui.setIconButtonKind(microphone, yes ? Ui.Kind.PRIMARY : Ui.Kind.OUTLINED);
            microphone.setContentDescription(getString(yes ? R.string.ask_stop_listening : R.string.ask_voice_typing));
        }
    };

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request != VoiceInput.PERMISSION_REQUEST || tts == null) return;
        if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) tts.start();
        else state.setText(R.string.ask_microphone_denied);
    }

    /** "Share → Goze Ask" from another app: the text goes to the input field of a new chat and is not sent. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        sharedText(intent);
    }

    private void sharedText(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text == null || text.toString().trim().isEmpty()) return;
        if (chatId != 0 || !messages.isEmpty()) newChat();
        String m = text.toString().trim();
        input.setText(Texts.start(m, 8000));
        input.setSelection(input.getText().length());
        input.requestFocus();
        state.setText(R.string.ask_shared_text_added);
    }

    /**
     * If the package was changed in the settings: the welcome of an empty chat is refreshed and the new instructions
     * are warmed up.
     */
    @Override
    protected void onResume() {
        super.onResume();
        // With little RAM the chat model may have been released when Translate was opened: load it again right away.
        if (core.goze.MemoryPolicy.singleModel(this)) warmUp();
        AskPackage p = PackageStore.selected(this);
        if (p.signature().equals(packSignature)) return;
        pack = p;
        packSignature = p.signature();
        if (chatId == 0 && messages.isEmpty()) newChat();
        warmUp();
    }

    @Override
    protected void onStop() {
        if (tts != null) tts.close(); // do not leave the microphone on after leaving the screen
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle saved) {
        super.onSaveInstanceState(saved);
        saved.putLong("chat", chatId);
    }

    @Override
    protected void onDestroy() {
        closing = true;
        stop();
        if (reader != null) reader.shutdown();
        if (bound) unbindService(connection);
        super.onDestroy();
    }

    /**
     * Asks the service to stay in the foreground while it works: otherwise, on battery, MIUI freezes it after about 5 s
     * and the answer stops half way. Only allowed while we are on screen; silently skipped otherwise.
     */
    private void requestForeground() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            startForegroundService(new Intent("core.goze.CHAT").setPackage(getPackageName()));
        } catch (RuntimeException ignored) {
            // we are in the background or the service is missing
        }
    }
}
