package core.goze.translate;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.LocaleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import core.goze.R;
import core.goze.theme.AppLanguage;
import core.goze.theme.AppLocale;
import core.goze.theme.FittingButton;
import core.goze.theme.LargeText;
import core.goze.theme.Theme;
import core.goze.theme.Ui;
import core.goze.translate.Conversation.Side;
import core.goze.translate.Conversation.Work;

/**
 * One half of Face to face. Everything in it is in the language of the person who sits there: message, buttons, lists,
 * states and errors. From the middle of the phone to the edge next to the person: language and reading aloud, the
 * message, short answers, Speak and Phrases. Language list and phrases open inside the half, never over the other one.
 */
final class PersonPanel {

    /** The screen: state for both halves, and what happens on a tap. */
    interface Host {
        Conversation conversation();

        Phrases phrases();

        /** The words of the speaker so far. */
        String partial();

        /** The speaker has finished; the words are being recognized. */
        boolean isMicrophoneClosed();

        /** The message does not exist in the language of this side yet, but will. */
        boolean isPreparing(Side s);

        /** R.string of a note for this side; 0 if there is none. */
        int notice(Side s);

        /** Can the failed step be repeated. */
        boolean canRetry(Side s);

        /** Is the note about a language package that can be downloaded. */
        boolean canDownload(Side s);

        /** R.string of the reason why this side cannot speak; 0 if it can. */
        int speechProblem(Side s);

        boolean hasVoice(Side s);

        boolean isReading(Side s);

        void speak(Side s);

        void explainSpeechProblem(Side s);

        void finishSpeaking();

        void cancelWork();

        void retry(Side s);

        void download(Side s);

        void sendPhrase(Side s, String phrase);

        void chooseLanguage(Side s, AppLocale l);

        void read(Side s);

        void showLarge();
    }

    private enum Sheet { NONE, LANGUAGES, PHRASES }

    /** Screens lower than this (dp) leave little room for the message: less space, and the caption in the first line. */
    private static final int LOW_SCREEN = 720;
    /** Half of a split screen: the short answers are left to the list of phrases. */
    private static final int TINY_SCREEN = 520;

    private final Activity activity;
    private final Host host;
    private final Side side;
    private final boolean low, tiny;
    final FrameLayout view;

    /** In the language of this side; rebuilt with it. */
    private Context c;
    private Sheet sheet = Sheet.NONE;
    private View sheetView;
    private View main;

    private Button language;
    private ImageButton read;
    private View show;
    private TextView caption;
    private LinearLayout noticeBox;
    private TextView notice;
    private View retry;
    private View download;
    private LargeText message;
    private LinearLayout answers;
    private Button speak;
    private ImageButton noSpeech;
    private Button phrases;
    private Button finish;
    private Button cancel;

    PersonPanel(Activity activity, Host host, Side side) {
        this.activity = activity;
        this.host = host;
        this.side = side;
        int height = activity.getResources().getConfiguration().screenHeightDp;
        low = height < LOW_SCREEN;
        tiny = height < TINY_SCREEN;
        view = new FrameLayout(activity);
        build();
    }

    /** The controls follow the user's font size up to this factor; the message follows all of it. */
    static float controlScale(Activity a) {
        return a.getResources().getConfiguration().screenHeightDp < LOW_SCREEN ? 1.15f : 1.3f;
    }

    private AppLocale own() {
        return host.conversation().language(side);
    }

    /** Builds the half again, in the language that is valid now. */
    void build() {
        AppLocale l = own();
        // before the person has chosen: only symbols and native names; the rest is for screen readers
        c = Ui.inLanguage(activity, l != null ? l : TranslationLanguages.main(activity), controlScale(activity));
        sheet = Sheet.NONE;
        sheetView = null;
        view.removeAllViews();
        view.setLayoutDirection(l != null && l.isRightToLeft() ? View.LAYOUT_DIRECTION_RTL
                : View.LAYOUT_DIRECTION_LTR);
        main = l == null ? unknownLanguage() : conversation();
        view.addView(main);
        refresh();
    }

