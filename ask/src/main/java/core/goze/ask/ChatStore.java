package core.goze.ask;

import static core.goze.StoredNames.CHATS;
import static core.goze.StoredNames.CHAT_CREATED;
import static core.goze.StoredNames.CHAT_TITLE;
import static core.goze.StoredNames.CHAT_UPDATED;
import static core.goze.StoredNames.MESSAGES;
import static core.goze.StoredNames.MESSAGE_CHAT;
import static core.goze.StoredNames.MESSAGE_CONTENT;
import static core.goze.StoredNames.MESSAGE_INDEX;
import static core.goze.StoredNames.MESSAGE_ROLE;
import static core.goze.StoredNames.MESSAGE_TIME;
import static core.goze.StoredNames.SECURE_DELETION_DONE;
import static core.goze.StoredNames.STORE_PREFS;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Chat history: only on this phone, in the app's own database. */
final class ChatStore extends SQLiteOpenHelper {
    static final class Message {
        final long id;
        final String role; // "user" or "assistant"
        final String content;

        Message(long id, String role, String content) {
            this.id = id;
            this.role = role;
            this.content = content;
        }
    }

    static final class Chat {
        final long id;
        final String title;
        final long updated;
        final String last;

        Chat(long id, String title, long updated, String last) {
            this.id = id;
            this.title = title;
            this.updated = updated;
            this.last = last;
        }
    }

    private static final String CREATE_CHATS = "CREATE TABLE " + CHATS + " (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
            + CHAT_TITLE + " TEXT NOT NULL, " + CHAT_CREATED + " INTEGER NOT NULL, " + CHAT_UPDATED
            + " INTEGER NOT NULL)";
    private static final String CREATE_MESSAGES = "CREATE TABLE " + MESSAGES
            + " (_id INTEGER PRIMARY KEY AUTOINCREMENT, " + MESSAGE_CHAT + " INTEGER NOT NULL REFERENCES " + CHATS
            + "(_id) ON DELETE CASCADE, " + MESSAGE_ROLE + " TEXT NOT NULL, " + MESSAGE_CONTENT + " TEXT NOT NULL, "
            + MESSAGE_TIME + " INTEGER NOT NULL)";
    private static final String CREATE_MESSAGE_INDEX = "CREATE INDEX " + MESSAGE_INDEX + " ON " + MESSAGES + "("
            + MESSAGE_CHAT + ", _id)";
    private static final String SELECT_MESSAGES = "SELECT _id, " + MESSAGE_ROLE + ", " + MESSAGE_CONTENT + " FROM "
            + MESSAGES + " WHERE " + MESSAGE_CHAT + " = ? ORDER BY _id";
    private static final String SELECT_TITLE = "SELECT " + CHAT_TITLE + " FROM " + CHATS + " WHERE _id = ?";

    private static ChatStore single;

    static synchronized ChatStore get(Context c) {
        if (single == null) single = new ChatStore(c.getApplicationContext());
        return single;
    }

    private ChatStore(Context c) {
        super(c, "ask.db", null, 1);
        context = c;
    }

    private final Context context;

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        // The content of deleted rows must not stay in the file: SQLite overwrites it with zeros.
        pragma(db, "PRAGMA secure_delete = ON");
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        // Rewrite the file once for leftovers of versions that did not delete securely.
        android.content.SharedPreferences t = context.getSharedPreferences(STORE_PREFS, Context.MODE_PRIVATE);
        if (!t.getBoolean(SECURE_DELETION_DONE, false)) {
            compact(db);
            t.edit().putBoolean(SECURE_DELETION_DONE, true).apply();
        }
    }

    private static void pragma(SQLiteDatabase db, String command) {
        try (Cursor c = db.rawQuery(command, null)) {
            c.moveToFirst();
        }
    }

    /** Drops empty pages and rewrites the file; old pages in the journal go too. */
    private static void compact(SQLiteDatabase db) {
        db.execSQL("VACUUM");
        if (db.isWriteAheadLoggingEnabled()) pragma(db, "PRAGMA wal_checkpoint(TRUNCATE)");
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_CHATS);
        db.execSQL(CREATE_MESSAGES);
        db.execSQL(CREATE_MESSAGE_INDEX);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // first version
    }

    long newChat(String title) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put(CHAT_TITLE, title);
        v.put(CHAT_CREATED, now);
        v.put(CHAT_UPDATED, now);
        return getWritableDatabase().insertOrThrow(CHATS, null, v);
    }

    long addMessage(long chat, String role, String content) {
        long now = System.currentTimeMillis();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put(MESSAGE_CHAT, chat);
            v.put(MESSAGE_ROLE, role);
            v.put(MESSAGE_CONTENT, content);
            v.put(MESSAGE_TIME, now);
            long id = db.insertOrThrow(MESSAGES, null, v);
            ContentValues g = new ContentValues();
            g.put(CHAT_UPDATED, now);
            db.update(CHATS, g, "_id = ?", new String[]{String.valueOf(chat)});
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    void deleteMessage(long id) {
        getWritableDatabase().delete(MESSAGES, "_id = ?", new String[]{String.valueOf(id)});
    }

    List<Message> messages(long chat) {
        List<Message> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(SELECT_MESSAGES,
                new String[]{String.valueOf(chat)})) {
            while (c.moveToNext()) l.add(new Message(c.getLong(0), c.getString(1), c.getString(2)));
        }
        return l;
    }

    String title(long chat) {
        try (Cursor c = getReadableDatabase().rawQuery(SELECT_TITLE,
                new String[]{String.valueOf(chat)})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** Most recently updated first. If search is not empty, those with a match in the title or in the messages. */
    List<Chat> chats(String search) {
        String last = "(SELECT " + MESSAGE_CONTENT + " FROM " + MESSAGES + " m WHERE m." + MESSAGE_CHAT
                + " = c._id ORDER BY m._id DESC LIMIT 1)";
        String query = "SELECT c._id, c." + CHAT_TITLE + ", c." + CHAT_UPDATED + ", " + last + " FROM " + CHATS + " c";
        String[] arg = null;
        if (search != null && !search.trim().isEmpty()) {
            String pattern = "%" + search.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            query += " WHERE c." + CHAT_TITLE + " LIKE ? ESCAPE '\\' OR EXISTS (SELECT 1 FROM " + MESSAGES
                    + " m WHERE m." + MESSAGE_CHAT + " = c._id AND m." + MESSAGE_CONTENT + " LIKE ? ESCAPE '\\')";
            arg = new String[]{pattern, pattern};
        }
        query += " ORDER BY c." + CHAT_UPDATED + " DESC";
        List<Chat> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(query, arg)) {
            while (c.moveToNext()) {
                l.add(new Chat(c.getLong(0), c.getString(1), c.getLong(2), c.isNull(3) ? "" : c.getString(3)));
            }
        }
        return l;
    }

    void rename(long chat, String title) {
        ContentValues v = new ContentValues();
        v.put(CHAT_TITLE, title);
        getWritableDatabase().update(CHATS, v, "_id = ?", new String[]{String.valueOf(chat)});
    }

    void deleteChat(long chat) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(CHATS, "_id = ?", new String[]{String.valueOf(chat)}); // the messages are deleted too (CASCADE)
        compact(db);
    }

    void deleteAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(MESSAGES, null, null);
        db.delete(CHATS, null, null);
        compact(db);
    }
}
