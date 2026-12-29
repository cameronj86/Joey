package fr.gaulupeau.apps.Poche.stats;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.util.JsonWriter;
import android.util.Log;

import androidx.core.util.Consumer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

/**
 * What was read and when. Never sent to the server.
 * Writes happen in the background, in order; a failed write is logged and never disturbs reading.
 */
public class ReadingLog {

    public enum EventType { READ, UNREAD, DELETED }

    private static final String TAG = ReadingLog.class.getSimpleName();

    private static final int EXPORT_VERSION = 1;

    private static class Holder {
        static final ReadingLog INSTANCE = new ReadingLog(App.getInstance());
    }

    private final ReadingLogDbHelper dbHelper;
    final ExecutorService executor = Executors.newSingleThreadExecutor();

    public static ReadingLog getInstance() {
        return Holder.INSTANCE;
    }

    ReadingLog(Context context) {
        dbHelper = new ReadingLogDbHelper(context);
    }

    void add(ReadingSession session) {
        ReadingTracker tracker = session.tracker;

        executor.execute(() -> insert(ReadingLogDbHelper.TABLE_SESSION, () -> {
            ContentValues values = session.article.toValues();
            values.put("started_at", session.startedAt);
            values.put("active_ms", tracker.getActiveMs());
            values.put("words_read", tracker.getWordsRead(session.article.getWords()));
            values.put("start_progress", tracker.getStartProgress());
            values.put("end_progress", tracker.getProgress());
            return values;
        }));
    }

    /** For a deletion, call this before the article is gone from the database. */
    public void addEvent(EventType type, Article article) {
        long now = System.currentTimeMillis();
        Double progress = article.getArticleProgress();

        ArticleSnapshot snapshot;
        try {
            snapshot = new ArticleSnapshot(article);
        } catch (Exception e) {
            Log.e(TAG, "addEvent() couldn't copy article details", e);
            return;
        }

        executor.execute(() -> insert(ReadingLogDbHelper.TABLE_EVENT, () -> {
            ContentValues values = snapshot.toValues();
            values.put("type", type.name());
            values.put("happened_at", now);
            values.put("progress", progress);
            return values;
        }));
    }

    /**
     * Writes everything as JSON.
     *
     * @param target   opened and closed in the background
     * @param callback called on the main thread with whether it worked
     */
    public void export(Callable<OutputStream> target, Consumer<Boolean> callback) {
        executor.execute(() -> {
            boolean success = false;
            try (OutputStream outputStream = target.call()) {
                writeJson(outputStream);
                success = true;
            } catch (Exception e) {
                Log.e(TAG, "export() failed", e);
            }

            boolean result = success;
            new Handler(Looper.getMainLooper()).post(() -> callback.accept(result));
        });
    }

    public void clear() {
        executor.execute(() -> {
            try {
                SQLiteDatabase db = dbHelper.getWritableDatabase();
                db.delete(ReadingLogDbHelper.TABLE_SESSION, null, null);
                db.delete(ReadingLogDbHelper.TABLE_EVENT, null, null);
            } catch (Exception e) {
                Log.e(TAG, "clear() failed", e);
            }
        });
    }

    private void writeJson(OutputStream outputStream) throws IOException {
        JsonWriter json = new JsonWriter(
                new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        json.setIndent(" ");
        json.beginObject();
        json.name("version").value(EXPORT_VERSION);
        json.name("exported_at").value(System.currentTimeMillis());
        writeTable(json, ReadingLogDbHelper.TABLE_SESSION);
        writeTable(json, ReadingLogDbHelper.TABLE_EVENT);
        json.endObject();
        json.flush();
    }

    private void insert(String table, Callable<ContentValues> values) {
        try {
            dbHelper.getWritableDatabase().insertOrThrow(table, null, values.call());
        } catch (Exception e) {
            Log.e(TAG, "insert() failed for " + table, e);
        }
    }

    private void writeTable(JsonWriter json, String table) throws IOException {
        json.name(table).beginArray();
        try (Cursor c = dbHelper.getReadableDatabase()
                .query(table, null, null, null, null, null, "_id")) {
            while (c.moveToNext()) {
                json.beginObject();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    json.name(c.getColumnName(i));
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_NULL:
                            json.nullValue();
                            break;
                        case Cursor.FIELD_TYPE_INTEGER:
                            json.value(c.getLong(i));
                            break;
                        case Cursor.FIELD_TYPE_FLOAT:
                            json.value(c.getDouble(i));
                            break;
                        default:
                            json.value(c.getString(i));
                    }
                }
                json.endObject();
            }
        }
        json.endArray();
    }

}
