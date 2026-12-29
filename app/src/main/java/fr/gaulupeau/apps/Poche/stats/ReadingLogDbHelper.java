package fr.gaulupeau.apps.Poche.stats;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Reading history lives in its own file because the main database is disposable:
 * a full sync, "Clear Database" and a failed migration all wipe it, and the server can refill it.
 * Nothing can refill this one, so migrations here must never drop data.
 */
class ReadingLogDbHelper extends SQLiteOpenHelper {

    static final String DB_NAME = "reading_log.db";

    static final String TABLE_SESSION = "reading_session";
    static final String TABLE_EVENT = "article_event";

    private static final int VERSION = 1;

    ReadingLogDbHelper(Context context) {
        super(context, DB_NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // times are Unix ms, progress is 0 to 1
        db.execSQL("CREATE TABLE " + TABLE_SESSION + " (_id INTEGER PRIMARY KEY,"
                + " started_at INTEGER NOT NULL, active_ms INTEGER NOT NULL,"
                + " words_read INTEGER NOT NULL,"
                + " start_progress REAL NOT NULL, end_progress REAL NOT NULL, "
                + ArticleSnapshot.COLUMNS + ")");
        db.execSQL("CREATE INDEX idx_session_started_at ON " + TABLE_SESSION + " (started_at)");

        db.execSQL("CREATE TABLE " + TABLE_EVENT + " (_id INTEGER PRIMARY KEY,"
                + " type TEXT NOT NULL, happened_at INTEGER NOT NULL, progress REAL, "
                + ArticleSnapshot.COLUMNS + ")");
        db.execSQL("CREATE INDEX idx_event_happened_at ON " + TABLE_EVENT + " (happened_at)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

}