    private View unknownLanguage() {
        FrameLayout f = new FrameLayout(c);
        ImageButton b = Ui.iconButton(c, "language", c.getString(R.string.language_title));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setOnClickListener(v -> openLanguages());
        int size = Ui.dp(c, 2 * Theme.TOUCH);
        f.addView(b, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        return f;
    }

    private View conversation() {
        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        int edge = Ui.dp(c, Theme.L), gap = Ui.dp(c, Theme.S);
        p.setPadding(edge, 0, edge, Ui.dp(c, low ? Theme.S : Theme.M));

        caption = Ui.label(c, Theme.Style.BODY_S_STRONG);
        caption.setTextColor(Ui.t().accentSoft);
        caption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        LinearLayout bar = row();
        language = plain(own().autonym, "language");
        language.setTextColor(Ui.t().text);
        Ui.iconText(language, "language", own().autonym);
        language.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        language.setPadding(0, 0, gap, 0);
        language.setOnClickListener(v -> openLanguages());
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (low) {
            bar.addView(language);
            caption.setGravity(Gravity.END);
            bar.addView(caption, rest);
        } else {
            bar.addView(language, rest);
        }
        read = square("read_aloud", R.string.action_read_aloud);
        read.setOnClickListener(v -> host.read(side));
        bar.addView(read);
        if (side == Side.NEAR) {
            show = small("show", R.string.face_to_face_show);
            show.setOnClickListener(v -> host.showLarge());
            bar.addView(show);
        }
        p.addView(bar);

        if (!low) {
            caption.setGravity(Gravity.CENTER);
            p.addView(caption);
        }

        noticeBox = row();
        Ui.box(noticeBox);
        notice = Ui.label(c, Theme.Style.BODY_S);
        notice.setTextColor(Ui.t().textStrong);
        notice.setPadding(Ui.dp(c, Theme.M), gap, Ui.dp(c, Theme.M), gap);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        noticeBox.addView(notice, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        retry = small("refresh", R.string.ask_try_again);
        retry.setOnClickListener(v -> host.retry(side));
        noticeBox.addView(retry);
        download = small("download", R.string.action_download);
        download.setOnClickListener(v -> host.download(side));
        noticeBox.addView(download);
        p.addView(noticeBox, below(Theme.XS));

        message = new LargeText(c, activity.getResources().getConfiguration().fontScale, 46);
        message.text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        mp.topMargin = mp.bottomMargin = Ui.dp(c, Theme.XS);
        p.addView(message, mp);

        answers = spacedRow();
        answer("yes", R.string.face_to_face_yes, "check", 1);
        answer("no", R.string.face_to_face_no, "close", 1);
        answer("not_understand", R.string.face_to_face_not_understood, null, 1.5f);
        p.addView(answers);

        LinearLayout actions = spacedRow();
        speak = action(actions, Ui.Kind.PRIMARY, R.string.face_to_face_speak, "microphone", 1.5f);
        speak.setOnClickListener(v -> host.speak(side));
        noSpeech = square("microphone_off", R.string.face_to_face_no_speech);
        noSpeech.setOnClickListener(v -> host.explainSpeechProblem(side));
        actions.addView(noSpeech, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT)); // else this one alone would decide the height of the row
        phrases = action(actions, Ui.Kind.OUTLINED, R.string.face_to_face_phrases, "phrases", 1);
        phrases.setOnClickListener(v -> openPhrases());
        finish = action(actions, Ui.Kind.PRIMARY, R.string.face_to_face_finish, "check", 1.5f);
        finish.setOnClickListener(v -> host.finishSpeaking());
        cancel = action(actions, Ui.Kind.OUTLINED, R.string.action_cancel, "close", 1);
        cancel.setOnClickListener(v -> host.cancelWork());
        p.addView(actions, below(Theme.S));
        return p;
    }

    // ---------------------------------------------------------------- parts

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(c);
        r.setBaselineAligned(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    /** A row with space between the buttons that are visible at the moment. */
    private LinearLayout spacedRow() {
        LinearLayout r = row();
        GradientDrawable space = new GradientDrawable();
        space.setSize(Ui.dp(c, Theme.S), 0);
        r.setDividerDrawable(space);
        r.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        return r;
    }

    private LinearLayout.LayoutParams below(int space) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(c, space);
        return p;
    }

    /** A button without border. */
    private Button plain(CharSequence text, String icon) {
        Button b = Ui.button(c, Ui.Kind.GHOST, "");
        Ui.style(b, Theme.Style.BODY_S_STRONG);
        b.setTextColor(Ui.t().accentSoft);
        touchable(b, Theme.TOUCH);
        Ui.iconText(b, icon, text);
        return b;
    }

    /** With its name, or on a low screen only the icon. */
    private View small(String icon, int name) {
        return low ? square(icon, name) : plain(c.getString(name), icon);
    }

    private ImageButton square(String icon, int name) {
        ImageButton b = Ui.iconButton(c, icon, c.getString(name));
        Ui.setIconButtonKind(b, Ui.Kind.GHOST);
        b.setMinimumWidth(Ui.dp(c, Theme.TOUCH));
        b.setMinimumHeight(Ui.dp(c, Theme.TOUCH));
        return b;
    }

    /** Little padding, so that long words have room; the height is that of something easy to hit. */
    private void touchable(Button b, int heightDp) {
        int space = Ui.dp(c, Theme.S);
        b.setPadding(space, Ui.dp(c, Theme.XS), space, Ui.dp(c, Theme.XS));
        b.setMinHeight(Ui.dp(c, heightDp));
        b.setMinimumHeight(Ui.dp(c, heightDp));
        b.setMinimumWidth(Ui.dp(c, Theme.TOUCH));
    }

    /** Buttons of a row are equally high, also if the words of one of them need two lines. */
    private void addShare(LinearLayout row, View v, float share) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, share);
        row.addView(v, p);
    }

    private void answer(String phrase, int text, String icon, float share) {
        Button b = new FittingButton(c, Ui.Kind.OUTLINED, Theme.Style.BODY_S_STRONG, c.getString(text));
        touchable(b, Theme.TOUCH);
        if (icon != null) Ui.iconText(b, icon, c.getString(text));
        b.setOnClickListener(v -> host.sendPhrase(side, phrase));
        addShare(answers, b, share);
    }

    private Button action(LinearLayout row, Ui.Kind kind, int text, String icon, float share) {
        Button b = new FittingButton(c, kind, Theme.Style.BUTTON, "");
        touchable(b, low ? Theme.TOUCH : Theme.TOUCH + Theme.S);
        Ui.iconText(b, icon, c.getString(text));
        addShare(row, b, share);
        return b;
    }

    private static void visible(View v, boolean yes) {
        v.setVisibility(yes ? View.VISIBLE : View.GONE);
    }

    // ---------------------------------------------------------------- state

    void refresh() {
        if (own() == null) return;
        Conversation k = host.conversation();
        Work work = k.work();
        boolean busy = k.isBusy();
        boolean working = busy && k.worker() == side;

        String text = !working ? k.shown(side) : work == Work.LISTENING ? host.partial() : k.candidateText();
        boolean machine = text != null && !working && k.message().from != side && isMachine();
        message.setText(machine ? c.getString(R.string.machine_translation) : "", text == null ? "" : text);
        refreshCaption(k, busy, working);

        int note = busy ? 0 : host.notice(side);
        visible(noticeBox, note != 0);
        if (note != 0) {
            String s = note == R.string.speech_downloading
                    ? c.getString(note, AppLanguage.nameInSentence(own(), own().locale())) : c.getString(note);
            if (!s.contentEquals(notice.getText())) notice.setText(s);
        }
        visible(retry, host.canRetry(side));
        visible(download, host.canDownload(side));

        boolean canSpeak = host.speechProblem(side) == 0;
        // While the other side speaks, the buttons stay where they are but do not work: a "Cancel" that appears there
        // would be hit by whoever touched "Speak" at the same moment.
        // on a low screen a note with a button takes the place of the short answers, not that of the message
        boolean room = !tiny && !(low && text != null && (host.canRetry(side) || host.canDownload(side)));
        visible(answers, !working && room);
        visible(speak, !working && canSpeak);
        visible(noSpeech, !working && !canSpeak);
        visible(phrases, !working);
        for (int i = 0; i < answers.getChildCount(); i++) Ui.setEnabled(answers.getChildAt(i), !busy);
        for (View v : new View[]{speak, noSpeech, phrases}) Ui.setEnabled(v, !busy);
        visible(finish, working && work == Work.LISTENING && !host.isMicrophoneClosed());
        visible(cancel, working);
        Ui.setEnabled(language, work != Work.LISTENING);

        boolean reading = host.isReading(side);
        visible(read, !busy && k.shown(side) != null && host.hasVoice(side));
        Ui.icon(read, reading ? "stop" : "read_aloud", c.getString(reading ? R.string.action_stop_reading
                : R.string.action_read_aloud));
        if (show != null) visible(show, !busy && k.shown(Side.FAR) != null);
    }

    private void refreshCaption(Conversation k, boolean busy, boolean working) {
        String icon, text;
        if (k.work() == Work.TRANSLATING || !busy && host.isPreparing(side)) {
            icon = "language";
            text = c.getString(R.string.translate_working);
        } else if (busy) {
            icon = "microphone";
            text = c.getString(!working ? R.string.face_to_face_other_speaking
                    : host.isMicrophoneClosed() ? R.string.speech_recognizing : R.string.face_to_face_listening);
        } else if (k.message() != null && k.message().from == side) {
            icon = "person";
            text = c.getString(R.string.face_to_face_own);
        } else {
            icon = "message";
            text = c.getString(R.string.face_to_face_incoming);
        }
        visible(caption, k.message() != null || busy || host.isPreparing(side));
        if (!text.contentEquals(caption.getContentDescription() == null ? "" : caption.getContentDescription())) {
            Ui.iconText(caption, icon, text);
        }
    }

    /** Is the text this side sees the work of a machine that nobody has checked. */
    boolean isMachine() {
        Conversation k = host.conversation();
        if (k.message() == null || own() == null) return false;
        if (k.isTranslated(side)) return true;
        Phrases.Phrase p = k.message().phrase == null ? null : host.phrases().find(k.message().phrase);
        return p != null && host.phrases().isMachine(p, own().tag);
    }

    // ---------------------------------------------------------------- lists

    /** Closes an open list; false if none is open. */
    boolean closeSheet() {
        if (sheet == Sheet.NONE) return false;
        sheet = Sheet.NONE;
        view.removeView(sheetView);
        sheetView = null;
        main.setVisibility(View.VISIBLE);
        return true;
    }

    /** A new message or a speaker: the phrases make room. The language list stays until somebody has chosen. */
    void closePhrases() {
        if (sheet == Sheet.PHRASES) closeSheet();
    }

    boolean isChoosingLanguage() {
        return sheet == Sheet.LANGUAGES;
    }

    /** groups: takes the place of the title; null if there is none. */
    private void open(Sheet s, String icon, CharSequence title, ScrollView scroll, View groups) {
        closeSheet();
        sheet = s;
        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(Ui.dp(c, Theme.L), 0, Ui.dp(c, Theme.L), 0);
        LinearLayout head = row();
        if (groups == null) {
            TextView t = Ui.label(c, Theme.Style.BODY_STRONG);
            t.setTextColor(Ui.t().textStrong);
            Ui.iconText(t, icon, title);
            groups = t;
        }
        head.addView(groups, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageButton close = square("close", R.string.action_close);
        close.setOnClickListener(v -> closeSheet());
        head.addView(close);
        p.addView(head);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        sp.topMargin = Ui.dp(c, Theme.XS);
        p.addView(scroll, sp);
        if (Build.VERSION.SDK_INT >= 28) {
            p.setAccessibilityPaneTitle(title.length() == 0 ? c.getString(R.string.language_title) : title);
        }
        sheetView = p;
        main.setVisibility(View.INVISIBLE);
        view.addView(p);
    }

    private ScrollView scrolling(View content) {
        ScrollView scroll = new ScrollView(c);
        scroll.setScrollbarFadingEnabled(false); // shows that there is more
        scroll.addView(content);
        return scroll;
    }

    /** Native names only: whoever sits here finds the own language without understanding the one shown before. */
    void openLanguages() {
        LinearLayout rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, 0, 0, Ui.dp(c, Theme.M));
        LinearLayout row = null;
        for (int i = 0; i < AppLocale.ALL.size(); i++) {
            final AppLocale l = AppLocale.ALL.get(i);
            if (i % 2 == 0) {
                row = spacedRow();
                rows.addView(row, below(i == 0 ? 0 : Theme.S));
            }
            SpannableString name = new SpannableString(l.autonym);
            name.setSpan(new LocaleSpan(l.locale()), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            Button b = new FittingButton(c, Ui.Kind.OUTLINED, Theme.Style.BUTTON, name);
            touchable(b, Theme.TOUCH);
            b.setTextLocale(l.locale()); // the right shapes for Chinese, Japanese, Urdu …
            Ui.useContentDirection(b);
            if (l == own()) {
                b.setTextColor(Ui.t().accentSoft);
                Ui.iconText(b, "check", name);
                b.setSelected(true);
            }
            b.setOnClickListener(v -> host.chooseLanguage(side, l));
            addShare(row, b, 1);
        }
        open(Sheet.LANGUAGES, "language", own() == null ? "" : own().autonym, scrolling(rows), null);
    }

    private void openPhrases() {
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, Ui.dp(c, Theme.M));
        String tag = own().tag;
        ScrollView scroll = scrolling(list);
        GroupBar groups = new GroupBar(c, scroll, host.phrases(), tag);
        for (Phrases.Section s : host.phrases().sections) {
            TextView title = Ui.label(c, Theme.Style.BODY_S_STRONG, s.title(tag));
            title.setTextColor(Ui.t().textMuted);
            list.addView(title, below(list.getChildCount() == 0 ? Theme.XS : Theme.L));
            groups.add(title);
            for (final Phrases.Phrase i : s.phrases) {
                String text = host.phrases().text(i, tag);
                if (text == null) continue; // this person could not read it
                Button b = Ui.button(c, Ui.Kind.OUTLINED, text);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                touchable(b, Theme.TOUCH);
                b.setPadding(Ui.dp(c, Theme.L), Ui.dp(c, Theme.S), Ui.dp(c, Theme.L), Ui.dp(c, Theme.S));
                b.setOnClickListener(v -> host.sendPhrase(side, i.id));
                list.addView(b, below(Theme.S));
            }
        }
        open(Sheet.PHRASES, "phrases", c.getString(R.string.face_to_face_phrases), scroll, groups.view);
    }
}
