package core.goze.ask;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Sohbet geçmişi: yalnız bu telefonda, uygulamanın kendi veritabanında. */
final class SohbetDeposu extends SQLiteOpenHelper {
    static final class Mesaj {
        final long id;
        final String rol; // "user" ya da "assistant"
        final String icerik;

        Mesaj(long id, String rol, String icerik) {
            this.id = id;
            this.rol = rol;
            this.icerik = icerik;
        }
    }

    static final class Sohbet {
        final long id;
        final String baslik;
        final long guncelleme;
        final String son;

        Sohbet(long id, String baslik, long guncelleme, String son) {
            this.id = id;
            this.baslik = baslik;
            this.guncelleme = guncelleme;
            this.son = son;
        }
    }

    private static SohbetDeposu tek;

    static synchronized SohbetDeposu al(Context c) {
        if (tek == null) tek = new SohbetDeposu(c.getApplicationContext());
        return tek;
    }

    private SohbetDeposu(Context c) {
        super(c, "ask.db", null, 1);
        baglam = c;
    }

    private final Context baglam;

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        // Silinen satırların içeriği dosyada kalmasın: SQLite üzerine sıfır yazar.
        pragma(db, "PRAGMA secure_delete = ON");
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        // Güvenli silmeden önceki sürümlerin bıraktığı artıklar için bir kez dosyayı baştan yaz.
        android.content.SharedPreferences t = baglam.getSharedPreferences("depo", Context.MODE_PRIVATE);
        if (!t.getBoolean("guvenli_silme_1", false)) {
            sikistir(db);
            t.edit().putBoolean("guvenli_silme_1", true).apply();
        }
    }

    private static void pragma(SQLiteDatabase db, String komut) {
        try (Cursor c = db.rawQuery(komut, null)) {
            c.moveToFirst();
        }
    }

    /** Boş sayfaları atar, dosyayı baştan yazar; günlük dosyasındaki eski sayfalar da gider. */
    private static void sikistir(SQLiteDatabase db) {
        db.execSQL("VACUUM");
        if (db.isWriteAheadLoggingEnabled()) pragma(db, "PRAGMA wal_checkpoint(TRUNCATE)");
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sohbet (_id INTEGER PRIMARY KEY AUTOINCREMENT, baslik TEXT NOT NULL,"
                + " olusturma INTEGER NOT NULL, guncelleme INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE mesaj (_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " sohbet INTEGER NOT NULL REFERENCES sohbet(_id) ON DELETE CASCADE,"
                + " rol TEXT NOT NULL, icerik TEXT NOT NULL, zaman INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX mesaj_sohbet ON mesaj(sohbet, _id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int eski, int yeni) {
        // ilk sürüm
    }

    long yeniSohbet(String baslik) {
        long simdi = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("baslik", baslik);
        v.put("olusturma", simdi);
        v.put("guncelleme", simdi);
        return getWritableDatabase().insertOrThrow("sohbet", null, v);
    }

    long mesajEkle(long sohbet, String rol, String icerik) {
        long simdi = System.currentTimeMillis();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("sohbet", sohbet);
            v.put("rol", rol);
            v.put("icerik", icerik);
            v.put("zaman", simdi);
            long id = db.insertOrThrow("mesaj", null, v);
            ContentValues g = new ContentValues();
            g.put("guncelleme", simdi);
            db.update("sohbet", g, "_id = ?", new String[]{String.valueOf(sohbet)});
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    void mesajSil(long id) {
        getWritableDatabase().delete("mesaj", "_id = ?", new String[]{String.valueOf(id)});
    }

    List<Mesaj> mesajlar(long sohbet) {
        List<Mesaj> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT _id, rol, icerik FROM mesaj WHERE sohbet = ? ORDER BY _id",
                new String[]{String.valueOf(sohbet)})) {
            while (c.moveToNext()) l.add(new Mesaj(c.getLong(0), c.getString(1), c.getString(2)));
        }
        return l;
    }

    String baslik(long sohbet) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT baslik FROM sohbet WHERE _id = ?",
                new String[]{String.valueOf(sohbet)})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** En son güncellenen önce. arama boş değilse başlıkta ya da mesajlarda geçenler. */
    List<Sohbet> sohbetler(String arama) {
        String son = "(SELECT icerik FROM mesaj m WHERE m.sohbet = s._id ORDER BY m._id DESC LIMIT 1)";
        String sorgu = "SELECT s._id, s.baslik, s.guncelleme, " + son + " FROM sohbet s";
        String[] arg = null;
        if (arama != null && !arama.trim().isEmpty()) {
            String desen = "%" + arama.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            sorgu += " WHERE s.baslik LIKE ? ESCAPE '\\' OR EXISTS (SELECT 1 FROM mesaj m WHERE m.sohbet = s._id"
                    + " AND m.icerik LIKE ? ESCAPE '\\')";
            arg = new String[]{desen, desen};
        }
        sorgu += " ORDER BY s.guncelleme DESC";
        List<Sohbet> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sorgu, arg)) {
            while (c.moveToNext()) {
                l.add(new Sohbet(c.getLong(0), c.getString(1), c.getLong(2), c.isNull(3) ? "" : c.getString(3)));
            }
        }
        return l;
    }

    void yenidenAdlandir(long sohbet, String baslik) {
        ContentValues v = new ContentValues();
        v.put("baslik", baslik);
        getWritableDatabase().update("sohbet", v, "_id = ?", new String[]{String.valueOf(sohbet)});
    }

    void sohbetSil(long sohbet) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("sohbet", "_id = ?", new String[]{String.valueOf(sohbet)}); // mesajlar da silinir (CASCADE)
        sikistir(db);
    }

    void tumunuSil() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("mesaj", null, null);
        db.delete("sohbet", null, null);
        sikistir(db);
    }
}
