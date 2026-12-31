package fr.gaulupeau.apps.Poche.stats;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** What was read in one app on one device: the log of this app, or a file from the shared folder. */
class ReadingHistory {

    static final int VERSION = 1;
    static final String APP_JOEY = "joey";
    static final String APP_FEEDFLOW = "feedflow";

    static class Session {
        /** @see ReadingHistory#getKey(String, String) */
        String key;
        long startedAt;
        long activeMs;
        int wordsRead;
    }

    static class Event {
        String key;
        /** Null for types that this version doesn't know. */
        ReadingLog.EventType type;
        long happenedAt;
        String title;
        String domain;
        String tags;
        int words;
    }

    final boolean isJoey;
    final List<Session> sessions = new ArrayList<>();
    final List<Event> events = new ArrayList<>();

    private final String app;

    /** Files that were exported by hand from older versions don't name an app. */
    ReadingHistory(String app) {
        this.app = app;
        isJoey = !APP_FEEDFLOW.equals(app);
    }

    /** What an article is recognized by, in all apps if it has a URL. */
    String getKey(String url, String articleId) {
        String key = ArticleKey.fromUrl(url);
        return key != null ? key : app + ':' + articleId;
    }

    static ReadingHistory load(SQLiteDatabase db) {
        ReadingHistory history = new ReadingHistory(APP_JOEY);
        try (Cursor c = db.rawQuery("SELECT url, article_id, started_at, active_ms, words_read FROM "
                + ReadingLogDbHelper.TABLE_SESSION + " ORDER BY _id", null)) {
            while (c.moveToNext()) {
                Session session = new Session();
                session.key = history.getKey(c.getString(0), c.getString(1));
                session.startedAt = c.getLong(2);
                session.activeMs = c.getLong(3);
                session.wordsRead = c.getInt(4);
                history.sessions.add(session);
            }
        }
        try (Cursor c = db.rawQuery("SELECT url, article_id, type, happened_at, title, domain, tags,"
                + " words FROM " + ReadingLogDbHelper.TABLE_EVENT + " ORDER BY _id", null)) {
            while (c.moveToNext()) {
                Event event = new Event();
                event.key = history.getKey(c.getString(0), c.getString(1));
                event.type = getType(c.getString(2));
                event.happenedAt = c.getLong(3);
                event.title = c.getString(4);
                event.domain = c.getString(5);
                event.tags = c.getString(6);
                event.words = c.getInt(7);
                history.events.add(event);
            }
        }
        return history;
    }

    /** @throws JSONException also if only a part of the file is there yet */
    static ReadingHistory parse(String text) throws JSONException {
        JSONObject json = new JSONObject(text);
        int version = json.getInt("version");
        if (version != VERSION) throw new JSONException("Unknown version " + version);

        String app = getString(json, "app");
        ReadingHistory history = new ReadingHistory(app != null ? app : APP_JOEY);

        JSONArray sessions = json.getJSONArray(ReadingLogDbHelper.TABLE_SESSION);
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject o = sessions.getJSONObject(i);
            Session session = new Session();
            session.key = history.getKey(getString(o, "url"), getString(o, "article_id"));
            session.startedAt = o.getLong("started_at");
            session.activeMs = o.getLong("active_ms");
            session.wordsRead = o.getInt("words_read");
            history.sessions.add(session);
        }
        JSONArray events = json.getJSONArray(ReadingLogDbHelper.TABLE_EVENT);
        for (int i = 0; i < events.length(); i++) {
            JSONObject o = events.getJSONObject(i);
            Event event = new Event();
            event.key = history.getKey(getString(o, "url"), getString(o, "article_id"));
            event.type = getType(o.getString("type"));
            event.happenedAt = o.getLong("happened_at");
            event.title = getString(o, "title");
            event.domain = getString(o, "domain");
            event.tags = getString(o, "tags");
            event.words = o.getInt("words");
            history.events.add(event);
        }
        return history;
    }

    private static String getString(JSONObject json, String name) throws JSONException {
        return json.isNull(name) ? null : json.getString(name);
    }

    private static ReadingLog.EventType getType(String name) {
        for (ReadingLog.EventType type : ReadingLog.EventType.values()) {
            if (type.name().equals(name)) return type;
        }
        return null;
    }

}
